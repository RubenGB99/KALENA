package com.rubengb.kalena.recap

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.data.recap.RecapStats
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneOffset

class RecapStatsTest {

    @get:Rule val tmp = TemporaryFolder()

    private val utc = ZoneOffset.UTC

    private fun play(day: String, id: String, artist: String, ms: Long = 180_000, year: Int? = 2018, time: String = "12:00:00") =
        ListeningLog.Play(
            t = LocalDateTime.parse(day + "T" + time).toInstant(utc).toEpochMilli(),
            id = id, title = "Canción $id", artists = listOf(artist), album = "Álbum $artist", albumId = "al-$artist",
            year = year, ms = ms, dur = 200_000,
        )

    @Test
    fun `a listen only from 90 percent of the song`() {
        // Jorge, 8-dic: a minute of a test is not a listen.
        assertTrue(!ListeningLog.counts(60_000, 200_000))
        assertTrue(!ListeningLog.counts(179_999, 200_000))
        assertTrue(ListeningLog.counts(180_000, 200_000))
        assertTrue(ListeningLog.counts(200_000, 200_000))
        // Length unknown: the old 10 seconds.
        assertTrue(ListeningLog.counts(10_000, 0))
        assertTrue(!ListeningLog.counts(9_999, 0))
    }

    @Test
    fun onlyTheYearCountsAndRankingsFollowListens() {
        val plays = listOf(
            play("2025-12-31", "old", "Viejo"),
            play("2026-10-06", "a", "Aitana"), play("2026-10-07", "a", "Aitana"), play("2026-10-08", "a", "Aitana"),
            play("2026-10-07", "b", "Rels B"), play("2026-10-07", "b", "Rels B", time = "13:00:00"),
            play("2026-11-01", "c", "Vicco", ms = 5_000), // a skip: not in rankings
        )
        val s = RecapStats.compute(2026, plays, utc)
        assertEquals(6, s.plays)
        assertEquals(listOf("a", "b"), s.topSongs.map { it.key })
        assertEquals("Aitana", s.topArtists.first().name)
        assertEquals(2, s.artists)
        assertEquals(LocalDate.of(2026, 10, 6), s.firstDay)
        assertEquals(LocalDate.of(2026, 10, 7), s.busiestDay?.first)
        assertEquals("Aitana", s.artistByMonth[Month.OCTOBER]?.name)
        assertEquals(3, s.longestStreak?.days)
        assertEquals("Aitana", s.longestStreak?.artist)
        assertEquals(30, s.soundAge) // music from 2018 heard in 2026: 8 years + 22
        assertEquals(15L, s.minutes) // 5 × 3 min, plus a 5 s skip
    }

    @Test
    fun yearPlaylistAndEachArtistsSong() {
        val plays = (1..7).flatMap { i -> List(8 - i) { k -> play("2026-10-0${1 + k % 7}", "s$i", if (i % 2 == 0) "Rels B" else "Aitana", time = "1$i:0$k:00") } } +
            play("2026-10-09", "skip", "Vicco", ms = 5_000)
        val s = RecapStats.compute(2026, plays, utc)
        // All the counted songs, the most played first (the top 5 is only the beginning).
        assertEquals(listOf("s1", "s2", "s3", "s4", "s5", "s6", "s7"), s.yearSongs)
        assertEquals(5, s.topSongs.size)
        assertEquals("s1", s.songOfArtist["Aitana"])
        assertEquals("s2", s.songOfArtist["Rels B"])
    }

    @Test
    fun theSameListenFromTwoSourcesCountsOnce() {
        val p = play("2026-10-06", "a", "Aitana")
        assertEquals(1, RecapStats.compute(2026, listOf(p, p), utc).plays)
    }

    @Test
    fun soundAgeFollowsHowOldTheMusicIs() {
        fun age(vararg years: Int) = RecapStats.compute(2026, years.mapIndexed { i, y -> play("2026-10-06", "s$i", "A", year = y, time = "12:%02d:00".format(i)) }, utc).soundAge
        assertEquals(22, age(2026))
        assertEquals(72, age(1976))
        assertEquals(47, age(2026, 1976)) // a mix lands in between
        assertEquals(100, age(1910))
        assertNull(RecapStats.compute(2026, listOf(play("2026-10-06", "a", "A", year = null)), utc).soundAge)
    }

    @Test
    fun emptyYear() {
        val s = RecapStats.compute(2026, emptyList(), utc)
        assertTrue(s.isEmpty)
        assertNull(s.longestStreak)
    }

    @Test
    fun logKeepsMonthsAndIgnoresSkips() = runTest {
        val log = ListeningLog(tmp.root, JellyfinJson.instance) { utc }
        assertEquals(YearMonth.of(2026, 10), log.record(play("2026-10-06", "a", "Aitana")))
        assertNull(log.record(play("2026-10-06", "b", "Rels B", ms = 3_000)))
        log.record(play("2026-11-02", "c", "Vicco"))
        assertEquals(1, log.month(YearMonth.of(2026, 10)).size)
        assertEquals(2, ListeningLog(tmp.root, JellyfinJson.instance) { utc }.year(2026).size)
    }

    @Test
    fun resetForgetsWhatCameBefore() = runTest {
        val log = ListeningLog(tmp.root, JellyfinJson.instance) { utc }
        log.record(play("2026-10-06", "a", "Aitana"))
        log.record(play("2026-11-02", "b", "Vicco", time = "10:00:00"))
        log.record(play("2026-11-02", "c", "Rels B", time = "18:00:00"))
        // «Reiniciar reproducciones» at noon on 2 November: only the evening listen stays.
        log.clearBefore(LocalDateTime.parse("2026-11-02T12:00:00").toInstant(ZoneOffset.UTC).toEpochMilli())
        assertEquals(listOf("c"), log.year(2026).map { it.id })
        assertTrue(log.month(YearMonth.of(2026, 10)).isEmpty())
    }
}
