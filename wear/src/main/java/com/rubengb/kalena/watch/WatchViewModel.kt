package com.rubengb.kalena.watch

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.wearlink.WearControl
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearLast
import com.rubengb.kalena.wearlink.WearPlaylist
import com.rubengb.kalena.wearlink.WearResponse
import com.rubengb.kalena.wearlink.WearSearchResults
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Everything the watch shows, as the phone last told it. */
data class WatchUi(
    /** Null while they arrive. */
    val playlists: List<WearPlaylist>? = null,
    val state: WearState? = null,
    /** When [state] arrived (the progress ring moves on from there while playing). */
    val stateAt: Long = 0,
    val art: ImageBitmap? = null,
    /** The colour of the time over [art]. */
    val clock: ClockTone? = null,
    /** The phone could not be reached, or could not do it: a sentence to show. */
    val problem: String? = null,
    val results: WearSearchResults? = null,
    val searching: Boolean = false,
    /** The playlist open in its own screen. */
    val playlist: PlaylistPage? = null,
    /** The last song kept on the watch (1.3.0): shown paused while the phone has not answered. */
    val savedLast: WearLast? = null,
    /** Recent searches, newest first (kept only on the watch, 1.3.0). */
    val recentSearches: List<String> = emptyList(),
)

/** What the cover shows paused when nothing is loaded: the phone's last song, or the one kept here. */
val WatchUi.last: WearLast?
    get() = when {
        // The phone has not answered (yet, or it is out of reach): the one kept on the watch.
        state == null -> savedLast
        state.songId != null -> null
        else -> state.last
    }

/** The time's colour (ARGB) over the cover, and whether it is lighter than what is behind it. */
data class ClockTone(val color: Int, val lighter: Boolean)

/**
 * A playlist's or (1.4.0) an artist's screen ([kind]): its songs so far ([total] in all, -1 while
 * the first page arrives).
 */
data class PlaylistPage(
    val id: String,
    val name: String,
    val songs: List<WearItem> = emptyList(),
    val total: Int = -1,
    val durationMs: Long = 0,
    val loading: Boolean = true,
    val kind: String = com.rubengb.kalena.wearlink.WearKind.PLAYLIST,
)

class WatchViewModel(app: Application) : AndroidViewModel(app) {

    private val app = app
    private val link = PhoneLink(app)
    private val _ui = MutableStateFlow(WatchUi())
    val ui: StateFlow<WatchUi> = _ui.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Short notices (shown for a moment). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    private var artKey: String? = null

    /** Covers of lists, by "kind:id" (null: it has none); a few at a time, kept while Kalena is open. */
    private val _covers = MutableStateFlow<Map<String, ImageBitmap?>>(emptyMap())
    val covers: StateFlow<Map<String, ImageBitmap?>> = _covers.asStateFlow()
    private val asked = HashSet<String>()
    private val coverSlots = Semaphore(2)

    init {
        // The last song kept on the watch, shown paused until the phone answers (1.3.0).
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { LastSong.read(app) to LastSong.art(app) }
            val recents = withContext(Dispatchers.IO) { RecentSearches.read(app) }
            val image = saved.second?.let { decode(it) }
            val tone = saved.second?.let { clockTone(it) }
            _ui.update { ui ->
                ui.copy(
                    savedLast = saved.first,
                    art = ui.art ?: image,
                    clock = ui.clock ?: tone,
                    recentSearches = recents,
                )
            }
        }
        // What the phone pushes the moment it changes (1.3.0): applied at once.
        viewModelScope.launch {
            LiveState.states.collect { pushed ->
                if (System.currentTimeMillis() - pushed.at <= LiveState.FRESH_MS) apply(WearResponse(state = pushed.state))
            }
        }
    }

    fun loadPlaylists() {
        viewModelScope.launch {
            call { link.playlists() }?.let { r ->
                if (r.error != null) _ui.update { it.copy(problem = r.error) }
                else _ui.update { it.copy(playlists = r.playlists.orEmpty(), problem = null) }
            }
        }
    }

    /** What is playing now (asked every few seconds while the watch shows Kalena). */
    suspend fun refreshState() {
        call(quiet = true) { link.state() }?.let { apply(it) }
    }

    fun play(item: WearItem, startIndex: Int = 0, shuffle: Boolean = false, newestFirst: Boolean = false) {
        viewModelScope.launch {
            call { link.play(item, startIndex, shuffle, newestFirst) }?.let { r ->
                r.error?.let { _messages.tryEmit(it) }
                apply(r)
            }
        }
    }

    fun control(action: String, minutes: Int? = null, positionMs: Long? = null) {
        viewModelScope.launch {
            call { link.control(WearControl(action, minutes, positionMs)) }?.let { r ->
                r.error?.let { _messages.tryEmit(it) }
                apply(r)
            }
        }
    }

    fun search(query: String) {
        val recents = RecentSearches.add(app, query)
        _ui.update { it.copy(searching = true, results = null, recentSearches = recents) }
        viewModelScope.launch {
            val r = call { link.search(query) }
            _ui.update { it.copy(searching = false, results = r?.results ?: WearSearchResults(query)) }
            r?.error?.let { _messages.tryEmit(it) }
        }
    }

    /** Empties the recent searches. */
    fun clearRecentSearches() {
        RecentSearches.clear(app)
        _ui.update { it.copy(recentSearches = emptyList()) }
    }

    /** Opens a playlist's or an artist's ([kind]) screen and loads its first songs. */
    fun openPlaylist(id: String, name: String, kind: String = com.rubengb.kalena.wearlink.WearKind.PLAYLIST) {
        if (_ui.value.playlist?.let { it.id == id && it.kind == kind } == true) return
        _ui.update { it.copy(playlist = PlaylistPage(id, name, kind = kind)) }
        loadMoreSongs()
    }

    /** The next songs of the open playlist (as the list nears its end). */
    fun loadMoreSongs() {
        val page = _ui.value.playlist ?: return
        if (page.total >= 0 && (page.loading || page.songs.size >= page.total)) return
        _ui.update { it.copy(playlist = page.copy(loading = true)) }
        viewModelScope.launch {
            val r = call {
                if (page.kind == com.rubengb.kalena.wearlink.WearKind.ARTIST) link.artistPage(page.id, page.songs.size, PAGE_SIZE)
                else link.playlistPage(page.id, page.songs.size, PAGE_SIZE)
            }
            _ui.update { ui ->
                val now = ui.playlist?.takeIf { it.id == page.id && it.kind == page.kind } ?: return@update ui
                val got = r?.page
                if (got == null) {
                    r?.error?.let { _messages.tryEmit(it) }
                    ui.copy(playlist = now.copy(loading = false, total = if (now.total < 0) now.songs.size else now.total))
                } else {
                    ui.copy(playlist = now.copy(songs = now.songs + got.songs, total = got.total, durationMs = got.durationMs, loading = false))
                }
            }
        }
    }

    /** Asks the phone for the cover of [kind] [id] once (it then stays while Kalena is open). */
    fun cover(kind: String, id: String) {
        val key = "$kind:$id"
        if (!asked.add(key)) return
        viewModelScope.launch {
            val bytes = coverSlots.withPermit { call(quiet = true) { link.cover(kind, id, COVER_SIZE) } }
            if (bytes == null) {
                asked.remove(key) // Not reached: try again next time it is shown.
                return@launch
            }
            val image = decode(bytes)
            _covers.update { it + (key to image) }
        }
    }

    private suspend fun apply(r: WearResponse) {
        val state = r.state ?: return
        _ui.update { it.copy(state = state, stateAt = System.currentTimeMillis(), problem = null) }
        // The watch face's icon follows what plays (also if a message from the phone got lost).
        NowPlayingIcon.sync(app, state.isPlaying && state.songId != null, state.title, state.artist)
        when {
            state.songId != null -> withContext(Dispatchers.IO) { LastSong.remember(app, state) }
            // The phone has nothing saved either (first use, signed out): «Nada sonando».
            state.last == null -> {
                withContext(Dispatchers.IO) { LastSong.forget(app) }
                _ui.update { it.copy(savedLast = null) }
            }
        }
        // The cover of what plays, or of the last song with nothing loaded.
        val key = state.artKey ?: state.last?.artKey
        if (key != artKey) {
            artKey = key
            val bytes = if (key == null) null else call(quiet = true) { link.art() }
            val image = bytes?.let { decode(it) }
            val tone = bytes?.let { clockTone(it) }
            if (bytes != null) withContext(Dispatchers.IO) { LastSong.rememberArt(app, bytes) }
            _ui.update { it.copy(art = image, clock = tone) }
        }
    }

    /** The time's colour for the cover in [bytes] (worked out on a small copy of it). */
    private suspend fun clockTone(bytes: ByteArray): ClockTone? = withContext(Dispatchers.Default) {
        if (bytes.isEmpty()) return@withContext null
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
        val small = android.graphics.Bitmap.createScaledBitmap(full, TONE_SIZE, TONE_SIZE, true)
        val pixels = IntArray(TONE_SIZE * TONE_SIZE)
        small.getPixels(pixels, 0, TONE_SIZE, 0, 0, TONE_SIZE, TONE_SIZE)
        val (color, lighter) = ClockColor.of(pixels, TONE_SIZE, TONE_SIZE)
        ClockTone(color, lighter)
    }

    private suspend fun decode(bytes: ByteArray): ImageBitmap? {
        if (bytes.isEmpty()) return null
        return withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }

    /** Runs a request; when the phone is not reachable, says so ([quiet]: only on screen). */
    private suspend fun <T> call(quiet: Boolean = false, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: PhoneUnreachable) {
        _ui.update { it.copy(problem = e.message) }
        if (!quiet) _messages.tryEmit(e.message.orEmpty())
        null
    } catch (e: Exception) {
        if (!quiet) _messages.tryEmit("No se ha podido hacer. Inténtalo otra vez.")
        null
    }

    companion object {
        /** Songs per page of a playlist: a long one (ClassicFest, 74) loads bit by bit. */
        const val PAGE_SIZE = 25
        /** Covers in lists: small (they are shown at about 48 dp). */
        private const val COVER_SIZE = 120
        private const val TONE_SIZE = 32
    }
}
