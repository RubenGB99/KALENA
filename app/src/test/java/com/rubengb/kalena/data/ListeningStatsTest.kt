package com.rubengb.kalena.data

import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.data.recap.ListeningStats
import com.rubengb.kalena.data.recap.StatsPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ListeningStatsTest {
    private val zone = ZoneId.of("Europe/Madrid")
    private val today = LocalDate.of(2026, 11, 12) // a Thursday

    private fun play(day: LocalDate, hour: Int, id: String, artist: String, minutes: Long = 3, album: String = "A-$artist") =
        ListeningLog.Play(
            t = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
            id = id, title = "Song $id", artists = listOf(artist), artistId = "id-$artist", album = album, albumId = album,
            ms = minutes * 60_000, dur = 200_000,
        )

    @Test fun weeksRunMondayToSundayInSpanish() {
        val w = StatsPeriod.current(StatsPeriod.Kind.WEEK, today)
        assertEquals(LocalDate.of(2026, 11, 9), w.start)
        assertEquals(LocalDate.of(2026, 11, 15), w.end)
        assertEquals("9–15 nov", w.range(2026))
        assertEquals("Esta semana", w.title(today))
        assertEquals("La semana pasada", w.previous().title(today))
        assertEquals("26 oct – 1 nov", w.previous().previous().range(2026))
        assertEquals("26 oct – 1 nov", w.previous().previous().title(today))
        assertEquals("28 dic – 3 ene 2027", StatsPeriod.of(StatsPeriod.Kind.WEEK, LocalDate.of(2027, 1, 2)).range(2026))
        assertEquals("noviembre de 2026", StatsPeriod.current(StatsPeriod.Kind.MONTH, today).range(2026))
        assertEquals("Este mes", StatsPeriod.current(StatsPeriod.Kind.MONTH, today).title(today))
        assertEquals("El año pasado", StatsPeriod.current(StatsPeriod.Kind.YEAR, today).previous().title(today))
        assertEquals("esta semana", w.inSentence(today))
    }

    @Test fun minutesTopsAndMoves() {
        val lastWeek = LocalDate.of(2026, 11, 3)
        val all = listOf(
            // Last week: B first, A second, C third.
            play(lastWeek, 10, "b1", "B"), play(lastWeek, 11, "b1", "B"), play(lastWeek, 12, "b1", "B"),
            play(lastWeek, 13, "a1", "A"), play(lastWeek, 14, "a1", "A"),
            play(lastWeek, 15, "c1", "C"),
            // This week: A first (up 1), B second (down 1), D third (new).
            play(LocalDate.of(2026, 11, 9), 10, "a1", "A"), play(LocalDate.of(2026, 11, 9), 11, "a1", "A"), play(LocalDate.of(2026, 11, 10), 10, "a1", "A"),
            play(LocalDate.of(2026, 11, 10), 11, "b1", "B"), play(LocalDate.of(2026, 11, 11), 11, "b1", "B"),
            play(LocalDate.of(2026, 11, 12), 9, "d1", "D"),
            // The same listen twice (from a device's file and the account): once.
            play(LocalDate.of(2026, 11, 12), 9, "d1", "D"),
            // A skip: in the minutes, not in the rankings.
            play(LocalDate.of(2026, 11, 12), 20, "c1", "C", minutes = 0).copy(ms = 10_000),
        )
        val s = ListeningStats.compute(StatsPeriod.current(StatsPeriod.Kind.WEEK, today), all, zone)
        assertEquals(7, s.plays)
        assertEquals(18L, s.minutes)
        assertEquals(listOf("A", "B", "D"), s.topArtists.map { it.entry.name })
        assertEquals(ListeningStats.Move.Up(1), s.topArtists[0].move)
        assertEquals(ListeningStats.Move.Down(1), s.topArtists[1].move)
        assertEquals(ListeningStats.Move.New, s.topArtists[2].move)
        assertEquals(listOf("a1", "b1", "d1"), s.topSongs.map { it.entry.id })
        assertEquals(3, s.topSongs[0].entry.plays)
        assertEquals("id-A", s.topArtists[0].art?.itemId)
        // Minutes per day, Monday to Sunday.
        assertEquals(listOf("L", "M", "X", "J", "V", "S", "D"), s.parts.map { it.label })
        assertEquals(listOf(6L, 6L, 3L, 3L, 0L, 0L, 0L), s.parts.map { it.minutes })
    }

    @Test fun earlierPeriodsWithListeningOnly() {
        val all = listOf(
            play(LocalDate.of(2026, 11, 3), 10, "a1", "A"),
            play(LocalDate.of(2026, 10, 14), 10, "b1", "B", minutes = 7),
            play(LocalDate.of(2026, 11, 10), 10, "c1", "C"),
        )
        val weeks = ListeningStats.earlier(StatsPeriod.Kind.WEEK, all, today, zone)
        assertEquals(listOf("2–8 nov", "12–18 oct"), weeks.map { it.period.range(2026) })
        assertEquals(7L, weeks[1].minutes)
        assertEquals("B", weeks[1].topArtist?.name)
        val months = ListeningStats.earlier(StatsPeriod.Kind.MONTH, all, today, zone)
        assertEquals(listOf("octubre de 2026"), months.map { it.period.range(2026) })
        assertTrue(ListeningStats.earlier(StatsPeriod.Kind.YEAR, all, today, zone).isEmpty())
    }

    @Test fun countsSentencesAndNoMovesWithoutABefore() {
        val all = listOf(
            play(LocalDate.of(2026, 11, 9), 10, "a1", "A", minutes = 61),
            play(LocalDate.of(2026, 11, 10), 10, "b1", "B"),
            play(LocalDate.of(2026, 11, 10), 11, "b2", "B", album = "A-A"),
        )
        val s = ListeningStats.compute(StatsPeriod.current(StatsPeriod.Kind.WEEK, today), all, zone)
        assertEquals(3, s.songCount); assertEquals(2, s.artistCount); assertEquals(2, s.albumCount)
        // Nothing heard the week before: nothing to compare with, no «Nuevo» everywhere.
        assertTrue(s.topSongs.all { it.move == null })
        val t = com.rubengb.kalena.ui.stats.StatsText
        assertEquals("Esta semana has escuchado 67 minutos", t.minutesSentence(s, today).toString())
        assertEquals("Esta semana has escuchado a 2 artistas", t.artistsSentence(s, today).toString())
        assertEquals("El día que más: el lunes 9, 1 h 1 min", t.busiest(s))
        assertEquals("Media de 16 min al día", t.average(s, today))
        val before = ListeningStats.compute(StatsPeriod.current(StatsPeriod.Kind.WEEK, today).next(), all, zone)
        assertEquals("La semana del 16–22 nov escuchaste 1 canción".replace("1 canción", "0 canciones"), t.songsSentence(before, today).toString())
        assertEquals("1 álbum", t.albums(1))
        assertEquals("1.234 minutos", t.minutes(1234))
    }
}
