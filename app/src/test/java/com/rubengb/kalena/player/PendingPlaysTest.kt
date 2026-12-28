package com.rubengb.kalena.player

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.scrobble.JellyfinPlaybackSink
import com.rubengb.kalena.player.scrobble.PendingPlays
import com.rubengb.kalena.player.scrobble.PlayEvent
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.net.ConnectException

/** 3.19.15: what is heard without connection reaches Jellyfin's play counts later, once and with its date. */
class PendingPlaysTest {
    @get:Rule val dir = TemporaryFolder()
    private lateinit var server: MockWebServer
    private lateinit var api: JellyfinApi
    private val requests = mutableListOf<String>()
    @Volatile private var offline = false
    @Volatile private var code = 200
    @Volatile private var lost = false
    @Volatile private var lastPlayed: String? = null
    private var user = "u1"
    private var reset: Long? = null
    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(dir.root, "plays.json")
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val path = request.path.orEmpty()
                    synchronized(requests) { requests += path }
                    if (path.startsWith("/Items/")) {
                        return MockResponse().setBody("""{"Id":"s1","Name":"x","UserData":{"LastPlayedDate":${lastPlayed?.let { "\"$it\"" }}}}""")
                    }
                    if (lost && !path.endsWith("Progress") && !path.endsWith("Stopped")) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                    return MockResponse().setResponseCode(if ("/bad" in path) 500 else code)
                }
            }
            start()
        }
        val client = OkHttpClient.Builder().retryOnConnectionFailure(false)
            .addInterceptor { if (offline) throw ConnectException("sin red") else it.proceed(it.request()) }.build()
        api = Retrofit.Builder().baseUrl(server.url("/")).client(client)
            .addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType()))
            .build().create(JellyfinApi::class.java)
    }

    @After fun tearDown() = server.shutdown()

    private fun plays() = PendingPlays(file, JellyfinJson.instance, api, { user }, { reset })

    private fun song(id: String) = Song(id, "Canción", emptyList(), null, null, null, 200_000, null, null, null, null, false, 0, null, null, null, null)
    private fun at(id: String, positionMs: Long, t: Long) = PlayEvent(song(id), "p-$id", positionMs, false, false, "RepeatNone", false, timestampMs = t)

    private suspend fun hear(sink: JellyfinPlaybackSink, id: String, from: Long) {
        sink.onStart(at(id, 0, from))
        sink.onStop(at(id, 200_000, from + 200_000), completed = true)
    }

    private fun marks() = synchronized(requests) { requests.filter { it.startsWith("/UserPlayedItems/") } }

    @Test
    fun heardOfflineIsSentLaterOnceWithItsDate() = runBlocking {
        offline = true
        val sink = JellyfinPlaybackSink(api, plays())
        hear(sink, "s1", 1_000_000)
        hear(sink, "s2", 1_300_000)
        assertEquals(0, marks().size)
        // Kalena closed and opened again: they are still there.
        val again = plays()
        assertEquals(listOf("s1", "s2"), again.all().map { it.id })
        offline = false
        again.flush()
        again.flush()
        assertEquals(2, marks().size)
        assertEquals("/UserPlayedItems/s1?userId=u1&datePlayed=1970-01-01T00%3A20%3A00Z", marks().first())
        assertTrue(plays().all().isEmpty())
    }

    @Test
    fun heardOnlineIsNotKept() = runBlocking {
        val p = plays()
        hear(JellyfinPlaybackSink(api, p), "s1", 1_000_000)
        assertTrue(p.all().isEmpty())
        assertEquals(0, marks().size)
    }

    @Test
    fun theNextListenSendsWhatWasWaiting() = runBlocking {
        val p = plays()
        val sink = JellyfinPlaybackSink(api, p)
        offline = true
        hear(sink, "s1", 1_000_000)
        offline = false
        hear(sink, "s2", 2_000_000)
        assertEquals(1, marks().size)
        assertTrue(p.all().isEmpty())
    }

    @Test
    fun anAnswerLostOnTheWayIsAskedAboutFirst() = runBlocking {
        lost = true
        val p = plays()
        val t = 1_800_000_000_000L
        hear(JellyfinPlaybackSink(api, p), "s1", t)
        assertTrue(p.all().single().unsure)
        lost = false
        // Jellyfin had counted it: not again.
        lastPlayed = java.time.Instant.ofEpochMilli(t + 200_500).toString()
        p.flush()
        assertEquals(0, marks().size)
        assertTrue(p.all().isEmpty())
        // It had not.
        p.add("s1", t + 900_000, unsure = true)
        p.flush()
        assertEquals(1, marks().size)
    }

    @Test
    fun aServerNotReadyKeepsThemAndASongGoneIsForgotten() = runBlocking {
        val p = plays()
        p.add("s1", 1_000, unsure = false)
        code = 503
        p.flush()
        assertEquals(1, p.all().size)
        code = 404
        p.flush()
        assertTrue(p.all().isEmpty())
    }

    @Test
    fun aLaterListenElsewhereKeepsItsDate() = runBlocking {
        val p = plays()
        p.add("s1", 1_000_000, unsure = false)
        lastPlayed = "1970-01-01T02:00:00.0000000Z"
        p.flush()
        assertTrue(marks().single().endsWith("datePlayed=1970-01-01T02%3A00%3A00Z"))
    }

    @Test
    fun oneThatAlwaysFailsDoesNotHoldUpTheOthers() = runBlocking {
        val p = plays()
        p.add("bad", 1_000, unsure = false)
        p.add("s2", 2_000, unsure = false)
        p.flush()
        assertEquals(listOf("bad"), p.all().map { it.id })
    }

    @Test
    fun countedJustBeforeFailingIsNotCountedAgain() = runBlocking {
        val p = plays()
        p.add("s1", 1_000_000, unsure = false)
        code = 500
        p.flush()
        // Jellyfin had written it down, and only then something of its own failed.
        lastPlayed = java.time.Instant.ofEpochMilli(1_000_000).toString()
        code = 200
        p.flush()
        assertEquals(1, marks().size)
        assertTrue(p.all().isEmpty())
    }

    @Test
    fun aServerFailingWithAllOfThemIsLeftAlone() = runBlocking {
        val p = plays()
        repeat(10) { p.add("s$it", 1_000L * it, unsure = false) }
        code = 500
        p.flush()
        assertEquals(3, marks().size)
        assertEquals(10, p.all().size)
    }

    @Test
    fun anotherAccountsAreNotSentAndAResetForgetsTheOlder() = runBlocking {
        val p = plays()
        p.add("s1", 1_000, unsure = false)
        user = "u2"
        p.add("s2", 1_000, unsure = false)
        p.add("s3", 9_000, unsure = false)
        reset = 5_000
        p.flush()
        assertEquals(1, marks().size)
        assertTrue(marks().single().startsWith("/UserPlayedItems/s3?userId=u2"))
        assertEquals(listOf("s1"), p.all().map { it.id })
    }
}
