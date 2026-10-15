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
}
