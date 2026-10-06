package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.recognition.AudioClip
import com.rubengb.kalena.data.recognition.AuddEndpoint
import com.rubengb.kalena.data.recognition.AuddRecognitionProvider
import com.rubengb.kalena.data.recognition.AuddResponseParser
import com.rubengb.kalena.data.recognition.AuddTarget
import com.rubengb.kalena.data.recognition.ProviderAvailability
import com.rubengb.kalena.data.recognition.ProviderResult
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.SpotifyCheck
import com.rubengb.kalena.data.recognition.SpotifyLinks
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AuddRecognitionProviderTest {

    private val json = JellyfinJson.instance
    private lateinit var server: MockWebServer

    private class FakeEndpoint(var url: String?, var exhausted: Boolean = false) : AuddEndpoint {
        var quotaReported = false
        override suspend fun target() = url?.let { AuddTarget(it, formFields = mapOf("api_token" to "secret-test-token")) }
        override suspend fun isQuotaExhausted() = exhausted
        override suspend fun onQuotaExhausted() {
            quotaReported = true
        }
    }

    private fun fixture(name: String) = javaClass.getResource("/audd/$name")!!.readText()

    private val clip = AudioClip.fromPcm(ByteArray(2000) { 1 }, 2000, 1000)

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() = server.shutdown()

    private fun provider(endpoint: AuddEndpoint) =
        AuddRecognitionProvider(OkHttpClient(), json, endpoint, requireHttps = false)

    @Test
    fun sendsOneMultipartRequestWithTheDocumentedFields() = runTest {
        server.enqueue(MockResponse().setBody(fixture("recognize_with_metadata.json")))
        val result = provider(FakeEndpoint(server.url("/").toString())).identify(clip)

        assertEquals(1, server.requestCount)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertTrue(request.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
        val body = request.body.readUtf8()
        // A form field: its disposition line, any part headers, a blank line, then the value.
        fun field(name: String) = Regex("name=\"$name\"\r\n(?:[^\r\n]+\r\n)*\r\n([^\r\n]*)").find(body)?.groupValues?.get(1)
        assertEquals("secret-test-token", field("api_token"))
        assertEquals("apple_music,spotify", field("return"))
        assertEquals("es", field("market"))
        assertTrue(body.contains("name=\"file\"; filename=\"clip.wav\""))
        assertTrue(body.contains("RIFF"))
        assertTrue(result is ProviderResult.Match)
    }

    @Test
    fun readsTheOfficialResponseFields() {
        val result = AuddResponseParser.parse(json, fixture("recognize_with_metadata.json")) as ProviderResult.Match
        val song = result.song
        assertEquals("Everybody Wants To Rule The World", song.title)
        assertEquals("Tears For Fears", song.artist)
        assertEquals("Songs From The Big Chair", song.album)
        assertEquals("2014-11-10", song.releaseDate)
        assertEquals("GBUM71403885", song.isrc)
        assertEquals(261013L, song.durationMs)
        assertTrue(song.artworkUrl!!.endsWith("/600x600bb.jpg"))
        val spotify = song.spotify!!
        assertEquals("5B9qVIyjqeWkeOAp2tJgqL", spotify.id)
        assertEquals("https://open.spotify.com/track/5B9qVIyjqeWkeOAp2tJgqL", spotify.url)
        assertEquals(listOf("Tears For Fears"), spotify.artists)
        assertEquals("GBUM71403885", spotify.isrc)
        assertEquals("00:56", result.diagnostics["timecode"])
        // The Apple Music preview is preferred over Spotify's.
        assertTrue(song.previewUrl!!.startsWith("https://audio-ssl.itunes.apple.com/"))
        // Same ISRC in the music data and in Spotify: the link is offered as it came.
        assertEquals(SpotifyCheck.IsrcMatch("https://open.spotify.com/track/5B9qVIyjqeWkeOAp2tJgqL"), SpotifyLinks.check(song))
    }

    @Test
    fun nullResultIsNoMatch() {
        val result = AuddResponseParser.parse(json, """{"status":"success","result":null}""")
        assertTrue(result is ProviderResult.NoMatch)
    }

    @Test
    fun documentedErrorCodesAreMapped() {
        fun kind(code: Int) = (AuddResponseParser.parse(json, """{"status":"error","error":{"error_code":$code,"error_message":"x"}}""") as ProviderResult.Error).kind
        assertEquals(RecognitionError.AUTHENTICATION, kind(900))
        assertEquals(RecognitionError.QUOTA_EXHAUSTED, kind(901))
        assertEquals(RecognitionError.QUOTA_EXHAUSTED, kind(902))
        assertEquals(RecognitionError.RATE_LIMITED, kind(611))
        assertEquals(RecognitionError.AUDIO_REJECTED, kind(300))
        assertEquals(RecognitionError.AUDIO_REJECTED, kind(400))
        assertEquals(RecognitionError.AUDIO_REJECTED, kind(500))
        assertEquals(RecognitionError.SERVICE, kind(700))
    }

    @Test
    fun invalidAnswerIsReported() {
        assertEquals(RecognitionError.INVALID_RESPONSE, (AuddResponseParser.parse(json, "<html>") as ProviderResult.Error).kind)
    }

    @Test
    fun quotaErrorIsRememberedSoNothingMoreIsSent() = runTest {
        server.enqueue(MockResponse().setBody("""{"status":"error","error":{"error_code":901,"error_message":"limit"}}"""))
        val endpoint = FakeEndpoint(server.url("/").toString())
        val result = provider(endpoint).identify(clip)
        assertEquals(RecognitionError.QUOTA_EXHAUSTED, (result as ProviderResult.Error).kind)
        assertTrue(endpoint.quotaReported)
        endpoint.exhausted = true
        assertEquals(ProviderAvailability.Unavailable(RecognitionError.QUOTA_EXHAUSTED), provider(endpoint).availability())
    }

    @Test
    fun httpErrorsAreNotRetried() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody("""{"status":"success","result":null}"""))
        val result = provider(FakeEndpoint(server.url("/").toString())).identify(clip)
        assertEquals(RecognitionError.SERVICE, (result as ProviderResult.Error).kind)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun tooManyRequestsIsRateLimited() = runTest {
        server.enqueue(MockResponse().setResponseCode(429))
        val result = provider(FakeEndpoint(server.url("/").toString())).identify(clip)
        assertEquals(RecognitionError.RATE_LIMITED, (result as ProviderResult.Error).kind)
    }

    @Test
    fun withoutTokenNothingIsSent() = runTest {
        val p = provider(FakeEndpoint(null))
        assertEquals(ProviderAvailability.NotConfigured, p.availability())
        assertEquals(RecognitionError.NOT_CONFIGURED, (p.identify(clip) as ProviderResult.Error).kind)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun targetNeverPrintsTheToken() {
        val text = AuddTarget("https://api.audd.io/", formFields = mapOf("api_token" to "secret-test-token")).toString()
        assertFalse(text.contains("secret"))
    }

    @Test
    fun wavHeaderDescribesTheClip() {
        val wav = AudioClip.fromPcm(ByteArray(88_200), 88_200, 44_100)
        assertEquals(44 + 88_200, wav.wav.size)
        assertEquals("RIFF", String(wav.wav, 0, 4))
        assertEquals("WAVE", String(wav.wav, 8, 4))
        assertEquals(1000L, wav.durationMs)
        wav.clear()
        assertTrue(wav.wav.all { it == 0.toByte() })
    }
}
