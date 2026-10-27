package com.rubengb.kalena.data.repository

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
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import retrofit2.HttpException

/** Inicio's «Un día como hoy»: the library's dated albums, as asked for on [date] (ISO). */
@Serializable
internal data class DatedAlbumsCache(val date: String, val items: List<BaseItemDto>)

@Serializable
internal data class HomeCache(
    val recent: List<BaseItemDto> = emptyList(),
    val recentArtists: List<BaseItemDto> = emptyList(),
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
)

/** An artist's page as Jellyfin gave it, kept on the phone like albums and playlists (27-oct). */
@Serializable
internal data class ArtistItems(
    val artist: BaseItemDto,
    val top: List<BaseItemDto> = emptyList(),
    val latest: BaseItemDto? = null,
    /** Their newest releases (the first full album among them is the one shown). */
    val newest: List<BaseItemDto> = emptyList(),
    val own: List<BaseItemDto> = emptyList(),
    val appears: List<BaseItemDto> = emptyList(),
    val similar: List<BaseItemDto> = emptyList(),
)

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
) {
    private val fileInfoCache = LruCache<String, FileAudioInfo>(200)
    private val itemListSerializer = ListSerializer(BaseItemDto.serializer())

    /**
     * The album, artist and playlist pages last shown, ready to draw: opening one again shows it
     * from the first frame, with no loading page in between (Rubén, 27-oct: «si una página ya está
     * cargada una vez no debería cargar cada vez que entras»), while Jellyfin is asked again. Each
     * goes with the disk cache's [JsonDiskCache.generation]: after an edit or a change in Jellyfin
     * clears it, the copies made before are not shown.
     */
    private val shown = LruCache<String, Pair<Int, Any>>(SHOWN_PAGES)

    private fun show(key: String, page: Any) {
        shown.put(key, cache.generation to page)
    }

    private inline fun <reified T> kept(key: String): T? =
        shown.get(key)?.takeIf { it.first == cache.generation }?.second as? T

    fun keptAlbum(albumId: String): AlbumDetail? = kept("album:$albumId")
    fun keptArtist(artistId: String): ArtistDetail? = kept("artist:$artistId")
    fun keptPlaylist(playlistId: String): PlaylistDetail? = kept("playlist:$playlistId")

    /** Each album's genre as Apple Music has it (set by the app: [com.rubengb.kalena.data.artwork.AppleGenres]). */
    var albumGenres: () -> Map<String, String> = { emptyMap() }

    private fun uid(): String = session.activeSession()?.userId ?: throw AppException(AppError.SessionExpired)
    private fun query() = ItemQuery(uid())

    private fun songQuery() = query().types(ItemQuery.AUDIO).recursive().fields(*ItemQuery.SONG_FIELDS).images()

    // ---------------------------------------------------------------- Home

    fun homeFeed(): Flow<Outcome<HomeFeed>> = flow {
        val cached = cache.get(HOME_KEY, HomeCache.serializer())
        if (cached != null) emit(Outcome.Success(cached.toFeed()))
        val fresh = outcome { fetchHome() }
        if (fresh is Outcome.Success) cache.put(HOME_KEY, HomeCache.serializer(), fresh.value)
        emit(
            when (fresh) {
                is Outcome.Success -> Outcome.Success(fresh.value.toFeed())
                is Outcome.Failure -> fresh
            }
        )
    }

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
                        .limit(20).images().build()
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
        val genres = async { safe { api.musicGenres(query().sort(ItemQuery.SORT_NAME).limit(500).build()).items } }
        val forgotten = async {
            safe { api.items(songQuery().sort(ItemQuery.DATE_PLAYED).filters("IsPlayed").limit(200).build()).items }
        }
        val undiscovered = async {
            safe { api.items(songQuery().sort(ItemQuery.RANDOM).filters("IsUnplayed").limit(150).build()).items }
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
        val all = listOf(recentItems, added.await(), favSongs.await(), favAlbums.await(), playlists.await(), most.await(), rediscover.await())
        val error = firstError
        if (all.all { it.isEmpty() } && error != null) throw error
        HomeCache(
            recent = recentItems,
            recentArtists = recentArtists,
            added = all[1],
            favoriteSongs = all[2],
            favoriteAlbums = all[3],
            playlists = all[4],
            mostPlayed = all[5],
            rediscover = all[6],
            genres = genres.await(),
            forgotten = forgotten.await(),
            undiscovered = undiscovered.await(),
        )
    }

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

    private fun HomeCache.toFeed(): HomeFeed {
        val covers = settings.current.localPlaylistCovers
        val recentSongs = recent.map { it.toSong() }
        val recentAlbums = albumsOf(recentSongs, 16)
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
                add(SmartMix("favorites", "Tus favoritas al azar", "Tus canciones con corazón, mezcladas", MixSource.Favorites, art))
            }
        }

        // The moods from the albums' genres as Apple Music has them (2.46.0, Rubén: many songs have
        // the wrong genre in Jellyfin) once enough albums are known; before, from Jellyfin's genres.
        val appleGenres = albumGenres()
        val moods = if (appleGenres.size >= APPLE_MOODS_MIN) Mood.entries.mapNotNull { mood ->
            val ids = appleGenres.filterValues(mood::matches).keys.toList()
            if (ids.size < 2) null
            else SmartMix(
                key = "mood_${mood.name}",
                title = mood.title,
                subtitle = "",
                source = MixSource.Albums(ids, mood),
                mood = mood,
            )
        } else Mood.entries.mapNotNull { mood ->
            val matched = genres.filter { g -> g.name?.let(mood::matches) == true }
            if (matched.isEmpty()) null
            else SmartMix(
                key = "mood_${mood.name}",
                title = mood.title,
                subtitle = "",
                source = MixSource.Genres(matched.map { it.id }.take(40), mood),
                mood = mood,
            )
        }

        val recentAlbumIds = recentAlbums.map { it.id }.toSet()
        val forgottenAlbums = albumsOf(forgotten.map { it.toSong() }, 40).filter { it.id !in recentAlbumIds }.take(16)
        val undiscoveredAlbums = albumsOf(undiscovered.map { it.toSong() }, 16)

        val decade = randomAlbums.filter { (it.year ?: 0) >= 1900 }
            .groupBy { it.year!! / 10 * 10 }
            .filterValues { it.size >= 3 }
            .entries.shuffled().firstOrNull()
            ?.let { (start, albums) -> DecadePick(start, albums) }
        val decadeMix = decade?.let {
            SmartMix("decade_${it.startYear}", "Viaje a ${it.label.lowercase()}", "Canciones al azar de ${it.startYear} a ${it.startYear + 9}", MixSource.Decade(it.startYear), it.albums.mapNotNull { a -> a.artwork }.take(4))
        }

        return HomeFeed(
            quickAccess = quick,
            smartMixes = smart + listOfNotNull(decadeMix),
            moods = moods,
            forgotten = forgottenAlbums,
            undiscovered = undiscoveredAlbums,
            decade = decade,
            recentSongs = recentSongs.take(20),
            recentAlbums = recentAlbums,
            recentArtists = artists,
            recentlyAdded = added.map { it.toAlbum() },
            favoriteSongs = favoriteSongModels,
            favoriteAlbums = favoriteAlbumModels,
            playlists = playlistModels,
            mostPlayed = mostPlayedSongs,
            rediscover = randomAlbums.take(16),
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

    /**
     * Inicio's «Porque escuchaste…» (Inmersivo): albums Jellyfin finds similar to [albumId], without
     * that album itself.
     */
    suspend fun similarAlbums(albumId: String, limit: Int = 12): List<Album> =
        api.similar(albumId, query().types(ItemQuery.MUSIC_ALBUM).limit(limit + 1).images().build()).items
            .filter { it.id != albumId }
            .take(limit)
            .map { it.toAlbum() }

    /**
     * Every album of the library with its release date, for Inicio's «Un día como hoy» (Inmersivo).
     * Jellyfin cannot filter by day and month in any year, so they are asked for once a day and kept
     * on disk (only albums that have a release date are kept).
     */
    suspend fun datedAlbums(today: java.time.LocalDate): List<Album> {
        // One file, overwritten each day (not one per day piling up on the phone).
        cache.get(DATED_ALBUMS_KEY, DatedAlbumsCache.serializer())
            ?.takeIf { it.date == today.toString() }
            ?.let { return it.items.map { dto -> dto.toAlbum() } }
        val items = api.items(
            query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(ItemQuery.PREMIERE_DATE)
                .userData(false).limit(DATED_ALBUMS_MAX).images().build(),
        ).items.filter { it.premiereDate != null }
        cache.put(DATED_ALBUMS_KEY, DatedAlbumsCache.serializer(), DatedAlbumsCache(today.toString(), items))
        return items.map { it.toAlbum() }
    }

    /** Songs of a Sonora mix; Jellyfin does the random selection server-side. */
    /** These albums (Buscar's genres), in the order given; the ones gone from Jellyfin are left out. */
    suspend fun albumsByIds(ids: List<String>): List<Album> {
        if (ids.isEmpty()) return emptyList()
        val found = ids.chunked(IDS_PER_QUERY).flatMap { chunk ->
            api.items(query().ids(chunk).types(ItemQuery.MUSIC_ALBUM).recursive().images().build()).items.map { it.toAlbum() }
        }.associateBy { it.id }
        return ids.mapNotNull(found::get)
    }

    /** Songs of these albums at random (a genre of Buscar played shuffled). */
    suspend fun albumsSongsShuffled(albumIds: List<String>, limit: Int = MIX_SIZE * 2): List<Song> {
        if (albumIds.isEmpty()) return emptyList()
        val picked = albumIds.shuffled().take(IDS_PER_QUERY)
        return api.items(songQuery().albumIds(*picked.toTypedArray()).sort(ItemQuery.RANDOM).limit(limit).build()).items.map { it.toSong() }
    }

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
        is MixSource.Albums -> albumsSongsShuffled(source.ids, MIX_SIZE)
        is MixSource.Decade -> api.items(
            songQuery().years(*(source.startYear until source.startYear + 10).toList().toIntArray()).sort(ItemQuery.RANDOM).limit(MIX_SIZE).build()
        ).items.map { it.toSong() }
    }

    // ---------------------------------------------------------------- Library lists (paged)

    private val pagingConfig = PagingConfig(pageSize = 60, prefetchDistance = 30, initialLoadSize = 60, enablePlaceholders = false)

    fun songsPager(sort: SongSort, filter: LibraryFilter): Flow<PagingData<Song>> = Pager(pagingConfig) {
        ItemsPagingSource(
            fetch = { start, limit -> api.items(songListQuery(sort, filter).page(start, limit).build()) },
            map = { it.toSong() },
        )
    }.flow

    private fun songListQuery(sort: SongSort, filter: LibraryFilter): ItemQuery =
        songQuery().sort(*sort.sortBy, descending = sort.descending).applyFilter(filter)

    fun albumsPager(sort: AlbumSort, filter: LibraryFilter): Flow<PagingData<Album>> = Pager(pagingConfig) {
        ItemsPagingSource(
            fetch = { start, limit ->
                api.items(
                    query().types(ItemQuery.MUSIC_ALBUM).recursive().sort(*sort.sortBy, descending = sort.descending)
                        .images().applyFilter(filter).page(start, limit).build()
                )
            },
            map = { it.toAlbum() },
        )
    }.flow

    fun artistsPager(sort: ArtistSort, filter: LibraryFilter): Flow<PagingData<Artist>> = Pager(pagingConfig) {
        ItemsPagingSource(
            fetch = { start, limit ->
                val q = query().sort(*sort.sortBy, descending = sort.descending).images().page(start, limit)
                if (filter.search.isNotBlank()) q.search(filter.search.trim())
                if (filter.favoritesOnly) q.favoritesOnly()
                // Every artist, also the ones who only sing on others' songs (Rubén, 19-oct).
                api.artists(q.build())
            },
            map = { it.toArtist() },
        )
    }.flow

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
                listOf(album) + songs.await() + more.map { it.copy(type = MORE_MARKER) }
            }
        },
        map = { items ->
            val albumDto = items.first()
            val songDtos = items.drop(1).filter { it.type != MORE_MARKER }
            val more = items.drop(1).filter { it.type == MORE_MARKER }
            songDtos.forEach { dto -> FileAudioInfo.from(dto)?.let { fileInfoCache.put(dto.id, it) } }
            val songs = songDtos.map { it.toSong() }
            AlbumDetail(
                album = albumDto.toAlbum().let { a ->
                    a.copy(
                        songCount = a.songCount ?: songs.size,
                        durationMs = a.durationMs ?: songs.sumOf { it.durationMs },
                    )
                },
                songs = songs,
                discCount = songs.mapNotNull { it.discNumber }.distinct().size.coerceAtLeast(1),
                quality = summarizeQuality(songDtos.map { FileAudioInfo.from(it) }),
                songFiles = songDtos.mapNotNull { dto -> FileAudioInfo.from(dto)?.let { dto.id to it } }.toMap(),
                moreFromArtist = more.map { it.toAlbum() },
            )
        },
    )

    fun artist(artistId: String): Flow<Outcome<ArtistDetail>> = flow {
        val key = "artist:$artistId"
        cache.get(key, ArtistItems.serializer())?.let { items -> emit(Outcome.Success(items.toDetail().also { show(key, it) })) }
        when (val fresh = outcome { artistItems(artistId) }) {
            is Outcome.Success -> {
                cache.put(key, ArtistItems.serializer(), fresh.value)
                emit(Outcome.Success(fresh.value.toDetail().also { show(key, it) }))
            }
            is Outcome.Failure -> emit(fresh)
        }
    }

    private suspend fun artistItems(artistId: String): ArtistItems = coroutineScope {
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
        val newest = async {
            try {
                api.items(
                    query().albumArtistIds(artistId).types(ItemQuery.MUSIC_ALBUM).recursive()
                        .sort(ItemQuery.DATE_CREATED, descending = true)
                        .fields(ItemQuery.F_DATE_CREATED).limit(20).images().build()
                ).items
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                emptyList()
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
        ArtistItems(
            artist = artist.await(),
            top = top.await(),
            latest = latest.await(),
            newest = newest.await(),
            own = own.await(),
            appears = appears.await(),
            similar = similar.await(),
        )
    }

    private fun ArtistItems.toDetail(): ArtistDetail {
        val ownAlbums = own.map { it.toAlbum() }
        val ownIds = ownAlbums.map { it.id }.toSet()
        return ArtistDetail(
            artist = artist.toArtist(),
            topSongs = top.map { it.toSong() },
            albums = ownAlbums.filter { it.releaseKind() == ReleaseKind.ALBUM },
            singlesAndEps = ownAlbums.filter { it.releaseKind() != ReleaseKind.ALBUM },
            appearsOn = appears.map { it.toAlbum() }.filter { it.id !in ownIds },
            similar = similar.map { it.toArtist() },
            latest = latest?.toSong(),
            latestAlbum = newest.map { it.toAlbum() }.firstOrNull { it.releaseKind() == ReleaseKind.ALBUM },
        )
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
        val q = songQuery().artistIds(artistId).limit(MAX_QUEUE)
        if (shuffle) q.sort(ItemQuery.RANDOM)
        else q.sort(ItemQuery.PRODUCTION_YEAR, ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX)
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

    suspend fun albumArtistsForBrowse(): List<Artist> =
        api.albumArtists(query().sort(ItemQuery.SORT_NAME).limit(500).images().build()).items.map { it.toArtist() }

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

    /** Every album artist with the names of their albums («Fotos y logos de Apple Music»). */
    suspend fun albumArtistsWithAlbums(): List<Pair<Artist, List<String>>> {
        // With the logo's tag too: «Mantener al día» compares what Jellyfin has with what it sent.
        val artists = api.albumArtists(query().sort(ItemQuery.SORT_NAME).limit(5000).images(listOf("Primary", "Backdrop", "Logo")).build()).items.map { it.toArtist() }
        val albums = api.items(query().types(ItemQuery.MUSIC_ALBUM).recursive().limit(20000).build()).items
        val byArtist = HashMap<String, MutableList<String>>()
        for (album in albums) {
            val name = album.name ?: continue
            album.albumArtists.orEmpty().mapNotNull { it.id }.forEach { byArtist.getOrPut(it) { mutableListOf() } += name }
        }
        return artists.map { it to byArtist[it.id].orEmpty() }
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

    suspend fun search(term: String): SearchResults = coroutineScope {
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
        cache.clear()
        shown.evictAll()
        fileInfoCache.evictAll()
    }

    // ---------------------------------------------------------------- Helpers

    private fun <T : Any> cachedDetail(
        key: String,
        load: suspend () -> List<BaseItemDto>,
        map: (List<BaseItemDto>) -> T,
    ): Flow<Outcome<T>> = flow {
        val cached = cache.get(key, itemListSerializer)
        if (!cached.isNullOrEmpty()) emit(Outcome.Success(map(cached).also { show(key, it) }))
        val fresh = outcome { load() }
        when (fresh) {
            is Outcome.Success -> {
                cache.put(key, itemListSerializer, fresh.value)
                emit(Outcome.Success(map(fresh.value).also { show(key, it) }))
            }
            is Outcome.Failure -> emit(fresh)
        }
    }

    companion object {
        const val MAX_QUEUE = 500
        const val MIX_SIZE = 100
        /** Albums with a known Apple Music genre needed before the moods use them. */
        private const val APPLE_MOODS_MIN = 20
        /** Ids in one question to Jellyfin (its address stays short). */
        private const val IDS_PER_QUERY = 80
        private const val HOME_KEY = "home"
        private const val DATED_ALBUMS_KEY = "dated_albums"

        /** At most this many albums for «Un día como hoy» (one request a day). */
        private const val DATED_ALBUMS_MAX = 5_000
        private const val PLAYLISTS_KEY = "playlists"
        private const val MORE_MARKER = "__more__"
        /** How many opened pages stay ready in memory (a few hundred KB at most). */
        private const val SHOWN_PAGES = 40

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
