package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.layout
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import com.rubengb.kalena.ui.theme.KalenaMotion
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.blur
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
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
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
import com.rubengb.kalena.ui.home.HomeScreen
import com.rubengb.kalena.ui.library.LibraryScreen
import com.rubengb.kalena.ui.library.LibraryTab
import com.rubengb.kalena.data.settings.NavSection
import com.rubengb.kalena.data.settings.identifyLivesInSearch
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.CloudOff
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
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
import com.rubengb.kalena.ui.material.materialGlass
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
internal fun TabIcon(item: TopLevel, selected: Boolean, tint: Color, avatar: androidx.compose.ui.unit.Dp = 36.dp) {
    if (item.isProfile) {
        val colors = Sonora.colors
        val ring by animateColorAsState(if (selected) colors.accent else colors.textSecondary.copy(alpha = 0.35f), label = "avatarRing")
        val ringWidth by animateDpAsState(if (selected) 2.dp else 1.dp, label = "avatarRingWidth")
        Box(
            Modifier
                .size(avatar)
                .border(ringWidth, ring, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            com.rubengb.kalena.ui.profile.UserAvatar(size = avatar - 6.dp, decorative = true)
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
    NavSection.RADIO -> RadioTab
    NavSection.IDENTIFY -> IdentifyTab
    NavSection.OFFLINE, NavSection.NONE -> TopLevel(OfflineRoute, section.label, Icons.Rounded.DownloadDone) { it.hasRoute(OfflineRoute::class) }
}

private fun startRouteFor(section: NavSection): Any = tabFor(section).route

private val OfflineTab = TopLevel(OfflineRoute, "Sin conexión", Icons.Rounded.CloudOff) { it.hasRoute(OfflineRoute::class) }

/** True while Jellyfin cannot be reached (provided by [MainScaffold]). */
private val LocalOfflineMode = androidx.compose.runtime.compositionLocalOf { false }

/**
 * The bar's tabs in pages: those chosen by the user (1 to 8, Radio and «Identificar canción» among
 * them), four to a page; with four or fewer there is a single page (Jorge's review of 2.57.0;
 * until then the first page had three and the second Radio and «Identificar canción», fixed).
 * Profile is outside the pages, always last and always there. While Jellyfin is unreachable there is a single page: «Sin conexión» and
 * Radio (it plays without Jellyfin).
 */
internal class BarPages(val pages: List<List<TopLevel>>, val profile: TopLevel) {
    /** Every tab, in order (the collapsed bar's section, the side rail). */
    val all: List<TopLevel> get() = pages.flatten() + profile
}

private val RadioTab = TopLevel(RadioRoute, NavSection.RADIO.label, Icons.Rounded.Radio) { it.hasRoute(RadioRoute::class) }

@Composable
internal fun rememberBarPages(): BarPages {
    val settings by LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    val offline = LocalOfflineMode.current
    val identifyInSearch = settings.identifyLivesInSearch(Sonora.visual.material)
    return remember(settings.navSlots, offline, settings.favorites, identifyInSearch) {
        if (offline) BarPages(listOf(listOf(OfflineTab, RadioTab)), ProfileTab)
        // The same positions in Galaxy and Material (Jorge, 3-nov: one bar, not two apps); by
        // position, 1–4 and 5–8 (see NavSection.pages). «Favoritos» off and «Identificar canción»
        // in Buscar leave the bar.
        else BarPages(
            NavSection.pages(settings.navSlots) { s ->
                (settings.favorites || s != NavSection.FAVORITES) && !(identifyInSearch && s == NavSection.IDENTIFY)
            }.map { page -> page.map(::tabFor) },
            ProfileTab,
        )
    }
}

/** Every tab in order, Profile last (see [BarPages]). */
@Composable
internal fun rememberTopLevels(): List<TopLevel> {
    val pages = rememberBarPages()
    return remember(pages) { pages.all }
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

/** Rubén, 21:31: «Usando» with its capital after the point. */
internal const val OFFLINE_CHIP = "Sin conexión · Usando lo guardado"

/** Discreet "working offline" capsule: Kalena keeps showing what is saved on the phone. */
@Composable
internal fun OfflineChip(visible: Boolean, modifier: Modifier = Modifier) {
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(KalenaMotion.enter()) + scaleIn(KalenaMotion.enter(), initialScale = 0.9f),
        exit = fadeOut(KalenaMotion.exit()) + scaleOut(KalenaMotion.exit(), targetScale = 0.9f),
        modifier = modifier,
    ) {
        if (Sonora.visual.material) {
            // Material (3.1.4, Rubén, 21:31): a chip on surface-container-high with a level-2 shadow,
            // its symbol and label-l as Material's chips.
            val scheme = MaterialTheme.colorScheme
            Row(
                Modifier
                    .shadow(3.dp, CircleShape)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .heightIn(min = 36.dp)
                    .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.rubengb.kalena.ui.material.MSym("cloud_off", size = 18.dp, tint = scheme.onSurfaceVariant)
                Spacer(Modifier.size(8.dp))
                Text(OFFLINE_CHIP, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
            }
        } else Row(
            Modifier
                .liquidGlass(com.rubengb.kalena.ui.theme.KalenaShapes.pill, elevation = 8.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = Sonora.colors.textSecondary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.size(8.dp))
            Text(OFFLINE_CHIP, style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary)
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
    // Material: Perfil is a tab (prototype), with its bar and mini-player.
    val profileIsTab = Sonora.visual.material
    val miniAllowed = destination?.hierarchy?.none {
        (it.hasRoute(ProfileRoute::class) && !profileIsTab) || it.hasRoute(SettingsRoute::class) || it.hasRoute(EqualizerRoute::class) ||
            it.hasRoute(UpdatesRoute::class)
    } ?: true
    val showMini = player.hasMedia && miniAllowed
    // Profile, Ajustes and the pages under them are pages of their own: no tab bar there, only
    // their back arrow (Ajustes too since Jorge's note of 12-oct, evening: the bar covered options).
    val onProfile = !miniAllowed
    val reduceBarMotion = Sonora.visual.reduceMotion
    // Material (Rubén, 16-dic): Material 3 Expressive's springs.
    val barSprings = Sonora.visual.material
    val barEnter: EnterTransition = if (reduceBarMotion) EnterTransition.None else if (barSprings) fadeIn(com.rubengb.kalena.ui.theme.Expressive.effects()) + slideInVertically(com.rubengb.kalena.ui.theme.Expressive.offset()) { it / 2 } else fadeIn(KalenaMotion.enter()) + slideInVertically(KalenaMotion.enter()) { it / 2 }
    val barExit: ExitTransition = if (reduceBarMotion) ExitTransition.None else if (barSprings) fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()) + slideOutVertically(com.rubengb.kalena.ui.theme.Expressive.offset()) { it / 2 } else fadeOut(KalenaMotion.exit()) + slideOutVertically(KalenaMotion.exit()) { it / 2 }
    // The room the bar takes at the bottom of the lists (none on those pages: they reach the bottom).
    val barSpace by animateDpAsState(
        if (onProfile) 0.dp else BAR_MARGIN + BAR_HEIGHT,
        if (reduceBarMotion) snap() else if (barSprings) com.rubengb.kalena.ui.theme.Expressive.spatial() else tween(KalenaMotion.MEDIUM),
        label = "barSpace",
    )

    // Remember the tab in use before the automatic "Sin conexión" screen, to return to it.
    var tabBeforeOffline by remember { mutableStateOf<Any?>(null) }
    // Where the app opens: the first tab, or the playlists screen in car mode (read once).
    val startRoute = remember {
        if (mode == com.rubengb.kalena.data.settings.ScreenMode.CAR) CarHomeRoute
        else startRouteFor(
            NavSection.shown(container.settings.current.navSlots)
                // «Identificar canción» opens as a page over a tab, never as the first screen.
                .firstOrNull { (container.settings.current.favorites || it != NavSection.FAVORITES) && it != NavSection.IDENTIFY } ?: NavSection.HOME,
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
            // Nor Coche's «Sonando», the screen driven with (no coverage is common in a car).
            val onRadio = nav.currentDestination?.hierarchy?.any { it.hasRoute(RadioRoute::class) || it.hasRoute(CarNowPlayingRoute::class) } == true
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
    val miniSpace by animateDpAsState(if (showMini) com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT + 10.dp else 0.dp, label = "miniSpace")
    // Tablet, on Radio (Jorge's list of 8-nov): no mini-player; the «Ahora suena» card has all the
    // controls. On any other page it is there again.
    val onRadioPage = destination?.hierarchy?.any { it.hasRoute(RadioRoute::class) } == true
    // Radio has its own controls in «Ahora suena»: no mini-player there (tablet; phone too, Jorge 11-nov).
    // Only while a station plays (Jorge, 11-nov): with music from Jellyfin the mini-player stays on Radio.
    val playingRadio = com.rubengb.kalena.data.radio.Radio.isRadio(player.current?.id)
    val miniVisible = showMini && !(onRadioPage && playingRadio)

    // Tablet mode can show the player as a panel docked on the right instead of full screen.
    // Tablet: the mini-player always opens the integrated view (panel docked on the right); the
    // full player opens only from that panel and closes back into it.
    val panelMode = mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET
    // Jorge, 10-nov: on a tablet the listening stats keep the mini-player; the player never opens there.
    val onStatsPage = destination?.hierarchy?.any { it.hasRoute(StatsRoute::class) || it.hasRoute(StatsListRoute::class) } == true
    // Radio too (Jorge, 11-nov): its «Ahora suena» has the controls; the panel, if open, folds away
    // to the right as the page widens (the panel's own closing).
    val onRadio = destination?.hierarchy?.any { it.hasRoute(RadioRoute::class) } == true
    val playerBlocked = panelMode && (onStatsPage || (onRadio && playingRadio))
    LaunchedEffect(playerBlocked, playerExpanded) { if (playerBlocked && playerExpanded) playerExpanded = false }
    val expandPlayer: () -> Unit = { if (!playerBlocked) playerExpanded = true }
    val panelOpen = panelMode && playerExpanded && player.hasMedia && !playerBlocked
    LaunchedEffect(panelOpen) { if (!panelOpen) tabletFull = false }
    // Jorge, 4-nov: on a tablet the radio has no full-screen player (both styles), only the side
    // panel; a station starting while it is full screen goes back to the panel.
    val radioOn = com.rubengb.kalena.data.radio.Radio.isRadio(player.current?.id)
    val fullAllowed = !(panelMode && radioOn)
    LaunchedEffect(fullAllowed) { if (!fullAllowed) tabletFull = false }
    androidx.activity.compose.BackHandler(enabled = panelOpen) { playerExpanded = false }

    // Mini-player ⇄ full player transformation, driven by animation or by the finger. In Tablet
    // it runs between the integrated view (panel) and the full player instead.
    val morph = remember { com.rubengb.kalena.ui.player.PlayerMorph() }
    val galaxyStyle = Sonora.visual.galaxy
    val materialStyle = Sonora.visual.material
    val reduceMotionAll = Sonora.visual.reduceMotion
    // Tablet: mini-player (0) ⇄ integrated view (1), the same transformation as on the phone.
    val panelMorph = remember { androidx.compose.animation.core.Animatable(0f) }
    val morphScope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.SideEffect {
        // Material on the tablet (Rubén, 3-nov: «que sea como en móvil»): the mini-player opens the
        // side panel with the phone's own transformation, following the finger.
        morph.fromPanel = panelMode && !materialStyle
        morph.swipeOpens = !panelMode || materialStyle
        morph.sheet = !panelMode && !galaxyStyle
        morph.material = materialStyle
        morph.reduceMotion = reduceMotionAll
        morph.reform = mode != com.rubengb.kalena.data.settings.ScreenMode.CAR
        keepPanelOnNavigation.value = panelMode
    }
    morph.settle = { asked, velocity ->
        // Tablet with the radio: pulling the panel up never opens the full player.
        val expand = if (panelMode && !materialStyle) asked && fullAllowed else asked
        if (panelMode && !materialStyle) {
            if (tabletFull != expand) tabletFull = expand
        } else if (playerExpanded != expand) {
            playerExpanded = expand
        }
        morphScope.launch {
            morph.progress.animateTo(if (expand) 1f else 0f, morph.specFor(expand), velocity)
        }
    }
    val fullOpen = if (panelMode && !materialStyle) playerExpanded && tabletFull else playerExpanded
    // Material on the tablet: the side panel (0) ⇄ the whole screen (1), on the spatial spring.
    val materialFull = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(tabletFull, materialStyle) {
        materialFull.animateTo(if (tabletFull && materialStyle) 1f else 0f, androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = 0.001f))
    }
    var materialPanelRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    LaunchedEffect(fullOpen) {
        val target = if (fullOpen) 1f else 0f
        if (morph.progress.targetValue != target || !morph.progress.isRunning && morph.progress.value != target) {
            morph.progress.animateTo(target, morph.specFor(fullOpen))
        }
    }

    val downloadedIds by container.offline.downloadedIds.collectAsStateWithLifecycle()
    val playlistSongIds by container.playlistMembership.songIds.collectAsStateWithLifecycle()
    val playlistSongCounts by container.playlistMembership.songCounts.collectAsStateWithLifecycle()
    val offlineCollections by container.offline.collections.collectAsStateWithLifecycle()
    val offlineCollectionIds = remember(offlineCollections) { offlineCollections.map { it.id }.toSet() }

    val collectionMenu = androidx.compose.runtime.remember { com.rubengb.kalena.ui.components.CollectionMenuState() }
    CompositionLocalProvider(
        LocalNavigator provides navigator,
        // 3.8.10: albums, playlists and artists held open their menu (CollectionActions; the sheet
        // itself drawn where the other locals are already given).
        com.rubengb.kalena.ui.components.LocalCollectionMenu provides collectionMenu.open,
        LocalLayoutClass provides layout,
        LocalHazeState provides hazeState,
        LocalOfflineMode provides offlineMode,
        com.rubengb.kalena.ui.player.LocalPlayerMorph provides morph,
        com.rubengb.kalena.ui.material.LocalExpandPlayer provides expandPlayer,
        com.rubengb.kalena.ui.components.LocalDownloadedIds provides downloadedIds,
        com.rubengb.kalena.ui.components.LocalPlaylistSongIds provides playlistSongIds,
        com.rubengb.kalena.ui.components.LocalPlaylistSongCounts provides playlistSongCounts,
        com.rubengb.kalena.ui.components.LocalDownloadedCollections provides offlineCollectionIds,
    ) {
        com.rubengb.kalena.ui.components.CollectionMenuSheet(collectionMenu)
        Box(
            Modifier
                .fillMaxSize()
                .background(Sonora.colors.background)
                .onSizeChanged { morph.travelPx = it.height * 0.72f },
        ) {
            if (mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET && materialStyle) {
                // Style Material on the tablet, the prototype's (Jorge, 4-nov: «haz la distribución»):
                // the screens edge to edge, no windows nor gutter; at the bottom the floating bar
                // and the mini-player centred together (MaterialTabletBottom), folding as you scroll
                // down; the player opens on the right (400 wide, 16 from the edges, as `SIDE_W`)
                // and the screens make room for it (`.side-open .screen { right: 432px }`).
                val foldScope = androidx.compose.runtime.rememberCoroutineScope()
                val fold = remember { MaterialNavFold(foldScope) }
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val reduceMotion = Sonora.visual.reduceMotion
                val collapseBars = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.collapseBars
                androidx.compose.runtime.SideEffect {
                    fold.stepPx = with(dens) { 24.dp.toPx() }
                    fold.topPx = with(dens) { 24.dp.toPx() }
                    fold.reduceMotion = reduceMotion
                    fold.enabled = !offlineMode && collapseBars && !onRadioPage
                }
                LaunchedEffect(entry?.id, offlineMode, collapseBars, onRadioPage) { fold.expand() }
                val railNav = LocalCiderTrial.current.nav == CiderTabletNav.RAIL
                // With the player on the side there is no mini (brief, section 7).
                val tabletMini = miniVisible && !(panelOpen && !tabletFull)
                // How open the side is: the player on the side, not on the whole screen.
                val sideK: () -> Float = { (morph.progress.value.coerceIn(0f, 1f) * (1f - materialFull.value.coerceIn(0f, 1f))) }
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    // The light across the whole screen, under the player on the side too (Jorge,
                    // 17-nov: with the player open it stopped dead where the player began, a black
                    // band above it). The pages, narrower then, show this same one through.
                    // Jorge, 18-nov («aísla cada parte como en Galaxy»): the page and the player on the
                    // side are two cards on the dark, as Galaxy's tablet; each keeps its own light.
                    Box(Modifier.fillMaxSize().background(Sonora.colors.background))
                    val fullWidth = maxWidth
                    val room = MATERIAL_SIDE_WIDTH + MATERIAL_SIDE_GAP * 2
                    val rail = if (railNav) CIDER_RAIL_W else 0.dp
                    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                    // (Measured from the page's card: with the player on the side its bottom is already
                    // the bar's inset plus 16 up — the review of 3.2.6.)
                    val bottomPadding = PaddingValues(
                        bottom = (navInsets.calculateBottomPadding() + (if (railNav || TabletBars.sideBySide) (CIDER_BOTTOM + CIDER_MINI_H + 24f).dp else CIDER_BOTTOM_SPACE) -
                            (navInsets.calculateBottomPadding() + MATERIAL_SIDE_GAP) * sideK()).coerceAtLeast(0.dp),
                    )
                    Box(
                        Modifier
                            .padding(start = rail)
                            .fillMaxHeight()
                            .width(fullWidth - rail - room * sideK())
                            // Jorge, 13-nov (tablet, an artist with the lyrics on the side): the header's
                            // blurred photo bled past the page's edge, a grey band across the gap and
                            // under the player, as if one screen lay over the other. Nothing of the
                            // page goes out of its own width.
                            // As Galaxy's (Jorge, 18-nov): with the player on the side the page is a card of
                            // its own, below the status bar, its corners rounded, the dark round it.
                            // Its top and bottom where the player's card has them (Jorge, 18-nov: «que esté a
                            // la misma altura que el panel del reproductor»): the bars' insets plus 16.
                            .padding(top = (statusTop + MATERIAL_SIDE_GAP) * sideK(), bottom = (navInsets.calculateBottomPadding() + MATERIAL_SIDE_GAP) * sideK())
                            .consumeWindowInsets(PaddingValues(top = statusTop * sideK(), bottom = navInsets.calculateBottomPadding() * sideK()))
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp * sideK()))
                            .clipToBounds()
                            // 3.12.1 (Rubén, 22-dic: «que no se vea un corte brusco» junto al reproductor; eligió
                            // la A): the page's last 56 dp fade into the dark, as the player opens beside it.
                            .panelEdgeFade(sideK)
                            .nestedScroll(fold.connection)
                            .hazeSource(hazeState),
                    ) {
                        CompositionLocalProvider(LocalStatusScale provides { 1f - sideK() }) {
                            AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                        }
                    }
                    if (railNav) {
                        // A: the rail on the left, under the status bar; the mini floating at the
                        // bottom of the content, docking at the rail's foot when it folds.
                        CiderRail(
                            destination, navigator,
                            Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)),
                            dockRoom = (CIDER_BOTTOM + CIDER_FOLDED_COVER + 12f).dp,
                        )
                        Column(Modifier.align(Alignment.BottomStart).width(fullWidth).navigationBarsPadding().hideUnderKeyboard()) {
                            Box(Modifier.padding(start = rail).width(fullWidth - rail - room * sideK())) {
                                OfflineChip(showOfflineChip, Modifier.align(Alignment.Center).padding(bottom = 8.dp))
                            }
                            val railPx = with(dens) { rail.toPx() }
                            val fullPx = with(dens) { fullWidth.toPx() }
                            val roomPx = with(dens) { room.toPx() }
                            com.rubengb.kalena.ui.material.PlayingColours {
                            CiderRailMini(
                                fold, tabletMini, onExpandPlayer = expandPlayer,
                                contentLeft = { railPx },
                                contentWidth = { fullPx - railPx - roomPx * sideK() },
                                modifier = Modifier.fillMaxWidth(),
                                reduceMotion = reduceMotion,
                            )
                            }
                        }
                    } else {
                        // B: the phone's pill, centred in the content's room, at most 560, the mini over it.
                        Column(Modifier.align(Alignment.BottomStart).width(fullWidth - room * sideK()).navigationBarsPadding().hideUnderKeyboard()) {
                            OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                            com.rubengb.kalena.ui.material.PlayingColours {
                            CiderBottomArea(
                                fold, tabletMini, destination, navigator, onExpandPlayer = expandPlayer,
                                modifier = Modifier.fillMaxWidth(), maxWidth = 560.dp, reduceMotion = reduceMotion,
                                sideBySide = TabletBars.sideBySide, miniRoom = miniVisible,
                                miniRoomK = { 1f - sideK() },
                                widths = { with(dens) { fullWidth.toPx() to (fullWidth - room).toPx() } },
                            )
                            }
                        }
                    }
                    // Where Material's player sits open on the side (MaterialPlayerOverlay draws it).
                    Box(
                        Modifier.fillMaxHeight().width(MATERIAL_SIDE_WIDTH + MATERIAL_SIDE_GAP)
                            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                            .padding(top = MATERIAL_SIDE_GAP, bottom = MATERIAL_SIDE_GAP, end = MATERIAL_SIDE_GAP)
                            .align(Alignment.TopEnd)
                            .onGloballyPositioned { c -> materialPanelRect = androidx.compose.ui.geometry.Rect(c.positionInRoot(), androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat())) },
                    )
                }
            } else if (mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET) {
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
                val miniUnder by remember { androidx.compose.runtime.derivedStateOf { morph.progress.value < 0.55f } }
                var panelOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                val miniRadius = with(androidx.compose.ui.platform.LocalDensity.current) { (com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT / 2).toPx() }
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
                    // 3.8.5: how much wider (or narrower) the window will be once the panel stops moving, so
                    // what lays itself out by its width (Inicio's mixes) picks its end layout once, not halfway.
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.rubengb.kalena.ui.home.LocalWidthToCome provides
                            if (materialStyle) panelWidth * (morph.progress.value.coerceIn(0f, 1f) - morph.progress.targetValue.coerceIn(0f, 1f)) else 0.dp,
                    ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .width(
                                if (materialStyle) fullWidth - panelWidth * morph.progress.value.coerceIn(0f, 1f)
                                else if (tabletReform) fullWidth - panelWidth * panelMorph.value.coerceIn(0f, 1f)
                                else if (panelOpen) fullWidth - panelWidth else fullWidth,
                            )
                            // The window takes the status bar (screens inside do not add it again).
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(
                                    if (panelOpen) WindowInsetsSides.Vertical + WindowInsetsSides.Start else WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal,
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
                    }
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .width(fullWidth - panelWidth * reserved)
                            // Not the keyboard's (Jorge, 10-dic, video: it rose over the keyboard).
                            .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                            // Same distance from the window's bottom edge as before from the screen's.
                            .padding(start = TABLET_BAR_INSET, end = if (panelOpen) 8.dp else TABLET_BAR_INSET, bottom = BAR_MARGIN + TABLET_TOP_GAP)
                            .hideUnderKeyboard(),
                    ) {
                        OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                        // Tab bar (left half) and mini-player (right half). With the integrated
                        // player open, the bar moves to the centre of the free space, a little
                        // narrower, and never reaches the panel.
                        // Shorter (Jorge, 4-nov: «que no haya tanto espacio entre iconos»), and centred
                        // when nothing is playing (no mini-player beside it).
                        val idle by androidx.compose.animation.core.animateFloatAsState(
                            if (miniVisible) 0f else 1f,
                            if (reduceMotion) tween(160) else tween(PANEL_SLIDE_MS, easing = KalenaMotion.Standard),
                            label = "tabletBarCentre",
                        )
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val half = (maxWidth - 20.dp) / 2
                            val short = minOf(half, TABLET_BAR_MAX_WIDTH)
                            val compact = minOf(maxWidth * 0.7f, short)
                            val barWidth = short + (compact - short) * reserved
                            // Jorge, 4-nov (beside Material's tablet): the bar and the mini-player
                            // together in the middle, a small gap between them, instead of one at
                            // each end with the screen empty between; alone, the bar centred.
                            val miniWidth = minOf(half, TABLET_MINI_WIDTH)
                            val groupX = ((maxWidth - (barWidth + TABLET_BARS_GAP + miniWidth)) / 2).coerceAtLeast(0.dp)
                            val centred = (maxWidth - barWidth) / 2
                            val barX = groupX + (centred - groupX) * maxOf(reserved, idle)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !onProfile,
                                enter = barEnter,
                                exit = barExit,
                                modifier = Modifier.align(Alignment.BottomStart).offset(x = barX).width(barWidth),
                            ) {
                                FloatingTabBar(destination, navigator, height = TABLET_BAR_HEIGHT)
                            }
                            Box(Modifier.align(Alignment.CenterStart).offset(x = groupX + barWidth + TABLET_BARS_GAP).width(miniWidth)) {
                                androidx.compose.animation.AnimatedVisibility(
                                    // The docked panel already shows what is playing.
                                    // Material: under the player while it opens or closes (it is opaque from 55 %).
                                    visible = if (materialStyle) miniVisible && miniUnder else miniShown,
                                    enter = if (panelShown) EnterTransition.None else fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                                    exit = if (panelOpen || panelShown) ExitTransition.None else fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                                ) {
                                    MiniPlayer(onExpand = expandPlayer)
                                }
                            }
                        }
                    }
                    if (materialStyle) {
                        // Where Material's player sits open on the side (MaterialPlayerOverlay draws it):
                        // clear of the bars but not of the keyboard (with the keyboard up the panel
                        // shrank and its cover jumped: Rubén's video, 3-nov).
                        Box(
                            Modifier.fillMaxHeight().width(panelWidth)
                                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                                .padding(top = TABLET_TOP_GAP, bottom = TABLET_TOP_GAP, start = PANEL_GAP)
                                .align(Alignment.TopEnd)
                                .onGloballyPositioned { c -> materialPanelRect = androidx.compose.ui.geometry.Rect(c.positionInRoot(), androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat())) },
                        )
                    } else if (panelShown) {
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
                                onFullScreen = if (fullAllowed) { { tabletFull = true } } else null,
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
                    if (panelMoving && !materialStyle) PanelTravellingCover(morph, { panelMorph.value }, androidx.compose.ui.geometry.Offset.Zero)
                }
            } else if (mode == com.rubengb.kalena.data.settings.ScreenMode.CAR) {
                // Car (3.6.30, Jorge, 4-dic): Android Auto's layout — the side bar with Sonando,
                // Playlists, Radio and Recientes — and, except in Sonando, the mini-player below.
                com.rubengb.kalena.ui.car.CarShell(
                    navigator = navigator,
                    onNowPlaying = destination?.hierarchy?.any { it.hasRoute(CarNowPlayingRoute::class) } == true,
                    onProfile = destination?.hierarchy?.any { it.hasRoute(ProfileRoute::class) } == true,
                    tabRoute = destination?.let { d ->
                        listOf(CarNowPlayingRoute, CarHomeRoute, CarLibraryRoute, RadioRoute, CarRecentRoute).firstOrNull { r -> d.hierarchy.any { it.hasRoute(r::class) } }
                    },
                    miniVisible = miniVisible,
                    offlineChip = { OfflineChip(showOfflineChip, it) },
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                ) { padding ->
                    Box(Modifier.fillMaxSize().hazeSource(hazeState)) {
                        AppNavHost(nav, navigator, layout, padding, startRoute)
                    }
                }
            } else if (layout == LayoutClass.COMPACT && Sonora.visual.material) {
                // Style Material: the prototype's bar, mini-player and folding (MaterialBottomArea).
                val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + if (onProfile) 16.dp else CIDER_BOTTOM_SPACE)
                val foldScope = androidx.compose.runtime.rememberCoroutineScope()
                val fold = remember { MaterialNavFold(foldScope) }
                val dens = androidx.compose.ui.platform.LocalDensity.current
                val reduceMotion = Sonora.visual.reduceMotion
                val collapseBars = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.collapseBars
                androidx.compose.runtime.SideEffect {
                    // Brief of 15-nov, 2.2: the state changes only after 24 the other way.
                    fold.stepPx = with(dens) { 24.dp.toPx() }
                    fold.topPx = with(dens) { 24.dp.toPx() }
                    fold.reduceMotion = reduceMotion
                    fold.enabled = !offlineMode && collapseBars && !onRadioPage
                }
                LaunchedEffect(entry?.id, offlineMode, collapseBars, onRadioPage) { fold.expand() }
                Box(Modifier.fillMaxSize().nestedScroll(fold.connection).hazeSource(hazeState)) {
                    AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                }
                // PROPUESTA (textura 4): un degradado del fondo detrás de la barra, a todo lo ancho.
                if (BarTrial.texture == 4) Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(260.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, 0.35f to MaterialTheme.colorScheme.background.copy(alpha = 0.9f), 0.55f to MaterialTheme.colorScheme.background, 1f to MaterialTheme.colorScheme.background)),
                )
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().hideUnderKeyboard()) {
                    OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                    AnimatedVisibility(visible = !onProfile, enter = barEnter, exit = barExit) {
                        com.rubengb.kalena.ui.material.PlayingColours {
                            CiderBottomArea(fold, miniVisible, destination, navigator, onExpandPlayer = expandPlayer, modifier = Modifier.fillMaxWidth(), reduceMotion = reduceMotion)
                        }
                    }
                }
            } else if (layout == LayoutClass.COMPACT) {
                val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + barSpace + miniSpace + 16.dp)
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
                    // with «Compactar barras al desplazar» off (Jorge's list of 26-oct, point 2).
                    // Nor on Radio (Jorge, 11-nov): its card is fixed and has the controls.
                    barCollapse.enabled = !offlineMode && collapseBars && !onRadioPage
                }
                // A new screen (or going back), or the setting turned off, starts with the whole bar.
                LaunchedEffect(entry?.id, offlineMode, collapseBars, onRadioPage) { barCollapse.expand() }
                Box(Modifier.fillMaxSize().nestedScroll(barCollapse.connection).hazeSource(hazeState)) {
                    AppNavHost(nav, navigator, layout, bottomPadding, startRoute)
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        // Longer (Jorge's list of 8-nov): 8 from each side, without touching them (it was 14).
                        .padding(start = 8.dp, end = 8.dp, bottom = BAR_MARGIN)
                        .hideUnderKeyboard(),
                ) {
                    OfflineChip(showOfflineChip, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                    AnimatedVisibility(
                        visible = !onProfile,
                        enter = barEnter,
                        exit = barExit,
                    ) {
                        CollapsingTabBar(barCollapse, miniVisible, destination, navigator, onExpandPlayer = expandPlayer)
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
                                .fillMaxWidth()
                                .hideUnderKeyboard(),
                        ) {
                            MiniPlayer(onExpand = expandPlayer)
                        }
                    }
                }
            }
            // The full player grows out of the mini-player: the panel expands from the capsule,
            // the cover travels from the small round cover to the big one, and texts/controls
            // cross-fade. Closing (button, back or swipe down) runs the same path in reverse.
            if (morph.isOpen && player.hasMedia && materialStyle) {
                // Material: the prototype's own player, its opening and closing (MaterialPlayer.kt);
                // on the tablet into the side panel, and from there to the whole screen.
                // The player in the colours of what plays (the screens may keep a palette's).
                com.rubengb.kalena.ui.material.WithoutBlack {
                com.rubengb.kalena.ui.material.MaterialPlayerOverlay(
                    onCollapse = { playerExpanded = false },
                    panel = if (panelMode) { { materialPanelRect } } else null,
                    full = { materialFull.value },
                    onToggleFull = if (panelMode && fullAllowed) { { tabletFull = !tabletFull } } else null,
                )
                }
            } else if (morph.isOpen && player.hasMedia) {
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
        }
    }
}

/** Material's tablet: the bar and the mini side by side, as Galaxy's (3.2.1); the tests draw the earlier way too. */
internal object TabletBars { var sideBySide = true }

/**
 * How much of the status bar the pages have to leave room for themselves: all of it, except on the
 * tablet with the player on the side, where the page's card already starts below it (the review of
 * 3.2.6: the album and artist pages left it twice). Pages that read the raw inset multiply by this.
 */
val LocalStatusScale = androidx.compose.runtime.compositionLocalOf<() -> Float> { { 1f } }

@Composable
fun pageStatusTop(density: androidx.compose.ui.unit.Density): Float =
    WindowInsets.statusBars.getTop(density) * LocalStatusScale.current().coerceIn(0f, 1f)

/** Material's light is drawn behind the pages already, across the whole screen (the tablet). */
internal val LocalAuraBehind = androidx.compose.runtime.staticCompositionLocalOf { false }

internal val BAR_HEIGHT = 64.dp

/** Space between the content and the integrated player (Tablet). */
private val PANEL_GAP = 8.dp
/** 3.12.1: how wide the page fades out beside Material's player on the tablet. */
private val PANEL_EDGE_FADE = 56.dp

/**
 * 3.12.1 (Rubén, 22-dic: «que no se vea un corte brusco» junto al reproductor; eligió la A): the
 * page's last [PANEL_EDGE_FADE] × [open] fade into the dark. Whole for its first half (the review:
 * the rows' ⋮ and hearts, 24–40 dp from the edge, were half faded), then down to nothing.
 */
internal fun Modifier.panelEdgeFade(open: () -> Float): Modifier = this
    .graphicsLayer { compositingStrategy = if (open() > 0f) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        val w = PANEL_EDGE_FADE.toPx() * open()
        if (w > 0f) drawRect(
            androidx.compose.ui.graphics.Brush.horizontalGradient(
                0f to Color.Black, 0.5f to Color.Black, 1f to Color.Transparent, startX = size.width - w, endX = size.width,
            ),
            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
    }

/** Tablet: space between the screen edges and the tab bar / mini-player. */
private val TABLET_BAR_INSET = 20.dp
/**
 * The tablet's bars, as Material's (Jorge, 4-nov: «el tamaño como Material, pero solo el tamaño de
 * las barras»): the tab bar 560 × 72 at most and, 12 to its right, the mini-player 420 wide; what
 * is inside them stays Galaxy's.
 */
private val TABLET_BAR_MAX_WIDTH = 560.dp
// Jorge, 10-nov: a little lower, as the phone's (it was 72).
private val TABLET_BAR_HEIGHT = 64.dp
private val TABLET_MINI_WIDTH = 420.dp
private val TABLET_BARS_GAP = 12.dp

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

/** Style Material on the tablet (prototype): the side player's width, its gap to the edges, and the room left under the screens for the bottom row. */
private val MATERIAL_SIDE_WIDTH = 400.dp
private val MATERIAL_SIDE_GAP = 16.dp
private val MATERIAL_TABLET_BOTTOM_SPACE = 72.dp + 12.dp + 32.dp

/** Floating capsule tab bar; the selected tab sits on a tinted glass "bubble". */
@Composable
private fun FloatingTabBar(destination: androidx.navigation.NavDestination?, navigator: AppNavigator, height: androidx.compose.ui.unit.Dp = BAR_HEIGHT) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .then(if (Sonora.visual.material) Modifier.materialGlass(RoundedCornerShape(50)) else Modifier.liquidGlass(RoundedCornerShape(50), elevation = 18.dp))
            // A taller bar (the tablet's, as Material's) keeps its tabs as they are: the room goes around them.
            .padding(horizontal = 6.dp, vertical = 6.dp + (height - BAR_HEIGHT).coerceAtLeast(0.dp) / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabBarItems(destination, navigator)
    }
}

/**
 * The tabs of the floating bar (shared by Tablet and by Móvil's collapsing bar). With two pages
 * (point 3), the icons slide sideways with the finger and Profile stays where it is (no dots since
 * the review of 2.57.0: Jorge did not like them). The page with the screen you are on comes by
 * itself, and the very first time the bar nudges a little so it is seen that it slides.
 */
@Composable
internal fun androidx.compose.foundation.layout.RowScope.TabBarItems(destination: androidx.navigation.NavDestination?, navigator: AppNavigator) {
    val bar = rememberBarPages()
    val pages = bar.pages
    fun selected(item: TopLevel) = destination?.hierarchy?.any { item.matches(it) } == true
    // Galaxy (Jorge, 8-dic, «Floating Pill»): one bubble that slides from tab to tab, drawn first
    // so it stays under the icons. Material's bar has its own (CiderTabs).
    val bubble = remember { TabBubble() }
    if (!Sonora.visual.material) SlidingBubble(bubble, (pages.flatten() + bar.profile).firstOrNull(::selected)?.label)
    if (pages.size <= 1) {
        pages.firstOrNull().orEmpty().forEach { TabItem(it, selected(it), navigator, Modifier.weight(1f), bubble) }
    } else {
        // Every page as wide as the widest: the icons keep their size and place on both.
        val slots = pages.maxOf { it.size }
        val pager = androidx.compose.foundation.pager.rememberPagerState { pages.size }
        val here = pages.indexOfFirst { page -> page.any(::selected) }
        LaunchedEffect(here) {
            if (here >= 0 && here != pager.currentPage) pager.animateScrollToPage(here)
        }
        BarPagesHint(pager)
        Box(Modifier.weight(slots.toFloat()).fillMaxHeight().clip(RoundedCornerShape(50))) {
            androidx.compose.foundation.pager.HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
            ) { p ->
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    // A page with fewer tabs spreads them over the whole width, the same room between
                    // each of them and at both ends (Jorge's review of 2.57.0: Radio and Identificar
                    // looked pushed to the left, with a big hole before Profile).
                    val gap = (slots - pages[p].size).toFloat() / (pages[p].size + 1)
                    pages[p].forEach {
                        if (gap > 0f) Spacer(Modifier.weight(gap))
                        TabItem(it, selected(it), navigator, Modifier.weight(1f), bubble)
                    }
                    if (gap > 0f) Spacer(Modifier.weight(gap))
                }
            }
        }
    }
    TabItem(bar.profile, selected(bar.profile), navigator, Modifier.weight(1f), bubble)
}

@Composable
private fun TabItem(item: TopLevel, selected: Boolean, navigator: AppNavigator, modifier: Modifier, bubble: TabBubble) {
    if (Sonora.visual.material) {
        MaterialTabItem(item, selected, navigator, modifier)
        return
    }
    val colors = Sonora.colors
    val tint by animateColorAsState(if (selected) colors.accent else colors.textSecondary, label = "tabTint")
    // Where it is, for the sliding bubble (as seen: a tab on the other page of the bar is not).
    androidx.compose.runtime.DisposableEffect(item.label) { onDispose { bubble.rects.remove(item.label) } }
    Column(
        modifier
            .fillMaxHeight()
            .onGloballyPositioned { bubble.rects[item.label] = it.boundsInRoot() }
            .clip(RoundedCornerShape(50))
            .selectable(selected = selected, role = Role.Tab, onClick = { item.openPage?.invoke(navigator) ?: navigator.openTab(item.route) })
            .semantics { contentDescription = item.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // The photo as big as the mini-player's cover (48), ring included (Jorge, 4-nov).
        TabIcon(item, selected, tint, avatar = 48.dp)
    }
}

/**
 * The first time the bar has two pages, it slides a little towards the second and back, once,
 * so it is seen that there is more (Radio, Identificar). Remembered on the phone.
 */
@Composable
private fun BarPagesHint(pager: androidx.compose.foundation.pager.PagerState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val reduceMotion = Sonora.visual.reduceMotion
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("kalena_hints", android.content.Context.MODE_PRIVATE)
        if (prefs.getBoolean(HINT_BAR_PAGES, false)) return@LaunchedEffect
        kotlinx.coroutines.delay(1_200)
        if (pager.currentPage != 0 || pager.isScrollInProgress) return@LaunchedEffect
        prefs.edit().putBoolean(HINT_BAR_PAGES, true).apply()
        if (reduceMotion) return@LaunchedEffect
        val peek = pager.layoutInfo.viewportSize.width * 0.22f
        pager.animateScrollBy(peek, androidx.compose.animation.core.tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        kotlinx.coroutines.delay(160)
        pager.animateScrollToPage(0, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 300f))
    }
}

private const val HINT_BAR_PAGES = "bar_pages"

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
    // Material 3 Expressive (Rubén, 16-dic): what moves (the new page sliding in, the tab growing
    // from 94 %) goes on Google's spatial spring; the fades keep their times, so two pages are
    // never read over each other; going back keeps its curve (it follows the finger).
    // Material (prototype): tabs — the old one out in 90 ms, the new from 94 % in 260 (90 later, standard
    // curve); pages (`openPage`) — in from 30 % fading in (420, emphasized-decelerate) while the one under
    // goes 12 % left fading out (300, emphasized-accelerate); back the other way (380 / 220).
    val mat = Sonora.visual.material
    val emDec = androidx.compose.animation.core.CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val emAcc = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val std = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val mTabIn: EnterTransition = fadeIn(tween(260, delayMillis = 90, easing = std)) + androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.94f)
    val mTabOut: ExitTransition = fadeOut(tween(90, easing = androidx.compose.animation.core.LinearEasing))
    // The prototype's 30 % and 12 % were of a phone (about 120 and 48 dp); on a tablet they were of
    // 1280: the page came 384 dp from the side, both pages read over each other for most of the way
    // (audit of 13-nov, Ajustes › Letras). The phone's distances, at most.
    val pushInMax = with(androidx.compose.ui.platform.LocalDensity.current) { 120.dp.roundToPx() }
    val pushOutMax = with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.roundToPx() }
    // And the two pages never read over each other: the old one fades in the first 90 ms, the new
    // one after it, as Material 3's shared axis (and the player's title, 3.1.15). Measured on
    // Ajustes › Letras, 13-nov: from the 3rd to the 6th frame both were legible at once.
    val mPushIn: EnterTransition = slideInHorizontally(com.rubengb.kalena.ui.theme.Expressive.offset()) { minOf(it * 3 / 10, pushInMax) } + fadeIn(tween(330, delayMillis = 90, easing = emDec))
    val mPushOut: ExitTransition = slideOutHorizontally(com.rubengb.kalena.ui.theme.Expressive.offset()) { -minOf(it * 12 / 100, pushOutMax) } + fadeOut(tween(90, easing = androidx.compose.animation.core.LinearEasing))
    // Going back (button, arrow or the back gesture, which plays it following the finger: Rubén,
    // 3-nov, «que la pantalla se vaya desvaneciendo con alguna animación que tenga sentido, no que
    // se quede estática»): the page shrinks to 90 % and moves a little to the right as it fades,
    // over the one under it, which comes forward from 96 % and a dimmer start. One length (320 ms)
    // and the same smooth curve for both, so dragged halfway both are halfway.
    val backCurve = androidx.compose.animation.core.FastOutSlowInEasing
    val mPopIn: EnterTransition = fadeIn(tween(320, easing = backCurve), initialAlpha = 0.5f) + androidx.compose.animation.scaleIn(tween(320, easing = backCurve), initialScale = 0.96f)
    // (Faded in its first 200 ms, not over the whole 320: both pages were legible over each other
    // from the 6th to the 12th frame; audit of 13-nov. The shrinking and the drift stay as they were.)
    val mPopOut: ExitTransition = fadeOut(tween(200, easing = backCurve)) + androidx.compose.animation.scaleOut(tween(320, easing = backCurve), targetScale = 0.9f) +
        slideOutHorizontally(tween(320, easing = backCurve)) { it / 12 }
    // Back between two pages over the new Material's light (Perfil › Inicio, Buscar › Inicio…): they
    // have no background of their own, so the one leaving can't hide the one coming back: the same
    // motion, but the one leaving fades in its first 90 ms and the other after it, as the tabs
    // (final review, 17-nov: both were legible at once).
    val mLitPopIn: EnterTransition = fadeIn(tween(230, delayMillis = 90, easing = backCurve)) + androidx.compose.animation.scaleIn(tween(320, easing = backCurve), initialScale = 0.96f)
    val mLitPopOut: ExitTransition = fadeOut(tween(90, easing = androidx.compose.animation.core.LinearEasing)) + androidx.compose.animation.scaleOut(tween(320, easing = backCurve), targetScale = 0.9f) +
        slideOutHorizontally(tween(320, easing = backCurve)) { it / 12 }
    // Back with the arrow or the button (not the gesture, which follows the finger): Rubén, 17-dic,
    // «se puede cambiar a Material y quedará mejor?». What moves goes on Material 3 Expressive's
    // spatial spring; the fades keep their times (never two pages legible at once).
    val mPopInSpring: EnterTransition = fadeIn(tween(320, easing = backCurve), initialAlpha = 0.5f) + androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.96f)
    val mPopOutSpring: ExitTransition = fadeOut(tween(200, easing = backCurve)) + androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.spatial(), targetScale = 0.9f) +
        slideOutHorizontally(com.rubengb.kalena.ui.theme.Expressive.offset()) { it / 12 }
    val mLitPopInSpring: EnterTransition = fadeIn(tween(230, delayMillis = 90, easing = backCurve)) + androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.96f)
    val mLitPopOutSpring: ExitTransition = fadeOut(tween(90, easing = androidx.compose.animation.core.LinearEasing)) + androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.spatial(), targetScale = 0.9f) +
        slideOutHorizontally(com.rubengb.kalena.ui.theme.Expressive.offset()) { it / 12 }
    fun lit(dest: androidx.navigation.NavDestination) = mat && (dest.hasRoute(HomeRoute::class) || dest.hasRoute(SearchRoute::class) ||
        dest.hasRoute(LibraryRoute::class) || dest.hasRoute(ProfileRoute::class) || dest.hasRoute(RadioRoute::class) ||
        dest.hasRoute(SongsRoute::class) || dest.hasRoute(AlbumsRoute::class) || dest.hasRoute(ArtistsRoute::class) || dest.hasRoute(PlaylistsRoute::class))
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
        dest.hasRoute(AlbumRoute::class) || dest.hasRoute(ArtistRoute::class) || dest.hasRoute(PlaylistRoute::class) || dest.hasRoute(ExploreRoute::class)

    // Inmersivo (not Galaxy, not Coche, not with «Reducir movimiento»): album, artist and playlist
    // pages open out of the card tapped and go back into it (CardTransform, 26-oct).
    val settingsNow = LocalAppContainer.current.settings.current
    val largeScreen = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    val cardsOpen = !reduceMotion && !Sonora.visual.galaxy &&
        settingsNow.effectiveScreenMode(largeScreen) != com.rubengb.kalena.data.settings.ScreenMode.CAR
    val cardTransform = remember { CardTransform() }.takeIf { cardsOpen }
    // Material (prototype): the page opens over the screen behind without dimming it.
    val materialCards = Sonora.visual.material
    val cardUnderOut: ExitTransition = if (materialCards) fadeOut(tween(CARD_OPEN_MS), targetAlpha = 1f) else fadeOut(tween(CARD_OPEN_MS, easing = KalenaMotion.Standard), targetAlpha = CARD_UNDER_ALPHA)
    val cardUnderIn: EnterTransition = if (materialCards) EnterTransition.None else fadeIn(tween(CARD_CLOSE_MS, easing = KalenaMotion.Standard), initialAlpha = CARD_UNDER_ALPHA)
    fun fromCard(initial: androidx.navigation.NavBackStackEntry, target: androidx.navigation.NavBackStackEntry) =
        cardTransform?.opensFromCard(initial, target) == true
    fun intoCard(leaving: androidx.navigation.NavBackStackEntry, back: androidx.navigation.NavBackStackEntry) =
        cardTransform?.backIntoCard(leaving, back) == true

    // Galaxy (Jorge, 9-dic, «Blur Dissolve», measured in his video at 30 fps): the page left
    // blurs and fades in ~250 ms while the new one comes in from a blur in ~300 ms, starting
    // 150 ms later (both blurred midway). The blur is drawn by each page ([dissolveBlur]); here,
    // the fades. Galaxy has no covers opening into pages (cardsOpen), so it is every change.
    val dissolve = Sonora.visual.galaxy && !reduceMotion &&
        settingsNow.effectiveScreenMode(largeScreen) != com.rubengb.kalena.data.settings.ScreenMode.CAR
    // Jorge, 10-dic (video of the tablet): both pages fading at once let the black through (the
    // screen went to half its brightness in the middle). Now only the page on top fades: going
    // forward the new one (on top) appears over the old, which stays whole and blurs; going back
    // the old one (on top) fades off the new, which is whole from the start.
    val dissolveIn: EnterTransition = fadeIn(tween(DISSOLVE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    // Whole for as long as the new one takes (a «fade» to full opacity: nothing changes but it stays).
    val dissolveHold: ExitTransition = fadeOut(tween(DISSOLVE_MS), targetAlpha = 1f)
    val dissolveUnder: EnterTransition = EnterTransition.None
    val dissolveOut: ExitTransition = fadeOut(tween(DISSOLVE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    fun gIn(e: EnterTransition) = if (dissolve) dissolveIn else e
    fun gOut(e: ExitTransition) = if (dissolve) dissolveHold else e
    fun gPopIn(e: EnterTransition) = if (dissolve) dissolveUnder else e
    fun gPopOut(e: ExitTransition) = if (dissolve) dissolveOut else e
    fun popEnterOf(spring: Boolean): androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> EnterTransition = {
        val mPopIn = if (spring) mPopInSpring else mPopIn
        val mLitPopIn = if (spring) mLitPopInSpring else mLitPopIn
        when {
            reduceMotion -> simpleIn
            lit(initialState.destination) && lit(targetState.destination) -> mLitPopIn
            // Material: going back from a tab (Biblioteca, Radio…) as from any page, one way for all
            // (Rubén, 11-nov, 01:07: «no me gusta varias animaciones para lo mismo»).
            tab(initialState.destination) -> if (mat) mPopIn else gPopIn(tabIn)
            detail(initialState.destination) && intoCard(initialState, targetState) -> cardUnderIn
            detail(initialState.destination) -> if (mat) mPopIn else gPopIn(underIn)
            else -> if (mat) mPopIn else gPopIn(popIn)
        }
    }
    fun popExitOf(spring: Boolean): androidx.compose.animation.AnimatedContentTransitionScope<androidx.navigation.NavBackStackEntry>.() -> ExitTransition = {
        val mPopOut = if (spring) mPopOutSpring else mPopOut
        val mLitPopOut = if (spring) mLitPopOutSpring else mLitPopOut
        when {
            reduceMotion -> simpleOut
            lit(initialState.destination) && lit(targetState.destination) -> mLitPopOut
            tab(initialState.destination) -> if (mat) mPopOut else gPopOut(tabOut)
            // Back into its card: the page draws its own closing (CardPage).
            detail(initialState.destination) && intoCard(initialState, targetState) -> ExitTransition.None
            detail(initialState.destination) -> if (mat) mPopOut else gPopOut(detailOut)
            else -> if (mat) mPopOut else gPopOut(popOut)
        }
    }
    val popEnter = popEnterOf(spring = false)
    val popExit = popExitOf(spring = false)
    val startSettings = LocalAppContainer.current.settings.current
    CompositionLocalProvider(LocalArtSpots provides cardTransform) {
    // The new Material's light behind the tabs (see [screen]'s lit): the colours of what plays, still.
    Box(Modifier.fillMaxSize()) {
    if (Sonora.visual.material && !LocalAuraBehind.current) Box(Modifier.fillMaxSize().background(Sonora.colors.background)) { com.rubengb.kalena.ui.material.MaterialAura() }
    NavHost(
        navController = nav,
        modifier = Modifier.cardTaps(cardTransform),
        // The first configured tab is where the app opens (read once per session).
        startDestination = start,
        enterTransition = {
            when {
                reduceMotion -> simpleIn
                tab(targetState.destination) -> if (mat) mTabIn else gIn(tabIn)
                // Out of a card: the page draws its own opening (CardPage).
                detail(targetState.destination) && fromCard(initialState, targetState) -> EnterTransition.None
                detail(targetState.destination) -> if (mat) mTabIn else gIn(detailIn)
                else -> if (mat) mPushIn else gIn(pushIn)
            }
        },
        exitTransition = {
            when {
                reduceMotion -> simpleOut
                tab(targetState.destination) -> if (mat) mTabOut else gOut(tabOut)
                // Under a page opening out of a card: it only dims a little, without moving.
                detail(targetState.destination) && fromCard(initialState, targetState) -> cardUnderOut
                detail(targetState.destination) -> if (mat) cardUnderOut else gOut(underOut)
                else -> if (mat) mPushOut else gOut(pushOut)
            }
        },
        popEnterTransition = popEnterOf(spring = true),
        popExitTransition = popExitOf(spring = true),
        // The back gesture plays the same pops, following the finger (Jorge, 4-nov, tablet: with
        // the defaults the page shrank to a window, stayed frozen and then vanished at once).
        predictivePopEnterTransition = { _ -> popEnter() },
        predictivePopExitTransition = { _ -> popExit() },
    ) {
        screen<HomeRoute>(lit = true) { MaterialGutter { HomeScreen(contentPadding = padding) } }
        screen<SearchRoute>(lit = true) { if (Sonora.visual.material) MaterialTab { com.rubengb.kalena.ui.material.MaterialSearchScreen(padding) } else SearchScreen(padding) }
        screen<LibraryRoute>(lit = true) { entry ->
            // Full screen in every mode; opening an item navigates to its own screen.
            // Material (prototype): Playlists first, then Artistas, Álbumes and Canciones; it opens on Playlists.
            // Material: the prototype's own Biblioteca (a search handed over still uses the list of songs).
            // (A search handed over too, since 3.3.0: Material's own, on Canciones, searching for it.)
            if (Sonora.visual.material) MaterialTab { com.rubengb.kalena.ui.material.MaterialLibraryScreen(padding, navigator, search = entry.toRoute<LibraryRoute>().search?.takeIf { it.isNotBlank() }) }
            else LibraryScreen(padding, entry.toRoute<LibraryRoute>().search, onOpen = navigator::open)
        }
        screen<ProfileRoute>(lit = true) {
            if (Sonora.visual.material) MaterialTab(gutter = false) { com.rubengb.kalena.ui.material.MaterialProfileScreen(padding) }
            else ProfileScreen(padding)
        }
        screen<IdentifyRoute> { com.rubengb.kalena.ui.identify.IdentifyScreen(padding) }
        screen<SettingsRoute> { val r = it.toRoute<SettingsRoute>(); SettingsScreen(padding, r.category, r.focus) }
        screen<EqualizerRoute> { EqualizerScreen(padding) }
        screen<UpdatesRoute> { if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialUpdatesScreen(padding) else com.rubengb.kalena.ui.update.UpdatesScreen(padding) }
        // «Estadísticas de escucha» (3.1.0): the same pages, each style dressed its own way.
        screen<StatsRoute> {
            val r = it.toRoute<StatsRoute>()
            com.rubengb.kalena.ui.stats.StatsSummaryScreen(statsLook(), r.kind, r.start, padding)
        }
        screen<StatsListRoute> {
            val r = it.toRoute<StatsListRoute>()
            com.rubengb.kalena.ui.stats.StatsListScreen(statsLook(), r.section, r.kind, r.start, padding)
        }
        detailScreen<AlbumRoute>(nav, cardTransform) {
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialAlbumScreen(it.toRoute<AlbumRoute>().id, padding)
            else AlbumScreen(it.toRoute<AlbumRoute>().id, padding)
        }
        detailScreen<ArtistRoute>(nav, cardTransform) {
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialArtistScreen(it.toRoute<ArtistRoute>().id, padding)
            else ArtistScreen(it.toRoute<ArtistRoute>().id, padding)
        }
        detailScreen<PlaylistRoute>(nav, cardTransform) {
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialPlaylistScreen(it.toRoute<PlaylistRoute>().id, padding)
            else PlaylistScreen(it.toRoute<PlaylistRoute>().id, padding)
        }
        // Buscar's genres and decades (22-dic): out of their card, as an album (CardTransform).
        detailScreen<ExploreRoute>(nav, cardTransform) {
            val r = it.toRoute<ExploreRoute>()
            com.rubengb.kalena.ui.material.ExploreScreen(r.kind, r.id, r.title, padding)
        }
        screen<SongRoute> { if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialSongScreen(it.toRoute<SongRoute>().id, padding) else SongScreen(it.toRoute<SongRoute>().id, padding) }
        screen<SongsRoute>(lit = true) { if (Sonora.visual.material) MaterialTab { com.rubengb.kalena.ui.material.MaterialLibraryScreen(padding, navigator, only = LibraryTab.SONGS) } else LibrarySection(padding, navigator, "Canciones", listOf(LibraryTab.SONGS)) }
        screen<AlbumsRoute>(lit = true) { if (Sonora.visual.material) MaterialTab { com.rubengb.kalena.ui.material.MaterialLibraryScreen(padding, navigator, only = LibraryTab.ALBUMS) } else LibrarySection(padding, navigator, "Álbumes", listOf(LibraryTab.ALBUMS)) }
        screen<ArtistsRoute>(lit = true) { if (Sonora.visual.material) MaterialTab { com.rubengb.kalena.ui.material.MaterialLibraryScreen(padding, navigator, only = LibraryTab.ARTISTS) } else LibrarySection(padding, navigator, "Artistas", listOf(LibraryTab.ARTISTS)) }
        screen<PlaylistsRoute>(lit = true) { if (Sonora.visual.material) MaterialTab { com.rubengb.kalena.ui.material.MaterialLibraryScreen(padding, navigator, only = LibraryTab.PLAYLISTS) } else LibrarySection(padding, navigator, "Playlists", listOf(LibraryTab.PLAYLISTS)) }
        // Favoritos (the section): songs, albums and artists, as Galaxy's (3.3.0); Material's
        // «Favoritas» playlist card opens the songs' page on its own route.
        // Galaxy (3.3.0, review): its own page, the favourite songs (not Material's in Galaxy).
        screen<FavoriteSongsRoute> {
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialFavoritesScreen(padding)
            else LibrarySection(padding, navigator, "Favoritas", listOf(LibraryTab.SONGS), lockFavorites = true)
        }
        screen<FavoritesRoute> {
            if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialLibraryScreen(padding, navigator, favorites = true)
            else LibrarySection(padding, navigator, "Favoritos", listOf(LibraryTab.SONGS, LibraryTab.ALBUMS, LibraryTab.ARTISTS), lockFavorites = true)
        }
        screen<OfflineRoute> { if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialOfflineScreen(padding) else com.rubengb.kalena.ui.offline.OfflineScreen(padding) }
        // Material has its own Radio, apart from Galaxy's (Rubén, 2-nov).
        // Galaxy has Material's Radio screen too (Jorge, 3-nov, with Rubén's OK).
        // Coche has its own Radio in two columns (Jorge, 8-dic).
        screen<RadioRoute>(lit = true) { if (inCarMode()) com.rubengb.kalena.ui.car.CarRadioScreen(padding) else if (Sonora.visual.material || Sonora.visual.galaxy) MaterialTab { com.rubengb.kalena.ui.material.MaterialRadioScreen(padding) } else com.rubengb.kalena.ui.radio.RadioScreen(padding) }
        screen<CarHomeRoute> { com.rubengb.kalena.ui.car.CarHomeScreen(padding) }
        screen<CarNowPlayingRoute> { com.rubengb.kalena.ui.car.CarNowPlayingScreen(padding) }
        screen<CarRecentRoute> { com.rubengb.kalena.ui.car.CarRecentScreen(padding) }
        screen<CarLibraryRoute> { com.rubengb.kalena.ui.car.CarLibraryScreen(padding) }
    }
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

/** Inmersivo's player card: corners while it is not all the way up (nothing behind it darkens: Rubén, 26-oct). */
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
        else (com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT / 2).toPx()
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
        if (sheet && !morph.reform) {
            // Coche, as before: the screen behind darkens a little as the card comes up.
            Box(
                Modifier.fillMaxSize().drawBehind {
                    drawRect(Color.Black, alpha = SHEET_SCRIM * morph.progress.value.coerceIn(0f, 1f))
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
    androidx.compose.runtime.DisposableEffect(morph) {
        morph.travellerShown = true
        onDispose { morph.travellerShown = false }
    }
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
                // Round (mini) or the panel cover's corners (Tablet) → the shape of the big cover.
                // The box is drawn at the big cover's size and scaled, so radii are in that scale.
                val startRadius = if (morph.fromPanel) morph.panelArtCornerPx * end.rect.width / start.width.coerceAtLeast(1f) else end.rect.width / 2f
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

/**
 * A destination drawn on an opaque background, so transitions never mix two screens.
 * [lit]: a tab of the new Material (Rubén, 16-nov, «con más color»), with no background of its own:
 * the light behind the whole NavHost ([AppNavHost]) shows through it. One light for every tab, so
 * going from one to another it stays still (the review of 16-nov: one light in each page went out
 * and on again with the tabs' fade). Its transitions still never mix two pages: the tabs' one goes
 * out before the next comes in, and the pages pushed over a tab are opaque.
 */
private inline fun <reified T : Any> androidx.navigation.NavGraphBuilder.screen(
    lit: Boolean = false,
    noinline content: @Composable (androidx.navigation.NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        CompositionLocalProvider(LocalEntryId provides entry.id) {
            Box(Modifier.fillMaxSize().dissolveBlur(this@composable).then(if (lit && Sonora.visual.material) Modifier else Modifier.background(Sonora.colors.background))) { content(entry) }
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
                Box(Modifier.fillMaxSize().dissolveBlur(this@composable).background(Sonora.colors.background)) { content(entry) }
            }
        }
    }
}

/**
 * How «Estadísticas de escucha» is drawn: Material's for now. Galaxy's (Rubén, 10-nov: «que lo
 * haga Leo») plugs in here with its own [com.rubengb.kalena.ui.stats.StatsLook].
 */
@Composable
private fun statsLook(): com.rubengb.kalena.ui.stats.StatsLook =
    if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialStatsLook else com.rubengb.kalena.ui.stats.GalaxyStatsLook


/**
 * A tab of the new Material (Rubén, 16-nov): its page over the light behind the NavHost (its
 * [screen] is `lit`), with [MaterialGutter] on the tablet.
 */
@Composable
private fun MaterialTab(gutter: Boolean = true, content: @Composable () -> Unit) {
    if (gutter) MaterialGutter(content) else content()
}

/**
 * Material on the tablet: the tab pages' sides at 24 dp, as Material 3 asks of large screens, not
 * the phone's 16 (Rubén, 13-nov, 10:07: «pon los márgenes si crees que va a estar mejor»). Their
 * parts keep their own 16 and get 8 more here, all alike. Nothing on the phone, nor in Galaxy.
 */
@Composable
private fun MaterialGutter(content: @Composable () -> Unit) {
    val side = if (Sonora.visual.material && LocalLayoutClass.current != LayoutClass.COMPACT) 8.dp else 0.dp
    Box(Modifier.fillMaxSize().padding(horizontal = side)) { content() }
}

/** Whether the app is in Coche now (followed live: the mode can change while a screen is open). */
@Composable
private fun inCarMode(): Boolean {
    val s by LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    return s.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
        com.rubengb.kalena.data.settings.ScreenMode.CAR
}

/** Where each of Galaxy's tabs is on screen (seen part only), for [SlidingBubble]. */
@androidx.compose.runtime.Stable
internal class TabBubble {
    val rects = androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>()
    var origin by androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
}

/**
 * Galaxy's chosen-tab bubble as the «Floating Pill» of Jorge's video (8-dic): it slides to the tab
 * chosen instead of one fading out and another fading in. A moment with no tab chosen (between two
 * screens) keeps it where it is; it only fades if none stays chosen. Its colour as before.
 */
@Composable
private fun SlidingBubble(b: TabBubble, key: String?) {
    val colors = Sonora.colors
    val color = colors.accent.copy(alpha = if (colors.isDark) 0.22f else 0.16f)
    val reduce = Sonora.visual.reduceMotion
    // The way from the tab left (as it was, next to the bubble) to the one chosen: 0 → 1. The
    // tab's place is read live while drawing, so the bubble never lags when the whole bar moves
    // (the tablet's panel, the phone's bar folding, the pages sliding): only the change of tab glides.
    val way = remember { androidx.compose.animation.core.Animatable(1f) }
    val seen = remember { androidx.compose.animation.core.Animatable(0f) }
    var from by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var shownKey by remember { mutableStateOf<String?>(null) }
    fun live(k: String?): androidx.compose.ui.geometry.Rect? =
        k?.let { b.rects[it] }?.takeIf { it.width > 1f && it.height > 1f }?.translate(-b.origin)
    val known = live(key) != null
    LaunchedEffect(key, known) {
        if (!known) {
            // A moment with no tab chosen (between two screens) keeps it where it is.
            kotlinx.coroutines.delay(BUBBLE_HOLD_MS)
            seen.animateTo(0f, androidx.compose.animation.core.tween(150))
            shownKey = null
            return@LaunchedEffect
        }
        if (key == shownKey) return@LaunchedEffect
        val start = if (seen.value > 0f && !reduce) live(shownKey) ?: from else null
        shownKey = key
        if (start == null) {
            way.snapTo(1f)
            seen.animateTo(1f, androidx.compose.animation.core.tween(if (reduce) 0 else 150))
        } else {
            from = start
            way.snapTo(0f)
            launch { seen.animateTo(1f, androidx.compose.animation.core.tween(150)) }
            way.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f))
        }
    }
    Box(
        Modifier
            .size(0.dp)
            .onGloballyPositioned { b.origin = it.positionInRoot() }
            .drawBehind {
                val a = seen.value
                if (a <= 0f) return@drawBehind
                val to = live(shownKey) ?: return@drawBehind
                val f = from
                val p = way.value
                val r = if (f == null || p >= 1f) to else androidx.compose.ui.geometry.Rect(
                    f.left + (to.left - f.left) * p, f.top + (to.top - f.top) * p,
                    f.right + (to.right - f.right) * p, f.bottom + (to.bottom - f.bottom) * p,
                )
                val h = r.height
                drawRoundRect(
                    color.copy(alpha = color.alpha * a),
                    topLeft = r.topLeft,
                    size = r.size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
                )
            },
    )
}

/**
 * The bar and the mini-player step aside while the keyboard is open (Jorge, 10-dic, tablet video:
 * searching in Biblioteca, they rose over the keyboard and covered the covers). Faded out and not
 * touchable; back when the keyboard goes.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Modifier.hideUnderKeyboard(): Modifier {
    val ime = WindowInsets.isImeVisible
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (ime) 0f else 1f, if (Sonora.visual.material) (if (ime) com.rubengb.kalena.ui.theme.Expressive.fastEffects() else com.rubengb.kalena.ui.theme.Expressive.effects()) else tween(if (ime) 90 else 200), label = "underKeyboard",
    )
    // Once faded, not placed at all: nothing of it takes a touch (its whole box, not only the pill).
    return this
        .graphicsLayer { alpha = shown }
        .layout { measurable, constraints ->
            val p = measurable.measure(constraints)
            layout(p.width, p.height) { if (!(ime && shown < 0.01f)) p.place(0, 0) }
        }
}

/** How long the bubble waits, with no tab chosen, before it fades (a screen change takes less). */
private const val BUBBLE_HOLD_MS = 300L

/**
 * Galaxy's «Blur Dissolve» (Jorge, 9-dic): the page blurs while it goes and sharpens while it comes,
 * with the same timing as the fade of the transitions ([DISSOLVE_MS]). Nothing in the
 * other styles or with «Reducir movimiento».
 */
@Composable
private fun Modifier.dissolveBlur(scope: androidx.compose.animation.AnimatedVisibilityScope): Modifier {
    if (!Sonora.visual.galaxy || Sonora.visual.reduceMotion) return this
    // Not in Coche (it keeps its own transitions; the review of 9-dic).
    val large = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    if (LocalAppContainer.current.settings.current.effectiveScreenMode(large) ==
        com.rubengb.kalena.data.settings.ScreenMode.CAR) return this
    val blur = scope.transition.animateFloat(
        transitionSpec = {
            tween(DISSOLVE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)
        },
        label = "dissolveBlur",
    ) { if (it == androidx.compose.animation.EnterExitState.Visible) 0f else 1f }
    // Read while drawing, not while composing: the page is not rebuilt in every frame.
    return this.blurLayer { blur.value * DISSOLVE_BLUR.toPx() }
}

/** A blur of [radiusPx] px (0: none) applied in the draw phase; nothing below Android 12. */
internal fun Modifier.blurLayer(radiusPx: androidx.compose.ui.unit.Density.() -> Float): Modifier =
    this.graphicsLayer {
        val r = radiusPx()
        if (r > 0.5f) {
            renderEffect = androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp)
            clip = true
        } else {
            renderEffect = null
        }
    }

private const val DISSOLVE_MS = 300
private val DISSOLVE_BLUR = 18.dp
