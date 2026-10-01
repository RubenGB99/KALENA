package com.rubengb.sonora.ui.navigation

import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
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
    override fun openSettings() = go(SettingsRoute)
    override fun openEqualizer() = go(EqualizerRoute)
    override fun openPlayer() = setPlayerExpanded(true)
    override fun openLibrary(search: String?) = openTab(LibraryRoute(search))
    override fun openOffline() = go(OfflineRoute)

    override fun back() {
        nav.popBackStack()
    }
}
