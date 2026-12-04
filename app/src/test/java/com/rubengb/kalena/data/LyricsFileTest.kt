package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.data.repository.LrcWriter
import com.rubengb.kalena.domain.model.LyricsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** «Subir archivo de letra» (Rubén, 14-oct): what a lyrics file from the device becomes. */
class LyricsFileTest {

    @Test
    fun anLrcKeepsItsTimesAndIgnoresItsHeader() {
        val file = "﻿[ti:Al golpito]\n[ar:Quevedo]\n[00:12.30]Primera línea\n[00:15.00]Segunda línea\n"
        val lyrics = LrcParser.fromFile(file)!!
        assertEquals(LyricsSync.LINE, lyrics.sync)
        assertEquals(listOf("Primera línea", "Segunda línea"), lyrics.lines.map { it.text })
        assertEquals(listOf(12_300L, 15_000L), lyrics.lines.map { it.startMs })
    }

    @Test
    fun wordTimesSurviveTheWayToJellyfin() {
        val file = "[00:01.00]<00:01.00>Hola <00:01.50>mundo\n[00:03.00]<00:03.00>Adiós <00:03.40>ya\n"
        val lyrics = LrcParser.fromFile(file)!!
        assertEquals(LyricsSync.WORD, lyrics.sync)
        val again = LrcParser.parse(LrcWriter.write(lyrics), "Jellyfin")!!
        assertEquals(lyrics.lines.map { it.text to it.startMs }, again.lines.map { it.text to it.startMs })
        assertEquals(LyricsSync.WORD, again.sync)
    }

    @Test
    fun plainTextIsLyricsWithoutTimes() {
        val lyrics = LrcParser.fromFile("Una línea\nOtra línea\n")!!
        assertEquals(LyricsSync.NONE, lyrics.sync)
        assertEquals(listOf("Una línea", "Otra línea"), lyrics.lines.map { it.text })
    }

    @Test
    fun anEmptyFileIsNoLyrics() {
        assertNull(LrcParser.fromFile("﻿ \n\n"))
    }

    /**
     * 3.6.11 (Jorge, 4-dic): Kalena's own copy of lyrics edited by hand keeps the syllables (written
     * piece by piece), so another device shows them by syllables too; Jellyfin's file keeps words.
     */
    @Test
    fun syllablesSurviveKalenasOwnCopy() {
        val lrc = "[00:01.00]<00:01.00>Ca<00:01.20>sa<00:01.40>blan<00:01.60>ca <00:02.00>te <00:02.40>a<00:02.60>do<00:02.80>ra<00:03.00>ré<00:03.50>\n"
        val lyrics = LrcParser.fromFile(lrc)!!
        assertEquals(true, lyrics.syllables)
        val kept = LrcParser.fromFile(LrcWriter.write(lyrics, keepSyllables = true))!!
        assertEquals(true, kept.syllables)
        assertEquals(lyrics.lines.map { it.text }, kept.lines.map { it.text })
        assertEquals(lyrics.lines.first().cues.map { it.startMs }, kept.lines.first().cues.map { it.startMs })
        // Jellyfin's file: whole words, as before.
        val file = LrcParser.fromFile(LrcWriter.write(lyrics))!!
        assertEquals(false, file.syllables)
        assertEquals(listOf(1000L, 2000L, 2400L), file.lines.first().cues.map { it.startMs })
    }
}
