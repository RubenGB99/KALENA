package com.rubengb.kalena.ui.material

import com.rubengb.kalena.data.recap.ListeningLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class HomeDayTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private fun at(d: LocalDate, h: Int = 12) = d.atTime(h, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private fun play(id: String, t: Long, album: String? = null, ms: Long = 180_000) =
        ListeningLog.Play(t, id, "T$id", listOf("A"), album = album?.let { "Album $it" }, albumId = album, ms = ms, dur = 200_000)

    @Test fun weekCountsOnlyTheLastSevenDaysMostHeardFirst() {
        val today = LocalDate.of(2026, 11, 3)
        val now = at(today, 18)
        val plays = listOf(
            play("a", at(today.minusDays(1))), play("a", at(today.minusDays(2))),
            play("b", at(today)), play("b", at(today.minusDays(3))), play("b", at(today.minusDays(4))),
            play("c", at(today.minusDays(10))), play("c", at(today.minusDays(11))), play("c", at(today.minusDays(12))), play("c", at(today.minusDays(13))),
            play("d", at(today, 10)),
        )
        assertEquals(listOf("b", "a", "d"), HomeDay.week(plays, now))
    }

    @Test fun weekTiesGoToTheOneHeardLast() {
        val today = LocalDate.of(2026, 11, 3)
        val plays = listOf(play("x", at(today, 9)), play("y", at(today, 11)))
        assertEquals(listOf("y", "x"), HomeDay.week(plays, at(today, 18)))
    }

    @Test fun onThisDayPicksTheLatestEarlierYearAndTheLongestHeardAlbum() {
        val today = LocalDate.of(2026, 11, 3)
        val plays = listOf(
            play("1", at(LocalDate.of(2024, 11, 3)), album = "old", ms = 999_000),
            play("2", at(LocalDate.of(2025, 11, 3)), album = "short", ms = 100_000),
            play("3", at(LocalDate.of(2025, 11, 3), 15), album = "long", ms = 150_000),
            play("4", at(LocalDate.of(2025, 11, 3), 16), album = "long", ms = 150_000),
            play("5", at(LocalDate.of(2025, 11, 4)), album = "nextday", ms = 999_000),
            play("6", at(today), album = "thisyear", ms = 999_000),
        )
        val r = HomeDay.onThisDay(plays, today, zone)!!
        assertEquals("long", r.albumId)
        assertEquals(2025, r.year)
    }

    @Test fun onThisDayIsNothingWithoutAnEarlierYear() {
        val today = LocalDate.of(2026, 11, 3)
        assertNull(HomeDay.onThisDay(listOf(play("1", at(today), album = "a")), today, zone))
    }

    @Test fun artistOfTheDayStaysAllDayAndChangesNextDay() {
        val list = listOf("A", "B", "C")
        val d = LocalDate.of(2026, 11, 3)
        assertEquals(HomeDay.ofTheDay(list, d), HomeDay.ofTheDay(list, d))
        assert(HomeDay.ofTheDay(list, d) != HomeDay.ofTheDay(list, d.plusDays(1)))
        assertNull(HomeDay.ofTheDay(emptyList<String>(), d))
    }
}
