package com.rubengb.kalena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.data.settings.ThemeMode
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.Navigator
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
 * A song's menu in Inmersivo (Rubén's video of 27-oct): the panel growing out of the «⋯» tapped in a
 * list, frame by frame (16 ms) opening and closing. Only with KALENA_RENDER set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h874dp-xxhdpi", application = android.app.Application::class)
class SongMenuRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/song-menu-render").apply { mkdirs() }
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    private fun snap(name: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        val small = android.graphics.Bitmap.createScaledBitmap(bmp, view.width / 3, view.height / 3, true)
        File(out, "$name.png").outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        small.recycle(); bmp.recycle()
    }

    private val navigator = object : Navigator {
        override fun openAlbum(id: String) {}
        override fun openArtist(id: String) {}
        override fun openPlaylist(id: String) {}
        override fun openSong(id: String) {}
        override fun openSettings(category: String?) {}
        override fun openEqualizer() {}
        override fun openPlayer() {}
        override fun openLibrary(search: String?) {}
        override fun openOffline() {}
        override fun back() {}
    }

    /** A long press on an album card (phase 6): the panel grows out of its cover. */
    @Test fun cardLongPress() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        val album = com.rubengb.kalena.domain.model.Album("al1", "C,XOXO", listOf(ArtistRef("a1", "Camila Cabello")), 2024, 3, null, null, false, null)
        lateinit var host: MenuHost
        compose.setContent {
            host = remember { MenuHost() }
            CompositionLocalProvider(LocalAppContainer provides container, LocalMenuHost provides host, LocalNavigator provides navigator) {
                SonoraTheme(themeMode = ThemeMode.DARK, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF10141A)).menuTouches(host)) {
                        AlbumCard(album, onClick = {}, modifier = Modifier.padding(start = 24.dp, top = 300.dp).testTag("card"))
                    }
                    MenuOverlay(host)
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("card").performTouchInput { longClick() }
        compose.mainClock.autoAdvance = false
        for (i in 0 until 30) { snap("card_%03d".format(i)); compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
    }

    @Test fun openAndClose() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        val song = Song("s1", "I LUV IT (feat. Playboi Carti)", listOf(ArtistRef("a1", "Camila Cabello")), null, "C,XOXO", "al1", 180_000, 1, 1, 2024, null, false, 0, null, null, null, null)
        var open by mutableStateOf(false)
        lateinit var host: MenuHost
        compose.setContent {
            host = remember { MenuHost() }
            CompositionLocalProvider(LocalAppContainer provides container, LocalMenuHost provides host, LocalNavigator provides navigator) {
                SonoraTheme(themeMode = ThemeMode.DARK, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF2E5068), Color(0xFF10141A))))) {
                        if (open) SongActionsSheet(song, onDismiss = { open = false })
                    }
                    MenuOverlay(host)
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // The «⋯» of a row at the right of the list, 380 dp down (px at xxhdpi).
        val d = 3f
        host.touch = Offset(372 * d, 380 * d)
        host.touchAt = System.currentTimeMillis()
        compose.runOnUiThread { open = true }
        for (i in 0 until 30) { snap("open_%03d".format(i)); compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
        compose.runOnUiThread { open = false }
        for (i in 0 until 30) { snap("close_%03d".format(i)); compose.mainClock.advanceTimeBy(16); compose.waitForIdle() }
    }
}
