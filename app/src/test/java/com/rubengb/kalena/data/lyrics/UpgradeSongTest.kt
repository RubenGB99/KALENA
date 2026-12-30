package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.settings.PlayerStyle
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.repository.LyricsRepository.Upgrade
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.session.StoredSession
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit

/**
 * One song of «Mejorar todas las letras» against a made-up Jellyfin and internet: the lyrics by
 * line in Jellyfin get lrc.red's (saved as words, what an LRC keeps); edited ones are left alone
 * (since 3.6.10 whatever lrc.red has);
 * a Jellyfin that does not answer is tried again later.
 */
class UpgradeSongTest : com.rubengb.kalena.ui.material.MaterialShots() {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val uploads = mutableListOf<String>()
    private val internetAsked = mutableListOf<String>()
    private val marks = mutableListOf<String>()
    /** Whether lrc.red has the song. */
    private var redHasIt = true
    /** lrc.red's only by line (as Hasta Los Dientes or River Lea). */
    private var redByLine = false
    /** The edit was made since 3.1.11 (its mark says so). */
    private var editedSince = false
    /** The copy kept with the mark of an edit made before, when Jellyfin has another file now. */
    private var keptCopy: String? = null
    /** Jellyfin's lyrics word by word, not by line. */
    private var jellyfinWords = false
    private val ttmlByLine = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" lrc:timing="Line" xml:lang="es"><body dur="200.8"><div begin="4.340" end="9.000"><p begin="4.340" end="6.062">Lluvia neón</p><p begin="6.500" end="9.000">Bajo la luz</p></div></body></tt>"""

    private val ttml = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" lrc:timing="Word" xml:lang="es"><head><metadata><ttm:agent type="person" xml:id="v1"/></metadata></head><body dur="200.8"><div begin="4.340" end="9.000"><p begin="4.340" end="6.062" ttm:agent="v1"><span begin="4.340" end="4.903">Llu</span><span begin="4.903" end="5.561">via</span> <span begin="5.561" end="6.062">neón</span></p><p begin="6.500" end="9.000" ttm:agent="v1"><span begin="6.500" end="7.000">Bajo</span> <span begin="7.000" end="7.600">la</span> <span begin="7.600" end="8.200">luz</span></p></div></body></tt>"""

    private fun server(jellyfinDown: Boolean, edited: Boolean) = OkHttpClient.Builder().addInterceptor { chain ->
        val r = chain.request()
        val url = r.url
        val path = url.encodedPath
        val (code, body) = when {
            url.host == "lrc.red" && path == "/search.json" -> 200 to (if (redHasIt) """{"hits":[{"isrc":"XXORG0000001","title":"Neon Rain","artist":"Mira Sol","duration":200.8}]}""" else """{"hits":[]}""")
            url.host == "lrc.red" -> 200 to (if (redByLine) ttmlByLine else ttml)
            url.host != "jellyfin.test" -> { internetAsked += url.host; 404 to "" }
            jellyfinDown -> 503 to ""
            path == "/Audio/s1/Lyrics" && r.method == "GET" -> 200 to """{"Metadata":{${if (edited) "\"By\":\"${Lyrics.EDITED_MARK}\"" else ""}},"Lyrics":${if (jellyfinWords) words else """[{"Text":"Lluvia neón","Start":43400000},{"Text":"Bajo la luz","Start":65000000}]"""}}"""
            path == "/Audio/s1/Lyrics" -> { uploads += okio.Buffer().also { r.body!!.writeTo(it) }.readUtf8(); 200 to "" }
            path.startsWith("/DisplayPreferences/") && r.method == "POST" -> { marks += okio.Buffer().also { r.body!!.writeTo(it) }.readUtf8(); 204 to "" }
            path.startsWith("/DisplayPreferences/") && keptCopy != null -> 200 to ("{\"CustomPrefs\":{\"text\":\"otra\",\"lrc\":" + kotlinx.serialization.json.JsonPrimitive(keptCopy) + "}}")
            path.startsWith("/DisplayPreferences/") -> 200 to (if (edited) """{"CustomPrefs":{"text":"x"${if (editedSince) ""","since":"3.1.11"""" else ""}}}""" else """{"CustomPrefs":{}}""")
            path == "/Users/Me" -> 200 to """{"Id":"u1","Policy":{"IsAdministrator":true}}"""
            path == "/Items/s1" -> 200 to """{"Id":"s1","Path":"/music/Mira Sol/Neon Rain.flac"}"""
            else -> 404 to ""
        }
        Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()

    /** Jellyfin's lyrics word by word (its «Cues»). */
    private val words = """[{"Text":"Lluvia neón","Start":43400000,"Cues":[{"Start":43400000,"End":55600000,"Text":"Lluvia ","Position":0,"EndPosition":7},{"Start":55600000,"End":60620000,"Text":"neón","Position":7,"EndPosition":11}]},{"Text":"Bajo la luz","Start":65000000,"Cues":[{"Start":65000000,"End":70000000,"Text":"Bajo ","Position":0,"EndPosition":5},{"Start":70000000,"End":76000000,"Text":"la ","Position":5,"EndPosition":8},{"Start":76000000,"End":82000000,"Text":"luz","Position":8,"EndPosition":11}]}]"""

    private val song = Song(
        "s1", "Neon Rain", listOf(ArtistRef("a1", "Mira Sol")), "Mira Sol", "A", "al1", 200_800, 1, 1, 2024, null,
        false, 3, "flac", null, null, hasLyrics = true,
    )

    private fun repository(jellyfinDown: Boolean = false, edited: Boolean = false, style: PlayerStyle = PlayerStyle.GALAXY): LyricsRepository {
        // lrc.red is looked at only in Galaxy since 3.19.45.
        runBlocking {
            container.settings.update { it.copy(playerStyle = style) }
            kotlinx.coroutines.withTimeout(5_000) { while (container.settings.current.playerStyle != style) kotlinx.coroutines.delay(20) }
        }
        val client = server(jellyfinDown, edited)
        val api = Retrofit.Builder().baseUrl("http://jellyfin.test/").client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType())).build().create(JellyfinApi::class.java)
        // Signed in as an administrator.
        val session = container.sessionManager
        val f = SessionManager::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        (f.get(session) as kotlinx.coroutines.flow.MutableStateFlow<Any>).value =
            com.rubengb.kalena.data.session.SessionState.Active(StoredSession("srv", null, "u1", "Rubén", "http://jellyfin.test", null, "t"))
        return LyricsRepository(api, client, json, container.settings, session = session)
    }

    /** The settings are kept between tests: the style goes back to what it was. */
    @org.junit.After fun styleBack() = runBlocking { container.settings.update { it.copy(playerStyle = PlayerStyle.IMMERSIVE) } }

    /** Material (Rubén, 29-dic): the lyrics put by hand in Jellyfin stay as they are. */
    @Test fun inMaterialNothingIsLookedForNorSaved() = runBlocking {
        assertEquals(Upgrade.KEPT, repository(style = PlayerStyle.IMMERSIVE).upgrade(song))
    }

    /** Edited in Kalena once, and another file put in Jellyfin since: in Material the file; in Galaxy the edit, as always. */
    @Test fun inMaterialAFilePutInJellyfinSinceAnEditIsTheOneSeen() = runBlocking {
        keptCopy = "[00:01.00]Otra letra\n[00:03.00]de antes"
        fun words(r: LyricsRepository) = runBlocking { (r.lyricsFor(song) as com.rubengb.kalena.data.repository.LyricsResult.Found).lyrics.lines.map { it.text } }
        assertEquals(listOf("Lluvia neón", "Bajo la luz"), words(repository(style = PlayerStyle.IMMERSIVE)))
        assertEquals(listOf("Otra letra", "de antes"), words(repository()))
    }

    /** The same words with their times put right in Jellyfin: those, not this device's. */
    @Test fun inMaterialTimesPutRightInJellyfinAreTheOnesSeen() = runBlocking {
        fun line(t: String, at: Long) = com.rubengb.kalena.domain.model.LyricLine(t, at, emptyList())
        val r = repository(style = PlayerStyle.IMMERSIVE)
        fun of(shift: Long) = Lyrics(listOf(line("Lluvia neón", 4_340 + shift), line("Bajo la luz", 6_500 + shift)), com.rubengb.kalena.domain.model.LyricsSync.LINE, "Jellyfin", edited = true)
        assertEquals(null, r.saveEdited(song, of(0)))
        assertEquals(null, r.better(song, of(400)))
        assertTrue(r.better(song, of(0)) != null)
    }

    /** …also over an old edit of this device: a file put in Jellyfin since then is the one seen. With none there, the edit. */
    @Test fun inMaterialAnOldEditHereNeverGoesOverJellyfins() = runBlocking {
        fun line(t: String, at: Long) = com.rubengb.kalena.domain.model.LyricLine(t, at, emptyList())
        val r = repository(style = PlayerStyle.IMMERSIVE)
        val mine = Lyrics(listOf(line("Otra letra", 1_000), line("de antes", 3_000)), com.rubengb.kalena.domain.model.LyricsSync.LINE, "Jellyfin")
        assertEquals(null, r.saveEdited(song, mine))
        uploads.clear(); marks.clear()
        val jellyfins = Lyrics(listOf(line("Lluvia neón", 4_340), line("Bajo la luz", 6_500)), com.rubengb.kalena.domain.model.LyricsSync.LINE, "Jellyfin")
        assertEquals(null, r.better(song, jellyfins))
        assertEquals(listOf("Otra letra", "de antes"), r.better(song, null)!!.lines.map { it.text })
        assertTrue(uploads.isEmpty())
        assertTrue(marks.isEmpty())
    }

    @Test fun byLineInJellyfinGetsLrcRedsSaved() = runBlocking {
        assertEquals(Upgrade.SAVED, repository().upgrade(song))
        assertEquals(1, uploads.size)
        println(uploads.single())
        // Saved with the words' times (enhanced LRC), not only the lines'.
        assertTrue(uploads.single(), uploads.single().contains("<00:04.34>"))
        // Syllables saved as whole words (Llu·via → Lluvia): what an LRC keeps.
        assertTrue(uploads.single().contains("<00:04.34>Lluvia <00:05.56>neón"))
    }

    /**
     * 3.6.10 (Jorge, 30-nov: «es la misma canción, tiene que tener la misma letra», the one picked
     * by hand): lyrics edited or picked by hand stay, whatever lrc.red has. Until 3.6.10 lrc.red's
     * went over them (Rubén, 11-nov: by syllables over those edited since 3.1.11, in any timing over
     * those before).
     */
    @Test fun editedLyricsStayEvenWithLrcRedsBySyllables() = runBlocking {
        assertEquals(Upgrade.KEPT, repository(edited = true).upgrade(song))
        assertTrue(uploads.isEmpty())
        assertTrue(marks.isEmpty())
    }

    /** …and when lrc.red has none. */
    @Test fun editedLyricsStayWhenLrcRedHasNone() = runBlocking {
        redHasIt = false
        assertEquals(Upgrade.KEPT, repository(edited = true).upgrade(song))
        assertTrue(uploads.isEmpty())
        assertTrue(marks.isEmpty())
    }

    /** Edited before 3.1.11 (Hasta Los Dientes) or since, by line or by syllables: kept. */
    @Test fun editedBeforeOrSinceStay() = runBlocking {
        redByLine = true
        assertEquals(Upgrade.KEPT, repository(edited = true).upgrade(song))
        editedSince = true
        redByLine = false
        val r = repository(edited = true)
        r.clearCache()
        assertEquals(Upgrade.KEPT, r.upgrade(song.copy(id = "s1")))
        assertTrue(uploads.isEmpty())
        assertTrue(marks.isEmpty())
    }

    /** Not edited, word by word in Jellyfin, lrc.red's only by line: lrc.red's (3.1.11). */
    @Test fun wordsInJellyfinGetLrcRedsByLine() = runBlocking {
        jellyfinWords = true
        redByLine = true
        assertEquals(Upgrade.SAVED, repository().upgrade(song))
        assertTrue(uploads.single(), uploads.single().contains("[00:04.34]Lluvia neón"))
    }

    /**
     * Rubén, 12-nov, 18:36: «¿y cómo sé que está usando la de lrc.red?». In «Información», lyrics
     * read from Jellyfin that are lrc.red's (saved there by Kalena) say so; others say Jellyfin.
     */
    @Test fun informationSaysLrcRedForTheOnesSavedFromIt() = runBlocking {
        val r = repository()
        val jellyfins = (r.lyricsFor(song) as com.rubengb.kalena.data.repository.LyricsResult.Found).lyrics
        assertEquals("Jellyfin", jellyfins.source)
        // The same words as lrc.red's (by syllables there, by line here): lrc.red's, saved in Jellyfin.
        assertEquals("lrc.red (guardada en Jellyfin)", r.sourceOf(song, jellyfins))
        // Without lrc.red, or other words: Jellyfin.
        redHasIt = false
        val other = repository()
        other.clearCache()
        assertEquals("Jellyfin", other.sourceOf(song.copy(id = "s1"), jellyfins.copy(lines = jellyfins.lines.map { it.copy(text = it.text + " otra") })))
        // And lrc.red's as they come from it, as before.
        val red = com.rubengb.kalena.data.repository.OnlineLyrics.parseTtml(ttml, com.rubengb.kalena.data.repository.OnlineLyrics.LRC_RED)!!
        assertEquals("lrc.red", r.sourceOf(song, red))
        // Kalena's file saved from lrc.red's, read again: the same words (what is compared).
        val back = com.rubengb.kalena.data.repository.LrcParser.fromFile(com.rubengb.kalena.data.repository.LrcWriter.write(red))!!
        assertTrue(com.rubengb.kalena.domain.model.Lyrics.sameText(back, red))
    }

    @Test fun aJellyfinThatDoesNotAnswerIsTriedAgain() = runBlocking {
        assertEquals(Upgrade.FAILED, repository(jellyfinDown = true).upgrade(song))
        assertTrue(uploads.isEmpty())
    }
}
