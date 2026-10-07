package com.rubengb.kalena.data.recap

import com.rubengb.kalena.domain.model.ArtworkRef
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import kotlin.math.roundToInt

/** Everything Kalena Recap shows for one year, worked out from the listening history. */
data class RecapStats(
    val year: Int,
    val plays: Int,
    val minutes: Long,
    val firstDay: LocalDate?,
    val songs: Int,
    val artists: Int,
    val albums: Int,
    val genres: Int,
    val topSongs: List<Entry>,
    val topArtists: List<Entry>,
    val topAlbums: List<Entry>,
    val topGenres: List<Entry>,
    /** Minutes per month (January first). */
    val minutesByMonth: List<Long>,
    /** Most heard artist of each month that had listening. */
    val artistByMonth: Map<Month, Entry>,
    val busiestDay: Pair<LocalDate, Long>?,
    val favouriteWeekday: DayOfWeek?,
    /** Longest run of consecutive days listening to the same artist. */
    val longestStreak: Streak?,
    /**
     * «Sound age», 1–100: how old someone would be whose favourite music is as old as what was
     * heard (today's music ≈ 20–40, the 70s–80s ≈ 60–80). Null without release years.
     */
    val soundAge: Int?,
    /** The year's most played songs (ids, up to 50, the n.º 1 first): the year's playlist. */
    val yearSongs: List<String> = emptyList(),
    /** Most played song (id) of each top artist and of the streak's artist: their music in the stories. */
    val songOfArtist: Map<String, String> = emptyMap(),
) {
    /** A ranked song / artist / album / genre: how many listens and minutes. */
    data class Entry(
        val key: String,
        val name: String,
        val detail: String? = null,
        val plays: Int,
        val minutes: Long,
        val art: ArtworkRef? = null,
        val id: String? = null,
    )

    data class Streak(val artist: String, val days: Int, val from: LocalDate)

    val isEmpty: Boolean get() = plays == 0

    companion object {
        /** A listen counts for rankings when at least this long or half the song was heard. */
        const val COUNTED_MS = 30_000L

        /** Age at which the music of the moment usually becomes «your» music. */
        const val FORMATIVE_AGE = 22

        const val YEAR_PLAYLIST_SIZE = 50

        fun compute(year: Int, all: List<ListeningLog.Play>, zone: ZoneId = ZoneId.systemDefault()): RecapStats {
            fun dateOf(p: ListeningLog.Play): LocalDate = Instant.ofEpochMilli(p.t).atZone(zone).toLocalDate()
            // Each listen once (the same listen can come from a device's file and the account).
            val plays = all.distinctBy { it.t to it.id }.filter { dateOf(it).year == year }.sortedBy { it.t }
            val counted = plays.filter { it.ms >= COUNTED_MS || (it.dur > 0 && it.ms * 2 >= it.dur) }
            val min = { ms: Long -> ms / 60_000 }

            fun rank(group: (ListeningLog.Play) -> List<String>, name: (String, List<ListeningLog.Play>) -> Entry): List<Entry> =
                counted.flatMap { p -> group(p).map { it to p } }
                    .groupBy({ it.first }, { it.second })
                    .map { (k, ps) -> name(k, ps) }
                    .sortedWith(compareByDescending<Entry> { it.plays }.thenByDescending { it.minutes })

            val topSongs = rank({ listOf(it.id) }) { k, ps ->
                val p = ps.last()
                Entry(k, p.title, p.artists.joinToString(", "), ps.size, min(ps.sumOf { it.ms }), p.art, p.id)
            }
            val topArtists = rank({ it.artists }) { k, ps ->
                Entry(k, k, null, ps.size, min(ps.sumOf { it.ms }), null, ps.firstNotNullOfOrNull { p -> p.artistId.takeIf { p.artists.firstOrNull() == k } })
            }.sortedByDescending { it.minutes }
            val topAlbums = rank({ listOfNotNull(it.albumId ?: it.album) }) { k, ps ->
                val p = ps.last()
                Entry(k, p.album ?: k, p.artists.firstOrNull(), ps.size, min(ps.sumOf { it.ms }), p.art, p.albumId)
            }.sortedByDescending { it.minutes }
            val topGenres = rank({ it.genres }) { k, ps -> Entry(k, k, null, ps.size, min(ps.sumOf { it.ms })) }

            val byMonth = plays.groupBy { dateOf(it).month }
            val minutesByMonth = Month.values().map { m -> min(byMonth[m].orEmpty().sumOf { it.ms }) }
            val artistByMonth = byMonth.mapNotNull { (m, ps) ->
                ps.flatMap { p -> p.artists.map { it to p } }.groupBy({ it.first }, { it.second })
                    .maxByOrNull { (_, l) -> l.sumOf { it.ms } }
                    ?.let { (a, l) -> m to Entry(a, a, null, l.size, min(l.sumOf { it.ms })) }
            }.toMap()

            val byDay = plays.groupBy(::dateOf)
            val busiest = byDay.maxByOrNull { (_, l) -> l.sumOf { it.ms } }?.let { (d, l) -> d to min(l.sumOf { it.ms }) }
            val weekday = plays.groupBy { dateOf(it).dayOfWeek }.maxByOrNull { (_, l) -> l.sumOf { it.ms } }?.key

            // Longest streak of consecutive days with the same artist.
            var streak: Streak? = null
            counted.flatMap { p -> p.artists.map { it to dateOf(p) } }.groupBy({ it.first }, { it.second }).forEach { (artist, days) ->
                val sorted = days.toSortedSet().toList()
                var start = 0
                for (i in sorted.indices) {
                    if (i > 0 && sorted[i] != sorted[i - 1].plusDays(1)) start = i
                    val len = i - start + 1
                    if (len > (streak?.days ?: 1)) streak = Streak(artist, len, sorted[start])
                }
            }

            // Release year of what was heard, weighted by time listened; the age is how long ago
            // that was plus the age at which music usually marks someone.
            val dated = counted.filter { (it.year ?: 0) in 1900..year }
            val soundAge = dated.sumOf { it.ms }.takeIf { it > 0 }?.let { total ->
                val meanYear = dated.sumOf { it.year!!.toDouble() * it.ms } / total
                (year - meanYear + FORMATIVE_AGE).roundToInt().coerceIn(1, 100)
            }

            return RecapStats(
                year = year,
                plays = plays.size,
                minutes = min(plays.sumOf { it.ms }),
                firstDay = plays.firstOrNull()?.let(::dateOf),
                songs = counted.map { it.id }.distinct().size,
                artists = counted.flatMap { it.artists }.distinct().size,
                albums = counted.mapNotNull { it.albumId ?: it.album }.distinct().size,
                genres = counted.flatMap { it.genres }.distinct().size,
                topSongs = topSongs.take(5),
                topArtists = topArtists.take(5),
                topAlbums = topAlbums.take(5),
                topGenres = topGenres.take(5),
                minutesByMonth = minutesByMonth,
                artistByMonth = artistByMonth,
                busiestDay = busiest,
                favouriteWeekday = weekday,
                longestStreak = streak,
                soundAge = soundAge,
                yearSongs = topSongs.mapNotNull { it.id }.take(YEAR_PLAYLIST_SIZE),
                songOfArtist = (topArtists.take(5).map { it.key } + listOfNotNull(streak?.artist)).distinct().mapNotNull { artist ->
                    counted.filter { artist in it.artists }.groupBy { it.id }.maxByOrNull { (_, l) -> l.size }?.let { artist to it.key }
                }.toMap(),
            )
        }
    }
}
