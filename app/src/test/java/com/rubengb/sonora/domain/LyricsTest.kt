package com.rubengb.sonora.domain

import com.rubengb.sonora.data.jellyfin.JellyfinJson
import com.rubengb.sonora.data.jellyfin.dto.LyricDto
import com.rubengb.sonora.data.repository.LrcParser
import com.rubengb.sonora.domain.model.Lyrics
import com.rubengb.sonora.domain.model.LyricsSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTest {
    private fun parse(json: String) = Lyrics.fromJellyfin(JellyfinJson.instance.decodeFromString(LyricDto.serializer(), json))

    @Test
    fun plainLyricsAreNotSynced() {
        val lyrics = parse("""{"Metadata":{},"Lyrics":[{"Text":"Hola"},{"Text":"Mundo"}]}""")!!
        assertEquals(LyricsSync.NONE, lyrics.sync)
        assertEquals(-1, lyrics.activeLineIndex(5_000))
    }

    @Test
    fun lineSyncedLyrics() {
        // Start is in ticks (100 ns): 10 s = 100_000_000
        val lyrics = parse(
            """{"Lyrics":[{"Text":"Uno","Start":10000000},{"Text":"Dos","Start":50000000},{"Text":"Tres","Start":100000000}]}"""
        )!!
        assertEquals(LyricsSync.LINE, lyrics.sync)
        assertEquals(-1, lyrics.activeLineIndex(500))
        assertEquals(0, lyrics.activeLineIndex(1_000))
        assertEquals(1, lyrics.activeLineIndex(7_000))
        assertEquals(2, lyrics.activeLineIndex(60_000))
    }

    @Test
    fun singleCuePerLineIsStillLineSync() {
        val lyrics = parse(
            """{"Lyrics":[{"Text":"Hola mundo","Start":10000000,"Cues":[{"Position":0,"EndPosition":10,"Start":10000000,"End":20000000}]}]}"""
        )!!
        assertEquals(LyricsSync.LINE, lyrics.sync)
    }

    @Test
    fun wordSyncOnlyWithRealWordCues() {
        val lyrics = parse(
            """{"Lyrics":[{"Text":"Hola mundo","Start":10000000,"Cues":[
                {"Position":0,"EndPosition":4,"Start":10000000,"End":15000000},
                {"Position":5,"EndPosition":10,"Start":15000000,"End":20000000}]}]}"""
        )!!
        assertEquals(LyricsSync.WORD, lyrics.sync)
        assertEquals(2, lyrics.lines[0].cues.size)
        assertEquals(1_500, lyrics.lines[0].cues[1].startMs)
    }

    @Test
    fun emptyLyricsAreNull() {
        assertNull(parse("""{"Lyrics":[]}"""))
    }

    @Test
    fun lrcLineParsing() {
        val lrc = """
            [ar:Artist]
            [00:12.50]Primera línea
            [00:15.00][01:00.00]Estribillo
        """.trimIndent()
        val lyrics = LrcParser.parse(lrc, "LRCLIB")!!
        assertEquals(LyricsSync.LINE, lyrics.sync)
        assertEquals(3, lyrics.lines.size)
        assertEquals(12_500L, lyrics.lines[0].startMs)
        assertEquals("Estribillo", lyrics.lines[2].text)
        assertEquals(60_000L, lyrics.lines[2].startMs)
    }

    @Test
    fun enhancedLrcWordParsing() {
        val lyrics = LrcParser.parse("[00:01.00]<00:01.00>Hola <00:01.50>mundo", "test")!!
        assertEquals(LyricsSync.WORD, lyrics.sync)
        val line = lyrics.lines[0]
        assertEquals("Hola mundo", line.text)
        assertEquals("Hola ", line.text.substring(line.cues[0].startChar, line.cues[0].endChar))
        assertEquals("mundo", line.text.substring(line.cues[1].startChar, line.cues[1].endChar))
        assertEquals(1_500L, line.cues[1].startMs)
    }
}
