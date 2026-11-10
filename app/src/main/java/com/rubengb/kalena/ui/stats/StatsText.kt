package com.rubengb.kalena.ui.stats

import com.rubengb.kalena.data.recap.ListeningStats
import com.rubengb.kalena.data.recap.StatsPeriod
import java.time.LocalDate

/**
 * Every word of «Estadísticas de escucha», the same in both styles and all in Spanish (Rubén,
 * 10-nov: nothing in English but the names of songs, albums and artists). The sentences come in
 * three parts so the figure can be drawn in the accent colour: [Sentence.before], [Sentence.figure],
 * [Sentence.after].
 */
object StatsText {
    const val TITLE = "Estadísticas de escucha"
    const val MINUTES = "Minutos de escucha"
    const val TOP_ARTIST = "Artista top"
    const val TOP_SONG = "Canción top"
    const val TOP_ALBUM = "Álbum top"
    const val TOP_ARTISTS = "Artistas top"
    const val TOP_SONGS = "Canciones top"
    const val TOP_ALBUMS = "Álbumes top"
    const val NEW = "Nuevo"

    data class Sentence(val before: String, val figure: String, val after: String) {
        override fun toString() = "$before$figure$after"
    }

    /** «Semana», «Mes», «Año»: the choice at the top. */
    fun kindLabel(kind: StatsPeriod.Kind) = when (kind) {
        StatsPeriod.Kind.WEEK -> "Semana"
        StatsPeriod.Kind.MONTH -> "Mes"
        StatsPeriod.Kind.YEAR -> "Año"
    }

    /** «Semanas anteriores», «Meses anteriores», «Años anteriores». */
    fun earlierTitle(kind: StatsPeriod.Kind) = when (kind) {
        StatsPeriod.Kind.WEEK -> "Semanas anteriores"
        StatsPeriod.Kind.MONTH -> "Meses anteriores"
        StatsPeriod.Kind.YEAR -> "Años anteriores"
    }

    /** «1.234»: thousands with a point, as written in Spain. */
    fun number(n: Long): String = "%,d".format(n).replace(',', '.')
    fun number(n: Int): String = number(n.toLong())

    fun minutes(n: Long) = if (n == 1L) "1 minuto" else "${number(n)} minutos"
    fun plays(n: Int) = if (n == 1) "1 reproducción" else "${number(n)} reproducciones"
    fun songs(n: Int) = if (n == 1) "1 canción" else "${number(n)} canciones"
    fun artists(n: Int) = if (n == 1) "1 artista" else "${number(n)} artistas"
    fun albums(n: Int) = if (n == 1) "1 álbum" else "${number(n)} álbumes"

    /** «45 min», «3 h 20 min»: short, for the lists. */
    fun shortMinutes(n: Long): String = when {
        n < 60 -> "$n min"
        n % 60 == 0L -> "${number(n / 60)} h"
        else -> "${number(n / 60)} h ${n % 60} min"
    }

    /**
     * «Esta semana has escuchado», «La semana pasada escuchaste», «En marzo de 2026 escuchaste»:
     * the opening of the sentences, in the present perfect while the period is going on.
     */
    private fun opening(period: StatsPeriod, today: LocalDate): String {
        val time = period.inSentence(today).replaceFirstChar { it.uppercase() }
        return if (period.isCurrent(today)) "$time has escuchado " else "$time escuchaste "
    }

    fun minutesSentence(s: ListeningStats, today: LocalDate) = Sentence(opening(s.period, today), minutes(s.minutes), "")
    fun songsSentence(s: ListeningStats, today: LocalDate) = Sentence(opening(s.period, today), songs(s.songCount), "")
    fun artistsSentence(s: ListeningStats, today: LocalDate) = Sentence(opening(s.period, today) + "a ", artists(s.artistCount), "")
    fun albumsSentence(s: ListeningStats, today: LocalDate) = Sentence(opening(s.period, today), albums(s.albumCount), "")

    /** What a list says when the period had no listening. */
    fun emptyList(period: StatsPeriod, today: LocalDate): String =
        if (period.isCurrent(today)) "Aún no has escuchado nada ${period.inSentence(today)}. Pon algo de música y aparecerá aquí."
        else "No escuchaste nada ${period.inSentence(today)}."

    /** The cards' line when there is nothing yet (short: two lines of half a phone). */
    const val EMPTY_ARTIST = "Aún no hay escuchas"
    const val EMPTY_SONG = "Aún no hay escuchas"
    const val EMPTY_ALBUM = "Aún no hay escuchas"

    /** «Media de 25 minutos al día», «Media de 6 h al mes». */
    fun average(s: ListeningStats, today: LocalDate): String? {
        if (s.minutes == 0L) return null
        val (count, unit) = when (s.period.kind) {
            // A period going on counts the days (months) so far, not the ones still to come.
            StatsPeriod.Kind.WEEK, StatsPeriod.Kind.MONTH -> {
                val last = if (s.period.isCurrent(today)) today else s.period.end
                (java.time.temporal.ChronoUnit.DAYS.between(s.period.start, last) + 1) to "al día"
            }
            StatsPeriod.Kind.YEAR -> (if (s.period.isCurrent(today)) today.monthValue.toLong() else 12L) to "al mes"
        }
        return "Media de ${shortMinutes(s.minutes / count.coerceAtLeast(1))} $unit"
    }

    /** «El día que más: el jueves 13, 1 h 5 min», «El mes que más: marzo, 12 h». */
    fun busiest(s: ListeningStats): String? {
        val b = s.busiest ?: return null
        val i = s.parts.indexOf(b)
        return when (s.period.kind) {
            StatsPeriod.Kind.WEEK -> {
                val d = s.period.start.plusDays(i.toLong())
                "El día que más: el ${WEEKDAYS[i]} ${d.dayOfMonth}, ${shortMinutes(b.minutes)}"
            }
            StatsPeriod.Kind.MONTH -> {
                val d = s.period.start.plusDays(i.toLong())
                "El día que más: el ${WEEKDAYS[d.dayOfWeek.value - 1]} ${d.dayOfMonth}, ${shortMinutes(b.minutes)}"
            }
            StatsPeriod.Kind.YEAR -> "El mes que más: ${MONTHS[i]}, ${shortMinutes(b.minutes)}"
        }
    }

    /** A bar of the chart picked: «El martes 10: 7 min», «Octubre: 11 h 45 min». */
    fun part(s: ListeningStats, i: Int): String {
        val m = shortMinutes(s.parts[i].minutes)
        return when (s.period.kind) {
            StatsPeriod.Kind.YEAR -> "${MONTHS[i].replaceFirstChar { it.uppercase() }}: $m"
            else -> {
                val d = s.period.start.plusDays(i.toLong())
                "El ${WEEKDAYS[d.dayOfWeek.value - 1]} ${d.dayOfMonth}: $m"
            }
        }
    }

    /** What a bar opens: a month of the year, the week of a day of a month (a week's day: nothing). */
    fun partPeriod(s: ListeningStats, i: Int): StatsPeriod? = when (s.period.kind) {
        StatsPeriod.Kind.YEAR -> StatsPeriod.of(StatsPeriod.Kind.MONTH, s.period.start.withMonth(i + 1))
        StatsPeriod.Kind.MONTH -> StatsPeriod.of(StatsPeriod.Kind.WEEK, s.period.start.plusDays(i.toLong()))
        StatsPeriod.Kind.WEEK -> null
    }

    /** «Ver octubre», «Ver la semana del 2–8 nov», «Ver esta semana». */
    fun openPart(p: StatsPeriod, today: LocalDate): String = when (p.kind) {
        StatsPeriod.Kind.MONTH -> if (p.isCurrent(today)) "Ver este mes" else "Ver ${MONTHS[p.start.monthValue - 1]}"
        else -> when {
            p.isCurrent(today) -> "Ver esta semana"
            p == StatsPeriod.current(StatsPeriod.Kind.WEEK, today).previous() -> "Ver la semana pasada"
            else -> "Ver la semana del ${p.range(today.year)}"
        }
    }

    /** «sube 2 puestos», for TalkBack. */
    fun moveDescription(m: ListeningStats.Move?): String? = when (m) {
        null -> null
        is ListeningStats.Move.Up -> if (m.by == 1) "sube 1 puesto" else "sube ${m.by} puestos"
        is ListeningStats.Move.Down -> if (m.by == 1) "baja 1 puesto" else "baja ${m.by} puestos"
        ListeningStats.Move.Same -> "mismo puesto"
        ListeningStats.Move.New -> "nuevo"
    }

    /** An earlier period's line: «3 h 20 min · Ariana Grande». */
    fun summaryLine(s: ListeningStats.Summary): String =
        listOfNotNull(shortMinutes(s.minutes), s.topArtist?.name).joinToString(" · ")

    private val WEEKDAYS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
    private val MONTHS = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
}
