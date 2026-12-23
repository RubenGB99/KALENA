package com.rubengb.kalena.ui.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import com.rubengb.kalena.ui.library.LibraryTarget

/** [Navigator] backed by the Compose NavController; every action also collapses the full player. */
class AppNavigator(
    private val nav: NavHostController,
    private val setPlayerExpanded: (Boolean) -> Unit,
) : Navigator {

    private fun go(route: Any) {
        setPlayerExpanded(false)
        // 3.8.16 (Rubén's video of 21-dic, tablet: an album opened from «Más de…» of another album
        // had no animation, the page black a moment and the new one popping in): «single top» took
        // the page on top for the new album (the same kind of page), with no page opening, nothing to
        // show while it loaded, and back skipped the first album. Another album, artist, playlist or
        // song now opens over it, out of its card; the same one again (a double tap) still once.
        val top = nav.currentBackStackEntry
        val another = top != null && top.destination.hasRoute(route::class) && when (route) {
            is AlbumRoute -> top.toRoute<AlbumRoute>() != route
            is ArtistRoute -> top.toRoute<ArtistRoute>() != route
            is PlaylistRoute -> top.toRoute<PlaylistRoute>() != route
            is SongRoute -> top.toRoute<SongRoute>() != route
            is ExploreRoute -> top.toRoute<ExploreRoute>() != route
            else -> false
        }
        nav.navigate(route) { launchSingleTop = !another }
    }

    fun openTab(route: Any, collapsePlayer: Boolean = true) {
        if (collapsePlayer) setPlayerExpanded(false)
        // Pages opened over a tab (Identificar, Perfil, Ajustes…) are never kept among the tab's
        // screens: kept, they came back when returning to that tab, and «Biblioteca» opened
        // «Identificar» (Jorge's note of 12-oct, evening).
        dropPages()
        // Tapping the tab you are already in takes you back to its first screen.
        val tab = currentTabEntry()
        val plainTab = route !is LibraryRoute || route.search == null
        if (plainTab && tab != null && tab.destination.hasRoute(route::class)) {
            if (nav.currentBackStackEntry?.id != tab.id) nav.popBackStack(tab.destination.id, inclusive = false)
            return
        }
        val start = nav.graph.findStartDestination()
        nav.navigate(route) {
            popUpTo(start.id) { saveState = true }
            launchSingleTop = true
            // Other tabs come back as they were left; the first tab (usually Inicio) always
            // shows its own main screen.
            restoreState = !start.hasRoute(route::class)
        }
        // A tab saved by an older Kalena with a page on top: that page goes, the tab shows.
        dropPages()
    }

    fun open(target: LibraryTarget) = when (target) {
        is LibraryTarget.Album -> openAlbum(target.id)
        is LibraryTarget.Artist -> openArtist(target.id)
        is LibraryTarget.Playlist -> openPlaylist(target.id)
    }

    override fun openAlbum(id: String) = go(AlbumRoute(id))
    override fun openArtist(id: String) = go(ArtistRoute(id))
    override fun openPlaylist(id: String) = go(PlaylistRoute(id))
    /** Your favourite songs, as a page (style Material's «Favoritas» playlist). */
    fun openFavorites() = go(FavoritesRoute)
    fun openFavoriteSongs() = go(FavoriteSongsRoute)
    override fun openSong(id: String) = go(SongRoute(id))
    /** A genre or decade of Buscar (22-dic). */
    fun openExplore(kind: String, id: String, title: String) = go(ExploreRoute(kind, id, title))
    fun openExploreSongs(kind: String, id: String, title: String) = go(ExploreSongsRoute(kind, id, title))
    override fun openSettings(category: String?) {
        if (category == null) {
            go(SettingsRoute())
        } else {
            // Not single-top: a category is pushed on top of the list of categories (same
            // destination with other arguments), so "back" returns to the list.
            val top = nav.currentBackStackEntry
            if (top?.destination?.hasRoute(SettingsRoute::class) == true && top.toRoute<SettingsRoute>().category == category) return
            setPlayerExpanded(false)
            nav.navigate(SettingsRoute(category))
        }
    }
    override fun openSetting(category: String, title: String) {
        // On top of «Ajustes» with its search, so «back» returns to the results. A second touch
        // while it opens does not put it twice.
        val top = nav.currentBackStackEntry
        if (top?.destination?.hasRoute(SettingsRoute::class) == true && top.toRoute<SettingsRoute>().let { it.category == category && it.focus == title }) return
        setPlayerExpanded(false)
        nav.navigate(SettingsRoute(category, focus = title))
    }
    override fun openEqualizer() = go(EqualizerRoute)
    override fun openUpdates() = go(UpdatesRoute)

    // Not single-top: an earlier period, or a list, goes on top of the page it was opened from
    // (the same destination with other arguments), so «back» returns to it. Twice the same
    // (a double tap) opens it once.
    override fun openStats(kind: String, start: String?) {
        val route = StatsRoute(kind, start)
        val top = nav.currentBackStackEntry
        if (start == null) { go(route); return }
        if (top?.destination?.hasRoute(StatsRoute::class) == true && top.toRoute<StatsRoute>() == route) return
        setPlayerExpanded(false)
        nav.navigate(route)
    }

    override fun openStatsList(section: String, kind: String, start: String) {
        val route = StatsListRoute(section, kind, start)
        val top = nav.currentBackStackEntry
        if (top?.destination?.hasRoute(StatsListRoute::class) == true && top.toRoute<StatsListRoute>() == route) return
        setPlayerExpanded(false)
        nav.navigate(route)
    }

    /**
     * "Identificar canción" opens as a page over the current screen; back returns exactly there.
     * Already open further down (an album opened from it): back to it, never a second one.
     */
    fun openIdentify() = openPage(IdentifyRoute, IdentifyRoute::class)

    /** Profile opens as a page over the current screen; its back arrow returns exactly there. */
    fun openProfile() = openPage(ProfileRoute, ProfileRoute::class)

    private fun openPage(route: Any, kind: kotlin.reflect.KClass<*>) {
        if (nav.currentDestination?.hasRoute(kind) == true) return
        val open = nav.currentBackStack.value.lastOrNull { it.destination.hasRoute(kind) }
        if (open != null) {
            setPlayerExpanded(false)
            nav.popBackStack(open.destination.id, inclusive = false)
            return
        }
        go(route)
    }

    /** Takes off the pages (Identificar, Perfil, Ajustes, Actualizaciones, Ecualizador) open over the current tab. */
    private fun dropPages() {
        repeat(MAX_PAGES) {
            val stack = nav.currentBackStack.value
            val tabIndex = stack.indexOfLast { isTopLevelDestination(it.destination) }
            if (tabIndex < 0) return
            val page = stack.drop(tabIndex + 1).firstOrNull { isPage(it.destination) } ?: return
            if (!nav.popBackStack(page.destination.id, inclusive = true)) return
        }
    }
    override fun openPlayer() = setPlayerExpanded(true)
    override fun openLibrary(search: String?) = openTab(LibraryRoute(search))
    override fun openOffline() = go(OfflineRoute)
    override fun openRadio() = go(RadioRoute)

    override fun back() {
        nav.popBackStack()
    }

    /** The back stack, to know which page is on top and whether there is one under it. */
    internal val backStack get() = nav.currentBackStack

    /** The entry of the tab the current screen belongs to (e.g. Home under an album opened from it). */
    private fun currentTabEntry(): androidx.navigation.NavBackStackEntry? =
        nav.currentBackStack.value.lastOrNull { isTopLevelDestination(it.destination) }

    /** Route of the tab in use, to come back to it later. */
    fun currentTabRoute(): Any? {
        val d = currentTabEntry()?.destination ?: return null
        return when {
            d.hasRoute(HomeRoute::class) -> HomeRoute
            d.hasRoute(SearchRoute::class) -> SearchRoute
            d.hasRoute(LibraryRoute::class) -> LibraryRoute()
            d.hasRoute(ProfileRoute::class) -> ProfileRoute
            d.hasRoute(SongsRoute::class) -> SongsRoute
            d.hasRoute(AlbumsRoute::class) -> AlbumsRoute
            d.hasRoute(ArtistsRoute::class) -> ArtistsRoute
            d.hasRoute(PlaylistsRoute::class) -> PlaylistsRoute
            d.hasRoute(FavoritesRoute::class) -> FavoritesRoute
            d.hasRoute(RadioRoute::class) -> RadioRoute
            d.hasRoute(CarHomeRoute::class) -> CarHomeRoute
            d.hasRoute(CarNowPlayingRoute::class) -> CarNowPlayingRoute
            d.hasRoute(CarRecentRoute::class) -> CarRecentRoute
            d.hasRoute(CarLibraryRoute::class) -> CarLibraryRoute
            else -> null
        }
    }
}

/** Pages that open over a tab instead of being one. */
internal fun isPage(dest: androidx.navigation.NavDestination): Boolean = dest.hierarchy.any {
    it.hasRoute(IdentifyRoute::class) || it.hasRoute(ProfileRoute::class) || it.hasRoute(SettingsRoute::class) ||
        it.hasRoute(UpdatesRoute::class) || it.hasRoute(EqualizerRoute::class) ||
        it.hasRoute(StatsRoute::class) || it.hasRoute(StatsListRoute::class)
}

private const val MAX_PAGES = 8

/** Destinations that can be tabs: switching between them fades through instead of sliding. */
internal fun isTopLevelDestination(dest: androidx.navigation.NavDestination): Boolean = dest.hierarchy.any {
    it.hasRoute(HomeRoute::class) || it.hasRoute(SearchRoute::class) || it.hasRoute(LibraryRoute::class) ||
        it.hasRoute(SongsRoute::class) || it.hasRoute(AlbumsRoute::class) ||
        it.hasRoute(ArtistsRoute::class) || it.hasRoute(PlaylistsRoute::class) ||
        it.hasRoute(FavoritesRoute::class) || it.hasRoute(OfflineRoute::class) || it.hasRoute(CarHomeRoute::class) ||
        it.hasRoute(RadioRoute::class) || it.hasRoute(CarNowPlayingRoute::class) || it.hasRoute(CarRecentRoute::class) ||
        it.hasRoute(CarLibraryRoute::class)
}
