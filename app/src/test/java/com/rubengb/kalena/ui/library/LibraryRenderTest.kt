package com.rubengb.kalena.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.GridView
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.data.settings.Pin
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.ui.navigation.LocalAppContainer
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
 * Inmersivo's Biblioteca drawn on a 393 dp phone (Apple's Library screenshot is 393 pt) and on a
 * tablet, to measure it against Apple's with numbers, and the pills sliding frame by frame. Only
 * with KALENA_RENDER set (pictures in app/build/library-render, never in the repository).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi", application = android.app.Application::class)
class LibraryRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/library-render").apply { mkdirs() }
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    private fun album(i: Int) = Album(
        id = "a$i", title = "Álbum $i", artists = listOf(ArtistRef(null, "Artista $i")), year = 2000 + i, songCount = null,
        durationMs = null, artwork = null, isFavorite = false, dateAdded = null,
    )

    private val pins = listOf(
        Pin(Pin.Kind.ALBUM, "p1", "The Romantic"),
        Pin(Pin.Kind.PLAYLIST, "p2", "Mi playlist con un nombre muy largo"),
        Pin(Pin.Kind.ARTIST, "p3", "Rosalía"),
        Pin(Pin.Kind.PLAYLIST, "p4", "Work focus"),
    )

    private fun home(name: String, theme: ThemeMode, pins: List<Pin> = this.pins) {
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = theme, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(Sonora.colors.background)) {
                        LibraryHomeContent(
                            contentPadding = PaddingValues(),
                            pins = pins,
                            shelves = LibraryShelf.listed(favorites = false),
                            recent = (1..8).map(::album),
                            onShelf = {}, onPin = {}, onAlbum = {}, onCreate = {},
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        snap(name)
    }

    private fun snap(name: String, scale: Int = 1) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        val shot = if (scale == 1) bmp else android.graphics.Bitmap.createScaledBitmap(bmp, view.width / scale, view.height / scale, true)
        File(out, "$name.png").outputStream().use { shot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun homeLight() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        home("home_light", ThemeMode.LIGHT)
    }

    @Test fun homeDark() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        home("home_dark", ThemeMode.DARK)
    }

    @Test fun homeNoPins() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        home("home_nopins", ThemeMode.LIGHT, pins = emptyList())
    }

    @Config(qualifiers = "w840dp-h1200dp-xhdpi")
    @Test fun homeTablet() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        home("home_tablet", ThemeMode.DARK, pins = pins + pins.map { it.copy(id = it.id + "b") })
    }

    /** The pills: «Álbumes» → «Canciones» → «Playlists», frame by frame (16 ms). */
    @Test fun pillFrames() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles { f -> f.name.startsWith("pills_") }?.forEach { it.delete() }
        var tab by mutableStateOf(LibraryTab.ALBUMS)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = ThemeMode.LIGHT, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Column(Modifier.fillMaxSize().background(Sonora.colors.background)) {
                        LargeTitleHeader(tab.label, leading = { ImmersiveBackButton {} }, animateTitle = true) {
                            GlassActions {
                                GlassActionIcon(androidx.compose.material.icons.Icons.Rounded.Search, "Buscar") {}
                                GlassActionIcon(androidx.compose.material.icons.Icons.Rounded.GridView, "Visualización") {}
                            }
                        }
                        SectionPills(PILL_ORDER, tab, { tab = it })
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        snap("pills_start")
        var frame = 0
        for (next in listOf(LibraryTab.SONGS, LibraryTab.PLAYLISTS)) {
            tab = next
            repeat(45) {
                compose.mainClock.advanceTimeBy(16)
                compose.waitForIdle()
                snap("pills_%03d".format(frame++))
            }
        }
    }
}
