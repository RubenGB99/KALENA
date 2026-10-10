package com.rubengb.kalena.data

import com.rubengb.kalena.data.edit.SongEditor.Companion.toInfo
import com.rubengb.kalena.data.edit.SongEditor.Companion.with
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
}
