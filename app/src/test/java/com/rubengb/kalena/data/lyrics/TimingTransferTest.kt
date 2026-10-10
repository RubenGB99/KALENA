package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.lyrics.LyricsFixtures.mine
import com.rubengb.kalena.data.lyrics.LyricsFixtures.song
import com.rubengb.kalena.data.lyrics.LyricsFixtures.version
import com.rubengb.kalena.domain.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimingTransferTest {
    private fun transfer(user: List<LyricLine>, candidate: LyricsCandidate) =
        TimingTransfer.transfer(user, CandidateCheck.check(candidate, song, user))

    /** The whole point: my text is not touched, not a character. */
    private fun assertSameText(user: List<LyricLine>, result: TransferResult) {
        assertEquals(user.map { it.text }, result.lines.map { it.text })
    }

    @Test
    fun myTextStaysAndTakesTheWordTimes() {
        val user = mine("¡Cuando la NOCHE cae!", "y las luces... se van", "", "Me quedo aquí, contigo")
        val v = version(listOf("Cuando la noche cae", "Y las luces se van", "me quedo aqui contigo"))
        val r = transfer(user, v)
        assertSameText(user, r)
        val first = r.lines[0]
        assertEquals(v.lines[0].startMs, first.startMs)
        // One cue per word of MY text, at MY characters, with the version's times.
        assertEquals(listOf("¡Cuando", "la", "NOCHE", "cae!"), first.cues.map { user[0].text.substring(it.startChar, it.endChar) })
        assertEquals(v.lines[0].pieces.map { it.startMs }, first.cues.map { it.startMs })
        assertEquals(v.lines[0].pieces.map { it.endMs }, first.cues.map { it.endMs })
        // «luces...» keeps its dots; the blank line stays blank, without time.
        assertEquals(listOf("y", "las", "luces...", "se", "van"), r.lines[1].cues.map { user[1].text.substring(it.startChar, it.endChar) })
        assertNull(r.lines[2].startMs)
        assertEquals(3, r.report.wordLines)
        assertEquals(3, r.report.totalLines)
        assertEquals(LyricsOrigin.APPLE_MUSIC, r.report.origin)
    }

    @Test
    fun syllablesBecomeOneWordFromItsFirstPieceToItsLast() {
        val user = mine("cuando la noche cae", "y las luces se van", "me quedo aquí contigo")
        val v = version(listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo"), origin = "kugou", syllables = true)
        val r = transfer(user, v)
        assertSameText(user, r)
        val noche = r.lines[0].cues[2]
        val pieces = v.lines[0].pieces.filter { it.text.trim() in setOf("no", "che") }
        assertEquals(pieces.first().startMs, noche.startMs)
        assertEquals(pieces.last().endMs, noche.endMs)
        assertEquals(4, r.lines[0].cues.size)
        assertTrue(r.report.syllableWords > 0)
    }

    @Test
    fun repeatedChorusesTakeTheirTimesInOrder() {
        val chorus = "oh oh esta es la canción"
        val lines = listOf("primera estrofa aquí", chorus, "segunda estrofa distinta", chorus, "final de la canción", chorus)
        val v = version(lines)
        val r = transfer(mine(*lines.toTypedArray()), v)
        assertEquals(v.lines.map { it.startMs }, r.lines.map { it.startMs })
        assertTrue(r.report.ambiguous.isEmpty())
    }

    @Test
    fun aChorusThatCouldBeEitherOneGetsNoTime() {
        val chorus = "oh oh esta es la canción"
        // The version sings the chorus twice in a row; my lyric has it once: which one is mine?
        val v = version(listOf("primera estrofa aquí", chorus, chorus, "final distinto del todo"))
        val user = mine("primera estrofa aquí", chorus, "final distinto del todo")
        val r = transfer(user, v)
        assertSameText(user, r)
        assertEquals(v.lines[0].startMs, r.lines[0].startMs)
        assertNull("ambiguous: no time", r.lines[1].startMs)
        assertEquals(listOf(1), r.report.ambiguous)
        assertEquals(v.lines[3].startMs, r.lines[2].startMs)
    }

    @Test
    fun versionsThatSplitLinesDifferentlyStillMatch() {
        // Apple splits one of my lines in two (Ojitos Lindos had 76 lines for 38).
        val user = mine("cuando la noche cae y las luces se van", "me quedo aquí contigo")
        val v = version(listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo"))
        val r = transfer(user, v)
        assertSameText(user, r)
        assertEquals(9, r.lines[0].cues.size)
        assertEquals(v.lines[0].startMs, r.lines[0].startMs)
        assertEquals(v.lines[1].pieces.first().startMs, r.lines[0].cues[4].startMs)
        // And the other way round: my lyric splits a line of the version.
        val user2 = mine("cuando la noche cae", "y las luces se van")
        val v2 = version(listOf("cuando la noche cae y las luces se van", "me quedo aquí contigo", "hasta que salga el sol"))
        val r2 = transfer(user2, v2)
        assertEquals(v2.lines[0].pieces[4].startMs, r2.lines[1].startMs)
    }

    @Test
    fun estimatedWordTimesGiveOnlyLineTimes() {
        val lines = listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo")
        val v = version(lines, origin = "lrclib_wordsync")
        val r = transfer(mine(*lines.toTypedArray()), v)
        assertEquals(v.lines.map { it.startMs }, r.lines.map { it.startMs })
        assertTrue("no word times from an estimate", r.lines.all { it.cues.isEmpty() })
        assertTrue(r.report.estimatedWords)
        assertEquals(3, r.report.lineOnlyLines)
        assertEquals(LyricsOrigin.LRCLIB, r.report.origin)
    }

    @Test
    fun aLineWithOtherWordsKeepsOnlyItsLineTime() {
        val user = mine("cuando la noche cae", "y todas las luces se van", "me quedo aquí contigo")
        val v = version(listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo"))
        val r = transfer(user, v)
        assertSameText(user, r)
        assertEquals(v.lines[1].startMs, r.lines[1].startMs)
        assertTrue(r.lines[1].cues.isEmpty())
        assertEquals(2, r.report.wordLines)
        assertEquals(1, r.report.lineOnlyLines)
    }

    @Test
    fun linesTheVersionDoesNotHaveGetNoTime() {
        val user = mine("cuando la noche cae", "una línea que solo está en mi letra", "me quedo aquí contigo")
        val v = version(listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo"))
        val r = transfer(user, v)
        assertSameText(user, r)
        assertNull(r.lines[1].startMs)
        assertEquals(listOf(1), r.report.unmatched)
    }

    @Test
    fun aVersionByLinesGivesLineTimes() {
        val lines = listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo")
        val v = version(lines, origin = "lrclib", withWords = false)
        val r = transfer(mine("Cuando la noche cae", "Y las luces se van", "Me quedo aquí contigo"), v)
        assertEquals(v.lines.map { it.startMs }, r.lines.map { it.startMs })
        assertTrue(r.lines.all { it.cues.isEmpty() })
    }

    @Test
    fun parenthesesAndEchoesAreKept() {
        val user = mine("mi corazón (corazón)", "no te vayas (no no)", "quédate aquí")
        val v = version(listOf("Mi corazón (corazón)", "No te vayas (no, no)", "Quédate aquí"))
        val r = transfer(user, v)
        assertSameText(user, r)
        assertEquals(listOf("mi", "corazón", "(corazón)"), r.lines[0].cues.map { user[0].text.substring(it.startChar, it.endChar) })
        assertEquals(3, r.report.wordLines)
    }

    @Test
    fun timesNeverGoBackwards() {
        // A wrong match far away would put a line before the previous one: left without time.
        val user = mine("primera línea de la canción", "la segunda línea va aquí", "tercera línea distinta")
        val v = version(
            listOf("la segunda línea va aquí", "primera línea de la canción", "tercera línea distinta"),
            starts = listOf(10_000, 14_000, 18_000),
        )
        val r = transfer(user, v)
        assertSameText(user, r)
        val times = r.lines.mapNotNull { it.startMs }
        assertEquals(times.sorted(), times)
    }

    @Test
    fun adoptingTheirLyricUsesTheirTextExactly() {
        val v = version(listOf("Cuando la noche cae", "Y las luces se van", "Me quedo aquí contigo"))
        val r = TimingTransfer.adopt(CandidateCheck.check(v, song))
        assertEquals(v.lines.map { it.text }, r.lines.map { it.text })
        assertEquals(v.lines.map { it.startMs }, r.lines.map { it.startMs })
        assertEquals(3, r.report.wordLines)
    }
}
