package com.rubengb.kalena.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.settings.FontChoice
import com.rubengb.kalena.data.settings.ThemeMode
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
 * Inmersivo's «⋯» panel on a 402 dp phone (Apple's picture is of a 402 pt iPhone 17 Pro), opening
 * and closing frame by frame (16 ms), to measure it against Apple's. Only with KALENA_RENDER set
 * (pictures in app/build/menu-render, never in the repository).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h874dp-xxhdpi", application = android.app.Application::class)
class MenuRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val out = File("build/menu-render").apply { mkdirs() }
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    private fun snap(name: String) {
        val view = compose.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { view.draw(android.graphics.Canvas(bmp)) }
        File(out, "$name.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun openAndCloseFrames() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        out.listFiles()?.forEach { it.delete() }
        var open by mutableStateOf(false)
        compose.setContent {
            val host = remember { MenuHost() }
            CompositionLocalProvider(LocalAppContainer provides container, LocalMenuHost provides host) {
                SonoraTheme(themeMode = ThemeMode.DARK, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF8C5A6E), Color(0xFF1C1218))))) {
                        // The «⋯» as on the album's page: 44 dp, its top 61.7 and its right side 16 dp from the edges.
                        Box(Modifier.align(Alignment.TopEnd).padding(top = 61.7.dp, end = 16.dp)) {
                            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = Color.White)
                            }
                            KalenaMenu(
                                expanded = open,
                                onDismissRequest = { open = false },
                                header = null,
                                quick = listOf(
                                    MenuQuick("Favorito", Icons.Rounded.FavoriteBorder) {},
                                    MenuQuick("Descargar", Icons.Rounded.Download) {},
                                    MenuQuick("Fijar", Icons.Outlined.PushPin) {},
                                ),
                            ) {
                                DropdownMenuItem(text = { Text("Añadir a una playlist") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) }, onClick = {})
                                KalenaMenuDivider()
                                DropdownMenuItem(text = { Text("Reproducir a continuación") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) }, onClick = {})
                                DropdownMenuItem(text = { Text("Añadir a la cola") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) }, onClick = {})
                                KalenaMenuDivider()
                                DropdownMenuItem(text = { Text("Editar álbum") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = {})
                            }
                        }
                        MenuOverlay(host)
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        snap("closed")
        open = true
        repeat(40) { i ->
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            snap("open_%02d".format(i))
        }
        open = false
        repeat(30) { i ->
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
            snap("close_%02d".format(i))
        }
    }
}
