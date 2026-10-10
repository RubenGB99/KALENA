package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.lyrics.LyricsFixtures.mine
import com.rubengb.kalena.data.lyrics.LyricsFixtures.song
import com.rubengb.kalena.data.lyrics.LyricsFixtures.version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CandidateCheckTest {
    private val text = listOf("cuando la noche cae", "y las luces se van", "me quedo aquí contigo", "hasta que salga el sol")

    @Test
    fun theLevelIsMeasuredNotTakenFromTheLabel() {
        // Says «word» but has no word times.
        val lineOnly = version(text, withWords = false).copy(declaredSync = "word")
        assertEquals(SyncLevel.LINE, CandidateCheck.check(lineOnly, song).level)
        assertEquals(SyncLevel.WORD, CandidateCheck.check(version(text), song).level)
        assertEquals(SyncLevel.SYLLABLE, CandidateCheck.check(version(text, syllables = true), song).level)
        // Only one line of four with word times: still a version by lines.
        val few = version(text, withWords = false).let { v -> v.copy(lines = listOf(LyricsFixtures.versionLine(text[0], 10_000)) + v.lines.drop(1)) }
        assertEquals(SyncLevel.LINE, CandidateCheck.check(few, song).level)
    }

    @Test
    fun brokenTimesAreNotUsable() {
        val disorder = version(text, starts = listOf(10_000, 9_000, 18_000, 22_000))
        assertFalse(CandidateCheck.check(disorder, song).lineTimesUsable)
        val pastTheEnd = version(text, starts = listOf(10_000, 14_000, 18_000, 260_000))
        assertFalse(CandidateCheck.check(pastTheEnd, song).lineTimesUsable)
        val sameInstant = version(text, starts = listOf(0, 0, 0, 0))
        assertFalse(CandidateCheck.check(sameInstant, song).lineTimesUsable)
        val tooFew = version(text.take(2))
        assertFalse(CandidateCheck.check(tooFew, song).lineTimesUsable)
        assertTrue(CandidateCheck.check(version(text), song).lineTimesUsable)
    }

    @Test
    fun brokenWordTimesLeaveOnlyTheLineTimes() {
        val v = version(text).let { c ->
            val l = c.lines[1]
            c.copy(lines = c.lines.toMutableList().also { it[1] = l.copy(pieces = l.pieces.reversed()) })
        }
        val checked = CandidateCheck.check(v, song)
        assertTrue(checked.lineTimesUsable)
        assertFalse(checked.wordTimesUsable)
    }

    @Test
    fun otherSongsAndOtherVersionsAreMarked() {
        assertTrue(CandidateCheck.check(version(text), song).sameRecording)
        assertTrue(CandidateCheck.check(version(text, durationMs = 201_900), song).sameRecording)
        val longer = CandidateCheck.check(version(text, durationMs = 240_000), song)
        assertFalse(longer.sameRecording)
        assertTrue(longer.warnings.single().contains("4:00"))
        assertFalse(CandidateCheck.check(version(text, title = "Otra Canción"), song).sameRecording)
        assertFalse(CandidateCheck.check(version(text, artist = "Otro Grupo"), song).sameRecording)
        // «(Remastered)» and accents are not another song.
        assertTrue(CandidateCheck.check(version(text, title = "Cancion de prueba (Remastered)"), song).sameRecording)
    }

    @Test
    fun textMatchIsTheShareOfMyLinesInTheVersion() {
        val c = CandidateCheck.check(version(text), song, mine("Cuando la noche cae,", "Y las luces se van", "una línea mía", "Hasta que salga el sol"))
        assertEquals(0.75f, c.textMatch!!, 0.001f)
        assertNull(CandidateCheck.check(version(text), song).textMatch)
    }

    @Test
    fun rankingPutsRealTimesFirstAndAppleAmongEquals() {
        val kugou = CandidateCheck.check(version(text, origin = "kugou"), song)
        val apple = CandidateCheck.check(version(text), song)
        val lines = CandidateCheck.check(version(text, origin = "lrclib", withWords = false), song)
        val estimated = CandidateCheck.check(version(text, origin = "lrclib_wordsync"), song)
        val broken = CandidateCheck.check(version(text, starts = listOf(10_000, 9_000, 18_000, 22_000), origin = "qq_music"), song)
        val otherVersion = CandidateCheck.check(version(text, origin = "netease", durationMs = 260_000), song)
        val ranked = CandidateCheck.rank(listOf(broken, estimated, lines, otherVersion, kugou, apple))
        assertEquals(listOf(apple, kugou, lines, otherVersion, estimated, broken), ranked)
    }
}
