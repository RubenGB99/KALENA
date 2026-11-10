package com.rubengb.kalena.data.recap

import com.rubengb.kalena.domain.model.ArtworkRef
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * «Estadísticas de escucha» (3.1.0, Rubén, 10-nov, after Spotify's): a week, a month or a year of
 * listening worked out from Kalena's own history ([ListeningLog], the one Recap uses): minutes, how
 * they spread over the period, the most heard songs, artists and albums with how each moved since
 * the period before, and the earlier periods that had listening. Each user only sees their own.
 */
data class ListeningStats(
    val period: StatsPeriod,
    val minutes: Long,
    val plays: Int,
    /** Minutes in each part of the period: days of the week or month, months of the year. */
    val parts: List<Part>,
    val topSongs: List<Ranked>,
    val topArtists: List<Ranked>,
    val topAlbums: List<Ranked>,
    /** How many different songs, artists and albums were heard (counted listens, as the lists). */
    val songCount: Int = 0,
    val artistCount: Int = 0,
    val albumCount: Int = 0,
) {
    data class Part(val label: String, val minutes: Long)

    /**
     * A song, artist or album in its place, and how it moved since the period before (null when
     * nothing was heard in the period before: there is nothing to compare with).
     */
    data class Ranked(val place: Int, val entry: RecapStats.Entry, val move: Move?) {
        /** The picture: the cover (songs, albums) or the artist's photo (asked by id; by name if it has none). */
        val art: ArtworkRef? get() = entry.art ?: entry.id?.let { ArtworkRef(it, null) }
    }

    sealed interface Move {
        data class Up(val by: Int) : Move
        data class Down(val by: Int) : Move
        data object Same : Move
        /** Not among the period before's. */
        data object New : Move
    }

    val isEmpty: Boolean get() = plays == 0

    /** The part with most minutes (a day, or a month of the year), if any had listening. */
    val busiest: Part? get() = parts.maxByOrNull { it.minutes }?.takeIf { it.minutes > 0 }

    /** An earlier period in the list: its minutes and its top artist. */
    data class Summary(val period: StatsPeriod, val minutes: Long, val topArtist: RecapStats.Entry?)

    companion object {
        /** How many of each the lists show. */
        const val TOP = 10

        fun compute(period: StatsPeriod, all: List<ListeningLog.Play>, zone: ZoneId = ZoneId.systemDefault()): ListeningStats {
            val plays = playsIn(period, all, zone)
            val before = playsIn(period.previous(), all, zone)
            val songs = rankSongs(plays)
            val artists = rankArtists(plays)
            val albums = rankAlbums(plays)
            return ListeningStats(
                period = period,
                minutes = plays.sumOf { it.ms } / 60_000,
                plays = plays.size,
                parts = parts(period, plays, zone),
                topSongs = withMoves(songs, rankSongs(before)),
                topArtists = withMoves(artists, rankArtists(before)),
                topAlbums = withMoves(albums, rankAlbums(before)),
                songCount = songs.size,
                artistCount = artists.size,
                albumCount = albums.size,
            )
        }

        /**
         * The periods of [kind] before the current one that had listening, latest first, up to
         * [max]: what «Semanas / Meses / Años anteriores» lists.
         */
        fun earlier(kind: StatsPeriod.Kind, all: List<ListeningLog.Play>, today: LocalDate, zone: ZoneId = ZoneId.systemDefault(), max: Int = 12): List<Summary> {
            val current = StatsPeriod.current(kind, today)
            // Each listen into its period once (years of history: never a pass over all of it per period).
            return distinct(all).groupBy { StatsPeriod.of(kind, dateOf(it, zone)) }
                .filterKeys { it.start.isBefore(current.start) }
                .entries.sortedByDescending { it.key.start }
                .take(max)
                .map { (p, ps) -> Summary(p, ps.sumOf { it.ms } / 60_000, rankArtists(ps).firstOrNull()) }
        }

        private fun dateOf(p: ListeningLog.Play, zone: ZoneId): LocalDate = Instant.ofEpochMilli(p.t).atZone(zone).toLocalDate()

        /** Each listen once (the same listen can come from a device's file and the account). */
        private fun distinct(all: List<ListeningLog.Play>) = all.distinctBy { it.t to it.id }

        private fun playsIn(period: StatsPeriod, all: List<ListeningLog.Play>, zone: ZoneId) =
            distinct(all).filter { period.contains(dateOf(it, zone)) }.sortedBy { it.t }

        /** A listen counts for the rankings as in Recap: 30 s or half the song. */
        private fun counted(plays: List<ListeningLog.Play>) =
            plays.filter { it.ms >= RecapStats.COUNTED_MS || (it.dur > 0 && it.ms * 2 >= it.dur) }

        private fun rank(
            plays: List<ListeningLog.Play>,
            group: (ListeningLog.Play) -> List<String>,
            entry: (String, List<ListeningLog.Play>) -> RecapStats.Entry,
        ): List<RecapStats.Entry> =
            counted(plays).flatMap { p -> group(p).map { it to p } }
                .groupBy({ it.first }, { it.second })
                .map { (k, ps) -> entry(k, ps) }
                // Most listens first; the same: more minutes; the same: the name, so it is stable.
                .sortedWith(compareByDescending<RecapStats.Entry> { it.plays }.thenByDescending { it.minutes }.thenBy { it.name })

        private fun rankSongs(plays: List<ListeningLog.Play>) = rank(plays, { listOf(it.id) }) { k, ps ->
            val p = ps.last()
            RecapStats.Entry(k, p.title, p.artists.joinToString(", "), ps.size, ps.sumOf { it.ms } / 60_000, coverOf(ps), p.id)
        }

        private fun rankArtists(plays: List<ListeningLog.Play>) = rank(plays, { it.artists }) { k, ps ->
            RecapStats.Entry(k, k, null, ps.size, ps.sumOf { it.ms } / 60_000, null, ps.firstNotNullOfOrNull { p -> p.artistId.takeIf { p.artists.firstOrNull() == k } })
        }

        private fun rankAlbums(plays: List<ListeningLog.Play>) = rank(plays, { listOfNotNull(it.albumId ?: it.album) }) { k, ps ->
            val p = ps.last()
            RecapStats.Entry(k, p.album ?: k, p.artists.firstOrNull(), ps.size, ps.sumOf { it.ms } / 60_000, coverOf(ps), p.albumId)
        }

        /**
         * The cover of a song or album: the one kept with its latest listen that has one, else the
         * album's picture (a song in Jellyfin rarely has a picture of its own).
         */
        private fun coverOf(ps: List<ListeningLog.Play>): ArtworkRef? =
            ps.asReversed().firstNotNullOfOrNull { it.art } ?: ps.asReversed().firstNotNullOfOrNull { it.albumId }?.let { ArtworkRef(it, null) }

        private fun withMoves(now: List<RecapStats.Entry>, before: List<RecapStats.Entry>): List<Ranked> {
            val was = before.withIndex().associate { (i, e) -> e.key to i + 1 }
            return now.take(TOP).mapIndexed { i, e ->
                val place = i + 1
                val move = if (before.isEmpty()) null else when (val w = was[e.key]) {
                    null -> Move.New
                    place -> Move.Same
                    else -> if (w > place) Move.Up(w - place) else Move.Down(place - w)
                }
                Ranked(place, e, move)
            }
        }

        private fun parts(period: StatsPeriod, plays: List<ListeningLog.Play>, zone: ZoneId): List<Part> {
            val byDay = plays.groupBy { dateOf(it, zone) }.mapValues { (_, l) -> l.sumOf { it.ms } / 60_000 }
            return when (period.kind) {
                StatsPeriod.Kind.WEEK -> (0 until 7).map { i ->
                    val d = period.start.plusDays(i.toLong())
                    Part(WEEKDAY_LETTERS[i], byDay[d] ?: 0)
                }
                StatsPeriod.Kind.MONTH -> (0 until period.start.lengthOfMonth()).map { i ->
                    val d = period.start.plusDays(i.toLong())
                    Part("${d.dayOfMonth}", byDay[d] ?: 0)
                }
                StatsPeriod.Kind.YEAR -> (1..12).map { m ->
                    Part(MONTH_LETTERS[m - 1], plays.filter { dateOf(it, zone).monthValue == m }.sumOf { it.ms } / 60_000)
                }
            }
        }

        private val WEEKDAY_LETTERS = listOf("L", "M", "X", "J", "V", "S", "D")
        private val MONTH_LETTERS = listOf("E", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
    }
}

/** A week (Monday to Sunday), a month or a year, inclusive. */
data class StatsPeriod(val kind: Kind, val start: LocalDate, val end: LocalDate) {
    enum class Kind { WEEK, MONTH, YEAR }

    fun contains(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)

    fun previous(): StatsPeriod = of(kind, start.minusDays(1))

    fun next(): StatsPeriod = of(kind, end.plusDays(1))

    fun isCurrent(today: LocalDate) = contains(today)

    /** Its dates, in Spanish: «9–15 nov», «27 oct – 2 nov», «noviembre de 2026», «2026». */
    fun range(thisYear: Int = LocalDate.now().year): String = when (kind) {
        Kind.WEEK -> if (start.month == end.month) "${start.dayOfMonth}–${end.dayOfMonth} ${short(end)}${yearIfNeeded(thisYear)}"
        else "${start.dayOfMonth} ${short(start)} – ${end.dayOfMonth} ${short(end)}${yearIfNeeded(thisYear)}"
        Kind.MONTH -> "${start.month.getDisplayName(TextStyle.FULL_STANDALONE, ES)} de ${start.year}"
        Kind.YEAR -> "${start.year}"
    }

    /** «Esta semana», «La semana pasada», «Este mes», «Este año»…; an older one, its dates. */
    fun title(today: LocalDate): String {
        val now = current(kind, today)
        return when {
            this == now -> when (kind) { Kind.WEEK -> "Esta semana"; Kind.MONTH -> "Este mes"; Kind.YEAR -> "Este año" }
            this == now.previous() -> when (kind) { Kind.WEEK -> "La semana pasada"; Kind.MONTH -> "El mes pasado"; Kind.YEAR -> "El año pasado" }
            else -> range(today.year).replaceFirstChar { it.uppercase() }
        }
    }

    /** «esta semana», «este mes», «en 2025»…: for sentences («… has escuchado … esta semana»). */
    fun inSentence(today: LocalDate): String {
        val now = current(kind, today)
        return when {
            this == now -> when (kind) { Kind.WEEK -> "esta semana"; Kind.MONTH -> "este mes"; Kind.YEAR -> "este año" }
            this == now.previous() -> when (kind) { Kind.WEEK -> "la semana pasada"; Kind.MONTH -> "el mes pasado"; Kind.YEAR -> "el año pasado" }
            else -> when (kind) {
                Kind.WEEK -> "la semana del ${range(today.year)}"
                Kind.MONTH -> "en ${range(today.year)}"
                Kind.YEAR -> "en ${start.year}"
            }
        }
    }

    private fun short(d: LocalDate) = SHORT_MONTHS[d.monthValue - 1]

    /** A week of another year carries it («29 dic – 4 ene 2026»). */
    private fun yearIfNeeded(thisYear: Int) = if (end.year != thisYear) " ${end.year}" else ""

    companion object {
        private val ES = Locale("es", "ES")
        private val SHORT_MONTHS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

        fun current(kind: Kind, today: LocalDate): StatsPeriod = of(kind, today)

        /** The period of [kind] that has [day]. */
        fun of(kind: Kind, day: LocalDate): StatsPeriod = when (kind) {
            Kind.WEEK -> {
                val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                StatsPeriod(kind, monday, monday.plusDays(6))
            }
            Kind.MONTH -> StatsPeriod(kind, day.withDayOfMonth(1), day.withDayOfMonth(day.lengthOfMonth()))
            Kind.YEAR -> StatsPeriod(kind, day.withDayOfYear(1), day.withDayOfYear(day.lengthOfYear()))
        }
    }
}
