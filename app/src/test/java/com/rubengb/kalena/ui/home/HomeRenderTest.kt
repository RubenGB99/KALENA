package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.fontFamilyFor
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Inmersivo's Inicio (design A) drawn on a 393 dp phone, as Apple's Home screenshot (393 pt), to
 * measure titles, cards and gaps against Apple's with numbers. Only when KALENA_RENDER is set
 * (pictures in app/build/home-render, never in the repository).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class HomeRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/home-render").apply { mkdirs() }
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    private fun album(i: Int) = Album(
        id = "a$i", title = "Álbum $i", artists = listOf(ArtistRef(null, "Artista $i")), year = 2000 + i, songCount = null,
        durationMs = null, artwork = null, isFavorite = false, dateAdded = null,
    )

    /**
     * A section that arrives late (Jellyfin's answer for «Artista a fondo» and the like) between two
     * others, frame by frame (16 ms): it fades in and the one below makes room smoothly, never at once.
     */
    @Test fun lateSectionFrames() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles { f -> f.name.startsWith("late_") }?.forEach { it.delete() }
        var late by androidx.compose.runtime.mutableStateOf(false)
        val albums = (1..4).map(::album)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = ThemeMode.LIGHT, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().background(Color.White)) {
                        item(key = "first") { HomeShelf("Primera", items = albums, key = { "f" + it.id }, modifier = appear()) { a -> ShelfItem(a.artwork, a.title, a.artistLine, a.title, onClick = {}) } }
                        if (late) item(key = "late") { HomeShelf("Llega tarde", items = albums, key = { "l" + it.id }, modifier = appear()) { a -> ShelfItem(a.artwork, a.title, a.artistLine, a.title, onClick = {}) } }
                        item(key = "below") { HomeShelf("Debajo", items = albums, key = { "b" + it.id }, modifier = appear()) { a -> ShelfItem(a.artwork, a.title, a.artistLine, a.title, onClick = {}) } }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        late = true
        for (i in 0..50) {
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            val view = compose.activity.window.decorView
            val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
            val small = android.graphics.Bitmap.createScaledBitmap(bmp, view.width / 3, view.height / 3, true)
            File(out, "late_%03d.png".format(i)).outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun shelves() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        val mixes = listOf(
            SmartMix("daily", "Mezcla del día", "Canciones al azar de toda tu biblioteca", MixSource.Daily),
            SmartMix("fav", "Tus favoritas al azar", "Tus canciones con corazón, mezcladas", MixSource.Favorites),
        )
        val albums = (1..4).map(::album)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = ThemeMode.LIGHT, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        // The first section starts where Apple's «Top Picks for You» is (its capitals at 155.7 pt
                        // from the top): the measures are taken from the title down.
                        Column(Modifier.padding(top = 100.dp)) {
                            HomeShelf("Tus mezclas", items = mixes, key = { it.key }, spacing = com.rubengb.kalena.ui.theme.ImmersiveHome.FEATURED_GAP) {
                                FeaturedMixCard(it, onClick = {})
                            }
                            HomeShelf("Vuelve a escuchar", items = albums, key = { it.id }, onTitle = {}) { a ->
                                ShelfItem(a.artwork, a.title, a.artistLine, a.title, onClick = {})
                            }
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "shelves.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
