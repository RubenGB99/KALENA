package com.rubengb.kalena.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kalena's updater on the watch (1.10.0): which file of the release, and only a newer one. */
class WatchUpdaterTest {
    private val assets = listOf(
        Triple("Kalena-2.39.0.apk", "https://github.com/RubenGB99/kalena-releases/releases/download/v2.39.0/Kalena-2.39.0.apk", 30_000_000L),
        Triple("Kalena-Reloj-1.10.1.apk", "https://github.com/RubenGB99/kalena-releases/releases/download/v2.39.0/Kalena-Reloj-1.10.1.apk", 4_700_000L),
    )

    @Test
    fun findsTheWatchsApkWhenNewer() {
        val u = WatchUpdater.newerIn(assets, "1.10.0")!!
        assertEquals("1.10.1", u.version)
        assertTrue(u.url.endsWith("Kalena-Reloj-1.10.1.apk"))
        assertNull(WatchUpdater.newerIn(assets, "1.10.1"))
        assertNull(WatchUpdater.newerIn(assets, "1.10.1-debug"))
    }

    @Test
    fun itsProfileComesWithIt() {
        val base = "https://github.com/RubenGB99/kalena-releases/releases/download/v2.39.0/"
        assertNull(WatchUpdater.newerIn(assets + Triple("Kalena-2.39.0.dm", base + "Kalena-2.39.0.dm", 9L), "1.10.0")!!.profileUrl)
        assertEquals(base + "Kalena-Reloj-1.10.1.dm", WatchUpdater.newerIn(assets + Triple("Kalena-Reloj-1.10.1.dm", base + "Kalena-Reloj-1.10.1.dm", 9L), "1.10.0")!!.profileUrl)
    }

    @Test
    fun neverTheSameOrOlderNorFromElsewhere() {
        assertTrue(WatchUpdater.newer("1.10.0", "1.9.1"))
        assertFalse(WatchUpdater.newer("1.9.1", "1.9.1"))
        assertFalse(WatchUpdater.newer("1.9.0", "1.9.1"))
        val elsewhere = listOf(Triple("Kalena-Reloj-9.0.0.apk", "http://example.com/Kalena-Reloj-9.0.0.apk", 1L))
        assertNull(WatchUpdater.newerIn(elsewhere, "1.0.0"))
        assertNull(WatchUpdater.newerIn(listOf(Triple("Kalena-2.39.0.apk", "https://github.com/x", 1L)), "1.0.0"))
    }
}
