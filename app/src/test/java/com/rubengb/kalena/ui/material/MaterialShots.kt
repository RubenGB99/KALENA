package com.rubengb.kalena.ui.material

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.di.AppContainer
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Pictures of style Material's pieces, drawn by the real code (Robolectric's native graphics), to
 * look at them frame by frame without a phone. Only run on demand (-Pshots): they write PNGs to
 * build/material-shots, they do not check anything by themselves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w400dp-h820dp-xxhdpi")
abstract class MaterialShots {
    @get:Rule val compose = createComposeRule()

    protected val out: File = File(System.getProperty("shots.dir") ?: "build/material-shots").also { it.mkdirs() }

    protected val container: AppContainer by lazy { AppContainer(ApplicationProvider.getApplicationContext()) }

    protected fun setMaterial(seed: Int?, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(visual = VisualPrefs(material = true), materialScheme = CoverScheme.colorScheme(seed)) {
                    Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface)) { content() }
                }
            }
        }
    }

    /** Puts [song] in the player as if it were playing (the real connection has no service here). */
    protected fun playing(song: com.rubengb.kalena.domain.model.Song, isPlaying: Boolean = true, durationMs: Long = 200_000) {
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<com.rubengb.kalena.player.PlayerUiState>
        flow.value = com.rubengb.kalena.player.PlayerUiState(connected = true, current = song, currentIndex = 0, isPlaying = isPlaying, playWhenReady = isPlaying, durationMs = durationMs, hasNext = true, hasPrevious = true)
    }

    protected fun song(title: String, artist: String) = com.rubengb.kalena.domain.model.Song(
        id = "s-" + title.hashCode(), title = title, artists = listOf(com.rubengb.kalena.domain.model.ArtistRef("a1", artist)), albumArtist = artist,
        album = "Álbum", albumId = "al1", durationMs = 200_000, trackNumber = 1, discNumber = 1, year = 2024, artwork = null,
        isFavorite = false, playCount = 0, container = "flac", trackGainDb = null, albumGainDb = null, hasLyrics = true,
    )

    protected fun shot(name: String) {
        val bmp: Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
