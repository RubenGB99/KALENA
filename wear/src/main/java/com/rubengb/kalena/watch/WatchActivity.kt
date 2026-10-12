package com.rubengb.kalena.watch

import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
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
 * on the phone. Screens from Jorge's «Kalena · Reloj» canvas: Inicio, Buscar, Sonando,
 * Cola y opciones and En reposo.
 */
class WatchActivity : ComponentActivity() {

    private val vm: WatchViewModel by viewModels()
    private val ambient = mutableStateOf(false)
    private val clock = mutableLongStateOf(System.currentTimeMillis())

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

        // While Kalena is on the watch's screen: what is playing, every few seconds (in ambient
        // only with the minute's update, to save battery).
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.loadPlaylists()
                while (true) {
                    if (!ambient.value) vm.refreshState()
                    delay(STATE_EVERY_MS)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.messages.collect { Toast.makeText(this@WatchActivity, it, Toast.LENGTH_SHORT).show() }
            }
        }

        setContent {
            WatchTheme {
                val ui by vm.ui.collectAsStateWithLifecycle()
                val covers by vm.covers.collectAsStateWithLifecycle()
                val isAmbient by ambient
                val nav = rememberSwipeDismissableNavController()
                fun play(item: WearItem) {
                    vm.play(item)
                    nav.navigate(PLAYING) { launchSingleTop = true }
                }
                fun open(item: WearItem) {
                    vm.openPlaylist(item.id, item.title)
                    nav.navigate(PLAYLIST) { launchSingleTop = true }
                }
                // «En reposo» covers the screen without losing where the person was.
                CompositionLocalProvider(LocalCovers provides CoverSource(covers, vm::cover)) {
                androidx.compose.foundation.layout.Box {
                SwipeDismissableNavHost(navController = nav, startDestination = HOME) {
                    composable(HOME) {
                        HomeScreen(
                            ui = ui,
                            onSearch = { nav.navigate(SEARCH) },
                            onOpen = ::open,
                            onNowPlaying = { nav.navigate(PLAYING) { launchSingleTop = true } },
                            onRetry = { vm.loadPlaylists() },
                        )
                    }
                    composable(SEARCH) {
                        SearchScreen(onQuery = { q ->
                            vm.search(q)
                            nav.navigate("$RESULTS/${Uri.encode(q)}") { popUpTo(SEARCH) { inclusive = true } }
                        })
                    }
                    composable("$RESULTS/{q}") { entry ->
                        val q = entry.arguments?.getString("q").orEmpty()
                        LaunchedEffect(q) { if (ui.results?.query != q && !ui.searching) vm.search(q) }
                        ResultsScreen(q, ui, onPlay = ::play, onOpen = ::open, onSearchAgain = { nav.navigate(SEARCH) { popUpTo(HOME) } })
                    }
                    composable(PLAYLIST) {
                        PlaylistScreen(
                            ui,
                            onPlay = { index, shuffle ->
                                ui.playlist?.let { p -> vm.play(WearItem(WearKind.PLAYLIST, p.id, p.name), index, shuffle) }
                                nav.navigate(PLAYING) { launchSingleTop = true }
                            },
                            onMore = vm::loadMoreSongs,
                        )
                    }
                    composable(PLAYING) {
                        // «Sonando», and swiping down the clean view (swiping up comes back).
                        val pages = rememberPagerState(initialPage = 1) { 2 }
                        VerticalPager(state = pages, modifier = Modifier.fillMaxSize()) { page ->
                            if (page == 0) {
                                CleanScreen(ui, onControl = { vm.control(it) })
                            } else {
                                NowPlayingScreen(
                                    ui = ui,
                                    onControl = { vm.control(it) },
                                    onQueue = { nav.navigate(QUEUE) },
                                    onBrowse = { nav.popBackStack(HOME, inclusive = false) },
                                    active = pages.currentPage == 1,
                                )
                            }
                        }
                    }
                    composable(QUEUE) {
                        QueueScreen(ui, onControl = { vm.control(it) }, onTimer = { nav.navigate(TIMER) })
                    }
                    composable(TIMER) {
                        TimerScreen(ui, onChoose = { action, minutes ->
                            vm.control(action, minutes)
                            nav.popBackStack()
                        })
                    }
                }
                if (isAmbient) AmbientScreen(ui.state, clock.longValue)
                }
                }
            }
        }
    }

    companion object {
        private const val STATE_EVERY_MS = 3_000L
        private const val HOME = "home"
        private const val SEARCH = "search"
        private const val RESULTS = "results"
        private const val PLAYING = "playing"
        private const val QUEUE = "queue"
        private const val TIMER = "timer"
        private const val PLAYLIST = "playlist"
    }
}
