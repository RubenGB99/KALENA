package com.rubengb.kalena.watch

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.content.ContextCompat
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kalena on the watch (phase 1, 2.18.0): choose music from the wrist and control it; it plays
 * on the phone. Since 1.2.0 (Jorge's note) one continuous screen: the cover, the controls and
 * the playlists; Buscar, a playlist's screen, the volume, Cola y opciones and the timer open over
 * it and close with the back gesture. «En reposo» as it was.
 */
class WatchActivity : ComponentActivity() {

    private val vm: WatchViewModel by viewModels()
    private val ambient = mutableStateOf(false)
    private val clock = mutableLongStateOf(System.currentTimeMillis())
    /** Counts the times Kalena is opened again while it was already running. */
    private val toTopRequests = mutableIntStateOf(0)

    private val ambientCallback = object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
            clock.longValue = System.currentTimeMillis()
            ambient.value = true
        }

        override fun onExitAmbient() {
            ambient.value = false
            lifecycleScope.launch { vm.refreshState() }
        }

        override fun onUpdateAmbient() {
            // About once a minute: the time, and what is playing.
            clock.longValue = System.currentTimeMillis()
            lifecycleScope.launch { vm.refreshState() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycle.addObserver(AmbientLifecycleObserver(this, ambientCallback))
        Thread { ArtCache.dropOld(applicationContext) }.start()
        // The copy of the phone's notices, as the face icon's way says (see NowPlayingIcon.bridging).
        NowPlayingIcon.bridging(applicationContext)

        // While Kalena is on the watch's screen: what is playing, every few seconds (in ambient
        // only with the minute's update, to save battery).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                // Whether there is a newer Kalena for the watch: each time it is opened, at most twice a day.
                WatchUpdater.checkIfDue(this@WatchActivity)
                vm.loadPlaylists()
                vm.loadHome()
                // In ambient too, once a minute ([AMBIENT_STATE_EVERY_MS]) (3.6.10, Jorge, 29-nov: the watch kept a
                // song from two before; in ambient it asked only with onUpdateAmbient, which the
                // watch may not call, and a lost news from the phone was never put right).
                var lastAsked = 0L
                while (true) {
                    val now = System.currentTimeMillis()
                    var answered = true
                    if (!ambient.value || now - lastAsked >= AMBIENT_STATE_EVERY_MS) {
                        answered = vm.refreshState()
                        lastAsked = System.currentTimeMillis()
                    }
                    // Unanswered (the phone waking up, the link found again): asked again soon, not
                    // in 5 s, so what shows from before is put right sooner after opening.
                    delay(if (answered) STATE_EVERY_MS else STATE_RETRY_MS)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.messages.collect { Toast.makeText(this@WatchActivity, it, Toast.LENGTH_SHORT).show() }
            }
        }

        askForTheFaceIcon()

        setContent {
            WatchTheme {
                val ui by vm.ui.collectAsStateWithLifecycle()
                val covers by vm.covers.collectAsStateWithLifecycle()
                val isAmbient by ambient
                val nav = rememberSwipeDismissableNavController()
                // The one continuous screen keeps its place while something opens on top of it.
                val list = rememberLazyListState()
                val steps = androidx.compose.runtime.remember { GalaxySteps() }
                // Inmersivo: which of its screens shows (the cover, the controls or the start).
                val page = androidx.compose.runtime.remember { mutableStateOf(ImmersivePage.CONTROLS) }
                val scope = rememberCoroutineScope()
                // Back to the top, with nothing open over it (in Inmersivo, the controls: the cover is above them).
                fun toTop() {
                    nav.popBackStack(MAIN, inclusive = false)
                    steps.reset()
                    page.value = ImmersivePage.CONTROLS
                    scope.launch { list.scrollToItem(0) }
                }
                // Galaxy's menu starts at the top of the list (Inmersivo puts its controls at [PLAYER_INDEX]).
                LaunchedEffect(ui.galaxy) { if (ui.galaxy) list.scrollToItem(0) }
                val opened by toTopRequests
                LaunchedEffect(opened) { if (opened > 0) toTop() }
                fun play(item: WearItem) {
                    vm.play(item)
                    toTop()
                }
                // A playlist, or (1.4.0, Jorge's note of 13-oct) an artist: their screen, nothing plays yet.
                // An album too (1.5.0, Jorge's note of 13-oct, night).
                fun open(item: WearItem) {
                    // A mix of Inicio plays at once, as on the phone (1.8.0).
                    if (item.kind == WearKind.MIX) return play(item)
                    val kind = if (item.kind == WearKind.ARTIST || item.kind == WearKind.ALBUM) item.kind else WearKind.PLAYLIST
                    vm.openPlaylist(item.id, item.title, kind, subtitle = item.subtitle.takeIf { kind == WearKind.ALBUM })
                    nav.navigate(PLAYLIST) { launchSingleTop = true }
                }
                // «En reposo» covers the screen without losing where the person was.
                CompositionLocalProvider(LocalCovers provides CoverSource(covers, vm::bigCover, vm::cover), LocalStillText provides isAmbient) {
                androidx.compose.foundation.layout.Box {
                SwipeDismissableNavHost(navController = nav, startDestination = MAIN) {
                    composable(MAIN) {
                        // The same look as the phone's player (1.6.0, Jorge's note of 16-oct, point 12).
                        if (ui.galaxy) {
                            GalaxyMainScreen(
                                ui = ui,
                                steps = steps,
                                list = list,
                                onControl = { vm.control(it) },
                                onSeek = { vm.control(com.rubengb.kalena.wearlink.WearAction.SEEK, positionMs = it) },
                                onVolume = { nav.navigate(VOLUME) { launchSingleTop = true } },
                                onQueue = { nav.navigate(QUEUE) },
                                onSearch = { nav.navigate(SEARCH) },
                                onOpen = ::open,
                                onRetry = { vm.loadPlaylists() },
                                onOutput = { nav.navigate(OUTPUT) { launchSingleTop = true } },
                                onSettings = { nav.navigate(SETTINGS) { launchSingleTop = true } },
                            )
                        } else {
                            MainScreen(
                                ui = ui,
                                list = list,
                                onControl = { vm.control(it) },
                                onSeek = { vm.control(com.rubengb.kalena.wearlink.WearAction.SEEK, positionMs = it) },
                                onOutput = { nav.navigate(OUTPUT) { launchSingleTop = true } },
                                onQueue = { nav.navigate(QUEUE) },
                                onSave = {
                                    vm.openSave()
                                    nav.navigate(SAVE) { launchSingleTop = true }
                                },
                                onSearch = { nav.navigate(SEARCH) },
                                onLibrary = { nav.navigate(LIBRARY) { launchSingleTop = true } },
                                onSettings = { nav.navigate(SETTINGS) { launchSingleTop = true } },
                                onOpen = ::open,
                                onRetry = { vm.loadPlaylists() },
                                page = page,
                            )
                        }
                    }
                    composable(SEARCH) {
                        SearchScreen(
                            recents = ui.recentSearches,
                            onQuery = { q ->
                                vm.search(q)
                                nav.navigate("$RESULTS/${Uri.encode(q)}") { popUpTo(SEARCH) { inclusive = true } }
                            },
                            onClearRecents = vm::clearRecentSearches,
                        )
                    }
                    composable("$RESULTS/{q}") { entry ->
                        val q = entry.arguments?.getString("q").orEmpty()
                        LaunchedEffect(q) { if (ui.results?.query != q && !ui.searching) vm.search(q) }
                        ResultsScreen(q, ui, onPlay = ::play, onOpen = ::open, onSearchAgain = { nav.navigate(SEARCH) { popUpTo(MAIN) } })
                    }
                    composable(PLAYLIST) {
                        PlaylistScreen(
                            ui,
                            onPlay = { index, shuffle, fromSong ->
                                ui.playlist?.let { p ->
                                    // Kept on the watch and without the phone, or the music already on the
                                    // watch: it plays here (1.8.0); otherwise on the phone, as always.
                                    if (ui.downloads.isDownloaded(p.kind, p.id) && (ui.problem != null || vm.onWatch)) {
                                        vm.playDownloaded(p.kind, p.id, p.songs.getOrNull(index)?.id, shuffle)
                                    } else {
                                        vm.play(WearItem(p.kind, p.id, p.name), index, shuffle, newestFirst = fromSong && p.kind == WearKind.ARTIST)
                                    }
                                }
                                toTop()
                            },
                            onMore = vm::loadMoreSongs,
                            download = ui.playlist?.takeIf { downloadable(it.kind) }?.let { p ->
                                {
                                    DownloadButton(
                                        ui, p.kind, p.id,
                                        onDownload = { vm.askDownload(p.kind, p.id, p.name) },
                                        onRemove = { vm.removeDownload(p.kind, p.id) },
                                        size = if (ui.galaxy) galaxyPageButton() else pageButton(),
                                    )
                                }
                            },
                        )
                    }
                    composable(SETTINGS) {
                        WatchSettingsScreen(
                            ui,
                            onConnect = vm::connectWatch,
                            onDisconnect = vm::disconnectWatch,
                            onQuality = vm::setDownloadQuality,
                            onRemove = vm::removeDownload,
                            onRemoveAll = vm::removeAllDownloads,
                        )
                    }
                    composable(VOLUME) {
                        VolumeScreen(
                            ui,
                            onSet = { vm.control(com.rubengb.kalena.wearlink.WearAction.VOLUME_SET, volumeStep = it) },
                            onClose = { if (nav.currentDestination?.route == VOLUME) nav.popBackStack() },
                            // The watch's speaker as an output, in Inmersivo (1.7.0).
                            onOutput = vm::switchOutput,
                        )
                    }
                    composable(QUEUE) {
                        DisposableEffect(Unit) { onDispose { vm.closeQueue() } }
                        QueueScreen(
                            ui,
                            onControl = { vm.control(it) },
                            onTimer = { nav.navigate(TIMER) },
                            onRefresh = vm::openQueue,
                            onMore = { vm.loadMoreQueue() },
                            onSkipTo = { vm.control(com.rubengb.kalena.wearlink.WearAction.SKIP_TO, queueIndex = it) },
                            onOutput = { nav.navigate(OUTPUT) { launchSingleTop = true } },
                            onSave = {
                                vm.openSave()
                                nav.navigate(SAVE) { launchSingleTop = true }
                            },
                        )
                    }
                    // Inmersivo, 1.8.0 (Rubén, 21-oct).
                    composable(OUTPUT) {
                        LaunchedEffect(Unit) { vm.loadDevices() }
                        OutputScreen(
                            ui,
                            onSet = { vm.control(com.rubengb.kalena.wearlink.WearAction.VOLUME_SET, volumeStep = it) },
                            onWatch = vm::switchOutput,
                            onPlayOn = vm::playOn,
                        )
                    }
                    composable(SAVE) {
                        DisposableEffect(Unit) { onDispose { vm.closeSave() } }
                        SaveScreen(ui, onToggle = vm::toggleSave, onDone = {
                            vm.finishSave { if (nav.currentDestination?.route == SAVE) nav.popBackStack() }
                        })
                    }
                    // «Tu biblioteca» (Rubén's video of 21-oct): Descargas, Listas, Artistas and Álbumes.
                    composable(LIBRARY) {
                        LibraryScreen(
                            ui,
                            onDownloads = { nav.navigate(LIB_DOWNLOADS) },
                            onPlaylists = { nav.navigate(LIB_PLAYLISTS) },
                            onArtists = {
                                vm.openLibrary(com.rubengb.kalena.wearlink.WearPaths.LIBRARY_ARTISTS)
                                nav.navigate(LIB_ARTISTS)
                            },
                            onAlbums = {
                                vm.openLibrary(com.rubengb.kalena.wearlink.WearPaths.LIBRARY_ALBUMS)
                                nav.navigate(LIB_ALBUMS)
                            },
                        )
                    }
                    composable(LIB_DOWNLOADS) { DownloadsScreen(ui, onOpen = ::open) }
                    composable(LIB_PLAYLISTS) { PlaylistsScreen(ui, onOpen = ::open, onRetry = { vm.loadPlaylists() }) }
                    composable(LIB_ARTISTS) { LibraryListScreen(ui, artists = true, onOpen = ::open, onMore = vm::loadMoreLibrary) }
                    composable(LIB_ALBUMS) { LibraryListScreen(ui, artists = false, onOpen = ::open, onMore = vm::loadMoreLibrary) }
                    composable(TIMER) {
                        TimerScreen(ui, onChoose = { action, minutes ->
                            vm.control(action, minutes)
                            nav.popBackStack()
                        })
                    }
                }
                // The watch on its own (1.8.0): connecting it, and what a download would take.
                ui.connecting?.let { step -> ConnectingOverlay(step, onClose = vm::closeConnecting) }
                ui.downloadAsk?.let { ask -> DownloadAskOverlay(ask, onConfirm = vm::confirmDownload, onClose = vm::closeDownloadAsk) }
                if (isAmbient) AmbientScreen(ui.state, clock.longValue)
                }
                }
            }
        }
    }

    /** Opening Kalena again (its icon, or the one on the watch face): always at the top, on the cover. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        toTopRequests.intValue++
    }

    /**
     * Kalena's icon on the watch face needs leave to show a notification (Wear OS 4 and later):
     * asked once, the first time Kalena opens.
     */
    private fun askForTheFaceIcon() {
        if (Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        val prefs = getSharedPreferences("kalena", MODE_PRIVATE)
        if (prefs.getBoolean(ASKED_NOTIFICATIONS, false)) return
        prefs.edit().putBoolean(ASKED_NOTIFICATIONS, true).apply()
        notificationsPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private val notificationsPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) lifecycleScope.launch { vm.refreshState() }
    }

    companion object {
        private const val STATE_EVERY_MS = 5_000L
        private const val AMBIENT_STATE_EVERY_MS = 60_000L
        private const val STATE_RETRY_MS = 1_000L
        private const val MAIN = "main"
        private const val VOLUME = "volume"
        private const val ASKED_NOTIFICATIONS = "askedNotifications"
        private const val SEARCH = "search"
        private const val RESULTS = "results"
        private const val QUEUE = "queue"
        private const val TIMER = "timer"
        private const val PLAYLIST = "playlist"
        private const val OUTPUT = "output"
        private const val SAVE = "save"
        private const val LIBRARY = "library"
        private const val SETTINGS = "settings"
        private const val LIB_DOWNLOADS = "lib/downloads"
        private const val LIB_PLAYLISTS = "lib/playlists"
        private const val LIB_ARTISTS = "lib/artists"
        private const val LIB_ALBUMS = "lib/albums"
    }
}
