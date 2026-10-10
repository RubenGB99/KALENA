package com.rubengb.kalena

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rubengb.kalena.data.lyrics.AiNeed
import com.rubengb.kalena.data.lyrics.BestSync
import com.rubengb.kalena.data.lyrics.CandidateLine
import com.rubengb.kalena.data.lyrics.LyricsCandidate
import com.rubengb.kalena.data.lyrics.LyricsFlow
import com.rubengb.kalena.data.lyrics.LyricsOrigin
import com.rubengb.kalena.data.lyrics.LyricsProvider
import com.rubengb.kalena.data.lyrics.LyricsSources
import com.rubengb.kalena.data.lyrics.ProviderResult
import com.rubengb.kalena.data.lyrics.TimedPiece
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.edit.FindLyricsScreen
import com.rubengb.kalena.ui.edit.FindSyncScreen
import com.rubengb.kalena.ui.edit.KaraokeActions
import com.rubengb.kalena.ui.edit.KaraokeFinal
import com.rubengb.kalena.ui.edit.LyricsAiScreen
import com.rubengb.kalena.ui.edit.LyricsChoice
import com.rubengb.kalena.ui.edit.LyricsEmpty
import com.rubengb.kalena.ui.edit.LyricsPreviewScreen
import com.rubengb.kalena.ui.edit.LyricsSearch
import com.rubengb.kalena.ui.edit.provenanceOf
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.SonoraTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

/**
 * The guided lyrics editor with invented lyrics and fake sources (no network): «Buscar letra»
 * (asking about LiriQo once), the preview, «Buscar sincronización» with its best result, the AI's
 * proposal when only line times were found and the final karaoke. Screenshots of each step.
 */
@RunWith(AndroidJUnit4::class)
class LyricsGuideTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val container get() = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as KalenaApp).container

    private val song = Song(
        id = "guia1", title = "Canción de Prueba", artists = listOf(ArtistRef("a1", "Artista Inventado")), albumArtist = null,
        album = "Álbum Inventado", albumId = null, durationMs = 200_000, trackNumber = null, discNumber = null, year = 2024, artwork = null,
        isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = false,
    )
    private val text = listOf("Cuando la noche cae", "Y las luces se van", "Me quedo aquí contigo", "Hasta que salga el sol")

    private fun line(t: String, start: Long, words: Boolean, shift: Long = 0): CandidateLine {
        var at = start + shift
        val pieces = if (!words) emptyList() else t.split(" ").mapIndexed { k, w ->
            val d = 150L + (w.length * 37L + k * 113L) % 600L
            TimedPiece("$w ", at, at + d).also { at += d + 20 }
        }
        return CandidateLine(t, start + shift, null, pieces)
    }

    private fun version(origin: String, provider: LyricsProvider, words: Boolean, shift: (Int) -> Long = { 0 }) = LyricsCandidate(
        provider, LyricsOrigin.of(origin), origin, if (words) "word" else "line", song.title, "Artista Inventado", 200_000,
        text.mapIndexed { i, t -> line(t, 10_000L + i * 4_000L, words, shift(i)) },
    )

    private val apple = version("amlyrics_kpoe/apple", LyricsProvider.LIRIQO, words = true)
    private val kugou = version("kugou", LyricsProvider.LIRIQO, words = true) { if (it == 2) 600 else 40 }
    private val lrclib = version("lrclib", LyricsProvider.LRCLIB, words = false)

    private fun shot(name: String) {
        compose.mainClock.advanceTimeBy(800)
        Thread.sleep(600)
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("screencap -p /data/local/tmp/sonora_lyrics_guide_$name.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes() }
        Log.i("SonoraE2E", "lyrics guide $name captured")
    }

    private fun waitForTag(tag: String) = compose.waitUntil(10_000) { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun waitForText(t: String) = compose.waitUntil(10_000) { compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun findTheLyricChooseItAndFindItsTimes() {
        val liriqoCalls = AtomicInteger()
        val answer = androidx.compose.runtime.mutableStateOf<Boolean?>(null)
        var opened: LyricsChoice? = null
        val sources = LyricsSources(lrclib = { ProviderResult.Found(listOf(lrclib)) }, liriqo = { liriqoCalls.incrementAndGet(); ProviderResult.Found(listOf(kugou, apple)) })
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme {
                    val scope = rememberCoroutineScope()
                    val search = androidx.compose.runtime.remember { LyricsSearch(sources, scope) }
                    FindLyricsScreen(
                        song = song, current = emptyList(), currentSource = null, search = search,
                        liriqoOn = answer.value == true, askLiriqoFirst = answer.value == null, onLiriqoAnswer = { answer.value = it },
                        onOpen = { opened = it }, onWrite = {}, onClose = {},
                    )
                }
            }
        }
        // LiriQo is asked about once, before anything is sent to it.
        waitForTag("guide_liriqo_yes")
        assertEquals(0, liriqoCalls.get())
        shot("1_liriqo")
        compose.onNodeWithTag("guide_liriqo_yes").performClick()
        waitForText("Apple Music")
        shot("2_versions")
        assertEquals(true, answer.value)
        assertEquals(1, liriqoCalls.get())
        // The same text from three sources: one card.
        assertEquals(1, compose.onAllNodesWithTag("guide_version").fetchSemanticsNodes().size)
        compose.onNodeWithTag("guide_version").performClick()
        compose.waitUntil(5_000) { opened != null }
        assertEquals(text, opened!!.lines.map { it.text })
    }

    @Test
    fun previewSyncAndTheBestResult() {
        val choice = LyricsChoice(song.title, song.artistLine, listOf("Apple Music · vía LiriQo", "LRCLIB"), "Palabras", text.map { LyricLine(it, null, emptyList()) })
        val step = androidx.compose.runtime.mutableIntStateOf(0)
        var best: BestSync? = null
        val sources = LyricsSources(lrclib = { ProviderResult.Found(listOf(lrclib)) }, liriqo = { ProviderResult.Found(listOf(kugou, apple)) })
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme {
                    val scope = rememberCoroutineScope()
                    val search = androidx.compose.runtime.remember { LyricsSearch(sources, scope) }
                    if (step.intValue == 0) {
                        LyricsPreviewScreen(song, choice, onUse = { step.intValue = 1 }, onOther = {})
                    } else {
                        FindSyncScreen(
                            song = song, lines = choice.lines, search = search, liriqoOn = true, onTurnOnLiriqo = {},
                            onUse = { best = it }, onOthers = {}, onAi = {}, onManual = {}, onClose = {},
                        )
                    }
                }
            }
        }
        waitForTag("guide_use_lyrics")
        shot("3_preview")
        compose.onNodeWithTag("guide_use_lyrics").performClick()
        waitForTag("guide_best")
        waitForText("Encontrada · Palabras")
        compose.onNodeWithText("no coinciden", substring = true).assertExists()
        shot("4_sync")
        compose.onNodeWithTag("guide_use_best").performClick()
        compose.waitUntil(5_000) { best != null }
        val b = best!!
        assertEquals(LyricsOrigin.APPLE_MUSIC, b.checked.candidate.origin)
        assertEquals(text, b.transfer.lines.map { it.text })
        assertTrue(b.transfer.lines.all { it.cues.isNotEmpty() })
        assertEquals(LyricsOrigin.KUGOU, b.comparedWith?.candidate?.origin)
    }

    @Test
    fun onlyLineTimesOfferTheAiAndTheKaraokeShowsWhereTheyCameFrom() {
        val lines = text.mapIndexed { i, t -> LyricLine(t, 10_000L + i * 4_000L, emptyList()) }
        val b = LyricsFlow.best(
            mapOf(LyricsProvider.LRCLIB to ProviderResult.NotFound, LyricsProvider.LIRIQO to ProviderResult.Found(listOf(apple, kugou))),
            true, song, text.map { LyricLine(it, null, emptyList()) },
        )!!
        val step = androidx.compose.runtime.mutableIntStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container) {
                SonoraTheme {
                    when (step.intValue) {
                        0 -> LyricsAiScreen(song, lines, AiNeed.WORDS_IN_LINES, "LRCLIB", onApply = {}, onSkip = {}, onClose = {})
                        1 -> KaraokeFinal(
                            song = song,
                            lines = b.transfer.lines,
                            doubtful = LyricsFlow.doubtfulLines(b.disagreements),
                            provenance = provenanceOf(b),
                            source = null,
                            changed = true,
                            actions = KaraokeActions({}, {}, {}, {}, null, {}),
                        )
                        else -> LyricsEmpty(onFind = {}, onWrite = {})
                    }
                }
            }
        }
        waitForTag("guide_ai_start")
        compose.onNodeWithText("Los tiempos de línea vienen de LRCLIB", substring = true).assertExists()
        shot("5_ai")
        step.intValue = 1
        waitForTag("lyrics_karaoke")
        compose.onNodeWithText("Dudosa").assertExists()
        shot("6_karaoke")
        compose.onNodeWithTag("karaoke_times").performClick()
        shot("7_karaoke_times")
        step.intValue = 2
        waitForTag("lyrics_find")
        shot("8_empty")
    }
}
