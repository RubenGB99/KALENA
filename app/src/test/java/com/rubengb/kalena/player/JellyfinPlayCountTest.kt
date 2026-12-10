package com.rubengb.kalena.player

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.scrobble.JellyfinPlaybackSink
import com.rubengb.kalena.player.scrobble.PlayEvent
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * 3.6.71 (Jorge, 11-dic: «las reproducciones cuentan al poner la canción»): Jellyfin adds a play on
 * `/Sessions/Playing`, so Kalena sends it only once the song has been heard 90 % (or to its end).
 */
class JellyfinPlayCountTest {
    private lateinit var server: MockWebServer
    private lateinit var sink: JellyfinPlaybackSink
    private val paths = mutableListOf<String>()

    @Before
    fun setUp() {
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    synchronized(paths) { paths += request.path.orEmpty() }
                    return MockResponse().setResponseCode(204)
                }
            }
            start()
        }
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(JellyfinApi::class.java)
        sink = JellyfinPlaybackSink(api)
    }

    @After
    fun tearDown() = server.shutdown()

    private val song = Song("s1", "Canción", emptyList(), null, null, null, 200_000, null, null, null, null, false, 0, null, null, null, null)

    private fun at(positionMs: Long, t: Long) = PlayEvent(song, "p1", positionMs, false, false, "RepeatNone", false, timestampMs = t)

    private fun starts() = synchronized(paths) { paths.count { it == "/Sessions/Playing" } }

    @Test
    fun aSkippedSongIsNeverCounted() = runBlocking {
        sink.onStart(at(0, 1_000))
        sink.onProgress(at(10_000, 11_000))
        sink.onStop(at(60_000, 61_000), completed = false)
        assertEquals(0, starts())
        assertEquals(listOf("/Sessions/Playing/Progress", "/Sessions/Playing/Progress", "/Sessions/Playing/Stopped"), synchronized(paths) { paths.toList() })
    }

    @Test
    fun aSongHeardNinetyPercentIsCountedOnce() = runBlocking {
        sink.onStart(at(0, 0))
        sink.onProgress(at(170_000, 170_000))
        sink.onProgress(at(180_000, 180_000))
        sink.onStop(at(200_000, 200_000), completed = true)
        assertEquals(1, starts())
    }

    @Test
    fun seekingToTheEndIsNotListening() = runBlocking {
        sink.onStart(at(0, 0))
        // Jumped to 95 % five seconds in: only 5 s heard.
        sink.onProgress(at(190_000, 5_000))
        assertEquals(0, starts())
    }

    @Test
    fun playedToItsEndCounts() = runBlocking {
        sink.onStart(at(0, 0))
        sink.onStop(at(200_000, 150_000), completed = true)
        assertEquals(1, starts())
    }
}
