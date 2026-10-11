package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.data.repository.LrcWriter
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.ui.edit.EditLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.17.1: background vocals marked as a line in parentheses, saved and read back. */
class BackgroundVocalsTest {

    @Test
    fun onlyLinesWhollyInParenthesesAreBackgroundVocals() {
        assertTrue(Lyrics.isBackgroundText("(ooh, ooh)"))
        assertTrue(Lyrics.isBackgroundText(" (every day) "))
        assertTrue(Lyrics.isBackgroundText("(ooh) (aah)"))
        assertFalse(Lyrics.isBackgroundText("(I) want you (now)"))
        assertFalse(Lyrics.isBackgroundText("I want you (now)"))
        assertFalse(Lyrics.isBackgroundText("(Chorus)"))
        assertFalse(Lyrics.isBackgroundText("(Coro x2)"))
        assertFalse(Lyrics.isBackgroundText("()"))
    }

    @Test
    fun aLineInParenthesesGoesUnderTheLineAbove() {
        val lrc = """
            [00:01.00]Every day
            [00:02.50](every day)
            [00:04.00]Next line
        """.trimIndent()
        val lyrics = LrcParser.parse(lrc, "Jellyfin")!!.cleaned()
        assertEquals(2, lyrics.lines.size)
        assertEquals("(every day)", lyrics.lines[0].background?.text)
        assertEquals(2_500L, lyrics.lines[0].background?.startMs)
        assertNull(lyrics.lines[1].background)
    }

    @Test
    fun theFirstLineAndSectionNamesStayLines() {
        val lrc = """
            [00:01.00](ooh)
            [00:02.00](Chorus)
            [00:03.00]Sung
        """.trimIndent()
        val lyrics = LrcParser.parse(lrc, "Jellyfin")!!.cleaned()
        assertEquals(3, lyrics.lines.size)
        assertTrue(lyrics.lines.none { it.background != null })
    }

    @Test
    fun backgroundVocalsAreSavedAndReadBack() {
        val lrc = "[00:01.00]<00:01.00>Every <00:01.50>day<00:02.00>\n[00:04.00]<00:04.00>Next<00:04.50>\n"
        val main = LrcParser.parse(lrc, "Jellyfin")!!
        // Background vocals as LyricsPlus gives them: their own words and times, maybe without parentheses.
        val back = LrcParser.parse("[00:02.20]<00:02.20>every <00:02.60>day<00:03.00>", "x")!!.lines[0]
        val lyrics = main.copy(lines = listOf(main.lines[0].copy(background = back), main.lines[1]))

        val written = LrcWriter.write(lyrics)
        assertTrue(written, written.contains("[00:02.20]<00:02.20>(every <00:02.60>day)<00:03.00>"))

        val read = LrcParser.parse(written, "Jellyfin")!!.cleaned()
        assertEquals(2, read.lines.size)
        val readBack = read.lines[0].background
        assertNotNull(readBack)
        assertEquals("(every day)", readBack!!.text)
        assertEquals(listOf(2_200L, 2_600L), readBack.cues.map { it.startMs })
    }

    @Test
    fun backgroundVocalsWithoutTimesGoRightAfterTheirLine() {
        val main = LrcParser.parse("[00:01.00]Hello\n[00:05.00]Bye", "Jellyfin")!!
        val back = main.lines[0].copy(text = "ooh", startMs = null, cues = emptyList())
        val written = LrcWriter.write(main.copy(lines = listOf(main.lines[0].copy(background = back), main.lines[1])))
        assertTrue(written, written.contains("[00:01.01](ooh)"))
        assertEquals("(ooh)", LrcParser.parse(written, "Jellyfin")!!.cleaned().lines[0].background?.text)
    }

    @Test
    fun theEditorMarksAndUnmarksBackgroundVocals() {
        val lyrics = LrcParser.parse("[00:01.00]Every day\n[00:02.50]every day\n[00:04.00]Next", "Jellyfin")!!
        val entries = EditLine.flatten(lyrics.lines).toMutableList()
        assertFalse("the first line has no line above", EditLine.canBeCoro(entries, 0))
        assertTrue(EditLine.canBeCoro(entries, 1))

        EditLine.toggleCoro(entries, 1)
        assertTrue(entries[1].coro)
        assertEquals("(every day)", entries[1].line.text)
        // Under a line that already has background vocals: no.
        assertFalse(EditLine.canBeCoro(entries, 2))
        val folded = EditLine.fold(entries)
        assertEquals(2, folded.size)
        assertEquals("(every day)", folded[0].background?.text)
        assertEquals(entries, EditLine.flatten(folded))

        EditLine.toggleCoro(entries, 1)
        assertFalse(entries[1].coro)
        assertEquals("every day", entries[1].line.text)

        // Deleting the line above: the background vocals become a line.
        EditLine.toggleCoro(entries, 1)
        entries.removeAt(0)
        EditLine.normalize(entries)
        assertFalse(entries[0].coro)
    }
}
