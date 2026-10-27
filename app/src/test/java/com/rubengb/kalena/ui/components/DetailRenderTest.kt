package com.rubengb.kalena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.ImmersiveDetail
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
 * Inmersivo's album page header (as Apple Music since iOS 26.4) on a 402 dp phone, the width of
 * the iPhone of Apple's pictures, to measure it against them. Only with KALENA_RENDER set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h874dp-xxhdpi", application = android.app.Application::class)
class DetailRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/detail-render").apply { mkdirs() }
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    @Test fun albumCentered() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        val page = Color(0xFF33607C)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = ThemeMode.DARK, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(page)) {
                        DetailHero(
                            artwork = null,
                            colors = com.rubengb.kalena.ui.theme.ArtworkColors(page, Color.White, page),
                            title = "Álbum de prueba",
                            subtitle = "Artista",
                            meta = "Álbum · 2025 · 12 canciones",
                            onBack = {},
                            centered = true,
                            fadeTo = page,
                            description = "Unas notas del álbum que ocupan más de una línea para ver cómo se pliegan debajo de los botones.",
                        ) {
                            RoundAction(Icons.Rounded.Shuffle, "Aleatorio", onClick = {}, size = ImmersiveDetail.ROUND)
                            PlayButton(onClick = {}, modifier = Modifier.size(ImmersiveDetail.PLAY_WIDTH, ImmersiveDetail.PLAY_HEIGHT))
                            RoundAction(Icons.Rounded.FavoriteBorder, "Favorito", onClick = {}, size = ImmersiveDetail.ROUND)
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "album.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
