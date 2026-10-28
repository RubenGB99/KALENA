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
        // An album, artist, playlist or song is a page of its own, also over one of the same kind
        // (Rubén's video of 27-oct: a similar artist reused the artist's page, without coming in,
        // scrolled to its bottom, and «back» skipped it). Only the very same page is not opened twice.
        if (route is AlbumRoute || route is ArtistRoute || route is PlaylistRoute || route is SongRoute) {
            if (!isShowing(route)) nav.navigate(route)
            return
        }
        nav.navigate(route) { launchSingleTop = true }
    }

    /** Whether [route] (an album, artist, playlist or song) is the page on top already. */
    private fun isShowing(route: Any): Boolean {
        val entry = nav.currentBackStackEntry ?: return false
        if (!entry.destination.hasRoute(route::class)) return false
        return runCatching {
            when (route) {
                is AlbumRoute -> entry.toRoute<AlbumRoute>() == route
                is ArtistRoute -> entry.toRoute<ArtistRoute>() == route
                is PlaylistRoute -> entry.toRoute<PlaylistRoute>() == route
                is SongRoute -> entry.toRoute<SongRoute>() == route
                else -> false
            }
        }.getOrDefault(false)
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

    /** Inmersivo's Biblioteca: a section of its list, pushed over it. */
    fun openShelf(shelf: com.rubengb.kalena.ui.library.LibraryShelf) =
        if (shelf == com.rubengb.kalena.ui.library.LibraryShelf.DOWNLOADS) go(DownloadsRoute) else go(LibrarySectionRoute(shelf.name))

    /** Inmersivo's Buscar: a genre's albums. */
    override fun openGenre(genre: String) = go(GenreRoute(genre))

    /** A pin of Biblioteca: its album, playlist or artist. */
    fun openPin(pin: com.rubengb.kalena.data.settings.Pin) = when (pin.kind) {
        com.rubengb.kalena.data.settings.Pin.Kind.ALBUM -> openAlbum(pin.id)
        com.rubengb.kalena.data.settings.Pin.Kind.PLAYLIST -> openPlaylist(pin.id)
        com.rubengb.kalena.data.settings.Pin.Kind.ARTIST -> openArtist(pin.id)
    }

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
            d.hasRoute(PlaylistsRoute::class) -> PlaylistsRoute
            d.hasRoute(FavoritesRoute::class) -> FavoritesRoute
            d.hasRoute(RadioRoute::class) -> RadioRoute
            d.hasRoute(CarHomeRoute::class) -> CarHomeRoute
            else -> null
        }
    }
}

/** Pages that open over a tab instead of being one. */
internal fun isPage(dest: androidx.navigation.NavDestination): Boolean = dest.hierarchy.any {
    it.hasRoute(IdentifyRoute::class) || it.hasRoute(ProfileRoute::class) || it.hasRoute(SettingsRoute::class) ||
        it.hasRoute(UpdatesRoute::class) || it.hasRoute(EqualizerRoute::class)
}

private const val MAX_PAGES = 8

/** Destinations that can be tabs: switching between them fades through instead of sliding. */
internal fun isTopLevelDestination(dest: androidx.navigation.NavDestination): Boolean = dest.hierarchy.any {
    it.hasRoute(HomeRoute::class) || it.hasRoute(SearchRoute::class) || it.hasRoute(LibraryRoute::class) ||
        it.hasRoute(SongsRoute::class) || it.hasRoute(AlbumsRoute::class) ||
        it.hasRoute(ArtistsRoute::class) || it.hasRoute(PlaylistsRoute::class) ||
        it.hasRoute(FavoritesRoute::class) || it.hasRoute(OfflineRoute::class) || it.hasRoute(CarHomeRoute::class) ||
        it.hasRoute(RadioRoute::class)
}
