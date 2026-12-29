package com.rubengb.kalena.data.repository

import android.app.Application
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.search.SearchIndex
import com.rubengb.kalena.data.session.SessionState
import com.rubengb.kalena.data.session.StoredSession
import com.rubengb.kalena.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/** 3.19.20: Buscar and «Reproducción automática» against a server that searches as Jellyfin does. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SearchLibraryTest {
    private class S(val id: String, val name: String, val artist: String, val album: String, val genre: String, val plays: Int)

    private val songs = mutableListOf(
        S("m", "MALAMENTE", "Rosalía", "El mal querer", "Pop", 40), S("d", "DESPECHÁ", "Rosalía", "MOTOMAMI", "Pop", 90), S("s", "SAOKO", "Rosalía", "MOTOMAMI", "Pop", 10),
        S("t", "Tití Me Preguntó", "Bad Bunny", "Un Verano Sin Ti", "Latina", 60), S("l", "Love Story", "Taylor Swift", "Fearless", "Pop", 80), S("r", "Rosario", "Otro", "Nada", "Rock", 0),
        S("a", "Alpha", "Aitana", "Alpha", "Pop", 30), S("b", "Las Babys", "Aitana", "Alpha", "Pop", 5),
    )
    private lateinit var server: MockWebServer
    private lateinit var library: LibraryRepository
    @Volatile private var idsFail = false

    private fun song(s: S) = """{"Id":"${s.id}","Name":"${s.name}","Type":"Audio","Album":"${s.album}","AlbumId":"al${s.album}","AlbumArtist":"${s.artist}","Artists":["${s.artist}"],"ArtistItems":[{"Name":"${s.artist}","Id":"ar${s.artist}"}],"Genres":["${s.genre}"],"ProductionYear":2020,"RunTimeTicks":2000000000,"UserData":{"PlayCount":${s.plays}}}"""
    private fun thing(id: String, name: String, type: String) = """{"Id":"$id","Name":"$name","Type":"$type"}"""

    @Before
    fun setUp() {
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    val url = request.requestUrl!!
                    val term = url.queryParameter("searchTerm")?.let(SearchIndex::fold)
                    val ids = url.queryParameter("ids")?.split(',')?.toSet()
                    if (ids != null && idsFail) return MockResponse().setResponseCode(500)
                    val types = url.queryParameter("includeItemTypes").orEmpty()
                    val albums = songs.map { it.album }.distinct().map { thing("al$it", it, "MusicAlbum") to it }
                    val artists = songs.map { it.artist }.distinct().map { thing("ar$it", it, "MusicArtist") to it }
                    fun List<Pair<String, String>>.found(prefix: String) = filter { (_, n) -> (term == null || term in SearchIndex.fold(n)) && (ids == null || prefix + n in ids) }.map { it.first }
                    val items = when {
                        "InstantMix" in url.encodedPath -> songs.filter { it.genre == "Pop" }.map(::song)
                        url.encodedPath.startsWith("/Artists") -> artists.found("ar")
                        types == "Playlist" -> emptyList()
                        types == "MusicAlbum" -> albums.found("al")
                        types == "Audio" -> songs.filter { (term == null || term in SearchIndex.fold(it.name)) && (ids == null || it.id in ids) }.map(::song)
                        else -> albums.found("al") + artists.found("ar")
                    }
                    return MockResponse().setBody("""{"Items":[${items.joinToString(",")}],"TotalRecordCount":${items.size}}""")
                }
            }
            start()
        }
        val container = AppContainer(RuntimeEnvironment.getApplication())
        val f = com.rubengb.kalena.data.session.SessionManager::class.java.getDeclaredField("_state").apply { isAccessible = true }
        Thread.sleep(300)
        @Suppress("UNCHECKED_CAST")
        (f.get(container.sessionManager) as MutableStateFlow<SessionState>).value = SessionState.Active(StoredSession("srv", null, "u1", "u", "http://jellyfin.test", null, "t"))
        val api = Retrofit.Builder().baseUrl(server.url("/")).addConverterFactory(JellyfinJson.instance.asConverterFactory("application/json".toMediaType())).build().create(JellyfinApi::class.java)
        library = LibraryRepository(api, container.sessionManager, container.cache, container.favorites, container.settings)
    }

    @After fun tearDown() = server.shutdown()

    @Test
    fun withAMistakeItFindsTheArtistAndTheirMusic() = runBlocking {
        // As until now, before the names are read: Jellyfin finds nothing.
        assertTrue(library.search("roslia").isEmpty)
        library.warmSearch()
        val r = library.search("roslia")
        assertEquals("Rosalía", r.bestArtist()?.name)
        assertEquals(listOf("d", "m", "s"), r.songs.map { it.id })
        assertEquals(setOf("El mal querer", "MOTOMAMI"), r.albums.map { it.title }.toSet())
    }

    @Test
    fun artistAndTitleTogetherIsTheSong() = runBlocking {
        library.warmSearch()
        val r = library.search("malamente rosalia")
        assertNull(r.bestArtist())
        assertEquals("m", r.songs.first().id)
    }

    @Test
    fun anAccentLessNameIsTheArtist() = runBlocking {
        library.warmSearch()
        assertEquals("Rosalía", library.search("rosalia").bestArtist()?.name)
        // An album or a song named as written, not by an artist so named: the song.
        assertNull(library.search("alpha").bestArtist())
    }

    @Test
    fun whatHasJustComeInIsFoundTooAndBeforeAnyGuess() = runBlocking {
        library.warmSearch()
        songs += S("n", "Rosas nuevas", "Nueva", "Recién", "Pop", 0)
        assertEquals("n", library.search("rosas").songs.first().id)
        songs += S("j", "夜に駆ける", "YOASOBI", "Yoru", "Pop", 0)
        assertEquals("j", library.search("駆け").songs.first().id)
    }

    @Test
    fun ifWhatIsMissingCannotBeReadTheRestIsShown() = runBlocking {
        library.warmSearch()
        idsFail = true
        assertEquals("m", library.search("malamente").songs.first().id)
        assertTrue(library.search("roslia").songs.isEmpty())
    }

    @Test
    fun itGoesOnWithTheSameStyle() = runBlocking {
        val file = java.io.File.createTempFile("lite", ".gz").also { it.delete() }
        library.liteFile = file
        // Mobile data and nothing on the phone: Jellyfin's mix, as always.
        assertTrue(library.keepGoing(listOf("m"), setOf("m"), emptyList(), emptyMap(), emptyMap(), 25, mayReadLibrary = false).isEmpty())
        library.warmSearch()
        assertTrue(file.exists())
        // Kalena closed and opened again: from its copy.
        val f = LibraryRepository::class.java.getDeclaredField("lite").apply { isAccessible = true }
        f.set(library, null)
        val next = library.keepGoing(listOf("m"), setOf("m", "d"), emptyList(), emptyMap(), emptyMap(), 25, mayReadLibrary = false).map { it.id }
        assertEquals(setOf("s", "l", "a", "b"), next.toSet())
    }
}
