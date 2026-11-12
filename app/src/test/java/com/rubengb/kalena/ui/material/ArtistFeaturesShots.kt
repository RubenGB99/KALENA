package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtistRef
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 12-nov, 16:46 (Swae Lee's and rusowsky's pages, empty): «los artistas que colaboran en
 * canciones de otros artistas no les aparecen las canciones en su página». Since 11-nov «Canciones»
 * has only their own; the songs of others they take part in show under «Colaboraciones», with all
 * the song's artists under each title, the main one first (as Spotify, Rubén, 17:04).
 */
class ArtistFeaturesShots : MaterialShots() {
    @Test fun anArtistWithOnlyFeaturesShowsThem() {
        val swae = ArtistRef("swae", "Swae Lee")
        val features = listOf(
            song("Sunflower", "Post Malone").copy(artists = listOf(ArtistRef("pm", "Post Malone"), swae), album = "Hollywood's Bleeding"),
            song("Unforgettable", "French Montana").copy(artists = listOf(ArtistRef("fm", "French Montana"), swae), album = "Jungle Rules"),
            song("Cairo", "KAROL G").copy(artists = listOf(ArtistRef("kg", "KAROL G"), ArtistRef("jd", "Judeline"), swae), album = "Mañana Será Bonito"),
        )
        setMaterial(0xFF4FC3F7.toInt()) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) {
            MaterialArtistPage(
                name = "Swae Lee", photo = null, face = null, topSongs = emptyList(), albums = emptyList(), favorite = false,
                onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                contentPadding = PaddingValues(bottom = 120.dp), artistId = "swae",
                features = features,
            )
            }
        }
        repeat(10) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithText("Colaboraciones").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Sunflower").assertIsDisplayed()
        // As Spotify (Rubén, 17:04): the main artist, then those taking part.
        compose.onNodeWithText("Post Malone, Swae Lee").assertIsDisplayed()
        compose.onNodeWithText("Unforgettable").assertIsDisplayed()
        compose.onNodeWithText("French Montana, Swae Lee").assertIsDisplayed()
        compose.onNodeWithText("KAROL G, Judeline, Swae Lee").assertIsDisplayed()
        // No «Canciones» heading with none of their own.
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasText("Canciones")).fetchSemanticsNodes().isEmpty())
        if (System.getProperty("shots") != null) shot("artist_features")
    }
}
