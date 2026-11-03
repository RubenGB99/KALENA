package com.rubengb.kalena.data.radio

import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioCoversTest {
    private val deezer = """{"data":[
        {"title":"Otra canción","artist":{"name":"Karol G"},"album":{"cover_xl":"https://e-cdns/other.jpg"}},
        {"title":"China (feat. J Balvin)","artist":{"name":"Anuel AA"},"album":{"cover_xl":"https://e-cdns/china.jpg"}}
    ]}"""

    @Test fun cleansAndMatches() {
        assertEquals("karol g", RadioCovers.norm(RadioCovers.firstArtist("Karol G, Anuel AA, Daddy Yankee")))
        assertEquals("beyonce", RadioCovers.norm("Beyoncé"))
        assertEquals("China", RadioCovers.cleanTitle("China (feat. J Balvin) [Remix]"))
        assertEquals("Flowers", RadioCovers.cleanTitle("Flowers - Radio Edit"))
        assertTrue(RadioCovers.matches("anuel aa", "anuel aa"))
        assertTrue(!RadioCovers.matches("ana", "anuel aa"))
    }

    @Test fun libraryFirstThenDeezerOnlyWhenItMatches() = runBlocking {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody(deezer))
        server.enqueue(MockResponse().setBody(deezer))
        server.start()
        var asked = 0
        val covers = RadioCovers(OkHttpClient(), Json { ignoreUnknownKeys = true }, library = { t, _ -> asked++; if (t == "Mine") ArtworkRef("song1", "tag") else null }, deezerBase = server.url("/").toString())
        assertEquals("song1", covers.cover("Rubén - Mine")?.itemId)
        val china = covers.cover("Anuel AA - China")
        assertEquals("https://e-cdns/china.jpg", china?.tag)
        // Remembered: no second request for the same song.
        assertEquals(china, covers.cover("ANUEL AA - China"))
        assertNull(covers.cover("Nadie - Nada"))
        assertNull(covers.cover("Sin artista"))
        assertEquals(1 + 1 + 1, asked)
        server.shutdown()
    }
}
