package com.rubengb.kalena.ui.home

import com.rubengb.kalena.data.repository.Mood
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtistRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Inicio's rotation in Inmersivo (Rubén, 27-oct): order, part of the day, «Un día como hoy», sessions. */
class HomeRotationTest {
    private val all = HomeSection.entries.toSet()

    @Test fun mixesThenQuickAccessFirstThenTheRest() {
        val order = homeOrder(all, seed = 42)
        assertEquals(listOf(HomeSection.QUICK_ACCESS, HomeSection.SMART_MIXES), order.take(2))
        assertEquals(all - HomeSection.MOODS, order.toSet())
        assertEquals(order.size, order.distinct().size)
    }

    @Test fun sameSeedSameOrderOtherSeedsOtherOrders() {
        assertEquals(homeOrder(all, 7), homeOrder(all, 7))
        val orders = (1L..20L).map { homeOrder(all, it) }.toSet()
        assertTrue("20 seeds gave only ${orders.size} orders", orders.size >= 15)
    }

    @Test fun onlyTheSectionsTurnedOn() {
        val on = setOf(HomeSection.MOODS, HomeSection.FORGOTTEN, HomeSection.ON_THIS_DAY)
        val order = homeOrder(on, 3)
        assertEquals(on - HomeSection.MOODS, order.toSet())
        assertFalse(HomeSection.SMART_MIXES in order)
    }

    @Test fun partsOfTheDay() {
        assertEquals(DayPeriod.MORNING, dayPeriod(6))
        assertEquals(DayPeriod.MORNING, dayPeriod(13))
        assertEquals(DayPeriod.AFTERNOON, dayPeriod(14))
        assertEquals(DayPeriod.AFTERNOON, dayPeriod(18))
        assertEquals(DayPeriod.EVENING, dayPeriod(19))
        assertEquals(DayPeriod.EVENING, dayPeriod(21))
        assertEquals(DayPeriod.NIGHT, dayPeriod(22))
        assertEquals(DayPeriod.NIGHT, dayPeriod(1))
        assertEquals(DayPeriod.LATE, dayPeriod(2))
        assertEquals(DayPeriod.LATE, dayPeriod(5))
        assertEquals(listOf(Mood.NIGHT, Mood.ROMANTIC, Mood.CHILL), dayPeriod(23).moods)
    }

    private fun album(id: String, date: String?) = Album(
        id = id, title = id, artists = listOf(ArtistRef(null, "X")), year = date?.take(4)?.toInt(), songCount = null,
        durationMs = null, artwork = null, isFavorite = false, dateAdded = null, releaseDate = date?.let { "${it}T00:00:00.0000000Z" },
    )

    @Test fun onThisDayWindowOrderAndYears() {
        val today = LocalDate.of(2026, 10, 27)
        val picks = onThisDay(
            listOf(
                album("same_old", "1996-10-27"),
                album("same_new", "2011-10-27"),
                album("two_days", "2005-10-29"),
                album("four_days", "2005-10-31"),
                album("this_year", "2026-10-27"),
                album("no_day", null),
            ),
            today,
        )
        assertEquals(listOf("same_old", "same_new", "two_days"), picks.map { it.album.id })
        assertEquals(30, picks[0].years)
        assertTrue(picks[0].sameDay)
        assertFalse(picks[2].sameDay)
    }

    @Test fun onThisDayAcrossNewYear() {
        val picks = onThisDay(listOf(album("dec30", "1999-12-30"), album("jan5", "2001-01-05")), LocalDate.of(2027, 1, 1))
        assertEquals(listOf("dec30"), picks.map { it.album.id })
        assertEquals(2, dayDistance(LocalDate.of(1999, 12, 30), LocalDate.of(2027, 1, 1)))
    }

    @Test fun leapDayInAYearWithoutIt() {
        assertEquals(0, dayDistance(LocalDate.of(2000, 2, 29), LocalDate.of(2027, 2, 28)))
    }

    @Test fun sessionsLastUntilThirtyMinutesAway() {
        assertFalse(HomeSession.startsNewSession(stoppedAt = 0, now = 10_000_000))
        assertFalse(HomeSession.startsNewSession(stoppedAt = 1_000, now = 1_000 + HomeSession.AWAY_MS - 1))
        assertTrue(HomeSession.startsNewSession(stoppedAt = 1_000, now = 1_000 + HomeSession.AWAY_MS))
    }

    @Test fun picksAreStablePerSeedAndDifferPerSection() {
        val items = (1..50).toList()
        assertEquals(pickFor(items, 9, 1), pickFor(items, 9, 1))
        val bySalt = (1..10).map { pickFor(items, 9, it) }.toSet()
        assertTrue(bySalt.size > 3)
        assertEquals(null, pickFor(emptyList<Int>(), 9, 1))
        assertNotEquals(null, pickFor(items, 9, 1))
    }

    @Test
    fun noMoodsInInmersivo() {
        val order = homeOrder(HomeSection.entries, seed = 7L)
        assertFalse(HomeSection.MOODS in order)
    }
}
