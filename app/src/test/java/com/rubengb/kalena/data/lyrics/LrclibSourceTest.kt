package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.IOException

/**
 * LRCLIB moved out of LyricsRepository: what Kalena already did with it (the player's lyrics and
 * «Preparar todas las canciones») must stay exactly the same.
 */
class LrclibSourceTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true }
    private lateinit var source: LrclibSource

    private fun song(durationMs: Long = 200_000, album: String? = "Disco") = Song(
        id = "s1", title = "Canción de Prueba", artists = listOf(ArtistRef("a1", "Artista Inventado")), albumArtist = "Otro",
        album = album, albumId = null, durationMs = durationMs, trackNumber = null, discNumber = null, year = null, artwork = null,
        isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = false,
    )

    private val synced = "[00:10.00]Primera línea\\n[00:14.50]Segunda línea\\n[00:19.00]Tercera línea"

    private fun item(id: Int, duration: Double, synced: String? = this.synced, plain: String? = "Primera línea") =
        """{"id":$id,"trackName":"Canción de Prueba","artistName":"Artista Inventado","duration":$duration,""" +
            """"syncedLyrics":${synced?.let { "\"$it\"" } ?: "null"},"plainLyrics":${plain?.let { "\"$it\"" } ?: "null"}}"""

    @Before fun setUp() {
        server.start()
        // Without OkHttp's silent retry, so a cut connection reaches the code as it is.
        source = LrclibSource(OkHttpClient.Builder().retryOnConnectionFailure(false).build(), json, server.url("/api/"))
    }

    @After fun tearDown() = server.shutdown()

    @Test
    fun theExactMatchIsAskedLikeBefore() {
        // The same address the old code built, with the real base.
        var asked: String? = null
        val recorder = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            asked = chain.request().url.toString()
            assertEquals("Kalena (personal Jellyfin music player)", chain.request().header("User-Agent"))
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(404).message("Not found")
                .body("".toResponseBody()).build()
        }).build()
        LrclibSource(recorder, json).get(song())
        val before = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", "Canción de Prueba")
            .addQueryParameter("artist_name", "Artista Inventado")
            .addQueryParameter("album_name", "Disco")
            .addQueryParameter("duration", "200")
            .build().toString()
        assertEquals(before, asked)
    }

    @Test
    fun findSyncedTakesTheExactMatchFirst() {
        server.enqueue(MockResponse().setBody(item(1, 200.0)))
        val lyrics = source.findSynced(song())!!
        assertEquals(LyricsSync.LINE, lyrics.sync)
        assertEquals("LRCLIB", lyrics.source)
        assertEquals(listOf(10_000L, 14_500L, 19_000L), lyrics.lines.map { it.startMs })
        assertEquals(1, server.requestCount)
    }

    @Test
    fun findSyncedSearchesOnlyTheSameLength() {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("[${item(1, 230.0)},${item(2, 201.5, synced = "[00:01.00]Otra versión\\n[00:02.00]b\\n[00:03.00]c")}]"))
        val lyrics = source.findSynced(song())!!
        assertEquals("Otra versión", lyrics.lines.first().text)
        server.takeRequest()
        val search = server.takeRequest().requestUrl!!
        assertEquals("/api/search", search.encodedPath)
        assertEquals("Canción de Prueba", search.queryParameter("track_name"))
        assertEquals("Artista Inventado", search.queryParameter("artist_name"))
    }

    @Test
    fun findSyncedSkipsLyricsWithoutTimes() {
        server.enqueue(MockResponse().setBody(item(1, 200.0, synced = null)))
        server.enqueue(MockResponse().setBody("[${item(2, 200.0, synced = null)}]"))
        assertNull(source.findSynced(song()))
        assertEquals(2, server.requestCount)
    }

    @Test
    fun findSyncedWithUnknownLengthTakesAnyLength() {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("[${item(1, 500.0)}]"))
        val lyrics = source.findSynced(song(durationMs = 0))
        assertEquals(3, lyrics!!.lines.size)
        assertTrue("no duration sent", server.takeRequest().requestUrl!!.queryParameter("duration") == null)
    }

    @Test
    fun findSyncedStillThrowsConnectionProblems() {
        // «Preparar todas las canciones» relies on it: an error is not «no lyrics».
        server.enqueue(MockResponse().setResponseCode(503))
        try {
            source.findSynced(song())
            fail("expected an error")
        } catch (e: IOException) {
            assertEquals("LRCLIB: HTTP 503", e.message)
        }
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        try {
            source.findSynced(song())
            fail("expected an error")
        } catch (e: IOException) {
            // expected
        }
    }

    @Test
    fun getIsNullWhenNotFound() {
        server.enqueue(MockResponse().setResponseCode(404))
        assertNull(source.get(song()))
    }

    @Test
    fun candidatesBringEveryVersionOnce() {
        server.enqueue(MockResponse().setBody(item(1, 200.0)))
        server.enqueue(MockResponse().setBody("[${item(1, 200.0)},${item(2, 231.0)},${item(3, 200.0, synced = null, plain = "Solo texto")}]"))
        val r = source.candidates(song()) as ProviderResult.Found
        assertEquals(3, r.candidates.size)
        val (exact, longer, plain) = r.candidates
        assertEquals(LyricsProvider.LRCLIB, exact.provider)
        assertEquals(LyricsOrigin.LRCLIB, exact.origin)
        assertEquals(200_000L, exact.durationMs)
        assertEquals(10_000L, exact.lines.first().startMs)
        assertEquals(231_000L, longer.durationMs)
        assertNull("text only", plain.lines.first().startMs)
        val checked = CandidateCheck.check(longer, song())
        assertTrue("another length is marked", !checked.sameRecording)
        assertEquals(SyncLevel.NONE, CandidateCheck.check(plain, song()).level)
    }

    // Each case on a clean server: after a cut connection, a request could reuse the dead socket.
    @Test
    fun candidatesWithNothingFoundAreNotFound() {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setBody("[]"))
        assertEquals(ProviderResult.NotFound, source.candidates(song()))
    }

    @Test
    fun candidatesWhenLrclibIsBusyAreAnErrorToRetry() {
        server.enqueue(MockResponse().setResponseCode(429))
        server.enqueue(MockResponse().setResponseCode(429))
        val busy = source.candidates(song())
        assertTrue(busy is ProviderResult.Failed && busy.httpCode == 429 && busy.retryable)
    }

    @Test
    fun candidatesWithoutConnectionAreAnErrorToRetry() {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        val offline = source.candidates(song())
        assertTrue(offline is ProviderResult.Failed && offline.retryable)
    }

    @Test
    fun candidatesFoundByOneRequestAreShownEvenIfTheOtherFailed() {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody("[${item(1, 200.0)}]"))
        assertTrue(source.candidates(song()) is ProviderResult.Found)
    }
}
