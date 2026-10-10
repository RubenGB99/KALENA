package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.lyrics.LyricsFixtures.mine
import com.rubengb.kalena.data.lyrics.LyricsFixtures.song
import com.rubengb.kalena.data.lyrics.LyricsFixtures.version
import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsFlowTest {
    private val text = listOf("Cuando la noche cae", "Y las luces se van", "Me quedo aquí contigo", "Hasta que salga el sol")

    private val apple = version(text)
    private val lrclibLines = version(text, origin = "lrclib", withWords = false)
    private val estimated = version(text, origin = "lrclib_wordsync")
    private val otherSong = version(listOf("Otra letra", "de otra canción", "que no es esta"), title = "Otra Canción", artist = "Otro Artista", durationMs = 150_000)

    /** KuGou: the same words as Apple Music, all a bit later; the third line much later. */
    private fun kugou(): LyricsCandidate {
        val base = version(text, origin = "kugou")
        return base.copy(
            lines = base.lines.mapIndexed { i, l ->
                val shift = if (i == 2) 600L else 50L
                l.copy(startMs = l.startMs!! + shift, pieces = l.pieces.map { p -> p.copy(startMs = p.startMs + shift, endMs = p.endMs?.plus(shift)) })
            },
        )
    }

    private fun results(lrclib: ProviderResult?, liriqo: ProviderResult?) =
        mapOf(LyricsProvider.LRCLIB to lrclib, LyricsProvider.LIRIQO to liriqo)

    @Test
    fun theSameTextIsOneCardWithItsSourcesAndTheRightSongComesFirst() {
        val r = results(ProviderResult.Found(listOf(lrclibLines, otherSong)), ProviderResult.Found(listOf(apple)))
        val versions = LyricsFlow.textVersions(r, liriqoOn = true, song, emptyList())
        assertEquals(2, versions.size)
        val first = versions[0]
        // Apple Music and LRCLIB have the same text: one card, both sources.
        assertEquals(LyricsOrigin.APPLE_MUSIC, first.checked.candidate.origin)
        assertEquals(listOf(LyricsOrigin.LRCLIB), first.same.map { it.candidate.origin })
        assertTrue(first.has(LyricsProvider.LRCLIB) && first.has(LyricsProvider.LIRIQO))
        assertEquals(100, first.score)
        assertTrue("another song scores low: ${versions[1].score}", versions[1].score < 50)
    }

    @Test
    fun liriqoOffGivesNoVersionsAndARowThatSaysSo() {
        val r = results(ProviderResult.Found(listOf(lrclibLines)), ProviderResult.Found(listOf(apple)))
        val versions = LyricsFlow.textVersions(r, liriqoOn = false, song, emptyList())
        assertEquals(listOf(LyricsOrigin.LRCLIB), versions.map { it.checked.candidate.origin })
        val rows = LyricsFlow.syncRows(r, liriqoOn = false, song, mine(*text.toTypedArray()))
        assertEquals(SyncRowStatus.OFF, rows.first { it.provider == LyricsProvider.LIRIQO }.status)
        assertEquals(SyncRowStatus.LINES, rows.first { it.provider == LyricsProvider.LRCLIB }.status)
    }

    @Test
    fun eachSourceSaysWhatItHas() {
        val lines = mine(*text.toTypedArray())
        val searching = LyricsFlow.syncRows(results(null, null), liriqoOn = true, song, lines)
        assertEquals(listOf("Apple Music", "KuGou", "QQ Music", "LRCLIB"), searching.map { it.name })
        assertTrue(searching.all { it.status == SyncRowStatus.SEARCHING })

        val done = LyricsFlow.syncRows(results(ProviderResult.NotFound, ProviderResult.Found(listOf(apple, estimated))), liriqoOn = true, song, lines)
        assertEquals(SyncRowStatus.WORDS, done.first { it.name == "Apple Music" }.status)
        assertEquals(SyncRowStatus.NOT_FOUND, done.first { it.name == "KuGou" }.status)
        assertEquals(SyncRowStatus.ESTIMATED, done.first { it.name == "LRCLIB (vía LiriQo)" }.status)
        assertEquals(SyncRowStatus.NOT_FOUND, done.first { it.name == "LRCLIB" }.status)

        val failed = LyricsFlow.syncRows(results(ProviderResult.NotFound, ProviderResult.Failed("x", 503)), liriqoOn = true, song, lines)
        assertEquals(SyncRowStatus.FAILED, failed.first { it.provider == LyricsProvider.LIRIQO }.status)
    }

    @Test
    fun theBestKeepsMyTextAndPrefersRealWords() {
        // My lyric, with my own punctuation and capitals: never changed.
        val lines = mine("¡Cuando la noche cae!", "y las luces se van", "Me quedo aquí, contigo", "hasta que salga el sol")
        val best = LyricsFlow.best(results(ProviderResult.Found(listOf(lrclibLines)), ProviderResult.Found(listOf(estimated, apple))), true, song, lines)
        assertNotNull(best)
        best!!
        assertEquals(LyricsOrigin.APPLE_MUSIC, best.checked.candidate.origin)
        assertEquals(lines.map { it.text }, best.transfer.lines.map { it.text })
        assertEquals(100, best.coverage)
        assertEquals(18, best.timedWords)
        assertEquals("Sincronización por palabra", LyricsFlow.syncText(best))
        assertEquals(AiNeed.NONE, LyricsFlow.aiNeed(best.transfer.lines))
    }

    @Test
    fun onlyLinesLeavesTheWordsForTheAi() {
        val lines = mine(*text.toTypedArray())
        val best = LyricsFlow.best(results(ProviderResult.Found(listOf(lrclibLines)), ProviderResult.Found(listOf(estimated))), true, song, lines)!!
        // The estimated words are never used: line times only.
        assertTrue(best.transfer.lines.all { it.startMs != null && it.cues.isEmpty() })
        assertEquals(AiNeed.WORDS_IN_LINES, LyricsFlow.aiNeed(best.transfer.lines))
        assertEquals(AiNeed.FULL, LyricsFlow.aiNeed(lines))
        assertNull(LyricsFlow.best(results(ProviderResult.NotFound, ProviderResult.NotFound), true, song, lines))
    }

    @Test
    fun twoSourcesAreComparedWordByWord() {
        val lines = mine(*text.toTypedArray())
        val best = LyricsFlow.best(results(ProviderResult.NotFound, ProviderResult.Found(listOf(kugou(), apple))), true, song, lines)!!
        assertEquals(LyricsOrigin.APPLE_MUSIC, best.checked.candidate.origin)
        assertEquals(LyricsOrigin.KUGOU, best.comparedWith?.candidate?.origin)
        // Line 3 (4 words) is 0,6 s apart; the rest within 0,15 s.
        assertEquals(4, best.disagreements.size)
        assertTrue(best.disagreements.all { it.line == 2 && it.differenceMs == -600L })
        assertEquals(14, best.agreed)
        assertEquals(setOf(2), LyricsFlow.doubtfulLines(best.disagreements))
        assertEquals(AiNeed.REFINE_WORDS, LyricsFlow.aiNeed(best.transfer.lines, best.disagreements))
        assertEquals("Coincide con KuGou · vía LiriQo en 14 palabras; en 4 no coinciden.", LyricsFlow.agreementText(best))
    }

    @Test
    fun aLineWithOneWordCountsAsWordByWord() {
        val one = LyricLine("Hola", 1_000, listOf(LyricCue(0, 4, 1_000, null)))
        val two = LyricLine("Hola amigo", 2_000, listOf(LyricCue(0, 5, 2_000, null), LyricCue(5, 10, 2_400, null)))
        assertEquals(AiNeed.NONE, LyricsFlow.aiNeed(listOf(one, two, LyricLine("", 3_000, emptyList()))))
    }
}
