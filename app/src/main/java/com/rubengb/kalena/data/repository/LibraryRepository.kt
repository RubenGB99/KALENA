package com.rubengb.kalena.data.repository

import kotlinx.coroutines.launch
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import android.util.LruCache
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.AppException
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.ItemsResult
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.mapper.releaseKind
import com.rubengb.kalena.domain.mapper.toAlbum
import com.rubengb.kalena.domain.mapper.toArtist
import com.rubengb.kalena.domain.mapper.toPlaylist
import com.rubengb.kalena.domain.mapper.toSong
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.LibraryCounts
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.ReleaseKind
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import retrofit2.HttpException

@Serializable
internal data class HomeCache(
    val recent: List<BaseItemDto> = emptyList(),
    val recentArtists: List<BaseItemDto> = emptyList(),
    /** The albums of the songs heard last, as Jellyfin has them (their name when the song lacks it). */
    val recentAlbumItems: List<BaseItemDto> = emptyList(),
    val added: List<BaseItemDto> = emptyList(),
    val favoriteSongs: List<BaseItemDto> = emptyList(),
    val favoriteAlbums: List<BaseItemDto> = emptyList(),
    val playlists: List<BaseItemDto> = emptyList(),
    val mostPlayed: List<BaseItemDto> = emptyList(),
    val rediscover: List<BaseItemDto> = emptyList(),
    val genres: List<BaseItemDto> = emptyList(),
    /** Played songs, oldest play first (source of "Hace tiempo que no suenan"). */
    val forgotten: List<BaseItemDto> = emptyList(),
    /** Random never-played songs (source of "Aún por descubrir"). */
    val undiscovered: List<BaseItemDto> = emptyList(),
    /** 22-dic: the songs heard most (with their genres and last play), source of [ForYou]. */
    val top: List<BaseItemDto> = emptyList(),
    /** The most heard artists, as Jellyfin has them (their photo). */
    val topArtists: List<BaseItemDto> = emptyList(),
    /** Picks what changes each time Inicio is opened; kept, so the copy on the phone shows the same. */
    val seed: Long = 0,
) {
    /**
     * This fresh read with the picks of [shown], the Inicio on screen (3.12.5): its seed and also
     * what Jellyfin itself picks at random (never heard songs, albums), which kept changing «Descubre»
     * and the decade's mix a moment after Inicio showed.
     */
    fun keepingPicksOf(shown: HomeCache) = copy(
        seed = shown.seed,
        undiscovered = shown.undiscovered.ifEmpty { undiscovered },
        rediscover = shown.rediscover.ifEmpty { rediscover },
    )
}

/**
 * Read access to the music library. Everything comes from Jellyfin; the disk cache only makes
 * screens appear instantly (stale-while-revalidate) and is invalidated by sync events.
 */
class LibraryRepository(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val cache: JsonDiskCache,
    private val favorites: FavoritesStore,
    private val settings: SettingsRepository,
) : com.rubengb.kalena.data.genres.AppleGenres.Library {
    private val fileInfoCache = LruCache<String, FileAudioInfo>(200)
    private val itemListSerializer = ListSerializer(BaseItemDto.serializer())

    private fun uid(): String = session.activeSession()?.userId ?: throw AppException(AppError.SessionExpired)
    private fun query() = ItemQuery(uid())

    private fun songQuery() = query().types(ItemQuery.AUDIO).recursive().fields(*ItemQuery.SONG_FIELDS).images()

    // ---------------------------------------------------------------- Home

    /** Inicio as it was last seen (from the phone, never the server), or null. */
    suspend fun cachedHomeFeed(): HomeFeed? = cache.get(HOME_KEY, HomeCache.serializer())?.let { shownHome = it; withContext(kotlinx.coroutines.Dispatchers.Default) { it.toFeed(appleGenresKnown()) } }

    /**
     * [reshuffle] (pulled to refresh): new picks now. Otherwise (3.10.0, the review) the fresh read
     * keeps the picks of the copy on the phone, so nothing changes under the user's eyes a moment
     * after Inicio shows; the copy is kept with new ones, which the next time Inicio is opened shows
     * («que se actualice cada vez que entras», Rubén 22-dic). Worked out off the main thread.
     */
    fun homeFeed(reshuffle: Boolean = false, quiet: Boolean = false): Flow<Outcome<HomeFeed>> = flow {
        val genres = appleGenresKnown()
        val cached = cache.get(HOME_KEY, HomeCache.serializer())
        // [quiet]: the library changed while Inicio is on screen: what is shown stays, brought up to date.
        val shown = if (quiet) shownHome ?: cached else cached
        if (cached != null && !quiet) { shownHome = cached; emit(Outcome.Success(cached.toFeed(genres))) }
        val fresh = outcome { fetchHome() }
        if (fresh is Outcome.Success) cache.put(HOME_KEY, HomeCache.serializer(), fresh.value)
        emit(
            when (fresh) {
                is Outcome.Success -> Outcome.Success(
                    (if (reshuffle || shown == null) fresh.value else fresh.value.keepingPicksOf(shown)).also { shownHome = it }.toFeed(genres)
                )
                is Outcome.Failure -> fresh.also { if (!quiet) shownHome = cached }
            }
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default)

    /** Inicio as it is on screen now (its picks are kept while it is). */
    @Volatile private var shownHome: HomeCache? = null

    /** Each song's genre by Apple Music, as far as known: the mixes' styles too (3.12.5), not only Buscar's. */
    private suspend fun appleGenresKnown(): Map<String, String> = try {
        appleSongGenres?.invoke().orEmpty()
    } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyMap() }

    private suspend fun fetchHome(): HomeCache = coroutineScope {
        firstError = null
        val recent = async {
            safe {
                api.items(songQuery().sort(ItemQuery.DATE_PLAYED, descending = true).filters("IsPlayed").limit(60).build()).items
            }
        }
        val added = async {
            safe {
                api.items(
                    query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.DATE_CREATED, descending = true)
                        .limit(60).images().build()
                ).items
            }
        }
        val favSongs = async {
            safe {
                api.items(songQuery().favoritesOnly().sort(ItemQuery.DATE_PLAYED, ItemQuery.NAME, descending = true).limit(20).build()).items
            }
        }
        val favAlbums = async {
            safe {
                api.items(
                    query().types(ItemQuery.MUSIC_ALBUM).recursive().favoritesOnly()
                        .sort(ItemQuery.DATE_PLAYED, ItemQuery.SORT_NAME, descending = true).limit(20).images().build()
                ).items
            }
        }
        val playlists = async { safe { playlistDtos(limit = 20) } }
        val most = async {
            safe {
                api.items(songQuery().sort(ItemQuery.PLAY_COUNT, ItemQuery.NAME, descending = true).filters("IsPlayed").limit(20).build()).items
            }
        }
        val rediscover = async {
            safe {
                api.items(query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.RANDOM).limit(60).images().build()).items
            }
        }
        val forgotten = async {
            safe { api.items(songQuery().sort(ItemQuery.DATE_PLAYED).filters("IsPlayed").limit(200).build()).items }
        }
        val undiscovered = async {
            safe {
                api.items(songQuery().fields(*ItemQuery.SONG_FIELDS, ItemQuery.F_GENRES).sort(ItemQuery.RANDOM)
                    .filters("IsUnplayed").limit(200).build()).items
            }
        }
        val top = async {
            safe {
                api.items(songQuery().fields(*ItemQuery.SONG_FIELDS, ItemQuery.F_GENRES)
                    .sort(ItemQuery.PLAY_COUNT, ItemQuery.NAME, descending = true).filters("IsPlayed").limit(300).build()).items
            }
        }
        val recentItems = recent.await()
        val artistIds = recentItems.asSequence()
            .flatMap { (it.artistItems.orEmpty() + it.albumArtists.orEmpty()).asSequence() }
            .mapNotNull { it.id }
            .distinct()
            .take(12)
            .toList()
        val recentArtists = if (artistIds.isEmpty()) emptyList() else safe {
            val byId = api.items(query().ids(artistIds).images().build()).items.associateBy { it.id }
            artistIds.mapNotNull { byId[it] }
        }
        // A song can carry its album's id without its name (songs from YouTube, «GTAVI The Album»):
        // its pill in Inicio came out with no name (Jorge, 17-nov). The albums themselves say it.
        val recentAlbumIds = recentItems.mapNotNull { it.albumId }.distinct().take(16)
        val recentAlbumItems = if (recentAlbumIds.isEmpty()) emptyList() else safe {
            api.items(query().ids(recentAlbumIds).images().build()).items
        }
        val topItems = top.await()
        val topIds = ForYou.artists(topItems.map { heard(it) }).take(16).map { it.id }
        val topArtists = if (topIds.isEmpty()) emptyList() else safe {
            val byId = api.items(query().ids(topIds).images().build()).items.associateBy { it.id }
            topIds.mapNotNull { byId[it] }
        }
        val all = listOf(recentItems, added.await(), favSongs.await(), favAlbums.await(), playlists.await(), most.await(), rediscover.await())
        val error = firstError
        if (all.all { it.isEmpty() } && error != null) throw error
        HomeCache(
            recent = recentItems,
            recentArtists = recentArtists,
            recentAlbumItems = recentAlbumItems,
            added = all[1],
            favoriteSongs = all[2],
            favoriteAlbums = all[3],
            playlists = all[4],
            mostPlayed = all[5],
            rediscover = all[6],
            // «Según tu estado de ánimo» is gone (Jorge, 9-nov): its genres are not asked any more.
            genres = emptyList(),
            forgotten = forgotten.await(),
            undiscovered = undiscovered.await(),
            top = topItems,
            topArtists = topArtists,
            seed = kotlin.random.Random.nextLong(),
        )
    }

    private fun heard(dto: BaseItemDto, apple: Map<String, String> = emptyMap()) = ForYou.Heard(
        dto.toSong(),
        apple[dto.id]?.let { listOf(it) } ?: dto.genres.orEmpty().map { com.rubengb.kalena.data.genres.AppleGenres.spanish(it) },
        dto.userData?.lastPlayedDate?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() },
    )

    @Volatile private var firstError: Exception? = null

    /** A failing section must not break the whole home screen. */
    private suspend fun safe(block: suspend () -> List<BaseItemDto>): List<BaseItemDto> = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        if (firstError == null) firstError = e
        emptyList()
    }

    private fun HomeCache.toFeed(apple: Map<String, String> = emptyMap()): HomeFeed {
        val covers = settings.current.localPlaylistCovers
        val recentSongs = recent.map { it.toSong() }
        val albumById = recentAlbumItems.associateBy { it.id }
        val recentAlbums = albumsOf(recentSongs, 16).map { a ->
            val real = albumById[a.id]?.toAlbum() ?: return@map a
            a.copy(
                title = a.title.ifBlank { real.title },
                artists = a.artists.ifEmpty { real.artists },
                artwork = a.artwork ?: real.artwork,
            )
        }
        val artists = recentArtists.map { it.toArtist() }
        val playlistModels = playlists.map { it.toPlaylist(covers) }
        val randomAlbums = rediscover.map { it.toAlbum() }
        val favoriteSongModels = favoriteSongs.map { it.toSong() }
        val favoriteAlbumModels = favoriteAlbums.map { it.toAlbum() }
        val mostPlayedSongs = mostPlayed.map { it.toSong() }

        // Quick access: what was played last (albums first, then artists and playlists).
        val quick = buildList {
            recentAlbums.take(6).forEach { add(QuickItem(it.id, ContextType.ALBUM, it.title, it.artistLine.ifBlank { null }, it.artwork)) }
            artists.forEach { if (size < 7) add(QuickItem(it.id, ContextType.ARTIST, it.name, "Artista", it.artwork)) }
            playlistModels.forEach { if (size < 8) add(QuickItem(it.id, ContextType.PLAYLIST, it.name, "Playlist", it.artwork, it.localCoverPath)) }
            recentAlbums.drop(6).forEach { if (size < 8) add(QuickItem(it.id, ContextType.ALBUM, it.title, it.artistLine.ifBlank { null }, it.artwork)) }
        }

        // Sonora mixes: random songs picked by Jellyfin from the user's own library.
        val smart = buildList {
            if (randomAlbums.isNotEmpty()) {
                add(SmartMix("daily", "Mezcla del día", "Canciones al azar de toda tu biblioteca", MixSource.Daily, randomAlbums.mapNotNull { it.artwork }.take(4)))
            }
            if (favoriteSongModels.isNotEmpty() || favoriteAlbumModels.isNotEmpty()) {
                val art = (favoriteAlbumModels.mapNotNull { it.artwork } + favoriteSongModels.mapNotNull { it.artwork }).distinct().take(4)
                add(SmartMix("favorites", "Tus favoritas al azar", "Tus canciones favoritas", MixSource.Favorites, art))
            }
        }

        val recentAlbumIds = recentAlbums.map { it.id }.toSet()
        val forgottenAlbums = albumsOf(forgotten.map { it.toSong() }, 40).filter { it.id !in recentAlbumIds }.take(16)
        val undiscoveredAlbums = albumsOf(undiscovered.map { it.toSong() }, 16)

        val decade = ForYou.decade(randomAlbums, seed)
        val decadeMix = decade?.let {
            SmartMix("decade_${it.startYear}", "Viaje a ${it.label.lowercase()}", "Canciones de ${it.startYear} a ${it.startYear + 9}", MixSource.Decade(it.startYear), it.albums.mapNotNull { a -> a.artwork }.take(4))
        }

        // 22-dic, Inicio «tipo app de streaming» (ForYou): worked out from what has really been heard.
        val rnd = kotlin.random.Random(seed)
        val heardTop = top.map { heard(it, apple) }
        val ranked = ForYou.artists(heardTop)
        val photo = topArtists.associateBy { it.id }
        val coversOf = heardTop.groupBy { h -> h.song.artists.firstOrNull()?.id }
        val styleMixes = ForYou.styleGroups(ranked, rnd).map { group ->
            val (title, sub) = ForYou.groupTitle(group)
            val art = group.flatMap { r -> coversOf[r.id].orEmpty().mapNotNull { it.song.artwork } }.distinctBy { it.itemId }
            SmartMix("style_" + group.first().id, title, sub, MixSource.Style(group.map { it.id }), art.take(4))
        }
        val essentials = ranked.take(12).mapNotNull { r -> photo[r.id]?.toArtist() }.shuffled(rnd).take(8)
            .sortedBy { a -> ranked.indexOfFirst { it.id == a.id } }
        val radios = buildList {
            ranked.take(15).shuffled(rnd).take(3).forEach { r ->
                add(RadioPick(r.id, "Radio de ${r.name}", "Artistas similares", photo[r.id]?.toArtist()?.artwork ?: coversOf[r.id]?.firstOrNull()?.song?.artwork, fromArtist = true))
            }
            (favoriteSongModels + mostPlayedSongs).distinctBy { it.id }.shuffled(rnd).take(3).forEach { s ->
                add(RadioPick(s.id, "Radio de «${s.title}»", "Canciones similares", s.artwork, fromArtist = false))
            }
        }.shuffled(rnd)
        val discoverSongs = ForYou.discover(undiscovered.map { heard(it, apple) }, ranked, rnd)
        val discover = discoverSongs.takeIf { it.size >= 10 }?.let { songs ->
            SmartMix("discover", "Descubre en tu biblioteca", "${songs.size} canciones sin escuchar, según tu estilo", MixSource.Songs(songs.map { it.id }), songs.mapNotNull { it.artwork }.distinctBy { it.itemId }.take(4))
        }
        // «Mezcla del día» was songs at random with no reason: the style mixes take its place.
        val mixesShown = if (styleMixes.isEmpty()) smart else styleMixes + smart.filter { it.source != MixSource.Daily }

        return HomeFeed(
            quickAccess = quick,
            smartMixes = mixesShown + listOfNotNull(decadeMix),
            forgotten = forgottenAlbums,
            undiscovered = undiscoveredAlbums,
            decade = decade,
            recentSongs = recentSongs.take(20),
            recentAlbums = recentAlbums,
            recentArtists = artists,
            recentlyAdded = added.take(20).map { it.toAlbum() },
            favoriteSongs = favoriteSongModels,
            favoriteAlbums = favoriteAlbumModels,
            playlists = playlistModels,
            mostPlayed = mostPlayedSongs,
            rediscover = randomAlbums.take(16),
            newForYou = ForYou.newForYou(added.map { it.toAlbum() }, ranked),
            essentials = essentials,
            radios = radios,
            forgottenFavorites = ForYou.forgotten(heardTop, System.currentTimeMillis(), rnd),
            discover = discover,
        )
    }

    /** Distinct albums of a song list, in order, as lightweight [Album] models. */
    private fun albumsOf(songs: List<Song>, limit: Int): List<Album> = songs.asSequence()
        .filter { it.albumId != null }
        .distinctBy { it.albumId }
        .take(limit)
        .map { song ->
            Album(
                id = song.albumId!!,
                title = song.album ?: "",
                artists = listOfNotNull(song.albumArtist?.let { ArtistRef(null, it) }).ifEmpty { song.artists.take(1) },
                year = song.year,
                songCount = null,
                durationMs = null,
                artwork = song.artwork,
                isFavorite = false,
                dateAdded = null,
            )
        }.toList()

    /** Songs of a Sonora mix; Jellyfin does the random selection server-side. */
    suspend fun mixSongs(source: MixSource): List<Song> = when (source) {
        MixSource.Daily -> api.items(songQuery().sort(ItemQuery.RANDOM).limit(MIX_SIZE).build()).items.map { it.toSong() }
        MixSource.Favorites -> favoriteSongs(shuffle = true)
        is MixSource.Genres -> {
            // More than needed, with their genres: the ones that also have an opposite mood's
            // genre stay out (2.35.0, Rubén: a pop song in «Relax»).
            val mood = source.mood
            val picked = api.items(
                songQuery().genreIds(*source.ids.toTypedArray()).fields(*ItemQuery.SONG_FIELDS, ItemQuery.F_GENRES)
                    .sort(ItemQuery.RANDOM).limit(if (mood == null) MIX_SIZE else MIX_SIZE * 3).build(),
            ).items
            (if (mood == null) picked else picked.filter { mood.fits(it.genres.orEmpty()) })
                .take(MIX_SIZE).map { it.toSong() }
        }
        is MixSource.Style -> {
            // Half theirs, half music like theirs (Jellyfin's Instant Mix of the first of them).
            val theirs = api.items(songQuery().artistIds(*source.artistIds.toTypedArray()).sort(ItemQuery.RANDOM).limit(MIX_SIZE).build()).items.map { it.toSong() }
            val like = runCatching { instantMix(source.artistIds.first()) }.getOrDefault(emptyList())
                .filter { s -> s.artists.none { it.id in source.artistIds } }.shuffled()
            val half = MIX_SIZE / 2
            val a = theirs.take(maxOf(half, MIX_SIZE - like.size)); val b = like.take(MIX_SIZE - a.size)
            buildList { for (i in 0 until maxOf(a.size, b.size)) { a.getOrNull(i)?.let(::add); b.getOrNull(i)?.let(::add) } }.distinctBy { it.id }
        }
        is MixSource.Essentials -> {
            val all = api.items(songQuery().artistIds(source.artistId).sort(ItemQuery.PLAY_COUNT, ItemQuery.NAME, descending = true).limit(200).build()).items.map { it.toSong() }
            val (heard, never) = all.partition { it.playCount > 0 }
            (heard.take(30) + never.shuffled()).distinctBy { it.title.lowercase() }.take(40)
        }
        is MixSource.Radio -> {
            val start = if (source.fromArtist) emptyList() else runCatching { songsByIds(listOf(source.itemId)) }.getOrDefault(emptyList())
            (start + instantMix(source.itemId)).distinctBy { it.id }
        }
        is MixSource.Songs -> songsByIds(source.ids)
        is MixSource.Genre -> songsByIds(songsByGenre()[source.genreId].orEmpty().shuffled().take(MIX_SIZE).map { it.id }).shuffled()
        is MixSource.Decade -> api.items(
            songQuery().years(*(source.startYear until source.startYear + 10).toList().toIntArray()).sort(ItemQuery.RANDOM).limit(MIX_SIZE).build()
        ).items.map { it.toSong() }
    }

    // ---------------------------------------------------------------- Library lists (paged)

    private val pagingConfig = PagingConfig(pageSize = 60, prefetchDistance = 30, initialLoadSize = 60, enablePlaceholders = false)

    fun songsPager(sort: SongSort, filter: LibraryFilter, reloader: PagingReloader? = null): Flow<PagingData<Song>> = run {
        val place = ListPlace()
        Pager(pagingConfig) {
        reloader.tracking(ItemsPagingSource(
            fetch = { start, limit -> api.items(songListQuery(sort, filter).page(start, limit).build()) },
            map = { it.toSong() },
            place = place,
            keepPlace = sort != SongSort.RANDOM,
        ))
        }.flow
    }

    private fun songListQuery(sort: SongSort, filter: LibraryFilter): ItemQuery =
        songQuery().sort(*sort.sortBy, descending = sort.descending).applyFilter(filter)

    fun albumsPager(sort: AlbumSort, filter: LibraryFilter, reloader: PagingReloader? = null): Flow<PagingData<Album>> = run {
        val place = ListPlace()
        Pager(pagingConfig) {
        if (sort == AlbumSort.RECENT) return@Pager reloader.tracking(ItemsPagingSource(
            fetch = recentFirst(
                head = { ids -> query().types(ItemQuery.MUSIC_ALBUM).ids(ids).images().applyFilter(filter) },
                headIds = { songs -> songs.mapNotNull { it.albumId } },
                tail = { start, limit ->
                    api.items(
                        query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(*AlbumSort.TITLE.sortBy)
                            .images().applyFilter(filter).page(start, limit).build()
                    )
                },
            ),
            map = { it.toAlbum() },
            place = place,
            keepPlace = sort != AlbumSort.RANDOM,
        ))
        reloader.tracking(ItemsPagingSource(
            fetch = { start, limit ->
                api.items(
                    query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(*sort.sortBy, descending = sort.descending)
                        .images().applyFilter(filter).page(start, limit).build()
                )
            },
            map = { it.toAlbum() },
            place = place,
            keepPlace = sort != AlbumSort.RANDOM,
        ))
        }.flow
    }

    fun artistsPager(sort: ArtistSort, filter: LibraryFilter, reloader: PagingReloader? = null): Flow<PagingData<Artist>> = run {
        val place = ListPlace()
        Pager(pagingConfig) {
        if (sort == ArtistSort.RECENT) return@Pager reloader.tracking(ItemsPagingSource(
            fetch = recentFirst(
                head = { ids ->
                    query().ids(ids).images().apply {
                        if (filter.search.isNotBlank()) search(filter.search.trim())
                        if (filter.favoritesOnly) favoritesOnly()
                    }
                },
                headIds = { songs -> songs.flatMap { s -> (s.artistItems.orEmpty() + s.albumArtists.orEmpty()).mapNotNull { it.id } } },
                tail = { start, limit ->
                    val q = query().sort(*ArtistSort.NAME.sortBy).images().page(start, limit)
                    if (filter.search.isNotBlank()) q.search(filter.search.trim())
                    if (filter.favoritesOnly) q.favoritesOnly()
                    api.artists(q.build())
                },
            ),
            map = { it.toArtist() },
            place = place,
            keepPlace = sort != ArtistSort.RANDOM,
        ))
        reloader.tracking(ItemsPagingSource(
            fetch = { start, limit ->
                val q = query().sort(*sort.sortBy, descending = sort.descending).images().page(start, limit)
                if (filter.search.isNotBlank()) q.search(filter.search.trim())
                if (filter.favoritesOnly) q.favoritesOnly()
                // Every artist, also the ones who only sing on others' songs (Rubén, 19-oct).
                api.artists(q.build())
            },
            map = { it.toArtist() },
            place = place,
            keepPlace = sort != ArtistSort.RANDOM,
        ))
        }.flow
    }

    /**
     * «Recientes» for albums and artists (Material). Jellyfin keeps no play date on an album or an
     * artist, so sorting them by it fell back to the name, backwards: Z to A (Jorge, 17-nov). The
     * order comes from the songs heard last: their albums or artists first, in that order, and
     * then everything else from A to Z (the paging source drops the ones already shown).
     */
    /**
     * The songs heard last, for «Recientes» of albums and artists: kept two minutes, so each letter typed in the search
     * does not ask Jellyfin for 400 songs again (Jorge, 1-ene: Álbumes slow while searching).
     */
    private suspend fun recentlyHeard(): List<BaseItemDto> = heardLock.withLock {
        heardKept?.let { (at, list) -> if (System.currentTimeMillis() - at < 2 * 60_000L) return@withLock list }
        api.items(
            songQuery().sort(ItemQuery.DATE_PLAYED, descending = true).filters("IsPlayed").limit(RECENT_SONGS)
                .userData(false).build()
        ).items.also { heardKept = System.currentTimeMillis() to it }
    }

    @Volatile private var heardKept: Pair<Long, List<BaseItemDto>>? = null
    private val heardLock = kotlinx.coroutines.sync.Mutex()

    private fun recentFirst(
        head: (List<String>) -> ItemQuery,
        headIds: (List<BaseItemDto>) -> List<String>,
        tail: suspend (start: Int, limit: Int) -> ItemsResult,
    ): suspend (Int, Int) -> ItemsResult {
        var resolved: List<BaseItemDto>? = null
        val lock = kotlinx.coroutines.sync.Mutex()
        suspend fun first(): List<BaseItemDto> = lock.withLock {
            resolved ?: run {
                val heard = recentlyHeard()
                val ids = headIds(heard).distinct().take(RECENT_HEAD)
                val byId = ids.chunked(100).flatMap { api.items(head(it).build()).items }.associateBy { it.id }
                ids.mapNotNull { byId[it] }
            }.also { resolved = it }
        }
        return { start, limit ->
            val h = first()
            if (start < h.size) {
                val part = h.subList(start, minOf(start + limit, h.size))
                // A reload reaching further down (3.6.10) goes on into the tail in the same go.
                val more = start + limit - h.size
                if (more > 0) {
                    val r = tail(0, more)
                    ItemsResult(items = part + r.items, totalRecordCount = r.totalRecordCount + h.size)
                } else {
                    // More may follow after the head: the tail decides when the list ends.
                    ItemsResult(items = part, totalRecordCount = Int.MAX_VALUE)
                }
            } else {
                val r = tail(start - h.size, limit)
                ItemsResult(items = r.items, totalRecordCount = r.totalRecordCount + h.size)
            }
        }
    }

    private fun ItemQuery.applyFilter(filter: LibraryFilter): ItemQuery = apply {
        if (filter.search.isNotBlank()) search(filter.search.trim())
        if (filter.favoritesOnly) favoritesOnly()
        filter.year?.let { years(it) }
    }

    /**
     * The playlists from Jellyfin, kept on the phone; when Jellyfin cannot be reached, the ones
     * kept (Jorge's note of 20-oct, point 4), and only without them the error.
     */
    suspend fun playlists(): List<Playlist> {
        val covers = settings.current.localPlaylistCovers
        val dtos = try {
            playlistDtos(limit = 500).also { cache.put(PLAYLISTS_KEY, itemListSerializer, it) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            cache.get(PLAYLISTS_KEY, itemListSerializer) ?: throw e
        }
        return dtos.map { it.toPlaylist(covers) }
    }

    /** The playlists kept on the phone, to show at once while Jellyfin answers (null: none yet). */
    suspend fun keptPlaylists(): List<Playlist>? {
        val covers = settings.current.localPlaylistCovers
        return cache.get(PLAYLISTS_KEY, itemListSerializer)?.map { it.toPlaylist(covers) }
    }

    private suspend fun playlistDtos(limit: Int): List<BaseItemDto> = api.items(
        query().types(ItemQuery.PLAYLIST).recursive().mediaTypes("Audio")
            .fields(ItemQuery.F_CHILD_COUNT, ItemQuery.F_CUMULATIVE_RUNTIME, ItemQuery.F_CAN_DELETE, ItemQuery.F_DATE_CREATED)
            .sort(ItemQuery.SORT_NAME).limit(limit).images().build()
    ).items

    // ---------------------------------------------------------------- Details

    private val fallbackCovers = java.util.concurrent.ConcurrentHashMap<String, java.util.Optional<com.rubengb.kalena.domain.model.ArtworkRef>>()

    /**
     * An album with no picture of its own in Jellyfin (Jorge, 1-ene: Karol G's albums with Kalena's «K»): the
     * picture of one of its songs, when one has it (asked once per album, kept in memory).
     */
    suspend fun fallbackCover(albumId: String): com.rubengb.kalena.domain.model.ArtworkRef? {
        fallbackCovers[albumId]?.let { return it.orElse(null) }
        // One question per album at a time (the same album in two rows, a fast scroll).
        val asking = fallbackAsks.computeIfAbsent(albumId) {
            backgroundScope.async {
                try {
                    api.items(query().parent(albumId).types(ItemQuery.AUDIO).recursive().limit(8).images().build())
                        .items.asSequence().map { it.toSong().artwork }.firstOrNull { it != null }
                        .also { fallbackCovers[albumId] = java.util.Optional.ofNullable(it) }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    null
                } finally {
                    fallbackAsks.remove(albumId)
                }
            }
        }
        return asking.await()
    }

    /** What [fallbackCover] already knows: null if not asked yet, an empty Optional if the album has none. */
    fun keptFallbackCover(albumId: String): java.util.Optional<com.rubengb.kalena.domain.model.ArtworkRef>? = fallbackCovers[albumId]

    private val fallbackAsks = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Deferred<com.rubengb.kalena.domain.model.ArtworkRef?>>()
    private val backgroundScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    fun album(albumId: String): Flow<Outcome<AlbumDetail>> = cachedDetail(
        key = "album:$albumId",
        load = {
            coroutineScope {
                val albumDto = async { api.item(albumId, uid()) }
                val songs = async {
                    api.items(
                        query().parent(albumId).types(ItemQuery.AUDIO).recursive()
                            .sort(ItemQuery.PARENT_INDEX, ItemQuery.INDEX, ItemQuery.SORT_NAME)
                            .fields(ItemQuery.F_MEDIA_SOURCES).limit(1000).build()
                    ).items
                }
                val album = albumDto.await()
                val more = album.albumArtists?.firstOrNull()?.id?.let { artistId ->
                    try {
                        api.items(
                            query().albumArtistIds(artistId).types(ItemQuery.MUSIC_ALBUM).recursive()
                                .sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME, descending = true).limit(13).images().build()
                        ).items.filter { it.id != albumId }.take(12)
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        emptyList()
                    }
                }.orEmpty()
                val songList = songs.await()
                // A short album with little more from its artist: albums like it, so the page is not left empty.
                val similar = if (songList.size <= SHORT_ALBUM && more.size < 3) {
                    try {
                        api.similar(albumId, query().limit(12).images().build()).items
                            .filter { it.id != albumId && it.type == "MusicAlbum" && more.none { m -> m.id == it.id } }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        emptyList()
                    }
                } else emptyList()
                listOf(album) + songList + more.map { it.copy(type = MORE_MARKER) } + similar.map { it.copy(type = SIMILAR_MARKER) }
            }
        },
        map = { items ->
            val albumDto = items.first()
            val songDtos = items.drop(1).filter { it.type != MORE_MARKER && it.type != SIMILAR_MARKER }
            val more = items.drop(1).filter { it.type == MORE_MARKER }
            val similar = items.drop(1).filter { it.type == SIMILAR_MARKER }
            songDtos.forEach { dto -> FileAudioInfo.from(dto)?.let { fileInfoCache.put(dto.id, it) } }
            val songs = songDtos.map { it.toSong() }
            AlbumDetail(
                album = albumDto.toAlbum().let { a ->
                    a.copy(
                        songCount = a.songCount ?: songs.size,
                        durationMs = a.durationMs ?: songs.sumOf { it.durationMs },
                        // No picture of its own: one of its songs' (Jorge, 1-ene).
                        artwork = a.artwork ?: songs.firstNotNullOfOrNull { it.artwork },
                    )
                },
                songs = songs,
                discCount = songs.mapNotNull { it.discNumber }.distinct().size.coerceAtLeast(1),
                quality = summarizeQuality(songDtos.map { FileAudioInfo.from(it) }),
                songFiles = songDtos.mapNotNull { dto -> FileAudioInfo.from(dto)?.let { dto.id to it } }.toMap(),
                moreFromArtist = more.map { it.toAlbum() },
                similar = similar.map { it.toAlbum() },
            )
        },
    )

    fun artist(artistId: String): Flow<Outcome<ArtistDetail>> = flow {
        emit(outcome {
            coroutineScope {
                val artist = async { artistItem(artistId) }
                val top = async {
                    api.items(songQuery().artistIds(artistId).sort(ItemQuery.PLAY_COUNT, ItemQuery.NAME, descending = true).limit(TOP_SONGS).build()).items
                }
                // The song of theirs added last (Rubén, 13-oct: shown like Apple Music's latest release).
                val latest = async {
                    try {
                        api.items(songQuery().artistIds(artistId).sort(ItemQuery.DATE_CREATED, descending = true).limit(1).build()).items.firstOrNull()
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        null
                    }
                }
                // Their album added last (Rubén, 13-oct: beside the latest song). A few, as the
                // newest may be a single or an EP.
                val latestAlbum = async {
                    try {
                        api.items(
                            query().albumArtistIds(artistId).types(ItemQuery.MUSIC_ALBUM).recursive()
                                .sort(ItemQuery.DATE_CREATED, descending = true)
                                .fields(ItemQuery.F_DATE_CREATED).limit(20).images().build()
                        ).items.map { it.toAlbum() }.firstOrNull { it.releaseKind() == ReleaseKind.ALBUM }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        null
                    }
                }
                val own = async {
                    api.items(
                        query().albumArtistIds(artistId).types(ItemQuery.MUSIC_ALBUM).recursive()
                            .sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME, descending = true)
                            .fields(ItemQuery.F_CHILD_COUNT, ItemQuery.F_CUMULATIVE_RUNTIME)
                            .limit(300).images().build()
                    ).items
                }
                val appears = async {
                    try {
                        api.items(
                            query().set("contributingArtistIds", artistId).types(ItemQuery.MUSIC_ALBUM).recursive()
                                .sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME, descending = true).limit(30).images().build()
                        ).items
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        emptyList()
                    }
                }
                val similar = async {
                    try {
                        api.similar(artist.await().id, query().limit(12).images().build()).items
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        emptyList()
                    }
                }
                val ownAlbums = own.await().map { it.toAlbum() }
                val ownIds = ownAlbums.map { it.id }.toSet()
                ArtistDetail(
                    artist = artist.await().toArtist(),
                    topSongs = top.await().map { it.toSong() },
                    albums = ownAlbums.filter { it.releaseKind() == ReleaseKind.ALBUM },
                    singlesAndEps = ownAlbums.filter { it.releaseKind() != ReleaseKind.ALBUM },
                    appearsOn = appears.await().map { it.toAlbum() }.filter { it.id !in ownIds },
                    similar = similar.await().map { it.toArtist() },
                    latest = latest.await()?.toSong(),
                    latestAlbum = latestAlbum.await(),
                )
            }
        })
    }

    /**
     * The artist's card. When an artist's music is in several libraries, Jellyfin makes one card
     * per library with the same name, and each person can open only the card of their own library
     * (the other answers «not found»), although lists, searches and songs may lead to either
     * (Rubén, 2.18.1: Aitana, Lola Indigo, Ana Mena). Then the card with that name that this
     * person can open is used; without one, the card as lists show it. Songs and albums are
     * found with either card.
     */
    private suspend fun artistItem(artistId: String): BaseItemDto = openableArtist(
        artistId,
        open = { api.item(it, uid()) },
        listed = { api.items(query().ids(listOf(it)).fields(ItemQuery.F_OVERVIEW).build()).items.firstOrNull() },
        named = { api.items(query().types(ItemQuery.MUSIC_ARTIST).recursive().search(it).limit(20).build()).items },
    )

    fun playlist(playlistId: String): Flow<Outcome<PlaylistDetail>> = cachedDetail(
        key = "playlist:$playlistId",
        load = {
            val dto = api.item(playlistId, uid())
            listOf(dto) + playlistSongDtos(playlistId)
        },
        map = { items ->
            val covers = settings.current.localPlaylistCovers
            val songs = items.drop(1).map { it.toSong() }
            val playlist = items.first().toPlaylist(covers).let { p ->
                p.copy(songCount = songs.size, durationMs = songs.sumOf { it.durationMs })
            }
            PlaylistDetail(playlist, songs)
        },
    )

    private suspend fun playlistSongDtos(playlistId: String): List<BaseItemDto> {
        val all = mutableListOf<BaseItemDto>()
        var start = 0
        while (true) {
            val page = api.playlistItems(
                playlistId,
                query().fields(*ItemQuery.SONG_FIELDS).images().page(start, 500).build(),
            )
            all += page.items
            start += page.items.size
            if (page.items.isEmpty() || start >= page.totalRecordCount || start >= 5_000) break
        }
        return all
    }

    suspend fun song(songId: String): SongDetail {
        val dto = api.item(songId, uid())
        val file = FileAudioInfo.from(dto)?.also { fileInfoCache.put(songId, it) }
        val album = dto.albumId?.let { id ->
            try { api.item(id, uid()).toAlbum() } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                null
            }
        }
        return SongDetail(dto.toSong(), file, album, dto.mediaSources?.firstOrNull()?.size)
    }

    /** File properties as analysed by Jellyfin; cached because the player asks on every track. */
    suspend fun fileInfo(songId: String): FileAudioInfo? {
        fileInfoCache.get(songId)?.let { return it }
        val info = FileAudioInfo.from(api.item(songId, uid())) ?: return null
        fileInfoCache.put(songId, info)
        return info
    }

    /** Batch variant used by the stream resolver (one request per 100 songs). */
    suspend fun fileInfos(ids: List<String>): Map<String, FileAudioInfo?> {
        val result = HashMap<String, FileAudioInfo?>()
        val missing = ids.distinct().filter { id -> fileInfoCache.get(id)?.also { result[id] = it } == null }
        missing.chunked(100).forEach { chunk ->
            api.items(query().ids(chunk).fields(ItemQuery.F_MEDIA_SOURCES).build()).items.forEach { dto ->
                val info = FileAudioInfo.from(dto)
                if (info != null) fileInfoCache.put(dto.id, info)
                result[dto.id] = info
            }
        }
        return result
    }

    // ---------------------------------------------------------------- Playback sources

    suspend fun albumSongs(albumId: String): List<Song> = api.items(
        query().parent(albumId).types(ItemQuery.AUDIO).recursive()
            .sort(ItemQuery.PARENT_INDEX, ItemQuery.INDEX, ItemQuery.SORT_NAME)
            .fields(*ItemQuery.SONG_FIELDS).limit(1000).build()
    ).items.map { it.toSong() }

    suspend fun playlistSongs(playlistId: String): List<Song> = playlistSongDtos(playlistId).map { it.toSong() }

    suspend fun artistSongs(artistId: String, shuffle: Boolean): List<Song> {
        if (!shuffle) return artistSongsMostPlayed(artistId)
        return api.items(songQuery().artistIds(artistId).limit(MAX_QUEUE).sort(ItemQuery.RANDOM).build()).items.map { it.toSong() }
    }

    /** By album, the oldest first (the watch's «Reproducir» of an artist, as before 3.10.0). */
    suspend fun artistSongsAlbumOrder(artistId: String): List<Song> = api.items(
        songQuery().artistIds(artistId).limit(MAX_QUEUE).sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX).build()
    ).items.map { it.toSong() }

    /**
     * Every song of an artist (also where they only take part, «feat.»), the most heard first; the
     * same plays, the newest first (3.10.0, Rubén 22-dic: «las canciones dentro de la página de
     * artistas las quiero ordenadas por reproducciones, exceptuando en álbumes»). The artist page's
     * «Canciones» in both styles, and its «Reproducir».
     */
    suspend fun artistSongsMostPlayed(artistId: String): List<Song> {
        val q = songQuery().artistIds(artistId).limit(MAX_QUEUE).sortEach(
            ItemQuery.PLAY_COUNT to true,
            ItemQuery.PREMIERE_DATE to true,
            ItemQuery.PRODUCTION_YEAR to true,
            ItemQuery.ALBUM to false,
            ItemQuery.PARENT_INDEX to false,
            ItemQuery.INDEX to false,
        )
        return api.items(q.build()).items.map { it.toSong() }
    }

    /**
     * Every song of an artist (also where they only take part, «feat.»), by album from the newest
     * to the oldest and, within each, in the album's order (the watch's artist screen, 13-oct).
     */
    suspend fun artistSongsNewestFirst(artistId: String): List<Song> {
        val q = songQuery().artistIds(artistId).limit(MAX_QUEUE).sortEach(
            ItemQuery.PREMIERE_DATE to true,
            ItemQuery.PRODUCTION_YEAR to true,
            ItemQuery.ALBUM to false,
            ItemQuery.PARENT_INDEX to false,
            ItemQuery.INDEX to false,
        )
        return api.items(q.build()).items.map { it.toSong() }
    }

    suspend fun librarySongs(sort: SongSort, filter: LibraryFilter, startIndex: Int, shuffle: Boolean): List<Song> {
        val q = if (shuffle) songQuery().sort(ItemQuery.RANDOM).applyFilter(filter).limit(MAX_QUEUE)
        else songListQuery(sort, filter).page(startIndex, MAX_QUEUE)
        return api.items(q.build()).items.map { it.toSong() }
    }

    /** A page of every song, the most played first («Letras para toda la biblioteca»). */
    suspend fun songsByPlays(startIndex: Int, limit: Int): List<Song> =
        api.items(songQuery().sort(ItemQuery.PLAY_COUNT, ItemQuery.SORT_NAME, descending = true).page(startIndex, limit).build())
            .items.map { it.toSong() }

    suspend fun favoriteSongs(shuffle: Boolean): List<Song> {
        val q = songQuery().favoritesOnly().limit(MAX_QUEUE)
        if (shuffle) q.sort(ItemQuery.RANDOM) else q.sort(ItemQuery.NAME)
        return api.items(q.build()).items.map { it.toSong() }
    }

    /** Server-side "Instant Mix" (Jellyfin's own related-content feature, genre based). */
    suspend fun instantMix(itemId: String): List<Song> =
        api.instantMix(itemId, query().fields(*ItemQuery.SONG_FIELDS).limit(100).images().build()).items
            .filter { it.type == null || it.type == ItemQuery.AUDIO }
            .map { it.toSong() }

    // ---------------------------------------------------------------- Buscar: géneros y décadas (22-dic)

    private fun decadeYears(start: Int) = (start until start + 10).toList().toIntArray()

    /** At most three of Buscar's reads at once (review of 3.11.0: ~20 at a time held the server and the search back). */
    private val exploreGate = kotlinx.coroutines.sync.Semaphore(3)

    /** The most heard songs of a genre or decade first ([limit]), and how many it has. */
    private suspend fun exploreSongs(kind: String, id: String, limit: Int): Pair<List<Song>, Int> = exploreGate.withPermit {
        // Most heard first; among the never heard, A→Z (not Z→A: «descending» went to the name too).
        val q = songQuery().sortEach(ItemQuery.PLAY_COUNT to true, ItemQuery.SORT_NAME to false).limit(limit).totalCount(true)
        if (kind == "genre") q.genreIds(id) else q.years(*decadeYears(id.toInt()))
        val r = api.items(q.build())
        r.items.map { it.toSong() } to r.totalRecordCount
    }

    private fun coversOf(songs: List<Song>) = songs.mapNotNull { it.artwork }.distinctBy { it.itemId }.take(4)

    /**
     * Each song's genre as Apple Music gives it (3.12.0, [com.rubengb.kalena.data.genres.AppleGenres]),
     * set by the container; songs not looked at yet keep the file's.
     */
    @Volatile var appleSongGenres: (suspend () -> Map<String, String>)? = null

    /** A song as Buscar's genres need it: small, so a whole library fits ([liteSongs]). */
    @kotlinx.serialization.Serializable
    private class LiteSong(
        val id: String, val name: String, val plays: Int, val fileGenre: String?, val artwork: com.rubengb.kalena.domain.model.ArtworkRef?, val year: Int?,
        // For the search that forgives mistakes and for going on by itself (3.19.20).
        val artists: List<com.rubengb.kalena.domain.model.ArtistRef>, val albumArtist: String?, val album: String?, val albumId: String?,
        val favorite: Boolean, val lastPlayed: Long,
    )

    /** Every song, light (kept half an hour); [liteGeneration] grows when signing out, so a late read is not kept. */
    @Volatile private var lite: Pair<Long, List<LiteSong>>? = null
    @Volatile private var liteGeneration = 0
    private val liteLock = kotlinx.coroutines.sync.Mutex()

    /** Signing out or changing server. */
    fun forgetLiteSongs() { liteGeneration++; lite = null; names = null; liteFile?.let { f -> runCatching { f.delete() } }; shownHome = null }

    private suspend fun liteSongs(maxAgeMs: Long = 30 * 60_000L): List<LiteSong> = liteLock.withLock {
        lite?.takeIf { System.currentTimeMillis() - it.first < maxAgeMs }?.let { return@withLock it.second }
        val generation = liteGeneration
        val all = withContext(kotlinx.coroutines.Dispatchers.Default) {
            api.items(query().types(ItemQuery.AUDIO).recursive().fields(ItemQuery.F_GENRES).images(listOf("Primary")).set("enableTotalRecordCount", "false").limit(200000).build())
                .items.map { d ->
                    val s = d.toSong()
                    LiteSong(
                        d.id, d.name.orEmpty(), d.userData?.playCount ?: 0, d.genres?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }, s.artwork, d.productionYear,
                        s.artists, s.albumArtist, s.album, s.albumId, s.isFavorite, ms(d.userData?.lastPlayedDate),
                    )
                }
        }
        if (generation == liteGeneration) {
            lite = System.currentTimeMillis() to all
            keepLite(all)
            // Signed out while it was being written.
            if (generation != liteGeneration) liteFile?.let { f -> runCatching { f.delete() } }
        }
        all
    }

    /** Where the light list stays between one opening of Kalena and the next (3.19.20); set by the container. */
    @Volatile var liteFile: java.io.File? = null

    @kotlinx.serialization.Serializable
    private class KeptLite(val user: String, val at: Long, val songs: List<LiteSong>)

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private suspend fun keepLite(songs: List<LiteSong>) {
        val file = liteFile ?: return
        val user = session.activeSession()?.userId ?: return
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val tmp = java.io.File(file.parentFile, file.name + ".tmp")
                java.util.zip.GZIPOutputStream(tmp.outputStream().buffered()).use { out ->
                    LITE_JSON.encodeToStream(KeptLite.serializer(), KeptLite(user, System.currentTimeMillis(), songs), out)
                }
                tmp.renameTo(file)
            } catch (_: java.io.IOException) {
                // Read from Jellyfin the next time.
            }
        }
    }

    /** The light list as it is on the phone (in memory, else its file), without asking Jellyfin; null: none. */
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private suspend fun keptLite(): Pair<Long, List<LiteSong>>? {
        lite?.let { return it }
        val file = liteFile ?: return null
        val generation = liteGeneration
        val kept = withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                if (!file.exists()) null
                else java.util.zip.GZIPInputStream(file.inputStream().buffered()).use { LITE_JSON.decodeFromStream(KeptLite.serializer(), it) }
            } catch (_: Exception) {
                null
            }
        }?.takeIf { it.user == session.activeSession()?.userId } ?: return null
        return liteLock.withLock {
            lite ?: (kept.at to kept.songs).also { if (generation == liteGeneration) lite = it }
        }
    }

    /**
     * The songs of each genre: Apple Music's genre of the song, else the file's first one, named
     * as Apple names it in Spain and, if one of Apple's genres differs only in capitals, as that one.
     */
    private suspend fun songsByGenre(): Map<String, List<LiteSong>> {
        val apple = runCatching { appleSongGenres?.invoke() }.getOrNull().orEmpty()
        val songs = liteSongs()
        return withContext(kotlinx.coroutines.Dispatchers.Default) {
            val names = apple.values.toSet().associateBy { it.lowercase() }
            songs.groupBy { s -> genreOf(s, apple, names) ?: "" }.filterKeys { it.isNotEmpty() }
        }
    }

    private fun genreOf(s: LiteSong, apple: Map<String, String>, names: Map<String, String>): String? = apple[s.id] ?: s.fileGenre?.let { f ->
        val g = com.rubengb.kalena.data.genres.AppleGenres.spanish(f)
        names[g.lowercase()] ?: g.replaceFirstChar { it.uppercaseChar() }
    }

    /**
     * What goes on after [last] (what has just sounded, the latest at the end), chosen for the user
     * ([KeepGoing], 3.19.20). Empty when there is nothing to choose from.
     */
    suspend fun keepGoing(last: List<String>, not: Set<String>, playlists: Collection<Set<String>>, heard: Map<String, Long>, skips: Map<String, Int>, count: Int, mayReadLibrary: Boolean = true): List<Song> {
        val seed = last.lastOrNull() ?: return emptyList()
        // The copy on the phone will do, even some days old. The whole library is only read with Wi-Fi, and
        // on the side: the music does not wait for it (nor pays for it with mobile data).
        val kept = keptLite()
        if (mayReadLibrary && (kept == null || System.currentTimeMillis() - kept.first > 12 * 3_600_000L)) {
            background.launch { runCatching { liteSongs() } }
        }
        val songs = kept?.second ?: return emptyList()
        val apple = runCatching { appleSongGenres?.invoke() }.getOrNull().orEmpty()
        val alike = try {
            instantMix(seed).map { it.id }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val ids = withContext(kotlinx.coroutines.Dispatchers.Default) {
            val genreNames = apple.values.toSet().associateBy { it.lowercase() }
            val pool = songs.map { s ->
                KeepGoing.Candidate(s.id, s.name, s.artists.map { it.id ?: it.name }.ifEmpty { listOfNotNull(s.albumArtist) }, genreOf(s, apple, genreNames), s.year, s.plays, favorites.overrides.value[s.id] ?: s.favorite)
            }
            val when_ = HashMap<String, Long>()
            songs.forEach { if (it.lastPlayed > 0) when_[it.id] = it.lastPlayed }
            heard.forEach { (id, t) -> when_.merge(id, t, ::maxOf) }
            KeepGoing.pick(pool, last, not, KeepGoing.Taste(playlists, alike, when_, skips), System.currentTimeMillis(), count, kotlin.random.Random.Default)
        }
        return songsByIds(ids)
    }

    private fun mostHeard(songs: List<LiteSong>) = songs.sortedWith(compareByDescending<LiteSong> { it.plays }.thenBy { it.name.lowercase() })

    /** Four different covers among the most heard. */
    private fun coversOfLite(songs: List<LiteSong>) = songs.mapNotNull { it.artwork }.distinctBy { it.itemId }.take(4)

    /** The library's genres with most songs ([max]), each with four covers of what is heard most in it. */
    suspend fun exploreGenres(max: Int = 12): List<ExploreItem> =
        songsByGenre().entries.sortedByDescending { it.value.size }.take(max).map { (name, songs) ->
            ExploreItem("genre", name, name, coversOfLite(mostHeard(songs).take(12)), songs.size)
        }

    /** The albums of the songs heard most, most heard first ([com.rubengb.kalena.data.genres.AppleGenres] begins with them). */
    override suspend fun mostHeardAlbumIds(): List<String> =
        api.items(songQuery().sort(ItemQuery.PLAY_COUNT, descending = true).filters("IsPlayed").limit(500).build()).items.mapNotNull { it.albumId }.distinct()

    /** All the songs of a genre or decade, most heard first («Ver todas», 3.12.5): the ids, so the order stays while they are read. */
    suspend fun exploreSongIds(kind: String, id: String): List<String> {
        val songs = if (kind == "genre") songsByGenre()[id].orEmpty() else id.toInt().let { d -> liteSongs().filter { it.year in d until d + 10 } }
        return withContext(kotlinx.coroutines.Dispatchers.Default) { mostHeard(songs).map { it.id } }
    }

    /** A library album's songs with the file's first genre, for [com.rubengb.kalena.data.genres.AppleGenres]. */
    override suspend fun albumSongsGenres(albumId: String): List<com.rubengb.kalena.data.genres.GenreSong> = api.items(
        query().parent(albumId).types(ItemQuery.AUDIO).recursive().fields(ItemQuery.F_GENRES).set("enableImages", "false").userData(false).limit(1000).build()
    ).items.map { com.rubengb.kalena.data.genres.GenreSong(it.id, it.name.orEmpty(), it.parentIndexNumber, it.indexNumber, it.genres?.firstOrNull(), it.genres.orEmpty()) }

    /** The decades the library has music of (5 songs or more), newest first. */
    suspend fun exploreDecades(): List<ExploreItem> = coroutineScope {
        val now = java.time.Year.now().value / 10 * 10
        (now downTo 1920 step 10).map { start ->
            async {
                runCatching {
                    val (songs, count) = exploreSongs("decade", start.toString(), 12)
                    val label = DecadePick(start, emptyList()).label // «Los 2010», «Los 90», as Inicio.
                    ExploreItem("decade", start.toString(), label, coversOf(songs), count)
                }.getOrNull()
            }
        }.awaitAll().filterNotNull().filter { it.count >= 5 }
    }

    /** A genre's or decade's page: its 10 most heard songs, and the albums and artists of what is heard most in it. */
    suspend fun explorePage(kind: String, id: String): ExplorePage = coroutineScope {
        val (top, count) = if (kind == "genre") {
            // 3.12.0: the genre's songs as Apple Music gives them (id = the genre's name).
            val songs = songsByGenre()[id].orEmpty()
            songsByIds(mostHeard(songs).take(60).map { it.id }) to songs.size
        } else exploreSongs(kind, id, 60)
        val albumIds = top.mapNotNull { it.albumId }.distinct().take(12)
        val artistIds = top.flatMap { it.artists.mapNotNull { a -> a.id } }.distinct().take(12)
        val albums = async {
            runCatching { if (albumIds.isEmpty()) emptyList() else api.items(query().ids(albumIds).images().build()).items.map { it.toAlbum() }.sortedBy { albumIds.indexOf(it.id) } }.getOrDefault(emptyList())
        }
        val artists = async {
            runCatching { if (artistIds.isEmpty()) emptyList() else api.items(query().ids(artistIds).images().build()).items.map { it.toArtist() }.sortedBy { artistIds.indexOf(it.id) } }.getOrDefault(emptyList())
        }
        ExplorePage(top.take(10), albums.await(), artists.await(), count, all = top)
    }

    suspend fun songsByIds(ids: List<String>): List<Song> {
        if (ids.isEmpty()) return emptyList()
        val result = mutableMapOf<String, Song>()
        ids.distinct().chunked(150).forEach { chunk ->
            api.items(songQuery().ids(chunk).build()).items.forEach { result[it.id] = it.toSong() }
        }
        return ids.mapNotNull { result[it] }
    }

    // ---- Android Auto browsing helpers

    suspend fun librarySongsRecent(): List<Song> =
        api.items(songQuery().sort(ItemQuery.DATE_PLAYED, descending = true).filters("IsPlayed").limit(100).build())
            .items.map { it.toSong() }

    suspend fun recentAlbumsForBrowse(): List<Album> =
        api.items(
            query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.DATE_CREATED, descending = true)
                .limit(100).images().build()
        ).items.map { it.toAlbum() }

    /** The album artists A–Z, a page at a time, and how many there are (the watch's library, 1.8.0). */
    suspend fun albumArtistsPage(start: Int, limit: Int): Pair<List<Artist>, Int> =
        api.albumArtists(query().sort(ItemQuery.SORT_NAME).page(start, limit).build()).let { r -> r.items.map { it.toArtist() } to r.totalRecordCount }

    /** The albums A–Z, a page at a time, and how many there are (the watch's library, 1.8.0). */
    suspend fun albumsPage(start: Int, limit: Int): Pair<List<Album>, Int> =
        api.items(query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.SORT_NAME).page(start, limit).build())
            .let { r -> r.items.map { it.toAlbum() } to r.totalRecordCount }

    /**
     * Galaxy's Biblioteca widgets (Jorge, 30-dic): the newest albums and how many there are, some album artists with
     * their photo and how many, and how many songs. Asked once per opening of Kalena (kept in memory).
     */
    suspend fun libraryOverview(): LibraryOverview = overview?.takeIf { System.currentTimeMillis() - overviewAt < 10 * 60_000L } ?: coroutineScope {
        val albums = async { api.items(query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.DATE_CREATED, descending = true).page(0, 8).totalCount(true).images().build()) }
        val artists = async { api.albumArtists(query().sort(ItemQuery.PLAY_COUNT, descending = true).page(0, 8).totalCount(true).images().build()) }
        val songs = async { api.items(query().types(ItemQuery.AUDIO).recursive().page(0, 1).totalCount(true).build()) }
        val a = albums.await(); val ar = artists.await(); val so = songs.await()
        val artistDtos = ar.items.filter { it.toArtist().artwork != null }.take(5)
        // Kept on disk too, so the widgets come at once on the next opening (Jorge, 1-ene: grey boxes at first).
        runCatching {
            cache.put(OVERVIEW_KEY, itemListSerializer,
                listOf(BaseItemDto(id = OVERVIEW_COUNTS, childCount = a.totalRecordCount, albumCount = ar.totalRecordCount, songCount = so.totalRecordCount)) +
                    a.items.map { it.copy(type = OVERVIEW_ALBUM) } + artistDtos.map { it.copy(type = OVERVIEW_ARTIST) })
        }
        LibraryOverview(a.items.map { it.toAlbum() }, a.totalRecordCount, artistDtos.map { it.toArtist() }, ar.totalRecordCount, so.totalRecordCount)
    }.also { overview = it; overviewAt = System.currentTimeMillis() }

    /** The overview of the last opening of Kalena, from disk (null if there is none). */
    suspend fun savedOverview(): LibraryOverview? = overview ?: runCatching {
        val items = cache.get(OVERVIEW_KEY, itemListSerializer) ?: return null
        val counts = items.firstOrNull { it.id == OVERVIEW_COUNTS } ?: return null
        LibraryOverview(
            items.filter { it.type == OVERVIEW_ALBUM }.map { it.copy(type = ItemQuery.MUSIC_ALBUM).toAlbum() }, counts.childCount ?: 0,
            items.filter { it.type == OVERVIEW_ARTIST }.map { it.copy(type = "MusicArtist").toArtist() }, counts.albumCount ?: 0,
            counts.songCount ?: 0,
        )
    }.getOrNull()

    @Volatile private var overview: LibraryOverview? = null
    @Volatile private var overviewAt = 0L

    /** What the overview showed (before it is asked again: the widgets come at once). */
    fun keptOverview(): LibraryOverview? = overview

        suspend fun albumArtistsForBrowse(): List<Artist> =
        api.albumArtists(query().sort(ItemQuery.SORT_NAME).limit(500).images().build()).items.map { it.toArtist() }

    data class LibraryOverview(val albums: List<Album>, val albumCount: Int, val artists: List<Artist>, val artistCount: Int, val songCount: Int)

    /** An artist with the names of its albums and of the songs it sings («Fotos y logos de Apple Music»). */
    data class ArtistMusic(val artist: Artist, val albums: List<String>, val songs: List<String>)

    /**
     * Every artist, the album artists and the ones who only sing on others' songs (2.17.4), with
     * the names of their albums and up to 50 of their songs, to recognise them in Apple Music.
     */
    suspend fun artistsWithMusic(): List<ArtistMusic> {
        val images = listOf("Primary", "Backdrop", "Logo")
        val artists = LinkedHashMap<String, Artist>()
        api.albumArtists(query().sort(ItemQuery.SORT_NAME).limit(10000).images(images).build()).items
            .forEach { dto -> dto.toArtist().let { artists[it.id] = it } }
        api.artists(query().sort(ItemQuery.SORT_NAME).limit(20000).images(images).build()).items
            .forEach { dto -> dto.toArtist().let { if (it.id !in artists) artists[it.id] = it } }
        val albums = HashMap<String, MutableSet<String>>()
        // Names only: without pictures or play counts (lighter on a big library).
        api.items(query().types(ItemQuery.MUSIC_ALBUM).recursive().limit(20000).set("enableImages", "false").userData(false).build()).items.forEach { album ->
            val name = album.name ?: return@forEach
            album.albumArtists.orEmpty().mapNotNull { it.id }.forEach { albums.getOrPut(it) { linkedSetOf() } += name }
        }
        val songs = HashMap<String, MutableSet<String>>()
        api.items(query().types(ItemQuery.AUDIO).recursive().limit(50000).set("enableImages", "false").userData(false).build()).items.forEach { song ->
            val name = song.name ?: return@forEach
            song.artistItems.orEmpty().mapNotNull { it.id }.forEach { id ->
                val mine = songs.getOrPut(id) { linkedSetOf() }
                if (mine.size < 50) mine += name
            }
        }
        return artists.values.map { ArtistMusic(it, albums[it.id].orEmpty().toList(), songs[it.id].orEmpty().toList()) }
    }

    /** Every album A–Z with its cover and artists («Revisar la biblioteca»). */
    override suspend fun allAlbums(): List<Album> =
        api.items(query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.SORT_NAME).limit(20000).images().userData(false).build()).items.map { it.toAlbum() }

    /** Every song with whether Jellyfin has its lyrics, without pictures («Revisar la biblioteca»). */
    suspend fun allSongsBare(): List<Song> =
        api.items(query().types(ItemQuery.AUDIO).recursive().limit(50000).set("enableImages", "false").userData(false).build()).items.map { it.toSong() }

    private fun ms(iso: String?): Long = iso?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L
    private fun playlistEntry(p: Playlist) = LibraryEntry("playlist", p.id, p.name, p.songCount?.let { n -> if (n == 1) "1 canción" else "$n canciones" }.orEmpty(), p.artwork, p.localCoverPath, added = ms(p.dateCreated))

    /** [entries] with the playlists read again (one was changed: nothing else has to be asked for). */
    suspend fun withPlaylists(entries: List<LibraryEntry>): List<LibraryEntry> =
        (entries.filter { it.kind != "playlist" } + playlists().map(::playlistEntry)).also { cache.put(ENTRIES_KEY, ListSerializer(LibraryEntry.serializer()), it) }

    /** «Todo» of Biblioteca as it was last read (from the phone, never the server), or null. */
    suspend fun keptLibraryEntries(): List<LibraryEntry>? = cache.get(ENTRIES_KEY, ListSerializer(LibraryEntry.serializer()))

    /**
     * The albums, the album artists and the playlists, light, each with when it came in and when
     * something of it was last heard (Jellyfin keeps that only for songs: from the songs heard last).
     */
    suspend fun libraryEntries(): List<LibraryEntry> = coroutineScope {
        val albums = async { allAlbums() }
        val artists = async { api.albumArtists(query().sort(ItemQuery.SORT_NAME).limit(5000).images().build()).items.map { it.toArtist() } }
        val lists = async { playlists() }
        // Without it, still the library: only the order by «Recientes» knows less.
        val heardSongs = async {
            try { api.items(songQuery().sort(ItemQuery.DATE_PLAYED, descending = true).filters("IsPlayed").limit(RECENT_SONGS).build()).items }
            catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
        }
        val all = albums.await(); val who = artists.await(); val pl = lists.await(); val songs = heardSongs.await()
        withContext(kotlinx.coroutines.Dispatchers.Default) {
            val heard = HashMap<String, Long>()
            songs.forEach { s ->
                val at = ms(s.userData?.lastPlayedDate)
                (listOfNotNull(s.albumId) + (s.artistItems.orEmpty() + s.albumArtists.orEmpty()).mapNotNull { it.id }).forEach { heard.merge(it, at, ::maxOf) }
            }
            val theirs = HashMap<String, Int>()
            all.forEach { a -> a.artists.mapNotNull { it.id }.distinct().forEach { theirs.merge(it, 1, Int::plus) } }
            all.map { LibraryEntry("album", it.id, it.title, it.artistLine, it.artwork, added = ms(it.dateAdded), heard = heard[it.id] ?: 0L) } +
                who.map { a -> LibraryEntry("artist", a.id, a.name, theirs[a.id]?.let { n -> if (n == 1) "1 álbum" else "$n álbumes" }.orEmpty(), a.artwork, heard = heard[a.id] ?: 0L) } +
                pl.map(::playlistEntry)
        }.distinctBy { it.kind + it.id }.also { cache.put(ENTRIES_KEY, ListSerializer(LibraryEntry.serializer()), it) }
    }

    suspend fun artistAlbumsForBrowse(artistId: String): List<Album> =
        api.items(
            query().albumArtistIds(artistId).types(ItemQuery.MUSIC_ALBUM).recursive()
                .sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME, descending = true).limit(200).images().build()
        ).items.map { it.toAlbum() }

    suspend fun counts(): LibraryCounts {
        val c = api.itemCounts(uid())
        return LibraryCounts(songs = c.songCount, albums = c.albumCount, artists = c.artistCount)
    }

    // ---------------------------------------------------------------- Search

    /** The library's names, to find what is written with a mistake ([com.rubengb.kalena.data.search.SearchIndex]). */
    private class Names(
        val from: Any,
        val songs: com.rubengb.kalena.data.search.SearchIndex,
        val albums: com.rubengb.kalena.data.search.SearchIndex,
        val artists: com.rubengb.kalena.data.search.SearchIndex,
    )
    @Volatile private var names: Names? = null
    private val namesLock = kotlinx.coroutines.sync.Mutex()

    /** What goes on with nobody waiting for it. */
    private val background = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)

    /**
     * Buscar is opened: the names are made ready while the user begins to write; first those kept on
     * the phone, then, if they are half an hour old, those in Jellyfin. [ready] each time there are some.
     */
    suspend fun warmSearch(ready: () -> Unit = {}) {
        try {
            var before = names
            if (keptLite() != null && searchNames() !== before) { before = names; ready() }
            liteSongs()
            if (searchNames() !== before) ready()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // Without them, what Jellyfin finds.
        }
    }

    /** From the songs already read, however old (never waits for the server); null: not read yet. */
    private suspend fun searchNames(): Names? {
        val songs = lite?.second ?: return null
        names?.takeIf { it.from === songs }?.let { return it }
        return namesLock.withLock {
            names?.takeIf { it.from === songs }?.let { return@withLock it }
            withContext(kotlinx.coroutines.Dispatchers.Default) {
                val artistPlays = HashMap<String, Int>()
                val artistNames = LinkedHashMap<String, String>()
                val albumPlays = HashMap<String, Int>()
                val albums = LinkedHashMap<String, Pair<String, String>>()
                songs.forEach { s ->
                    s.artists.forEach { a -> a.id?.let { artistNames.putIfAbsent(it, a.name); artistPlays.merge(it, s.plays, Int::plus) } }
                    if (s.albumId != null && s.album != null) {
                        albums.putIfAbsent(s.albumId, s.album to (s.albumArtist ?: s.artists.firstOrNull()?.name.orEmpty()))
                        albumPlays.merge(s.albumId, s.plays, Int::plus)
                    }
                }
                fun item(id: String, name: String, extra: String, plays: Int) = com.rubengb.kalena.data.search.SearchIndex.Item(id, name, extra, plays)
                Names(
                    songs,
                    com.rubengb.kalena.data.search.SearchIndex(songs.map { s -> item(s.id, s.name, (s.artists.map { it.name } + listOfNotNull(s.album)).joinToString(" "), s.plays) }),
                    com.rubengb.kalena.data.search.SearchIndex(albums.map { (id, a) -> item(id, a.first, a.second, albumPlays[id] ?: 0) }),
                    com.rubengb.kalena.data.search.SearchIndex(artistNames.map { (id, n) -> item(id, n, "", artistPlays[id] ?: 0) }),
                )
            }.also { if (lite?.second === songs) names = it }
        }
    }

    /**
     * What [term] finds in the library (3.19.20): what Jellyfin finds, as always (also what came in a
     * moment ago), and what the names kept on the phone find, which forgive mistakes and put artist
     * and title together; the likeliest first.
     */
    suspend fun search(term: String): SearchResults = coroutineScope {
        val server = async { searchServer(term) }
        // Never waits for them: until they are ready, what Jellyfin finds.
        val names = names ?: run {
            background.launch { runCatching { if (keptLite() != null) searchNames() } }
            return@coroutineScope server.await()
        }
        val t = term.trim()
        val (songHits, albumHits, artistHits) = withContext(kotlinx.coroutines.Dispatchers.Default) {
            Triple(names.songs.search(t, SEARCH_LIMIT), names.albums.search(t, SEARCH_LIMIT), names.artists.search(t, SEARCH_LIMIT))
        }
        val found = server.await()
        // What Jellyfin did not find is read by its id; without it, what there is.
        suspend fun <T> missing(hits: List<com.rubengb.kalena.data.search.SearchIndex.Hit>, have: List<String>, read: suspend (List<String>) -> List<T>): List<T> {
            val ids = hits.map { it.id } - have.toSet()
            if (ids.isEmpty()) return emptyList()
            return try { read(ids) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
        }
        val songs = async { found.songs + missing(songHits, found.songs.map { it.id }, ::songsByIds) }
        val albums = async { found.albums + missing(albumHits, found.albums.map { it.id }) { ids -> api.items(query().ids(ids).images().build()).items.map { it.toAlbum() } } }
        val artists = async { found.artists + missing(artistHits, found.artists.map { it.id }) { ids -> api.items(query().ids(ids).images().build()).items.map { it.toArtist() } } }
        val kept = try { keptPlaylists().orEmpty() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { emptyList() }
        val listIndex = com.rubengb.kalena.data.search.SearchIndex(kept.map { com.rubengb.kalena.data.search.SearchIndex.Item(it.id, it.name) })

        val rankedSongs = withServer(t, songHits, found.songs.map { com.rubengb.kalena.data.search.SearchIndex.Item(it.id, it.title, it.artistLine) })
        val rankedAlbums = withServer(t, albumHits, found.albums.map { com.rubengb.kalena.data.search.SearchIndex.Item(it.id, it.title, it.artistLine) })
        val rankedArtists = withServer(t, artistHits, found.artists.map { com.rubengb.kalena.data.search.SearchIndex.Item(it.id, it.name) })
        val rankedLists = withServer(t, listIndex.search(t, 10), found.playlists.map { com.rubengb.kalena.data.search.SearchIndex.Item(it.id, it.name) })
        val artistsFound = artists.await()
        val allArtists = inOrder(artistsFound, rankedArtists) { it.id }
            .groupBy { it.name.trim().lowercase() }.values.map { same -> same.firstOrNull { it.artwork != null } ?: same.first() }
        val topSong = rankedSongs.firstOrNull()
        val topArtist = rankedArtists.firstOrNull()?.takeIf { a -> topSong == null || (a.score >= topSong.score && a.guessed == topSong.guessed) || (topSong.guessed && !a.guessed) }
            ?.let { hit -> artistsFound.firstOrNull { it.id == hit.id }?.name?.trim()?.lowercase() }
            ?.let { name -> allArtists.firstOrNull { it.name.trim().lowercase() == name } }
        SearchResults(
            t,
            inOrder(songs.await(), rankedSongs) { it.id }.take(SEARCH_LIMIT),
            inOrder(albums.await(), rankedAlbums) { it.id }.take(SEARCH_LIMIT),
            allArtists.take(SEARCH_LIMIT),
            inOrder((found.playlists + kept).distinctBy { it.id }, rankedLists) { it.id }.take(10),
            // Names made only of signs («!!!»): Jellyfin's, by the rule there was.
            topArtist, ranked = rankedArtists.isNotEmpty() && com.rubengb.kalena.data.search.SearchIndex.fold(t).isNotEmpty(),
        )
    }

    /**
     * [hits] with what only Jellyfin found ([server]: come in a moment ago, or in a script of its own),
     * each in its place: it has what was written in it, so it goes before any guess.
     */
    private fun withServer(term: String, hits: List<com.rubengb.kalena.data.search.SearchIndex.Hit>, server: List<com.rubengb.kalena.data.search.SearchIndex.Item>): List<com.rubengb.kalena.data.search.SearchIndex.Hit> {
        val known = hits.filter { !it.guessed }.mapTo(HashSet()) { it.id }
        val only = server.filter { it.id !in known }
        val scored = com.rubengb.kalena.data.search.SearchIndex(only).search(term, only.size).associateBy { it.id }
        val theirs = only.map { com.rubengb.kalena.data.search.SearchIndex.Hit(it.id, scored[it.id]?.score ?: com.rubengb.kalena.data.search.SearchIndex.WHOLE_PART, guessed = false) }
        val ids = only.mapTo(HashSet()) { it.id }
        val all = hits.filter { it.id !in ids } + theirs
        val sure = all.count { !it.guessed }
        return (if (sure >= com.rubengb.kalena.data.search.SearchIndex.ENOUGH) all.filter { !it.guessed } else all)
            .sortedWith(compareBy<com.rubengb.kalena.data.search.SearchIndex.Hit> { it.guessed }.thenByDescending { it.score })
    }

    private fun <T> inOrder(all: List<T>, hits: List<com.rubengb.kalena.data.search.SearchIndex.Hit>, id: (T) -> String): List<T> {
        val byId = all.associateBy(id)
        return hits.mapNotNull { byId[it.id] }
    }

    private suspend fun searchServer(term: String): SearchResults = coroutineScope {
        val t = term.trim()
        val songs = async { api.items(songQuery().search(t).limit(12).build()).items.map { it.toSong() } }
        val albums = async {
            api.items(query().types(ItemQuery.MUSIC_ALBUM).recursive().search(t).limit(12).images().build()).items.map { it.toAlbum() }
        }
        // Each artist once, with the photo when Jellyfin has two entries for one name (as Windows).
        val artists = async {
            api.artists(query().search(t).limit(12).images().build()).items.map { it.toArtist() }
                .distinctBy { it.id }
                .groupBy { it.name.trim().lowercase() }.values
                .map { same -> same.firstOrNull { it.artwork != null } ?: same.first() }
        }
        val playlists = async {
            val covers = settings.current.localPlaylistCovers
            api.items(query().types(ItemQuery.PLAYLIST).recursive().search(t).limit(10).images().build()).items.map { it.toPlaylist(covers) }
        }
        SearchResults(t, songs.await(), albums.await(), artists.await(), playlists.await())
    }

    /**
     * Songs whose title Jellyfin finds for [term], more of them than Buscar shows: identifying a
     * song looks for the user's own copy among them (3.6.12).
     */
    suspend fun songsTitled(term: String, limit: Int = 50): List<Song> =
        api.items(songQuery().search(term.trim()).limit(limit).build()).items.map { it.toSong() }

    // ---------------------------------------------------------------- Favourites

    suspend fun setFavorite(itemId: String, favorite: Boolean): Outcome<Unit> {
        val previous = favorites.overrides.value[itemId]
        favorites.set(itemId, favorite)
        val result = outcome {
            if (favorite) api.markFavorite(itemId, uid()) else api.unmarkFavorite(itemId, uid())
            Unit
        }
        if (result is Outcome.Failure) {
            if (previous == null) favorites.setAll(mapOf(itemId to !favorite)) else favorites.set(itemId, previous)
        }
        return result
    }

    suspend fun invalidate() {
        cache.clear(keep = setOf(ENTRIES_KEY, OVERVIEW_KEY))
        fallbackCovers.clear()
        heardKept = null
        fileInfoCache.evictAll()
    }

    // ---------------------------------------------------------------- Helpers

    private fun <T> cachedDetail(
        key: String,
        load: suspend () -> List<BaseItemDto>,
        map: (List<BaseItemDto>) -> T,
    ): Flow<Outcome<T>> = flow {
        val cached = cache.get(key, itemListSerializer)
        if (!cached.isNullOrEmpty()) emit(Outcome.Success(map(cached)))
        val fresh = outcome { load() }
        when (fresh) {
            is Outcome.Success -> {
                cache.put(key, itemListSerializer, fresh.value)
                emit(Outcome.Success(map(fresh.value)))
            }
            is Outcome.Failure -> emit(fresh)
        }
    }

    companion object {
        const val MAX_QUEUE = 500
        const val MIX_SIZE = 100
        private const val SEARCH_LIMIT = 12
        private val LITE_JSON = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        // «Recientes» of albums and artists: how many songs heard last decide the order, and how many lead.
        private const val RECENT_SONGS = 400
        private const val RECENT_HEAD = 200
        private const val HOME_KEY = "home"
        private const val PLAYLISTS_KEY = "playlists"
        /** «Todo» of Biblioteca: its last copy stays until it is read again (or the session is closed). */
        const val ENTRIES_KEY = "library-entries"
        private const val MORE_MARKER = "__more__"
        private const val SIMILAR_MARKER = "__similar__"
        const val OVERVIEW_KEY = "library-overview"
        private const val OVERVIEW_COUNTS = "__overview_counts__"
        private const val OVERVIEW_ALBUM = "__overview_album__"
        private const val OVERVIEW_ARTIST = "__overview_artist__"
        /** Up to this many songs, an album counts as short (for «Álbumes parecidos»). */
        const val SHORT_ALBUM = 8

        fun summarizeQuality(files: List<FileAudioInfo?>): AlbumQuality? {
            val known = files.filterNotNull()
            if (known.isEmpty()) return null
            val complete = known.size == files.size
            val atmos = known.any { it.spatial == com.rubengb.kalena.domain.model.SpatialFormat.DOLBY_ATMOS }
            val labels = known.mapNotNull { AudioQualityFormatter.compactLabel(it, null) }.distinct()
            if (complete && labels.size == 1) return AlbumQuality(labels.first(), null, atmos, file = known.first())
            val allLossless = complete && known.all { AudioQualityFormatter.isLossless(it.codec) == true }
            val allHiRes = complete && known.all { AudioQualityFormatter.isHiRes(it) }
            val label = when {
                allHiRes -> "Hi-Res Lossless"
                allLossless -> "Lossless"
                else -> "Calidad mixta"
            }
            return AlbumQuality(label, "Las pistas del álbum tienen formatos o resoluciones distintas.", atmos, allHiRes = allHiRes, allLossless = allLossless)
        }
    }
}

/**
 * The card of [artistId] that this person can open: that one, or, when Jellyfin answers «not
 * found», another card with the same name (one per library, see [LibraryRepository.artist]).
 */
internal suspend fun openableArtist(
    artistId: String,
    open: suspend (String) -> BaseItemDto,
    /** The card as lists show it (they do even when it cannot be opened). */
    listed: suspend (String) -> BaseItemDto?,
    named: suspend (String) -> List<BaseItemDto>,
): BaseItemDto = try {
    open(artistId)
} catch (e: HttpException) {
    if (e.code() != 404) throw e
    val card = listed(artistId) ?: throw e
    val name = card.name ?: throw e
    named(name)
        .filter { it.id != artistId && it.name.equals(name, ignoreCase = true) }
        .firstNotNullOfOrNull { other ->
            try {
                open(other.id)
            } catch (again: HttpException) {
                if (again.code() != 404) throw again
                null
            }
        }
        // No card of theirs this person can open (Rubén, 15-oct: Lola Indigo's only card was
        // in a library his user cannot open, her songs and albums in his): the card as lists show
        // it, so the page opens with them instead of «no longer exists».
        ?: card
}

/** Songs in an artist's «Canciones»: five columns of four (as in Apple Music). */
private const val TOP_SONGS = 20

/** [source] followed by [this] (when there is one), so it can be reloaded where it is. */
private fun <S : androidx.paging.PagingSource<*, *>> PagingReloader?.tracking(source: S): S = this?.track(source) ?: source
