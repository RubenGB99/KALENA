package com.rubengb.kalena.data.library

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.Collections

/** «Separar colaboraciones» against a fake Jellyfin (routes and shapes from the Jellyfin sources). */
class CollaborationSplitterTest {
    private lateinit var server: MockWebServer
    private lateinit var api: JellyfinApi
    private val requests = Collections.synchronizedList(mutableListOf<RecordedRequest>())
    @Volatile private var refreshed = false
    @Volatile private var scans = 0
    /** The songs as Jellyfin has them: joined until read again, the new artists' pages only after a scan. */
    private fun song(id: String): String = when {
        !refreshed -> """{"Id":"$id","Type":"Audio","Artists":["KAROL G, Judeline, rusowsky"],"ArtistItems":[{"Name":"KAROL G, Judeline, rusowsky","Id":"a1"}]}"""
        scans == 0 -> """{"Id":"$id","Type":"Audio","Artists":["KAROL G","Judeline","rusowsky"],"ArtistItems":[{"Name":"KAROL G","Id":"k"}]}"""
        else -> """{"Id":"$id","Type":"Audio","Artists":["KAROL G","Judeline","rusowsky"],"ArtistItems":[{"Name":"KAROL G","Id":"k"},{"Name":"Judeline","Id":"j"},{"Name":"rusowsky","Id":"r"}]}"""
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                val path = request.path!!
                return when {
                    path.startsWith("/Library/VirtualFolders/LibraryOptions") -> MockResponse().setResponseCode(204)
                    path.startsWith("/Library/VirtualFolders") -> MockResponse().setBody(
                        """[{"Name":"Películas","CollectionType":"movies","ItemId":"mov","LibraryOptions":{"Enabled":true}},
                           {"Name":"Otra","CollectionType":"music","ItemId":"other","LibraryOptions":{"Enabled":true,"PathInfos":[]}},
                           {"Name":"Música","CollectionType":"music","ItemId":"lib","LibraryOptions":{"Enabled":true,"PathInfos":[{"Path":"/music"}],
                            "UseCustomTagDelimiters":false,"CustomTagDelimiters":["/","|",";","\\"],"DelimiterWhitelist":[],"SaveLyricsWithMedia":true}}]""",
                    )
                    // The person sees the music library «lib» (and the movies), not «other».
                    path.startsWith("/UserViews") -> MockResponse().setBody("""{"Items":[{"Id":"lib"},{"Id":"mov"}],"TotalRecordCount":2,"StartIndex":0}""")
                    path.contains("other") -> MockResponse().setResponseCode(401)
                    path.startsWith("/Artists") -> MockResponse().setBody(
                        """{"Items":[{"Id":"a1","Name":"KAROL G, Judeline, rusowsky","Type":"MusicArtist"},{"Id":"a2","Name":"Tyler, The Creator","Type":"MusicArtist"},
                           {"Id":"a3","Name":"Aitana","Type":"MusicArtist"}],"TotalRecordCount":3,"StartIndex":0}""",
                    )
                    path.startsWith("/Items/") && path.contains("/Refresh") -> { refreshed = true; MockResponse().setResponseCode(204) }
                    path.startsWith("/Library/Refresh") -> { scans++; MockResponse().setResponseCode(204) }
                    // A whole library's songs: one more joined name that is on no artist card.
                    path.startsWith("/Items?") && path.contains("parentId=lib") -> MockResponse().setBody(
                        """{"Items":[{"Id":"s1","Type":"Audio","AlbumId":"al1","Artists":["KAROL G, Judeline, rusowsky"]},
                           {"Id":"s3","Type":"Audio","AlbumId":"al2","Artists":["Kygo"],"AlbumArtists":[{"Name":"Kygo, Khalid, Gryffin","Id":"x"}]},
                           {"Id":"s4","Type":"Audio","AlbumId":"al3","Artists":["Aitana"]}],"TotalRecordCount":3,"StartIndex":0}""",
                    )
                    path.startsWith("/Items?") && path.contains("ids=") -> MockResponse().setBody(
                        """{"Items":[${song("s1")},${song("s2")}],"TotalRecordCount":2,"StartIndex":0}""",
                    )
                    path.startsWith("/Items?") && path.contains("artistIds=a1") -> MockResponse().setBody(
                        """{"Items":[{"Id":"s1","Name":"BbY WOW","Type":"Audio","AlbumId":"al1"},{"Id":"s2","Name":"Otra","Type":"Audio","AlbumId":"al1"}],"TotalRecordCount":2,"StartIndex":0}""",
                    )
                    path.startsWith("/Items?") -> MockResponse().setBody("""{"Items":[],"TotalRecordCount":0,"StartIndex":0}""")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(JellyfinApi::class.java)
    }

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun findsTheJoinedArtistsAndSplitsThemInJellyfin() = runBlocking {
        var done = false
        val splitter = CollaborationSplitter(api, { "user" }, CoroutineScope(SupervisorJob() + Dispatchers.IO), pollMs = 10) { done = true }
        splitter.read()
        val ready = withTimeout(10_000) { splitter.state.first { it is CollaborationSplitter.State.Ready } } as CollaborationSplitter.State.Ready
        // Only names with a delimiter; the well-known one offered whole.
        assertEquals(
            listOf("KAROL G, Judeline, rusowsky" to false, "Kygo, Khalid, Gryffin" to false, "Tyler, The Creator" to true),
            ready.candidates.map { it.name to it.whole },
        )
        assertEquals(listOf("/", "|", ";", "\\", ","), ready.delimiters)

        splitter.start(ready, setOf("Tyler, The Creator"))
        val end = withTimeout(10_000) { splitter.state.first { it is CollaborationSplitter.State.Done || it is CollaborationSplitter.State.Failed } }
        assertEquals(CollaborationSplitter.State.Done(artists = 2, songs = 3), end)
        assertTrue(done)

        // The music library's options, all of them kept, with the separation on.
        // A library this person cannot open is never asked for (it would sign them out).
        assertTrue(requests.none { it.path!!.contains("parentId=other") })
        val saved = requests.first { it.path!!.startsWith("/Library/VirtualFolders/LibraryOptions") && it.body.clone().readUtf8().contains("\"lib\"") }
        val body = Json.parseToJsonElement(saved.body.readUtf8()).jsonObject
        assertEquals("lib", body["Id"]!!.jsonPrimitive.content)
        val options = body["LibraryOptions"] as JsonObject
        assertTrue(options["UseCustomTagDelimiters"]!!.jsonPrimitive.boolean)
        assertEquals(listOf("/", "|", ";", "\\", ","), options["CustomTagDelimiters"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("Tyler, The Creator"), options["DelimiterWhitelist"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertTrue(options["SaveLyricsWithMedia"]!!.jsonPrimitive.boolean)
        assertEquals("/music", options["PathInfos"]!!.jsonArray.first().jsonObject["Path"]!!.jsonPrimitive.content)

        // Songs read again from their files (all their data), then their album; then a scan.
        val refreshes = requests.filter { it.path!!.contains("/Refresh?") }.map { it.path!! }
        assertEquals(5, refreshes.size)
        assertTrue(refreshes.any { it.startsWith("/Items/s3/") } && refreshes.none { it.startsWith("/Items/s4/") })
        assertTrue(refreshes.filter { it.startsWith("/Items/s") }.all { it.contains("metadataRefreshMode=FullRefresh") && it.contains("replaceAllMetadata=true") && it.contains("replaceAllImages=false") })
        assertTrue(refreshes.single { it.startsWith("/Items/al1") }.contains("replaceAllMetadata=false"))
        // Scanned once the songs were read again, and only once: after it, every artist has a page.
        assertEquals(1, requests.count { it.method == "POST" && it.path == "/Library/Refresh" })
        val firstScan = requests.indexOfFirst { it.path == "/Library/Refresh" }
        assertTrue(requests.indexOfLast { it.path!!.contains("/Refresh?") } < firstScan)
        // The whole one's songs are not touched.
        assertTrue(requests.none { it.path!!.contains("artistIds=a2") })
    }
}
