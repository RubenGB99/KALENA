package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** LiriQo's answers (invented lyrics, its real shape): real times, estimated times and errors that can be retried. */
class LiriqoSourceTest {
    private val server = MockWebServer()
    private val json = Json { ignoreUnknownKeys = true }
    private val client = OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).build()
    private lateinit var source: LiriqoSource

    private val song = Song(
        id = "s1", title = "Canción de Prueba", artists = listOf(ArtistRef("a1", "Artista Inventado")), albumArtist = null,
        album = "Disco", albumId = null, durationMs = 200_000, trackNumber = null, discNumber = null, year = null, artwork = null,
        isFavorite = false, playCount = 0, container = null, trackGainDb = null, albumGainDb = null, hasLyrics = false,
    )

    @Before fun setUp() {
        server.start()
        source = LiriqoSource(client, json, server.url("/v1/"))
    }

    @After fun tearDown() = server.shutdown()

    // Words sung as people sing: some quick, some held. Times in ms, as LiriQo sends them.
    private val sung = listOf(
        listOf("Cuando " to (10_000L to 10_180L), "la " to (10_200L to 10_290L), "noche " to (10_300L to 11_100L), "cae" to (11_150L to 12_400L)),
        listOf("y " to (14_000L to 14_090L), "las " to (14_100L to 14_250L), "luces " to (14_260L to 14_500L), "se " to (14_520L to 14_600L), "van" to (14_650L to 16_300L)),
        listOf("me " to (18_000L to 18_120L), "quedo " to (18_150L to 18_900L), "aquí" to (18_950L to 19_400L)),
        listOf("contigo" to (21_000L to 22_600L)),
    )

    private fun line(words: List<Pair<String, Pair<Long, Long>>>, scale: Double = 1.0) =
        """{"text":"${words.joinToString("") { it.first }.trim()}","start":${words.first().second.first * scale},"end":${words.last().second.second * scale},
           "words":[${words.joinToString(",") { (t, se) -> """{"text":"$t","start":${se.first * scale},"end":${se.second * scale}}""" }}]}"""

    private fun track(provider: String, upstream: String?, level: String, lines: List<String>) =
        """{"provider":"$provider",${upstream?.let { "\"upstreamProvider\":\"$it\"," } ?: ""}"syncLevel":"$level","timed":[${lines.joinToString(",")}]}"""

    /** Every word gets the same time per letter: what a share by length looks like. */
    private fun estimatedLine(start: Long, text: String, msPerLetter: Long = 60): String {
        var t = start
        val words = text.split(" ").map { w -> val d = (w.length + 1) * msPerLetter; ("$w " to (t to t + d)).also { t += d } }
        return line(words)
    }

    private fun answer(vararg tracks: String) =
        """{"metadata":{"title":"Canción de Prueba","artist":"Artista Inventado","duration":200000},"tookMs":4200,"tracks":[${tracks.joinToString(",")}]}"""

    private fun found(body: String): List<CheckedCandidate> {
        server.enqueue(MockResponse().setBody(body))
        val r = source.candidates(song)
        assertTrue("found: $r", r is ProviderResult.Found)
        return (r as ProviderResult.Found).candidates.map { CandidateCheck.check(it, song) }
    }

    @Test
    fun appleWordTimesAreRealAndKeepTheirSource() {
        val c = found(answer(track("amlyrics_kpoe", "apple", "word", sung.map { line(it) }))).single()
        assertEquals(LyricsProvider.LIRIQO, c.candidate.provider)
        assertEquals(LyricsOrigin.APPLE_MUSIC, c.candidate.origin)
        assertEquals(SyncLevel.WORD, c.level)
        assertNull("measured, not estimated", c.estimated)
        assertTrue(c.wordTimesUsable)
        assertTrue(c.sameRecording)
        // Milliseconds, as sent.
        assertEquals(10_000L, c.candidate.lines.first().startMs)
        assertEquals(11_150L, c.candidate.lines.first().pieces.last().startMs)
    }

    @Test
    fun syllablesAreSeenInTheData() {
        val syllables = listOf(
            listOf("Cuan" to (10_000L to 10_150L), "do " to (10_160L to 10_300L), "la " to (10_320L to 10_400L), "no" to (10_420L to 10_700L), "che" to (10_710L to 11_600L)),
        ) + sung.drop(1)
        val c = found(answer(track("kugou", null, "word", syllables.map { line(it) }))).single()
        assertEquals(LyricsOrigin.KUGOU, c.candidate.origin)
        // It says «word»; the data has syllables.
        assertEquals(SyncLevel.SYLLABLE, c.level)
        assertEquals(1, c.syllableLines)
        assertTrue(c.wordTimesUsable)
    }

    @Test
    fun wordTimesSharedOutByLengthAreEstimatedEvenIfNotLabelled() {
        val lines = listOf(
            estimatedLine(10_000, "cuando la noche cae despacio"),
            estimatedLine(14_000, "y las luces se van apagando"),
            estimatedLine(18_000, "me quedo aquí contigo siempre"),
        )
        val c = found(answer(track("ytm_line", "youtube", "word", lines))).single()
        assertEquals(SyncLevel.WORD, c.level)
        assertNotNull("same time per letter: an estimate", c.estimated)
        assertFalse("estimated word times are never used as real", c.wordTimesUsable)
        assertTrue("its line times still can", c.lineTimesUsable)
    }

    @Test
    fun lrclibWordsyncIsEstimatedByItsOwnLabel() {
        // Even with times that look sung: LiriQo says it spreads LRCLIB's lines over the words.
        val c = found(answer(track("lrclib_wordsync", null, "word", sung.map { line(it) }))).single()
        assertEquals(LyricsOrigin.LRCLIB, c.candidate.origin)
        assertNotNull(c.estimated)
        assertFalse(c.wordTimesUsable)
        assertTrue(c.lineTimesUsable)
    }

    @Test
    fun realVersionsAreOfferedBeforeEstimatedOnes() {
        val checked = found(
            answer(
                track("lrclib_wordsync", null, "word", sung.map { line(it) }),
                track("kugou", null, "word", sung.map { line(it) }),
                track("amlyrics_kpoe", "apple", "word", sung.map { line(it) }),
            )
        )
        val ranked = CandidateCheck.rank(checked).map { it.candidate.origin to (it.estimated != null) }
        assertEquals(
            listOf(LyricsOrigin.APPLE_MUSIC to false, LyricsOrigin.KUGOU to false, LyricsOrigin.LRCLIB to true),
            ranked,
        )
    }

    @Test
    fun timesInSecondsAreRecognised() {
        val c = found(answer(track("netease", null, "word", sung.map { line(it, scale = 0.001) }))).single()
        assertEquals(10_000L, c.candidate.lines.first().startMs)
        assertEquals(SyncLevel.WORD, c.level)
    }

    @Test
    fun onlyTitleArtistAndLengthAreSent() {
        server.enqueue(MockResponse().setBody(answer(track("kugou", null, "word", sung.map { line(it) }))))
        source.candidates(song)
        val request = server.takeRequest()
        val url = request.requestUrl!!
        assertEquals("/v1/lyrics", url.encodedPath)
        assertEquals(setOf("title", "artist", "duration", "debug"), url.queryParameterNames)
        assertEquals("Canción de Prueba", url.queryParameter("title"))
        assertEquals("Artista Inventado", url.queryParameter("artist"))
        assertEquals("200", url.queryParameter("duration"))
        assertNull("never the Jellyfin token", request.getHeader("Authorization"))
        assertNull(request.getHeader("X-Emby-Token"))
    }

    @Test
    fun temporaryErrorsAreNotAbsenceOfLyrics() {
        for (code in listOf(429, 500, 502, 503)) {
            server.enqueue(MockResponse().setResponseCode(code))
            val r = source.candidates(song)
            assertTrue("$code: $r", r is ProviderResult.Failed)
            r as ProviderResult.Failed
            assertEquals(code, r.httpCode)
            assertTrue("$code can be retried", r.retryable)
        }
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val timeout = source.candidates(song)
        assertTrue("no answer: $timeout", timeout is ProviderResult.Failed && timeout.retryable)
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        val cut = source.candidates(song)
        assertTrue("connection cut: $cut", cut is ProviderResult.Failed && cut.retryable)
        server.enqueue(MockResponse().setBody("<html>Bad gateway</html>"))
        assertTrue(source.candidates(song) is ProviderResult.Failed)
    }

    @Test
    fun aRejectedSearchIsAnErrorThatRetryingWillNotFix() {
        server.enqueue(MockResponse().setResponseCode(400))
        val r = source.candidates(song)
        assertTrue(r is ProviderResult.Failed && !r.retryable)
    }

    @Test
    fun nothingFoundIsNotFound() {
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(ProviderResult.NotFound, source.candidates(song))
        server.enqueue(MockResponse().setBody(answer()))
        assertEquals(ProviderResult.NotFound, source.candidates(song))
        // A version without any timed line is not offered.
        server.enqueue(MockResponse().setBody(answer("""{"provider":"kugou","syncLevel":"none","timed":[]}""")))
        assertEquals(ProviderResult.NotFound, source.candidates(song))
    }
}
