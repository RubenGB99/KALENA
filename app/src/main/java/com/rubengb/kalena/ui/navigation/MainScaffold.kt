package com.rubengb.kalena.ui.navigation

import com.rubengb.kalena.ui.components.menuTouches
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
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import com.rubengb.kalena.ui.theme.KalenaMotion
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.rubengb.kalena.ui.theme.LocalHazeState
import com.rubengb.kalena.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.ime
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
import com.rubengb.kalena.ui.home.HomeScreen
import com.rubengb.kalena.ui.library.LibraryScreen
import com.rubengb.kalena.ui.library.LibraryTab
import com.rubengb.kalena.data.settings.NavSection
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.CloudOff
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Radio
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
    /** Drawn instead of [icon] on the active screen (the same drawing, filled). */
    val selectedIcon: ImageVector = icon,
    /** Drawn with the user's real photo instead of [icon]. */
    val isProfile: Boolean = false,
    /** Fixed entries that open as a page (Perfil, Identificar canción) instead of switching tab. */
    val openPage: ((AppNavigator) -> Unit)? = null,
    val matches: (androidx.navigation.NavDestination) -> Boolean,
)

private val ProfileTab = TopLevel(ProfileRoute, "Perfil", Icons.Rounded.Person, isProfile = true, openPage = { it.openProfile() }) { it.hasRoute(ProfileRoute::class) }

/** Fixed entry "Identificar canción" (not one of the three configurable positions). */
private val IdentifyTab = TopLevel(IdentifyRoute, "Identificar canción", com.rubengb.kalena.ui.identify.IdentifyIcon, com.rubengb.kalena.ui.identify.IdentifyIconFilled, openPage = { it.openIdentify() }) { it.hasRoute(IdentifyRoute::class) }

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
        Icon(if (selected) item.selectedIcon else item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp))
    }
}

/** Tab for a configurable slot. Every section maps to a real screen. */
internal fun tabFor(section: NavSection): TopLevel = when (section) {
    NavSection.HOME -> TopLevel(HomeRoute, section.label, NavIcons.Home, NavIcons.HomeFilled) { it.hasRoute(HomeRoute::class) }
    NavSection.SEARCH -> TopLevel(SearchRoute, section.label, Icons.Rounded.Search) { it.hasRoute(SearchRoute::class) }
    NavSection.LIBRARY -> TopLevel(LibraryRoute(), section.label, NavIcons.Library, NavIcons.LibraryFilled) { it.hasRoute(LibraryRoute::class) }
    NavSection.SONGS -> TopLevel(SongsRoute, section.label, Icons.Rounded.MusicNote) { it.hasRoute(SongsRoute::class) }
    NavSection.ALBUMS -> TopLevel(AlbumsRoute, section.label, Icons.Rounded.Album) { it.hasRoute(AlbumsRoute::class) }
    NavSection.ARTISTS -> TopLevel(ArtistsRoute, section.label, Icons.Rounded.Mic) { it.hasRoute(ArtistsRoute::class) }
    NavSection.PLAYLISTS -> TopLevel(PlaylistsRoute, section.label, NavIcons.Playlists, NavIcons.PlaylistsFilled) { it.hasRoute(PlaylistsRoute::class) }
    NavSection.FAVORITES -> TopLevel(FavoritesRoute, section.label, Icons.Rounded.Favorite) { it.hasRoute(FavoritesRoute::class) }
    NavSection.RADIO -> TopLevel(RadioRoute, section.label, Icons.Rounded.Radio) { it.hasRoute(RadioRoute::class) }
    NavSection.OFFLINE, NavSection.NONE -> TopLevel(OfflineRoute, section.label, Icons.Rounded.DownloadDone) { it.hasRoute(OfflineRoute::class) }
}

private fun startRouteFor(section: NavSection): Any = tabFor(section).route

private val OfflineTab = TopLevel(OfflineRoute, "Sin conexión", Icons.Rounded.CloudOff) { it.hasRoute(OfflineRoute::class) }

/** True while Jellyfin cannot be reached (provided by [MainScaffold]). */
private val LocalOfflineMode = androidx.compose.runtime.compositionLocalOf { false }

/**
 * The tabs: three chosen by the user + "Identificar canción" + Profile (both fixed, Profile
 * always last). While Jellyfin is unreachable they are replaced by "Sin conexión" + Profile.
 */
@Composable
internal fun rememberTopLevels(): List<TopLevel> {
    val settings by LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    val offline = LocalOfflineMode.current
    return remember(settings.navSlots, offline, settings.favorites) {
        // «Favoritos» off: its tab leaves the bar (the others close up).
        // Radio does not need Jellyfin: its tab stays while Jellyfin cannot be reached.
        if (offline) listOfNotNull(OfflineTab, tabFor(NavSection.RADIO).takeIf { NavSection.RADIO in NavSection.shown(settings.navSlots) }, ProfileTab)
        else NavSection.shown(settings.navSlots).filter { settings.favorites || it != NavSection.FAVORITES }.map(::tabFor) + IdentifyTab + ProfileTab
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
    // Held while the opening animation moves (see heldDuringIntro): the mini-player is not put in under the logo.
    val player = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val requests by openPlayerRequests.collectAsStateWithLifecycle()
    LaunchedEffect(requests) { if (requests > 0 && player.hasMedia) playerExpanded = true }
    // The widget's playlist or album (Rubén, 19-oct).
    val openRequest by container.openRequests.collectAsStateWithLifecycle()
    LaunchedEffect(openRequest) {
        val (kind, id) = openRequest ?: return@LaunchedEffect
        container.openRequests.value = null
        playerExpanded = false
        when (kind) {
            com.rubengb.kalena.widget.WidgetUpdater.KIND_PLAYLIST -> navigator.openPlaylist(id)
            com.rubengb.kalena.widget.WidgetUpdater.KIND_ALBUM -> navigator.openAlbum(id)
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    // Profile and settings are "about you / the app" screens: no mini-player there.
    val miniAllowed = destination?.hierarchy?.none {
        it.hasRoute(ProfileRoute::class) || it.hasRoute(SettingsRoute::class) || it.hasRoute(EqualizerRoute::class) ||
            it.hasRoute(UpdatesRoute::class)
    } ?: true
    val showMini = player.hasMedia && miniAllowed
    // Profile, Ajustes and the pages under them are pages of their own: no tab bar there, only
    // their back arrow (Ajustes too since Jorge's note of 12-oct, evening: the bar covered options).
    val onProfile = !miniAllowed
    val reduceBarMotion = Sonora.visual.reduceMotion
    val barEnter: EnterTransition = if (reduceBarMotion) EnterTransition.None else fadeIn(KalenaMotion.enter()) + slideInVertically(KalenaMotion.enter()) { it / 2 }
    val barExit: ExitTransition = if (reduceBarMotion) ExitTransition.None else fadeOut(KalenaMotion.exit()) + slideOutVertically(KalenaMotion.exit()) { it / 2 }
    // The room the bar takes at the bottom of the lists (none on those pages: they reach the bottom).
    val barSpace by animateDpAsState(
        if (onProfile) 0.dp else BAR_MARGIN + BAR_HEIGHT,
        if (reduceBarMotion) snap() else tween(KalenaMotion.MEDIUM),
        label = "barSpace",
    )

    // Remember the tab in use before the automatic "Sin conexión" screen, to return to it.
    var tabBeforeOffline by remember { mutableStateOf<Any?>(null) }
    // Where the app opens: the first tab, or the playlists screen in car mode (read once).
    val startRoute = remember {
        if (mode == com.rubengb.kalena.data.settings.ScreenMode.CAR) CarHomeRoute
        else startRouteFor(
            NavSection.shown(container.settings.current.navSlots)
                .firstOrNull { container.settings.current.favorites || it != NavSection.FAVORITES } ?: NavSection.HOME,
        )
    }
    val offlineMode = rememberOfflineMode()
    val showOfflineChip = rememberConnectionLost() &&
        destination?.hierarchy?.none { it.hasRoute(OfflineRoute::class) } != false
    // Enter / leave the contextual "Sin conexión" screen automatically (without closing the player).
    LaunchedEffect(offlineMode) {
        runCatching {
            val onOffline = nav.currentDestination?.hierarchy?.any { it.hasRoute(OfflineRoute::class) } == true
            // Radio does not need Jellyfin: whoever is listening to it there stays there.
            val onRadio = nav.currentDestination?.hierarchy?.any { it.hasRoute(RadioRoute::class) } == true
            if (offlineMode && !onOffline && !onRadio) {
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
    val menuHost = remember { com.rubengb.kalena.ui.components.MenuHost() }
    val searchBar = remember { com.rubengb.kalena.ui.search.SearchBarState() }
    // Inmersivo's mini-player is Apple Music's (reform of 27-oct, §9): 48 dp on the phone, 64 in Tablet.
    val miniStyle = when {
        Sonora.visual.galaxy || mode == com.rubengb.kalena.data.settings.ScreenMode.CAR -> com.rubengb.kalena.ui.player.MiniStyle.CLASSIC
        mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET -> com.rubengb.kalena.ui.player.MiniStyle.TABLET
        else -> com.rubengb.kalena.ui.player.MiniStyle.PHONE
    }
    val miniHeight = com.rubengb.kalena.ui.player.miniPlayerHeight(miniStyle)
    val miniSpace by animateDpAsState(if (showMini) miniHeight + 10.dp else 0.dp, label = "miniSpace")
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
    val galaxyStyle = Sonora.visual.galaxy
    val reduceMotionAll = Sonora.visual.reduceMotion
    // Tablet: mini-player (0) ⇄ integrated view (1), the same transformation as on the phone.
    val panelMorph = remember { androidx.compose.animation.core.Animatable(0f) }
    val morphScope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.SideEffect {
        morph.fromPanel = panelMode
        morph.swipeOpens = !panelMode
        morph.sheet = !panelMode && !galaxyStyle
        morph.reduceMotion = reduceMotionAll
        morph.reform = mode != com.rubengb.kalena.data.settings.ScreenMode.CAR
        keepPanelOnNavigation.value = panelMode
    }
    morph.settle = { expand, velocity ->
        if (panelMode) {
            if (tabletFull != expand) tabletFull = expand
        } else if (playerExpanded != expand) {
            playerExpanded = expand
        }
        morphScope.launch {
            morph.progress.animateTo(if (expand) 1f else 0f, morph.specFor(expand), velocity)
        }
    }
    val fullOpen = if (panelMode) playerExpanded && tabletFull else playerExpanded
    LaunchedEffect(fullOpen) {
        val target = if (fullOpen) 1f else 0f
        if (morph.progress.targetValue != target || !morph.progress.isRunning && morph.progress.value != target) {
            morph.progress.animateTo(target, morph.specFor(fullOpen))
        }
    }

    val downloadedIds by container.offline.downloadedIds.collectAsStateWithLifecycle()
    val offlineCollections by container.offline.collections.collectAsStateWithLifecycle()
    val offlineCollectionIds = remember(offlineCollections) { offlineCollections.map { it.id }.toSet() }

    CompositionLocalProvider(
        LocalNavigator provides navigator,
        LocalLayoutClass provides layout,
        LocalHazeState provides hazeState,
        com.rubengb.kalena.ui.components.LocalMenuHost provides menuHost,
        com.rubengb.kalena.ui.search.LocalSearchBar provides searchBar,
        LocalOfflineMode provides offlineMode,
        com.rubengb.kalena.ui.player.LocalPlayerMorph provides morph,
        com.rubengb.kalena.ui.player.LocalMiniStyle provides miniStyle,
        com.rubengb.kalena.ui.components.LocalDownloadedIds provides downloadedIds,
        com.rubengb.kalena.ui.components.LocalDownloadedCollections provides offlineCollectionIds,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Sonora.colors.background)
                .onSizeChanged { morph.travelPx = it.height * 0.72f }
                // Where the finger goes down: a song's menu grows from there (Rubén, 27-oct).
                .menuTouches(menuHost),
        ) {
            if (mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET) {
                // Tablet: content across the whole width; tab bar (left) and mini-player (right) at
                // the bottom. The integrated player is a panel docked on the right, a gutter away
                // from the content. It grows out of the mini-player pill and shrinks back into it
                // exactly like the phone's player: the panel is clipped to a shape that goes from
                // the pill to the panel, the cover travels between the two, and the texts fade.
                // The content changes width only once, at the start of each transition, so
                // nothing shakes; near the pill the panel cross-fades with the real mini-player.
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
                // Near the pill (both ways) the real mini-player is under the panel, so the hand-over
                // is a cross-fade (no flash of colour).
                val nearMini by remember { androidx.compose.runtime.derivedStateOf { panelMorph.value < PANEL_HANDOFF } }
                val panelMoving by remember { androidx.compose.runtime.derivedStateOf { panelMorph.value > 0f && panelMorph.value < 1f } }
                val miniShown = miniVisible && nearMini
                var panelOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                val miniRadius = with(androidx.compose.ui.platform.LocalDensity.current) { (miniHeight / 2).toPx() }
                val panelRadius = with(androidx.compose.ui.platform.LocalDensity.current) { com.rubengb.kalena.ui.theme.KalenaShapes.CONTAINER_RADIUS.toPx() }
                val panelWidth = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.3f).dp.coerceIn(PANEL_MIN_WIDTH, PANEL_MAX_WIDTH)
                val gutter = if (Sonora.colors.isDark) Color.Black else Color(0xFFE4E3E9)
                val divider = Sonora.colors.divider
                val density = androidx.compose.ui.platform.LocalDensity.current
                val panelWidthPx = with(density) { panelWidth.toPx() }
                // Free width for the bottom controls, eased (the content itself changes at once).
                val reserved by androidx.compose.animation.core.animateFloatAsState(
                    if (panelOpen) 1f else 0f,
                    if (reduceMotion) tween(160) else tween(PANEL_SLIDE_MS, easing = KalenaMotion.Standard),
                    label = "tabletBarRoom",
                )
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(gutter)) {
                    val fullWidth = maxWidth
                    // The content and the integrated player are two windows side by side, framed
                    // the same at the top and at the bottom: they start just under the status bar
                    // and end just above the gesture bar (which falls in the dark strip below them),
                    // all corners rounded, edge to edge at the sides, with a thin gap between them.
                    // The bar and the mini-player float inside the content window.
                    // Inmersivo (Rubén's reform, 26-oct): the library narrows with the panel as it unfolds.
                    val tabletReform = !galaxyStyle
                    // Inmersivo (reform of 27-oct, §8: «un solo movimiento continuo»): the window's width
                    // follows the panel's own progress frame by frame, set while laying out (nothing
                    // recomposes), and the end inset (a camera cut-out on that side) gives way to the
                    // panel gradually instead of jumping when it starts to open or close.
                    val endInsetPx = with(density) {
                        WindowInsets.safeDrawing.only(WindowInsetsSides.End).asPaddingValues()
                            .calculateEndPadding(androidx.compose.ui.platform.LocalLayoutDirection.current).toPx()
                    }
                    val fullWidthPx = with(density) { fullWidth.toPx() }
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .then(
                                if (tabletReform) Modifier.layout { measurable, constraints ->
                                    val p = panelMorph.value.coerceIn(0f, 1f)
                                    val w = (fullWidthPx - panelWidthPx * p - endInsetPx * (1f - p)).roundToInt().coerceAtLeast(0)
                                    val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                                    layout(w, placeable.height) { placeable.place(0, 0) }
                                } else Modifier.width(if (panelOpen) fullWidth - panelWidth else fullWidth),
                            )
                            // The window takes the status bar (screens inside do not add it again).
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    if (tabletReform || panelOpen) WindowInsetsSides.Vertical + WindowInsetsSides.Start else WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal,
                                ),
                            )
                            .padding(top = TABLET_TOP_GAP, bottom = TABLET_TOP_GAP)
                            .graphicsLayer {
                                clip = true
                                shape = TabletWindowShape
                            }
                            .background(Sonora.colors.background)
                            .drawWithContent {
                                drawContent()
                                val outline = TabletWindowShape.createOutline(size, layoutDirection, this)
                                drawOutline(outline, divider, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                            },
                    ) {
                        // The window already ends above the gesture bar.
                        val bottomPadding = PaddingValues(bottom = barSpace + 16.dp)
                        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                            AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                        }
                    }
                    if (tabletReform) {
                        TabletBottomBar(
                            progress = { panelMorph.value.coerceIn(0f, 1f) },
                            panelWidthPx = panelWidthPx,
                            showOfflineChip = showOfflineChip,
                            bar = {
                                androidx.compose.animation.AnimatedVisibility(visible = !onProfile, enter = barEnter, exit = barExit) {
                                    FloatingTabBar(destination, navigator)
                                }
                            },
                            mini = {
                                androidx.compose.animation.AnimatedVisibility(
                                    // The docked panel already shows what is playing.
                                    visible = miniShown,
                                    enter = if (panelShown) EnterTransition.None else fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                                    exit = if (panelOpen || panelShown) ExitTransition.None else fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                                ) {
                                    MiniPlayer(onExpand = { playerExpanded = true })
                                }
                            },
                            modifier = Modifier.align(Alignment.BottomStart),
                        )
                    } else Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .width(fullWidth - panelWidth * reserved)
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            // Same distance from the window's bottom edge as before from the screen's.
                            .padding(start = TABLET_BAR_INSET, end = if (panelOpen) 8.dp else TABLET_BAR_INSET, bottom = BAR_MARGIN + TABLET_TOP_GAP),
                    ) {
                        OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                        // Tab bar (left half) and mini-player (right half). With the integrated
                        // player open, the bar moves to the centre of the free space, a little
                        // narrower, and never reaches the panel.
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val half = (maxWidth - 20.dp) / 2
                            val compact = minOf(maxWidth * 0.7f, 520.dp)
                            val barWidth = half + (compact - half) * reserved
                            val barX = (maxWidth - compact) / 2 * reserved
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !onProfile,
                                enter = barEnter,
                                exit = barExit,
                                modifier = Modifier.align(Alignment.BottomStart).offset(x = barX).width(barWidth),
                            ) {
                                FloatingTabBar(destination, navigator)
                            }
                            Box(Modifier.align(Alignment.BottomEnd).width(half)) {
                                androidx.compose.animation.AnimatedVisibility(
                                    // The docked panel already shows what is playing.
                                    visible = miniShown,
                                    enter = if (panelShown) EnterTransition.None else fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                                    exit = if (panelOpen || panelShown) ExitTransition.None else fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                                ) {
                                    MiniPlayer(onExpand = { playerExpanded = true })
                                }
                            }
                        }
                    }
                    if (panelShown) {
                        // Pulling the panel down (from the top of whatever scrolls in it) closes it
                        // like its close button, with the same animation.
                        val pullThreshold = with(density) { PULL_TO_CLOSE.toPx() }
                        val pullToClose = remember(pullThreshold) { PullDownToClose(pullThreshold) { playerExpanded = false } }
                        Box(
                            panelModifier(panelWidth)
                                .align(Alignment.TopEnd)
                                .onGloballyPositioned { panelOrigin = it.positionInRoot() }
                                .graphicsLayer {
                                    val p = panelMorph.value.coerceIn(0f, 1f)
                                    // From the mini-player pill to the panel (and back).
                                    clip = p < 1f
                                    shape = if (tabletReform) {
                                        // Inmersivo: the pill stretches across to the panel's width first,
                                        // then up to its height and place, its corners becoming the panel's.
                                        com.rubengb.kalena.ui.player.UnfoldShape(
                                            morph.miniBounds?.translate(-panelOrigin),
                                            null,
                                            miniRadius,
                                            panelRadius,
                                            p,
                                        )
                                    } else com.rubengb.kalena.ui.player.SheetShape(morph.miniBounds?.translate(-panelOrigin), miniRadius, p)
                                    alpha = (p / PANEL_HANDOFF).coerceIn(0f, 1f)
                                },
                        ) {
                            com.rubengb.kalena.ui.player.PlayerSidePanel(
                                onClose = { playerExpanded = false },
                                onFullScreen = { tabletFull = true },
                                modifier = Modifier.fillMaxSize().nestedScroll(pullToClose),
                                // Texts and controls appear in the second half (and leave first);
                                // Inmersivo: block after block at the end (title, bar, controls…).
                                contentAlpha = { if (tabletReform) 1f else ((panelMorph.value - 0.45f) / 0.55f).coerceIn(0f, 1f) },
                                blockAlpha = if (tabletReform) { i -> ((panelMorph.value - (PANEL_BLOCKS_FROM + PANEL_BLOCK_STEP * i)) / PANEL_BLOCK_IN).coerceIn(0f, 1f) } else null,
                                // While it moves, the travelling cover is the one shown.
                                coverHidden = { panelMorph.value < 1f },
                            )
                        }
                    }
                    // The cover travels between the round mini cover and the panel's cover.
                    if (panelMoving) PanelTravellingCover(morph, { panelMorph.value }, androidx.compose.ui.geometry.Offset.Zero)
                }
            } else if (mode == com.rubengb.kalena.data.settings.ScreenMode.CAR) {
                // Car: playlists, and at the bottom the mini-player with the profile next to it.
                val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + BAR_MARGIN + com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT + 16.dp)
                Box(Modifier.fillMaxSize().hazeSource(hazeState).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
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
                val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + barSpace + miniSpace + 16.dp)
                // Inmersivo's phone in Buscar: the bar is its search field (CollapsingTabBar), which
                // rises over the keyboard; the mini-player steps aside while typing.
                val inSearchBar = miniStyle == com.rubengb.kalena.ui.player.MiniStyle.PHONE &&
                    destination?.hierarchy?.any { it.hasRoute(SearchRoute::class) } == true
                val typing = inSearchBar && searchBar.focused && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
                // Leaving Buscar while typing: the keyboard goes with its field.
                val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
                LaunchedEffect(inSearchBar) { if (!inSearchBar && searchBar.focused) focusManager.clearFocus() }
                // The tab bar folds into Inicio + Buscar while the content scrolls (Móvil only).
                val collapseScope = androidx.compose.runtime.rememberCoroutineScope()
                val barCollapse = remember { TabBarCollapse(collapseScope) }
                val collapseDistance = with(androidx.compose.ui.platform.LocalDensity.current) { COLLAPSE_DISTANCE.toPx() }
                val reduceMotion = Sonora.visual.reduceMotion
                val collapseBars = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.collapseBars
                androidx.compose.runtime.SideEffect {
                    barCollapse.distancePx = collapseDistance
                    barCollapse.reduceMotion = reduceMotion
                    // While offline the bar only has "Sin conexión" + Perfil: it stays as it is. Nor
                    // with «Compactar barras al desplazar» off (Jorge's list of 26-oct, point 2). In
                    // Buscar the bar is the search field: it stays too (Inmersivo).
                    barCollapse.enabled = !offlineMode && collapseBars && !inSearchBar
                }
                // A new screen (or going back), or the setting turned off, starts with the whole bar.
                LaunchedEffect(entry?.id, offlineMode, collapseBars) { barCollapse.expand() }
                Box(Modifier.fillMaxSize().nestedScroll(barCollapse.connection).hazeSource(hazeState)) {
                    AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .then(if (inSearchBar) Modifier.imePadding() else Modifier)
                        .padding(start = 14.dp, end = 14.dp, bottom = BAR_MARGIN),
                ) {
                    OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                    AnimatedVisibility(
                        visible = !onProfile,
                        enter = barEnter,
                        exit = barExit,
                    ) {
                        CollapsingTabBar(barCollapse, miniVisible && !typing, destination, navigator, onExpandPlayer = { playerExpanded = true })
                    }
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    SideRail(nav, navigator)
                    VerticalDivider(color = Sonora.colors.divider)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val bottomPadding = PaddingValues(bottom = miniSpace + navInsets.calculateBottomPadding() + 16.dp)
                        Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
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
                    // Tablet, Inmersivo: the full player unfolds from the panel as the panel did from the pill.
                    unfold = panelMode && !galaxyStyle,
                    // Tablet: closing the full player returns to the integrated view, never to the mini-player.
                    onCollapse = { if (panelMode) tabletFull = false else playerExpanded = false },
                    onShowAsPanel = if (panelMode) {
                        { tabletFull = false }
                    } else null,
                )
            }
            // Inmersivo's «⋯» menus grow out of their button over everything (Rubén, 27-oct).
            com.rubengb.kalena.ui.components.MenuOverlay(menuHost)
        }
    }
}

internal val BAR_HEIGHT = 64.dp

/** Space between the content and the integrated player (Tablet). */
private val PANEL_GAP = 8.dp

/** Tablet: space between the screen edges and the tab bar / mini-player. */
private val TABLET_BAR_INSET = 20.dp

/** Tablet: space between the status bar and the top of both windows (and the same at the bottom). */
private val TABLET_TOP_GAP = 4.dp

/** Tablet windows: framed alike at the top and at the bottom, all corners rounded. */
internal val TabletWindowShape = RoundedCornerShape(com.rubengb.kalena.ui.theme.KalenaShapes.CONTAINER_RADIUS)

/** Where the integrated player sits (Tablet): on the right, a gutter away from the content. */
@Composable
private fun panelModifier(width: androidx.compose.ui.unit.Dp): Modifier = Modifier
    .fillMaxHeight()
    .width(width)
    // Same frame as the content window: under the status bar, above the gesture bar.
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
    .padding(top = TABLET_TOP_GAP, bottom = TABLET_TOP_GAP, start = PANEL_GAP)

/** Tablet: how far the integrated player has to be pulled down (past the top of its content) to close. */
private val PULL_TO_CLOSE = 96.dp

/**
 * Tablet: closes the integrated player when it is pulled down. Only what is left over once the
 * content has scrolled counts, so the lyrics or the queue close it only from their very top; a
 * quick flick down from there closes it too.
 */
private class PullDownToClose(
    private val thresholdPx: Float,
    private val onClose: () -> Unit,
) : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    private var pulled = 0f

    override fun onPostScroll(
        consumed: androidx.compose.ui.geometry.Offset,
        available: androidx.compose.ui.geometry.Offset,
        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
    ): androidx.compose.ui.geometry.Offset {
        if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
        if (available.y > 0f) {
            pulled += available.y
            if (pulled >= thresholdPx) {
                pulled = 0f
                onClose()
            }
            return androidx.compose.ui.geometry.Offset(0f, available.y)
        }
        if (consumed.y != 0f || available.y < 0f) pulled = 0f
        return androidx.compose.ui.geometry.Offset.Zero
    }

    override suspend fun onPostFling(
        consumed: androidx.compose.ui.unit.Velocity,
        available: androidx.compose.ui.unit.Velocity,
    ): androidx.compose.ui.unit.Velocity {
        val flick = pulled > 0f && available.y > FLICK_TO_CLOSE
        pulled = 0f
        if (flick) onClose()
        return androidx.compose.ui.unit.Velocity.Zero
    }

    private companion object {
        /** Pixels per second of a downward flick that closes the panel. */
        const val FLICK_TO_CLOSE = 1800f
    }
}

/** Duration of the integrated player appearing / shrinking into the mini-player (Tablet). */
private const val PANEL_SLIDE_MS = 340

/**
 * Tablet, Inmersivo: the integrated view's blocks (top bar, title, bar, controls, bottom row) come
 * in one after the other at the end of its unfolding: from this progress on, each this much after
 * the one before (≈ 90 ms at the panel's speed), each over this much.
 */
private const val PANEL_BLOCKS_FROM = 0.6f
private const val PANEL_BLOCK_STEP = 0.07f
private const val PANEL_BLOCK_IN = 0.18f

/** Below this progress, while minimising, the real mini-player shows under the shrinking card. */
private const val PANEL_HANDOFF = 0.25f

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
                // The mini cover's corners (round, or Inmersivo's rounded square) → the panel cover's; radii in its scale.
                shape = RoundedCornerShape(com.rubengb.kalena.ui.player.lerpF(morph.miniCornerAt(end.width), morph.panelArtCornerPx, p))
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
                .selectable(selected = selected, role = Role.Tab, onClick = { item.openPage?.invoke(navigator) ?: navigator.openTab(item.route) })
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
                onClick = { item.openPage?.invoke(navigator) ?: navigator.openTab(item.route) },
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

/** Album, artist and playlist pages coming in and going back (see [AppNavHost]). */
private const val DETAIL_MS = 420
/** How dark the page under them gets (its own fade over Kalena's dark background). */
private const val UNDER_ALPHA = 0.6f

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
    // Album, artist and playlist pages, as Apple Music (Rubén, 22-oct: going back was abrupt): the
    // page comes in over the other, which drifts a third to the left and darkens; going back it
    // follows the finger one to one (Android plays the transition by the gesture's progress, and
    // the curve used before moved the page 45 % with 5 % of the gesture) and ends softly.
    val follow = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0.3f, 0.5f, 1f)
    val detailSlide = tween<IntOffset>(DETAIL_MS, easing = follow)
    val detailFade = tween<Float>(DETAIL_MS, easing = follow)
    val detailIn: EnterTransition = slideInHorizontally(detailSlide) { it }
    val detailOut: ExitTransition = slideOutHorizontally(detailSlide) { it }
    val underOut: ExitTransition = slideOutHorizontally(detailSlide) { -it * 3 / 10 } + fadeOut(detailFade, targetAlpha = UNDER_ALPHA)
    val underIn: EnterTransition = slideInHorizontally(detailSlide) { -it * 3 / 10 } + fadeIn(detailFade, initialAlpha = UNDER_ALPHA)
    fun detail(dest: androidx.navigation.NavDestination) =
        dest.hasRoute(AlbumRoute::class) || dest.hasRoute(ArtistRoute::class) || dest.hasRoute(PlaylistRoute::class)

    // Inmersivo (not Galaxy, not Coche, not with «Reducir movimiento»): album, artist and playlist
    // pages open out of the card tapped and go back into it (CardTransform, 26-oct).
    val settingsNow = LocalAppContainer.current.settings.current
    val largeScreen = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    val cardsOpen = !reduceMotion && !Sonora.visual.galaxy &&
        settingsNow.effectiveScreenMode(largeScreen) != com.rubengb.kalena.data.settings.ScreenMode.CAR
    val cardTransform = remember { CardTransform() }.takeIf { cardsOpen }
    val cardUnderOut: ExitTransition = fadeOut(tween(CARD_OPEN_MS, easing = KalenaMotion.Standard), targetAlpha = CARD_UNDER_ALPHA)
    val cardUnderIn: EnterTransition = fadeIn(tween(CARD_CLOSE_MS, easing = KalenaMotion.Standard), initialAlpha = CARD_UNDER_ALPHA)
    fun fromCard(initial: androidx.navigation.NavBackStackEntry, target: androidx.navigation.NavBackStackEntry) =
        cardTransform?.opensFromCard(initial, target) == true
    fun intoCard(leaving: androidx.navigation.NavBackStackEntry, back: androidx.navigation.NavBackStackEntry) =
        cardTransform?.origins?.get(leaving.id)?.fromEntry == back.id

    fun AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.popEnter(): EnterTransition = when {
        reduceMotion -> simpleIn
        tab(initialState.destination) -> tabIn
        detail(initialState.destination) && intoCard(initialState, targetState) -> cardUnderIn
        detail(initialState.destination) -> underIn
        else -> popIn
    }
    fun AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.popExit(): ExitTransition = when {
        reduceMotion -> simpleOut
        tab(initialState.destination) -> tabOut
        // Back into its card: the page draws its own closing (CardPage).
        detail(initialState.destination) && intoCard(initialState, targetState) -> ExitTransition.None
        detail(initialState.destination) -> detailOut
        else -> popOut
    }

    val startSettings = LocalAppContainer.current.settings.current
    CompositionLocalProvider(LocalArtSpots provides cardTransform) {
    NavHost(
        navController = nav,
        modifier = Modifier.cardTaps(cardTransform),
        // The first configured tab is where the app opens (read once per session).
        startDestination = start,
        enterTransition = {
            when {
                reduceMotion -> simpleIn
                tab(targetState.destination) -> tabIn
                // Out of a card: the page draws its own opening (CardPage).
                detail(targetState.destination) && fromCard(initialState, targetState) -> EnterTransition.None
                detail(targetState.destination) -> detailIn
                else -> pushIn
            }
        },
        exitTransition = {
            when {
                reduceMotion -> simpleOut
                tab(targetState.destination) -> tabOut
                // Under a page opening out of a card: it only dims a little, without moving.
                detail(targetState.destination) && fromCard(initialState, targetState) -> cardUnderOut
                detail(targetState.destination) -> underOut
                else -> pushOut
            }
        },
        popEnterTransition = { popEnter() },
        popExitTransition = { popExit() },
        // The predictive back gesture plays the same going back, following the finger. Navigation
        // 2.9+ has its own for it otherwise (the page shrinking to 70 % towards the middle, the one
        // behind only fading in), which every screen showed since 2.39.0, and it went over
        // CardPage's own closing (measured frame by frame in CardTransformRenderTest, 27-oct).
        predictivePopEnterTransition = { _ -> popEnter() },
        predictivePopExitTransition = { _ -> popExit() },
    ) {
        screen<HomeRoute> { HomeScreen(contentPadding = padding) }
        screen<SearchRoute> { SearchScreen(padding) }
        screen<LibraryRoute> { entry ->
            // Full screen in every mode; opening an item navigates to its own screen.
            val search = entry.toRoute<LibraryRoute>().search
            if (!com.rubengb.kalena.ui.theme.Sonora.visual.galaxy && search == null) {
                // Inmersivo (Rubén, 27-oct): Apple Music's Biblioteca, its sections pushed over it.
                com.rubengb.kalena.ui.library.ImmersiveLibraryHome(
                    padding,
                    onShelf = navigator::openShelf,
                    onPin = navigator::openPin,
                    onAlbum = navigator::openAlbum,
                )
            } else {
                LibraryScreen(padding, search, onOpen = navigator::open)
            }
        }
        screen<LibrarySectionRoute> { entry ->
            val shelf = runCatching { com.rubengb.kalena.ui.library.LibraryShelf.valueOf(entry.toRoute<LibrarySectionRoute>().shelf) }
                .getOrDefault(com.rubengb.kalena.ui.library.LibraryShelf.ALBUMS)
            if (shelf == com.rubengb.kalena.ui.library.LibraryShelf.FAVORITES) {
                LibraryScreen(
                    padding, null, onOpen = navigator::open, title = "Favoritos",
                    tabs = listOf(LibraryTab.SONGS, LibraryTab.ALBUMS, LibraryTab.ARTISTS), lockFavorites = true, onBack = navigator::back,
                )
            } else {
                LibraryScreen(
                    padding, null, onOpen = navigator::open, title = "Sección",
                    initialTab = shelf.tab, titleFollowsTab = true, onBack = navigator::back,
                )
            }
        }
        screen<DownloadsRoute> { com.rubengb.kalena.ui.offline.OfflineScreen(padding, onBack = navigator::back) }
        screen<GenreRoute> { com.rubengb.kalena.ui.search.GenreScreen(it.toRoute<GenreRoute>().genre, padding) }
        screen<ProfileRoute> { ProfileScreen(padding) }
        screen<IdentifyRoute> { com.rubengb.kalena.ui.identify.IdentifyScreen(padding) }
        screen<SettingsRoute> { SettingsScreen(padding, it.toRoute<SettingsRoute>().category) }
        screen<EqualizerRoute> { EqualizerScreen(padding) }
        screen<UpdatesRoute> { com.rubengb.kalena.ui.update.UpdatesScreen(padding) }
        detailScreen<AlbumRoute>(nav, cardTransform) { AlbumScreen(it.toRoute<AlbumRoute>().id, padding) }
        detailScreen<ArtistRoute>(nav, cardTransform) { ArtistScreen(it.toRoute<ArtistRoute>().id, padding) }
        detailScreen<PlaylistRoute>(nav, cardTransform) { PlaylistScreen(it.toRoute<PlaylistRoute>().id, padding) }
        screen<SongRoute> { SongScreen(it.toRoute<SongRoute>().id, padding) }
        screen<SongsRoute> { LibrarySection(padding, navigator, "Canciones", listOf(LibraryTab.SONGS)) }
        screen<AlbumsRoute> { LibrarySection(padding, navigator, "Álbumes", listOf(LibraryTab.ALBUMS)) }
        screen<ArtistsRoute> { LibrarySection(padding, navigator, "Artistas", listOf(LibraryTab.ARTISTS)) }
        screen<PlaylistsRoute> { LibrarySection(padding, navigator, "Playlists", listOf(LibraryTab.PLAYLISTS)) }
        screen<FavoritesRoute> {
            LibrarySection(padding, navigator, "Favoritos", listOf(LibraryTab.SONGS, LibraryTab.ALBUMS, LibraryTab.ARTISTS), lockFavorites = true)
        }
        screen<OfflineRoute> { com.rubengb.kalena.ui.offline.OfflineScreen(padding) }
        screen<RadioRoute> { com.rubengb.kalena.ui.radio.RadioScreen(padding) }
        screen<CarHomeRoute> { com.rubengb.kalena.ui.car.CarHomeScreen(padding) }
    }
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

/** Inmersivo's player card: corners while it is not all the way up. */
private val SHEET_CORNER = 28.dp
/** Coche (as before the reform): how much the screen behind darkens with the card up (BitChord: a quarter). */
private const val SHEET_SCRIM = 0.25f
/** Coche (as before): how late the cover's centre rises (p^this; BitChord's video, 23-oct). */
private const val SHEET_COVER_RISE = 2.4

/** The opening/closing full player, clipped to a panel that grows out of the mini-player (Inmersivo: a card). */
@Composable
private fun PlayerOverlay(
    morph: com.rubengb.kalena.ui.player.PlayerMorph,
    unfold: Boolean = false,
    onCollapse: () -> Unit,
    onShowAsPanel: (() -> Unit)? = null,
) {
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val miniRadius = with(density) {
        // The panel (Tablet) has the corners of Kalena's containers; the mini-player is a capsule.
        if (morph.fromPanel) com.rubengb.kalena.ui.theme.KalenaShapes.CONTAINER_RADIUS.toPx()
        else morph.miniBounds?.height?.div(2f) ?: (com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT / 2).toPx()
    }
    val sheet = morph.sheet
    val sheetCorner = with(density) { SHEET_CORNER.toPx() }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                origin = it.positionInRoot()
                morph.sheetHeight = it.size.height.toFloat()
                morph.sheetOrigin = origin
            }
            .graphicsLayer {
                if (sheet) return@graphicsLayer
                val p = morph.progress.value.coerceIn(0f, 1f)
                clip = p < 1f
                shape = if (unfold) {
                    // Inmersivo (Rubén's reform, 26-oct): stretching left to the whole width first,
                    // then up and down to the whole height.
                    com.rubengb.kalena.ui.player.UnfoldShape(morph.startBounds?.translate(-origin), null, miniRadius, 0f, p)
                } else com.rubengb.kalena.ui.player.SheetShape(morph.startBounds?.translate(-origin), miniRadius, p)
            }
            // The panel is opaque to touches: nothing behind it reacts while it is open.
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        if (sheet) {
            // The screen behind darkens as the card comes up, following the finger. Coche, as before
            // (BitChord's quarter); Inmersivo (reform of 27-oct, §8), as iOS 26's sheets: black at 24 %,
            // without shrinking (Rubén chose it over the brief's 0.92–0.94).
            val dim = if (morph.reform) com.rubengb.kalena.ui.theme.ImmersiveLayout.SHEET_DIM else SHEET_SCRIM
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(Color.Black, alpha = dim * morph.progress.value.coerceIn(0f, 1f))
                },
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = morph.progress.value.coerceIn(0f, 1f)
                    if (sheet) {
                        // The card (Rubén's reform, 26-oct): rising from the mini-player's height with
                        // everything on it and following the finger down, its top corners rounded
                        // while it is not all the way up; all of it (background, texts, buttons)
                        // fades in as it rises (≈ p²; with the lyrics or the queue BitChord's ≈ √p).
                        // The cover travels on its own, solid throughout.
                        translationY = morph.sheetOffset(p)
                        alpha = morph.sheetAlpha(p)
                        clip = p < 1f
                        shape = RoundedCornerShape(topStart = sheetCorner * (1f - p), topEnd = sheetCorner * (1f - p))
                    } else if (morph.fromPanel) {
                        // From the integrated view (Tablet) the full player fades in over the panel as it
                        // grows, so the panel's own content never jumps to a cropped full player.
                        alpha = (p / 0.3f).coerceIn(0f, 1f)
                    }
                }
                // Inside the card: the big cover's place is measured from here (see restRectOf).
                .onGloballyPositioned { morph.sheetCoordinates = it },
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
    // «Reducir movimiento»: the card only fades in its place, with its own cover.
    if (morph.sheet && morph.reform && morph.reduceMotion) return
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
                val restTop = end.rect.center.y - end.rect.height * k / 2f
                if (morph.sheet && !morph.reform) {
                    // Coche, as before (BitChord's, measured on Rubén's video, 23-oct): size and left
                    // edge with the card, the centre rising later (p^2.4).
                    val s = com.rubengb.kalena.ui.player.lerpF(start.width / end.rect.width, k, p)
                    scaleX = s
                    scaleY = s
                    translationX = com.rubengb.kalena.ui.player.lerpF(start.left, endLeft, p) - origin.x
                    val rise = Math.pow(p.toDouble(), SHEET_COVER_RISE).toFloat()
                    val centre = com.rubengb.kalena.ui.player.lerpF(start.center.y, restTop + end.rect.height * k / 2f, rise)
                    translationY = centre - end.rect.height * s / 2f - origin.y
                } else if (morph.sheet && morph.smallHeader) {
                    // The lyrics or the queue open (BitChord's, measured on Rubén's video, 26-oct):
                    // the small header's cover, solid, goes with the card (which starts with it on the
                    // mini-player's cover) and grows from the mini-player's size to its own (≈ p^0.45).
                    val g = com.rubengb.kalena.ui.player.PlayerMorph.headerCoverGrowth(p)
                    val s = com.rubengb.kalena.ui.player.lerpF(start.width / end.rect.width, k, g)
                    scaleX = s
                    scaleY = s
                    translationX = com.rubengb.kalena.ui.player.lerpF(start.left, endLeft, g) - origin.x
                    translationY = restTop + morph.sheetOffset(p) - origin.y
                } else if (morph.sheet) {
                    // Inmersivo's card (Rubén's reform, 26-oct): the cover grows very quickly at
                    // first (1 - (1 - p)³) almost where the mini-player is, resting on it, and then
                    // rises with the card to its place; closing, it goes down with the card still
                    // big and only at the end shrinks into the mini-player's cover.
                    val g = com.rubengb.kalena.ui.player.PlayerMorph.coverGrowth(p)
                    val s = com.rubengb.kalena.ui.player.lerpF(start.width / end.rect.width, k, g)
                    scaleX = s
                    scaleY = s
                    translationX = com.rubengb.kalena.ui.player.lerpF(start.left, endLeft, g) - origin.x
                    // Resting on the mini-player (its bottom on the mini cover's) until the card,
                    // carrying the cover's place, comes past it.
                    val onMini = start.bottom - end.rect.height * s
                    translationY = minOf(onMini, restTop + morph.sheetOffset(p)) - origin.y
                } else {
                    val s = com.rubengb.kalena.ui.player.lerpF(start.width / end.rect.width, k, p)
                    scaleX = s
                    scaleY = s
                    translationX = com.rubengb.kalena.ui.player.lerpF(start.left, endLeft, p) - origin.x
                    translationY = com.rubengb.kalena.ui.player.lerpF(start.top, restTop, p) - origin.y
                }
                // The mini cover's corners (round, or Inmersivo's rounded square) or the panel cover's
                // (Tablet) → the shape of the big cover.
                // The box is drawn at the big cover's size and scaled, so radii are in that scale.
                val startRadius = if (morph.fromPanel) morph.panelArtCornerPx * end.rect.width / start.width.coerceAtLeast(1f) else morph.miniCornerAt(end.rect.width)
                shape = RoundedCornerShape(com.rubengb.kalena.ui.player.lerpF(startRadius, end.cornerPx, p))
                clip = true
                shadowElevation = end.shadowPx * morph.fullArtShadow * p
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
        CompositionLocalProvider(LocalEntryId provides entry.id) {
            Box(Modifier.fillMaxSize().background(Sonora.colors.background)) { content(entry) }
        }
    }
}

/** An album, artist or playlist page: like [screen], and it may open out of a card ([CardPage]). */
private inline fun <reified T : Any> androidx.navigation.NavGraphBuilder.detailScreen(
    nav: NavHostController,
    transform: CardTransform?,
    noinline content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalEntryId provides entry.id) {
            CardPage(entry, nav, transform) {
                Box(Modifier.fillMaxSize().background(Sonora.colors.background)) { content(entry) }
            }
        }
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

/**
 * Tablet, Inmersivo (reform of 27-oct, §8 «Despliegue continuo»): the tab bar (left half) and the
 * mini-player (right half) at the bottom of the library's window. As the integrated player unfolds
 * ([progress] 0 → 1, the panel's own), the free room narrows with it and the bar moves to its middle,
 * a little narrower, while the panel grows out of the mini-player, which stays in its place until
 * the panel takes over; all of it with the panel's own progress, worked out while laying out
 * (nothing recomposes per frame). Before, the room eased on a timer of its own (340 ms), the end
 * margin switched at once and the bar ran under the mini-player.
 */
@Composable
internal fun TabletBottomBar(
    progress: () -> Float,
    panelWidthPx: Float,
    showOfflineChip: Boolean,
    bar: @Composable () -> Unit,
    mini: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val startPx = with(density) { TABLET_BAR_INSET.toPx() }
    val endOpenPx = with(density) { 8.dp.toPx() }
    val gapPx = with(density) { 20.dp.toPx() }
    val compactMaxPx = with(density) { 520.dp.toPx() }
    Column(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            // Same distance from the window's bottom edge as before from the screen's.
            .padding(bottom = BAR_MARGIN + TABLET_TOP_GAP)
            .layout { measurable, constraints ->
                // The room left of the panel, less the margins (the end one shrinking to the panel's gap).
                val p = progress()
                val end = startPx + (endOpenPx - startPx) * p
                val w = (constraints.maxWidth - panelWidthPx * p - startPx - end).roundToInt().coerceAtLeast(0)
                val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                layout(constraints.maxWidth, placeable.height) { placeable.place(startPx.roundToInt(), 0) }
            },
    ) {
        OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
        androidx.compose.ui.layout.Layout(
            contents = listOf(bar, mini),
            modifier = Modifier.fillMaxWidth(),
        ) { (barMeasurables, miniMeasurables), constraints ->
            val p = progress()
            // The room with the panel closed (w0) and open (w1); this row is as wide as the room now.
            val w0 = constraints.maxWidth + panelWidthPx * p + (endOpenPx - startPx) * p
            val w1 = w0 - panelWidthPx - (endOpenPx - startPx)
            // Closed: the bar on the left half, the mini-player on the right half.
            val half0 = ((w0 - gapPx) / 2f).coerceAtLeast(0f)
            // Open: the bar a little narrower in the middle of the room (the mini-player is gone).
            val compact = minOf(w1 * 0.7f, compactMaxPx)
            val openLeft = (w1 - compact) / 2f
            val openRight = openLeft + compact
            // Each edge only ever moves one way (measured in TabletUnfoldRenderTest). The left one
            // goes with the panel from the start. The right one, if it has to move right, waits until
            // the panel has taken over from the mini-player (PANEL_HANDOFF) and then sets off softly:
            // until then the mini-player is still there, and the bar keeps its gap to it. Before, the
            // bar ran under the mini-player from ≈ 10 % of the way.
            val left = openLeft * p
            val q = if (openRight > half0) smoothStep(((p - PANEL_HANDOFF) / (1f - PANEL_HANDOFF)).coerceIn(0f, 1f)) else p
            val right = half0 + (openRight - half0) * q
            // Each edge rounded on its own, so neither wobbles by a pixel while the other moves.
            val leftPx = left.roundToInt()
            val barWidth = (right.roundToInt() - leftPx).coerceAtLeast(0)
            val barPlaceables = barMeasurables.map { it.measure(androidx.compose.ui.unit.Constraints(maxWidth = barWidth, minWidth = 0)) }
            // The mini-player stays where it is while the panel grows out of it (and shrinks back into it).
            val miniPlaceables = miniMeasurables.map { it.measure(androidx.compose.ui.unit.Constraints.fixedWidth(half0.roundToInt())) }
            val height = maxOf(barPlaceables.maxOfOrNull { it.height } ?: 0, miniPlaceables.maxOfOrNull { it.height } ?: 0)
            layout(constraints.maxWidth, height) {
                barPlaceables.forEach { it.place(leftPx, height - it.height) }
                miniPlaceables.forEach { it.place((w0 - half0).roundToInt(), height - it.height) }
            }
        }
    }
}

/** 0..1 eased at both ends (3x² − 2x³). */
private fun smoothStep(x: Float): Float = x * x * (3f - 2f * x)
