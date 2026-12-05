package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.recognition.LibraryMatch
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 3.6.12 (Jorge, 4-dic): Identificar tells you when the song is already yours. */
class LibraryMatchTest {
    private fun song(
        id: String,
        title: String,
        artist: String,
        album: String = "Álbum",
        durationMs: Long = 200_000,
        albumArtist: String? = artist,
    ) = Song(
        id = id, title = title, artists = listOf(ArtistRef("a-$artist", artist)), albumArtist = albumArtist,
        album = album, albumId = "al-$id", durationMs = durationMs, trackNumber = 1, discNumber = 1, year = 2024, artwork = null,
        isFavorite = false, playCount = 0, container = "flac", trackGainDb = null, albumGainDb = null, hasLyrics = true,
    )

    @Test fun theSameSongDespiteCaseAccentsAndRemasterTags() {
        val heard = RecognizedSong("Ain't In L.A. (Remastered 2020)", "Rosalía")
        val mine = song("1", "aint in la", "ROSALIA")
        assertEquals("1", LibraryMatch.best(heard, listOf(mine))?.id)
    }

    @Test fun anotherVersionOrAnotherArtistIsNotYours() {
        val heard = RecognizedSong("Morenito", "Rels B")
        assertNull(LibraryMatch.best(heard, listOf(song("live", "Morenito - Live", "Rels B"), song("other", "Morenito", "Otro"))))
    }

    @Test fun oneArtistInCommonIsEnough() {
        val heard = RecognizedSong("Song", "Ana & Bea")
        assertEquals("1", LibraryMatch.best(heard, listOf(song("1", "Song", "Bea")))?.id)
        // The album's artist counts when the song's own line lists others.
        val mine = song("2", "Song", "Carla", albumArtist = "Ana")
        assertEquals("2", LibraryMatch.best(heard, listOf(mine))?.id)
    }

    @Test fun amongCopiesTheSameAlbumThenTheClosestLength() {
        val heard = RecognizedSong("Espresso", "Sabrina Carpenter", album = "Short n' Sweet (Deluxe)", durationMs = 175_000)
        val copies = listOf(
            song("hits", "Espresso", "Sabrina Carpenter", album = "Hits 2024", durationMs = 175_000),
            song("deluxe", "Espresso", "Sabrina Carpenter", album = "Short n' Sweet (Deluxe)", durationMs = 176_000),
        )
        assertEquals("deluxe", LibraryMatch.best(heard, copies)?.id)
        val noAlbum = heard.copy(album = null)
        val lengths = listOf(
            song("long", "Espresso", "Sabrina Carpenter", durationMs = 240_000),
            song("near", "Espresso", "Sabrina Carpenter", durationMs = 174_000),
        )
        assertEquals("near", LibraryMatch.best(noAlbum, lengths)?.id)
    }

    @Test fun aFromTagInSquareBracketsIsNotAnotherVersion() {
        // Jorge, 5-dic: the score of GTA VI, already in his library.
        val heard = RecognizedSong(
            "Flower In A Hurricane [From GTAVI: Original Score]",
            "Justice, Tame Impala, SZA & King Gizzard & The Lizard Wizard",
        )
        val mine = song("1", "Flower In A Hurricane", "Justice, Tame Impala, SZA, King Gizzard & the Lizard Wizard")
        assertEquals("1", LibraryMatch.best(heard, listOf(mine))?.id)
        assertEquals("Flower In A Hurricane", LibraryMatch.searchTerm(heard))
        val tail = RecognizedSong("What Was I Made For? - From \"Barbie The Album\"", "Billie Eilish")
        assertEquals("1", LibraryMatch.best(tail, listOf(song("1", "What Was I Made For?", "Billie Eilish")))?.id)
        // A live or remixed take in square brackets is still another version.
        assertNull(LibraryMatch.best(RecognizedSong("Flower In A Hurricane [Live]", "Justice"), listOf(mine)))
        assertNull(LibraryMatch.best(RecognizedSong("Flower In A Hurricane (Live from Paris)", "Justice"), listOf(mine)))
    }

    @Test fun theSearchLeavesBracketsAndTailsOut() {
        assertEquals("Ain't In LA", LibraryMatch.searchTerm(RecognizedSong("Ain't In LA (Remastered 2020)", "x")))
        assertEquals("Song", LibraryMatch.searchTerm(RecognizedSong("Song - 2011 Remaster", "x")))
        assertEquals("(Intro)", LibraryMatch.searchTerm(RecognizedSong("(Intro)", "x")))
    }
}
