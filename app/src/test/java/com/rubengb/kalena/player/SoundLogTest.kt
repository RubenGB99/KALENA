package com.rubengb.kalena.player

import com.rubengb.kalena.player.audio.SoundLog
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** 3.6.13: the sound log, kept on the phone so what happened in the car can be read at home. */
class SoundLogTest {
    @Test fun newestFirstAndOnlyTheLastOnes() {
        var now = 0L
        val log = SoundLog(null, capacity = 3) { ++now }
        listOf("a", "b", "c", "d").forEach(log::add)
        assertEquals(listOf("d", "c", "b"), log.entries.value.map { it.text })
    }

    @Test fun whatWasWrittenIsReadAgainAfterClosingKalena() {
        val file = File.createTempFile("sound", ".txt").also { it.delete() }
        try {
            val first = SoundLog(file) { 1_000L }
            first.add("▶ «Morenito» — Rels B (flac, sigue sola)")
            first.add("⚠ CORTE en 1:05:\nsin sonido")
            first.awaitWrites()
            val again = SoundLog(file)
            assertEquals(listOf("⚠ CORTE en 1:05: sin sonido", "▶ «Morenito» — Rels B (flac, sigue sola)"), again.entries.value.map { it.text })
            assertEquals(1_000L, again.entries.value.first().at)
            again.clear()
            again.awaitWrites()
            assertEquals(emptyList<SoundLog.Entry>(), SoundLog(file).entries.value)
        } finally {
            file.delete()
        }
    }

    @Test fun positionsReadAsMinutesAndSeconds() {
        assertEquals("1:05", SoundLog.time(65_400L))
        assertEquals("0:00", SoundLog.time(-20L))
    }
}
