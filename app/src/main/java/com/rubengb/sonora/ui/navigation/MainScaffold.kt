package com.rubengb.sonora.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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

private data class TopLevel(val route: Any, val label: String, val icon: ImageVector, val matches: (androidx.navigation.NavDestination) -> Boolean)

private val topLevels = listOf(
    TopLevel(HomeRoute, "Inicio", Icons.Rounded.Home) { it.hasRoute(HomeRoute::class) },
    TopLevel(SearchRoute, "Buscar", Icons.Rounded.Search) { it.hasRoute(SearchRoute::class) },
    TopLevel(LibraryRoute(), "Biblioteca", Icons.Rounded.LibraryMusic) { it.hasRoute(LibraryRoute::class) },
    TopLevel(ProfileRoute, "Perfil", Icons.Rounded.Person) { it.hasRoute(ProfileRoute::class) },
)

/**
 * Adaptive shell: bottom navigation on phones, navigation rail on tablets / landscape, a
 * persistent mini-player and the full-screen player overlay.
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

    val navInsets = WindowInsets.navigationBars.asPaddingValues()
    val miniHeight = if (player.hasMedia) 78.dp else 0.dp

    CompositionLocalProvider(LocalNavigator provides navigator, LocalLayoutClass provides layout) {
        Box(Modifier.fillMaxSize().background(Sonora.colors.background)) {
            if (layout == LayoutClass.COMPACT) {
                val bottomPadding = PaddingValues(bottom = miniHeight + 80.dp + navInsets.calculateBottomPadding())
                AppNavHost(nav, navigator, layout, bottomPadding)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                    if (player.hasMedia) MiniPlayer(onExpand = { playerExpanded = true })
                    BottomBar(nav, navigator)
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    SideRail(nav, navigator)
                    VerticalDivider(color = Sonora.colors.divider)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val bottomPadding = PaddingValues(bottom = miniHeight + navInsets.calculateBottomPadding() + 8.dp)
                        AppNavHost(nav, navigator, layout, bottomPadding)
                        if (player.hasMedia) {
                            MiniPlayer(
                                onExpand = { playerExpanded = true },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .widthIn(max = 720.dp)
                                    .fillMaxWidth(),
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = playerExpanded && player.hasMedia,
                enter = slideInVertically(tween(380)) { it } + fadeIn(tween(250)),
                exit = slideOutVertically(tween(320)) { it } + fadeOut(tween(250)),
            ) {
                FullPlayer(onCollapse = { playerExpanded = false })
            }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, navigator: AppNavigator) {
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    NavigationBar(containerColor = Sonora.colors.background.copy(alpha = 0.94f), tonalElevation = 0.dp) {
        topLevels.forEach { item ->
            val selected = destination?.hierarchy?.any { item.matches(it) } == true
            NavigationBarItem(
                selected = selected,
                onClick = { navigator.openTab(item.route) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(item.label) },
                colors = NavigationBarItemDefaults.colors(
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
private fun SideRail(nav: NavHostController, navigator: AppNavigator) {
    val entry by nav.currentBackStackEntryAsState()
    val destination = entry?.destination
    NavigationRail(
        containerColor = Sonora.colors.background,
        header = {
            Text(
                "Sonora",
                style = MaterialTheme.typography.titleLarge,
                color = Sonora.colors.accent,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        },
    ) {
        Spacer(Modifier.height(8.dp))
        topLevels.forEach { item ->
            val selected = destination?.hierarchy?.any { item.matches(it) } == true
            NavigationRailItem(
                selected = selected,
                onClick = { navigator.openTab(item.route) },
                icon = { Icon(item.icon, contentDescription = null) },
                label = { Text(item.label) },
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
    val reduceMotion = Sonora.visual.reduceMotion
    val enter: EnterTransition = if (reduceMotion) fadeIn(tween(150)) else fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 10 }
    val exit: ExitTransition = fadeOut(tween(160))
    val popEnter: EnterTransition = fadeIn(tween(220))
    val popExit: ExitTransition = if (reduceMotion) fadeOut(tween(150)) else fadeOut(tween(180)) + slideOutHorizontally(tween(240)) { it / 10 }

    NavHost(
        navController = nav,
        startDestination = HomeRoute,
        enterTransition = { enter },
        exitTransition = { exit },
        popEnterTransition = { popEnter },
        popExitTransition = { popExit },
    ) {
        composable<HomeRoute> { HomeScreen(onOpenProfile = { navigator.openTab(ProfileRoute) }, contentPadding = padding) }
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
        composable<SettingsRoute> { SettingsScreen(padding) }
        composable<EqualizerRoute> { EqualizerScreen(padding) }
        composable<AlbumRoute> { AlbumScreen(it.toRoute<AlbumRoute>().id, padding) }
        composable<ArtistRoute> { ArtistScreen(it.toRoute<ArtistRoute>().id, padding) }
        composable<PlaylistRoute> { PlaylistScreen(it.toRoute<PlaylistRoute>().id, padding) }
        composable<GenreRoute> {
            val r = it.toRoute<GenreRoute>()
            GenreScreen(r.id, r.name, padding)
        }
        composable<SongRoute> { SongScreen(it.toRoute<SongRoute>().id, padding) }
    }
}

/**
 * Tablet library: list on the left, the selected album/artist/playlist/genre on the right,
 * without navigating away from the list.
 */
@Composable
private fun LibraryTwoPane(search: String?, padding: PaddingValues) {
    var selectedKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selected: LibraryTarget? = selectedKey?.let { decodeTarget(it) }
    Row(Modifier.fillMaxSize()) {
        LibraryScreen(
            contentPadding = padding,
            initialSearch = search,
            onOpen = { selectedKey = encodeTarget(it) },
            modifier = Modifier.weight(0.45f),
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
