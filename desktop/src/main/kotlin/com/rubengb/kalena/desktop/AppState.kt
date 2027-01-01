package com.rubengb.kalena.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rubengb.kalena.desktop.data.Images
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Prefs
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.data.RadioStation
import com.rubengb.kalena.desktop.data.Session
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.Store
import com.rubengb.kalena.desktop.player.Engine
import com.rubengb.kalena.desktop.player.Player
import com.rubengb.kalena.desktop.ui.Look
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The pages of Ajustes (Jorge, 12-nov: «los ajustes que tiene Android … con la disposición de los
 * Ajustes de Windows; Inicio sería la pantalla de Perfil»), in the order of its list at the left.
 */
enum class SettingsSection(val title: String) {
    HOME("Inicio"), SOUND("Sonido"), PLAYBACK("Reproducción"), DESIGN("Diseño"), BAR("Barra de arriba"),
    LIBRARY("Biblioteca"), RADIO("Radio"), MINI("Minirreproductor"), STORAGE("Almacenamiento"), ABOUT("Acerca de Kalena"),
    UPDATES("Actualizaciones"),
}

/** Where the main window is. */
sealed interface Route {
    /**
     * «Biblioteca» in Galaxy (Jorge's review of Windows 1.4.0, «Nueva distribución»): rows of
     * playlists, artists and albums. With Radio, one of the two sections of the bar at the top.
     */
    data object Home : Route
    data class Library(val tab: LibraryTab = LibraryTab.SONGS) : Route
    data object Playlists : Route
    /** «Favoritas»: the songs marked, in columns (Material's window). */
    data object Favorites : Route
    data object Search : Route
    data object Settings : Route
    data class Album(val id: String) : Route
    data class Artist(val id: String, val name: String) : Route
    data class Playlist(val id: String, val name: String) : Route
    /** The profile, as on the phone (Windows list 2, point 5). */
    data object Profile : Route
    /** «Actualizaciones», its own page from the profile (Windows list 3, point 1). */
    data object Updates : Route
    /** Radio (Windows list 3, point 9): the stations added in Ajustes → Radio. */
    data object Radio : Route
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

/** How often the outputs are asked for, besides what mpv says when one changes. */
private const val OUTPUTS_EVERY_MS = 20_000L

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
    /** The covers that move, kept beside the still ones (Material's window). */
    val moving = com.rubengb.kalena.desktop.ui.pc.Moving(jellyfin, java.io.File(images.dir, "moving"))

    /** The artists as Apple Music shows them, and their moving pictures (Material's window). */
    val looks = com.rubengb.kalena.desktop.data.ArtistLooks(jellyfin, java.io.File(images.dir, "apple"))
    internal var clips = com.rubengb.kalena.desktop.data.Clips(java.io.File(images.dir, "clips"))

    var prefs by mutableStateOf(store.prefs())
        private set
    var session by mutableStateOf<Session?>(null)
        private set
    val look: Look get() = Look.of(prefs.galaxy, prefs.reduceMotion)
    /** Material: the colour of the window's bar now (from the cover that plays), for Windows' title bar. */
    var materialChrome by mutableStateOf<androidx.compose.ui.graphics.Color?>(null)
    /** The tab of Galaxy's Biblioteca open (it stays when coming back from an album or an artist). */
    var libraryTab by mutableStateOf(com.rubengb.kalena.desktop.data.LibraryRow.CANCIONES)

    private val stack = mutableStateListOf<Route>(startRoute())

    /** Where Kalena opens: Inicio, in both styles. */
    // One distribution for both styles (Jorge, 23-nov: «Material y Galaxy tengan la misma distribución
    // y opciones y solo cambien el aspecto»): Galaxy's, so Inicio first.
    private fun startRoute(): Route = Route.Home

    /** The section the page shown belongs to (where its history starts). */
    val section: Route get() = stack.first()
    val route: Route get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    /** The panel at the right with what is playing (it can be hidden). */
    var panelShown by mutableStateOf(true)
    /** The player over the whole window, with lyrics and queue beside it. */
    var fullPlayer by mutableStateOf(false)
    /** A picture shown big over the window (Jorge's video of 2-nov); null: none. */
    var zoomed by mutableStateOf<com.rubengb.kalena.desktop.ui.ZoomedPicture?>(null)
    /**
     * The mini player (Windows list 2, point 3): Kalena's own window, shrunk; never a second
     * window next to it (the big one hides while it shows, one icon on the taskbar).
     */
    var miniShown by mutableStateOf(false)
    /** The window minimised or by the clock: nothing in it moves meanwhile (Windows goes on asking for pictures of a minimised one). */
    var away by mutableStateOf(false)

    /** Each playlist's own cover, once the list of playlists has been read (its page shows it). */
    val playlistArt = mutableMapOf<String, com.rubengb.kalena.desktop.data.Art>()

    /**
     * The aurora of the page showing (Galaxy's playlist, artist and album pages): drawn by the
     * window behind everything, the bar at the top too; null on pages without one.
     */
    var pageGlow by mutableStateOf<com.rubengb.kalena.desktop.ui.PageGlow?>(null)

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

    /** Galaxy's sections at the top (Ajustes → Barra de arriba), without the empty places, never none. */
    val galaxyTabs: List<com.rubengb.kalena.desktop.data.GalaxyTab>
        get() = prefs.galaxyTabs.mapNotNull { n -> com.rubengb.kalena.desktop.data.GalaxyTab.entries.firstOrNull { it.name == n } }
            .filter { it != com.rubengb.kalena.desktop.data.GalaxyTab.NADA }.distinct()
            .ifEmpty { listOf(com.rubengb.kalena.desktop.data.GalaxyTab.BIBLIOTECA) }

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
    /** This computer draws the window without its graphics card. */
    var slowScreen by mutableStateOf(false)
    /**
     * What sounds, without the second it is at: for what only needs the song and whether it plays (the window,
     * the icon by the clock, the taskbar), not to be made again with every tick of the time.
     */
    val sounding: kotlinx.coroutines.flow.Flow<com.rubengb.kalena.desktop.player.PlayerState>
        get() = (player?.state ?: kotlinx.coroutines.flow.flowOf(com.rubengb.kalena.desktop.player.PlayerState())).map { it.copy(positionMs = 0) }.distinctUntilChanged()
    val playerProblem: String?
    private val engine: Engine?
    /** Kalena Connect: this computer controlled from the other devices, and sending the music to them. */
    val connect = Connect(this, jellyfin, scope)

    private val skips = com.rubengb.kalena.desktop.data.Skips(java.io.File(store.dir, "skips.json"))
    private val going = com.rubengb.kalena.desktop.data.Going(jellyfin, skips)
    /** Near the end of the queue, with «Reproducción automática» on: what it chooses by is read before it is needed. */
    private fun warmGoing() {
        if (!prefs.autoplay) return
        val s = player?.state?.value ?: return
        if (s.upcoming.size <= 2) scope.launch { pc.loadSongs(); going.warm() }
    }
    /** Where the song playing began (a queue brought half way did not sound until there). */
    @Volatile private var beganAt = 0L
    // (Before the init, which already follows the output: set after it, they would forget what it did.)
    private var outputJob: kotlinx.coroutines.Job? = null
    private var output = "auto"

    init {
        var problem: String? = null
        val e = runCatching { engine() }.onFailure { problem = "No se ha podido iniciar el reproductor (mpv)." }.getOrNull()
        if (e == null && problem == null) problem = "Falta el reproductor (mpv). Vuelve a instalar Kalena."
        playerProblem = problem
        this.engine = e
        player = e?.let { en ->
            // A radio station sounds from its own address and is not reported to Jellyfin (Windows list 3, point 9).
            Player(en, scope, urlOf = { s -> if (Radio.isRadio(s.id)) stationUrl(s.id) else jellyfin.streamUrl(s.id) }, report = object : Player.Reporter {
                override fun playing(song: Song) { beganAt = player?.state?.value?.positionMs?.takeIf { player.state.value.current?.id == song.id } ?: 0L; going.heard(song.id); warmGoing(); if (!Radio.isRadio(song.id)) scope.launch { jellyfin.reportPlaying(song.id, connect.extra()) } }
                override fun progress(song: Song, positionMs: Long, paused: Boolean) { if (!Radio.isRadio(song.id)) scope.launch { jellyfin.reportProgress(song.id, positionMs, paused, connect.extra()) } }
                override fun stopped(song: Song, positionMs: Long) { if (!Radio.isRadio(song.id) && song.durationMs > 0 && positionMs >= song.durationMs * 9 / 10) skips.stopped(song.id, beganAt, positionMs, song.durationMs); if (!Radio.isRadio(song.id)) scope.launch { jellyfin.reportStopped(song.id, positionMs) } }
                override fun skipped(song: Song, positionMs: Long) { if (!Radio.isRadio(song.id) && positionMs < song.durationMs * 9 / 10) skips.stopped(song.id, beganAt, positionMs, song.durationMs) }
                // The output chosen went while it sounded (headphones unplugged): Windows' own, and the same song goes on.
                override fun outputs(list: List<Engine.Output>) { scope.launch { heardOutputs(list) } }
                override fun mended(song: Song): Boolean = if (output == "auto") false else { give("auto"); true }
            }, volume = prefs.volume,
            // Windows' media panel shows the cover too (Jorge, 5-dic: WindLion's island and the panel had none).
            // Always as a still JPEG: animated covers (GIF/WebP in Jellyfin, like the GTA VI album's) left Windows'
            // panel without picture (Jorge, 6-dic).
            coverOf = { s -> if (Radio.isRadio(s.id)) null else s.art?.let { a -> runCatching { jellyfin.imageUrl(a, 300) + "&format=Jpg" }.getOrNull() } })
        }
        // A station that fails or drops says so (it is never skipped).
        player?.let { p ->
            scope.launch {
                p.state.map { it.error to Radio.isRadio(it.current?.id) }.distinctUntilChanged().collect { (error, radio) -> if (radio && error != null) say(error) }
            }
        }
        applyPlayback()
        store.session()?.let { signedIn(it) }
    }

    /** The window is back (from the tray or another Kalena opened): the last song of the other devices, if newer (1.10.0). */
    fun cameBack() {
        scope.launch { connect.resumeLast(notice = true) }
    }

    fun signedIn(s: Session) {
        jellyfin.session = s
        engineHeaders()
        store.keep(s)
        session = s
        connect.start()
    }

    /** mpv sends the session's header with each song (the token never goes in an address). */
    /** An option of the player's at run time (Windows' media panel back to mpv when Kalena cannot tell it). */
    fun engineOption(name: String, value: String) { runCatching { engine?.setOption(name, value) } }

    private fun engineHeaders() {
        runCatching { engine?.setHeaders(jellyfin.streamHeaders()) }
    }

    fun signOut() {
        scope.launch {
            player?.stop()
            connect.stop()
            runCatching { jellyfin.signOut() }
            store.forget()
            session = null
            stack.clear()
            stack.add(startRoute())
            forward.clear()
            pc.forget()
            going.forget()
        }
    }

    fun go(r: Route) {
        fullPlayer = false
        forward.clear()
        // The sections start their own history. Ajustes and Actualizaciones open over the profile
        // (Windows list 3, point 13: back takes there).
        // Galaxy (review of Windows 1.4.0): only Biblioteca, Radio and the profile start one; the
        // rest (an artist, «Ver todos», Buscar…) open over the page they came from, back goes there.
        // Galaxy (Jorge, 4-nov: «en perfil el botón de atrás está deshabilitado»): the profile opens
        // over the page it came from too, so back takes there (both styles since 23-nov).
        val root = r == Route.Home || r == Route.Radio
        if (root) stack.clear()
        if (r == Route.Profile && route == Route.Profile) return
        if (r is Route.Library && route == r) return
        if (r == Route.Settings && route == Route.Settings) return
        if (r == Route.Updates && route == Route.Updates) return
        if (r == Route.Profile) loadProfile()
        if (r == Route.Profile || r == Route.Updates) pc.windowPage = false
        // Ajustes, the profile and Actualizaciones are one window as Windows' Settings: the profile its «Inicio».
        if (r == Route.Profile) settingsSection = SettingsSection.HOME
        if (r == Route.Updates) settingsSection = SettingsSection.UPDATES
        if (r == Route.Settings && route != Route.Profile && route != Route.Updates) loadProfile()
        stack.add(r)
    }

    /**
     * A section of Galaxy's bar at the top (Jorge's list of 8-nov: they can be chosen): it starts
     * its own history, as Biblioteca and Radio always did.
     */
    fun goSection(r: Route) {
        fullPlayer = false
        if (stack.size == 1 && route == r) return
        stack.clear()
        stack.add(r)
    }

    fun back() {
        if (stack.size < 2) return
        pc.flights.leave(route, stack[stack.lastIndex - 1], back = true, depth = stack.lastIndex)
        forward.add(stack.removeAt(stack.lastIndex))
    }

    // ------------------------------------------------------ Material's window, a PC's (29-dic)

    /** The pages left with «Atrás», for «Adelante». */
    private val forward = mutableStateListOf<Route>()
    val canGoForward: Boolean get() = forward.isNotEmpty()
    fun forward() { if (forward.isNotEmpty()) { fullPlayer = false; pc.flights.leave(route, forward.last(), back = false, depth = stack.size); stack.add(forward.removeAt(forward.lastIndex)) } }

    /** Opens [r] over what there is, whatever it is: in a PC's window nothing clears the way back. */
    fun open(r: Route) {
        fullPlayer = false
        if (route == r) return
        pc.flights.leave(route, r, back = false, depth = stack.size)
        if (r == Route.Home || r == Route.Radio) {
            forward.clear()
            stack.add(r)
        } else go(r)
        while (stack.size > 60) stack.removeAt(0)
    }

    /** What Material's window keeps between pages: the library's songs, the playlists. */
    val pc = com.rubengb.kalena.desktop.ui.pc.PcState(this)

    fun setStyle(galaxy: Boolean) {
        val here = route
        prefs = store.update { it.copy(galaxy = galaxy) }
        followOutput(prefs)
        // Chosen in Ajustes: Ajustes stays open.
        if ((here == Route.Settings || here == Route.Profile || here == Route.Updates) && route != here) stack.add(here)
    }
    /** The page of Ajustes open (Ajustes, the profile and Actualizaciones are the same window now). */
    var settingsSection by mutableStateOf(SettingsSection.HOME)

    /** Ajustes → Actualizaciones is open (Windows' InfoBar of a new version is not shown over it). */
    val onUpdatesPage: Boolean
        get() = (route == Route.Settings || route == Route.Profile || route == Route.Updates) && settingsSection == SettingsSection.UPDATES

    /** Ajustes → Sonido and Reproducción, given to the player (at start and on each change). */
    fun applyPlayback(p: com.rubengb.kalena.desktop.data.Prefs = prefs) {
        jellyfin.quality = com.rubengb.kalena.desktop.data.StreamQuality.entries.firstOrNull { it.name == p.streamQuality }?.bitrate
        runCatching { engine?.setOption("replaygain", if (p.normalize) "track" else "no") }
        runCatching { engine?.setOption("audio-exclusive", if (p.exclusive) "yes" else "no") }
        followOutput(p)
        // As on the phone since 3.19.20, in both styles: by what sounded, not only the last song.
        player?.autoplay = if (p.autoplay) { song ->
            val q = player.state.value.queue
            kotlinx.coroutines.withContext(Dispatchers.Main) { pc.loadSongs() }
            going.after((q.filterNot { Radio.isRadio(it.id) }.takeLast(5)).ifEmpty { listOf(song) }, pc.songs?.takeIf { !pc.songsLoading }, q.mapTo(HashSet()) { it.id })
        } else null
    }

    fun setReduceMotion(on: Boolean) { prefs = store.update { it.copy(reduceMotion = on) } }
    fun saveVolume(v: Int) { prefs = store.update { it.copy(volume = v) } }
    fun updatePrefs(change: (Prefs) -> Prefs) {
        val before = prefs
        prefs = store.update(change)
        if (before.streamQuality != prefs.streamQuality || before.normalize != prefs.normalize || before.exclusive != prefs.exclusive || before.audioDevice != prefs.audioDevice || before.autoplay != prefs.autoplay) applyPlayback()
    }

    /**
     * Material's «Salida» (29-dic): the output chosen, only while it is there. mpv does not look for
     * another one by itself: asked for headphones that are gone, no song would sound. Without them,
     * Windows' own; when they are back, them again. (Galaxy has no such setting: Windows' own.)
     */
    private fun followOutput(p: Prefs) {
        outputJob?.cancel()
        val wanted = if (p.galaxy) "auto" else p.audioDevice
        if (wanted == "auto") return give("auto")
        outputJob = scope.launch {
            // (mpv says when one comes or goes, [heardOutputs]; asked now and then too, in case it did not.)
            while (true) {
                kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { engine?.outputs() }.getOrNull() }?.let(::heardOutputs)
                kotlinx.coroutines.delay(OUTPUTS_EVERY_MS)
            }
        }
    }
    private fun heardOutputs(l: List<Engine.Output>) {
        val wanted = if (prefs.galaxy) "auto" else prefs.audioDevice
        if (wanted != "auto") give(if (l.any { it.name == wanted }) wanted else "auto")
    }
    private fun give(name: String) { if (name != output) runCatching { engine?.setOption("audio-device", name) }.onSuccess { output = name } }

    /** The outputs of this computer (asked to mpv, out of the window's thread). */
    suspend fun outputs(): List<Engine.Output> = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { engine?.outputs() }.getOrNull().orEmpty() }

    /** Shows a notice of Windows' (set by the window, which has the icon by the clock). */
    var notice: (title: String, text: String) -> Unit = { _, _ -> }

    fun say(text: String) { message = text }

    /** The first time a new version opens, a sentence says so (Material). */
    fun sayIfUpdated() {
        val before = prefs.lastVersion
        if (before == BuildInfo.VERSION) return
        prefs = store.update { it.copy(lastVersion = BuildInfo.VERSION) }
        if (before.isNotEmpty() && !look.galaxy) say("Kalena se ha actualizado a la ${BuildInfo.VERSION}")
    }

    // ------------------------------------------------------------------ Actualizaciones

    internal var updater = com.rubengb.kalena.desktop.data.Updater(jellyfin.httpClient)
    /** If the last installation did not get applied, it says so here (Jorge, 27-oct). */
    var update by mutableStateOf<UpdateState>(
        updater.lastResult(BuildInfo.VERSION)?.let { UpdateState.Failed(it, null) } ?: UpdateState.Idle,
    )
        internal set
    /** The bar at the top with «Actualización disponible», until «Más tarde». */
    var updateBarHidden by mutableStateOf(false)
    /** Material's card of the new version (Rubén, 29-dic): by itself when Kalena opens, later from its button up by the search. */
    var updateCard by mutableStateOf(false)
    private var offered = false
    private val openedAt = System.currentTimeMillis()
    /** Whether the release has answered since Kalena opened (starting with Windows there may be no network yet). */
    val updateAsked get() = offered
    private var installing = false
    /** Hands the installer to Windows (the tests, to nobody). */
    internal var install: (java.io.File, String) -> Unit = { file, version -> updater.install(file, version) }
    /** «Actualizar» was pressed in the card: once downloaded it installs without asking again. */
    private var oneGo = false

    /** All in one go: it downloads, installs, and Kalena opens again. */
    fun updateNow() {
        oneGo = true
        if (update is UpdateState.Ready) installUpdate() else downloadUpdate()
    }

    /** The card put away: a download goes on, and at the end it waits for the person (the music is not cut without warning). */
    fun putUpdateAway() { updateCard = false; oneGo = false }

    /** Closes Kalena as the window's ✕ does (set by the window). */
    var quit: () -> Unit = {}
    private var updateJob: kotlinx.coroutines.Job? = null

    /** Asks the «windows» release whether there is a newer Kalena ([quiet]: no sentence if it fails). */
    fun checkForUpdate(quiet: Boolean = false) {
        if (update is UpdateState.Checking || update is UpdateState.Downloading || update is UpdateState.Ready || (quiet && updateCard)) return
        val was = update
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
                }.also {
                    // Only the first time it is seen since Kalena opened: never in the middle of using it.
                    if (info != null && quiet && !offered && !onUpdatesPage && !look.galaxy && System.currentTimeMillis() - openedAt < 5 * 60_000) updateCard = true
                    offered = true
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (quiet) was.takeIf { it is UpdateState.Available || it is UpdateState.Failed } ?: UpdateState.Idle else UpdateState.Failed(e.message ?: "No se ha podido comprobar si hay actualizaciones.", null)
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
                UpdateState.Ready(info, file).also {
                    if (oneGo) scope.launch { kotlinx.coroutines.delay(1_200); if (oneGo && update is UpdateState.Ready) installUpdate() }
                }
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
            oneGo = false
        }
    }

    /** Hands the installer to Windows and closes Kalena; the new one opens by itself. */
    fun installUpdate() {
        val u = update as? UpdateState.Ready ?: return
        if (installing) return
        installing = true
        try {
            install(u.file, u.info.version)
            quit()
        } catch (e: Exception) {
            installing = false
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

    // ---------------------------------------------------- Orden (Windows list 3, point 10)

    /** The order of the playlists, as on the phone and shared with it. */
    val playlistOrder: com.rubengb.kalena.desktop.data.PlaylistOrder get() = prefs.playlistOrder
    private val orderLock = kotlinx.coroutines.sync.Mutex()

    private fun setOrder(o: com.rubengb.kalena.desktop.data.PlaylistOrder, share: Boolean = true) {
        prefs = store.update { it.copy(playlistOrder = o) }
        if (share) syncPlaylistOrder()
    }

    /** Orden → [sort]; «Personalizado» the first time starts from the order on screen ([shown]). */
    fun setPlaylistSort(sort: com.rubengb.kalena.desktop.data.PlaylistSort, shown: List<String>) {
        val o = playlistOrder
        val custom = if (sort == com.rubengb.kalena.desktop.data.PlaylistSort.CUSTOM && o.custom.isEmpty()) shown else o.custom
        setOrder(o.copy(sort = sort, custom = custom, modified = System.currentTimeMillis()))
    }

    /** The playlists placed by hand (all of them, in order). */
    fun setPlaylistCustom(ids: List<String>) =
        setOrder(playlistOrder.copy(sort = com.rubengb.kalena.desktop.data.PlaylistSort.CUSTOM, custom = ids, modified = System.currentTimeMillis()))

    /** A playlist started playing here («Última escuchada»). */
    fun markPlaylistPlayed(id: String) =
        setOrder(playlistOrder.copy(lastPlayed = playlistOrder.lastPlayed + (id to System.currentTimeMillis())))

    /** Joins this computer's order with the one in Jellyfin (the phone's) and keeps both the same. Quiet if it fails. */
    fun syncPlaylistOrder() {
        if (session == null) return
        scope.launch {
            orderLock.withLockQuiet {
                val id = com.rubengb.kalena.desktop.data.PlaylistOrder.PREFS_ID
                val client = com.rubengb.kalena.desktop.data.PlaylistOrder.CLIENT
                val remotePrefs = jellyfin.displayPreferences(id, client)
                val remote = com.rubengb.kalena.desktop.data.PlaylistOrder.read(remotePrefs)
                val merged = com.rubengb.kalena.desktop.data.PlaylistOrder.merge(playlistOrder, remote)
                if (merged != playlistOrder) setOrder(merged, share = false)
                if (merged != remote) jellyfin.saveDisplayPreferences(id, client, com.rubengb.kalena.desktop.data.PlaylistOrder.write(remotePrefs, merged))
            }
        }
    }

    private suspend fun kotlinx.coroutines.sync.Mutex.withLockQuiet(block: suspend () -> Unit) {
        lock()
        try { runCatching { block() }.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it } } finally { unlock() }
    }

    /** The way this server moves songs in a playlist, once seen to work. */
    @Volatile private var moveModel: com.rubengb.kalena.desktop.data.PlaylistMoves.Model? = null
    private val moveLock = kotlinx.coroutines.sync.Mutex()

    /**
     * The songs of playlist [id] placed by hand (Windows list 3, point 10): [wanted] is its entries
     * in the new order. Jellyfin moves them its own way (see PlaylistMoves, the phone's); true if
     * the playlist is now in that order.
     */
    suspend fun reorderPlaylist(id: String, wanted: List<String>): Boolean {
        moveLock.lock()
        try {
            val version = jellyfin.serverVersion()
            val models = (listOfNotNull(moveModel) + com.rubengb.kalena.desktop.data.PlaylistMoves.modelsFor(version)).distinct()
            var current = jellyfin.playlistEntries(id)
            if (current == wanted) return true
            for (model in models) {
                val steps = com.rubengb.kalena.desktop.data.PlaylistMoves.movesFor(model, current, wanted) ?: continue
                for ((entry, index) in steps) jellyfin.movePlaylistEntry(id, entry, index)
                current = jellyfin.playlistEntries(id)
                if (current == wanted) {
                    moveModel = model
                    return true
                }
            }
            return false
        } finally {
            moveLock.unlock()
        }
    }

    // ---------------------------------------------------- Radio (Windows list 3, point 9)

    val stations: List<RadioStation> get() = prefs.radio

    /** Where station [id] sounds; an address that fails if it was removed meanwhile. */
    private fun stationUrl(id: String): String = stations.firstOrNull { it.uuid == Radio.uuidOf(id) }?.url ?: "https://radio.invalid/"

    fun addStation(s: RadioStation) {
        if (stations.any { it.uuid == s.uuid }) return
        prefs = store.update { it.copy(radio = it.radio + s) }
    }

    fun removeStation(uuid: String) { prefs = store.update { it.copy(radio = it.radio.filterNot { s -> s.uuid == uuid }) } }

    /** The stations in the order they were left after dragging them. */
    fun orderStations(uuids: List<String>) {
        prefs = store.update { p ->
            val byId = p.radio.associateBy { it.uuid }
            p.copy(radio = uuids.mapNotNull(byId::get) + p.radio.filterNot { it.uuid in uuids })
        }
    }

    /** «Emisoras de Kalena» (the phone's list, review of Windows 1.5.0), in its order. */
    var kalenaStations by mutableStateOf(com.rubengb.kalena.desktop.data.KalenaStations.bundled()?.stations.orEmpty())
        private set

    /**
     * When Radio or Ajustes → Radio opens, as on the phone: the current «Emisoras de Kalena»
     * (asked at most every 12 h), the ones of the start added the first time, and the ones added
     * brought up to date; the ones from Radio Browser (the earlier Windows') changed for Kalena's
     * or taken away. Quiet without connection.
     */
    suspend fun seedStations(force: Boolean = false) {
        val k = com.rubengb.kalena.desktop.data.KalenaStations
        val fetched = k.fetch(store.dir, "Kalena-Windows/${BuildInfo.VERSION}", force)
        val list = fetched ?: k.kept(store.dir) ?: k.bundled() ?: return
        kalenaStations = list.stations
        if (!prefs.radioSeeded) {
            val byId = list.stations.associateBy { it.uuid }
            list.defaults.mapNotNull(byId::get).forEach(::addStation)
            prefs = store.update { it.copy(radioSeeded = true) }
        }
        // No Radio Browser any more (Jorge's review of 2.57.0): its stations that are Kalena's
        // under another name become Kalena's, in their place; the rest go.
        val merged = k.onlyKalena(stations, list)
        if (merged != stations) prefs = store.update { it.copy(radio = merged) }
    }

    /** The stations from [index] (previous and next change station). */
    fun playRadio(index: Int) {
        val list = stations
        if (list.isEmpty()) return
        player?.play(list.map(Radio::song), index, com.rubengb.kalena.desktop.data.PlayContext(com.rubengb.kalena.desktop.data.PlayContext.Kind.SEARCH, "Radio"))
    }

    /** Keeps [uuid] as the station heard last (Radio's «Escuchada recientemente»). */
    fun heardRadio(uuid: String) {
        if (uuid != prefs.lastRadio) prefs = store.update { it.copy(lastRadio = uuid) }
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
