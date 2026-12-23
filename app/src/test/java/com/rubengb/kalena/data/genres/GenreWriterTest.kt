package com.rubengb.kalena.data.genres

import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** 3.12.5 (Rubén, 23-dic): Apple's genre in Jellyfin, on a server that, as Jellyfin, replaces the whole song with what it gets. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(application = android.app.Application::class)
class GenreWriterTest {
    @get:Rule val dir = TemporaryFolder()
    private val web = MockWebServer()
    private val songs = HashMap<String, JsonObject>()
    private var posts = 0
    private var administrator = true
    private var refuse = false

    @Before fun setUp() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!.substringBefore("?")
                if (path == "/Users/Me") return MockResponse().setBody("""{"Id":"u","Name":"R","Policy":{"IsAdministrator":$administrator}}""")
                val id = path.removePrefix("/Items/")
                if (request.method == "GET") return songs[id]?.let { MockResponse().setBody(it.toString()) } ?: MockResponse().setResponseCode(404)
                posts++
                if (refuse) return MockResponse().setResponseCode(500)
                songs[id] = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                return MockResponse().setResponseCode(204)
            }
        }
        web.start()
        listOf("a" to """["Rock"]""", "b" to """["Pop"]""", "c" to """["Dance","House"]""").forEach { (id, genres) ->
            songs[id] = Json.parseToJsonElement("""{"Id":"$id","Name":"Canción $id","Album":"Disco","IndexNumber":3,"LockData":false,"LockedFields":["Name"],"Genres":$genres,"GenreItems":[{"Name":"x","Id":"1"}],"ProviderIds":{"MusicBrainzTrack":"mb-$id"},"Tags":["mía"],"NormalizationGain":-7.5}""").jsonObject
        }
    }

    @After fun tearDown() = web.shutdown()

    private fun writer(wanted: Boolean = true): GenreWriter {
        val api = Retrofit.Builder().baseUrl(web.url("/")).client(OkHttpClient())
            .addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType())).build().create(JellyfinApi::class.java)
        return GenreWriter(api, server = { "s" }, user = { "u" }, store = JsonDiskCache(dir.root, JellyfinJson.instance), wanted = { wanted })
    }

    private fun song(id: String, vararg genres: String) = GenreSong(id, "Canción $id", 1, 3, genres.firstOrNull(), genres.toList())

    @Test fun onlyTheGenreChangesAndItCanBePutBack() = runBlocking {
        val before = HashMap(songs)
        val w = writer()
        assertTrue(w.on())
        assertTrue(w.save(listOf(song("a", "Rock") to "Pop", song("b", "Pop") to "Pop", song("c", "Dance", "House") to "Electrónica")))
        assertEquals("the one that was right is not touched", 2, posts)
        assertEquals("""["Pop"]""", songs["a"]!!["Genres"].toString())
        assertEquals("""["Name","Genres"]""", songs["a"]!!["LockedFields"].toString())
        val touched = setOf("Genres", "GenreItems", "LockedFields")
        listOf("a", "c").forEach { id -> assertEquals(before[id]!!.filterKeys { it !in touched }, songs[id]!!.filterKeys { it !in touched }) }
        assertEquals(before["b"], songs["b"])
        assertEquals(2, w.changed())
        // Kalena closed and opened: what they had is still known.
        val again = writer()
        assertEquals(2, again.restore())
        assertEquals("""["Rock"]""", songs["a"]!!["Genres"].toString())
        assertEquals("""["Dance","House"]""", songs["c"]!!["Genres"].toString())
        assertEquals("""["Name"]""", songs["c"]!!["LockedFields"].toString())
        assertEquals(0, again.changed())
    }

    @Test fun changedTwiceTheFirstIsTheOriginal() = runBlocking {
        val w = writer()
        w.save(listOf(song("a", "Rock") to "Pop")); w.save(listOf(song("a", "Pop") to "Dance"))
        w.restore()
        assertEquals("""["Rock"]""", songs["a"]!!["Genres"].toString())
    }

    @Test fun offOrNotAnAdministratorNothingIsWritten() = runBlocking {
        assertFalse(writer(wanted = false).on())
        administrator = false
        assertFalse(writer().on())
        assertEquals(0, posts)
    }

    @Test fun whatJellyfinRefusesIsNotTakenForSaved() = runBlocking {
        refuse = true
        assertFalse(writer().save(listOf(song("a", "Rock") to "Pop")))
        assertEquals("""["Rock"]""", songs["a"]!!["Genres"].toString())
    }
}
