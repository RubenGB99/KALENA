package com.rubengb.kalena

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.ui.components.AlbumCard
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.ArtistCard
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.CoverMark
import com.rubengb.kalena.ui.components.PlaylistCard
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.SonoraTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Album and playlist covers with Kalena's mark (name + logo, or only the logo when small), captured. */
@RunWith(AndroidJUnit4::class)
class CoverMarkTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun coversCarryTheMark() {
        val playlist = Playlist(id = "p", name = "Mi verano 2026", songCount = 24, durationMs = null, artwork = null)
        val album = Album(
            id = "a", title = "Reputación", artists = listOf(ArtistRef(id = "z", name = "Zahara")), year = 2021,
            genres = emptyList(), songCount = 11, durationMs = null, artwork = null, isFavorite = false, dateAdded = null,
        )
        compose.setContent {
            SonoraTheme {
                Column(
                    Modifier.fillMaxSize().background(Sonora.colors.background).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PlaylistCard(playlist, onClick = {})
                        AlbumCard(album, onClick = {}, width = 200.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Artwork(null, null, Modifier.size(58.dp), ArtSize.SMALL, mark = CoverMark(playlist.name))
                        Artwork(null, null, Modifier.size(140.dp), mark = CoverMark("Cuadrícula redonda", outline = true), shape = CircleShape)
                    }
                    // Artists without a photo: their initials.
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("SALMA", "Lola Índigo", "Zahara").forEach { name ->
                            ArtistCard(Artist(id = name, name = name, artwork = null, backdrop = null, overview = null, isFavorite = false), onClick = {}, width = 100.dp)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        // The name on the cover is drawn for the eye only: the card's own label stays the one text.
        assertEquals(1, compose.onAllNodesWithText(playlist.name).fetchSemanticsNodes().size)
        compose.onNodeWithText(playlist.name).assertIsDisplayed()
        // The test owns the Compose clock: push it (twice, as the first test of a cold emulator
        // can take a while to show its window) so the frame with the covers is on screen.
        compose.mainClock.advanceTimeBy(1_500)
        Thread.sleep(2_000)
        compose.mainClock.advanceTimeBy(1_500)
        Thread.sleep(2_000)
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/sonora_cover_marks.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        Log.i("SonoraE2E", "cover marks captured")
    }
}
