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
import com.rubengb.kalena.wearlink.WearStyle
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
    /** The cover is on its way: its colour shows meanwhile, not the placeholder (1.5.0). */
    val artLoading: Boolean = false,
    /** The cover key [art] belongs to: it is shown only for that song, never for another. */
    val artKey: String? = null,
    /** The colour of the time over [art]. */
    val clock: ClockTone? = null,
    /** The phone could not be reached, or could not do it: a sentence to show. */
    val problem: String? = null,
    val results: WearSearchResults? = null,
    val searching: Boolean = false,
    /** The playlist open in its own screen. */
    val playlist: PlaylistPage? = null,
    /** The phone's queue, while «Cola» is open (1.5.0). */
    val queue: QueueList? = null,
    /** The last song kept on the watch (1.3.0): shown paused while the phone has not answered. */
    val savedLast: WearLast? = null,
    /** Recent searches, newest first (kept only on the watch, 1.3.0). */
    val recentSearches: List<String> = emptyList(),
    /**
     * The phone's player is in the Galaxy style: the watch looks like it (Jorge's note of 16-oct,
     * point 12; watch 1.6.0). The last style the phone said is kept on the watch.
     */
    val galaxy: Boolean = false,
    /** The start by sections (1.8.0, Rubén, 21-oct); null while it arrives. */
    val home: List<com.rubengb.kalena.wearlink.WearSection>? = null,
    /** The watch's own session in Jellyfin (21-oct, 2A), or null. */
    val account: WatchSession? = null,
    /** Connecting the watch: how it goes (null when not connecting). */
    val connecting: WatchAccount.Step? = null,
    /** What is kept on the watch (21-oct, 2A). */
    val downloads: DownloadIndex = DownloadIndex(),
    val downloadProgress: DownloadProgress? = null,
    /** «Descargar» asked: what it would take (null while it is worked out). */
    val downloadAsk: DownloadAsk? = null,
    /** «Tu biblioteca»: the artists or albums open, as they come (1.8.0). */
    val libraryList: LibraryList? = null,
    /** «Reproducir en…» (21-oct, 2B): the phone and the other devices (null while they arrive). */
    val devices: List<com.rubengb.kalena.wearlink.WearDevice>? = null,
    /** «Añadir a lista» open: where the song is (null while it arrives). */
    val saving: SaveSheet? = null,
)

/** «Tu biblioteca»: the artists or albums ([which]) so far, [total] in all (-1 while the first page comes). */
data class LibraryList(val which: String, val items: List<WearItem> = emptyList(), val total: Int = -1, val loading: Boolean = true)

/** «Descargar» for [kind] [id]: what it would take ([plan], null while worked out) or why it cannot. */
data class DownloadAsk(val kind: String, val id: String, val name: String, val plan: DownloadPlan? = null, val problem: String? = null)

/**
 * «Añadir a lista» (1.8.0): the song [songId], where it is now ([saved], null while it arrives)
 * and what the person ticked so far ([favorite], [inside]); nothing changes until «Hecho».
 */
data class SaveSheet(
    val songId: String,
    val title: String?,
    val saved: com.rubengb.kalena.wearlink.WearSaved? = null,
    val favorite: Boolean = false,
    val inside: Set<String> = emptySet(),
    val busy: Boolean = false,
) {
    /** What «Hecho» sends: only what changed. */
    fun changes(): com.rubengb.kalena.wearlink.WearSave? {
        val before = saved ?: return null
        val was = before.playlists.filter { it.inside }.map { it.id }.toSet()
        val save = com.rubengb.kalena.wearlink.WearSave(
            songId = songId,
            favorite = favorite.takeIf { it != before.favorite },
            add = (inside - was).toList(),
            remove = (was - inside).toList(),
        )
        return save.takeIf { it.favorite != null || it.add.isNotEmpty() || it.remove.isNotEmpty() }
    }
}

/**
 * The cover to show: only if it is the one of what plays (or of the last song, paused); never the
 * previous song's (Jorge's note of 19-oct, point 2). Null meanwhile: its colour shows.
 */
val WatchUi.shownArt: ImageBitmap?
    get() {
        val wanted = state?.artKey ?: last?.artKey
        return art?.takeIf { artKey != null && artKey == wanted }
    }

/** What the cover shows paused when nothing is loaded: the phone's last song, or the one kept here. */
val WatchUi.last: WearLast?
    get() = when {
        // The phone has not answered (yet, or it is out of reach): the one kept on the watch.
        state == null -> savedLast
        state.songId != null -> null
        else -> state.last
    }

/** The time's colour (ARGB) over the cover, and whether it is lighter than what is behind it. */
data class ClockTone(val color: Int, val lighter: Boolean, /** The cover's own lively colour (null when grey). */ val vivid: Int? = null)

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
    /** An album's artist, under its name. */
    val subtitle: String? = null,
)

/** The queue on the phone: the song playing first, then the next ones ([total] in all, -1 while it arrives). */
data class QueueList(val songs: List<WearItem> = emptyList(), val total: Int = -1, val loading: Boolean = true)

/**
 * The songs so far with a new page that starts at [start] put in its place (a page asked twice
 * is never added twice), each song once by its Jellyfin id (never by title: two versions of a
 * song can share it).
 */
internal fun mergePage(songs: List<WearItem>, start: Int, page: List<WearItem>): List<WearItem> =
    (songs.take(start.coerceIn(0, songs.size)) + page).distinctBy { it.id }

class WatchViewModel(app: Application) : AndroidViewModel(app) {

    private val app = app
    private val link = PhoneLink(app)
    private val prefs = app.getSharedPreferences("kalena", android.content.Context.MODE_PRIVATE)

    init {
        if (prefs.contains(ACCENT)) WatchColors.setAccent(prefs.getInt(ACCENT, 0))
    }
    private val _ui = MutableStateFlow(WatchUi(galaxy = prefs.getString(STYLE, null) == WearStyle.GALAXY))
    init {
        // The look of the last time, with the last song's colours, before the phone says anything.
        WatchLook.set(_ui.value.galaxy, null, prefs.getInt(TONE, 0).takeIf { prefs.contains(TONE) })
    }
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
            val saved = withContext(Dispatchers.IO) {
                val last = LastSong.read(app)
                // Its cover, only if it really is that song's (kept with its key since 1.6.1).
                val art = LastSong.art(app)?.takeIf { last?.artKey != null && LastSong.artKey(app) == last.artKey }
                if (last?.artKey != null && art != null && ArtCache.read(app, last.artKey) == null) ArtCache.write(app, last.artKey, art)
                last to art
            }
            val recents = withContext(Dispatchers.IO) { RecentSearches.read(app) }
            val image = saved.second?.let { decode(it) }
            val tone = saved.second?.let { clockTone(it) }
            _ui.update { ui ->
                ui.copy(
                    savedLast = saved.first,
                    // Only while the phone has not said what plays (then its own cover is loaded).
                    art = if (ui.artKey == null && image != null) image else ui.art,
                    artKey = if (ui.artKey == null && image != null) saved.first?.artKey else ui.artKey,
                    clock = if (ui.artKey == null && image != null) tone else ui.clock,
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
        // The watch's own session and what is kept on it (1.8.0).
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                WatchAccount.load(app)
                Downloads.load(app)
            }
            if (Downloads.index.value.lists.isNotEmpty()) Downloads.schedule(app)
        }
        viewModelScope.launch { WatchAccount.session.collect { s -> _ui.update { it.copy(account = s) } } }
        viewModelScope.launch { Downloads.index.collect { d -> _ui.update { it.copy(downloads = d) } } }
        viewModelScope.launch { Downloads.progress.collect { p -> _ui.update { it.copy(downloadProgress = p) } } }
        // The music on the watch's own speaker (1.7.0): its player is what every screen shows.
        viewModelScope.launch {
            WatchSpeaker.state.collect { local -> if (local != null) apply(WearResponse(state = local), local = true) }
        }
    }

    /** Whether the music plays on the watch's own speaker now (1.7.0). */
    val onWatch: Boolean get() = WatchSpeaker.active

    /**
     * «Reloj» / «Móvil» in the volume screen (1.7.0, Rubén, 20-oct): the music passes to the
     * watch's speaker (the phone pauses and hands over what plays), or back to the phone, from
     * the same song and moment.
     */
    fun switchOutput() {
        viewModelScope.launch {
            if (WatchSpeaker.active) {
                handBackToPhone()
            } else {
                val r = call { link.handoff() } ?: return@launch
                val handoff = r.handoff
                when {
                    r.error != null -> _messages.tryEmit(r.error!!)
                    handoff == null || handoff.songs.isEmpty() -> _messages.tryEmit("Actualiza Kalena en el móvil.")
                    else -> {
                        WatchSpeaker.start(app, handoff)
                        _messages.tryEmit("Sonando en el reloj")
                    }
                }
            }
        }
    }

    /**
     * The music from the watch's speaker back to the phone, from the same song and moment: what
     * the phone handed over goes back to its place in the phone's queue; a list kept on the watch
     * plays on the phone from that song, at that second.
     */
    private suspend fun handBackToPhone() {
        val back = WatchSpeaker.handBack()
        val place = if (back == null) WatchSpeaker.downloadedPlace() else null
        WatchSpeaker.stop()
        val r = when {
            back != null -> call { link.control(WearControl(com.rubengb.kalena.wearlink.WearAction.PLAY_AT, positionMs = back.second, queueIndex = back.first)) }
            place != null -> {
                val index = Downloads.load(app).list(place.kind, place.id)?.songIds?.indexOf(place.songId)?.coerceAtLeast(0) ?: 0
                call { link.play(WearItem(place.kind, place.id, place.name), index) }?.also { played ->
                    if (played.error == null && place.positionMs > 0) call(quiet = true) { link.control(WearControl(com.rubengb.kalena.wearlink.WearAction.SEEK, positionMs = place.positionMs)) }
                }
            }
            else -> null
        }
        r?.let {
            it.error?.let { e -> _messages.tryEmit(e) }
            apply(it)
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

    /** The start by sections (1.8.0); the playlists too, for «Biblioteca». */
    fun loadHome() {
        viewModelScope.launch {
            call(quiet = true) { link.home() }?.let { r ->
                r.home?.let { home -> _ui.update { it.copy(home = home.sections) } }
                    // An older Kalena on the phone: the start shows the playlists as before.
                    ?: _ui.update { it.copy(home = emptyList()) }
            }
        }
    }

    // ------------------------------------------------------------------ The watch on its own (1.8.0)

    /**
     * Connects the watch to Jellyfin with its own session (21-oct, 2A): the phone gives the
     * server's addresses and approves the code the watch gets; no password on the watch.
     */
    fun connectWatch() {
        viewModelScope.launch {
            _ui.update { it.copy(connecting = WatchAccount.Step.Asking) }
            val servers = call { link.servers() }?.servers?.urls.orEmpty()
            if (servers.isEmpty()) {
                _ui.update { it.copy(connecting = WatchAccount.Step.Failed("Abre Kalena en el móvil e inténtalo otra vez.")) }
                return@launch
            }
            WatchAccount.connect(
                app,
                servers,
                approve = { code -> runCatching { link.authorize(code).error }.getOrElse { PhoneLink.NO_PHONE } },
                onStep = { step -> _ui.update { it.copy(connecting = step) } },
            )
        }
    }

    fun closeConnecting() = _ui.update { it.copy(connecting = null) }

    fun disconnectWatch() {
        viewModelScope.launch { WatchAccount.disconnect(app) }
    }

    /** «Descargar» on a playlist or album: first what it would take against the space left. */
    fun askDownload(kind: String, id: String, name: String) {
        val session = WatchAccount.load(app)
        if (session == null) {
            _ui.update { it.copy(downloadAsk = DownloadAsk(kind, id, name, problem = "Conecta el reloj a Jellyfin en Ajustes para descargar.")) }
            return
        }
        _ui.update { it.copy(downloadAsk = DownloadAsk(kind, id, name)) }
        viewModelScope.launch {
            val plan = runCatching { Downloads.plan(app, session, kind, id) }.getOrNull()
            _ui.update { ui ->
                val ask = ui.downloadAsk?.takeIf { it.kind == kind && it.id == id } ?: return@update ui
                ui.copy(downloadAsk = if (plan == null) ask.copy(problem = "El reloj no llega a Jellyfin. Conéctalo a la wifi.") else ask.copy(plan = plan))
            }
        }
    }

    fun confirmDownload() {
        val ask = _ui.value.downloadAsk ?: return
        _ui.update { it.copy(downloadAsk = null) }
        if (ask.plan?.fits != true) return
        viewModelScope.launch {
            Downloads.add(app, ask.kind, ask.id, ask.name)
            _messages.tryEmit("Se descargará con wifi y el reloj cargando")
        }
    }

    fun closeDownloadAsk() = _ui.update { it.copy(downloadAsk = null) }

    fun removeDownload(kind: String, id: String) {
        viewModelScope.launch { Downloads.remove(app, kind, id) }
    }

    fun removeAllDownloads() {
        viewModelScope.launch { Downloads.removeAll(app) }
    }

    fun setDownloadQuality(kbps: Int) {
        viewModelScope.launch { Downloads.setQuality(app, kbps) }
    }

    /** A list kept on the watch plays on the watch itself, from [startIndex] (with or without the phone). */
    fun playDownloaded(kind: String, id: String, startSongId: String? = null, shuffle: Boolean = false) {
        val index = Downloads.load(app)
        val list = index.list(kind, id) ?: return
        val songs = list.songIds.mapNotNull { index.songs[it] }
        if (songs.isEmpty()) {
            _messages.tryEmit("Todavía no se ha descargado ninguna canción")
            return
        }
        // By the song itself (the screen may list only the downloaded ones, not the whole list).
        val start = startSongId?.let { wanted -> songs.indexOfFirst { it.id == wanted } }?.takeIf { it >= 0 } ?: 0
        WatchSpeaker.startDownloaded(app, kind, id, list.name, songs, start, shuffle)
    }

    /** «Tu biblioteca» → «Artistas» or «Álbumes» ([which]): from the start. */
    fun openLibrary(which: String) {
        // The same list already there or on its way: kept; empty after a failure: asked again.
        _ui.value.libraryList?.takeIf { it.which == which && (it.loading || it.items.isNotEmpty()) }?.let { return }
        libraryJob?.cancel()
        _ui.update { it.copy(libraryList = LibraryList(which)) }
        loadMoreLibrary()
    }

    /** The next page of the open artists or albums (as the list nears its end). */
    fun loadMoreLibrary() {
        val list = _ui.value.libraryList ?: return
        if (libraryJob?.isActive == true) return
        if (list.total >= 0 && list.items.size >= list.total) return
        libraryJob = viewModelScope.launch {
            val r = call(quiet = true) { link.libraryPage(list.which, list.items.size, PAGE_SIZE) }
            _ui.update { ui ->
                val now = ui.libraryList?.takeIf { it.which == list.which } ?: return@update ui
                // Not reached: it stays open to be asked again (never «No hay…» for a failure).
                val got = r?.page ?: return@update ui.copy(libraryList = now.copy(loading = false))
                ui.copy(libraryList = now.copy(items = mergePage(now.items, got.start, got.songs), total = got.total, loading = false))
            }
        }
    }

    private var libraryJob: kotlinx.coroutines.Job? = null

    /** «Reproducir en…» opens: the devices the music can play on, asked again each time. */
    fun loadDevices() {
        _ui.update { it.copy(devices = null) }
        viewModelScope.launch {
            val r = call(quiet = true) { link.devices() }
            _ui.update { it.copy(devices = r?.devices) }
        }
    }

    /**
     * The music to the device [id] (21-oct, 2B), from the same point: from the watch's speaker it
     * first goes back to the phone, which then passes it on.
     */
    fun playOn(id: String) {
        viewModelScope.launch {
            if (WatchSpeaker.active) {
                handBackToPhone()
                if (id == com.rubengb.kalena.wearlink.WearDevice.PHONE) {
                    loadDevices()
                    return@launch
                }
            }
            val r = call { link.playOn(id) } ?: return@launch
            r.error?.let { _messages.tryEmit(it) }
            apply(r)
            // A moment later, which one is playing now.
            kotlinx.coroutines.delay(DEVICES_SETTLE_MS)
            loadDevices()
        }
    }

    /** «Añadir a lista» opens for what plays (1.8.0). */
    fun openSave() {
        val state = _ui.value.state ?: return
        val songId = state.songId ?: return
        _ui.update { it.copy(saving = SaveSheet(songId, state.title, favorite = state.favorite)) }
        viewModelScope.launch {
            val r = call { link.saved(songId) }
            val saved = r?.saved
            _ui.update { ui ->
                val now = ui.saving?.takeIf { it.songId == songId } ?: return@update ui
                if (saved == null) {
                    r?.error?.let { _messages.tryEmit(it) } ?: if (r != null) _messages.tryEmit("Actualiza Kalena en el móvil.") else Unit
                    ui.copy(saving = null)
                } else {
                    ui.copy(saving = now.copy(saved = saved, favorite = saved.favorite, inside = saved.playlists.filter { it.inside }.map { it.id }.toSet()))
                }
            }
        }
    }

    /** Ticks or unticks favourites ([playlistId] null) or a playlist; nothing is sent yet. */
    fun toggleSave(playlistId: String?) {
        _ui.update { ui ->
            val s = ui.saving ?: return@update ui
            if (s.saved == null || s.busy) return@update ui
            ui.copy(
                saving = if (playlistId == null) s.copy(favorite = !s.favorite)
                else s.copy(inside = if (playlistId in s.inside) s.inside - playlistId else s.inside + playlistId),
            )
        }
    }

    /** «Hecho»: what changed goes to the phone; [onDone] when it is saved (or nothing changed). */
    fun finishSave(onDone: () -> Unit) {
        val s = _ui.value.saving ?: return onDone()
        val save = s.changes()
        if (save == null) {
            _ui.update { it.copy(saving = null) }
            onDone()
            return
        }
        _ui.update { it.copy(saving = s.copy(busy = true)) }
        viewModelScope.launch {
            val r = call { link.save(save) }
            _ui.update { it.copy(saving = null) }
            when {
                r == null -> Unit
                r.error != null -> _messages.tryEmit(r.error!!)
                else -> _messages.tryEmit("Guardado")
            }
            onDone()
        }
    }

    fun closeSave() {
        _ui.update { it.copy(saving = null) }
    }

    /** What is playing now (asked every few seconds while the watch shows Kalena). Whether the phone answered. */
    suspend fun refreshState(): Boolean {
        if (WatchSpeaker.active) return true
        val r = call(quiet = true) { link.state() } ?: return false
        apply(r)
        return true
    }

    fun play(item: WearItem, startIndex: Int = 0, shuffle: Boolean = false, newestFirst: Boolean = false) {
        // Something new from the lists plays on the phone, as always: the watch's speaker stops.
        if (WatchSpeaker.active) WatchSpeaker.stop()
        viewModelScope.launch {
            call { link.play(item, startIndex, shuffle, newestFirst) }?.let { r ->
                r.error?.let { _messages.tryEmit(it) }
                apply(r)
            }
        }
    }

    fun control(action: String, minutes: Int? = null, positionMs: Long? = null, queueIndex: Int? = null, volumeStep: Int? = null) {
        if (WatchSpeaker.active) {
            localControl(action, positionMs, queueIndex, volumeStep)
            return
        }
        viewModelScope.launch {
            call { link.control(WearControl(action, minutes, positionMs, queueIndex, volumeStep)) }?.let { r ->
                r.error?.let { _messages.tryEmit(it) }
                apply(r)
            }
        }
    }

    /** The controls while the music plays on the watch (1.7.0): its own player. */
    private fun localControl(action: String, positionMs: Long?, queueIndex: Int?, volumeStep: Int?) {
        val a = com.rubengb.kalena.wearlink.WearAction
        when (action) {
            a.TOGGLE -> WatchSpeaker.toggle()
            a.NEXT -> WatchSpeaker.next()
            a.PREVIOUS -> WatchSpeaker.previous()
            a.SEEK -> positionMs?.let(WatchSpeaker::seek)
            a.SKIP_TO -> queueIndex?.let(WatchSpeaker::skipTo)
            a.SHUFFLE -> WatchSpeaker.shuffle()
            a.REPEAT -> WatchSpeaker.cycleRepeat()
            a.VOLUME_SET -> volumeStep?.let(WatchSpeaker::setVolume)
            a.VOLUME_UP -> WatchSpeaker.volumeBy(1)
            a.VOLUME_DOWN -> WatchSpeaker.volumeBy(-1)
            else -> _messages.tryEmit("Con la música en el móvil")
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
    fun openPlaylist(id: String, name: String, kind: String = com.rubengb.kalena.wearlink.WearKind.PLAYLIST, subtitle: String? = null) {
        if (_ui.value.playlist?.let { it.id == id && it.kind == kind } == true) return
        pageJob?.cancel()
        // Kept on the watch and the phone out of reach: its songs from here (1.8.0).
        val kept = Downloads.load(app).let { index -> index.list(kind, id)?.let { it to index } }
        if (kept != null && _ui.value.problem != null) {
            val (list, index) = kept
            val songs = list.songIds.mapNotNull { index.songs[it] }.map { WearItem(com.rubengb.kalena.wearlink.WearKind.SONG, it.id, it.title, it.artist) }
            _ui.update { it.copy(playlist = PlaylistPage(id, name, songs, songs.size, songs.sumOf { s -> index.songs[s.id]?.durationMs ?: 0 }, loading = false, kind = kind, subtitle = subtitle)) }
            return
        }
        _ui.update { it.copy(playlist = PlaylistPage(id, name, kind = kind, subtitle = subtitle)) }
        loadMoreSongs()
    }

    /** The page of songs on its way (one at a time). */
    private var pageJob: kotlinx.coroutines.Job? = null

    /** «Cola» opens, or the song changes while it is open: the queue from the start. */
    fun openQueue() {
        queueJob?.cancel()
        // On the watch's speaker: its own queue (its songs, by their place here).
        if (WatchSpeaker.active) {
            val songs = WatchSpeaker.queue().map { (i, song) ->
                WearItem(com.rubengb.kalena.wearlink.WearKind.SONG, song.id, song.title, song.artist, queueIndex = i)
            }
            _ui.update { it.copy(queue = QueueList(songs, songs.size, loading = false)) }
            return
        }
        _ui.update { it.copy(queue = QueueList(songs = it.queue?.songs.orEmpty())) }
        loadMoreQueue(fromStart = true)
    }

    /** The next songs of the queue (as the list nears its end). */
    fun loadMoreQueue(fromStart: Boolean = false) {
        if (WatchSpeaker.active) return
        val queue = _ui.value.queue ?: return
        if (queueJob?.isActive == true) return
        val start = if (fromStart) 0 else queue.songs.size
        if (!fromStart && queue.total >= 0 && start >= queue.total) return
        queueJob = viewModelScope.launch {
            val r = call(quiet = true) { link.queuePage(start, PAGE_SIZE) }
            _ui.update { ui ->
                val now = ui.queue ?: return@update ui
                val got = r?.page ?: return@update ui.copy(queue = now.copy(loading = false))
                ui.copy(queue = QueueList(mergePage(if (fromStart) emptyList() else now.songs, got.start, got.songs), got.total, loading = false))
            }
        }
    }

    private var queueJob: kotlinx.coroutines.Job? = null

    fun closeQueue() {
        queueJob?.cancel()
        _ui.update { it.copy(queue = null) }
    }

    /** The next songs of the open playlist (as the list nears its end). */
    fun loadMoreSongs() {
        val page = _ui.value.playlist ?: return
        // One page at a time: the first one was asked twice (on opening, and by the empty list
        // seeming to be at its end) and every song showed twice (Jorge's note of 13-oct, night).
        if (pageJob?.isActive == true) return
        if (page.total >= 0 && page.songs.size >= page.total) return
        _ui.update { it.copy(playlist = page.copy(loading = true)) }
        pageJob = viewModelScope.launch {
            val r = call {
                when (page.kind) {
                    com.rubengb.kalena.wearlink.WearKind.ARTIST -> link.artistPage(page.id, page.songs.size, PAGE_SIZE)
                    com.rubengb.kalena.wearlink.WearKind.ALBUM -> link.albumPage(page.id, page.songs.size, PAGE_SIZE)
                    else -> link.playlistPage(page.id, page.songs.size, PAGE_SIZE)
                }
            }
            _ui.update { ui ->
                val now = ui.playlist?.takeIf { it.id == page.id && it.kind == page.kind } ?: return@update ui
                val got = r?.page
                if (got == null) {
                    r?.error?.let { _messages.tryEmit(it) }
                    ui.copy(playlist = now.copy(loading = false, total = if (now.total < 0) now.songs.size else now.total))
                } else {
                    ui.copy(playlist = now.copy(songs = mergePage(now.songs, got.start, got.songs), total = got.total, durationMs = got.durationMs, loading = false))
                }
            }
        }
    }

    /** Material's colours: the song's (from the phone, or from its cover without it). */
    private fun look() {
        val ui = _ui.value
        // (A cover with no lively colour is a grey one.)
        val art = ui.state?.artColor ?: ui.shownArt?.let { ui.clock?.vivid ?: GREY }
        val accent = ui.state?.accentColor
        // Nothing known of this song's colour yet: the one before stays.
        if (art == null && accent == null && WatchLook.material == !ui.galaxy) return
        WatchLook.set(ui.galaxy, art, accent)
        val tone = accent ?: art ?: return
        if (tone != prefs.getInt(TONE, 0)) prefs.edit().putInt(TONE, tone).apply()
    }

    /** The covers in big (Inicio's cards, a page's top): only the last [BIG_KEPT], they weigh. */
    private val bigOrder = ArrayDeque<String>()
    private val bigSlot = Semaphore(1)
    fun bigCover(kind: String, id: String) {
        val key = "$BIG$kind:$id"
        if (key in bigOrder) { bigOrder.remove(key); bigOrder.addLast(key); return }
        bigOrder.addLast(key)
        while (bigOrder.size > BIG_KEPT) { val old = bigOrder.removeFirst(); _covers.update { it - old } }
        viewModelScope.launch {
            // One at a time and after the small ones; not at all if it went by before its turn. One that does
            // not come says nothing of the phone: the small one is there.
            val bytes = bigSlot.withPermit {
                while (coverSlots.availablePermits == 0 && key in bigOrder) kotlinx.coroutines.delay(BIG_WAIT_MS)
                if (key !in bigOrder) return@launch
                try { link.cover(kind, id, BIG_SIZE) } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            }
            val image = bytes?.let { decode(it) }
            if (image == null) { bigOrder.remove(key); return@launch }
            if (key in bigOrder) _covers.update { it + (key to image) }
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

    private suspend fun apply(r: WearResponse, local: Boolean = false) {
        val state = r.state ?: return
        // While the music is on the watch's speaker, the phone's (paused) state is not shown.
        if (!local && WatchSpeaker.active) return
        val galaxy = state.style?.let { it == WearStyle.GALAXY }
        if (state.style != null && state.style != prefs.getString(STYLE, null)) prefs.edit().putString(STYLE, state.style).apply()
        // The phone's palette (Jorge, 10-nov), kept for the next start.
        if (!local) WatchColors.setAccent(state.appAccent)
        if (!local && state.appAccent != prefs.getInt(ACCENT, 0).takeIf { prefs.contains(ACCENT) }) {
            prefs.edit().apply { if (state.appAccent != null) putInt(ACCENT, state.appAccent) else remove(ACCENT) }.apply()
        }
        _ui.update { it.copy(state = state, stateAt = System.currentTimeMillis(), problem = null, galaxy = galaxy ?: it.galaxy) }
        look()
        // The watch face's icon follows what plays (also if a message from the phone got lost).
        NowPlayingIcon.sync(app, state.isPlaying && state.songId != null, state.title, state.artist)
        NowPlayingIcon.state(app, state)
        if (!local) PhoneWatchdog.heard(app, state)
        when {
            state.songId != null -> withContext(Dispatchers.IO) { LastSong.remember(app, state) }
            // The phone has nothing saved either (first use, signed out): «Nada sonando».
            state.last == null -> {
                withContext(Dispatchers.IO) { LastSong.forget(app) }
                _ui.update { it.copy(savedLast = null) }
            }
        }
        // The cover of what plays, or of the last song with nothing loaded: fetched on its own,
        // so the next change from the phone never waits for it (before, a slow cover held up the
        // pause, shuffle… that came after it: Jorge's note of 13-oct, night).
        val key = state.artKey ?: state.last?.artKey
        // A cover that did not come (the phone busy, a message lost: Jorge's review of 2.46.0,
        // point 6) is asked again with the next news from the phone, not given up for good.
        val failed = artFailed
        val retry = key != null && key == artKey && failed != null && failed.first == key &&
            System.currentTimeMillis() - failed.second >= ART_ASK_AGAIN_MS && artJob?.isActive != true
        if (key != artKey || retry) {
            artKey = key
            artFailed = null
            artJob?.cancel()
            artJob = viewModelScope.launch { loadArt(key) }
        }
    }

    private var artJob: kotlinx.coroutines.Job? = null
    /** The cover that could not be had, and when: asked again a little later ([ART_ASK_AGAIN_MS]). */
    private var artFailed: Pair<String, Long>? = null

    /**
     * The cover with [key]: kept on the watch, at once; if not, asked to the phone (its colour
     * shows meanwhile) and then kept. If the phone cannot be reached, what is shown stays.
     */
    private suspend fun loadArt(key: String?) {
        if (key == null) {
            _ui.update { it.copy(art = null, artKey = null, clock = null, artLoading = false) }
            return
        }
        val kept = withContext(Dispatchers.IO) { ArtCache.read(app, key) ?: Downloads.art(app, key) }
        if (kept != null) {
            show(kept, key)
            return
        }
        // Not the previous song's cover meanwhile: this one's colour.
        _ui.update { it.copy(art = null, artKey = null, clock = null, artLoading = true) }
        // Not there in a few seconds (the phone busy, a message lost): asked again, a few times.
        var bytes: ByteArray? = null
        for (attempt in 0 until ART_ATTEMPTS) {
            if (attempt > 0) kotlinx.coroutines.delay(ART_RETRY_MS)
            if (artKey != key) return
            bytes = call(quiet = true) { link.art(key) }
            if (bytes != null) break
        }
        // Another song came meanwhile: this cover is not shown (it is still kept, under its own key).
        if (artKey != key) {
            if (bytes != null && bytes.isNotEmpty()) withContext(Dispatchers.IO) { ArtCache.write(app, key, bytes) }
            return
        }
        when {
            bytes == null -> {
                artFailed = key to System.currentTimeMillis()
                _ui.update { it.copy(artLoading = false) }
            }
            bytes.isEmpty() -> _ui.update { it.copy(art = null, artKey = null, clock = null, artLoading = false) }
            else -> {
                withContext(Dispatchers.IO) { ArtCache.write(app, key, bytes) }
                show(bytes, key)
            }
        }
    }

    private suspend fun show(bytes: ByteArray, key: String) {
        val image = decode(bytes)
        val tone = clockTone(bytes)
        // Another song came while it was being read: not shown.
        if (artKey != key) return
        withContext(Dispatchers.IO) { LastSong.rememberArt(app, bytes, key) }
        _ui.update { it.copy(art = image, artKey = key, clock = tone, artLoading = false) }
        look()
    }

    /** The time's colour for the cover in [bytes] (worked out on a small copy of it). */
    private suspend fun clockTone(bytes: ByteArray): ClockTone? = withContext(Dispatchers.Default) {
        if (bytes.isEmpty()) return@withContext null
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
        val small = android.graphics.Bitmap.createScaledBitmap(full, TONE_SIZE, TONE_SIZE, true)
        val pixels = IntArray(TONE_SIZE * TONE_SIZE)
        small.getPixels(pixels, 0, TONE_SIZE, 0, 0, TONE_SIZE, TONE_SIZE)
        val (color, lighter) = ClockColor.of(pixels, TONE_SIZE, TONE_SIZE)
        ClockTone(color, lighter, ClockColor.vivid(pixels))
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
        /** A cover that does not come: asked again this many times, this far apart. */
        private const val ART_ATTEMPTS = 3
        private const val ART_RETRY_MS = 3_000L
        /** After the attempts failed, the same cover is asked again no sooner than this. */
        private const val ART_ASK_AGAIN_MS = 10_000L
        /** The phone's style, kept for when it cannot be reached. */
        private const val STYLE = "style"
        private const val ACCENT = "app_accent"
        /** Covers in lists: small (they are shown at about 48 dp). */
        private const val COVER_SIZE = 120
        /** As wide as the watch's screen (the phone gives 240 at most before 3.18.10). */
        private const val BIG_SIZE = 450
        private const val BIG_KEPT = 16
        private const val BIG_WAIT_MS = 120L
        /** The last song's colour, for the first moment of the next time. */
        private const val TONE = "materialTone"
        private const val TONE_SIZE = 32
        /** After moving the music, the devices are read again this much later. */
        private const val DEVICES_SETTLE_MS = 2_500L
    }
}
