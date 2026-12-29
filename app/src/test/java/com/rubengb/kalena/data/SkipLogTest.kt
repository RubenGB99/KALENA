package com.rubengb.kalena.data

import com.rubengb.kalena.data.recap.SkipLog
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.scrobble.PlayEvent
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SkipLogTest {
    @get:Rule val dir = TemporaryFolder()

    private fun at(id: String, ms: Long, skipped: Boolean = true) =
        PlayEvent(Song(id, id, emptyList(), null, null, null, 200_000, null, null, null, null, false, 0, null, null, null, null), "p", ms, false, false, "RepeatNone", false, skipped = skipped)

    @Test
    fun leftAtTheBeginningIsASkipAndHearingItTakesOneAway() = runBlocking {
        val file = File(dir.root, "skips.json")
        val log = SkipLog(file, Json)
        repeat(3) { log.onStop(at("a", 8_000), false) }
        log.onStop(at("b", 500), false) // Only passing by.
        log.onStop(at("c", 100_000), false) // Half heard.
        log.onStop(at("d", 15_000, skipped = false), false) // Kalena closed.
        log.onStart(at("e", 15_000)); log.onStop(at("e", 15_000), false) // Left paused there, it never sounded.
        assertEquals(mapOf("a" to 3), log.all())
        log.onStop(at("a", 200_000), true)
        assertEquals(mapOf("a" to 2), SkipLog(file, Json).all())
        repeat(3) { log.onStop(at("a", 195_000), false) }
        assertTrue(log.all().isEmpty())
    }
}
