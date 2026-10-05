package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SpotifyLinks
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

    @Test
    fun canonicalDropsLocaleAndTracking() {
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", SpotifyLinks.canonical("4uLU6hMCjMI75M1A2tKUQC"))
    }

    private val song = RecognizedSong(title = "Ain't In LA", artist = "ADÉLA", isrc = "USUM72400001")

    @Test
    fun isrcDecidesWhenBothAreKnown() {
        assertTrue(SpotifyLinks.sameSong(song, "Something else", "Someone", isrc = "usum72400001"))
        assertFalse(SpotifyLinks.sameSong(song, "Ain't In LA", "ADÉLA", isrc = "GBAYE0000001"))
    }

    @Test
    fun titleAndArtistMustBothMatchWithoutIsrc() {
        val noIsrc = song.copy(isrc = null)
        assertTrue(SpotifyLinks.sameSong(noIsrc, "Ain’t in L.A.", "Adela"))
        assertTrue(SpotifyLinks.sameSong(noIsrc, "Ain't In LA (Remastered 2024)", "ADÉLA, Someone"))
        assertFalse(SpotifyLinks.sameSong(noIsrc, "Ain't In LA", "Another Artist"))
        assertFalse(SpotifyLinks.sameSong(noIsrc, "In LA", "ADÉLA"))
        // A different version is not the same song.
        assertFalse(SpotifyLinks.sameSong(noIsrc, "Ain't In LA - Live", "ADÉLA"))
    }
}
