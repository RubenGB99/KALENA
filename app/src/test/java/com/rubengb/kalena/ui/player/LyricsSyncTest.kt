package com.rubengb.kalena.ui.player

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** «Sincronizar letra» (3.6.8): every time moves, nothing before 0, and its wording. */
class LyricsSyncTest {
    private val lyrics = Lyrics(
        lines = listOf(
            LyricLine("We, we were lost", 1_000L, listOf(LyricCue(0, 3, 1_000L, 1_300L), LyricCue(4, 6, 1_300L, null)),
                background = LyricLine("(lost)", 1_500L, listOf(LyricCue(0, 6, 1_500L, 2_000L)))),
            LyricLine("", null, emptyList()),
            LyricLine("This walk of pain", 20_000L, emptyList()),
        ),
        sync = LyricsSync.WORD,
        source = "Prueba",
    )

    @Test fun everyTimeMovesAndNoneGoesBeforeTheStart() {
        val early = lyrics.shifted(-1_200L)
        assertEquals(0L, early.lines[0].startMs)
        assertEquals(listOf(0L, 100L), early.lines[0].cues.map { it.startMs })
        assertEquals(listOf(100L, null), early.lines[0].cues.map { it.endMs })
        assertEquals(300L, early.lines[0].background!!.startMs)
        assertEquals(null, early.lines[1].startMs)
        assertEquals(18_800L, early.lines[2].startMs)
        assertEquals(20_500L, lyrics.shifted(500L).lines[2].startMs)
        assertSame(lyrics, lyrics.shifted(0L))
    }

    @Test fun itSaysHowMuchAndWhichWay() {
        assertEquals("La letra va como viene", syncLabel(0L))
        assertEquals("La letra sale 0,5 s antes", syncLabel(-500L))
        assertEquals("La letra sale 1,2 s después", syncLabel(1_200L))
    }
}
