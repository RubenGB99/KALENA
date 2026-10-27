package com.rubengb.kalena.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.theme.ImmersiveShapes
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Inmersivo's queue (pills, headings, rows, handle, autoplay) as the phone's player lays it out
 * (24 dp of the player's margin plus the queue's own inset), on a 393 dp phone like Apple's 393 pt
 * screenshot, to measure it against Apple's. Only with KALENA_RENDER set (app/build/immersive-render).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class QueueRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/immersive-render").apply { mkdirs() }

    private fun song(id: String, title: String, artist: String) = Song(
        id = id, title = title, artists = listOf(ArtistRef(null, artist)), albumArtist = null, album = null, albumId = null,
        durationMs = 200_000, trackNumber = null, discNumber = null, year = null, artwork = null, isFavorite = false,
        playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = null,
    )

    private var lift = 0f

    @Test fun lifted() {
        lift = 1f
        queue("cola-levantada")
    }

    @Test fun queue() = queue("cola")

    private fun queue(name: String) {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        val inset = ImmersiveShapes.SIDE_MARGIN - 24.dp
        // The covers ask the app's container for animated covers (none here: no cover is set).
        val container = com.rubengb.kalena.di.AppContainer(compose.activity.application)
        compose.setContent {
            CompositionLocalProvider(LocalReform provides true, com.rubengb.kalena.ui.navigation.LocalAppContainer provides container) {
                Box(Modifier.fillMaxSize().background(Color(0xFF2C3E50))) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 150.dp)) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = inset, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(ImmersiveShapes.QUEUE_PILL_GAP),
                        ) {
                            ModeButton(Icons.Rounded.Shuffle, "Aleatorio", on = false) {}
                            ModeButton(Icons.Rounded.Repeat, "Repetir", on = false) {}
                            ModeButton(Icons.Rounded.AllInclusive, "Reproducción automática", on = true) {}
                        }
                        SectionTitle("A continuación", inset = inset, subtitle = "De «Una playlist con un nombre muy largo»", action = "Vaciar")
                        QueueRow(QueueEntry(1, song("1", "Oooh", "Kehlani"), null), inset = inset, onClick = {}, onMore = {}, onRemove = {},
                            handle = { Box(Modifier.size(48.dp).drawBehind { drawHandle() }) })
                        QueueRow(QueueEntry(2, song("2", "Choosin' Texas", "Ella Langley"), null), inset = inset, lift = lift, lighter = true, onClick = {}, onMore = {}, onRemove = {},
                            handle = { Box(Modifier.size(48.dp).drawBehind { drawHandle() }) })
                        SectionTitle("Reproducción automática", inset = inset, icon = Icons.Rounded.AllInclusive, note = "Seguirá sonando música parecida de tu biblioteca")
                        QueueRow(QueueEntry(3, song("3", "Close To You", "Gracie Abrams"), PlaybackContext.Autoplay), inset = inset, autoplay = true, onClick = {}, onMore = {}, onRemove = {},
                            handle = { Box(Modifier.size(48.dp).drawBehind { drawHandle() }) })
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
