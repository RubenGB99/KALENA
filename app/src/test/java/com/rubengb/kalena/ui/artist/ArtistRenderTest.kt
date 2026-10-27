package com.rubengb.kalena.ui.artist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.ImmersiveArtist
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
 * Inmersivo's artist header on a 402 dp phone (the iPhone of Apple's pictures), to measure the
 * name, the buttons and the latest card against Apple Music on iOS 27. Only with KALENA_RENDER.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h874dp-xxhdpi", application = android.app.Application::class)
class ArtistRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/artist-render").apply { mkdirs() }
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    @Test fun artistIos27() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        val page = Color(0xFF4A3A30)
        val artist = Artist("a", "Artista", null, null, null, false)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = ThemeMode.DARK, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Column(Modifier.fillMaxSize().background(page)) {
                        ArtistHero(artist, null, page, null, onBack = {}, topActions = {}, immersive = true) {
                            HeroRoundButton("Aleatorio", onClick = {}, size = ImmersiveArtist.SIDE) { Icon(Icons.Rounded.Shuffle, null, tint = Color.White) }
                            HeroPlayButton(size = ImmersiveArtist.PLAY, onClick = {})
                            HeroRoundButton("Favorito", onClick = {}, size = ImmersiveArtist.SIDE) { Icon(Icons.Rounded.FavoriteBorder, null, tint = Color.White) }
                        }
                        LatestCards(
                            song = null,
                            album = Album("b", "Último álbum", emptyList(), 2025, 10, null, null, false, null),
                            onOpenSong = {}, onPlaySong = {}, onOpenAlbum = {}, onPlayAlbum = {},
                            ios27 = true,
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "artist.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
