package com.rubengb.kalena.data

import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.data.edit.SongEditor.Companion.toInfo
import com.rubengb.kalena.data.edit.SongEditor.Companion.with
import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.domain.model.LyricsSync
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongEditTest {

    private val enhanced = """
        [00:01.00]<00:01.00>Hola <00:02.00>mundo
        [00:05.00]<00:05.00>Segunda <00:06.00>línea<00:07.50>
        [00:09.00]
        [01:18.25]Solo por línea
    """.trimIndent()

    @Test
    fun lyricsAreWrittenBackAsTheyCame() {
        val lyrics = LrcParser.parse(enhanced, "Jellyfin")!!
        assertEquals(LyricsSync.WORD, lyrics.sync)
        val written = LrcWriter.write(lyrics)
        assertEquals(
            "[00:01.00]<00:01.00>Hola <00:02.00>mundo\n[00:05.00]<00:05.00>Segunda <00:06.00>línea<00:07.50>\n[00:09.00]\n[01:18.25]Solo por línea\n",
            written,
        )
        // And reading what was written gives the same lyrics.
        assertEquals(lyrics, LrcParser.parse(written, "Jellyfin"))
    }

    @Test
    fun plainLyricsStayPlain() {
        val lyrics = LrcParser.plain("Uno\nDos", "Jellyfin")!!
        assertEquals("Uno\nDos\n", LrcWriter.write(lyrics))
    }

    @Test
    fun shiftingMovesLinesAndWordsButNeverBeforeZero() {
        val lyrics = LrcParser.parse(enhanced, "Jellyfin")!!
        val moved = LrcWriter.shift(lyrics, -1_500)
        assertEquals(0L, moved.lines[0].startMs)
        assertEquals(500L, moved.lines[0].cues[1].startMs)
        assertEquals(6_000L, moved.lines[1].cues.last().endMs)
        assertEquals("01:16.75", LrcWriter.stamp(moved.lines[3].startMs!!))
    }

    @Test
    fun editingALineKeepsWordTimesOnlyIfTheWordsStillMatch() {
        val line = LrcParser.parse(enhanced, "Jellyfin")!!.lines[0]
        val fixed = LrcWriter.retext(line, "Hola mundos")
        assertEquals(listOf(1_000L, 2_000L), fixed.cues.map { it.startMs })
        assertEquals("mundos", fixed.text.substring(fixed.cues[1].startChar, fixed.cues[1].endChar))
        assertTrue(LrcWriter.retext(line, "Hola a todo el mundo").cues.isEmpty())
    }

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
