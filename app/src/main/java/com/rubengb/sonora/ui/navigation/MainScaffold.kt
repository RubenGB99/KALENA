package com.rubengb.sonora.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.graphics.TransformOrigin
import com.rubengb.sonora.ui.theme.KalenaMotion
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
import com.rubengb.sonora.ui.theme.LocalHazeState
import com.rubengb.sonora.ui.theme.liquidGlass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.rubengb.sonora.ui.album.AlbumScreen
import com.rubengb.sonora.ui.artist.ArtistScreen
import com.rubengb.sonora.ui.genre.GenreScreen
import com.rubengb.sonora.ui.home.HomeScreen
import com.rubengb.sonora.ui.library.LibraryScreen
import com.rubengb.sonora.ui.library.LibraryTarget
import com.rubengb.sonora.ui.library.LibraryTab
import com.rubengb.sonora.data.settings.NavSection
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.CloudOff
import kotlinx.coroutines.flow.first
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import com.rubengb.sonora.ui.player.FullPlayer
import com.rubengb.sonora.ui.player.MiniPlayer
import com.rubengb.sonora.ui.playlist.PlaylistScreen
import com.rubengb.sonora.ui.profile.ProfileScreen
import com.rubengb.sonora.ui.search.SearchScreen
import com.rubengb.sonora.ui.settings.EqualizerScreen
import com.rubengb.sonora.ui.settings.SettingsScreen
import com.rubengb.sonora.ui.song.SongScreen
import com.rubengb.sonora.ui.theme.Sonora
import kotlinx.coroutines.flow.StateFlow

private data class TopLevel(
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
private fun TabIcon(item: TopLevel, selected: Boolean, tint: Color) {
    if (item.isProfile) {
        val colors = Sonora.colors
        val ring by animateColorAsState(if (selected) colors.accent else colors.textSecondary.copy(alpha = 0.35f), label = "avatarRing")
        val ringWidth by animateDpAsState(if (selected) 2.dp else 1.dp, label = "avatarRingWidth")
        Box(
            Modifier
                .size(34.dp)
                .border(ringWidth, ring, CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            com.rubengb.sonora.ui.profile.UserAvatar(size = 28.dp, decorative = true)
        }
    } else {
        Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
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
private fun rememberTopLevels(): List<TopLevel> {
    val settings by LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    val offline = LocalOfflineMode.current
    return remember(settings.navSlots, offline) {
        if (offline) listOf(OfflineTab, ProfileTab) else NavSection.sanitize(settings.navSlots).map(::tabFor) + ProfileTab
    }
}

/**
 * Offline mode follows the connection state Kalena already maintains (EndpointManager): it
 * turns on only after Jellyfin has been unreachable (or the phone without network) for a few
 * seconds in a row, so a short hiccup or a Wi-Fi ⇄ mobile handover never triggers it, and it
 * turns off as soon as a server endpoint is connected again.
 */
@Composable
private fun rememberOfflineMode(): Boolean {
    val endpoints = LocalAppContainer.current.endpoints
    val connection by endpoints.state.collectAsStateWithLifecycle()
    var offline by rememberSaveable { mutableStateOf(false) }
    val connected = connection is com.rubengb.sonora.data.network.ConnectionState.Connected
    LaunchedEffect(connected) {
        if (connected) {
            offline = false
        } else {
            kotlinx.coroutines.delay(OFFLINE_GRACE_MS)
            endpoints.state.first {
                it is com.rubengb.sonora.data.network.ConnectionState.Offline ||
                    it is com.rubengb.sonora.data.network.ConnectionState.Unreachable
            }
            offline = true
        }
    }
    return offline
}

private const val OFFLINE_GRACE_MS = 6_000L

/** True after Jellyfin has been unreachable for a couple of seconds (for the discreet chip). */
@Composable
private fun rememberConnectionLost(): Boolean {
    val endpoints = LocalAppContainer.current.endpoints
    val connection by endpoints.state.collectAsStateWithLifecycle()
    var lost by remember { mutableStateOf(false) }
    val down = connection is com.rubengb.sonora.data.network.ConnectionState.Offline ||
        connection is com.rubengb.sonora.data.network.ConnectionState.Unreachable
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
                .liquidGlass(com.rubengb.sonora.ui.theme.KalenaShapes.pill, elevation = 8.dp)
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
fun MainScaffold(layout: LayoutClass, openPlayerRequests: StateFlow<Int>) {
    val container = LocalAppContainer.current
    val nav = rememberNavController()
    var playerExpanded by rememberSaveable { mutableStateOf(false) }
    val navigator = remember(nav) { AppNavigator(nav) { playerExpanded = it } }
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

    val offlineMode = rememberOfflineMode()
    val showOfflineChip = rememberConnectionLost() &&
        destination?.hierarchy?.none { it.hasRoute(OfflineRoute::class) } != false
    // Enter / leave the contextual "Sin conexión" screen automatically (without closing the player).
    LaunchedEffect(offlineMode) {
        runCatching {
            val onOffline = nav.currentDestination?.hierarchy?.any { it.hasRoute(OfflineRoute::class) } == true
            if (offlineMode && !onOffline) {
                navigator.openTab(OfflineRoute, collapsePlayer = false)
            } else if (!offlineMode && onOffline) {
                navigator.openTab(startRouteFor(NavSection.sanitize(container.settings.current.navSlots).first()), collapsePlayer = false)
            }
        }
    }

    val navInsets = WindowInsets.navigationBars.asPaddingValues()
    val hazeState = remember { HazeState() }
    val miniSpace by animateDpAsState(if (showMini) com.rubengb.sonora.ui.player.MINI_PLAYER_HEIGHT + 10.dp else 0.dp, label = "miniSpace")
    // The mini-player hands over to the full player (and comes back when it closes).
    val miniVisible = showMini && !playerExpanded

    val downloadedIds by container.offline.downloadedIds.collectAsStateWithLifecycle()
    val offlineCollections by container.offline.collections.collectAsStateWithLifecycle()
    val offlineCollectionIds = remember(offlineCollections) { offlineCollections.map { it.id }.toSet() }

    CompositionLocalProvider(
        LocalNavigator provides navigator,
        LocalLayoutClass provides layout,
        LocalHazeState provides hazeState,
        LocalOfflineMode provides offlineMode,
        com.rubengb.sonora.ui.components.LocalDownloadedIds provides downloadedIds,
        com.rubengb.sonora.ui.components.LocalDownloadedCollections provides offlineCollectionIds,
    ) {
        Box(Modifier.fillMaxSize().background(Sonora.colors.background)) {
            if (layout == LayoutClass.COMPACT) {
                val bottomPadding = PaddingValues(bottom = navInsets.calculateBottomPadding() + BAR_MARGIN + BAR_HEIGHT + miniSpace + 16.dp)
                Box(Modifier.fillMaxSize().haze(hazeState)) {
                    AppNavHost(nav, navigator, layout, bottomPadding)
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
                        visible = miniVisible,
                        enter = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                        exit = fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                    ) {
                        MiniPlayer(onExpand = { playerExpanded = true }, modifier = Modifier.padding(bottom = 10.dp))
                    }
                    FloatingTabBar(destination, navigator)
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    SideRail(nav, navigator)
                    VerticalDivider(color = Sonora.colors.divider)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val bottomPadding = PaddingValues(bottom = miniSpace + navInsets.calculateBottomPadding() + 16.dp)
                        Box(Modifier.fillMaxSize().haze(hazeState)) {
                            AppNavHost(nav, navigator, layout, bottomPadding)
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
            // The full player grows out of the mini-player position (bottom) and settles softly;
            // closing reverses it, continuing from wherever a swipe-down left it.
            AnimatedVisibility(
                visible = playerExpanded && player.hasMedia,
                enter = slideInVertically(KalenaMotion.enter(KalenaMotion.LONG)) { it / 3 } +
                    scaleIn(KalenaMotion.enter(KalenaMotion.LONG), initialScale = 0.9f, transformOrigin = TransformOrigin(0.5f, 1f)) +
                    fadeIn(KalenaMotion.enter(KalenaMotion.SHORT)),
                exit = slideOutVertically(KalenaMotion.exit(KalenaMotion.MEDIUM)) { it / 2 } +
                    scaleOut(KalenaMotion.exit(KalenaMotion.MEDIUM), targetScale = 0.92f, transformOrigin = TransformOrigin(0.5f, 1f)) +
                    fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)),
            ) {
                FullPlayer(onCollapse = { playerExpanded = false })
            }
        }
    }
}

private val BAR_HEIGHT = 64.dp
private val BAR_MARGIN = 10.dp

/** Floating capsule tab bar; the selected tab sits on a tinted glass "bubble". */
@Composable
private fun FloatingTabBar(destination: androidx.navigation.NavDestination?, navigator: AppNavigator) {
    val colors = Sonora.colors
    val topLevels = rememberTopLevels()
    Row(
        Modifier
            .fillMaxWidth()
            .height(BAR_HEIGHT)
            .liquidGlass(RoundedCornerShape(50), elevation = 18.dp)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
                    .selectable(selected = selected, role = Role.Tab, onClick = { navigator.openTab(item.route) })
                    .semantics { contentDescription = item.label },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                TabIcon(item, selected, tint)
            }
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
            com.rubengb.sonora.ui.components.ThemedKalenaLogo(size = 40.dp, modifier = Modifier.padding(vertical = 16.dp))
        },
    ) {
        Spacer(Modifier.height(8.dp))
        topLevels.forEach { item ->
            val selected = destination?.hierarchy?.any { item.matches(it) } == true
            NavigationRailItem(
                selected = selected,
                onClick = { navigator.openTab(item.route) },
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
private fun AppNavHost(nav: NavHostController, navigator: AppNavigator, layout: LayoutClass, padding: PaddingValues) {
    // Screen transitions: tabs fade through with a slight zoom; pushed screens slide in a
    // little from the side over a parallax of the previous one. Quick and soft, never showy.
    val reduceMotion = Sonora.visual.reduceMotion
    fun tab(dest: androidx.navigation.NavDestination) = isTopLevelDestination(dest)
    val fadeThroughIn: EnterTransition = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 60)) + scaleIn(KalenaMotion.enter(), initialScale = 0.97f)
    val fadeThroughOut: ExitTransition = fadeOut(KalenaMotion.exit(120))
    val pushIn: EnterTransition = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 40)) + slideInHorizontally(KalenaMotion.enter(KalenaMotion.LONG)) { it / 8 }
    val pushOut: ExitTransition = fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)) + slideOutHorizontally(KalenaMotion.exit(KalenaMotion.MEDIUM)) { -it / 16 }
    val popIn: EnterTransition = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 40)) + slideInHorizontally(KalenaMotion.enter(KalenaMotion.LONG)) { -it / 16 }
    val popOut: ExitTransition = fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)) + slideOutHorizontally(KalenaMotion.exit(KalenaMotion.MEDIUM)) { it / 8 }
    val simpleIn: EnterTransition = fadeIn(tween(150))
    val simpleOut: ExitTransition = fadeOut(tween(150))

    val startSettings = LocalAppContainer.current.settings.current
    NavHost(
        navController = nav,
        // The first configured tab is where the app opens (read once per session).
        startDestination = remember { startRouteFor(NavSection.sanitize(startSettings.navSlots).first()) },
        enterTransition = { if (reduceMotion) simpleIn else if (tab(targetState.destination)) fadeThroughIn else pushIn },
        exitTransition = { if (reduceMotion) simpleOut else if (tab(targetState.destination)) fadeThroughOut else pushOut },
        popEnterTransition = { if (reduceMotion) simpleIn else if (tab(initialState.destination)) fadeThroughIn else popIn },
        popExitTransition = { if (reduceMotion) simpleOut else if (tab(initialState.destination)) fadeThroughOut else popOut },
    ) {
        composable<HomeRoute> { HomeScreen(contentPadding = padding) }
        composable<SearchRoute> { SearchScreen(padding) }
        composable<LibraryRoute> { entry ->
            val route = entry.toRoute<LibraryRoute>()
            if (layout == LayoutClass.EXPANDED) {
                LibraryTwoPane(route.search, padding)
            } else {
                LibraryScreen(padding, route.search, onOpen = navigator::open)
            }
        }
        composable<ProfileRoute> { ProfileScreen(padding) }
        composable<SettingsRoute> { SettingsScreen(padding, it.toRoute<SettingsRoute>().category) }
        composable<EqualizerRoute> { EqualizerScreen(padding) }
        composable<AlbumRoute> { AlbumScreen(it.toRoute<AlbumRoute>().id, padding) }
        composable<ArtistRoute> { ArtistScreen(it.toRoute<ArtistRoute>().id, padding) }
        composable<PlaylistRoute> { PlaylistScreen(it.toRoute<PlaylistRoute>().id, padding) }
        composable<GenreRoute> {
            val r = it.toRoute<GenreRoute>()
            GenreScreen(r.id, r.name, padding)
        }
        composable<SongRoute> { SongScreen(it.toRoute<SongRoute>().id, padding) }
        composable<SongsRoute> { LibrarySection(layout, padding, navigator, "Canciones", listOf(LibraryTab.SONGS)) }
        composable<AlbumsRoute> { LibrarySection(layout, padding, navigator, "Álbumes", listOf(LibraryTab.ALBUMS)) }
        composable<ArtistsRoute> { LibrarySection(layout, padding, navigator, "Artistas", listOf(LibraryTab.ARTISTS)) }
        composable<GenresRoute> { LibrarySection(layout, padding, navigator, "Géneros", listOf(LibraryTab.GENRES)) }
        composable<PlaylistsRoute> { LibrarySection(layout, padding, navigator, "Playlists", listOf(LibraryTab.PLAYLISTS)) }
        composable<FavoritesRoute> {
            LibrarySection(layout, padding, navigator, "Favoritos", listOf(LibraryTab.SONGS, LibraryTab.ALBUMS, LibraryTab.ARTISTS), lockFavorites = true)
        }
        composable<OfflineRoute> { com.rubengb.sonora.ui.offline.OfflineScreen(padding) }
    }
}

/** A library section pinned to the tab bar (two panes on large tablets, like the library). */
@Composable
private fun LibrarySection(
    layout: LayoutClass,
    padding: PaddingValues,
    navigator: AppNavigator,
    title: String,
    tabs: List<LibraryTab>,
    lockFavorites: Boolean = false,
) {
    if (layout == LayoutClass.EXPANDED) {
        LibraryTwoPane(null, padding, title, tabs, lockFavorites)
    } else {
        LibraryScreen(padding, null, onOpen = navigator::open, title = title, tabs = tabs, lockFavorites = lockFavorites)
    }
}

/**
 * Tablet library: list on the left, the selected album/artist/playlist/genre on the right,
 * without navigating away from the list.
 */
@Composable
private fun LibraryTwoPane(
    search: String?,
    padding: PaddingValues,
    title: String = "Biblioteca",
    tabs: List<LibraryTab> = LibraryTab.entries,
    lockFavorites: Boolean = false,
) {
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selected: LibraryTarget? = selectedKey?.let { decodeTarget(it) }
    Row(Modifier.fillMaxSize()) {
        LibraryScreen(
            contentPadding = padding,
            initialSearch = search,
            onOpen = { selectedKey = encodeTarget(it) },
            modifier = Modifier.weight(0.45f),
            title = title,
            tabs = tabs,
            lockFavorites = lockFavorites,
        )
        VerticalDivider(color = Sonora.colors.divider)
        Box(Modifier.weight(0.55f).fillMaxHeight()) {
            when (selected) {
                null -> com.rubengb.sonora.ui.components.EmptyState(
                    "Elige algo de tu biblioteca",
                    "El álbum, artista, playlist o género que elijas se mostrará aquí.",
                )
                is LibraryTarget.Album -> AlbumScreen(selected.id, padding, showBack = false)
                is LibraryTarget.Artist -> ArtistScreen(selected.id, padding, showBack = false)
                is LibraryTarget.Playlist -> PlaylistScreen(selected.id, padding, showBack = false)
                is LibraryTarget.Genre -> GenreScreen(selected.id, selected.name, padding, showBack = false)
            }
        }
    }
}

private fun encodeTarget(t: LibraryTarget): String = when (t) {
    is LibraryTarget.Album -> "album|${t.id}"
    is LibraryTarget.Artist -> "artist|${t.id}"
    is LibraryTarget.Playlist -> "playlist|${t.id}"
    is LibraryTarget.Genre -> "genre|${t.id}|${t.name}"
}

private fun decodeTarget(s: String): LibraryTarget? {
    val p = s.split('|')
    return when (p.firstOrNull()) {
        "album" -> LibraryTarget.Album(p[1])
        "artist" -> LibraryTarget.Artist(p[1])
        "playlist" -> LibraryTarget.Playlist(p[1])
        "genre" -> LibraryTarget.Genre(p[1], p.drop(2).joinToString("|"))
        else -> null
    }
}

/** Destinations that can be tabs: switching between them fades through instead of sliding. */
private fun isTopLevelDestination(dest: androidx.navigation.NavDestination): Boolean = dest.hierarchy.any {
    it.hasRoute(HomeRoute::class) || it.hasRoute(SearchRoute::class) || it.hasRoute(LibraryRoute::class) ||
        it.hasRoute(ProfileRoute::class) || it.hasRoute(SongsRoute::class) || it.hasRoute(AlbumsRoute::class) ||
        it.hasRoute(ArtistsRoute::class) || it.hasRoute(GenresRoute::class) || it.hasRoute(PlaylistsRoute::class) ||
        it.hasRoute(FavoritesRoute::class) || it.hasRoute(OfflineRoute::class)
}
