package com.rubengb.kalena.ui.material

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.data.artwork.SongFacts
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.identify.GalaxySongWindow
import com.rubengb.kalena.ui.identify.GalaxyWindowLook
import com.rubengb.kalena.ui.identify.PreviewPlayer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The two looks proposed for Galaxy's window of an identified song (Jorge, 24-dic: «Las dos»). */
open class GalaxySongWindowShots : MaterialShots() {
    protected open val suffix = ""
    private val shots get() = System.getProperty("shots") != null
    private fun settle(n: Int = 15) = repeat(n) { Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    private fun shotWindow(name: String) {
        val b = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File(out, "$name${if (tablet) "_tab" else ""}$suffix.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private val sample = "https://audio-ssl.itunes.apple.com/sports.m4a"
    private fun item(): IdentifyHistory.Item {
        art("gwin_soclosetowhat", 285f)
        System.getenv("KALENA_REAL_COVERS")?.let { File(it, "soclosetowhat.png").takeIf(File::exists)?.copyTo(File(out, "covers/gwin_soclosetowhat.png"), true) }
        return IdentifyHistory.Item(System.currentTimeMillis(), "Sports car", "Tate McRae", "So Close To What", "2025", "https://x/Items/gwin_soclosetowhat/Images/Primary", null, null, sample)
    }
    private val facts = SongFacts("So Close To What", "2025-01-24T08:00:00Z", "Pop", 165_045, sample, null)
    private val preview by lazy { PreviewPlayer(ApplicationProvider.getApplicationContext()) {} }
    private var open by mutableStateOf(true)
    private var played: Song? = null

    private fun window(look: GalaxyWindowLook, yours: Song?, missing: Boolean = false) {
        fakeServerCovers(); compose.mainClock.autoAdvance = false
        val i = item()
        setGalaxy { if (open) GalaxySongWindow(i, facts, false, preview, yours, look, { played = it }, {}, { open = false }, missing = missing) }
        settle()
    }

    private fun check(look: GalaxyWindowLook, name: String) {
        window(look, song("Sports car", "Tate McRae").copy(album = "So Close To What"))
        listOf("Sports car", "Tate McRae", "Pop", "2:45", "Reproducir completa").forEach { t ->
            compose.onNode(hasText(t, substring = true) and hasAnyAncestor(isDialog())).assertExists()
        }
        assertEquals(0, compose.onAllNodesWithText("Spotify", substring = true).fetchSemanticsNodes().size)
        // As if it were sounding, the finger on the wave at 42 %.
        val f = PreviewPlayer::class.java.getDeclaredField("playingUrl\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(preview) as androidx.compose.runtime.MutableState<String?>).value = sample
        val bar = { compose.onNodeWithContentDescription("Posición de la vista previa") }
        bar().performTouchInput { down(androidx.compose.ui.geometry.Offset(8f, centerY)) }
        for (k in listOf(0.15f, 0.3f, 0.42f)) { bar().performTouchInput { moveTo(androidx.compose.ui.geometry.Offset(width * k, centerY)) }; settle(1) }
        settle(4); compose.onNodeWithText("Vista previa · 0:13").assertExists()
        if (shots) shotWindow(name)
        bar().performTouchInput { cancel() }; settle(2)
        compose.onNodeWithText("Reproducir completa").performClick(); settle()
        assertEquals("Sports car", played?.title); assertEquals(false, open)
    }

    @Test fun glass() = check(GalaxyWindowLook.GLASS, "galaxy_ventana_cristal")
    @Test fun player() = check(GalaxyWindowLook.PLAYER, "galaxy_ventana_reproductor")

    @Test fun glassNotYours() {
        window(GalaxyWindowLook.GLASS, null, missing = true)
        compose.onNodeWithText("No está en tu biblioteca").assertExists()
        if (shots) shotWindow("galaxy_ventana_cristal_noesta")
    }
    @Test fun playerNotYours() {
        window(GalaxyWindowLook.PLAYER, null, missing = true)
        compose.onNodeWithText("No está en tu biblioteca").assertExists()
        if (shots) shotWindow("galaxy_ventana_reproductor_noesta")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxySongWindowTabletShots : GalaxySongWindowShots() { override val tablet = true }

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-hdpi")
class GalaxySongWindowPortraitShots : GalaxySongWindowShots() { override val tablet = true; override val suffix = "_vertical" }
