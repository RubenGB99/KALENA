package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit

/*
 * Every album's genre as Apple Music has it (Rubén, 27-oct: many of his songs have the wrong genre
 * in Jellyfin and he cannot fix them all). Found with Apple's public search, by artist (one search
 * and one list of its albums), sending only names, as «Fotos y logos de Apple Music» already does.
 * Kept on the phone; Jellyfin is never changed. An album Apple does not have takes its artist's
 * genre there, and an artist Apple does not have keeps Jellyfin's.
 */

/** An album's genre and where it came from. */
@Serializable
data class AlbumGenre(val genre: String, val source: Source) {
    @Serializable
    /** USER: chosen by Rubén in Kalena (28-oct); never replaced by a look-up. */
    enum class Source { APPLE_ALBUM, APPLE_ARTIST, JELLYFIN, USER }
}

/** What is known: each album's genre, and when each artist was last looked up. */
@Serializable
data class GenreIndex(
    val albums: Map<String, AlbumGenre> = emptyMap(),
    val artists: Map<String, Long> = emptyMap(),
    val version: Int = AppleGenres.VERSION,
)

/** An album of the library, as needed to find its genre. */
data class LibraryAlbumRef(val id: String, val title: String, val artistKey: String, val artistName: String?, val jellyfinGenres: List<String>)

/** An album in Apple Music: its name and genre. */
data class AppleAlbum(val name: String, val genre: String)

/** A genre with its albums, for Buscar's cards (most albums first). */
data class GenreShelf(val genre: String, val albumIds: List<String>)

/** How far the first look-up has got (artists done of all), for Buscar while it is still going. */
data class GenreProgress(val done: Int, val total: Int, val running: Boolean)

class AppleGenres(
    client: OkHttpClient,
    private val json: Json,
    private val store: JsonDiskCache,
    private val api: JellyfinApi,
    private val userId: suspend () -> String?,
) {
    private val client = client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private val _index = MutableStateFlow<GenreIndex?>(null)
    /** Null until read from the phone. */
    val index: StateFlow<GenreIndex?> = _index.asStateFlow()
    private val _progress = MutableStateFlow(GenreProgress(0, 0, running = false))
    val progress: StateFlow<GenreProgress> = _progress.asStateFlow()

    /** Apple Music's country: the device's (Spain: genres in Spanish), or the US one. */
    private val country: String = Locale.getDefault().country.lowercase().takeIf { it.length == 2 } ?: "us"

    suspend fun load(): GenreIndex {
        _index.value?.let { return it }
        val kept = runCatching { store.get(KEY, GenreIndex.serializer()) }.getOrNull()?.takeIf { it.version == VERSION } ?: GenreIndex()
        _index.value = kept
        return kept
    }

    /**
     * Looks up the artists not yet looked up (or a month ago), slowly (Apple's public search allows
     * about 20 questions a minute). What is found is kept as it goes, so a stop loses nothing.
     * True when everything is done.
     */
    suspend fun refresh(now: Long = System.currentTimeMillis()): Boolean = lock.withLock {
        var index = load()
        val albums = libraryAlbums() ?: return@withLock false
        val byArtist = albums.groupBy { it.artistKey }
        val due = byArtist.filter { (key, list) ->
            val at = index.artists[key]
            at == null || now - at > STALE_MS || list.any { it.id !in index.albums }
        }
        _progress.value = GenreProgress(byArtist.size - due.size, byArtist.size, running = due.isNotEmpty())
        // Albums gone from the library leave the index.
        val ids = albums.map { it.id }.toSet()
        if (index.albums.keys.any { it !in ids }) index = index.copy(albums = index.albums.filterKeys { it in ids })
        var sinceSave = 0
        for ((key, list) in due) {
            val found = try {
                resolve(list)
            } catch (e: CancellationException) {
                throw e
            } catch (_: RateLimited) {
                save(index)
                _progress.value = _progress.value.copy(running = false)
                return@withLock false
            } catch (_: Exception) {
                // No connection: later.
                save(index)
                _progress.value = _progress.value.copy(running = false)
                return@withLock false
            }
            // A genre chosen by hand stays.
            val kept = found.filterKeys { index.albums[it]?.source != AlbumGenre.Source.USER }
            index = index.copy(albums = index.albums + kept, artists = index.artists + (key to now))
            _index.value = index
            _progress.value = _progress.value.copy(done = _progress.value.done + 1)
            if (++sinceSave >= SAVE_EVERY) {
                save(index)
                sinceSave = 0
            }
        }
        save(index)
        _progress.value = _progress.value.copy(running = false)
        true
    }

    /**
     * Sets [albumIds]' genre by hand (Rubén, 28-oct: «permite editar los géneros»), kept on the phone
     * over Apple's; null gives them back to the look-up (found again on its next pass).
     */
    suspend fun setGenre(albumIds: Collection<String>, genre: String?) = lock.withLock {
        val index = load()
        val name = genre?.trim()?.takeIf { it.isNotEmpty() }
        val albums = if (name == null) index.albums - albumIds.toSet()
        else index.albums + albumIds.associateWith { AlbumGenre(name, AlbumGenre.Source.USER) }
        save(index.copy(albums = albums))
    }

    /** Every genre known, most albums first: the ones to pick from. */
    fun knownGenres(): List<String> = _index.value?.albums?.values?.groupingBy { it.genre }?.eachCount()
        ?.entries?.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })?.map { it.key }.orEmpty()

    private suspend fun save(index: GenreIndex) {
        _index.value = index
        runCatching { store.put(KEY, GenreIndex.serializer(), index) }
    }

    private suspend fun libraryAlbums(): List<LibraryAlbumRef>? = try {
        val uid = userId() ?: return null
        api.items(
            ItemQuery(uid).types(ItemQuery.MUSIC_ALBUM).recursive().fields(ItemQuery.F_GENRES).limit(MAX_ALBUMS)
                .set("enableImages", "false").userData(false).build(),
        ).items.map { dto ->
            val artist = dto.albumArtists?.firstOrNull()
            LibraryAlbumRef(
                id = dto.id,
                title = dto.name.orEmpty(),
                artistKey = artist?.id ?: ("name:" + (artist?.name ?: dto.albumArtist).orEmpty().lowercase()),
                artistName = artist?.name ?: dto.albumArtist,
                jellyfinGenres = dto.genres.orEmpty(),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** One artist's albums: Apple's artist (one sharing an album), then its albums. */
    private suspend fun resolve(albums: List<LibraryAlbumRef>): Map<String, AlbumGenre> {
        val name = albums.first().artistName
        if (name.isNullOrBlank() || isCompilation(name)) return albums.associate { it.id to fallback(it) }
        val candidates = search(name, "musicArtist").filter { AppleLooks.same(it.str("artistName"), name) }.take(2)
        for (candidate in candidates) {
            val id = candidate.str("artistId") ?: continue
            val theirs = lookupAlbums(id)
            val matched = matchAlbums(albums, theirs, artistGenre = null)
            // Their artist when one of the albums is theirs; Apple's only one with that name, when unique enough.
            val ours = matched.isNotEmpty() || (candidates.size == 1 && AppleLooks.uniqueEnough(name))
            if (ours) {
                val withArtist = matchAlbums(albums, theirs, artistGenre = candidate.str("primaryGenreName"))
                return albums.associate { a -> a.id to (withArtist[a.id] ?: fallback(a)) }
            }
        }
        return albums.associate { it.id to fallback(it) }
    }

    private suspend fun lookupAlbums(appleId: String): List<AppleAlbum> {
        val url = "https://itunes.apple.com/lookup".toHttpUrl().newBuilder()
            .addQueryParameter("id", appleId).addQueryParameter("entity", "album")
            .addQueryParameter("limit", "200").addQueryParameter("country", country)
            .build()
        return results(url.toString()).mapNotNull { r ->
            val n = r.str("collectionName") ?: return@mapNotNull null
            val g = r.str("primaryGenreName") ?: return@mapNotNull null
            AppleAlbum(n, g)
        }
    }

    private suspend fun search(term: String, entity: String): List<JsonObject> {
        val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("term", term).addQueryParameter("entity", entity)
            .addQueryParameter("limit", "10").addQueryParameter("country", country)
            .build()
        return results(url.toString())
    }

    private suspend fun results(url: String): List<JsonObject> {
        // Apple's public search allows about 20 questions a minute: one every 3.1 s.
        delay(PAUSE_MS)
        val body = get(url) ?: return emptyList()
        return (json.parseToJsonElement(body).jsonObject["results"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    }

    private suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", "Kalena").build()
        client.newCall(request).execute().use { r ->
            when {
                r.isSuccessful -> r.body?.string()
                r.code == 404 -> null
                r.code == 403 || r.code == 429 -> throw RateLimited()
                else -> throw java.io.IOException("HTTP ${r.code}")
            }
        }
    }

    private class RateLimited : Exception()

    companion object {
        /** When the way of matching changes, everything is looked up again. */
        const val VERSION = 1
        private const val KEY = "genre-index"
        /** An artist is looked up again after a month (Apple can add albums or change a genre). */
        const val STALE_MS = 30L * 24 * 3_600_000
        private const val PAUSE_MS = 3_100L
        private const val SAVE_EVERY = 10
        private const val MAX_ALBUMS = 20_000

        /**
         * The genre of each of [mine] among [theirs] (the same name, loosely: «Motomami (Deluxe)»
         * is «Motomami»); one not there takes [artistGenre] when given.
         */
        fun matchAlbums(mine: List<LibraryAlbumRef>, theirs: List<AppleAlbum>, artistGenre: String?): Map<String, AlbumGenre> =
            mine.mapNotNull { album ->
                val title = clean(album.title)
                val hit = theirs.firstOrNull { AppleLooks.same(clean(it.name), title) }
                    ?: theirs.firstOrNull { AppleLooks.same(clean(it.name), title, loose = true) }
                when {
                    hit != null -> album.id to AlbumGenre(hit.genre, AlbumGenre.Source.APPLE_ALBUM)
                    artistGenre != null -> album.id to AlbumGenre(artistGenre, AlbumGenre.Source.APPLE_ARTIST)
                    else -> null
                }
            }.toMap()

        /** Jellyfin's first genre, when Apple has neither the album nor its artist. */
        fun fallback(album: LibraryAlbumRef): AlbumGenre =
            AlbumGenre(album.jellyfinGenres.firstOrNull { it.isNotBlank() }?.trim() ?: "Otros", AlbumGenre.Source.JELLYFIN)

        /** «Various Artists» and the like: their albums cannot be found by artist. */
        fun isCompilation(name: String): Boolean = name.trim().lowercase() in COMPILATION_NAMES

        private val COMPILATION_NAMES = setOf("various artists", "varios artistas", "various", "va", "artistas varios", "varios")

        /** Buscar's genres: those with at least [minAlbums] albums, most albums first («Otros» last). */
        fun shelves(index: GenreIndex, minAlbums: Int = 2): List<GenreShelf> =
            index.albums.entries.groupBy({ it.value.genre }, { it.key })
                // A genre chosen by hand shows even with one album.
                .filter { (genre, ids) -> genre != "Otros" && (ids.size >= minAlbums || ids.any { index.albums[it]?.source == AlbumGenre.Source.USER }) }
                .map { (genre, ids) -> GenreShelf(genre, ids) }
                .sortedWith(compareByDescending<GenreShelf> { it.albumIds.size }.thenBy { it.genre })

        private fun clean(title: String): String =
            title.replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ").substringBefore(" - ").trim()

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    }
}
