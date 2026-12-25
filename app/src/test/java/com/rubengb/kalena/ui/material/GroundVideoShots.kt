package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.navigation.*
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The player's ground in the cover's colour (3.15.5): opening, from song to song and closing, for a video. */
open class GroundVideoShots : MaterialShots() {
    private val dir = System.getenv("KALENA_REAL_COVERS")
    private fun real(name: String): ArtworkRef {
        val f = java.io.File(out, "covers/zz_$name.png").also { it.parentFile!!.mkdirs() }
        java.io.File(dir!!, "$name.png").copyTo(f, overwrite = true)
        return ArtworkRef("zz_$name", "t")
    }

    @Test fun film() {
        assumeTrue(System.getProperty("shots") != null && dir != null)
        fakeServerCovers()
        val songs = listOf("Showgirl" to song("The Fate of Ophelia", "Taylor Swift"), "OASIS" to song("LA CANCIÓN", "J Balvin, Bad Bunny"), "Mercury" to song("Enemy", "Imagine Dragons"), "reputation" to song("Delicate", "Taylor Swift")).map { (c, s) -> s.copy(artwork = real(c)) }
        queue(songs, 0)
        val open = MutableStateFlow(0)
        val layout = if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT
        var back: androidx.activity.OnBackPressedDispatcher? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalAppContainer provides container, LocalLayoutClass provides layout) {
                val state by container.player.state.collectAsStateWithLifecycle()
                val scheme = rememberCoverColorScheme(state.current?.artwork, dark = !lightTheme)
                CompositionLocalProvider(LocalMaterialDark provides !lightTheme, LocalSchemeBeforeBlack provides scheme, LocalCoverFollows provides true) {
                    SonoraTheme(visual = VisualPrefs(material = true), materialScheme = scheme) {
                        Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface)) {
                            MainScaffold(layout, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE)
                        }
                    }
                }
            }
        }
        fun settle(n: Int = 30) = repeat(n) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        settle()
        var i = 0
        fun frames(n: Int) = repeat(n) {
            Thread.sleep(6); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32)
            compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            val b = compose.onRoot().captureToImage().asAndroidBitmap()
            java.io.File(out, "suelo_%s_%03d.jpg".format(if (tablet) "tab" else "movil", i++)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            b.recycle(); if (i % 10 == 0) System.gc()
        }
        frames(8)
        compose.runOnIdle { open.value = 1 }; frames(34)
        for (k in 1..3) { compose.runOnIdle { queue(songs, k) }; frames(40) }
        compose.runOnUiThread { back!!.onBackPressed() }; frames(26)
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GroundVideoTabletShots : GroundVideoShots() { override val tablet = true }
