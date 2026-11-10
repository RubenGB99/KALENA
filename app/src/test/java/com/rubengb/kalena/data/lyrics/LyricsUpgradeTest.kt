package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.repository.LyricsRepository.Upgrade
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** «Mejorar todas las letras» (Rubén, 10-nov, 18:51): every song once, where it was left, and the button gone at the end. */
class LyricsUpgradeTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun song(i: Int) = Song("s$i", "Song $i", emptyList(), null, null, null, 180_000, null, null, null, null, false, 0, null, null, null, true)

    private var library = (1..1_203).map(::song)
    private val asked = mutableListOf<String>()
    private var answer: (Song) -> Upgrade = { if (it.id.removePrefix("s").toInt() % 3 == 0) Upgrade.SAVED else Upgrade.KEPT }

    private fun upgrade(dir: java.io.File = tmp.root) = LyricsUpgrade(
        dir, Json,
        songsPage = { start, limit -> library.drop(start).take(limit) },
        upgradeSong = { asked += it.id; answer(it) },
        pauseMs = 0,
    )

    @Test fun nothingUntilTheButton() = runBlocking {
        assertFalse(upgrade().run(Long.MAX_VALUE))
        assertTrue(asked.isEmpty())
    }

    @Test fun everySongOnceAndThenItIsFinished() = runBlocking {
        val u = upgrade()
        u.start()
        assertTrue(u.run(Long.MAX_VALUE))
        assertEquals(1_203, asked.size)
        assertEquals(1_203, asked.toSet().size)
        val s = u.status.value
        assertEquals(1_203, s.total); assertEquals(1_203, s.done); assertEquals(401, s.saved)
        assertTrue(s.finished)
    }

    @Test fun goesOnWhereItWasLeftAfterTheAppIsClosed() = runBlocking {
        var clock = 0L
        val first = upgrade()
        first.start()
        // Each song «takes» 1 s of clock; a turn of 500 s does 500.
        val before = answer
        answer = { clock += 1_000; before(it) }
        assertFalse(first.run(500_000) { clock })
        assertEquals(500, first.status.value.done)
        // Kalena closed: a new one reads what was done from its folder.
        asked.clear()
        val second = upgrade()
        assertTrue(second.run(Long.MAX_VALUE) { clock })
        assertEquals("only the songs left", 703, asked.size)
        assertEquals(1_203, second.status.value.done)
    }

    @Test fun failuresAreTriedAgainAndStopTheTurn() = runBlocking {
        val u = upgrade()
        u.start()
        answer = { Upgrade.FAILED }
        assertFalse(u.run(Long.MAX_VALUE))
        assertEquals("stops after a few failures in a row (no connection)", 5, asked.size)
        assertEquals(0, u.status.value.done)
        assertNull(u.status.value.finishedAt)
        answer = { Upgrade.KEPT }
        assertTrue(u.run(Long.MAX_VALUE))
    }

    @Test fun pausedDoesNothing() = runBlocking {
        val u = upgrade()
        u.start(); u.pause(true)
        assertFalse(u.run(Long.MAX_VALUE))
        assertTrue(asked.isEmpty())
    }

    @Test fun songsAddedLaterAreDoneButTheButtonStaysGone() = runBlocking {
        val u = upgrade()
        u.start()
        assertTrue(u.run(Long.MAX_VALUE))
        val at = u.status.value.finishedAt
        library = library + listOf(song(5_000), song(5_001))
        asked.clear()
        assertTrue(u.run(Long.MAX_VALUE))
        assertEquals(listOf("s5000", "s5001"), asked)
        assertEquals(at, u.status.value.finishedAt)
    }
}
