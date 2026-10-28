package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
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

/** Inmersivo's sheet as iOS 26's (floating, rounded all round, grabber, bar with an X). Only with KALENA_RENDER. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w402dp-h874dp-xxhdpi", application = android.app.Application::class)
class SheetRenderTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createAndroidComposeRule<androidx.activity.ComponentActivity>()
    private val container by lazy { com.rubengb.kalena.di.AppContainer(compose.activity.application) }

    @Test fun sheet() {
        assumeTrue("KALENA_RENDER not set", System.getenv("KALENA_RENDER") != null)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme(themeMode = ThemeMode.DARK, fontFamily = fontFamilyFor(FontChoice.FIGTREE, emptyList())) {
                    Box(Modifier.fillMaxSize().background(Color(0xFF2E5068)))
                    KalenaSheet({}, SheetHeader.Plain(Icons.AutoMirrored.Rounded.PlaylistAdd, "Añadir a una playlist", "3 playlists")) {
                        Column(Modifier.padding(bottom = 12.dp)) { repeat(4) { Text("Fila $it", Modifier.padding(24.dp)) } }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        val out = File("build/sheet-render").apply { mkdirs() }
        // Every window (the activity's and the sheet's), drawn as they are.
        val global = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)
        val views = global.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(global) as List<*>
        views.filterIsInstance<android.view.View>().forEachIndexed { i, v ->
            if (v.width == 0 || v.height == 0) return@forEachIndexed
            val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
            compose.runOnUiThread { v.draw(android.graphics.Canvas(bmp)) }
            File(out, "window$i.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
