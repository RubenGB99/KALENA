package com.rubengb.kalena.data.lyrics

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
 * line in Jellyfin get lrc.red's (saved as words, what an LRC keeps); edited ones are left alone;
 * a Jellyfin that does not answer is tried again later.
 */
class UpgradeSongTest : com.rubengb.kalena.ui.material.MaterialShots() {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val uploads = mutableListOf<String>()
    private val internetAsked = mutableListOf<String>()
    private val marks = mutableListOf<String>()
    /** Whether lrc.red has the song. */
    private var redHasIt = true

    private val ttml = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:lrc="http://lrc.red/lyric-ttml-internal" xmlns:ttm="http://www.w3.org/ns/ttml#metadata" lrc:timing="Word" xml:lang="es"><head><metadata><ttm:agent type="person" xml:id="v1"/></metadata></head><body dur="200.8"><div begin="4.340" end="9.000"><p begin="4.340" end="6.062" ttm:agent="v1"><span begin="4.340" end="4.903">Llu</span><span begin="4.903" end="5.561">via</span> <span begin="5.561" end="6.062">neón</span></p><p begin="6.500" end="9.000" ttm:agent="v1"><span begin="6.500" end="7.000">Bajo</span> <span begin="7.000" end="7.600">la</span> <span begin="7.600" end="8.200">luz</span></p></div></body></tt>"""

    private fun server(jellyfinDown: Boolean, edited: Boolean) = OkHttpClient.Builder().addInterceptor { chain ->
        val r = chain.request()
        val url = r.url
        val path = url.encodedPath
        val (code, body) = when {
            url.host == "lrc.red" && path == "/search.json" -> 200 to (if (redHasIt) """{"hits":[{"isrc":"XXORG0000001","title":"Neon Rain","artist":"Mira Sol","duration":200.8}]}""" else """{"hits":[]}""")
            url.host == "lrc.red" -> 200 to ttml
            url.host != "jellyfin.test" -> { internetAsked += url.host; 404 to "" }
            jellyfinDown -> 503 to ""
            path == "/Audio/s1/Lyrics" && r.method == "GET" -> 200 to """{"Metadata":{${if (edited) "\"By\":\"${Lyrics.EDITED_MARK}\"" else ""}},"Lyrics":[{"Text":"Lluvia neón","Start":43400000},{"Text":"Bajo la luz","Start":65000000}]}"""
            path == "/Audio/s1/Lyrics" -> { uploads += okio.Buffer().also { r.body!!.writeTo(it) }.readUtf8(); 200 to "" }
            path.startsWith("/DisplayPreferences/") && r.method == "POST" -> { marks += okio.Buffer().also { r.body!!.writeTo(it) }.readUtf8(); 204 to "" }
            path.startsWith("/DisplayPreferences/") -> 200 to (if (edited) """{"CustomPrefs":{"text":"x"}}""" else """{"CustomPrefs":{}}""")
            path == "/Users/Me" -> 200 to """{"Id":"u1","Policy":{"IsAdministrator":true}}"""
            path == "/Items/s1" -> 200 to """{"Id":"s1","Path":"/music/Mira Sol/Neon Rain.flac"}"""
            else -> 404 to ""
        }
        Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("")
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()

    private val song = Song(
        "s1", "Neon Rain", listOf(ArtistRef("a1", "Mira Sol")), "Mira Sol", "A", "al1", 200_800, 1, 1, 2024, null,
        false, 3, "flac", null, null, hasLyrics = true,
    )

    private fun repository(jellyfinDown: Boolean = false, edited: Boolean = false): LyricsRepository {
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

    @Test fun byLineInJellyfinGetsLrcRedsSaved() = runBlocking {
        assertEquals(Upgrade.SAVED, repository().upgrade(song))
        assertEquals(1, uploads.size)
        println(uploads.single())
        // Saved with the words' times (enhanced LRC), not only the lines'.
        assertTrue(uploads.single(), uploads.single().contains("<00:04.34>"))
        // Syllables saved as whole words (Llu·via → Lluvia): what an LRC keeps.
        assertTrue(uploads.single().contains("<00:04.34>Lluvia <00:05.56>neón"))
    }

    /** Rubén, 11-nov, 23:59: lrc.red's go over lyrics edited by hand too. */
    @Test fun editedLyricsGetLrcRedsAndTheEditIsForgotten() = runBlocking {
        assertEquals(Upgrade.SAVED, repository(edited = true).upgrade(song))
        assertEquals(1, uploads.size)
        assertTrue(uploads.single().contains("<00:04.34>Lluvia <00:05.56>neón"))
        // The edit's mark emptied first (otherwise its copy would be put back).
        assertEquals(1, marks.size)
        println(marks.single())
        assertTrue(marks.single(), marks.single().contains("\"text\":\"\""))
    }

    /** …and the other places never do: without lrc.red, edited lyrics stay. */
    @Test fun editedLyricsStayWhenLrcRedHasNone() = runBlocking {
        redHasIt = false
        assertEquals(Upgrade.KEPT, repository(edited = true).upgrade(song))
        assertTrue(uploads.isEmpty())
        assertTrue(marks.isEmpty())
    }

    @Test fun aJellyfinThatDoesNotAnswerIsTriedAgain() = runBlocking {
        assertEquals(Upgrade.FAILED, repository(jellyfinDown = true).upgrade(song))
        assertTrue(uploads.isEmpty())
    }
}
