package com.rubengb.kalena.data

import com.rubengb.kalena.data.jellyfin.ItemQuery
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.CreatePlaylistRequest
import com.rubengb.kalena.domain.mapper.toSong
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Verifies requests and responses against the Jellyfin REST contract (routes, query parameter
 * names and JSON shapes taken from the Jellyfin 12.1 sources).
 */
class JellyfinApiContractTest {
    private lateinit var server: MockWebServer
    private lateinit var api: JellyfinApi

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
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
    fun songsQueryAndParsing() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"Items":[{"Id":"1","Name":"Uno","Type":"Audio","RunTimeTicks":1800000000,"UserData":{"IsFavorite":false,"Key":"k"}}],"TotalRecordCount":321,"StartIndex":0}"""
            )
        )
        val result = api.items(
            ItemQuery("user").types(ItemQuery.AUDIO).recursive().sort(ItemQuery.SORT_NAME).page(0, 60).favoritesOnly().build()
        )
        assertEquals(321, result.totalRecordCount)
        assertEquals(180_000L, result.items.first().toSong().durationMs)
        val path = server.takeRequest().path!!
        assertTrue(path, path.startsWith("/Items?"))
        assertTrue(path.contains("userId=user"))
        assertTrue(path.contains("includeItemTypes=Audio"))
        assertTrue(path.contains("isFavorite=true"))
        assertTrue(path.contains("startIndex=0") && path.contains("limit=60"))
    }

    @Test
    fun favoritesUseUserFavoriteItemsRoute() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"IsFavorite":true,"Key":"k","ItemId":"abc"}"""))
        val data = api.markFavorite("abc", "user")
        assertTrue(data.isFavorite)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/UserFavoriteItems/abc?userId=user", request.path)

        server.enqueue(MockResponse().setBody("""{"IsFavorite":false,"Key":"k"}"""))
        api.unmarkFavorite("abc", "user")
        assertEquals("DELETE", server.takeRequest().method)
    }

    @Test
    fun playlistEditing() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"Id":"pl1"}"""))
        val created = api.createPlaylist(CreatePlaylistRequest(name = "Mi lista", ids = listOf("a", "b"), userId = "user"))
        assertEquals("pl1", created.id)
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body, body.contains("\"Name\":\"Mi lista\"") && body.contains("\"MediaType\":\"Audio\""))

        server.enqueue(MockResponse().setResponseCode(204))
        api.removeFromPlaylist("pl1", "e1,e2")
        val removePath = java.net.URLDecoder.decode(server.takeRequest().path!!, "UTF-8")
        assertEquals("/Playlists/pl1/Items?entryIds=e1,e2", removePath)

        server.enqueue(MockResponse().setResponseCode(204))
        api.movePlaylistItem("pl1", "e1", 3)
        assertEquals("/Playlists/pl1/Items/e1/Move/3", server.takeRequest().path)
    }

    @Test
    fun lyricsWithCues() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"Metadata":{"IsSynced":true},"Lyrics":[{"Text":"Hola mundo","Start":0,"Cues":[{"Position":0,"EndPosition":4,"Start":0,"End":5000000},{"Position":5,"EndPosition":10,"Start":5000000,"End":10000000}]}]}"""
            )
        )
        val lyrics = Lyrics.fromJellyfin(api.lyrics("song"))!!
        assertEquals(LyricsSync.WORD, lyrics.sync)
        assertEquals("/Audio/song/Lyrics", server.takeRequest().path)
    }

    @Test
    fun missingLyricsIs404() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        try {
            api.lyrics("song")
            throw AssertionError("expected 404")
        } catch (e: HttpException) {
            assertEquals(404, e.code())
        }
    }

    @Test
    fun playbackReportingRoutes() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        api.reportPlaybackStart(com.rubengb.kalena.data.jellyfin.dto.PlaybackProgressInfoDto(itemId = "1", positionTicks = 0))
        val request = server.takeRequest()
        assertEquals("/Sessions/Playing", request.path)
        assertTrue(request.body.readUtf8().contains("\"PlayMethod\":\"DirectPlay\""))
    }
}
