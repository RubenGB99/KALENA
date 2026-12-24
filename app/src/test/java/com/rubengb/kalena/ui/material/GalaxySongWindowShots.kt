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
import com.rubengb.kalena.ui.identify.PreviewPlayer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** 3.13.10: Galaxy's window of an identified song, «Cristal» (Jorge, 24-dic), the same as Material's in all but the look. */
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
    @org.junit.After fun tidy() { libraryMatches.clear(); preview.stop() }
    private var open by mutableStateOf(true)
    private var played: Song? = null

    private fun window(yours: Song?, missing: Boolean = false) {
        fakeServerCovers(); compose.mainClock.autoAdvance = false
        val i = item()
        setGalaxy { if (open) GalaxySongWindow(i, facts, false, preview, yours, { played = it }, {}, { open = false }, missing = missing) }
        settle()
    }

    @Test fun complete() {
        val name = "galaxy_ventana"
        window(song("Sports car", "Tate McRae").copy(album = "So Close To What"))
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
        // Pulled down it closes (the scroll does not keep the gesture).
        fun pull(dy: Float) { val n = { compose.onNode(hasText("Tate McRae") and hasAnyAncestor(isDialog())) }
            n().performTouchInput { down(center) }; repeat(8) { n().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, dy / 8)) }; compose.mainClock.advanceTimeBy(16) }
            compose.mainClock.advanceTimeBy(300); n().performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 1f)); up() }; settle() }
        val px = compose.density.density
        pull(60 * px); assertEquals(true, open)
        pull(260 * px); assertEquals(false, open)
        open = true; settle()
        compose.onNodeWithText("Reproducir completa").performClick(); settle()
        assertEquals("Sports car", played?.title); assertEquals(false, open)
    }

    @Test fun notYours() {
        window(null, missing = true)
        compose.onNodeWithText("No está en tu biblioteca").assertExists()
        assertEquals(0, compose.onAllNodesWithText("Reproducir completa").fetchSemanticsNodes().size)
        if (shots) shotWindow("galaxy_ventana_noesta")
    }

    /** The screen itself in Galaxy: a song of the list opens the window; no Spotify, no preview in the rows. */
    @Test fun fromTheList() {
        fakeServerCovers(); compose.mainClock.autoAdvance = false
        val now = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            container.identifyHistory.clear()
            java.io.File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "recognition/history.json").delete()
            listOf("Levitating" to "Dua Lipa", "Sports car" to "Tate McRae").forEachIndexed { k, (t, by) ->
                container.identifyHistory.add(com.rubengb.kalena.data.recognition.RecognizedSong(t, by, "Álbum", "2025", artworkUrl = item().artworkUrl, previewUrl = sample), "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", now - 10 + k)
            }
        }
        libraryMatches["Sports car|Tate McRae"] = song("Sports car", "Tate McRae"); libraryMatches["Levitating|Dua Lipa"] = null
        setGalaxy {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) { com.rubengb.kalena.ui.identify.IdentifyScreen(androidx.compose.foundation.layout.PaddingValues()) }
        }
        settle()
        assertEquals(0, compose.onAllNodesWithContentDescription("Escuchar vista previa").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Spotify", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithContentDescription("Abrir en Spotify").fetchSemanticsNodes().size)
        compose.onNodeWithText("Sports car").performScrollTo().performClick(); settle(20)
        compose.onNode(isDialog()).assertExists()
        compose.onNode(hasAnyAncestor(isDialog()) and hasText("Reproducir completa")).assertExists()
        if (shots) shotWindow("galaxy_ventana_desde_lista")
        compose.onNodeWithContentDescription("Cerrar").performTouchInput { click(androidx.compose.ui.geometry.Offset(4f, 4f)) }; settle()
        assertEquals(0, compose.onAllNodes(isDialog()).fetchSemanticsNodes().size)
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxySongWindowTabletShots : GalaxySongWindowShots() { override val tablet = true }

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-hdpi")
class GalaxySongWindowPortraitShots : GalaxySongWindowShots() { override val tablet = true; override val suffix = "_vertical" }
