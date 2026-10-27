package com.rubengb.kalena.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.artwork.GenreShelf
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.ImmersiveSearch
import com.rubengb.kalena.ui.theme.Sonora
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
 * Inmersivo's Buscar on a 393 dp phone (Apple's Search picture is 393 pt) and on a tablet, to
 * measure its cards and its bar against Apple's. Only with KALENA_RENDER set (pictures in
 * app/build/search-render, never in the repository).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class SearchRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/search-render").apply { mkdirs() }
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    private val shelves = listOf("Pop", "Rock", "Música latina", "Alternativa", "Hip-Hop/Rap", "Flamenco", "Electrónica", "R&B/Soul", "Cantautores", "Banda sonora")
        .mapIndexed { i, g -> GenreShelf(g, List(20 - i) { "a$i-$it" }) }

    private fun snap(name: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun grid(name: String, theme: ThemeMode) {
        compose.setContent {
            val bar = remember { SearchBarState() }
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = theme, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(Sonora.colors.background)) {
                        GenreGrid(shelves, emptyMap(), 0, 0, bottom = 0.dp, showTitle = true, onGenre = {})
                        SearchModeBar(
                            bar, Icons.Rounded.Home, onHome = {},
                            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 14.dp, end = 14.dp, bottom = 26.dp).fillMaxWidth().height(ImmersiveSearch.BAR_HEIGHT),
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        snap(name)
    }

    @Test fun cardsLight() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        grid("cards_light", ThemeMode.LIGHT)
    }

    @Test fun cardsDark() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        grid("cards_dark", ThemeMode.DARK)
    }

    @Config(qualifiers = "w840dp-h1200dp-xhdpi")
    @Test fun cardsTablet() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        grid("cards_tablet", ThemeMode.DARK)
    }
}
