package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SpotifyCheck
import com.rubengb.kalena.data.recognition.SpotifyLinks
import com.rubengb.kalena.data.recognition.SpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyLinksTest {

    @Test
    fun acceptsOnlyRealSpotifyTrackUrls() {
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", SpotifyLinks.trackId("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC"))
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", SpotifyLinks.trackId("https://open.spotify.com/intl-es/track/4uLU6hMCjMI75M1A2tKUQC?si=abc"))
        assertNull(SpotifyLinks.trackId("https://open.spotify.com/album/4uLU6hMCjMI75M1A2tKUQC"))
        assertNull(SpotifyLinks.trackId("http://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC"))
        assertNull(SpotifyLinks.trackId("https://open.spotify.com.evil.com/track/4uLU6hMCjMI75M1A2tKUQC"))
        assertNull(SpotifyLinks.trackId("https://open.spotify.com/track/short"))
        assertNull(SpotifyLinks.trackId("spotify:track:4uLU6hMCjMI75M1A2tKUQC"))
    }

    private val url = "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC"
    private fun track(name: String = "Ain't In LA", artist: String = "ADÉLA", isrc: String? = null, link: String? = url, id: String? = "4uLU6hMCjMI75M1A2tKUQC") =
        SpotifyTrack(id = id, url = link, name = name, artists = listOf(artist), album = null, isrc = isrc, durationMs = null)
    private val song = RecognizedSong(title = "Ain't In LA", artist = "ADÉLA", isrc = "USUM72400001")

    @Test
    fun noSpotifyMeansNothingOffered() {
        assertEquals(SpotifyCheck.Absent, SpotifyLinks.check(song))
        assertNull(SpotifyLinks.check(song).offeredUrl)
    }

    @Test
    fun isrcDecidesWhenBothAreKnown() {
        assertEquals(SpotifyCheck.IsrcMatch(url), SpotifyLinks.check(song.copy(spotify = track(name = "Other title", isrc = "usum72400001"))))
        val other = SpotifyLinks.check(song.copy(spotify = track(isrc = "GBAYE0000001")))
        assertTrue(other is SpotifyCheck.Mismatch)
        assertNull(other.offeredUrl)
    }

    @Test
    fun withoutIsrcTitleAndArtistMustMatch() {
        val noIsrc = song.copy(isrc = null)
        assertEquals(SpotifyCheck.TitleArtistMatch(url), SpotifyLinks.check(noIsrc.copy(spotify = track(name = "Ain’t in L.A."))))
        assertEquals(SpotifyCheck.TitleArtistMatch(url), SpotifyLinks.check(noIsrc.copy(spotify = track(name = "Ain't In LA - Remastered 2024"))))
        assertTrue(SpotifyLinks.check(noIsrc.copy(spotify = track(artist = "Another Artist"))) is SpotifyCheck.Mismatch)
        // A different version is not the same song.
        assertTrue(SpotifyLinks.check(noIsrc.copy(spotify = track(name = "Ain't In LA - Live"))) is SpotifyCheck.Mismatch)
    }

    @Test
    fun linksAreNeverBuiltOrRepaired() {
        assertEquals(SpotifyCheck.InvalidUrl, SpotifyLinks.check(song.copy(spotify = track(link = null))))
        assertEquals(SpotifyCheck.InvalidUrl, SpotifyLinks.check(song.copy(spotify = track(link = "https://open.spotify.com/album/4uLU6hMCjMI75M1A2tKUQC"))))
        // The URL must point at the same track id the provider described.
        assertEquals(SpotifyCheck.InvalidUrl, SpotifyLinks.check(song.copy(spotify = track(id = "0000000000000000000000"))))
    }

    @Test
    fun titleNormalisation() {
        assertTrue(SpotifyLinks.sameTitleAndArtist(song, "Ain't In LA (Remastered 2024)", "ADÉLA, Someone"))
        assertFalse(SpotifyLinks.sameTitleAndArtist(song, "In LA", "ADÉLA"))
    }
}
