package com.rubengb.kalena.data.genres

import com.rubengb.kalena.data.artwork.AppleAlbumTracks
import com.rubengb.kalena.data.artwork.AppleLooks
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * The genre of each song as Apple Music gives it (3.12.0). Rubén, 22-dic: the genres «que lo
 * rastree… y los separe de forma más inteligente en vez de los metadatos de la canción, porque hay
 * canciones que tienen mal el género», and then «el primer género que asigne Apple Music a cada
 * canción».
 *
 * Each album of the library is looked for in Apple Music once ([AppleLooks.albumTracks]); each of
 * its songs takes the first genre Apple gives that song (matched by name, else by disc and number),
 * else the album's. An album not in Apple Music takes, for its songs, the genre most of its
 * artist's songs have; with nothing of the artist either, the file's. Nothing is written to the
 * files or to Jellyfin: only Kalena sees it. What was done is kept per server; new albums are
 * looked at the next time Buscar opens. Apple's public search answers «too many» after some twenty
 * questions a minute, so one album every few seconds, in the background.
 */
class AppleGenres(
    private val library: LibraryRepository,
    private val looks: AppleLooks,
    private val store: JsonDiskCache?,
    private val scope: CoroutineScope,
    /** The server's id: what was found on one server is not taken for another. */
    private val server: () -> String?,
) {
    /** One album: when it was looked at, whether Apple has it, its artist, and each song's genre (Apple's, or the file's). */
    @Serializable
    data class Album(val at: Long, val found: Boolean, val artist: String, val songs: Map<String, String?>)

    @Serializable
    data class Index(val albums: Map<String, Album> = emptyMap())

    /** While going through the library: how many albums are done of how many. */
    data class Progress(val done: Int, val total: Int)

    private val _progress = MutableStateFlow<Progress?>(null)
    val progress: StateFlow<Progress?> = _progress.asStateFlow()
    private val lock = Mutex()
    private var job: Job? = null
    private var memory: Pair<String, Index>? = null

    private fun key() = "${server().orEmpty()}:apple-genres"

    private suspend fun index(): Index = lock.withLock {
        val k = key()
        memory?.takeIf { it.first == k }?.second
            ?: (store?.get(k, Index.serializer()) ?: Index()).also { memory = k to it }
    }

    private suspend fun save(index: Index) = lock.withLock {
        val k = key()
        memory = k to index
        store?.put(k, Index.serializer(), index)
    }

    /** Each song's genre known so far (song id → genre in Spanish). */
    suspend fun songGenres(): Map<String, String> = resolve(index())

    /** Goes through the albums not looked at yet (or not found, after two days), in the background. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { runCatching { runAll() } }
    }

    private suspend fun runAll() {
        val albums = try { library.allAlbums() } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        var index = index()
        val now = System.currentTimeMillis()
        val pending = albums.filter { a ->
            val kept = index.albums[a.id]
            kept == null || (!kept.found && now - kept.at > RETRY_MISSING_MS)
        }
        // Albums no longer in the library are forgotten.
        val ids = albums.mapTo(HashSet()) { it.id }
        if (index.albums.keys.any { it !in ids }) index = Index(index.albums.filterKeys { it in ids }).also { save(it) }
        if (pending.isEmpty()) { _progress.value = null; return }
        var done = albums.size - pending.size
        _progress.value = Progress(done, albums.size)
        var unsaved = 0
        var waits = 0
        for (album in pending) {
            val artist = album.artistLine
            val result = try {
                Result.success(looks.albumTracks(album.title, artist))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            if (result.isFailure) {
                // Apple did not answer (too many questions, no connection): a minute's rest, and
                // after a few in a row, left for the next time.
                if (++waits > 5) break
                delay(60_000)
                continue
            }
            waits = 0
            val apple = result.getOrNull()
            val songs = runCatching { library.albumSongsGenres(album.id) }.getOrNull() ?: continue
            val entry = Album(now(), apple != null, artist.lowercase(), match(songs, apple))
            index = Index(index.albums + (album.id to entry))
            done++
            _progress.value = Progress(done, albums.size)
            if (++unsaved >= 10) { save(index); unsaved = 0 }
            delay(PAUSE_MS)
        }
        save(index)
        _progress.value = null
    }

    private fun now() = System.currentTimeMillis()

    companion object {
        /** Between albums: Apple's public search allows some twenty questions a minute. */
        const val PAUSE_MS = 4_000L
        const val RETRY_MISSING_MS = 2L * 24 * 3_600_000

        /**
         * Each song's genre: Apple's song of the same name, else of the same disc and number (only
         * if the album has as many songs, so the numbers mean the same), else Apple's album's.
         * Without Apple: the file's (null for now; the artist's is decided in [resolve]).
         */
        internal fun match(songs: List<GenreSong>, apple: AppleAlbumTracks?): Map<String, String?> {
            if (apple == null) return songs.associate { it.id to it.fileGenre?.let(::spanish) }
            val sameCount = apple.tracks.size == songs.size
            return songs.associate { s ->
                val byName = apple.tracks.firstOrNull { AppleLooks.same(it.name, s.name) }
                    ?: apple.tracks.firstOrNull { AppleLooks.same(it.name.withoutExtras(), s.name.withoutExtras()) }
                val byNumber = if (sameCount) apple.tracks.firstOrNull { it.disc == (s.disc ?: 1) && it.number == s.number } else null
                s.id to ((byName ?: byNumber)?.genre ?: apple.genre)?.let(::spanish)
            }
        }

        /** Songs of albums Apple has keep theirs; those of albums it does not have take their artist's most common one. */
        internal fun resolve(index: Index): Map<String, String> {
            val byArtist = HashMap<String, HashMap<String, Int>>()
            index.albums.values.filter { it.found }.forEach { a ->
                a.songs.values.filterNotNull().forEach { g -> byArtist.getOrPut(a.artist) { HashMap() }.merge(g, 1, Int::plus) }
            }
            val out = HashMap<String, String>()
            index.albums.values.forEach { a ->
                val artists = byArtist[a.artist]?.maxByOrNull { it.value }?.key
                a.songs.forEach { (id, g) ->
                    val genre = if (a.found) g else artists ?: g
                    if (genre != null) out[id] = genre
                }
            }
            return out
        }

        private fun String.withoutExtras(): String = replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ").substringBefore(" - ").trim()

        /** Apple's genre names (in English in its public search) as Kalena shows them. */
        internal fun spanish(genre: String): String = NAMES[genre.trim()] ?: genre.trim()

        private val NAMES = mapOf(
            "Alternative" to "Alternativa", "Electronic" to "Electrónica", "Latin" to "Latina", "Hip-Hop/Rap" to "Hip-hop/Rap",
            "R&B/Soul" to "R&B/Soul", "Singer/Songwriter" to "Cantautor", "Soundtrack" to "Bandas sonoras", "Classical" to "Clásica",
            "Christian" to "Cristiana", "Christian & Gospel" to "Cristiana y góspel", "Children's Music" to "Infantil", "Holiday" to "Navidad",
            "Pop Latino" to "Pop latino", "Urbano latino" to "Urbano latino", "Música Mexicana" to "Música mexicana", "Dance" to "Dance",
            "Hard Rock" to "Hard rock", "Indie Pop" to "Indie pop", "Indie Rock" to "Indie rock", "Pop in Spanish" to "Pop en español",
            "Rock y Alternativo" to "Rock y alternativo", "Pop/Rock" to "Pop/Rock", "World" to "Músicas del mundo", "Vocal" to "Vocal",
            "Easy Listening" to "Easy listening", "Instrumental" to "Instrumental", "Comedy" to "Humor", "Spoken Word" to "Hablado",
            "Fitness & Workout" to "Para entrenar", "Anime" to "Anime", "K-Pop" to "K-pop", "J-Pop" to "J-pop",
        )
    }
}

/** A song of the library for [AppleGenres]: its id, name, disc, number and the file's first genre. */
data class GenreSong(val id: String, val name: String, val disc: Int?, val number: Int?, val fileGenre: String?)
