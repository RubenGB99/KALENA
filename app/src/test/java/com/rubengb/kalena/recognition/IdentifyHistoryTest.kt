package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.recognition.RecognizedSong
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class IdentifyHistoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun history() = IdentifyHistory(tmp.root.resolve("recognition/history.json"), JellyfinJson.instance)

    private val ainLa = RecognizedSong(title = "Ain't In LA", artist = "ADÉLA", isrc = "USUM72400001", artworkUrl = "https://example.com/a.jpg")
    private val other = RecognizedSong(title = "Everybody Wants To Rule The World", artist = "Tears For Fears")

    @Test
    fun newestFirstAndSurvivesRestart() = runTest {
        val h = history()
        h.add(ainLa, "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", time = 1)
        h.add(other, null, time = 2)
        assertEquals(listOf("Everybody Wants To Rule The World", "Ain't In LA"), h.items.value.map { it.title })

        val reopened = history().apply { load() }
        assertEquals(2, reopened.items.value.size)
        assertEquals("https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC", reopened.items.value[1].spotifyUrl)
    }

    @Test
    fun identifyingAgainMovesItToTheTopInsteadOfRepeating() = runTest {
        val h = history()
        h.add(ainLa, null, time = 1)
        h.add(other, null, time = 2)
        h.add(ainLa.copy(title = "AIN'T IN LA"), null, time = 3) // same ISRC
        assertEquals(2, h.items.value.size)
        assertEquals(3L, h.items.value.first().time)
    }

    @Test
    fun removeAndClear() = runTest {
        val h = history()
        h.add(ainLa, null, time = 1)
        h.add(other, null, time = 2)
        h.remove(h.items.value.first())
        assertEquals(listOf("Ain't In LA"), h.items.value.map { it.title })
        h.clear()
        assertTrue(h.items.value.isEmpty())
        assertTrue(history().apply { load() }.items.value.isEmpty())
    }

    // ---- Shared between devices

    private fun item(title: String, time: Long, isrc: String? = null) = IdentifyHistory.Item(time, title, "Artista", isrc = isrc)

    @Test
    fun mergeJoinsBothDevicesWithoutRepeating() {
        val phone = IdentifyHistory.Snapshot(items = listOf(item("B", 20, "ISRC1"), item("A", 10)))
        val tablet = IdentifyHistory.Snapshot(items = listOf(item("C", 30), item("b", 15, "isrc1")))
        val merged = IdentifyHistory.merge(phone, tablet)
        assertEquals(listOf("C", "B", "A"), merged.items.map { it.title })
        assertEquals(20L, merged.items[1].time) // the latest identification of the song
    }

    @Test
    fun removalOnOneDeviceReachesTheOther() {
        val phone = IdentifyHistory.Snapshot(items = listOf(item("A", 10)), removed = listOf(IdentifyHistory.Removal(50, "B", "Artista")))
        val tablet = IdentifyHistory.Snapshot(items = listOf(item("B", 20), item("A", 10)))
        assertEquals(listOf("A"), IdentifyHistory.merge(phone, tablet).items.map { it.title })
        assertEquals(listOf("A"), IdentifyHistory.merge(tablet, phone).items.map { it.title })
    }

    @Test
    fun songIdentifiedAgainAfterRemovalComesBack() {
        val phone = IdentifyHistory.Snapshot(removed = listOf(IdentifyHistory.Removal(50, "B", "Artista")))
        val tablet = IdentifyHistory.Snapshot(items = listOf(item("B", 60)))
        assertEquals(listOf("B"), IdentifyHistory.merge(phone, tablet).items.map { it.title })
    }

    @Test
    fun clearOnOneDeviceEmptiesBothButKeepsLaterSongs() {
        val phone = IdentifyHistory.Snapshot(clearedAt = 100)
        val tablet = IdentifyHistory.Snapshot(items = listOf(item("Nueva", 150), item("Vieja", 90)))
        val merged = IdentifyHistory.merge(phone, tablet)
        assertEquals(listOf("Nueva"), merged.items.map { it.title })
        assertEquals(100L, merged.clearedAt)
    }

    @Test
    fun mergeWithStoresTheJoinedHistoryAndReadsTheOldFormat() = runTest {
        val file = tmp.root.resolve("recognition/history.json")
        file.parentFile.mkdirs()
        // File written by Kalena 1.7.1 and earlier: the bare list.
        file.writeText(JellyfinJson.instance.encodeToString(kotlinx.serialization.builtins.ListSerializer(IdentifyHistory.Item.serializer()), listOf(item("A", 10))))
        val h = IdentifyHistory(file, JellyfinJson.instance).apply { load() }
        assertEquals(listOf("A"), h.items.value.map { it.title })
        h.mergeWith(IdentifyHistory.Snapshot(items = listOf(item("C", 30))))
        assertEquals(listOf("C", "A"), h.items.value.map { it.title })
        assertEquals(listOf("C", "A"), IdentifyHistory(file, JellyfinJson.instance).apply { load() }.items.value.map { it.title })
    }
}
