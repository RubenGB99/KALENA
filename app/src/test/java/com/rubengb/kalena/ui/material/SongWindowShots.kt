package com.rubengb.kalena.ui.material

import android.graphics.Bitmap
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import com.rubengb.kalena.data.artwork.SongFacts
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.identify.PreviewPlayer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** 3.13.5: an identified song's window in Material (Rubén, 24-dic: «A»). */
open class SongWindowShots : MaterialShots() {
    protected open val suffix = ""
    protected val shots get() = System.getProperty("shots") != null
    protected fun settle(n: Int = 15) = repeat(n) { Thread.sleep(25); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    protected fun shotWindow(name: String) {
        val b = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
        File(out, "$name${if (lightTheme) "_claro" else ""}${if (tablet) "_tab" else ""}${suffix}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun cover(id: String, file: String): String {
        art(id, 20f); System.getenv("KALENA_REAL_COVERS")?.let { File(it, "$file.png").takeIf(File::exists)?.copyTo(File(out, "covers/$id.png"), true) }
        return "https://x/Items/$id/Images/Primary"
    }
    private val sample = "https://audio-ssl.itunes.apple.com/sports.m4a"
    protected fun item(title: String = "Sports car", file: String = "soclosetowhat") = IdentifyHistory.Item(System.currentTimeMillis(), title, "Tate McRae", "So Close To What", "2025", cover("win_$file", file), null, "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", sample)
    protected val facts = SongFacts("So Close To What", "2025-01-24T08:00:00Z", "Pop", 165_045, sample, null)
    private val preview by lazy { PreviewPlayer(ApplicationProvider.getApplicationContext()) {} }

    /** As if it were sounding (no sound here). */
    private fun sounding() {
        val f = PreviewPlayer::class.java.getDeclaredField("playingUrl\$delegate").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(preview) as androidx.compose.runtime.MutableState<String?>).value = sample
    }
    private var asking by mutableStateOf(false)
    private var known by mutableStateOf<SongFacts?>(null)
    private var yours by mutableStateOf<Song?>(null)
    private var open by mutableStateOf(true)
    private var notMine by mutableStateOf(false)
    private var played: Song? = null
    private fun window(i: IdentifyHistory.Item) {
        fakeServerCovers(); compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) { if (open) MaterialSongWindow(i, known, asking, preview, yours, { played = it }, {}, { open = false }, missing = notMine) }
    }

    @Test fun complete() {
        known = facts; yours = song("Sports car", "Tate McRae").copy(album = "So Close To What"); sounding()
        window(item()); settle()
        listOf("Sports car", "Tate McRae", "24 ene 2025", "Pop", "2:45", "Reproducir completa").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        assertEquals(0, compose.onAllNodesWithText("Spotify", substring = true).fetchSemanticsNodes().size)
        compose.onNodeWithContentDescription("Posición de la vista previa").performTouchInput { down(Offset(8f, centerY)) }
        for (k in listOf(0.1f, 0.2f, 0.3f, 0.42f)) { compose.onNodeWithContentDescription("Posición de la vista previa").performTouchInput { moveTo(Offset(width * k, centerY)) }; settle(1) }
        settle(4); compose.onNodeWithText("0:13 / 0:30").assertExists()
        if (shots) shotWindow("cancion_completa")
        compose.onNodeWithContentDescription("Posición de la vista previa").performTouchInput { cancel() }
        compose.onNodeWithText("Reproducir completa").performClick(); settle()
        assertEquals("Sports car", played?.title); assertEquals(false, open)
    }

    /** Pulled down it closes (its texts scroll: they kept the gesture); a little, it comes back. */
    @Test fun pulledDownItCloses() {
        known = facts; yours = song("Sports car", "Tate McRae").copy(album = "So Close To What"); window(item()); settle()
        fun pull(dy: Float) { val n = { compose.onNode(hasText("Tate McRae") and hasAnyAncestor(isDialog())) }
            n().performTouchInput { down(center) }; repeat(8) { n().performTouchInput { moveBy(Offset(0f, dy / 8)) }; compose.mainClock.advanceTimeBy(16) }
            compose.mainClock.advanceTimeBy(300); n().performTouchInput { moveBy(Offset(0f, 1f)); up() }; settle() }
        val px = compose.density.density
        pull(60 * px); assertEquals(true, open)
        compose.onNodeWithText("Reproducir completa").assertIsDisplayed()
        pull(260 * px); assertEquals(false, open)
    }

    /** What is not known is not shown; not in the library, no button. */
    @Test fun littleKnown() {
        window(IdentifyHistory.Item(1, "Una canción con un nombre bastante largo (En directo)", "Alguien", artworkUrl = null)); settle()
        listOf("Álbum", "Lanzamiento", "Género", "Duración", "Vista previa", "Reproducir completa").forEach { assertEquals(it, 0, compose.onAllNodesWithText(it).fetchSemanticsNodes().size) }
        if (shots) shotWindow("cancion_sin_datos")
    }

    @Test fun whileAppleIsAsked() {
        asking = true; window(item("Just Keep Watching", "justkeepwatching")); settle()
        assertEquals("not known yet", 0, compose.onAllNodesWithText("No está en tu biblioteca").fetchSemanticsNodes().size)
        if (shots) shotWindow("cancion_preguntando")
        compose.runOnIdle { known = facts; asking = false; notMine = true }; settle()
        compose.onNodeWithText("2:45").assertExists(); compose.onNodeWithText("No está en tu biblioteca").assertIsDisplayed()
        assertEquals(0, compose.onAllNodesWithText("Reproducir completa").fetchSemanticsNodes().size)
        if (shots) shotWindow("cancion_no_tuya")
    }

    @Test fun frames() {
        assumeTrue(shots)
        known = facts; yours = song("Sports car", "Tate McRae").copy(album = "So Close To What"); open = false
        window(item()); settle(); compose.runOnIdle { open = true }
        compose.mainClock.advanceTimeByFrame()
        repeat(8) { f -> org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(48); shotWindow("cancion_entra_%02d".format(f)) }
    }

    private fun screen() {
        fakeServerCovers(); compose.mainClock.autoAdvance = false
        val now = System.currentTimeMillis(); val day = 86_400_000L
        fun h(t: String, by: String, f: String, at: Long) = RecognizedSong(t, by, "Álbum", "2025", artworkUrl = cover("win_$f", f), previewUrl = sample) to at
        runBlocking { container.identifyHistory.clear()
            // (After the clearing: what was before it is taken as cleared.)
            java.io.File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "recognition/history.json").delete()
            listOf(h("greedy", "Tate McRae", "thinklater", now - 4 * day), h("Treat People With Kindness", "Harry Styles", "tpwk", now - day), h("Levitating", "Dua Lipa", "futurenostalgia", now - day + 1), h("Just Keep Watching", "Tate McRae", "justkeepwatching", now - 1), h("Sports car", "Tate McRae", "soclosetowhat", now))
                .forEach { (s, at) -> container.identifyHistory.add(s, "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", at) } }
        listOf("Sports car|Tate McRae", "Levitating|Dua Lipa", "greedy|Tate McRae").forEach { libraryMatches[it] = song(it.substringBefore('|'), it.substringAfter('|')).copy(album = if (it.startsWith("Sports")) "So Close To What" else "Álbum") }; libraryMatches["Just Keep Watching|Tate McRae"] = null; libraryMatches.remove("Treat People With Kindness|Harry Styles")
        setMaterial(0xFF8D6E63.toInt()) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) { com.rubengb.kalena.ui.identify.IdentifyScreen(PaddingValues()) }
            fromOrb?.let { r -> MaterialSongWindow(item(), facts, false, preview, libraryMatches["Sports car|Tate McRae"], {}, {}, {}, from = GrowFrom(r, 0.5f)) }
        }
        settle(25)
    }
    private var fromOrb by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)

    /** Frames for a video: from the list, and from the button that heard it. */
    @Test fun video() {
        assumeTrue(shots && System.getenv("KALENA_VIDEO") != null && suffix.isEmpty() && !lightTheme)
        screen()
        var n = 0
        fun frame(k: String) = both("vid_${k}_%03d".format(n++))
        shot("vid_reposo")
        compose.onNodeWithText("Sports car").performClick(); compose.mainClock.advanceTimeByFrame()
        repeat(24) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32); frame("lista") }
    }
    @Test fun videoFromTheButton() {
        assumeTrue(shots && suffix.isEmpty() && !lightTheme)
        screen()
        val r = compose.onNodeWithContentDescription("Empezar a identificar").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle { fromOrb = r }; compose.mainClock.advanceTimeByFrame()
        repeat(24) { n -> org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32); both("vid_boton_%03d".format(n)) }
    }

    /** The screen itself: a song of the list opens its window; no Spotify, and nothing to guess in the rows. */
    @Test fun fromTheList() {
        screen()
        assertEquals(0, compose.onAllNodesWithContentDescription("Escuchar vista previa").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("Spotify", substring = true).fetchSemanticsNodes().size)
        // Three are yours; one is not; the other has not been answered: nothing is said of it.
        assertEquals(1, compose.onAllNodesWithText("No la tienes").fetchSemanticsNodes().size)
        if (shots) shot("identificar$suffix")
        compose.onNodeWithText("Sports car").performClick()
        if (shots) { compose.mainClock.advanceTimeByFrame(); repeat(10) { f -> org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(48); both("identificar_abre_%02d".format(f)) } }
        settle(25)
        compose.onNode(isDialog()).assertExists()
        compose.onNodeWithContentDescription("Escuchar vista previa").assertExists()
        compose.onNode(hasAnyAncestor(isDialog()) and hasText("Tate McRae")).assertExists()
        if (shots) both("identificar_abierta")
    }

    /** Closed while it still grows (back, or a touch outside), it goes at once and for good. */
    @Test fun closedWhileItGrows() {
        screen(); compose.onNodeWithText("Sports car").performClick(); compose.mainClock.advanceTimeByFrame()
        repeat(5) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32) }
        compose.onNodeWithContentDescription("Cerrar").performTouchInput { click(Offset(4f, 4f)) }
        repeat(10) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32) }
        assertEquals(0, compose.onAllNodes(isDialog()).fetchSemanticsNodes().size)
    }

    /** The library changed and Jellyfin does not answer: what was known stays; another account: nothing of the one before. */
    @Test fun whatIsKnownOfTheLibrary() {
        screen(); compose.runOnIdle { libraryMatchesOld() }; settle()
        assertEquals(1, compose.onAllNodesWithText("No la tienes").fetchSemanticsNodes().size)
        compose.runOnIdle { forgetLibraryMatches() }; settle()
        assertEquals(0, compose.onAllNodesWithText("No la tienes").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithContentDescription("En tu biblioteca").fetchSemanticsNodes().size)
    }

    /** The screen with its window over it, as it is seen. */
    private fun both(name: String) {
        val under = compose.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
        val over = compose.onNode(isDialog()).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        android.graphics.Canvas(under).drawBitmap(over, 0f, 0f, null)
        File(out, "$name${if (lightTheme) "_claro" else ""}${if (tablet) "_tab" else ""}${suffix}.png").outputStream().use { under.compress(Bitmap.CompressFormat.PNG, 100, it) }
        under.recycle(); over.recycle()
    }

    @Test fun smallThings() {
        assertEquals("24 ene 2025", releaseDay("2025-01-24T08:00:00Z")); assertEquals("5 sep 2025", releaseDay("2025-09-05")); assertEquals("2025", releaseDay("2025")); assertNull(releaseDay(" "))
        assertEquals("https://is1.mzstatic.com/a/b.jpg/1000x1000cc.jpg", largeArtwork("https://is1.mzstatic.com/a/b.jpg/400x400cc.jpg"))
        assertEquals("https://is1.mzstatic.com/a/b.jpg/1000x1000bb.jpg", largeArtwork("https://is1.mzstatic.com/a/b.jpg/100x100bb.jpg"))
        assertEquals("https://otro.com/400x400cc.jpg", largeArtwork("https://otro.com/400x400cc.jpg"))
        // White is read on it whatever the cover (4.5 : 1 also for the softer texts).
        for (c in listOf(Color.White, Color.Yellow, Color.Cyan, Color.Red, Color.Black, Color(0xFFFFE0C0))) assertTrue("$c", windowTone(c, c).luminance() <= 0.075f)
        assertTrue(waveOf("a").contentEquals(waveOf("a")) && !waveOf("a").contentEquals(waveOf("b")) && waveOf("a").all { it in 0.14f..1f })
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SongWindowTabletShots : SongWindowShots() { override val tablet = true }

class SongWindowLightShots : SongWindowShots() { override val lightTheme = true }

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-hdpi")
class SongWindowPortraitShots : SongWindowShots() { override val tablet = true; override val suffix = "_vertical" }

@org.robolectric.annotation.Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
class SongWindowSmallShots : SongWindowShots() { override val suffix = "_pequeno" }
