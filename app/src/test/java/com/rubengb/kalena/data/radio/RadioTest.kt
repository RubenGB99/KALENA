package com.rubengb.kalena.data.radio

import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.icy.IcyInfo
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioTest {
    private val station = RadioStation("abc-123", "LOS40", "https://example.com/los40.mp3", "https://example.com/logo.png", "ES")

    @Test
    fun aStationIsASongThatJellyfinNeverSees() {
        val song = Radio.song(station)
        assertEquals("radio:abc-123", song.id)
        assertTrue(song.isRadio)
        assertEquals("LOS40", song.title)
        assertEquals(Radio.LIVE, song.artistLine)
        assertEquals(0L, song.durationMs)
        assertFalse(song.hasLyrics == true)
        assertEquals(Radio.URL_PICTURE, song.artwork?.type)
        assertEquals("https://example.com/logo.png", song.artwork?.tag)
    }

    @Test
    fun aLogoThatIsNotAWebAddressIsLeftOut() {
        assertNull(Radio.song(station.copy(favicon = "data:image/png;base64,AAA")).artwork)
    }

    @Test
    fun whatIsOnIsShownAsTitleAndArtist() {
        val song = Radio.song(station)
        val shown = Radio.shown(song, "Aitana - Mon Amour")
        assertEquals("Mon Amour", shown.title)
        assertEquals("Aitana · LOS40", shown.artistLine)
        // Nothing said: the station's name and «En directo».
        assertEquals(song, Radio.shown(song, null))
        assertEquals(song, Radio.shown(song, ""))
    }

    @Test
    fun songsAreNeverTouched() {
        val song = Radio.song(station).copy(id = "jellyfin-id")
        assertEquals(song, Radio.shown(song, "Aitana - Mon Amour"))
    }

    @Test
    fun theStationsTextIsRead() {
        assertEquals("Aitana - Mon Amour", RadioLive.titleOf(Metadata(IcyInfo(ByteArray(0), "Aitana - Mon Amour", null))))
        // Empty, a dash or a web address: nothing is on worth showing.
        assertEquals("", RadioLive.titleOf(Metadata(IcyInfo(ByteArray(0), " - ", null))))
        assertEquals("", RadioLive.titleOf(Metadata(IcyInfo(ByteArray(0), "https://los40.com", null))))
        assertNull(RadioLive.titleOf(Metadata(IcyInfo(ByteArray(0), null, "https://los40.com"))))
    }

    @Test
    fun aTextWithoutArtistIsAllTitle() {
        assertEquals(null to "Hora 14", RadioLive.split("Hora 14"))
        assertEquals("Aitana" to "Mon Amour", RadioLive.split("Aitana - Mon Amour"))
    }

    @Test
    fun theSearchAsksTheNextMirrorWhenOneFails() = runTest {
        val down = MockWebServer().apply { enqueue(MockResponse().setResponseCode(503)); start() }
        val up = MockWebServer().apply {
            enqueue(
                MockResponse().setBody(
                    """[
                      {"stationuuid":"u1","name":" LOS40 ","url":"https://a/pls","url_resolved":"https://a/stream.mp3","favicon":"https://a/logo.png","countrycode":"ES","tags":"pop,hits","lastcheckok":1},
                      {"stationuuid":"u2","name":"Rota","url_resolved":"https://b/stream.mp3","lastcheckok":0},
                      {"stationuuid":"u3","name":"Sin dirección"}
                    ]""",
                ),
            )
            start()
        }
        val browser = RadioBrowser(OkHttpClient(), "Kalena/test", listOf(down.url("/").toString(), up.url("/").toString()))
        val found = browser.search("los40", "ES")
        assertEquals(listOf(RadioStation("u1", "LOS40", "https://a/stream.mp3", "https://a/logo.png", "ES", "pop,hits")), found)
        val request = up.takeRequest()
        assertEquals("/json/stations/search", request.requestUrl?.encodedPath)
        assertEquals("los40", request.requestUrl?.queryParameter("name"))
        assertEquals("ES", request.requestUrl?.queryParameter("countrycode"))
        assertEquals("Kalena/test", request.getHeader("User-Agent"))
        down.shutdown()
        up.shutdown()
    }

    @Test
    fun theWatchKeyOfALogoHoldsNoAddress() {
        // Jorge's review of 2.46.0, points 5 and 6: «https://» in the key broke it on the phone.
        val ref = Radio.song(station).artwork!!
        val key = Radio.coverKey(ref)!!
        assertFalse(key.contains("//"))
        assertTrue(key.startsWith("radio:abc-123:"))
        assertEquals(3, key.split(':').size)
        // Another logo for the same station is another key (the watch keeps covers by key).
        assertFalse(key == Radio.coverKey(ref.copy(tag = "https://example.com/new.png")))
        // Songs' covers are not stations': their keys stay as they were.
        assertNull(Radio.coverKey(com.rubengb.kalena.domain.model.ArtworkRef("album1", "tag9")))
    }

    @Test
    fun anEditedStationShowsItsNameAndLogo() {
        // Jorge's review of 2.46.0, point 1.
        val edited = station.copy(customName = "Los 40", customLogo = "/data/kalena/radio_logos/abc.png")
        assertEquals("Los 40", edited.shownName)
        assertEquals("Los 40", Radio.song(edited).title)
        assertEquals("file:///data/kalena/radio_logos/abc.png", Radio.song(edited).artwork?.tag)
        // A blank name is its own again; no picture, its own logo.
        assertEquals("LOS40", station.copy(customName = " ").shownName)
        assertEquals("https://example.com/logo.png", Radio.song(station).artwork?.tag)
    }

    @Test
    fun aChosenLogoIsTheKeptFileAndNeverFetched() {
        val dir = kotlin.io.path.createTempDirectory("radio").toFile()
        val picture = java.io.File(dir, "mine.png").apply { writeText("PNG") }
        // A client that would fail: the chosen picture never goes to the web.
        val file = Radio.logoFile(dir, OkHttpClient.Builder().callTimeout(1, java.util.concurrent.TimeUnit.MILLISECONDS).build(), station.copy(customLogo = picture.absolutePath))
        assertEquals(picture, file)
        dir.deleteRecursively()
    }

    @Test
    fun aLogoIsFetchedWithoutJellyfinAndKept() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("PNG"))
        server.start()
        val withLogo = station.copy(favicon = server.url("/logo.png").toString())
        val dir = kotlin.io.path.createTempDirectory("radio").toFile()
        val file = Radio.logoFile(dir, OkHttpClient(), withLogo)
        assertEquals("PNG", file?.readText())
        assertNull(server.takeRequest().getHeader("Authorization"))
        // The second time it is the kept file: no new request.
        assertEquals(file, Radio.logoFile(dir, OkHttpClient(), withLogo))
        assertEquals(1, server.requestCount)
        server.shutdown()
        dir.deleteRecursively()
    }

    @Test
    fun aCommaBetweenWordsGetsItsSpace() {
        assertEquals("Quevedo" to "La Graciosa", RadioLive.split("Quevedo - La Graciosa"))
        assertEquals("Quevedo, Elvis Crespo" to "La Graciosa", RadioLive.split("Quevedo,Elvis Crespo - La Graciosa"))
        assertEquals("1,2,3", RadioLive.tidy("1,2,3"))
        assertEquals("Uno, dos", RadioLive.tidy("Uno, dos"))
        assertEquals("Ñandú, Ávila", RadioLive.tidy("Ñandú,Ávila"))
    }

}
