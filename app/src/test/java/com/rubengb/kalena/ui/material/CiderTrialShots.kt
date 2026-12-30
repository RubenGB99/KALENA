package com.rubengb.kalena.ui.material

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.ui.FrameAudit
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén's brief of 15-nov, 0.1: the tabs in the pill at the bottom (the side rail of the trial was
 * dropped), with the whole app (MainScaffold) and a song playing. Each:
 * at rest, the bottom folding as a page scrolls down and unfolding as it comes back, and the
 * player open on the side. Frame by frame: nothing blinks ([FrameAudit]).
 */
abstract class CiderTrialShots : MaterialShots() {
    protected abstract val name: String
    protected open val layoutClass = LayoutClass.EXPANDED
    protected open val mode = ScreenMode.TABLET

    private fun cover(): com.rubengb.kalena.domain.model.ArtworkRef {
        if (System.getProperty("photo") == null) cover("zz_green", 140f)
        return com.rubengb.kalena.domain.model.ArtworkRef("zz_green", "t")
    }

    private fun settle(n: Int = 20) = repeat(n) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }

    private fun frames(label: String, n: Int): List<Any> {
        val audit = FrameAudit(24)
        repeat(n) { k ->
            compose.mainClock.advanceTimeBy(16)
            compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            audit.add(bmp)
            if (System.getProperty("shots") != null) java.io.File(out, "%s_%s_%03d.png".format(name, label, k)).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
            if (k % 8 == 0) System.gc()
        }
        return audit.blinks()
    }

    @Test fun bottom() {
        fakeServerCovers()
        playing(song("Espresso", "Sabrina Carpenter").copy(artwork = cover()), isPlaying = true)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB8860B.toInt()) {
            MainScaffold(layoutClass, open, mode)
        }
        settle(30)
        shot("${name}_1_reposo")
        // Folding and unfolding as a list scrolls (on Inicio: the test's server has no list to scroll).
        val failures = ArrayList<String>()
        val fold = com.rubengb.kalena.ui.navigation.MaterialNavFold.latest!!.get()!!
        compose.runOnIdle { fold.foldNow(true) }
        frames("3_encoger", 40).let { if (it.isNotEmpty()) failures += "folding: $it" }
        settle(10)
        shot("${name}_4_encogido")
        compose.runOnIdle { fold.foldNow(false) }
        frames("5_estirar", 40).let { if (it.isNotEmpty()) failures += "unfolding: $it" }
        settle(10)
        // The player on the side (no mini with it).
        compose.runOnIdle { open.value = 1 }
        frames("6_panel", 40).let { if (it.isNotEmpty()) failures += "panel: $it" }
        settle(10)
        shot("${name}_7_panel_abierto")
        assertTrue("$name: $failures", failures.isEmpty())
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CiderTrialPillLandShots : CiderTrialShots() {
    override val name = "B_pildora_horizontal"
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class CiderTrialPillPortShots : CiderTrialShots() {
    override val name = "B_pildora_vertical"
}

/** The phone: the new bottom (one way only). */
class CiderTrialPhoneShots : CiderTrialShots() {
    override val name = "movil"
    override val layoutClass = LayoutClass.COMPACT
    override val mode = ScreenMode.MOBILE
}
