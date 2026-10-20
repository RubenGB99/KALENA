package com.rubengb.kalena.data

import com.rubengb.kalena.data.edit.SongEditor.Companion.toInfo
import com.rubengb.kalena.data.edit.SongEditor.Companion.with
import com.rubengb.kalena.data.edit.SongEditor.Companion.toAlbumInfo
import com.rubengb.kalena.data.edit.SongEditor.Companion.withAlbum
import com.rubengb.kalena.data.edit.CustomSongCovers
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.domain.mapper.toSong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SongEditTest {

    @Test
    fun detailsGoBackIntoTheItemAndLockIt() {
        val item = Json.parseToJsonElement(
            """{"Id":"1","Name":"Track 2","Artists":["Test Artist"],"AlbumArtist":"Test Artist","Album":"Test Album",
               "Genres":["Electronic"],"ProductionYear":2024,"IndexNumber":2,"ParentIndexNumber":1,"Path":"/m/02.flac","LockData":false}""",
        ).jsonObject
        val info = item.toInfo()
        assertEquals("Track 2", info.title)
        assertEquals(listOf("Test Artist"), info.artists)
        assertEquals(2024, info.year)
        val edited = item.with(info.copy(title = "Nueva", artists = listOf("A", " B ", ""), year = null), lock = true)
        assertEquals(JsonPrimitive("Nueva"), edited["Name"])
        assertEquals(2, edited["ArtistItems"]!!.jsonArray.size)
        assertEquals(JsonPrimitive("B"), (edited["ArtistItems"]!!.jsonArray[1] as JsonObject)["Name"])
        assertEquals(JsonPrimitive(true), edited["LockData"])
        // Everything else is sent back untouched (Jellyfin replaces every field it receives).
        assertEquals(JsonPrimitive("/m/02.flac"), edited["Path"])
        assertEquals(item["Genres"], edited["Genres"])
        assertEquals("Nueva", edited.toInfo().title)
    }

    @Test
    fun albumDetailsGoBackIntoTheAlbumAndLockIt() {
        val item = Json.parseToJsonElement(
            """{"Id":"a","Name":"Play","AlbumArtist":"Ed Sheeran","AlbumArtists":[{"Name":"Ed Sheeran","Id":"x"}],"ProductionYear":2025,"Path":"/m/Play","LockData":false}""",
        ).jsonObject
        val info = item.toAlbumInfo()
        assertEquals("Play", info.title)
        assertEquals("Ed Sheeran", info.albumArtist)
        val edited = item.withAlbum(info.copy(title = " Play (Deluxe) ", year = 2026), lock = true)
        assertEquals(JsonPrimitive("Play (Deluxe)"), edited["Name"])
        assertEquals(JsonPrimitive(2026), edited["ProductionYear"])
        assertEquals(JsonPrimitive(true), edited["LockData"])
        assertEquals(JsonPrimitive("/m/Play"), edited["Path"])
    }

    @Test
    fun aSongWithItsOwnCoverShowsItInsteadOfTheAlbums() {
        val dto = BaseItemDto(id = "s1", albumId = "a1", albumPrimaryImageTag = "album", imageTags = mapOf("Primary" to "own"))
        assertEquals("a1", dto.toSong().artwork!!.itemId)
        CustomSongCovers.ids = setOf("s1")
        try {
            assertEquals("s1", dto.toSong().artwork!!.itemId)
        } finally {
            CustomSongCovers.ids = emptySet()
        }
    }
}
