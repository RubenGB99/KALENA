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

    /** lrc.red's TTML, made up: syllables and background vocals. */
    private val syllablesTtml = """
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" lrc:timing="Word"><body dur="180.4"><div begin="1.000" end="6.500">
        <p begin="1.000" end="2.700"><span begin="1.000" end="1.300">Hel</span><span begin="1.300" end="1.700">lo</span> <span begin="1.800" end="2.700">there</span></p>
        <p begin="4.000" end="6.500"><span begin="4.000" end="4.200">Ev</span><span begin="4.200" end="4.400">ery</span> <span begin="4.500" end="5.300">day</span><span ttm:role="x-bg"><span begin="5.600" end="6.000">(every</span> <span begin="6.000" end="6.500">day)</span></span></p>
        </div></body></tt>
    """.trimIndent()

    @Test
    fun syllablesAreSavedAsWholeWords() {
        val l = OnlineLyrics.parseTtml(syllablesTtml, OnlineLyrics.LRC_RED)!!
        assertEquals(Lyrics.SYLLABLE_LEVEL, l.level)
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
    fun ttmlBySyllablesWithBackgroundVocals() {
        val ttml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body dur="3:10.000"><div begin="1.000" end="9.000">
                <p begin="1.000" end="3.000" ttm:agent="v1"><span begin="1.000" end="1.300">Hel</span><span begin="1.300" end="1.600">lo</span> <span begin="1.700" end="2.600">world</span><span ttm:role="x-bg"><span begin="2.000" end="2.400">(oh)</span></span><span ttm:role="x-translation">Hola mundo</span></p>
                <p begin="1:03.5" end="1:04.0"><span begin="1:03.5" end="1:04.0">Bye</span></p>
              </div></body>
            </tt>
        """.trimIndent()
        val l = OnlineLyrics.parseTtml(ttml, OnlineLyrics.LRC_RED)!!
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
    fun onlyTheSameSongIsTaken() {
        assertTrue(OnlineLyrics.sameTitle("Hello", "Hello"))
        assertTrue(OnlineLyrics.sameTitle("Malamente (Cap.1: Augurio)", "MALAMENTE"))
        assertTrue(OnlineLyrics.sameTitle("Canción", "Cancion - Remastered 2011"))
        assertFalse(OnlineLyrics.sameTitle("Rolling in the Deep", "Hello"))
        assertTrue(OnlineLyrics.sameDuration(180_400, 182_000))
        assertFalse(OnlineLyrics.sameDuration(180_000, 200_000))
        assertTrue(OnlineLyrics.sameDuration(null, 200_000))
        // A file a few seconds longer (189,9 s in lrc.red, 193 s in Jellyfin) is the same song.
        assertTrue(OnlineLyrics.sameDuration(189_900, 193_000))
        assertFalse(OnlineLyrics.sameDuration(170_000, 193_000))
        assertTrue(OnlineLyrics.sameTitle("Ain't In LA", "Ain\u2019t In LA"))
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
        // The app and a link to it; no personal e-mail (Rubén's is private, 16-nov: it went in every
        // copy of the app and in every request).
        val agent = OnlineLyrics.LRC_RED_AGENT
        assertTrue(agent, agent.startsWith("Kalena/"))
        assertTrue(agent, "https://github.com/RubenGB99/KALENA" in agent)
        assertTrue(agent, !Regex("""[\w.+-]+@[\w-]+\.[\w.]+""").containsMatchIn(agent))
    }

    @Test fun anyLyricsWithWordsFromTheInternet() {
        // Rubén, 12-nov, 02:06: «la que no tenga por sílabas o palabras, pónmelas línea por línea,
        // pero sin letra no se puede quedar una canción» (from 9-nov to then, by syllables only).
        val words = LrcParser.parse("[00:01.00]<00:01.00>It's <00:01.50>that <00:02.00>midnight", "KuGou")!!
        val lines = LrcParser.parse("[00:01.00]It's that midnight\n[00:03.00]Again", "LRCLIB")!!
        val red = OnlineLyrics.parseTtml(lrcRedTtml, OnlineLyrics.LRC_RED)!!
        assertTrue(OnlineLyrics.wanted(words))
        assertTrue(OnlineLyrics.wanted(lines))
        assertTrue(OnlineLyrics.wanted(red))
        assertFalse(OnlineLyrics.wanted(LrcParser.parse("[00:01.00] \n[00:03.00]", "x") ?: lines.copy(lines = emptyList())))
        // In this order: by syllables, word by word, by line.
        assertTrue(Lyrics.preference(red) > Lyrics.preference(words))
        assertTrue(Lyrics.preference(words) > Lyrics.preference(lines))
        // Over lyrics edited by hand, lrc.red's by syllables only.
        assertTrue(OnlineLyrics.bySyllables(red))
        assertFalse(OnlineLyrics.bySyllables(words))
        assertFalse(OnlineLyrics.bySyllables(lines))
    }

    // ------------------------------------------------------------- lrc.red first (3.1.2)

    /**
     * The internet, made up: lrc.red with [red] (or nothing); LyricsPlus, LRCLIB and Apple would
     * answer too, to see they are not asked (Rubén, 12-nov: «solo quiero lrc.red»).
     */
    private fun internet(red: Boolean, asked: MutableList<String> = mutableListOf(), ttml: String = lrcRedTtml, down: Boolean = false) = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
        val url = chain.request().url
        asked += url.host + url.encodedPath
        val body = when {
            down -> null
            url.host == "lrc.red" && url.encodedPath == "/search.json" -> if (red) lrcRedHits else """{"hits":[]}"""
            url.host == "lrc.red" -> ttml
            else -> """{"syncedLyrics":"[00:01.00]Lluvia neón"}"""
        }
        okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
            .code(if (body == null) 503 else 200).message("")
            .body(okhttp3.ResponseBody.Companion.run { (body ?: "").toResponseBody() })
            .build()
    }.build()

    private val neonRain = com.rubengb.kalena.domain.model.Song(
        id = "s1", title = "Neon Rain", artists = listOf(com.rubengb.kalena.domain.model.ArtistRef("a1", "Mira Sol")), albumArtist = "Mira Sol",
        album = "A", albumId = "al1", durationMs = 200_800, trackNumber = 1, discNumber = 1, year = 2024, artwork = null,
        isFavorite = false, playCount = 0, container = "flac", trackGainDb = null, albumGainDb = null, hasLyrics = false,
    )

    /** Rubén, 12-nov, 02:20: «solo quiero lrc.red». */
    @Test fun onlyLrcRed() = kotlinx.coroutines.runBlocking {
        val asked = mutableListOf<String>()
        val found = OnlineLyrics(internet(red = true, asked), Json { ignoreUnknownKeys = true }).find(neonRain)
        assertTrue("$found", found is com.rubengb.kalena.data.repository.OnlineResult.Found)
        assertEquals("lrc.red", (found as com.rubengb.kalena.data.repository.OnlineResult.Found).lyrics.source)
        assertTrue("$asked", asked.all { it.startsWith("lrc.red/") })
        // Not in lrc.red: nothing from the internet (Jellyfin's stay), nobody else is asked.
        val asked2 = mutableListOf<String>()
        val none = OnlineLyrics(internet(red = false, asked2), Json { ignoreUnknownKeys = true }).find(neonRain)
        assertEquals(com.rubengb.kalena.data.repository.OnlineResult.NotFound, none)
        assertTrue("$asked2", asked2.all { it.startsWith("lrc.red/") })
        // lrc.red down: «no answer» (asked again later), not «nothing».
        val down = OnlineLyrics(internet(red = true, down = true), Json { ignoreUnknownKeys = true }).find(neonRain)
        assertEquals(com.rubengb.kalena.data.repository.OnlineResult.Failed, down)
    }

    /**
     * Rubén, 10-nov, 15:42: «incluso en las que ya están guardadas en Jellyfin, todas, y que se
     * guarde la nueva lyrics de lrc.red en Jellyfin».
     */
    @Test fun lrcRedReplacesJellyfinsAndIsSavedThere() {
        val red = OnlineLyrics.parseTtml(lrcRedTtml, OnlineLyrics.LRC_RED)!!
        val choose = com.rubengb.kalena.data.repository.LyricsRepository.Companion::choose
        // Jellyfin's, word by word (as Kalena saved Apple Music's there before): replaced and saved.
        val jellyfins = LrcParser.parse("[00:04.34]<00:04.34>Lluvia <00:05.56>neón\n[00:06.50]<00:06.50>Bajo <00:07.00>la <00:07.60>luz", "Jellyfin")!!
        assertEquals(com.rubengb.kalena.data.repository.LyricsRepository.Companion.Choice(use = true, save = true), choose(jellyfins, red, null, Lyrics.WORD_LEVEL, true))
        // Apple Music's by syllables (on the device): replaced too.
        val apple = red.copy(source = "Apple Music")
        assertTrue(choose(apple, red, null, Lyrics.WORD_LEVEL, true).use)
        // Saved once: not again.
        assertFalse(choose(jellyfins, red, Lyrics.WORD_LEVEL, Lyrics.WORD_LEVEL, true).save)
        // «Guardar en Jellyfin» off: shown, not saved.
        assertEquals(com.rubengb.kalena.data.repository.LyricsRepository.Companion.Choice(use = true, save = false), choose(jellyfins, red, null, Lyrics.WORD_LEVEL, false))
        // lrc.red's already: Apple Music's do not take their place.
        assertFalse(choose(red, apple, null, Lyrics.WORD_LEVEL, true).use)
    }

    /** lrc.red's for River Lea (Adele): timed by line only (lrc:timing="Line"), as on 12-nov. */
    private val lrcRedByLine = """
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" lrc:timing="Line" xml:lang="es"><head><metadata><ttm:agent type="person" xml:id="v1"/></metadata></head><body dur="200.8"><div begin="4.340" end="9.000"><p begin="4.340" end="6.062" ttm:agent="v1">Lluvia neón</p><p begin="6.500" end="9.000" ttm:agent="v1">Bajo la luz</p></div></body></tt>
    """.trimIndent()

    @Test fun byLineRatherThanNoLyrics() = kotlinx.coroutines.runBlocking {
        val online = OnlineLyrics(internet(red = true, ttml = lrcRedByLine), Json { ignoreUnknownKeys = true })
        val found = online.find(neonRain)
        assertTrue("$found", found is com.rubengb.kalena.data.repository.OnlineResult.Found)
        val l = (found as com.rubengb.kalena.data.repository.OnlineResult.Found).lyrics
        assertEquals(Lyrics.LINE_LEVEL, l.level)
        assertEquals(listOf("Lluvia neón", "Bajo la luz"), l.lines.map { it.text })
        // But never over lyrics edited by hand.
        assertTrue(online.findRed(neonRain) !is com.rubengb.kalena.data.repository.OnlineResult.Found)
        // With nothing in Jellyfin, they are shown and saved there.
        val choose = com.rubengb.kalena.data.repository.LyricsRepository.Companion::choose
        val yes = com.rubengb.kalena.data.repository.LyricsRepository.Companion.Choice(use = true, save = true)
        assertEquals(yes, choose(null, l, null, -1, true))
        // Jellyfin's by line or without times: lrc.red's take their place, saved there (Rubén, 12-nov,
        // 02:24: «incluso las que están guardadas ya en Jellyfin y guarde la nueva»); once.
        val jellyfins = LrcParser.parse("[00:04.30]Lluvia neón\n[00:06.40]Bajo la luz", "Jellyfin")!!
        assertEquals(yes, choose(jellyfins, l, null, Lyrics.LINE_LEVEL, true))
        assertEquals(yes, choose(LrcParser.plain("Lluvia neón\nBajo la luz", "Jellyfin")!!, l, null, Lyrics.TEXT, true))
        assertFalse(choose(jellyfins, l, Lyrics.LINE_LEVEL, Lyrics.LINE_LEVEL, true).save)
        // Another song's words: not.
        assertFalse(choose(LrcParser.parse("[00:01.00]Never mind I'll find someone like you\n[00:03.00]I wish nothing but the best", "Jellyfin")!!, l, null, Lyrics.LINE_LEVEL, true).use)
        // lrc.red's by line also push Jellyfin's word by word aside (Rubén, 12-nov, 12:24: Hasta Los
        // Dientes kept another place's; until 3.1.10 they did not).
        val words = LrcParser.parse("[00:04.34]<00:04.34>Lluvia <00:05.56>neón\n[00:06.50]<00:06.50>Bajo <00:07.00>la <00:07.60>luz", "Jellyfin")!!
        assertEquals(yes, choose(words, l, null, Lyrics.WORD_LEVEL, true))
    }

    /**
     * Rubén, 12-nov, 17:55: Hasta Los Dientes kept another place's lyrics. lrc.red's search gives
     * nothing for «Camila Cabello Hasta los Dientes (feat. María Becerra)» and the song for
     * «Camila Cabello Hasta los Dientes» (measured on lrc.red). Here a search that does the same.
     */
    @Test fun lrcRedIsSearchedWithoutWhatIsInBrackets() = kotlinx.coroutines.runBlocking {
        assertEquals(listOf("Hasta los Dientes", "Hasta los Dientes (feat. María Becerra)"), OnlineLyrics.searchTitles("Hasta los Dientes (feat. María Becerra)"))
        assertEquals(listOf("Neon Rain"), OnlineLyrics.searchTitles("Neon Rain"))
        assertEquals(listOf("Yesterday", "Yesterday - Remastered 2009"), OnlineLyrics.searchTitles("Yesterday - Remastered 2009"))
        val asked = mutableListOf<String>()
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            val body = when {
                url.host == "lrc.red" && url.encodedPath == "/search.json" -> {
                    val q = url.queryParameter("q").orEmpty()
                    asked += q
                    if ("(" in q || "feat" in q.lowercase()) """{"hits":[]}"""
                    else """{"hits":[{"isrc":"XXORG0000001","title":"Neon Rain (feat. DJ Uno)","artist":"Mira Sol, DJ Uno","duration":200.8}]}"""
                }
                url.host == "lrc.red" -> lrcRedTtml
                else -> null
            }
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200).message("")
                .body(okhttp3.ResponseBody.Companion.run { (body ?: "").toResponseBody() })
                .build()
        }.build()
        val song = neonRain.copy(title = "Neon Rain (feat. DJ Uno)", artists = listOf(com.rubengb.kalena.domain.model.ArtistRef("a1", "Mira Sol"), com.rubengb.kalena.domain.model.ArtistRef("a2", "DJ Uno")))
        val found = OnlineLyrics(client, Json { ignoreUnknownKeys = true }).find(song)
        assertTrue("$found, asked: $asked", found is com.rubengb.kalena.data.repository.OnlineResult.Found)
        assertEquals(listOf("Mira Sol Neon Rain"), asked)
    }

    /**
     * Measured on lrc.red (12-nov): «Dua Lipa Don't Start Now» gives nothing and «Dua Lipa Dont
     * Start Now» the song; «KAROL G TQG» nothing, as lrc.red has it by «カロルG, شاكيرا», and «TQG»
     * the song among others of the same name (KIDZ BOP's, Sunseekers'…).
     */
    @Test fun apostrophesAndArtistsInOtherScripts() {
        assertEquals(listOf("Dua Lipa Dont Start Now", "Dont Start Now", "Dua Lipa Don't Start Now"), OnlineLyrics.searchQueries("Dua Lipa", "Don't Start Now"))
        assertEquals(listOf("Ariana Grande we cant be friends", "we cant be friends", "Ariana Grande we can't be friends (wait for your love)"), OnlineLyrics.searchQueries("Ariana Grande", "we can't be friends (wait for your love)"))
        assertTrue(OnlineLyrics.otherScript("カロルG, شاكيرا"))
        assertTrue(OnlineLyrics.otherScript("주카"))
        assertFalse(OnlineLyrics.otherScript("ROSALÍA"))
        assertFalse(OnlineLyrics.otherScript("KIDZ BOP Kids"))
        val tqg = listOf(
            """{"isrc":"USAB02303682","title":"TQG","artist":"KIDZ BOP Kids","album":"KIDZ BOP 2023, Vol. 2","duration":167.385}""",
            """{"isrc":"USUM72222541","title":"TQG","artist":"カロルG, شاكيرا","album":"MAÑANA SERÁ BONITO","duration":198.36}""",
            """{"isrc":"XXFAKE000001","title":"TQG","artist":"カロルG","album":"Otro disco","duration":198.0}""",
        ).map { Json.parseToJsonElement(it).jsonObject }
        // KAROL G's, by the album: not KIDZ BOP's (another artist), nor one in another script of another album.
        assertEquals("USUM72222541", OnlineLyrics.pickLrcRed(tqg, "TQG", listOf("KAROL G", "Shakira"), 197_000, "MAÑANA SERÁ BONITO"))
        assertNull(OnlineLyrics.pickLrcRed(tqg, "TQG", listOf("KAROL G", "Shakira"), 197_000, "Otro álbum"))
        assertNull(OnlineLyrics.pickLrcRed(tqg, "TQG", listOf("KAROL G", "Shakira"), 197_000, null))
        // The whole album, not a name inside another («A» is in «MAÑANA SERÁ BONITO»); and a known duration.
        assertNull(OnlineLyrics.pickLrcRed(tqg, "TQG", listOf("KAROL G"), 197_000, "A"))
        assertNull(OnlineLyrics.pickLrcRed(tqg, "TQG", listOf("KAROL G"), 0, "MAÑANA SERÁ BONITO"))
        assertTrue(OnlineLyrics.sameAlbum("Un Verano Sin Ti", "Un Verano Sin Ti (Deluxe)"))
        // The studio one, not the live one closer in duration (measured: 352 s live, 356 s studio, 354 s ours).
        val queen = listOf(
            """{"isrc":"GBCEG0100046","title":"Bohemian Rhapsody (Live)","artist":"Queen","album":"Live Killers","duration":352.04}""",
            """{"isrc":"GBUM71029604","title":"Bohemian Rhapsody (Remastered 2011)","artist":"Queen","album":"A Night at the Opera","duration":356.52}""",
        ).map { Json.parseToJsonElement(it).jsonObject }
        assertEquals("GBUM71029604", OnlineLyrics.pickLrcRed(queen, "Bohemian Rhapsody - Remastered 2011", listOf("Queen"), 354_000, null))
        assertEquals("GBUM71029604", OnlineLyrics.pickLrcRed(queen, "Bohemian Rhapsody", listOf("Queen"), 353_000, null))
        assertEquals("GBCEG0100046", OnlineLyrics.pickLrcRed(queen, "Bohemian Rhapsody (Live)", listOf("Queen"), 352_000, null))
        assertFalse(OnlineLyrics.sameAlbum("Un Verano Sin Ti", "Un Verano"))
        // Any of the song's artists: «Chencho Corleone» in «バッド・バニー, Chencho Corleone».
        val mpb = listOf(Json.parseToJsonElement("""{"isrc":"QM6MZ2214877","title":"Me Porto Bonito","artist":"バッド・バニー, Chencho Corleone","album":"Un Verano Sin Ti","duration":178.567}""").jsonObject)
        assertEquals("QM6MZ2214877", OnlineLyrics.pickLrcRed(mpb, "Me Porto Bonito", listOf("Bad Bunny", "Chencho Corleone"), 178_000, null))
    }

    /** lrc.red's saved in Jellyfin read again (also with background vocals): the same words, so «Información» knows them. */
    @Test fun lrcRedsSavedInJellyfinHaveTheSameWords() {
        for (ttml in listOf(syllablesTtml, lrcRedTtml, lrcRedByLine)) {
            val red = OnlineLyrics.parseTtml(ttml, OnlineLyrics.LRC_RED)!!
            val back = LrcParser.fromFile(com.rubengb.kalena.data.repository.LrcWriter.write(red))!!.copy(source = "Jellyfin")
            assertTrue("${red.lines.map { it.text }} → ${back.lines.map { it.text }}", com.rubengb.kalena.data.repository.LyricsRepository.savedFrom(back, red))
            // Other words: not.
            assertFalse(com.rubengb.kalena.data.repository.LyricsRepository.savedFrom(back.copy(lines = back.lines.mapIndexed { i, l -> if (i == 0) l.copy(text = l.text + " otra") else l }), red))
        }
    }
}
