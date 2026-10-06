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
}
