package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.lyrics.LyricsUpgrade.Outcome
import com.rubengb.kalena.data.repository.LyricsRepository.Upgrade
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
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
    private var answer: suspend (Song) -> Upgrade = { if (it.id.removePrefix("s").toInt() % 3 == 0) Upgrade.SAVED else Upgrade.KEPT }

    private var internet = 0L
    private fun upgrade(dir: java.io.File = tmp.root, pauseMs: Long = 0) = LyricsUpgrade(
        dir, Json,
        songsPage = { start, limit -> library.drop(start).take(limit) },
        upgradeSong = { asked += it.id; answer(it) },
        internetAsked = { internet },
        pauseMs = pauseMs,
        allowed = { may },
    )
    private var may = true

    /** Rubén, 12-nov, 02:24: «al entrar después de actualizar que se ponga a buscar todas las letras». */
    @Test fun startsByItselfAfterTheUpdate() = runBlocking {
        // Never started (3.1.9 and before: until the button).
        val never = tmp.newFolder("never")
        java.io.File(never, "status.json").writeText("""{"started":false,"rules":3}""")
        library = (1..3).map(::song)
        assertEquals(Outcome.FINISHED, upgrade(never).run(Long.MAX_VALUE))
        assertEquals(listOf("s1", "s2", "s3"), asked)
        // Paused with the old rules: it goes again too.
        val paused = tmp.newFolder("paused")
        java.io.File(paused, "status.json").writeText("""{"started":true,"paused":true,"total":3,"done":1,"rules":3}""")
        java.io.File(paused, "done.txt").writeText("s1\n")
        asked.clear()
        assertEquals(Outcome.FINISHED, upgrade(paused).run(Long.MAX_VALUE))
        assertEquals(listOf("s1", "s2", "s3"), asked)
        // Once: a pause after that is kept, also when Kalena opens again.
        val u = upgrade(paused)
        u.pause(true)
        asked.clear()
        library = library + song(9)
        assertEquals(Outcome.OFF, upgrade(paused).run(Long.MAX_VALUE))
        assertTrue(asked.isEmpty())
    }

    /** Changed to Material half way: it stops, and the songs left are not taken for done. */
    @Test fun stopsWhenItMayNotGoOn() = runBlocking {
        library = (1..5).map(::song)
        val u = upgrade(tmp.newFolder("material"))
        u.start()
        answer = { if (it.id == "s2") may = false; Upgrade.KEPT }
        assertEquals(Outcome.OFF, u.run(Long.MAX_VALUE))
        assertEquals(listOf("s1", "s2"), asked)
        may = true; asked.clear()
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE))
        assertEquals(listOf("s3", "s4", "s5"), asked)
    }

    @Test fun everySongOnceAndThenItIsFinished() = runBlocking {
        val u = upgrade()
        u.start()
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE))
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
        assertEquals(Outcome.MORE, first.run(500_000) { clock })
        assertEquals(500, first.status.value.done)
        // Kalena closed: a new one reads what was done from its folder.
        asked.clear()
        val second = upgrade()
        assertEquals(Outcome.FINISHED, second.run(Long.MAX_VALUE) { clock })
        assertEquals("only the songs left", 703, asked.size)
        assertEquals(1_203, second.status.value.done)
    }

    @Test fun noConnectionStopsTheTurnAndCountsAgainstNoSong() = runBlocking {
        val u = upgrade()
        u.start()
        answer = { Upgrade.FAILED }
        repeat(4) { assertEquals(Outcome.STALLED, u.run(Long.MAX_VALUE)) }
        assertEquals("stops after a few failures in a row (no connection), every time", 20, asked.size)
        assertEquals(0, u.status.value.done)
        assertTrue("none counted against its song", u.status.value.tries.isEmpty())
        answer = { Upgrade.KEPT }
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE))
        assertEquals(0, u.status.value.gaveUp)
    }

    /**
     * Rubén, 21:02: stopped at 138 of 153. In 3.1.3 a song that always failed was asked again
     * first in every turn: a few of them at the front of what was left, and nothing more was done.
     */
    @Test fun aSongThatAlwaysFailsDoesNotHoldBackTheRest() = runBlocking {
        library = (1..153).map(::song)
        val broken = setOf("s139", "s140", "s141", "s142", "s150")
        answer = { if (it.id in broken) Upgrade.FAILED else Upgrade.KEPT }
        val u = upgrade()
        u.start()
        var clock = 0L
        // The songs that work are done in the first turn; the broken ones, passed over.
        assertEquals(Outcome.MORE, u.run(Long.MAX_VALUE) { clock })
        assertEquals(148, u.status.value.done)
        assertEquals(Outcome.MORE, u.run(Long.MAX_VALUE) { clock })
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE) { clock })
        assertEquals("left as they were after ${LyricsUpgrade.MAX_TRIES} tries", 5, u.status.value.gaveUp)
        assertEquals(153, u.status.value.done)
        assertTrue(u.status.value.finished)
        assertEquals("each broken one asked 3 times", 3, asked.count { it == "s139" })
    }

    @Test fun twoTurnsAtOnceDoNotBothRun() = runBlocking {
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        answer = { gate.await(); Upgrade.KEPT }
        val u = upgrade()
        u.start()
        val one = kotlinx.coroutines.GlobalScope.async(kotlinx.coroutines.Dispatchers.Default) { u.run(Long.MAX_VALUE) }
        while (asked.isEmpty()) kotlinx.coroutines.delay(5)
        assertEquals(Outcome.BUSY, u.run(Long.MAX_VALUE))
        gate.complete(Unit)
        assertEquals(Outcome.FINISHED, one.await())
    }

    @Test fun pausedDoesNothing() = runBlocking {
        val u = upgrade()
        u.start(); u.pause(true)
        assertEquals(Outcome.OFF, u.run(Long.MAX_VALUE))
        assertTrue(asked.isEmpty())
    }

    @Test fun songsAddedLaterAreDoneButTheButtonStaysGone() = runBlocking {
        val u = upgrade()
        u.start()
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE))
        val at = u.status.value.finishedAt
        library = library + listOf(song(5_000), song(5_001))
        asked.clear()
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE))
        assertEquals(listOf("s5000", "s5001"), asked)
        assertEquals(at, u.status.value.finishedAt)
    }

    /** 3.1.4: lrc.red over edited lyrics. Done with the old rules: every song again, once. */
    @Test fun newRulesLookAtEverySongAgain() = runBlocking {
        val dir = tmp.newFolder("old")
        // As 3.1.3 left it: finished, without «rules».
        java.io.File(dir, "status.json").writeText("""{"started":true,"total":3,"done":3,"saved":1,"finishedAt":5}""")
        java.io.File(dir, "done.txt").writeText("s1\ns2\ns3\n")
        library = (1..3).map(::song)
        val u = upgrade(dir)
        u.load()
        assertEquals(0, u.status.value.done)
        assertTrue("its progress shows again", !u.status.value.finished)
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE))
        assertEquals(listOf("s1", "s2", "s3"), asked)
        // And only once.
        asked.clear()
        val again = upgrade(dir)
        assertEquals(Outcome.FINISHED, again.run(Long.MAX_VALUE))
        assertTrue(asked.isEmpty())
    }

    /** What is kept is not asked again: no pause after those (153 songs looked at again in seconds, not 9 minutes). */
    @Test fun pausesOnlyAfterAskingTheInternet() = runBlocking {
        library = (1..153).map(::song)
        val u = upgrade(pauseMs = 3_000)
        u.start()
        val took = kotlin.system.measureTimeMillis {
            assertEquals(Outcome.FINISHED, kotlinx.coroutines.withTimeout(10_000) { u.run(Long.MAX_VALUE) })
        }
        println("153 songs from what is kept: $took ms")
        assertTrue(took < 2_000)
        // One that asked the internet: its pause.
        library = library + song(999)
        answer = { internet++; Upgrade.KEPT }
        val took2 = kotlin.system.measureTimeMillis { u.run(Long.MAX_VALUE) }
        assertTrue("a pause after asking: $took2", took2 >= 3_000)
    }

    /** Rubén, 11-nov, 10:50: which songs could not be reviewed, to review them by hand; ✓ and «Intentar otra vez». */
    @Test fun theSongsThatCouldNotBeReviewedAreKnown() = runBlocking {
        library = (1..20).map(::song)
        val broken = setOf("s3", "s7")
        answer = { if (it.id in broken) Upgrade.FAILED else Upgrade.KEPT }
        val u = upgrade()
        u.start()
        repeat(LyricsUpgrade.MAX_TRIES) { u.run(Long.MAX_VALUE) }
        assertEquals(listOf("s3", "s7"), u.status.value.gaveUpIds)
        assertTrue(u.status.value.finished)
        // Reviewed by hand: off the list.
        u.reviewed("s3")
        assertEquals(listOf("s7"), u.status.value.gaveUpIds)
        // «Intentar otra vez»: asked again, and now it works.
        answer = { Upgrade.KEPT }
        asked.clear()
        u.retry()
        assertEquals(Outcome.FINISHED, u.run(Long.MAX_VALUE))
        assertEquals(listOf("s7"), asked)
        assertTrue(u.status.value.gaveUpIds.isEmpty())
        // Kept after Kalena closes.
        val again = upgrade()
        again.load()
        assertTrue(again.status.value.gaveUpIds.isEmpty())
    }

    /** 3.1.6 kept only how many (rules 2): all again once, to know which. */
    @Test fun fromRulesTwoTheListIsMadeAgain() = runBlocking {
        val dir = tmp.newFolder("r2")
        java.io.File(dir, "status.json").writeText("""{"started":true,"total":2,"done":2,"gaveUp":1,"finishedAt":5,"rules":2}""")
        java.io.File(dir, "done.txt").writeText("s1\ns2\n")
        library = (1..2).map(::song)
        answer = { if (it.id == "s2") Upgrade.FAILED else Upgrade.KEPT }
        val u = upgrade(dir)
        repeat(LyricsUpgrade.MAX_TRIES) { u.run(Long.MAX_VALUE) }
        assertEquals(listOf("s2"), u.status.value.gaveUpIds)
    }
}
