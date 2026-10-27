package com.rubengb.kalena.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rubengb.kalena.desktop.data.Images
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Prefs
import com.rubengb.kalena.desktop.data.Session
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.Store
import com.rubengb.kalena.desktop.player.Engine
import com.rubengb.kalena.desktop.player.Player
import com.rubengb.kalena.desktop.ui.Look
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Where the main window is. */
sealed interface Route {
    data class Library(val tab: LibraryTab = LibraryTab.SONGS) : Route
    data object Playlists : Route
    data object Search : Route
    data object Settings : Route
    data class Album(val id: String) : Route
    data class Artist(val id: String, val name: String) : Route
    data class Playlist(val id: String, val name: String) : Route
    /** The profile, as on the phone (Windows list 2, point 5). */
    data object Profile : Route
    /** «Actualizaciones», its own page from the profile (Windows list 3, point 1). */
    data object Updates : Route
}

/** Where Kalena's own updater is (Ajustes → Actualizaciones and the bar at the top). */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: com.rubengb.kalena.desktop.data.UpdateInfo) : UpdateState
    data class Downloading(val info: com.rubengb.kalena.desktop.data.UpdateInfo, val fraction: Float) : UpdateState
    data class Ready(val info: com.rubengb.kalena.desktop.data.UpdateInfo, val file: java.io.File) : UpdateState
    data class Failed(val message: String, val info: com.rubengb.kalena.desktop.data.UpdateInfo?) : UpdateState
}

enum class LibraryTab(val label: String) { SONGS("Canciones"), ALBUMS("Álbumes"), ARTISTS("Artistas"), PLAYLISTS("Playlists") }

/**
 * Everything Kalena for Windows holds while open: the session, the look, where the window is, the
 * player and whether its panel, the full player or the floating mini player are showing.
 */
class AppState(
    val store: Store,
    val jellyfin: Jellyfin,
    engine: () -> Engine?,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val images = Images(jellyfin)

    var prefs by mutableStateOf(store.prefs())
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    val look: Look get() = Look.of(prefs.galaxy, prefs.reduceMotion)

    private val stack = mutableStateListOf<Route>(Route.Library())
    val route: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    /** The panel at the right with what is playing (it can be hidden). */
    var panelShown by mutableStateOf(true)
    /** The player over the whole window, with lyrics and queue beside it. */
    var fullPlayer by mutableStateOf(false)
    /**
     * The mini player (Windows list 2, point 3): Kalena's own window, shrunk; never a second
     * window next to it (the big one hides while it shows, one icon on the taskbar).
     */
    var miniShown by mutableStateOf(false)

    /** Each playlist's own cover, once the list of playlists has been read (its page shows it). */
    val playlistArt = mutableMapOf<String, com.rubengb.kalena.desktop.data.Art>()

    /** What is typed in «Buscar» (the box in the bar of sections, Galaxy). */
    var searchTerm by mutableStateOf("")

    /** The window has the focus (the glass of Galaxy goes solid when it has not, as Windows'). */
    var windowFocused by mutableStateOf(true)
    /** Where the window's inside is on the screen (pixels), so the glass shows the right part of the wallpaper. */
    var windowOrigin by mutableStateOf(androidx.compose.ui.unit.IntOffset.Zero)

    /** The profile, once read (null meanwhile). */
    var profile by mutableStateOf<com.rubengb.kalena.desktop.data.Profile?>(null)
        private set

    /** Reads the profile again (opening it, and after signing in). */
    fun loadProfile() {
        scope.launch { profile = runCatching { jellyfin.profile() }.getOrNull() ?: profile }
    }

    /** The places of the bar of sections (Ajustes → Inicio y barra), without the empty ones. */
    val navSections: List<com.rubengb.kalena.desktop.data.NavSection>
        get() = prefs.navPositions.mapNotNull { n -> com.rubengb.kalena.desktop.data.NavSection.entries.firstOrNull { it.name == n } }
            .filter { it != com.rubengb.kalena.desktop.data.NavSection.NADA }

    val playlistNames: com.rubengb.kalena.desktop.data.PlaylistNames
        get() = com.rubengb.kalena.desktop.data.PlaylistNames.entries.firstOrNull { it.name == prefs.playlistNames }
            ?: com.rubengb.kalena.desktop.data.PlaylistNames.COVER_COUNT_BELOW

    val miniCorner: com.rubengb.kalena.desktop.data.MiniCorner
        get() = com.rubengb.kalena.desktop.data.MiniCorner.entries.firstOrNull { it.name == prefs.miniCorner }
            ?: com.rubengb.kalena.desktop.data.MiniCorner.BOTTOM_RIGHT
    /** A sentence to show for a moment (errors, «Añadida a la cola»…). */
    var message by mutableStateOf<String?>(null)

    /** The player, once mpv has started (null while it cannot: a sentence says why). */
    val player: Player?
    val playerProblem: String?
    private val engine: Engine?

    init {
        var problem: String? = null
        val e = runCatching { engine() }.onFailure { problem = "No se ha podido iniciar el reproductor (mpv)." }.getOrNull()
        if (e == null && problem == null) problem = "Falta el reproductor (mpv). Vuelve a instalar Kalena."
        playerProblem = problem
        this.engine = e
        player = e?.let { en ->
            Player(en, scope, urlOf = { jellyfin.streamUrl(it.id) }, report = object : Player.Reporter {
                override fun playing(song: Song) { scope.launch { jellyfin.reportPlaying(song.id) } }
                override fun progress(song: Song, positionMs: Long, paused: Boolean) { scope.launch { jellyfin.reportProgress(song.id, positionMs, paused) } }
                override fun stopped(song: Song, positionMs: Long) { scope.launch { jellyfin.reportStopped(song.id, positionMs) } }
            }, volume = prefs.volume)
        }
        store.session()?.let { signedIn(it) }
    }

    fun signedIn(s: Session) {
        jellyfin.session = s
        engineHeaders()
        store.keep(s)
        session = s
    }

    /** mpv sends the session's header with each song (the token never goes in an address). */
    private fun engineHeaders() {
        runCatching { engine?.setHeaders(jellyfin.streamHeaders()) }
    }

    fun signOut() {
        scope.launch {
            player?.stop()
            runCatching { jellyfin.signOut() }
            store.forget()
            session = null
            stack.clear()
            stack.add(Route.Library())
        }
    }

    fun go(r: Route) {
        fullPlayer = false
        // The sections start their own history. Ajustes and Actualizaciones open over the profile
        // (Windows list 3, point 13: back takes there).
        if (r is Route.Library || r == Route.Playlists || r == Route.Search || r == Route.Profile) stack.clear()
        if (r == Route.Settings && route == Route.Settings) return
        if (r == Route.Updates && route == Route.Updates) return
        if (r == Route.Profile) loadProfile()
        stack.add(r)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun setStyle(galaxy: Boolean) { prefs = store.update { it.copy(galaxy = galaxy) } }
    fun setReduceMotion(on: Boolean) { prefs = store.update { it.copy(reduceMotion = on) } }
    fun saveVolume(v: Int) { prefs = store.update { it.copy(volume = v) } }
    fun updatePrefs(change: (Prefs) -> Prefs) { prefs = store.update(change) }

    fun say(text: String) { message = text }

    // ------------------------------------------------------------------ Actualizaciones

    val updater = com.rubengb.kalena.desktop.data.Updater(jellyfin.httpClient)
    /** If the last installation did not get applied, it says so here (Jorge, 27-oct). */
    var update by mutableStateOf<UpdateState>(
        updater.lastResult(BuildInfo.VERSION)?.let { UpdateState.Failed(it, null) } ?: UpdateState.Idle,
    )
        internal set
    /** The bar at the top with «Actualización disponible», until «Más tarde». */
    var updateBarHidden by mutableStateOf(false)
    /** Closes Kalena as the window's ✕ does (set by the window). */
    var quit: () -> Unit = {}
    private var updateJob: kotlinx.coroutines.Job? = null

    /** Asks the «windows» release whether there is a newer Kalena ([quiet]: no sentence if it fails). */
    fun checkForUpdate(quiet: Boolean = false) {
        if (update is UpdateState.Checking || update is UpdateState.Downloading || update is UpdateState.Ready) return
        // A failed installation stays told until the version is offered again (with «Reintentar»).
        val failedInstall = (update as? UpdateState.Failed)?.takeIf { it.info == null && quiet }?.message
        update = UpdateState.Checking
        updateJob = scope.launch {
            update = try {
                val info = updater.check(BuildInfo.VERSION)
                val now = System.currentTimeMillis()
                prefs = store.update { it.copy(lastUpdateCheck = now) }
                when {
                    info == null -> UpdateState.UpToDate
                    failedInstall != null -> UpdateState.Failed(failedInstall, info)
                    else -> UpdateState.Available(info)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (quiet) UpdateState.Idle else UpdateState.Failed(e.message ?: "No se ha podido comprobar si hay actualizaciones.", null)
            }
        }
    }

    /** Downloads the offered version; once checked, it is ready to install. */
    fun downloadUpdate() {
        val info = when (val u = update) {
            is UpdateState.Available -> u.info
            is UpdateState.Failed -> u.info ?: return
            else -> return
        }
        update = UpdateState.Downloading(info, 0f)
        updateJob = scope.launch {
            update = try {
                val file = updater.download(info) { f -> scope.launch { if (update is UpdateState.Downloading) update = UpdateState.Downloading(info, f) } }
                UpdateState.Ready(info, file)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed(e.message ?: "No se ha podido descargar la actualización.", info)
            }
        }
    }

    fun cancelUpdate() {
        val u = update
        if (u is UpdateState.Downloading) {
            updateJob?.cancel()
            update = UpdateState.Available(u.info)
        }
    }

    /** Hands the installer to Windows and closes Kalena; the new one opens by itself. */
    fun installUpdate() {
        val u = update as? UpdateState.Ready ?: return
        try {
            updater.install(u.file, u.info.version)
            quit()
        } catch (e: Exception) {
            update = UpdateState.Failed(e.message ?: "No se ha podido instalar la actualización.", u.info)
        }
    }

    /** Where the window last was when not maximised (screen pixels). */
    var lastBounds: com.rubengb.kalena.desktop.data.WindowBounds? = prefs.windowBounds

    /** Kept on closing, for the next time it opens (Jorge's list 1, point 2). */
    fun saveWindow(maximized: Boolean) {
        prefs = store.update { it.copy(maximized = maximized, windowBounds = lastBounds ?: it.windowBounds) }
    }

    /**
     * The list of the screen showing (Jorge's list 1, point 1): arrows, Re Pág / Av Pág and
     * Inicio / Fin move it. Set by each screen while it shows.
     */
    var scrollTarget: com.rubengb.kalena.desktop.ui.ScrollTarget? = null

    /** A key for the list of the screen showing; true if it was used. */
    fun scrollKeys(key: androidx.compose.ui.input.key.Key): Boolean {
        val t = scrollTarget ?: return false
        if (fullPlayer) return false
        val step = when (key) {
            androidx.compose.ui.input.key.Key.DirectionDown -> 80f
            androidx.compose.ui.input.key.Key.DirectionUp -> -80f
            androidx.compose.ui.input.key.Key.PageDown -> t.page()
            androidx.compose.ui.input.key.Key.PageUp -> -t.page()
            androidx.compose.ui.input.key.Key.MoveHome -> { t.toStart(); return true }
            androidx.compose.ui.input.key.Key.MoveEnd -> { t.toEnd(); return true }
            else -> return false
        }
        t.by(step)
        return true
    }

    /** Favourite on or off in Jellyfin; [done] gets the new state (or the old one if it failed). */
    fun favorite(itemId: String, on: Boolean, done: (Boolean) -> Unit = {}) {
        scope.launch {
            val ok = runCatching { jellyfin.setFavorite(itemId, on) }.isSuccess
            if (!ok) say("No se ha podido cambiar el favorito.")
            done(if (ok) on else !on)
        }
    }
}
