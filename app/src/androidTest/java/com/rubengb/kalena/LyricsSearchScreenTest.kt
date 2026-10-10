package com.rubengb.kalena

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rubengb.kalena.data.lyrics.CandidateLine
import com.rubengb.kalena.data.lyrics.LyricsCandidate
import com.rubengb.kalena.data.lyrics.LyricsOrigin
import com.rubengb.kalena.data.lyrics.LyricsProvider
import com.rubengb.kalena.data.lyrics.LyricsSources
import com.rubengb.kalena.data.lyrics.ProviderResult
import com.rubengb.kalena.data.lyrics.TimedPiece
import com.rubengb.kalena.data.lyrics.TransferResult
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.edit.LyricsSearchScreen
import com.rubengb.kalena.ui.theme.SonoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/**
 * «Buscar letra y tiempos» with fake providers (no network, invented lyrics): errors that can be
 * retried, real versions apart from estimated ones, and choosing never changes the user's text.
 * Choosing only hands the result to the editor: nothing is saved here.
 */
@RunWith(AndroidJUnit4::class)
class LyricsSearchScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val song = Song(
        id = "s1", title = "Canción de Prueba", artists = listOf(ArtistRef("a1", "Artista Inventado")), albumArtist = null,
        album = null, albumId = null, durationMs = 200_000, trackNumber = null, discNumber = null, year = null, artwork = null,
        isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = false,
    )
    private val text = listOf("Cuando la noche cae", "Y las luces se van", "Me quedo aquí contigo", "Hasta que salga el sol")
    private val mine = listOf("¡Cuando la noche cae!", "y las luces se van", "Me quedo aquí, contigo", "hasta que salga el sol")
        .map { LyricLine(it, null, emptyList()) }

    private fun line(text: String, start: Long, words: Boolean, even: Boolean): CandidateLine {
        var t = start
        val pieces = if (!words) emptyList() else text.split(" ").mapIndexed { k, w ->
            // Sung: uneven lengths. Estimated: the same time per letter.
            val d = if (even) (w.length + 1) * 60L else 150L + (w.length * 37L + k * 113L) % 600L
            TimedPiece("$w ", t, t + d).also { t += d + 20 }
        }
        return CandidateLine(text, start, null, pieces)
    }

    private fun version(origin: String, provider: LyricsProvider, words: Boolean = true, even: Boolean = false, offset: Long = 0) = LyricsCandidate(
        provider, LyricsOrigin.of(origin), origin, if (words) "word" else "line", song.title, "Artista Inventado", 200_000,
        text.mapIndexed { i, t -> line(t, 10_000L + i * 4_000L + offset * i, words, even) },
    )

    private val apple = version("amlyrics_kpoe/apple", LyricsProvider.LIRIQO)
    private val estimated = version("lrclib_wordsync", LyricsProvider.LIRIQO, even = true)
    private val lrclib = version("lrclib", LyricsProvider.LRCLIB, words = false, offset = 90)

    private var applied: TransferResult? = null
    private var appliedFrom: String? = null

    private fun show(liriqoOn: Boolean, liriqo: (Song) -> ProviderResult) {
        compose.setContent {
            SonoraTheme {
                LyricsSearchScreen(
                    song = song,
                    lines = mine,
                    sources = LyricsSources(lrclib = { ProviderResult.Found(listOf(lrclib)) }, liriqo = liriqo),
                    liriqoOn = liriqoOn,
                    onApply = { r, s -> applied = r; appliedFrom = s },
                    onClose = {},
                )
            }
        }
    }

    private fun waitForText(text: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(800)
        Thread.sleep(600)
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/sonora_lyrics_search_$name.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        Log.i("SonoraE2E", "lyrics search $name captured")
    }

    @Test
    fun anErrorCanBeRetriedAndRealTimesComeBeforeEstimatedOnes() {
        val calls = AtomicInteger()
        show(liriqoOn = true) {
            if (calls.getAndIncrement() == 0) ProviderResult.Failed("LiriQo no responde (error 503)", 503)
            else ProviderResult.Found(listOf(estimated, apple))
        }
        waitForText("No significa que no haya letra")
        shot("1_error")
        compose.onNodeWithTag("lyrics_search_retry_LIRIQO").performClick()
        waitForText("Apple Music · vía LiriQo")
        compose.onNodeWithTag("lyrics_search_real").assertExists()
        compose.onNodeWithTag("lyrics_search_estimated").performScrollTo()
        compose.onNodeWithText("Palabras estimadas").assertExists()
        shot("2_versions")
        assertEquals(2, calls.get())
    }

    @Test
    fun usingOnlyTheTimesKeepsMyTextExactly() {
        show(liriqoOn = true) { ProviderResult.Found(listOf(apple)) }
        waitForText("Apple Music · vía LiriQo")
        compose.onNodeWithText("Apple Music · vía LiriQo").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("lyrics_search_use_times").fetchSemanticsNodes().isNotEmpty() }
        shot("3_compare")
        compose.onNodeWithTag("lyrics_search_use_times").performClick()
        compose.waitUntil(5_000) { applied != null }
        val r = applied!!
        assertEquals(mine.map { it.text }, r.lines.map { it.text })
        assertTrue("word times", r.lines.all { it.cues.isNotEmpty() })
        assertEquals("Apple Music · vía LiriQo", appliedFrom)
    }

    @Test
    fun anEstimatedVersionGivesOnlyLineTimes() {
        show(liriqoOn = true) { ProviderResult.Found(listOf(estimated)) }
        waitForText("Palabras estimadas")
        compose.onNodeWithText("LRCLIB · vía LiriQo").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("lyrics_search_estimated_note").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Usar solo los tiempos de línea").assertExists()
        shot("4_estimated")
        compose.onNodeWithTag("lyrics_search_use_times").performClick()
        compose.waitUntil(5_000) { applied != null }
        val r = applied!!
        assertEquals(mine.map { it.text }, r.lines.map { it.text })
        assertTrue("never estimated word times", r.lines.all { it.cues.isEmpty() && it.startMs != null })
        assertTrue(r.report.estimatedWords)
    }

    @Test
    fun usingTheirLyricAsksFirst() {
        show(liriqoOn = true) { ProviderResult.Found(listOf(apple)) }
        waitForText("Apple Music · vía LiriQo")
        compose.onNodeWithText("Apple Music · vía LiriQo").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("lyrics_search_adopt").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("lyrics_search_adopt").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("lyrics_search_confirm_adopt").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("nothing applied before confirming", null, applied)
        compose.onNodeWithTag("lyrics_search_confirm_adopt").performClick()
        compose.waitUntil(5_000) { applied != null }
        assertEquals(text, applied!!.lines.map { it.text })
    }

    @Test
    fun liriqoOffIsNotAsked() {
        val calls = AtomicInteger()
        show(liriqoOn = false) { calls.incrementAndGet(); ProviderResult.NotFound }
        waitForText("Desactivado (Ajustes → Letras)")
        waitForText("1 versión")
        assertEquals(0, calls.get())
        assertTrue(compose.onAllNodesWithText("vía LiriQo", substring = true).fetchSemanticsNodes().isEmpty())
    }
}
