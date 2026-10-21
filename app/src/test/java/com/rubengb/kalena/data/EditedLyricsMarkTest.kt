package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.data.repository.LrcWriter
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Rubén, 20-oct: edited lyrics came back as they were. The mark Kalena keeps in Jellyfin must
 * recognise the edited lyrics however Jellyfin gives them back, and the copy kept there must
 * bring back the same words.
 */
class EditedLyricsMarkTest {
    private val timed = Lyrics(
        lines = listOf(
            LyricLine("Hola  mundo", 1_000, listOf(LyricCue(0, 4, 1_000, 1_400), LyricCue(6, 11, 1_500, 2_000)),
                background = LyricLine("ooh yeah", 1_800, emptyList())),
            LyricLine("", 2_500, emptyList()),
            LyricLine("Segunda línea", 3_000, emptyList()),
        ),
        sync = LyricsSync.WORD,
        source = "Jellyfin",
        edited = true,
    )

    @Test
    fun theMarkSurvivesTheTripThroughJellyfin() {
        val back = LrcParser.fromFile(LrcWriter.write(timed))!!
        assertEquals(LyricsRepository.wordsMark(timed), LyricsRepository.wordsMark(back))
    }

    @Test
    fun plainLyricsToo() {
        val plain = Lyrics(listOf(LyricLine("Uno dos", null, emptyList()), LyricLine("tres", null, emptyList())), LyricsSync.NONE, "Jellyfin", edited = true)
        val back = LrcParser.fromFile(LrcWriter.write(plain))!!
        assertEquals(LyricsRepository.wordsMark(plain), LyricsRepository.wordsMark(back))
    }

    @Test
    fun otherWordsAreOtherLyrics() {
        val changed = timed.copy(lines = timed.lines.map { it.copy(text = it.text.replace("Segunda", "Primera")) })
        assertNotEquals(LyricsRepository.wordsMark(timed), LyricsRepository.wordsMark(changed))
    }

    @Test
    fun spacesAndBlankLinesDoNotMatter() {
        val spaced = timed.copy(lines = timed.lines.filter { it.text.isNotBlank() }.map { it.copy(text = " " + it.text.replace("  ", " ") + " ") })
        assertEquals(LyricsRepository.wordsMark(timed), LyricsRepository.wordsMark(spaced))
    }
}
