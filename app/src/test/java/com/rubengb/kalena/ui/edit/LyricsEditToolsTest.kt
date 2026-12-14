package com.rubengb.kalena.ui.edit

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.LyricsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 3.6.80: more ways to have the lyrics in «Editar letra» (Jorge, 14-dic). */
class LyricsEditToolsTest {

    private fun line(text: String, ms: Long?) = LyricLine(text, ms, emptyList())

    @Test
    fun aNewLineGoesHalfwayToTheNext() {
        val entries = mutableListOf(EditLine(line("Uno", 1_000)), EditLine(line("Dos", 5_000)))
        val at = EditLine.insertAfter(entries, 0, timed = true)
        assertEquals(1, at)
        assertEquals(3_000L, entries[1].line.startMs)
        assertEquals("", entries[1].line.text)
    }

    @Test
    fun aNewLineGoesAfterTheBackgroundVocalsAndAtTheEndTwoSecondsLater() {
        val entries = mutableListOf(EditLine(line("Uno", 1_000)), EditLine(line("(coro)", 1_200), coro = true))
        val at = EditLine.insertAfter(entries, 0, timed = true)
        assertEquals(2, at)
        assertEquals(3_000L, entries[2].line.startMs)
    }

    @Test
    fun untimedLyricsGetNoTime() {
        val entries = mutableListOf(EditLine(line("Uno", null)))
        EditLine.insertAfter(entries, 0, timed = false)
        assertNull(entries[1].line.startMs)
    }

    @Test
    fun tappingTimesTheLinesAndTheirBackgroundVocals() {
        val l = LyricLine("Uno", null, emptyList(), background = line("(eh)", null))
        val t = tappedLyrics(listOf(l.retimed(4_200)))
        assertEquals(LyricsSync.LINE, t.sync)
        assertEquals(4_200L, t.lines[0].startMs)
        assertEquals(4_200L, t.lines[0].background?.startMs)
    }

    @Test
    fun pastedTextWithOrWithoutTimes() {
        assertEquals(LyricsSync.LINE, LrcParser.fromFile("[00:01.00]Hola\n[00:03.50]Adiós")?.sync)
        assertEquals(LyricsSync.NONE, LrcParser.fromFile("Hola\nAdiós")?.sync)
        assertNull(LrcParser.fromFile("  \n "))
    }
}
