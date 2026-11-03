package com.rubengb.kalena.ui.material

import com.rubengb.kalena.data.recap.ListeningLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/** «Tu mes en Kalena»: its figures from the listening history. */
class MonthSummaryTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private fun play(day: Int, id: String, title: String, artist: String, minutes: Int, month: Int = 10) = ListeningLog.Play(
        t = LocalDateTime.of(2026, month, day, 20, 0).atZone(zone).toInstant().toEpochMilli(), id = id, title = title, artists = listOf(artist),
        album = "A-$artist", albumId = "al-$artist", ms = minutes * 60_000L, dur = 200_000,
    )

    @Test fun figures() {
        val oct = listOf(
            play(5, "s1", "Shameless", "Camila Cabello", 4), play(6, "s1", "Shameless", "Camila Cabello", 4), play(12, "s1", "Shameless", "Camila Cabello", 4),
            play(5, "s2", "Believer", "Imagine Dragons", 3), play(7, "s3", "Nueva", "Aitana", 3),
            play(8, "s4", "Saltada", "Aitana", 0),   // 0 min: in the time, not in the rankings
        )
        val sep = listOf(play(10, "s1", "Shameless", "Camila Cabello", 9, month = 9))
        val s = MonthSummary.of(YearMonth.of(2026, 10), oct, sep, earlierIds = setOf("s1", "s2"), zone = zone)
        assertEquals(18, s.minutes)
        assertEquals(100, s.change)                       // 18 against 9
        assertEquals(listOf("Shameless", "Believer", "Nueva"), s.topSongs.map { it.name })
        assertEquals(3, s.topSongs.first().plays)
        assertEquals("Camila Cabello", s.topArtist?.name)
        assertEquals("Nueva", s.firstDiscovery?.name)     // the first one never heard before
        assertEquals(4, s.songs)
        assertEquals(11L, s.byWeekday[0])   // Mondays 5 and 12: 4 + 3 + 4 min
    }

    @Test fun nothingBefore() {
        val s = MonthSummary.of(YearMonth.of(2026, 10), listOf(play(5, "s1", "A", "B", 5)), emptyList(), emptySet(), zone)
        assertNull(s.change)
    }
}
