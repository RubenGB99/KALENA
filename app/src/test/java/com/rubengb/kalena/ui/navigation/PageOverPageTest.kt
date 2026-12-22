package com.rubengb.kalena.ui.navigation

import androidx.compose.material3.Text
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rubén, 21-dic (video, tablet): an album opened from «Más de…» of another album had no animation
 * (the page went black a moment and the new one popped in). Opened «single top», the album page
 * on top was reused with the new id: no page opening, nothing to show while it loaded, and back
 * skipped the first album. Now a page of another album (artist, playlist, song) opens over it.
 */
class PageOverPageTest : com.rubengb.kalena.ui.material.MaterialShots() {

    private fun scene(): Pair<NavHostController, AppNavigator> {
        lateinit var nav: NavHostController
        lateinit var navigator: AppNavigator
        compose.setContent {
            nav = rememberNavController()
            navigator = AppNavigator(nav) {}
            NavHost(nav, startDestination = HomeRoute) {
                composable<HomeRoute> { Text("Inicio") }
                composable<AlbumRoute> { Text("Álbum ${it.toRoute<AlbumRoute>().id}") }
                composable<ArtistRoute> { Text("Artista ${it.toRoute<ArtistRoute>().id}") }
                composable<PlaylistRoute> { Text("Playlist ${it.toRoute<PlaylistRoute>().id}") }
                composable<SongRoute> { Text("Canción ${it.toRoute<SongRoute>().id}") }
            }
        }
        compose.waitForIdle()
        return nav to navigator
    }

    private fun NavHostController.pages() = currentBackStack.value.mapNotNull { e ->
        val d = e.destination
        when {
            d.hasRouteOf(AlbumRoute::class) -> "album:" + e.toRoute<AlbumRoute>().id
            d.hasRouteOf(ArtistRoute::class) -> "artist:" + e.toRoute<ArtistRoute>().id
            d.hasRouteOf(PlaylistRoute::class) -> "playlist:" + e.toRoute<PlaylistRoute>().id
            d.hasRouteOf(SongRoute::class) -> "song:" + e.toRoute<SongRoute>().id
            d.hasRouteOf(HomeRoute::class) -> "home"
            else -> null
        }
    }

    private fun androidx.navigation.NavDestination.hasRouteOf(k: kotlin.reflect.KClass<*>) =
        with(androidx.navigation.NavDestination.Companion) { this@hasRouteOf.hasRoute(k) }

    @Test fun anotherAlbumOpensOverTheAlbum() {
        val (nav, go) = scene()
        compose.runOnIdle { go.openAlbum("a1") }
        compose.runOnIdle { go.openAlbum("a2") }
        compose.waitForIdle()
        assertEquals(listOf("home", "album:a1", "album:a2"), nav.pages())
        // Twice the same (a double tap): once.
        compose.runOnIdle { go.openAlbum("a2") }
        compose.waitForIdle()
        assertEquals(listOf("home", "album:a1", "album:a2"), nav.pages())
        // Back: to the first album.
        compose.runOnIdle { nav.popBackStack() }
        compose.waitForIdle()
        assertEquals(listOf("home", "album:a1"), nav.pages())
    }

    @Test fun artistsPlaylistsAndSongsToo() {
        val (nav, go) = scene()
        compose.runOnIdle { go.openArtist("x1") }
        compose.runOnIdle { go.openArtist("x2") }
        compose.runOnIdle { go.openPlaylist("p1") }
        compose.runOnIdle { go.openPlaylist("p2") }
        compose.runOnIdle { go.openSong("s1") }
        compose.runOnIdle { go.openSong("s2") }
        compose.waitForIdle()
        assertEquals(listOf("home", "artist:x1", "artist:x2", "playlist:p1", "playlist:p2", "song:s1", "song:s2"), nav.pages())
    }
}
