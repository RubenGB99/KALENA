package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import com.rubengb.kalena.ui.theme.KalenaMotion
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.rubengb.kalena.ui.theme.LocalHazeState
import com.rubengb.kalena.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.rubengb.kalena.ui.album.AlbumScreen
import com.rubengb.kalena.ui.artist.ArtistScreen
import com.rubengb.kalena.ui.genre.GenreScreen
import com.rubengb.kalena.ui.home.HomeScreen
import com.rubengb.kalena.ui.library.LibraryScreen
import com.rubengb.kalena.ui.library.LibraryTab
import com.rubengb.kalena.data.settings.NavSection
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.CloudOff
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import com.rubengb.kalena.ui.player.FullPlayer
import com.rubengb.kalena.ui.player.MiniPlayer
import com.rubengb.kalena.ui.playlist.PlaylistScreen
import com.rubengb.kalena.ui.profile.ProfileScreen
import com.rubengb.kalena.ui.search.SearchScreen
import com.rubengb.kalena.ui.settings.EqualizerScreen
import com.rubengb.kalena.ui.settings.SettingsScreen
import com.rubengb.kalena.ui.song.SongScreen
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.flow.StateFlow

internal data class TopLevel(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    /** Drawn with the user's real photo instead of [icon]. */
    val isProfile: Boolean = false,
    val matches: (androidx.navigation.NavDestination) -> Boolean,
)

private val ProfileTab = TopLevel(ProfileRoute, "Perfil", Icons.Rounded.Person, isProfile = true) { it.hasRoute(ProfileRoute::class) }

/**
 * Icon of a tab (no text label: the name is only exposed to accessibility). The Profile tab
 * shows the user's photo, ringed with the accent colour while selected.
 */
@Composable
internal fun TabIcon(item: TopLevel, selected: Boolean, tint: Color) {
    if (item.isProfile) {
        val colors = Sonora.colors
        val ring by animateColorAsState(if (selected) colors.accent else colors.textSecondary.copy(alpha = 0.35f), label = "avatarRing")
        val ringWidth by animateDpAsState(if (selected) 2.dp else 1.dp, label = "avatarRingWidth")
        Box(
            Modifier
                .size(36.dp)
                .border(ringWidth, ring, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            com.rubengb.kalena.ui.profile.UserAvatar(size = 30.dp, decorative = true)
        }
    } else {
        Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp))
    }
}

/** Tab for a configurable slot. Every section maps to a real screen. */
private fun tabFor(section: NavSection): TopLevel = when (section) {
    NavSection.HOME -> TopLevel(HomeRoute, section.label, Icons.Rounded.Home) { it.hasRoute(HomeRoute::class) }
    NavSection.SEARCH -> TopLevel(SearchRoute, section.label, Icons.Rounded.Search) { it.hasRoute(SearchRoute::class) }
    NavSection.LIBRARY -> TopLevel(LibraryRoute(), section.label, Icons.Rounded.LibraryMusic) { it.hasRoute(LibraryRoute::class) }
    NavSection.SONGS -> TopLevel(SongsRoute, section.label, Icons.Rounded.MusicNote) { it.hasRoute(SongsRoute::class) }
    NavSection.ALBUMS -> TopLevel(AlbumsRoute, section.label, Icons.Rounded.Album) { it.hasRoute(AlbumsRoute::class) }
    NavSection.ARTISTS -> TopLevel(ArtistsRoute, section.label, Icons.Rounded.Mic) { it.hasRoute(ArtistsRoute::class) }
    NavSection.GENRES -> TopLevel(GenresRoute, section.label, Icons.Rounded.Category) { it.hasRoute(GenresRoute::class) }
    NavSection.PLAYLISTS -> TopLevel(PlaylistsRoute, section.label, Icons.AutoMirrored.Rounded.QueueMusic) { it.hasRoute(PlaylistsRoute::class) }
    NavSection.FAVORITES -> TopLevel(FavoritesRoute, section.label, Icons.Rounded.Favorite) { it.hasRoute(FavoritesRoute::class) }
    NavSection.OFFLINE -> TopLevel(OfflineRoute, section.label, Icons.Rounded.DownloadDone) { it.hasRoute(OfflineRoute::class) }
}

private fun startRouteFor(section: NavSection): Any = tabFor(section).route

private val OfflineTab = TopLevel(OfflineRoute, "Sin conexión", Icons.Rounded.CloudOff) { it.hasRoute(OfflineRoute::class) }

/** True while Jellyfin cannot be reached (provided by [MainScaffold]). */
private val LocalOfflineMode = androidx.compose.runtime.compositionLocalOf { false }

/**
 * The tabs: three chosen by the user + Profile (fixed, always last). While Jellyfin is
 * unreachable they are replaced by "Sin conexión" + Profile.
 */
@Composable
internal fun rememberTopLevels(): List<TopLevel> {
    val settings by LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    val offline = LocalOfflineMode.current
    return remember(settings.navSlots, offline) {
        if (offline) listOf(OfflineTab, ProfileTab) else NavSection.sanitize(settings.navSlots).map(::tabFor) + ProfileTab
    }
}

/**
 * Offline mode follows the connection state Kalena already maintains (EndpointManager) and
 * tells apart why Jellyfin cannot be used, counting from the moment the connection was lost:
 *  - the phone has no network at all → offline after a few seconds;
 *  - there is network but the server does not answer any address (switched off, unreachable)
 *    → only after it has kept failing for a while, so a restart or a hiccup does not count;
 *  - there is network and the server is just slow or returned a temporary error → only after
 *    a long time; meanwhile Kalena keeps retrying and screens show what is saved.
 * While a new check is in progress nothing is decided. It turns off as soon as a server
 * endpoint is connected again.
 */
@Composable
private fun rememberOfflineMode(): Boolean {
    val endpoints = LocalAppContainer.current.endpoints
    val connection by endpoints.state.collectAsStateWithLifecycle()
    var offline by rememberSaveable { mutableStateOf(false) }
    val connected = connection is com.rubengb.kalena.data.network.ConnectionState.Connected
    LaunchedEffect(connected) {
        if (connected) {
            offline = false
            return@LaunchedEffect
        }
        val lostAt = android.os.SystemClock.elapsedRealtime()
        endpoints.state.collectLatest { st ->
            val grace = when (st) {
                com.rubengb.kalena.data.network.ConnectionState.Offline -> OFFLINE_GRACE_MS
                is com.rubengb.kalena.data.network.ConnectionState.Unreachable -> when (st.error) {
                    com.rubengb.kalena.core.AppError.Timeout, is com.rubengb.kalena.core.AppError.Server -> SLOW_SERVER_GRACE_MS
                    else -> SERVER_DOWN_GRACE_MS
                }
                else -> return@collectLatest // still checking: decide when the check ends
            }
            kotlinx.coroutines.delay((grace - (android.os.SystemClock.elapsedRealtime() - lostAt)).coerceAtLeast(0L))
            offline = true
        }
    }
    return offline
}

/** No network at all. */
private const val OFFLINE_GRACE_MS = 6_000L

/** Network, but the server does not answer (off, wrong address, no route). */
private const val SERVER_DOWN_GRACE_MS = 25_000L

/** Network, and the server answers too slowly or with a temporary error. */
private const val SLOW_SERVER_GRACE_MS = 60_000L

/** True after Jellyfin has been unreachable for a couple of seconds (for the discreet chip). */
@Composable
private fun rememberConnectionLost(): Boolean {
    val endpoints = LocalAppContainer.current.endpoints
    val connection by endpoints.state.collectAsStateWithLifecycle()
    var lost by remember { mutableStateOf(false) }
    val down = connection is com.rubengb.kalena.data.network.ConnectionState.Offline ||
        connection is com.rubengb.kalena.data.network.ConnectionState.Unreachable
    LaunchedEffect(down) {
        if (down) {
            kotlinx.coroutines.delay(2_000)
            lost = true
        } else {
            lost = false
        }
    }
    return lost
}

/** Discreet "working offline" capsule: Kalena keeps showing what is saved on the phone. */
@Composable
private fun OfflineChip(visible: Boolean, modifier: Modifier = Modifier) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(KalenaMotion.enter()) + scaleIn(KalenaMotion.enter(), initialScale = 0.9f),
        exit = fadeOut(KalenaMotion.exit()) + scaleOut(KalenaMotion.exit(), targetScale = 0.9f),
        modifier = modifier,
    ) {
        Row(
            Modifier
                .liquidGlass(com.rubengb.kalena.ui.theme.KalenaShapes.pill, elevation = 8.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Sonora.colors.textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(8.dp))
            Text("Sin conexión · usando lo guardado", style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary)
        }
    }
}

/**
 * Adaptive shell. Phone: a floating "liquid glass" tab bar with the mini-player floating above
 * it (Apple Music style). Tablet / landscape: navigation rail and a floating mini-player. The
 * screens are the blur source for every floating surface.
 */
@Composable
fun MainScaffold(
    layout: LayoutClass,
    openPlayerRequests: StateFlow<Int>,
    mode: com.rubengb.kalena.data.settings.ScreenMode = com.rubengb.kalena.data.settings.ScreenMode.MOBILE,
) {
    val container = LocalAppContainer.current
    val nav = rememberNavController()
    var playerExpanded by rememberSaveable { mutableStateOf(false) }
    // While the player is docked as a side panel (Tablet), browsing on the left keeps it open.
    val keepPanelOnNavigation = remember { mutableStateOf(false) }
    // Tablet: the full player is the level above the integrated view (MINI → INTEGRADA → COMPLETA).
    var tabletFull by rememberSaveable { mutableStateOf(false) }
    val navigator = remember(nav) {
        AppNavigator(nav) { expand ->
            when {
                expand || !keepPanelOnNavigation.value -> playerExpanded = expand
                // Navigating from the full player (Tablet) goes back to the integrated view.
                else -> tabletFull = false
            }
        }
    }
    val player by container.player.state.collectAsStateWithLifecycle()
    val requests by openPlayerRequests.collectAsStateWithLifecycle()
    LaunchedEffect(requests) { if (requests > 0 && player.hasMedia) playerExpanded = true }
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    // Profile and settings are "about you / the app" screens: no mini-player there.
    val miniAllowed = destination?.hierarchy?.none {
        it.hasRoute(ProfileRoute::class) || it.hasRoute(SettingsRoute::class) || it.hasRoute(EqualizerRoute::class)
    } ?: true
    val showMini = player.hasMedia && miniAllowed
    // Profile is a page of its own: no tab bar there, only its back arrow.
    val onProfile = destination?.hierarchy?.any { it.hasRoute(ProfileRoute::class) } == true

    // Remember the tab in use before the automatic "Sin conexión" screen, to return to it.
    var tabBeforeOffline by remember { mutableStateOf<Any?>(null) }
    // Where the app opens: the first tab, or the playlists screen in car mode (read once).
    val startRoute = remember {
        if (mode == com.rubengb.kalena.data.settings.ScreenMode.CAR) CarHomeRoute
        else startRouteFor(NavSection.sanitize(container.settings.current.navSlots).first())
    }
    val offlineMode = rememberOfflineMode()
    val showOfflineChip = rememberConnectionLost() &&
        destination?.hierarchy?.none { it.hasRoute(OfflineRoute::class) } != false
    // Enter / leave the contextual "Sin conexión" screen automatically (without closing the player).
    LaunchedEffect(offlineMode) {
        runCatching {
            val onOffline = nav.currentDestination?.hierarchy?.any { it.hasRoute(OfflineRoute::class) } == true
            if (offlineMode && !onOffline) {
                tabBeforeOffline = navigator.currentTabRoute()
                navigator.openTab(OfflineRoute, collapsePlayer = false)
            } else if (!offlineMode && onOffline) {
                // Back where the user was (that tab keeps its own screens, e.g. an open album).
                val back = tabBeforeOffline ?: startRoute
                tabBeforeOffline = null
                navigator.openTab(back, collapsePlayer = false)
            }
        }
    }

    val navInsets = WindowInsets.navigationBars.asPaddingValues()
    val hazeState = remember { HazeState() }
    val miniSpace by animateDpAsState(if (showMini) com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT + 10.dp else 0.dp, label = "miniSpace")
    val miniVisible = showMini

    // Tablet mode can show the player as a panel docked on the right instead of full screen.
    // Tablet: the mini-player always opens the integrated view (panel docked on the right); the
    // full player opens only from that panel and closes back into it.
    val panelMode = mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET
    val panelOpen = panelMode && playerExpanded && player.hasMedia
    LaunchedEffect(panelOpen) { if (!panelOpen) tabletFull = false }
    androidx.activity.compose.BackHandler(enabled = panelOpen) { playerExpanded = false }

    // Mini-player ⇄ full player transformation, driven by animation or by the finger. In Tablet
    // it runs between the integrated view (panel) and the full player instead.
    val morph = remember { com.rubengb.kalena.ui.player.PlayerMorph() }
    // Tablet: mini-player (0) ⇄ integrated view (1), the same transformation as on the phone.
    val panelMorph = remember { androidx.compose.animation.core.Animatable(0f) }
    val morphScope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.SideEffect {
        morph.fromPanel = panelMode
        morph.swipeOpens = !panelMode
        keepPanelOnNavigation.value = panelMode
    }
    morph.settle = { expand, velocity ->
        if (panelMode) {
            if (tabletFull != expand) tabletFull = expand
        } else if (playerExpanded != expand) {
            playerExpanded = expand
        }
        morphScope.launch {
            morph.progress.animateTo(if (expand) 1f else 0f, com.rubengb.kalena.ui.player.PlayerMorph.Spec, velocity)
        }
    }
    val fullOpen = if (panelMode) playerExpanded && tabletFull else playerExpanded
    LaunchedEffect(fullOpen) {
        val target = if (fullOpen) 1f else 0f
        if (morph.progress.targetValue != target || !morph.progress.isRunning && morph.progress.value != target) {
            morph.progress.animateTo(target, com.rubengb.kalena.ui.player.PlayerMorph.Spec)
        }
    }

    val downloadedIds by container.offline.downloadedIds.collectAsStateWithLifecycle()
    val offlineCollections by container.offline.collections.collectAsStateWithLifecycle()
    val offlineCollectionIds = remember(offlineCollections) { offlineCollections.map { it.id }.toSet() }

    CompositionLocalProvider(
        LocalNavigator provides navigator,
        LocalLayoutClass provides layout,
        LocalHazeState provides hazeState,
        LocalOfflineMode provides offlineMode,
        com.rubengb.kalena.ui.player.LocalPlayerMorph provides morph,
        com.rubengb.kalena.ui.components.LocalDownloadedIds provides downloadedIds,
        com.rubengb.kalena.ui.components.LocalDownloadedCollections provides offlineCollectionIds,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Sonora.colors.background)
                .onSizeChanged { morph.travelPx = it.height * 0.72f },
        ) {
            if (mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET) {
                // Tablet: content across the whole width; tab bar (left) and mini-player (right)
                // side by side at the bottom. The integrated player docks on the right as a panel,
                // separated from the content by a gutter, and grows out of the mini-player capsule
                // exactly like the full player does on the phone (and shrinks back into it).
                val reduceMotion = Sonora.visual.reduceMotion
                LaunchedEffect(panelOpen) {
                    val target = if (panelOpen) 1f else 0f
                    if (panelMorph.targetValue != target) {
                        panelMorph.animateTo(
                            target,
                            if (reduceMotion) tween(160, easing = KalenaMotion.Standard) else com.rubengb.kalena.ui.player.PlayerMorph.Spec,
                        )
                    }
                }
                val panelShown by remember { androidx.compose.runtime.derivedStateOf { panelMorph.value > 0f } }
                val panelSettled by remember { androidx.compose.runtime.derivedStateOf { panelMorph.value >= 1f } }
                // The mini-player hands over to the panel without its own fade (the morph does it).
                var miniHandOff by remember { mutableStateOf(false) }
                androidx.compose.runtime.SideEffect { if (panelShown) miniHandOff = true }
                val miniShown = miniVisible && !panelShown
                LaunchedEffect(miniShown) { if (miniShown) { kotlinx.coroutines.delay(500); miniHandOff = false } }
                val panelWidth = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.3f).dp.coerceIn(PANEL_MIN_WIDTH, PANEL_MAX_WIDTH)
                val gutter = if (Sonora.colors.isDark) Color.Black else Color(0xFFE4E3E9)
                val divider = Sonora.colors.divider
                val radius = with(androidx.compose.ui.platform.LocalDensity.current) { PANEL_GAP_RADIUS.toPx() }
                Row(Modifier.fillMaxSize().background(gutter)) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            // With the panel, the content becomes a rounded surface of its own.
                            .graphicsLayer {
                                val t = panelMorph.value.coerceIn(0f, 1f)
                                clip = t > 0f
                                shape = RoundedCornerShape(topEnd = radius * t, bottomEnd = radius * t)
                            }
                            .background(Sonora.colors.background)
                            .drawWithContent {
                                drawContent()
                                val t = panelMorph.value.coerceIn(0f, 1f)
                                if (t > 0f) {
                                    val outline = RoundedCornerShape(topEnd = radius * t, bottomEnd = radius * t).createOutline(size, layoutDirection, this)
                                    drawOutline(outline, divider.copy(alpha = divider.alpha * t), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                                }
                            },
                    ) {
                        val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + BAR_MARGIN + BAR_HEIGHT + 16.dp)
                        Box(Modifier.fillMaxSize().haze(hazeState).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                            AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                        }
                        Column(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                                .padding(start = 20.dp, end = 20.dp, bottom = BAR_MARGIN),
                        ) {
                            OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                            // Tab bar (left half) and mini-player (right half). With the integrated
                            // player open, the bar moves to the centre of the free space, a little
                            // narrower, and never reaches the panel.
                            val centred by androidx.compose.animation.core.animateFloatAsState(
                                if (panelOpen) 1f else 0f,
                                KalenaMotion.change(KalenaMotion.LONG),
                                label = "tabletBarCentre",
                            )
                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                                val half = (maxWidth - 20.dp) / 2
                                val compact = minOf(maxWidth * 0.7f, 520.dp)
                                val barWidth = half + (compact - half) * centred
                                val barX = (maxWidth - compact) / 2 * centred
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = !onProfile,
                                    enter = fadeIn(KalenaMotion.enter()) + slideInVertically(KalenaMotion.enter()) { it / 2 },
                                    exit = fadeOut(KalenaMotion.exit()) + slideOutVertically(KalenaMotion.exit()) { it / 2 },
                                    modifier = Modifier.align(Alignment.BottomStart).offset(x = barX).width(barWidth),
                                ) {
                                    FloatingTabBar(destination, navigator)
                                }
                                Box(Modifier.align(Alignment.BottomEnd).width(half)) {
                                    androidx.compose.animation.AnimatedVisibility(
                                        // The docked panel already shows what is playing.
                                        visible = miniShown,
                                        enter = if (miniHandOff) EnterTransition.None else fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                                        exit = if (panelShown) ExitTransition.None else fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                                    ) {
                                        MiniPlayer(onExpand = { playerExpanded = true })
                                    }
                                }
                            }
                        }
                    }
                    if (panelShown) {
                        // The panel's slot grows with the transformation, so the content makes room smoothly.
                        val widthPx = with(androidx.compose.ui.platform.LocalDensity.current) { panelWidth.roundToPx() }
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(widthPx, constraints.maxHeight))
                                    val w = (widthPx * panelMorph.value.coerceIn(0f, 1f)).toInt()
                                    layout(w, constraints.maxHeight) { placeable.place(0, 0) }
                                }
                                .clipToBounds(),
                        ) {
                            // While it grows, the copy in the overlay is the one shown.
                            Box(Modifier.graphicsLayer { alpha = if (panelSettled) 1f else 0f }) {
                                com.rubengb.kalena.ui.player.PlayerSidePanel(
                                    onClose = { playerExpanded = false },
                                    onFullScreen = { tabletFull = true },
                                    modifier = panelModifier(panelWidth),
                                )
                            }
                        }
                    }
                }
                if (panelShown && !panelSettled) {
                    PanelMorphOverlay(
                        morph = morph,
                        progress = { panelMorph.value },
                        panelModifier = panelModifier(panelWidth),
                    )
                }
            } else if (mode == com.rubengb.kalena.data.settings.ScreenMode.CAR) {
                // Car: playlists, and at the bottom the mini-player with the profile next to it.
                val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + BAR_MARGIN + com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT + 16.dp)
                Box(Modifier.fillMaxSize().haze(hazeState).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                    AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                        .padding(start = 20.dp, end = 20.dp, bottom = BAR_MARGIN),
                ) {
                    OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Bottom) {
                        Box(Modifier.weight(1f)) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = miniVisible,
                                enter = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                                exit = fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                            ) {
                                MiniPlayer(onExpand = { playerExpanded = true })
                            }
                        }
                        val onProfile = destination?.hierarchy?.any { it.hasRoute(ProfileRoute::class) } == true
                        CarProfileButton(selected = onProfile) {
                            navigator.openTab(if (onProfile) CarHomeRoute else ProfileRoute)
                        }
                    }
                }
            } else if (layout == LayoutClass.COMPACT) {
                val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + BAR_MARGIN + BAR_HEIGHT + miniSpace + 16.dp)
                // The tab bar folds into Inicio + Buscar while the content scrolls (Móvil only).
                val collapseScope = androidx.compose.runtime.rememberCoroutineScope()
                val barCollapse = remember { TabBarCollapse(collapseScope) }
                val collapseDistance = with(androidx.compose.ui.platform.LocalDensity.current) { COLLAPSE_DISTANCE.toPx() }
                val reduceMotion = Sonora.visual.reduceMotion
                androidx.compose.runtime.SideEffect {
                    barCollapse.distancePx = collapseDistance
                    barCollapse.reduceMotion = reduceMotion
                    // While offline the bar only has "Sin conexión" + Perfil: it stays as it is.
                    barCollapse.enabled = !offlineMode
                }
                // A new screen (or going back) starts with the whole bar.
                LaunchedEffect(entry?.id, offlineMode) { barCollapse.expand() }
                Box(Modifier.fillMaxSize().nestedScroll(barCollapse.connection).haze(hazeState)) {
                    AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, bottom = BAR_MARGIN),
                ) {
                    OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                    AnimatedVisibility(
                        visible = !onProfile,
                        enter = fadeIn(KalenaMotion.enter()) + slideInVertically(KalenaMotion.enter()) { it / 2 },
                        exit = fadeOut(KalenaMotion.exit()) + slideOutVertically(KalenaMotion.exit()) { it / 2 },
                    ) {
                        CollapsingTabBar(barCollapse, miniVisible, destination, navigator, onExpandPlayer = { playerExpanded = true })
                    }
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    SideRail(nav, navigator)
                    VerticalDivider(color = Sonora.colors.divider)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val bottomPadding = PaddingValues(bottom = miniSpace + navInsets.calculateBottomPadding() + 16.dp)
                        Box(Modifier.fillMaxSize().haze(hazeState)) {
                            AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                        }
                        OfflineChip(
                            showOfflineChip,
                            Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(top = 8.dp),
                        )
                        androidx.compose.animation.AnimatedVisibility(
                            visible = miniVisible,
                            enter = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                            exit = fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                .widthIn(max = 560.dp)
                                .fillMaxWidth(),
                        ) {
                            MiniPlayer(onExpand = { playerExpanded = true })
                        }
                    }
                }
            }
            // The full player grows out of the mini-player: the panel expands from the capsule,
            // the cover travels from the small round cover to the big one, and texts/controls
            // cross-fade. Closing (button, back or swipe down) runs the same path in reverse.
            if (morph.isOpen && player.hasMedia) {
                PlayerOverlay(
                    morph,
                    // Tablet: closing the full player returns to the integrated view, never to the mini-player.
                    onCollapse = { if (panelMode) tabletFull = false else playerExpanded = false },
                    onShowAsPanel = if (panelMode) {
                        { tabletFull = false }
                    } else null,
                )
            }
        }
    }
}

internal val BAR_HEIGHT = 64.dp

/** Space between the content and the integrated player (Tablet), and the content's corner radius there. */
private val PANEL_GAP = 8.dp
private val PANEL_GAP_RADIUS = 24.dp

/** Where the integrated player sits (Tablet): on the right, a gutter away from the content. */
@Composable
private fun panelModifier(width: androidx.compose.ui.unit.Dp): Modifier = Modifier
    .fillMaxHeight()
    .width(width)
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
    .padding(top = 8.dp, start = PANEL_GAP, end = 12.dp, bottom = BAR_MARGIN)

/**
 * Tablet: the integrated player growing out of the mini-player (or shrinking back into it), the
 * same transformation as the phone's full player: the panel is clipped to a shape that goes
 * from the mini-player capsule to the panel, the cover travels from the round mini cover to the
 * panel cover, the mini-player's texts fade out and the panel's contents fade in.
 */
@Composable
private fun PanelMorphOverlay(
    morph: com.rubengb.kalena.ui.player.PlayerMorph,
    progress: () -> Float,
    panelModifier: Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val miniRadius = with(density) { (com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT / 2).toPx() }
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var rootOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { rootOrigin = it.positionInRoot() }) {
        Box(
            panelModifier
                .align(Alignment.TopEnd)
                .onGloballyPositioned { origin = it.positionInRoot() }
                .graphicsLayer {
                    val p = progress().coerceIn(0f, 1f)
                    clip = true
                    shape = com.rubengb.kalena.ui.player.SheetShape(morph.miniBounds?.translate(-origin), miniRadius, p)
                }
                // Nothing behind reacts while it moves.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            com.rubengb.kalena.ui.player.PlayerSidePanel(
                onClose = {},
                onFullScreen = {},
                modifier = Modifier.fillMaxSize(),
                contentAlpha = { ((progress() - 0.45f) / 0.55f).coerceIn(0f, 1f) },
                coverHidden = { true },
            )
        }
        // The mini-player's texts and controls fade out inside the growing panel.
        val mini = morph.miniBounds
        if (mini != null) {
            val r = mini.translate(-rootOrigin)
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(r.left.toInt(), r.top.toInt()) }
                    .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
                    .graphicsLayer { alpha = (1f - progress() / 0.35f).coerceIn(0f, 1f) },
            ) {
                MiniPlayer(onExpand = {}, ghost = true)
            }
        }
        PanelTravellingCover(morph, progress, rootOrigin)
    }
}

/** The cover travelling between the round mini-player cover and the integrated player's cover. */
@Composable
private fun PanelTravellingCover(
    morph: com.rubengb.kalena.ui.player.PlayerMorph,
    progress: () -> Float,
    origin: androidx.compose.ui.geometry.Offset,
) {
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current ?: return
    val start = morph.miniArt ?: return
    val end = morph.panelArt ?: return
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(
        Modifier
            .size(with(density) { end.width.toDp() }, with(density) { end.height.toDp() })
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0f, 0f)
                val s = com.rubengb.kalena.ui.player.lerpF(start.width / end.width.coerceAtLeast(1f), 1f, p)
                scaleX = s
                scaleY = s
                translationX = com.rubengb.kalena.ui.player.lerpF(start.left, end.left, p) - origin.x
                translationY = com.rubengb.kalena.ui.player.lerpF(start.top, end.top, p) - origin.y
                // Round (mini) → the panel cover's corners; radii in the panel cover's scale.
                shape = RoundedCornerShape(com.rubengb.kalena.ui.player.lerpF(end.width / 2f, morph.panelArtCornerPx, p))
                clip = true
            },
    ) {
        com.rubengb.kalena.ui.components.Artwork(
            song.artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            size = com.rubengb.kalena.ui.components.ArtSize.SMALL,
            shape = androidx.compose.ui.graphics.RectangleShape,
        )
        com.rubengb.kalena.ui.components.Artwork(
            song.artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            size = com.rubengb.kalena.ui.components.ArtSize.XL,
            shape = androidx.compose.ui.graphics.RectangleShape,
            transparentPlaceholder = true,
        )
    }
}

/** Width limits of the integrated player docked as a side panel (Tablet mode). */
private val PANEL_MIN_WIDTH = 340.dp
private val PANEL_MAX_WIDTH = 440.dp
private val BAR_MARGIN = 10.dp

/** Floating capsule tab bar; the selected tab sits on a tinted glass "bubble". */
@Composable
private fun FloatingTabBar(destination: androidx.navigation.NavDestination?, navigator: AppNavigator) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(BAR_HEIGHT)
            .liquidGlass(RoundedCornerShape(50), elevation = 18.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabBarItems(destination, navigator)
    }
}

/** The tabs of the floating bar (shared by Tablet and by Móvil's collapsing bar). */
@Composable
internal fun androidx.compose.foundation.layout.RowScope.TabBarItems(destination: androidx.navigation.NavDestination?, navigator: AppNavigator) {
    val colors = Sonora.colors
    val topLevels = rememberTopLevels()
    topLevels.forEach { item ->
        val selected = destination?.hierarchy?.any { item.matches(it) } == true
        val bubble by animateColorAsState(
            if (selected) colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.16f) else Color.Transparent,
            label = "tabBubble",
        )
        val tint by animateColorAsState(if (selected) colors.accent else colors.textSecondary, label = "tabTint")
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(bubble)
                .selectable(selected = selected, role = Role.Tab, onClick = { if (item.isProfile) navigator.openProfile() else navigator.openTab(item.route) })
                .semantics { contentDescription = item.label },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            TabIcon(item, selected, tint)
        }
    }
}

@Composable
private fun SideRail(nav: NavHostController, navigator: AppNavigator) {
    val topLevels = rememberTopLevels()
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    NavigationRail(
        containerColor = Sonora.colors.background,
        header = {
            com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 40.dp, modifier = Modifier.padding(vertical = 16.dp))
        },
    ) {
        Spacer(Modifier.height(8.dp))
        topLevels.forEach { item ->
            val selected = destination?.hierarchy?.any { item.matches(it) } == true
            NavigationRailItem(
                selected = selected,
                onClick = { if (item.isProfile) navigator.openProfile() else navigator.openTab(item.route) },
                icon = { TabIcon(item, selected, if (selected) Sonora.colors.accent else Sonora.colors.textSecondary) },
                modifier = Modifier.semantics { contentDescription = item.label },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = Sonora.colors.accent,
                    selectedTextColor = Sonora.colors.accent,
                    indicatorColor = Sonora.colors.accent.copy(alpha = 0.14f),
                    unselectedIconColor = Sonora.colors.textSecondary,
                    unselectedTextColor = Sonora.colors.textSecondary,
                ),
            )
        }
    }
}

@Composable
private fun AppNavHost(nav: NavHostController, navigator: AppNavigator, layout: LayoutClass, padding: PaddingValues, start: Any) {
    // Screen transitions in the One UI way: a new screen slides in over the current one, which
    // drifts a little to the side and dims; going back reverses it (and follows the predictive
    // back gesture). Switching tabs is a quick cross-fade. Every screen is opaque, so the two
    // never show through each other.
    val reduceMotion = Sonora.visual.reduceMotion
    fun tab(dest: androidx.navigation.NavDestination) = isTopLevelDestination(dest)
    val slide = tween<IntOffset>(360, easing = KalenaMotion.Decelerate)
    val fade = tween<Float>(360, easing = KalenaMotion.Decelerate)
    val tabIn: EnterTransition = fadeIn(tween(220, delayMillis = 60, easing = KalenaMotion.Standard))
    val tabOut: ExitTransition = fadeOut(tween(120, easing = KalenaMotion.Standard))
    val pushIn: EnterTransition = slideInHorizontally(slide) { it }
    val pushOut: ExitTransition = slideOutHorizontally(slide) { -it / 5 } + fadeOut(fade, targetAlpha = 0.5f)
    val popIn: EnterTransition = slideInHorizontally(slide) { -it / 5 } + fadeIn(fade, initialAlpha = 0.5f)
    val popOut: ExitTransition = slideOutHorizontally(slide) { it }
    val simpleIn: EnterTransition = fadeIn(tween(150))
    val simpleOut: ExitTransition = fadeOut(tween(150))

    val startSettings = LocalAppContainer.current.settings.current
    NavHost(
        navController = nav,
        // The first configured tab is where the app opens (read once per session).
        startDestination = start,
        enterTransition = { if (reduceMotion) simpleIn else if (tab(targetState.destination)) tabIn else pushIn },
        exitTransition = { if (reduceMotion) simpleOut else if (tab(targetState.destination)) tabOut else pushOut },
        popEnterTransition = { if (reduceMotion) simpleIn else if (tab(initialState.destination)) tabIn else popIn },
        popExitTransition = { if (reduceMotion) simpleOut else if (tab(initialState.destination)) tabOut else popOut },
    ) {
        screen<HomeRoute> { HomeScreen(contentPadding = padding) }
        screen<SearchRoute> { SearchScreen(padding) }
        screen<LibraryRoute> { entry ->
            // Full screen in every mode; opening an item navigates to its own screen.
            LibraryScreen(padding, entry.toRoute<LibraryRoute>().search, onOpen = navigator::open)
        }
        screen<ProfileRoute> { ProfileScreen(padding) }
        screen<SettingsRoute> { SettingsScreen(padding, it.toRoute<SettingsRoute>().category) }
        screen<EqualizerRoute> { EqualizerScreen(padding) }
        screen<AlbumRoute> { AlbumScreen(it.toRoute<AlbumRoute>().id, padding) }
        screen<ArtistRoute> { ArtistScreen(it.toRoute<ArtistRoute>().id, padding) }
        screen<PlaylistRoute> { PlaylistScreen(it.toRoute<PlaylistRoute>().id, padding) }
        screen<GenreRoute> {
            val r = it.toRoute<GenreRoute>()
            GenreScreen(r.id, r.name, padding)
        }
        screen<SongRoute> { SongScreen(it.toRoute<SongRoute>().id, padding) }
        screen<SongsRoute> { LibrarySection(padding, navigator, "Canciones", listOf(LibraryTab.SONGS)) }
        screen<AlbumsRoute> { LibrarySection(padding, navigator, "Álbumes", listOf(LibraryTab.ALBUMS)) }
        screen<ArtistsRoute> { LibrarySection(padding, navigator, "Artistas", listOf(LibraryTab.ARTISTS)) }
        screen<GenresRoute> { LibrarySection(padding, navigator, "Géneros", listOf(LibraryTab.GENRES)) }
        screen<PlaylistsRoute> { LibrarySection(padding, navigator, "Playlists", listOf(LibraryTab.PLAYLISTS)) }
        screen<FavoritesRoute> {
            LibrarySection(padding, navigator, "Favoritos", listOf(LibraryTab.SONGS, LibraryTab.ALBUMS, LibraryTab.ARTISTS), lockFavorites = true)
        }
        screen<OfflineRoute> { com.rubengb.kalena.ui.offline.OfflineScreen(padding) }
        screen<CarHomeRoute> { com.rubengb.kalena.ui.car.CarHomeScreen(padding) }
    }
}

/** A library section pinned to the tab bar, always using the whole screen. */
@Composable
private fun LibrarySection(
    padding: PaddingValues,
    navigator: AppNavigator,
    title: String,
    tabs: List<LibraryTab>,
    lockFavorites: Boolean = false,
) {
    LibraryScreen(padding, null, onOpen = navigator::open, title = title, tabs = tabs, lockFavorites = lockFavorites)
}

/** The opening/closing full player, clipped to a panel that grows out of the mini-player. */
@Composable
private fun PlayerOverlay(
    morph: com.rubengb.kalena.ui.player.PlayerMorph,
    onCollapse: () -> Unit,
    onShowAsPanel: (() -> Unit)? = null,
) {
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val miniRadius = with(density) {
        // The panel (Tablet) has the corners of Kalena's containers; the mini-player is a capsule.
        if (morph.fromPanel) com.rubengb.kalena.ui.theme.KalenaShapes.CONTAINER_RADIUS.toPx()
        else (com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT / 2).toPx()
    }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .graphicsLayer {
                val p = morph.progress.value.coerceIn(0f, 1f)
                clip = p < 1f
                shape = com.rubengb.kalena.ui.player.SheetShape(morph.startBounds?.translate(-origin), miniRadius, p)
            }
            // The panel is opaque to touches: nothing behind it reacts while it is open.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                // From the integrated view (Tablet) the full player fades in over the panel as it
                // grows, so the panel's own content never jumps to a cropped full player.
                .graphicsLayer { if (morph.fromPanel) alpha = (morph.progress.value / 0.3f).coerceIn(0f, 1f) },
        ) {
            com.rubengb.kalena.ui.player.FullPlayer(onCollapse = onCollapse, onShowAsPanel = onShowAsPanel)
        }
        // The mini-player's texts and controls fade out inside the panel as it grows.
        val showGhost by remember { androidx.compose.runtime.derivedStateOf { morph.progress.value < 0.4f && !morph.fromPanel } }
        val mini = morph.miniBounds
        if (showGhost && mini != null) {
            val r = mini.translate(-origin)
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(r.left.toInt(), r.top.toInt()) }
                    .size(with(density) { r.width.toDp() }, with(density) { r.height.toDp() })
                    .graphicsLayer { alpha = (1f - morph.progress.value / 0.35f).coerceIn(0f, 1f) }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    },
            ) {
                MiniPlayer(onExpand = {}, ghost = true)
            }
        }
        MorphingCover(morph, origin)
    }
}

/** The cover travelling between the mini-player (round) and the full player. */
@Composable
private fun MorphingCover(morph: com.rubengb.kalena.ui.player.PlayerMorph, origin: androidx.compose.ui.geometry.Offset) {
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current ?: return
    val start = morph.startArt ?: return
    val end = morph.fullArt ?: return
    val density = androidx.compose.ui.platform.LocalDensity.current
    val w = with(density) { end.rect.width.toDp() }
    val h = with(density) { end.rect.height.toDp() }
    val tint = com.rubengb.kalena.ui.theme.rememberArtworkColors(song.artwork).dominant
    Box(
        Modifier
            .size(w, h)
            .graphicsLayer {
                val p = morph.progress.value.coerceIn(0f, 1f)
                // Only while travelling: at rest the real covers (mini / full) are shown. The end
                // state matches the real big cover exactly (position, live scale, corners,
                // shadow), so handing over to it at the end is invisible.
                alpha = if (p <= 0f || p >= 1f) 0f else 1f
                transformOrigin = TransformOrigin(0f, 0f)
                val k = morph.fullArtScale
                val endLeft = end.rect.center.x - end.rect.width * k / 2f
                val endTop = end.rect.center.y - end.rect.height * k / 2f
                val s = com.rubengb.kalena.ui.player.lerpF(start.width / end.rect.width, k, p)
                scaleX = s
                scaleY = s
                translationX = com.rubengb.kalena.ui.player.lerpF(start.left, endLeft, p) - origin.x
                translationY = com.rubengb.kalena.ui.player.lerpF(start.top, endTop, p) - origin.y
                // Round (mini) or the panel cover's corners (Tablet) → the shape of the big cover.
                // The box is drawn at the big cover's size and scaled, so radii are in that scale.
                val startRadius = if (morph.fromPanel) morph.panelArtCornerPx * end.rect.width / start.width.coerceAtLeast(1f) else end.rect.width / 2f
                shape = RoundedCornerShape(com.rubengb.kalena.ui.player.lerpF(startRadius, end.cornerPx, p))
                clip = true
                shadowElevation = end.shadowPx * p
            },
    ) {
        // The mini-player's image (already on the phone) shows at once; the sharp one used by
        // the full player is layered on top as soon as it is decoded.
        com.rubengb.kalena.ui.components.Artwork(
            song.artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            size = com.rubengb.kalena.ui.components.ArtSize.SMALL,
            shape = androidx.compose.ui.graphics.RectangleShape,
        )
        com.rubengb.kalena.ui.components.Artwork(
            song.artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            size = com.rubengb.kalena.ui.components.ArtSize.XL,
            shape = androidx.compose.ui.graphics.RectangleShape,
            transparentPlaceholder = true,
        )
        if (end.vinyl) {
            // Vinyl look: the record appears around the cover as it grows.
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((morph.progress.value - 0.3f) / 0.6f).coerceIn(0f, 1f) }) {
                com.rubengb.kalena.ui.player.VinylRecord(
                    artwork = song.artwork,
                    tint = tint,
                    rotation = { morph.vinylRotation() },
                    shadow = false,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** A destination drawn on an opaque background, so transitions never mix two screens. */
private inline fun <reified T : Any> androidx.navigation.NavGraphBuilder.screen(
    noinline content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        Box(Modifier.fillMaxSize().background(Sonora.colors.background)) { content(entry) }
    }
}

/** Car mode: the profile photo next to the mini-player (opens Profile; again → back to playlists). */
@Composable
private fun CarProfileButton(selected: Boolean, onClick: () -> Unit) {
    val colors = Sonora.colors
    val ring by animateColorAsState(if (selected) colors.accent else Color.Transparent, label = "carProfileRing")
    Box(
        Modifier
            .size(com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT)
            .liquidGlass(CircleShape, elevation = 14.dp)
            .border(2.dp, ring, CircleShape)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = "Perfil" },
        contentAlignment = Alignment.Center,
    ) {
        com.rubengb.kalena.ui.profile.UserAvatar(size = com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT - 10.dp, decorative = true)
    }
}
