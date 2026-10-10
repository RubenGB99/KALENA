package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.lyrics.LyricsFixtures.mine
import com.rubengb.kalena.data.lyrics.LyricsFixtures.song
import com.rubengb.kalena.data.lyrics.LyricsFixtures.version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSearchModelTest {
    private val text = listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo", "hasta que salga el sol")
    private val user = mine(*text.toTypedArray())

    private val apple = version(text)
    private val kugou = version(text, origin = "kugou", syllables = true, starts = listOf(10_120, 14_000, 18_300, 22_000))
    private val estimated = version(text, origin = "lrclib_wordsync")
    private val lrclibLines = version(text, origin = "lrclib", withWords = false)
    private val plain = LyricsCandidate(
        LyricsProvider.LRCLIB, LyricsOrigin.LRCLIB, "lrclib", null, "Canción de Prueba", "Artista Inventado", 200_000,
        text.map { CandidateLine(it, null, null, emptyList()) },
    )
    private val broken = version(text, origin = "qq_music", starts = listOf(10_000, 9_000, 18_000, 22_000))

    @Test
    fun eachProviderSaysWhatHappenedAndErrorsAreNotAbsence() {
        val searching = LyricsSearchModel.state(emptyMap(), liriqoOn = true, song, user)
        assertEquals(ProviderStatus.Searching, searching.providers[LyricsProvider.LRCLIB])
        assertEquals(ProviderStatus.Searching, searching.providers[LyricsProvider.LIRIQO])
        assertTrue(searching.searching)

        val done = LyricsSearchModel.state(
            mapOf(
                LyricsProvider.LRCLIB to ProviderResult.NotFound,
                LyricsProvider.LIRIQO to ProviderResult.Failed("LiriQo no responde (error 503)", 503),
            ),
            liriqoOn = true, song, user,
        )
        assertEquals(ProviderStatus.NothingFound, done.providers[LyricsProvider.LRCLIB])
        assertEquals(ProviderStatus.Failed("LiriQo no responde (error 503)", retryable = true), done.providers[LyricsProvider.LIRIQO])
        assertFalse(done.searching)
    }

    @Test
    fun liriqoOffIsNeverAsked() {
        val s = LyricsSearchModel.state(
            mapOf(LyricsProvider.LIRIQO to ProviderResult.Found(listOf(apple))),
            liriqoOn = false, song, user,
        )
        assertEquals(ProviderStatus.Off, s.providers[LyricsProvider.LIRIQO])
        assertTrue("its versions are not shown", s.all.isEmpty())
    }

    @Test
    fun versionsAreGroupedRealEstimatedTextOnlyAndBroken() {
        val s = LyricsSearchModel.state(
            mapOf(
                LyricsProvider.LRCLIB to ProviderResult.Found(listOf(plain, lrclibLines)),
                LyricsProvider.LIRIQO to ProviderResult.Found(listOf(broken, estimated, kugou, apple)),
            ),
            liriqoOn = true, song, user,
        )
        assertEquals(ProviderStatus.Found(2), s.providers[LyricsProvider.LRCLIB])
        assertEquals(listOf(apple, kugou, lrclibLines), s.real.map { it.candidate })
        assertEquals(listOf(estimated), s.estimated.map { it.candidate })
        assertEquals(listOf(plain), s.textOnly.map { it.candidate })
        assertEquals(listOf(broken), s.broken.map { it.candidate })
    }

    @Test
    fun labelsSayWhatTheVersionReallyHas() {
        val a = CandidateCheck.check(apple, song)
        val k = CandidateCheck.check(kugou, song)
        val e = CandidateCheck.check(estimated, song)
        assertEquals("Apple Music · vía LiriQo", LyricsSearchModel.sourceLabel(apple))
        assertEquals("LRCLIB", LyricsSearchModel.sourceLabel(lrclibLines))
        assertEquals("Palabra a palabra", LyricsSearchModel.levelLabel(a))
        assertEquals("Por línea", LyricsSearchModel.levelLabel(CandidateCheck.check(lrclibLines, song)))
        assertEquals("Solo texto", LyricsSearchModel.levelLabel(CandidateCheck.check(plain, song)))
        // Never presented as real.
        assertEquals("Palabras estimadas", LyricsSearchModel.levelLabel(e))
        assertTrue(LyricsSearchModel.estimatedNote(e)!!.contains("solo sus tiempos de línea"))
        assertNull(LyricsSearchModel.estimatedNote(a))
        // Syllables of the source, kept as words.
        assertTrue(LyricsSearchModel.syllableNote(k)!!.contains("no es karaoke por sílabas"))
        assertNull(LyricsSearchModel.syllableNote(a))
    }

    @Test
    fun comparisonShowsTheSameLineInTheOtherVersion() {
        val a = CandidateCheck.check(apple, song)
        val k = CandidateCheck.check(kugou, song)
        val lines = LyricsSearchModel.compare(a, k)
        assertEquals(4, lines.size)
        assertEquals(-120L, lines[0].differenceMs)
        assertTrue(!lines[0].far)
        assertEquals(-300L, lines[2].differenceMs)
        assertTrue("more than 0,15 s", lines[2].far)
        assertNull(LyricsSearchModel.compare(a, null).first().otherMs)
        assertEquals("+0,27", LyricsSearchModel.seconds(270))
        assertEquals("-0,12", LyricsSearchModel.seconds(-120))
        assertEquals("1:18.02", LyricsSearchModel.stamp(78_020))
    }

    @Test
    fun theSummaryInReviewIsHonest() {
        val words = TimingTransfer.transfer(user, CandidateCheck.check(apple, song, user))
        assertEquals(
            "Tiempos de Apple Music · vía LiriQo, palabra a palabra: 4 de 4 líneas. Aún no está guardado.",
            LyricsSearchModel.summary(words.report, "Apple Music · vía LiriQo"),
        )
        val est = TimingTransfer.transfer(user, CandidateCheck.check(estimated, song, user))
        val text = LyricsSearchModel.summary(est.report, "LRCLIB · vía LiriQo")
        assertTrue(text, text.contains("por línea") && text.contains("solo se han usado los tiempos de línea"))
        val partial = TimingTransfer.transfer(mine("cuando la noche cae", "una línea solo mía", "me quedo aquí contigo"), CandidateCheck.check(apple, song))
        assertTrue(LyricsSearchModel.summary(partial.report, "x").contains("1 línea sin tiempo"))
    }
}
