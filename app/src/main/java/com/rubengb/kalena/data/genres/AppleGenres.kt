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
    /** Whether Kalena is in front: in the background (music playing) it waits, to leave Apple to what is shown. */
    private val inFront: () -> Boolean = { true },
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
    /** Grows each time what is known is saved: Buscar reads the genres again when it changed. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()
    private val lock = Mutex()
    private var job: Job? = null
    private var memory: Pair<String, Index>? = null

    /** Per server and Apple country (its genres' names are in the country's language). */
    private fun key(): String? = server()?.let { "$it:${java.util.Locale.getDefault().country.lowercase()}:apple-genres" }

    private suspend fun index(k: String): Index = lock.withLock {
        memory?.takeIf { it.first == k }?.second
            ?: (store?.get(k, Index.serializer()) ?: Index()).also { memory = k to it }
    }

    private suspend fun save(k: String, index: Index) {
        lock.withLock {
            memory = k to index
            store?.put(k, Index.serializer(), index)
        }
        _version.value++
    }

    /** Each song's genre known so far (song id → genre). */
    suspend fun songGenres(): Map<String, String> = key()?.let { resolve(index(it)) }.orEmpty()

    /** Goes through the albums not looked at yet (or not found, after two days), in the background. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { runCatching { runAll() } }
    }

    /** Signing out or changing server: stops, and forgets what was held in memory. */
    fun cancel() {
        job?.cancel()
        job = null
        memory = null
        _progress.value = null
    }

    private suspend fun runAll() {
        // The server is fixed for the whole run: a change half-way stops it (never mixing two).
        val k = key() ?: return
        val albums = try { library.allAlbums() } catch (e: CancellationException) { throw e } catch (_: Exception) { return }
        val index = HashMap(index(k).albums)
        val now = System.currentTimeMillis()
        val ids = albums.mapTo(HashSet()) { it.id }
        // Albums no longer in the library are forgotten.
        val gone = index.keys.filter { it !in ids }
        gone.forEach { index.remove(it) }
        if (gone.isNotEmpty()) save(k, Index(HashMap(index)))
        val pending = albums.filter { a -> index[a.id].let { it == null || (!it.found && now - it.at > RETRY_MISSING_MS) } }
        if (pending.isEmpty()) { _progress.value = null; return }
        var done = albums.size - pending.size
        _progress.value = Progress(done, albums.size)
        var unsaved = 0
        var fails = 0
        try {
            for (album in pending) {
                // Only while Kalena is in front, and on the same server.
                while (!inFront()) delay(30_000)
                if (key() != k) return
                // Jellyfin first: a question to Apple is not spent on an album that cannot be read.
                val songs = try { library.albumSongsGenres(album.id) } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    if (++fails > 5) return
                    delay(PAUSE_MS)
                    continue
                }
                val apple = try {
                    looks.albumTracks(album.title, album.artistLine)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Apple did not answer (too many questions, no connection): a minute's rest, and
                    // after a few in a row, left for the next time. Never taken for «not found».
                    if (++fails > 5) return
                    delay(60_000)
                    continue
                }
                fails = 0
                index[album.id] = Album(now(), apple != null, album.artistLine.lowercase(), match(songs, apple))
                done++
                _progress.value = Progress(done, albums.size)
                if (++unsaved >= 10) { save(k, Index(HashMap(index))); unsaved = 0 }
                delay(PAUSE_MS)
            }
        } finally {
            if (unsaved > 0 && key() == k) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { save(k, Index(HashMap(index))) }
            _progress.value = null
        }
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
                // By name, on the same disc first (two «Intro», one per disc).
                val disc = apple.tracks.filter { it.disc == (s.disc ?: 1) }.ifEmpty { apple.tracks }
                val byName = disc.firstOrNull { AppleLooks.same(it.name, s.name) }
                    ?: disc.firstOrNull { AppleLooks.same(it.name.withoutExtras(), s.name.withoutExtras()) }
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
                // Compilations: «Varios artistas» is no artist to take a genre from.
                val artists = if (a.artist in VARIOUS) null else byArtist[a.artist]?.maxByOrNull { it.value }?.key
                a.songs.forEach { (id, g) ->
                    val genre = if (a.found) g else artists ?: g
                    if (genre != null) out[id] = genre
                }
            }
            return out
        }

        private fun String.withoutExtras(): String = replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ").substringBefore(" - ")
            .replace(Regex("""\s(feat\.?|ft\.?|with)\s.*$""", RegexOption.IGNORE_CASE), "").trim()

        private val VARIOUS = setOf("varios artistas", "various artists", "va", "varios", "various")

        /** Apple's genre names (in English in its public search) as Kalena shows them. */
        internal fun spanish(genre: String): String = genre.trim().let { g -> NAMES.entries.firstOrNull { it.key.equals(g, ignoreCase = true) }?.value ?: g }

        /** English names (files, or another country) as Apple Music Spain names them (measured 22-dic). */
        private val NAMES = mapOf(
            "Alternative" to "Alternativa", "Electronic" to "Electrónica", "Electronica" to "Electrónica", "Latin" to "Música latina",
            "Hip-Hop/Rap" to "Hip-hop/Rap", "Hip-Hop" to "Hip-hop/Rap", "Hip Hop" to "Hip-hop/Rap", "Rap" to "Hip-hop/Rap",
            "Classical" to "Clásica", "Pop Latino" to "Pop latino", "Pop in Spanish" to "Pop en español", "Regional Mexican" to "Música mexicana",
            "Urbano Latino" to "Urbano latino", "R&B" to "R&B/Soul", "Soul" to "R&B/Soul", "RnB" to "R&B/Soul", "Kpop" to "K-Pop", "K-pop" to "K-Pop",
        )
    }
}

/** A song of the library for [AppleGenres]: its id, name, disc, number and the file's first genre. */
data class GenreSong(val id: String, val name: String, val disc: Int?, val number: Int?, val fileGenre: String?)
