package com.rubengb.kalena.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Music kept on the watch (Jorge's note of 21-oct, 2A). */
class DownloadsTest {
    @Test
    fun fourHundredSongsAt128TakeAboutOnePointThreeGigabytes() {
        // 400 songs of about 3 min 20 s, as in Jorge's note.
        val bytes = 400 * Downloads.estimate(200_000, 128)
        assertTrue(bytes in 1_250_000_000L..1_450_000_000L)
    }

    @Test
    fun lowerQualityTakesLess() {
        assertTrue(Downloads.estimate(200_000, 96) < Downloads.estimate(200_000, 128))
        assertTrue(Downloads.estimate(200_000, 160) > Downloads.estimate(200_000, 128))
    }

    @Test
    fun itMustFitWithAMarginBeforeStarting() {
        assertTrue(DownloadPlan(10, 100L * 1_048_576, 1_000L * 1_048_576).fits)
        assertFalse(DownloadPlan(10, 900L * 1_048_576, 1_000L * 1_048_576).fits)
    }

    @Test
    fun readyCountsOnlyWhatIsOnTheWatch() {
        val list = DownloadedList("playlist", "p", "P", listOf("a", "b", "c"))
        val index = DownloadIndex(listOf(list), mapOf("a" to DownloadedSong("a", "A"), "c" to DownloadedSong("c", "C")))
        assertEquals(2, index.ready(list))
        assertTrue(index.isDownloaded("playlist", "p"))
        assertFalse(index.isDownloaded("album", "p"))
    }

    @Test
    fun defaultQualityIs128() = assertEquals(128, DownloadIndex().kbps)
}
