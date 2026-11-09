package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.data.repository.LrcWriter
import com.rubengb.kalena.data.repository.OnlineLyrics
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineLyricsTest {

    /** LyricsPlus answer (V2), made up: syllables, background vocals and the song it chose. */
    private val lyricsPlus = """
        {"type":"Word","metadata":{"source":"Apple"},
         "lyrics":[
          {"time":1000,"duration":2000,"text":"Hello there","syllabus":[
             {"time":1000,"duration":300,"text":"Hel"},{"time":1300,"duration":400,"text":"lo "},
             {"time":1800,"duration":900,"text":"there"}]},
          {"time":4000,"duration":2500,"text":"Every day (every day)","syllabus":[
             {"time":4000,"duration":200,"text":"Ev"},{"time":4200,"duration":200,"text":"ery "},
             {"time":4500,"duration":800,"text":"day "},
             {"time":5600,"duration":400,"text":"(every ","isBackground":true},
             {"time":6000,"duration":500,"text":"day)","isBackground":true}]}
         ],
         "processingTime":{"selectedSongMetadata":{"title":"Hello There","artist":"Someone","duration":180.4}}}
    """.trimIndent()

    @Test
    fun lyricsPlusKeepsSyllablesAndBackgroundVocals() {
        val parsed = OnlineLyrics.parseLyricsPlus(Json.parseToJsonElement(lyricsPlus).jsonObject)!!
        val l = parsed.lyrics
        assertEquals(LyricsSync.WORD, l.sync)
        assertTrue(l.syllables)
        assertEquals(Lyrics.SYLLABLE_LEVEL, l.level)
        assertEquals("Apple Music · LyricsPlus", l.source)
        assertEquals("Hello there", l.lines[0].text)
        assertEquals(listOf("Hel", "lo", "there"), l.lines[0].cues.map { l.lines[0].text.substring(it.startChar, it.endChar) })
        assertEquals(1300L, l.lines[0].cues[1].startMs)
        assertEquals(1700L, l.lines[0].cues[1].endMs)
        // Background vocals apart, with their own times; not in the main text.
        assertEquals("Every day", l.lines[1].text)
        assertEquals("(every day)", l.lines[1].background?.text)
        assertEquals(5600L, l.lines[1].background?.startMs)
        assertEquals("Hello There", parsed.title)
        assertEquals(180_400L, parsed.durationMs)
    }

    @Test
    fun appleMusicTimedByWholeWordsIsStillKaraoke() {
        val words = """
            {"type":"Word","metadata":{"source":"Apple"},"lyrics":[
             {"time":1000,"duration":3000,"text":"Set fire","syllabus":[
               {"time":1000,"duration":500,"text":"Set "},{"time":1500,"duration":2500,"text":"fire"}]}]}
        """.trimIndent()
        val l = OnlineLyrics.parseLyricsPlus(Json.parseToJsonElement(words).jsonObject)!!.lyrics
        assertTrue(l.syllables)
        assertEquals(Lyrics.SYLLABLE_LEVEL, l.level)
        // The same timing from another service is word by word.
        val other = OnlineLyrics.parseLyricsPlus(Json.parseToJsonElement(words.replace("\"Apple\"", "\"Musixmatch\"")).jsonObject)!!.lyrics
        assertFalse(other.syllables)
        assertEquals(Lyrics.WORD_LEVEL, other.level)
    }

    @Test
    fun syllablesAreSavedAsWholeWords() {
        val l = OnlineLyrics.parseLyricsPlus(Json.parseToJsonElement(lyricsPlus).jsonObject)!!.lyrics
        val lrc = LrcWriter.write(l)
        // The background vocals go as a line in parentheses right after theirs (2.17.1).
        assertEquals(
            "[00:01.00]<00:01.00>Hello <00:01.80>there<00:02.70>\n[00:04.00]<00:04.00>Every <00:04.50>day<00:05.30>\n" +
                "[00:05.60]<00:05.60>(every <00:06.00>day)<00:06.50>\n",
            lrc,
        )
        val back = LrcParser.parse(lrc, "Jellyfin")!!.cleaned()
        assertEquals(LyricsSync.WORD, back.sync)
        assertEquals("Hello there", back.lines[0].text)
        assertEquals(2, back.lines[0].cues.size)
        assertEquals(2, back.lines.size)
        assertEquals("(every day)", back.lines[1].background?.text)
    }

    @Test
    fun kugouFileWordByWordWithoutCredits() {
        val krc = """
            [ti:Song]
            [ar:Singer]
            [0,2000]<0,500,0>Song <500,500,0>Title <1000,300,0>- <1300,700,0>Singer
            [500,1500]<0,700,0>作词：<700,800,0>Someone
            [10000,3000]<0,1000,0>First <1000,1200,0>words <2200,800,0>here
            [14000,2000]<0,900,0>Sec<900,1100,0>ond
        """.trimIndent()
        val l = OnlineLyrics.parseKrc(krc, "Song Title")!!
        assertEquals(listOf("First words here", "Second"), l.lines.map { it.text })
        assertEquals(LyricsSync.WORD, l.sync)
        assertEquals(11_000L, l.lines[0].cues[1].startMs)
        assertEquals(12_200L, l.lines[0].cues[1].endMs)
        assertEquals("KuGou", l.source)
        assertTrue(l.syllables)
    }

    @Test
    fun kugouFileIsUnscrambled() {
        val text = "[1000,500]<0,500,0>Hola"
        val deflater = java.util.zip.Deflater()
        deflater.setInput(text.toByteArray())
        deflater.finish()
        val buf = ByteArray(1024)
        val compressed = buf.copyOf(deflater.deflate(buf))
        val key = byteArrayOf(64, 71, 97, 119, 94, 50, 116, 71, 81, 54, 49, 45, -50, -46, 110, 105)
        val scrambled = "krc1".toByteArray() + ByteArray(compressed.size) { i -> (compressed[i].toInt() xor key[i % 16].toInt()).toByte() }
        assertEquals(text, OnlineLyrics.decodeKrc(java.util.Base64.getEncoder().encodeToString(scrambled)))
        assertNull(OnlineLyrics.decodeKrc("bm90IGEga3Jj"))
    }

    @Test
    fun creditLinesAreLeftOut() {
        val lrc = "[00:00.29]Produced by\uFF1A  Miley Cyrus/Kid Harpoon\n[00:01.00]Written by: Someone\n[00:01.50]作词：某人\n" +
            "[00:02.82]Let's go\n[00:06.94]I was written by the stars\n[00:09.00]Letra: Alguien\n"
        val l = LrcParser.parse(lrc, "x")!!.withoutCredits()
        assertEquals(listOf("Let's go", "I was written by the stars"), l.lines.map { it.text })
        assertTrue(Lyrics.isCredit("Producer: X"))
        assertFalse(Lyrics.isCredit("Music is my life: yeah"))
    }

    @Test
    fun aCorrectedLineKeepsItsWordTimesWhenItCan() {
        val line = LrcParser.parse("[00:01.00]<00:01.00>Hola <00:02.00>mundo<00:03.00>", "x")!!.lines[0]
        val same = LrcWriter.retext(line, "Hola mundos")
        assertEquals(2, same.cues.size)
        assertEquals("mundos", same.text.substring(same.cues[1].startChar, same.cues[1].endChar))
        assertEquals(2_000L, same.cues[1].startMs)
        val other = LrcWriter.retext(line, "Hola a todo el mundo")
        assertTrue(other.cues.isEmpty())
        assertEquals(1_000L, other.startMs)
    }

    @Test
    fun editedLyricsAreMarkedInTheFile() {
        val l = LrcParser.parse("[00:01.00]Hola", "x")!!.copy(edited = true)
        assertTrue(LrcWriter.write(l).startsWith("[by:" + Lyrics.EDITED_MARK + "]\n[00:01.00]Hola"))
        // Without times there is no mark (the file would be read as text and show it).
        assertFalse(LrcWriter.write(LrcParser.plain("Hola", "x")!!.copy(edited = true)).contains("[by:"))
    }

    @Test
    fun applesLyricsFromPaxSenix() {
        val body = """
            {"type":"Syllable","metadata":{"duration":189898},"content":[
              {"timestamp":1000,"endtime":2600,"text":[
                {"text":"Hel","timestamp":1000,"endtime":1300,"part":true},
                {"text":"lo","timestamp":1300,"endtime":1600,"part":false},
                {"text":"world","timestamp":1700,"endtime":2600,"part":false}],
               "backgroundText":[{"text":"oh","timestamp":2000,"endtime":2400,"part":false}]},
              {"timestamp":3000,"endtime":4000,"text":[{"text":"Bye","timestamp":3000,"endtime":4000,"part":false}],"backgroundText":[]}
            ]}
        """.trimIndent()
        val parsed = OnlineLyrics.parsePaxSenixApple(Json.parseToJsonElement(body).jsonObject)!!
        val l = parsed.lyrics
        assertEquals(listOf("Hello world", "Bye"), l.lines.map { it.text })
        assertTrue(l.fromApple && l.syllables)
        assertEquals(LyricsSync.WORD, l.sync)
        assertEquals(3, l.lines[0].cues.size)
        assertEquals("oh", l.lines[0].background?.text)
        assertEquals(189_898L, parsed.durationMs)
    }

    @Test
    fun ttmlBySyllablesWithBackgroundVocals() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body dur="3:10.000"><div begin="1.000" end="9.000">
                <p begin="1.000" end="3.000" ttm:agent="v1"><span begin="1.000" end="1.300">Hel</span><span begin="1.300" end="1.600">lo</span> <span begin="1.700" end="2.600">world</span><span ttm:role="x-bg"><span begin="2.000" end="2.400">(oh)</span></span><span ttm:role="x-translation">Hola mundo</span></p>
                <p begin="1:03.5" end="1:04.0"><span begin="1:03.5" end="1:04.0">Bye</span></p>
              </div></body>
            </tt>
        """.trimIndent()
        val l = OnlineLyrics.parseTtml(ttml, "AMLL TTML DB")!!
        assertEquals(listOf("Hello world", "Bye"), l.lines.map { it.text })
        assertEquals(LyricsSync.WORD, l.sync)
        assertTrue(l.syllables)
        assertFalse(l.fromApple)
        assertEquals(3, l.lines[0].cues.size)
        assertEquals("(oh)", l.lines[0].background?.text)
        assertEquals(63_500L, l.lines[1].startMs)
        assertEquals(1_300L, OnlineLyrics.ttmlTime("1.3s"))
        assertEquals(3_723_000L, OnlineLyrics.ttmlTime("1:02:03"))
        assertNull(OnlineLyrics.ttmlTime("abc"))
    }

    @Test
    fun theAppleMusicSongIsTheSameSong() {
        val results = listOf(
            """{"trackId":1,"trackName":"Midnight Sun","artistName":"Someone Else","trackTimeMillis":190000}""",
            """{"trackId":2,"trackName":"Midnight Sun (Remix)","artistName":"Zara Larsson","trackTimeMillis":226100}""",
            """{"trackId":3,"trackName":"Midnight Sun","artistName":"Zara Larsson","trackTimeMillis":189900}""",
        ).map { Json.parseToJsonElement(it).jsonObject }
        assertEquals(3L, OnlineLyrics.pickAppleTrack(results, "Midnight Sun", "Zara Larsson", 193_000))
        assertNull(OnlineLyrics.pickAppleTrack(results, "Midnight Sun", "Zara Larsson", 120_000))
    }

    @Test
    fun syllablesFirstThenApple() {
        val apple = LrcParser.parse("[00:01.00]It's the midnight sun-kissed skin", "Apple Music · LyricsPlus")!!
        val kugou = LrcParser.parse("[00:01.00]<00:01.00>It's <00:01.50>that <00:02.00>midnight", "KuGou")!!
        val appleWords = LrcParser.parse("[00:01.00]<00:01.00>It's <00:01.50>that <00:02.00>midnight", "Apple Music · LyricsPlus")!!
        val syllables = LrcParser.parse("[00:01.00]<00:01.00>It's <00:01.50>that <00:02.00>mid<00:02.40>night", "AMLL TTML DB")!!
        assertTrue(apple.appleTimed)
        assertFalse(kugou.appleTimed)
        assertTrue(syllables.syllables)
        // By syllables wins over Apple's word by word (Rubén, 16-oct).
        assertTrue(Lyrics.preference(syllables) > Lyrics.preference(appleWords))
        // At the same level, Apple's wins; a better level from another source beats Apple's.
        assertTrue(Lyrics.preference(appleWords) > Lyrics.preference(kugou))
        assertTrue(Lyrics.preference(kugou) > Lyrics.preference(apple))
        // Apple's without times does not beat a timed version.
        val appleText = LrcParser.plain("It's the midnight sun-kissed skin", "Apple Music · LyricsPlus")!!
        assertTrue(Lyrics.preference(kugou) > Lyrics.preference(appleText))
        // The same words in another source (Apple's saved in Jellyfin) count as the same text.
        val inJellyfin = LrcParser.parse("[00:01.00]It's the midnight sun-kissed skin", "Jellyfin")!!
        assertTrue(Lyrics.sameText(apple, inJellyfin))
        assertFalse(Lyrics.sameText(apple, kugou))
    }

    @Test
    fun lyricsPlusIsAlsoAskedWithoutTheDuration() {
        // A file a few seconds longer than Apple's version: LyricsPlus turns it down with the duration.
        val variants = OnlineLyrics.lyricsPlusVariants("Midnight Sun", 193_000)
        assertEquals("Midnight Sun" to "193", variants.first())
        assertTrue(("Midnight Sun" to null) in variants)
        // Kalena's own check still accepts it (189,9 s in Apple).
        assertTrue(OnlineLyrics.sameDuration(189_900, 193_000))
        assertFalse(OnlineLyrics.sameDuration(170_000, 193_000))
        // With the other apostrophe too, with and without the duration.
        val apostrophe = OnlineLyrics.lyricsPlusVariants("Ain\u2019t In LA", 180_000)
        assertTrue(("Ain't In LA" to "180") in apostrophe && ("Ain't In LA" to null) in apostrophe)
    }

    @Test
    fun theOtherApostropheIsTriedToo() {
        assertEquals("Ain't In LA", OnlineLyrics.otherApostrophe("Ain\u2019t In LA"))
        assertEquals("Ain\u2019t In LA", OnlineLyrics.otherApostrophe("Ain't In LA"))
        assertNull(OnlineLyrics.otherApostrophe("Hello"))
        assertTrue(OnlineLyrics.sameTitle("Ain't In LA", "Ain\u2019t In LA"))
    }

    @Test
    fun onlyTheSameSongIsTaken() {
        assertTrue(OnlineLyrics.sameTitle("Hello", "Hello"))
        assertTrue(OnlineLyrics.sameTitle("Malamente (Cap.1: Augurio)", "MALAMENTE"))
        assertTrue(OnlineLyrics.sameTitle("Canción", "Cancion - Remastered 2011"))
        assertFalse(OnlineLyrics.sameTitle("Rolling in the Deep", "Hello"))
        assertTrue(OnlineLyrics.sameDuration(180_400, 182_000))
        assertFalse(OnlineLyrics.sameDuration(180_000, 200_000))
        assertTrue(OnlineLyrics.sameDuration(null, 200_000))
    }

    @Test
    fun betterLyricsMustBeTheSameWords() {
        fun plain(text: String) = LrcParser.plain(text, "x")!!
        val mine = plain("Hello from the other side\nI must have called a thousand times\nTo tell you I'm sorry")
        val same = plain("Hello from the other side\nI must've called a thousand times\nTo tell you I'm sorry for everything")
        val other = plain("Never mind I'll find someone like you\nI wish nothing but the best for you two")
        assertTrue(Lyrics.sameSong(mine, same))
        assertFalse(Lyrics.sameSong(mine, other))
        assertNotNull(mine)
        assertEquals(Lyrics.TEXT, mine.level)
    }

    // ---------------------------------------------------------------------- lrc.red (3.0.8)

    /** lrc.red's search, made up as it answers: the song, its remix, another artist's and a cut. */
    private val lrcRedHits = """
        {"hits":[
          {"isrc":"XXRMX0000001","title":"Neon Rain (Remix)","artist":"Mira Sol, DJ Uno","duration":215.4},
          {"isrc":"XXOTH0000001","title":"Neon Rain","artist":"Other Band","duration":201.0},
          {"isrc":"XXCUT0000001","title":"Neon Rain","artist":"Mira Sol","duration":171.2},
          {"isrc":"XXORG0000001","title":"Neon Rain","artist":"Mira Sol","duration":200.8},
          {"title":"Neon Rain","artist":"Mira Sol","duration":200.0}
        ],"next":"p24"}
    """.trimIndent()

    private fun hits() = (Json.parseToJsonElement(lrcRedHits).jsonObject["hits"] as kotlinx.serialization.json.JsonArray).map { it.jsonObject }

    @Test fun lrcRedPicksTheSameSong() {
        // Same title, artist and duration: not the remix, not another artist's, not the radio cut.
        assertEquals("XXORG0000001", OnlineLyrics.pickLrcRed(hits(), "Neon Rain", "Mira Sol", 201_000))
        // The remix only when it is the remix that is playing.
        assertEquals("XXRMX0000001", OnlineLyrics.pickLrcRed(hits(), "Neon Rain (Remix)", "Mira Sol", 215_000))
        // Nothing that close: nothing (rather than other lyrics).
        assertNull(OnlineLyrics.pickLrcRed(hits(), "Neon Rain", "Mira Sol", 240_000))
        assertNull(OnlineLyrics.pickLrcRed(hits(), "Dust", "Mira Sol", 201_000))
    }

    /** lrc.red's TTML, made up in its shape: translations in the head, syllables, background vocals. */
    private val lrcRedTtml = """
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" lrc:timing="Word" xml:lang="es"><head><metadata><ttm:agent type="person" xml:id="v1"/><sourceMetadata xmlns="http://lrc.red/lyric-ttml-internal"><translations><translation type="subtitle" xml:lang="en-US"><text for="L1">Neon rain</text><text for="L2">Under the light</text></translation></translations></sourceMetadata></metadata></head><body dur="200.8"><div begin="4.340" end="9.000"><p begin="4.340" end="6.062" itunes:key="L1" ttm:agent="v1" xmlns:itunes="http://music.apple.com/lyric-ttml-internal"><span begin="4.340" end="4.903">Llu</span><span begin="4.903" end="5.561">via</span> <span begin="5.561" end="6.062">neón</span></p><p begin="6.500" end="9.000" itunes:key="L2" ttm:agent="v1" xmlns:itunes="http://music.apple.com/lyric-ttml-internal"><span begin="6.500" end="7.000">Bajo</span> <span begin="7.000" end="7.600">la</span> <span begin="7.600" end="8.200">luz</span><span ttm:role="x-bg"><span begin="8.300" end="9.000">(luz)</span></span></p></div></body></tt>
    """.trimIndent()

    @Test fun lrcRedTtmlBySyllables() {
        val l = OnlineLyrics.parseTtml(lrcRedTtml, OnlineLyrics.LRC_RED)
        assertNotNull(l); l!!
        assertEquals(Lyrics.SYLLABLE_LEVEL, l.level)
        assertEquals("lrc.red", l.source)
        // The translations in the head are not lines of the lyrics.
        assertEquals(listOf("Lluvia neón", "Bajo la luz"), l.lines.map { it.text })
        assertEquals(4_340L, l.lines[0].startMs)
        assertEquals(listOf("Llu", "via", "neón"), l.lines[0].cues.map { l.lines[0].text.substring(it.startChar, it.endChar) })
        assertEquals("(luz)", l.lines[1].background?.text)
        // By syllables it is above another source's word by word, and Apple's still wins at its level.
        assertTrue(Lyrics.preference(l) > Lyrics.preference(l.copy(syllables = false)))
    }

    @Test fun lrcRedIsToldWhoAsks() {
        // Its terms: the app, a link and an e-mail to reach whoever runs it.
        val agent = OnlineLyrics.LRC_RED_AGENT
        assertTrue(agent, agent.startsWith("Kalena/"))
        assertTrue(agent, "https://github.com/RubenGB99/KALENA" in agent)
        assertTrue(agent, Regex("""[\w.+-]+@[\w-]+\.[\w.]+""").containsMatchIn(agent))
    }
}
