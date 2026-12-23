package com.rubengb.kalena.data.genres

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
    /** A proxy that says «not found» to everything while Jellyfin restarts. */
    private var down = false
    private var server = "s"

    @Before fun setUp() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path!!.substringBefore("?")
                if (path == "/Users/Me" && !down) return MockResponse().setBody("""{"Id":"u","Name":"R","Policy":{"IsAdministrator":$administrator}}""")
                val id = path.removePrefix("/Items/")
                if (down) return MockResponse().setResponseCode(404)
                if (request.method == "GET") return songs[id]?.let { MockResponse().setBody(it.toString()) } ?: MockResponse().setResponseCode(404)
                posts++
                if (refuse) return MockResponse().setResponseCode(500)
                // As Jellyfin: everything is replaced; the artists by ArtistItems, or kept when it does not come.
                val sent = Json.parseToJsonElement(request.body.readUtf8()).jsonObject
                val had = songs.getValue(id)
                val artists = (sent["ArtistItems"] as? JsonArray)?.let { l -> JsonArray(l.map { it.jsonObject.getValue("Name") }) } ?: had.getValue("Artists")
                val albumArtists = sent["AlbumArtists"].takeIf { it is JsonArray } ?: had.getValue("AlbumArtists")
                songs[id] = JsonObject(sent + mapOf("Artists" to artists, "ArtistItems" to had.getValue("ArtistItems"), "AlbumArtists" to albumArtists))
                return MockResponse().setResponseCode(204)
            }
        }
        web.start()
        listOf("a" to """["Rock"]""", "b" to """["Pop"]""", "c" to """["Dance","House"]""").forEach { (id, genres) ->
            songs[id] = Json.parseToJsonElement("""{"Id":"$id","Name":"Canción $id","Album":"Disco","IndexNumber":3,"LockData":false,"LockedFields":["Name"],"Genres":$genres,"GenreItems":[{"Name":"x","Id":"1"}],"Artists":["B","A","sin ficha"],"ArtistItems":[{"Name":"A","Id":"2"},{"Name":"B","Id":"3"}],"AlbumArtists":[{"Name":"A","Id":"2"}],"ProviderIds":{"MusicBrainzTrack":"mb-$id"},"Tags":["mía"],"NormalizationGain":-7.5}""").jsonObject
        }
    }

    @After fun tearDown() = web.shutdown()

    private val folder get() = java.io.File(dir.root, "originals")
    private fun genres(id: String) = songs[id]!!["Genres"].toString()

    private fun writer(wanted: Boolean = true): GenreWriter {
        val api = Retrofit.Builder().baseUrl(web.url("/")).client(OkHttpClient())
            .addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType())).build().create(JellyfinApi::class.java)
        return GenreWriter(api, server = { server }, user = { "u" }, originals = GenreOriginals(folder), wanted = { wanted })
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
        assertEquals(GenreWriter.Restored(2, 0), again.restore())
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

    @Test fun theArtistsStayAsTheyWere() = runBlocking {
        writer().save(listOf(song("a", "Rock") to "Pop"))
        assertEquals("""["B","A","sin ficha"]""", songs["a"]!!["Artists"].toString())
    }

    /** What it had cannot be kept (no room): the song is not changed. */
    @Test fun ifTheOriginalCannotBeKeptNothingIsChanged() = runBlocking {
        folder.writeText("not a folder")
        assertFalse(writer().save(listOf(song("a", "Rock") to "Pop")))
        assertEquals(0, posts)
        assertEquals("""["Rock"]""", genres("a"))
    }

    @Test fun aLineCutShortSpoilsOnlyItself() = runBlocking {
        writer().save(listOf(song("a", "Rock") to "Pop"))
        folder.listFiles()!!.single().appendText("""{"id":"zz","gen""")
        writer().save(listOf(song("c", "Dance", "House") to "Pop"))
        assertEquals(GenreWriter.Restored(2, 0), writer().restore())
        assertEquals("""["Rock"]""", genres("a")); assertEquals("""["Dance","House"]""", genres("c"))
    }

    @Test fun aProxySayingNotFoundLosesNothing() = runBlocking {
        writer().save(listOf(song("a", "Rock") to "Pop"))
        down = true
        assertEquals(GenreWriter.Restored(0, 1), writer().restore())
        down = false
        assertEquals(GenreWriter.Restored(1, 0), writer().restore())
        assertEquals("""["Rock"]""", genres("a"))
    }

    @Test fun aSongReallyGoneIsForgottenAndOneChangedByHandIsLeft() = runBlocking {
        val w = writer()
        w.save(listOf(song("a", "Rock") to "Pop", song("c", "Dance", "House") to "Pop"))
        songs.remove("a")
        songs["c"] = JsonObject(songs["c"]!! + ("Genres" to Json.parseToJsonElement("""["Jazz"]""")))
        assertEquals(GenreWriter.Restored(0, 0), w.restore())
        assertEquals("""["Jazz"]""", genres("c"))
        assertEquals(0, w.changed())
    }

    @Test fun anotherServersSongsAreItsOwn() = runBlocking {
        writer().save(listOf(song("a", "Rock") to "Pop"))
        server = "t"
        assertEquals(0, writer().changed())
        assertEquals(GenreWriter.Restored(0, 0), writer().restore())
        server = "s"
        assertEquals(1, writer().changed())
    }

    // ---- The whole way ([AppleGenres]): the library, Apple, and Jellyfin.

    private fun whole(scope: kotlinx.coroutines.CoroutineScope, wanted: () -> Boolean): AppleGenres {
        val client = OkHttpClient.Builder().addInterceptor(okhttp3.Interceptor { chain ->
            val url = chain.request().url.toString()
            val album = """{"wrapperType":"collection","collectionType":"Album","artistId":7,"collectionId":1,"artistName":"A","collectionName":"Disco","primaryGenreName":"Pop"}"""
            val body = when {
                "musicArtist" in url -> """{"results":[{"wrapperType":"artist","artistId":7,"artistName":"A"}]}"""
                "entity=album" in url -> """{"results":[$album]}"""
                else -> """{"results":[{"wrapperType":"track","kind":"song","collectionId":1,"trackNumber":3,"trackName":"Canción a","primaryGenreName":"Dance"},{"wrapperType":"track","kind":"song","collectionId":1,"trackNumber":4,"trackName":"Canción c","primaryGenreName":"Dance"}]}"""
            }
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("")
                .body(okhttp3.ResponseBody.create("text/html".toMediaType(), body)).build()
        }).build()
        val looks = com.rubengb.kalena.data.artwork.AppleLooks(client, JellyfinJson.instance, null).apply { backgroundGapMs = 1L }
        val api = Retrofit.Builder().baseUrl(web.url("/")).client(OkHttpClient())
            .addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType())).build().create(JellyfinApi::class.java)
        val library = object : AppleGenres.Library {
            override suspend fun allAlbums() = listOf("d1" to "Disco", "d2" to "No está").map { (id, t) ->
                com.rubengb.kalena.domain.model.Album(id = id, title = t, artists = listOf(com.rubengb.kalena.domain.model.ArtistRef("x", "A")), null, null, null, null, false, null)
            }
            override suspend fun mostHeardAlbumIds() = emptyList<String>()
            override suspend fun albumSongsGenres(albumId: String) = (if (albumId == "d1") listOf("a", "c") else listOf("b")).map { id ->
                val g = (songs.getValue(id)["Genres"] as JsonArray).map { it.toString().trim('"') }
                GenreSong(id, "Canción $id", 1, 3, g.firstOrNull(), g)
            }
        }
        return AppleGenres(library, looks, null, scope, server = { server }, writer = GenreWriter(api, { server }, { "u" }, GenreOriginals(folder), { wanted() }), pauseMs = 1L)
    }

    @Test fun fromAppleToJellyfinAndBack() = runBlocking {
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
        var on = false
        val g = whole(scope) { on }
        suspend fun until(what: () -> Boolean) = kotlinx.coroutines.withTimeout(20_000) { while (!what()) kotlinx.coroutines.delay(10) }
        g.start()
        until { runBlocking { g.songGenres().size == 3 } }
        assertEquals("with the setting off Jellyfin is not touched", 0, posts)
        // Turned on later: those already known are saved too.
        on = true
        g.start(again = true)
        until { posts == 2 }
        until { genres("c") == """["Dance"]""" }
        assertEquals("""["Dance"]""", genres("a"))
        assertEquals("a guess (album not at Apple) is never written", """["Pop"]""", genres("b"))
        // Restored while another round is going: nothing is left half-way.
        g.start(again = true)
        on = false
        assertEquals(GenreWriter.Restored(2, 0), g.restoreInJellyfin())
        assertEquals("""["Rock"]""", genres("a")); assertEquals("""["Dance","House"]""", genres("c"))
        // And turned on again, saved again.
        on = true
        g.start(again = true)
        until { genres("a") == """["Dance"]""" && genres("c") == """["Dance"]""" }
        scope.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
    }
}
