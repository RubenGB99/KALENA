package com.rubengb.sonora.ui.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import com.rubengb.sonora.ui.library.LibraryTarget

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
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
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
    override fun openPlayer() = setPlayerExpanded(true)
    override fun openLibrary(search: String?) = openTab(LibraryRoute(search))
    override fun openOffline() = go(OfflineRoute)

    override fun back() {
        nav.popBackStack()
    }
}
