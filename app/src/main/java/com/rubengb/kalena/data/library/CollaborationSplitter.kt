package com.rubengb.kalena.data.library

import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.atomic.AtomicInteger

/**
 * «Separar colaboraciones» (Rubén, 15-oct): songs whose artist tag is «KAROL G, Judeline,
 * rusowsky» made Jellyfin one artist of all three. In Jellyfin itself (so everywhere): turns on
 * its music libraries' «Usar delimitador de etiquetas personalizado» with the comma added to its
 * delimiters and the names the user keeps whole in its «lista blanca», then has Jellyfin read
 * again the songs of the artists that will be split (and their albums) and scans the libraries,
 * so each artist gets their own page and the joined one goes. Music added later is split by
 * Jellyfin itself. Administrators only; runs in the app's scope.
 */
class CollaborationSplitter(
    private val api: JellyfinApi,
    /** The signed-in user's id. */
    private val currentUser: () -> String?,
    private val scope: CoroutineScope,
    /** How often to check whether Jellyfin has finished (shorter in the tests). */
    private val pollMs: Long = POLL_MS,
    /** Called once Jellyfin has the artists split (Kalena's lists are read again). */
    private val onDone: () -> Unit,
) {
    /** An artist with a delimiter in their name: [whole] if it should stay one artist. */
    data class Candidate(val id: String, val name: String, val whole: Boolean)

    sealed interface State {
        data object Reading : State
        /** What was found; [delimiters] and [whitelist] are the ones that will be saved. */
        data class Ready(val candidates: List<Candidate>, val delimiters: List<String>, val whitelist: List<String>) : State {
            /** The «lista blanca» to save: [keepWhole], and what it already had but the names now unticked. */
            fun whitelistWith(keepWhole: Collection<String>): List<String> {
                val unticked = candidates.map { it.name }.filter { name -> keepWhole.none { it.equals(name, ignoreCase = true) } }
                return (whitelist.filterNot { w -> unticked.any { it.equals(w.trim(), ignoreCase = true) } } + keepWhole)
                    .distinctBy { it.lowercase() }
            }
        }
        data class Running(val done: Int, val total: Int, val waiting: Boolean = false) : State
        data class Done(val artists: Int, val songs: Int, val error: String? = null) : State
        data class Failed(val error: String) : State
    }

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state.asStateFlow()
    private var job: Job? = null

    private data class Library(val id: String, val options: JsonObject)

    /** Looks for the artists Jellyfin would split ([State.Ready]). */
    fun read() {
        if (job?.isActive == true) return
        job = scope.launch {
            _state.value = State.Reading
            _state.value = try {
                val userId = currentUser() ?: error("Sin sesión")
                val libraries = musicLibraries()
                if (libraries.isEmpty()) {
                    State.Failed("No hay ninguna biblioteca de música en Jellyfin.")
                } else {
                    val delimiters = Collaborations.delimiters(
                        libraries.first().options.strings("CustomTagDelimiters").takeIf { libraries.first().options.flag("UseCustomTagDelimiters") },
                    )
                    val whitelist = libraries.flatMap { it.options.strings("DelimiterWhitelist").orEmpty() }.distinct()
                    val found = LinkedHashMap<String, Candidate>()
                    val visible = visibleLibraries(userId)
                    for (library in libraries.filter { it.id.plain() in visible }) {
                        // The names on the songs themselves too: a joined name may have no card.
                        val onSongs = songsOf(userId, library.id).flatMap { it.names() }.distinct().map { "$SONG_ONLY$it" to it }
                        (artistsOf(userId, library.id) + onSongs).forEach { (id, name) ->
                            if (Collaborations.hasDelimiter(name, delimiters) && name.lowercase() !in found) {
                                val whole = Collaborations.knownSingle(name) || whitelist.any { it.equals(name.trim(), ignoreCase = true) } ||
                                    Collaborations.split(name, delimiters, whitelist).size < 2
                                found[name.lowercase()] = Candidate(id, name, whole)
                            }
                        }
                    }
                    State.Ready(found.values.sortedBy { it.name.lowercase() }, delimiters, whitelist)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                State.Failed("No se ha podido leer Jellyfin. Hace falta conexión y ser administrador.")
            }
        }
    }

    /** Saves the options and splits [ready]'s artists but those in [keepWhole]. */
    fun start(ready: State.Ready, keepWhole: Set<String>) {
        if (_state.value is State.Running) return
        // The reading may still be finishing (its list already shown): it has nothing left to do.
        job?.cancel()
        job = scope.launch { run(ready, keepWhole) }
    }

    fun dismiss() {
        if (_state.value is State.Running) return
        job?.cancel()
        _state.value = null
    }

    private suspend fun run(ready: State.Ready, keepWhole: Set<String>) {
        _state.value = State.Running(0, 0)
        try {
            val userId = currentUser() ?: error("Sin sesión")
            val whitelist = ready.whitelistWith(keepWhole)
            for (library in musicLibraries()) {
                val options = JsonObject(
                    library.options + mapOf(
                        "UseCustomTagDelimiters" to JsonPrimitive(true),
                        "CustomTagDelimiters" to JsonArray(ready.delimiters.map(::JsonPrimitive)),
                        "DelimiterWhitelist" to JsonArray(whitelist.map(::JsonPrimitive)),
                    ),
                )
                val saved = api.updateLibraryOptions(JsonObject(mapOf("Id" to JsonPrimitive(library.id), "LibraryOptions" to options)))
                if (!saved.isSuccessful) error("LibraryOptions ${saved.code()}")
            }
            // Only the artists that will really be cut: their songs, and the albums of those songs.
            val split = ready.candidates.filter { it.name !in keepWhole && Collaborations.split(it.name, ready.delimiters, whitelist).size > 1 }
            val songs = LinkedHashSet<String>()
            val albums = LinkedHashSet<String>()
            split.map { it.id }.filterNot { it.startsWith(SONG_ONLY) }.chunked(IDS_PER_QUERY).forEach { ids ->
                for (query in listOf("artistIds", "albumArtistIds")) {
                    var start = 0
                    while (true) {
                        val page = api.items(
                            ItemQuery(userId).types(ItemQuery.AUDIO).recursive().set(query, ids.joinToString(",")).page(start, PAGE).build(),
                        )
                        page.items.forEach { song ->
                            songs += song.id
                            song.albumId?.let { albums += it }
                        }
                        start += page.items.size
                        if (page.items.isEmpty() || start >= page.totalRecordCount) break
                    }
                }
            }
            // And every song of the music libraries with a name that will be cut, whatever card it
            // leads to (Rubén, 15-oct: seven songs were left joined, their names on no card found).
            val cutNames = split.map { it.name.lowercase() }.toSet()
            val visible = visibleLibraries(userId)
            for (library in musicLibraries().filter { it.id.plain() in visible }) {
                songsOf(userId, library.id).forEach { song ->
                    if (song.names().any { it.lowercase() in cutNames || Collaborations.split(it, ready.delimiters, whitelist).size > 1 }) {
                        songs += song.id
                        song.albumId?.let { albums += it }
                    }
                }
            }
            val total = songs.size + albums.size
            val done = AtomicInteger(0)
            val failed = AtomicInteger(0)
            _state.value = State.Running(0, total)
            // The songs first, read again from their files; then their albums, which take their
            // artists from them (queued in this order on the server).
            suspend fun refreshAll(ids: Collection<String>, replace: Boolean) = coroutineScope {
                val gate = Semaphore(PARALLEL)
                ids.map { id ->
                    async {
                        gate.withPermit {
                            val ok = try {
                                api.refreshItem(id, replaceAllMetadata = replace).isSuccessful
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                false
                            }
                            if (!ok) failed.incrementAndGet()
                            _state.value = State.Running(done.incrementAndGet(), total)
                        }
                    }
                }.awaitAll()
            }
            refreshAll(songs, replace = true)
            refreshAll(albums, replace = false)
            // Jellyfin reads them one by one: wait until none of these songs keeps a joined artist,
            // then scan (it makes the new artists' pages and removes the joined ones), and wait for
            // every artist of theirs to have a page (Rubén, 15-oct: scanning too early left songs
            // whose new artists had no page yet); one more scan if some are still missing.
            _state.value = State.Running(total, total, waiting = true)
            val joined = cutNames
            waitFor(WAIT_MS) { pending(userId, songs, joined).first == 0 }
            runCatching { api.scanLibraries() }
            if (!waitFor(SCAN_WAIT_MS) { pending(userId, songs, joined).second == 0 }) runCatching { api.scanLibraries() }
            onDone()
            _state.value = State.Done(
                split.size, songs.size,
                error = if (failed.get() > 0) "Jellyfin no ha podido leer ${failed.get()} canciones o álbumes; vuelve a intentarlo más tarde." else null,
            )
        } catch (e: CancellationException) {
            _state.value = null
            throw e
        } catch (_: Exception) {
            _state.value = State.Failed("No se ha podido cambiar Jellyfin. Hace falta conexión y ser administrador.")
        }
    }

    /** Waits (checking every [pollMs]) until [done] or [maxMs]; whether it got done. */
    private suspend fun waitFor(maxMs: Long, done: suspend () -> Boolean): Boolean {
        val until = System.currentTimeMillis() + maxMs
        while (System.currentTimeMillis() < until) {
            delay(pollMs)
            if (runCatching { done() }.getOrDefault(false)) return true
        }
        return false
    }

    /** Of [songIds]: how many still have a joined artist, and how many have artists without a page. */
    private suspend fun pending(userId: String, songIds: Collection<String>, joined: Set<String>): Pair<Int, Int> {
        var notRead = 0
        var noPage = 0
        songIds.chunked(IDS_PER_QUERY).forEach { ids ->
            api.items(ItemQuery(userId).ids(ids).build()).items.forEach { song ->
                if (song.names().any { it.lowercase() in joined }) notRead++
                if (song.artistItems.orEmpty().size < song.artists.orEmpty().size) noPage++
            }
        }
        return notRead to noPage
    }

    private suspend fun musicLibraries(): List<Library> =
        api.virtualFolders().mapNotNull { element ->
            val folder = element.jsonObject
            val type = folder["CollectionType"]?.jsonPrimitive?.contentOrNullSafe()
            val id = folder["ItemId"]?.jsonPrimitive?.contentOrNullSafe()
            val options = folder["LibraryOptions"] as? JsonObject
            if (type.equals("music", ignoreCase = true) && id != null && options != null) Library(id, options) else null
        }

    /**
     * The libraries this person can open (ids without dashes). Asking for another library's songs
     * answers «401» and Kalena would take it as the session gone (Rubén, 15-oct: one of his three
     * music libraries is not his user's; pressing «Separar colaboraciones» signed him out).
     */
    private suspend fun visibleLibraries(userId: String): Set<String> =
        api.userViews(userId).items.map { it.id.plain() }.toSet()

    private fun String.plain(): String = replace("-", "").lowercase()

    /** Every song of the library [libraryId] (with its artists' names). */
    private suspend fun songsOf(userId: String, libraryId: String): List<com.rubengb.kalena.data.jellyfin.dto.BaseItemDto> {
        val all = mutableListOf<com.rubengb.kalena.data.jellyfin.dto.BaseItemDto>()
        var start = 0
        while (true) {
            val page = api.items(ItemQuery(userId).types(ItemQuery.AUDIO).recursive().parent(libraryId).page(start, PAGE).build())
            all += page.items
            start += page.items.size
            if (page.items.isEmpty() || start >= page.totalRecordCount) break
        }
        return all
    }

    private fun com.rubengb.kalena.data.jellyfin.dto.BaseItemDto.names(): List<String> =
        artists.orEmpty() + albumArtists.orEmpty().mapNotNull { it.name }

    private suspend fun artistsOf(userId: String, libraryId: String): List<Pair<String, String>> {
        val all = mutableListOf<Pair<String, String>>()
        var start = 0
        while (true) {
            val page = api.artists(ItemQuery(userId).parent(libraryId).page(start, PAGE).build())
            page.items.forEach { a -> a.name?.let { all += a.id to it } }
            start += page.items.size
            if (page.items.isEmpty() || start >= page.totalRecordCount) break
        }
        return all
    }

    private companion object {
        const val PAGE = 500
        /** The «id» of a joined name found only on songs (no artist card has it). */
        const val SONG_ONLY = "song:"
        const val PARALLEL = 4
        const val IDS_PER_QUERY = 20
        const val POLL_MS = 10_000L
        const val WAIT_MS = 15 * 60_000L
        const val SCAN_WAIT_MS = 5 * 60_000L
    }
}

private fun JsonPrimitive.contentOrNullSafe(): String? = if (isString) content else null

private fun JsonObject.flag(key: String): Boolean = (this[key] as? JsonPrimitive)?.content == "true"

private fun JsonObject.strings(key: String): List<String>? =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
