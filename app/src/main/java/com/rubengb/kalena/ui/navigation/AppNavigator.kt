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
        nav.navigate(route) { launchSingleTop = true }
    }

    fun openTab(route: Any, collapsePlayer: Boolean = true) {
        if (collapsePlayer) setPlayerExpanded(false)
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
    }

    fun open(target: LibraryTarget) = when (target) {
        is LibraryTarget.Album -> openAlbum(target.id)
        is LibraryTarget.Artist -> openArtist(target.id)
        is LibraryTarget.Playlist -> openPlaylist(target.id)
        is LibraryTarget.Genre -> openGenre(target.id, target.name)
    }

    override fun openAlbum(id: String) = go(AlbumRoute(id))
    override fun openArtist(id: String) = go(ArtistRoute(id))
    override fun openPlaylist(id: String) = go(PlaylistRoute(id))
    override fun openGenre(id: String, name: String) = go(GenreRoute(id, name))
    override fun openSong(id: String) = go(SongRoute(id))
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
    override fun openEqualizer() = go(EqualizerRoute)
    override fun openUpdates() = go(UpdatesRoute)

    /** "Identificar canción" opens as a page over the current screen; back returns exactly there. */
    fun openIdentify() {
        if (nav.currentDestination?.hasRoute(IdentifyRoute::class) == true) return
        go(IdentifyRoute)
    }

    /** Profile opens as a page over the current screen; its back arrow returns exactly there. */
    fun openProfile() {
        if (nav.currentDestination?.hasRoute(ProfileRoute::class) == true) return
        go(ProfileRoute)
    }
    override fun openPlayer() = setPlayerExpanded(true)
    override fun openLibrary(search: String?) = openTab(LibraryRoute(search))
    override fun openOffline() = go(OfflineRoute)

    override fun back() {
        nav.popBackStack()
    }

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
            d.hasRoute(GenresRoute::class) -> GenresRoute
            d.hasRoute(PlaylistsRoute::class) -> PlaylistsRoute
            d.hasRoute(FavoritesRoute::class) -> FavoritesRoute
            d.hasRoute(CarHomeRoute::class) -> CarHomeRoute
            else -> null
        }
    }
}

/** Destinations that can be tabs: switching between them fades through instead of sliding. */
internal fun isTopLevelDestination(dest: androidx.navigation.NavDestination): Boolean = dest.hierarchy.any {
    it.hasRoute(HomeRoute::class) || it.hasRoute(SearchRoute::class) || it.hasRoute(LibraryRoute::class) ||
        it.hasRoute(SongsRoute::class) || it.hasRoute(AlbumsRoute::class) ||
        it.hasRoute(ArtistsRoute::class) || it.hasRoute(GenresRoute::class) || it.hasRoute(PlaylistsRoute::class) ||
        it.hasRoute(FavoritesRoute::class) || it.hasRoute(OfflineRoute::class) || it.hasRoute(CarHomeRoute::class)
}
