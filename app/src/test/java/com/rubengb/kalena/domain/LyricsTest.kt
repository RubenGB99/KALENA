package com.rubengb.kalena.domain

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.LyricDto
import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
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
    fun gluedWordCuesAreRespaced() {
        // What Jellyfin returns for "<..>Gemstones <..>in <..>the <..>teeth, <..>and": text without spaces.
        val text = "Gemstonesintheteeth,and"
        val lyrics = parse(
            """{"Lyrics":[{"Text":"$text","Start":10000000,"Cues":[
                {"Position":0,"EndPosition":9,"Start":10000000},
                {"Position":9,"EndPosition":11,"Start":11000000},
                {"Position":11,"EndPosition":14,"Start":12000000},
                {"Position":14,"EndPosition":19,"Start":13000000},
                {"Position":20,"EndPosition":23,"Start":14000000}]}]}"""
        )!!
        val line = lyrics.lines[0]
        assertEquals("Gemstones in the teeth, and", line.text)
        assertEquals(listOf("Gemstones", "in", "the", "teeth", "and"), line.cues.map { line.text.substring(it.startChar, it.endChar) })
        assertEquals(LyricsSync.WORD, lyrics.sync)
    }

    @Test
    fun properlySpacedCuesAreUntouched() {
        val lyrics = parse(
            """{"Lyrics":[{"Text":"Hola mundo","Start":10000000,"Cues":[
                {"Position":0,"EndPosition":5,"Start":10000000},
                {"Position":5,"EndPosition":10,"Start":15000000}]}]}"""
        )!!
        assertEquals("Hola mundo", lyrics.lines[0].text)
        assertEquals(5, lyrics.lines[0].cues[1].startChar)
    }

    @Test
    fun cjkLyricsAreNotRespaced() {
        val lyrics = parse(
            """{"Lyrics":[{"Text":"君の名は","Start":10000000,"Cues":[
                {"Position":0,"EndPosition":2,"Start":10000000},
                {"Position":2,"EndPosition":4,"Start":15000000}]}]}"""
        )!!
        assertEquals("君の名は", lyrics.lines[0].text)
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

    /** Rubén, 17-dic, «Treat People With Kindness»: a line in between that ended does not drop an older one still sung. */
    @Test fun heldLinesSkipALineThatAlreadyEnded() {
        // «Maybe…» sung until 9 s; «All together, now» ends at 6 s; «One more time» starts at 7 s.
        val ends = listOf<Long?>(9_000L, 6_000L, 10_000L)
        assertEquals(listOf(0), Lyrics.heldLines(ends, 2, 7_000L))
        assertEquals(0, Lyrics.heldFrom(ends, 2, 7_000L))
        assertEquals(listOf(0, 1), Lyrics.heldLines(ends, 2, 5_000L))
        assertEquals(emptyList<Int>(), Lyrics.heldLines(ends, 2, 9_500L))
        assertEquals(2, Lyrics.heldFrom(ends, 2, 9_500L))
    }

    /** 3.8.15: lyrics with a verse out of place no longer stop at it. */
    @Test fun linesOutOfOrderAreSungInOrder() {
        fun l(t: String, ms: Long?) = com.rubengb.kalena.domain.model.LyricLine(t, ms, emptyList())
        val raw = Lyrics(listOf(l("uno", 1_000), l("tres", 9_000), l("dos", 5_000), l("", null), l("cuatro", 12_000), l("cuatro bis", 12_000)), LyricsSync.LINE, "test")
        assertEquals("uno", raw.lines[raw.activeLineIndex(6_000)].text) // before: stuck on «uno» until «tres»
        val ok = raw.cleaned()
        assertEquals(listOf("uno", "dos", "", "tres", "cuatro", "cuatro bis"), ok.lines.map { it.text }) // the untimed line stays after «dos», as written
        assertEquals("dos", ok.lines[ok.activeLineIndex(6_000)].text)
        assertEquals("tres", ok.lines[ok.activeLineIndex(10_000)].text)
        // Same time: the order written is kept, the last one is the line being sung.
        assertEquals("cuatro bis", ok.lines[ok.activeLineIndex(12_500)].text)
        // Already in order: the very same lyrics (nothing copied).
        assert(ok.inTimeOrder() === ok)
        // An untimed line stays with the line before it.
        val untimed = Lyrics(listOf(l("b", 4_000), l("(b2)", null), l("a", 2_000)), LyricsSync.LINE, "t").inTimeOrder()
        assertEquals(listOf("a", "b", "(b2)"), untimed.lines.map { it.text })
        // …also after a line out of place (the review of 21-dic: it went with the latest one).
        val after = Lyrics(listOf(l("b", 4_000), l("a", 2_000), l("(a2)", null)), LyricsSync.LINE, "t").inTimeOrder()
        assertEquals(listOf("a", "(a2)", "b"), after.lines.map { it.text })
    }
}
