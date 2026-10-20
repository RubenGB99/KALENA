package com.rubengb.kalena.domain

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.settings.NormalizationMode
import com.rubengb.kalena.domain.mapper.releaseKind
import com.rubengb.kalena.domain.mapper.toAlbum
import com.rubengb.kalena.domain.mapper.toSong
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.ReleaseKind
import com.rubengb.kalena.player.PersistedQueue
import com.rubengb.kalena.player.audio.CrossfadeController
import com.rubengb.kalena.player.audio.Normalization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MappersAndAudioTest {
    private val json = JellyfinJson.instance

    private val songJson = """
        {"Id":"s1","Name":"Song","Type":"Audio","Album":"Album","AlbumId":"a1","AlbumArtist":"Band",
         "ArtistItems":[{"Name":"Band","Id":"ar1"},{"Name":"Guest","Id":"ar2"}],
         "RunTimeTicks":2400000000,"IndexNumber":3,"ParentIndexNumber":1,"ProductionYear":2001,
         "ImageTags":{"Primary":"own"},"AlbumPrimaryImageTag":"albtag",
         "UserData":{"IsFavorite":true,"PlayCount":7,"Played":true,"Key":"k"},
         "NormalizationGain":-6.5,"HasLyrics":true,"SomethingNew":{"x":1}}
    """.trimIndent()

    @Test
    fun songMappingPrefersAlbumArtworkAndKeepsArtists() {
        val song = json.decodeFromString(BaseItemDto.serializer(), songJson).toSong()
        assertEquals("a1", song.artwork!!.itemId)
        assertEquals("albtag", song.artwork!!.tag)
        assertEquals("Band, Guest", song.artistLine)
        assertEquals(240_000L, song.durationMs)
        assertTrue(song.isFavorite)
        assertEquals(-6.5f, song.trackGainDb!!, 0.001f)
        assertNull(song.albumGainDb)
    }

    @Test
    fun stillCoverIsTheAlbumsOwnMiniatura() {
        fun song(extra: String) = json.decodeFromString(
            BaseItemDto.serializer(),
            """{"Id":"s1","Name":"Song","AlbumId":"a1","AlbumPrimaryImageTag":"anim"$extra}""",
        ).toSong()
        // The album's «Miniatura» is its still cover when the «Primaria» is animated; it stays the cover.
        val withThumb = song(""","ParentThumbItemId":"a1","ParentThumbImageTag":"fija"""").artwork!!
        assertEquals("anim", withThumb.tag)
        com.rubengb.kalena.domain.model.AnimatedPrimaries.isAnimated = { it.tag == "anim" }
        try {
            assertEquals(ArtworkRef("a1", "fija", ArtworkRef.THUMB), withThumb.still())
            val album = BaseItemDto(id = "a1", imageTags = mapOf("Primary" to "anim", "Thumb" to "fija")).toAlbum()
            assertEquals(ArtworkRef("a1", "fija", ArtworkRef.THUMB), album.artwork!!.still())
            // A still cover (a new one put in Jellyfin) is shown itself, never the old «Miniatura» (20-oct).
            val changed = BaseItemDto(id = "a1", imageTags = mapOf("Primary" to "nueva", "Thumb" to "fija")).toAlbum()
            assertEquals(changed.artwork, changed.artwork!!.still())
        } finally {
            com.rubengb.kalena.domain.model.AnimatedPrimaries.isAnimated = { false }
        }
        // Without one, Jellyfin hands down the artist's: never taken for the cover.
        val artistThumb = song(""","ParentThumbItemId":"ar1","ParentThumbImageTag":"artista"""").artwork!!
        assertNull(artistThumb.stillTag)
        assertEquals(artistThumb, artistThumb.still())
        assertNull(BaseItemDto(id = "a1", imageTags = mapOf("Primary" to "p")).toAlbum().artwork!!.stillTag)
    }

    @Test
    fun releaseKindInference() {
        fun album(title: String, count: Int?, minutes: Long?) = BaseItemDto(
            id = "x", name = title, childCount = count, cumulativeRunTimeTicks = minutes?.let { it * 60_000L * 10_000L },
        ).toAlbum()
        assertEquals(ReleaseKind.SINGLE, album("Hit - Single", 2, 7).releaseKind())
        assertEquals(ReleaseKind.EP, album("Something EP", 5, 20).releaseKind())
        // Short or kept only in part, it is still an album (Rubén's rule).
        assertEquals(ReleaseKind.ALBUM, album("Hit", 1, 4).releaseKind())
        assertEquals(ReleaseKind.ALBUM, album("21", 2, 8).releaseKind())
        assertEquals(ReleaseKind.ALBUM, album("Big album", 12, 50).releaseKind())
        assertEquals(ReleaseKind.ALBUM, album("Unknown", null, null).releaseKind())
    }

    @Test
    fun normalizationNeverBoosts() {
        val song = json.decodeFromString(BaseItemDto.serializer(), songJson).toSong()
        assertEquals(-6.5f, Normalization.gainDb(NormalizationMode.TRACK, song, false)!!, 0.001f)
        assertNull(Normalization.gainDb(NormalizationMode.OFF, song, false))
        // Album mode without album gain falls back to track gain.
        assertEquals(-6.5f, Normalization.gainDb(NormalizationMode.ALBUM, song, false)!!, 0.001f)
        assertEquals(1f, Normalization.linear(+4f), 0.0001f)
        assertEquals(0.5f, Normalization.linear(-6.0206f), 0.001f)
        assertEquals(1f, Normalization.linear(null), 0.0001f)
    }

    @Test
    fun smartNormalizationUsesAlbumGainOnlyForContinuousAlbums() {
        val song = json.decodeFromString(BaseItemDto.serializer(), songJson).toSong().copy(albumGainDb = -3f)
        assertEquals(-3f, Normalization.gainDb(NormalizationMode.SMART, song, albumContinuous = true)!!, 0.001f)
        assertEquals(-6.5f, Normalization.gainDb(NormalizationMode.SMART, song, albumContinuous = false)!!, 0.001f)
    }

    @Test
    fun crossfadeRespectsContinuousAlbums() {
        val base = json.decodeFromString(BaseItemDto.serializer(), songJson).toSong()
        val next = base.copy(id = "s2", trackNumber = 4)
        val otherAlbum = base.copy(id = "s3", albumId = "zzz", trackNumber = 1)
        val nextDisc = base.copy(id = "s4", discNumber = 2, trackNumber = 1)
        assertTrue(CrossfadeController.isContinuousAlbum(base, next))
        assertTrue(CrossfadeController.isContinuousAlbum(base, nextDisc))
        assertFalse(CrossfadeController.isContinuousAlbum(base, otherAlbum))
        assertFalse(CrossfadeController.isContinuousAlbum(base, base.copy(id = "s5", trackNumber = 9)))
    }

    @Test
    fun queuePersistenceRoundTrip() {
        val song = json.decodeFromString(BaseItemDto.serializer(), songJson).toSong()
        val queue = PersistedQueue(
            songs = listOf(song, song.copy(id = "s2")),
            contexts = listOf(PlaybackContext(ContextType.ALBUM, "a1", "Album"), null),
            index = 1,
            positionMs = 42_000,
            shuffle = true,
            repeatMode = 2,
            savedAt = 1L,
        )
        val text = json.encodeToString(PersistedQueue.serializer(), queue)
        val back = json.decodeFromString(PersistedQueue.serializer(), text)
        assertEquals(queue, back)
    }
}
