package com.rubengb.kalena.ui.home

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.rubengb.kalena.data.repository.Mood
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.domain.model.Album
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.random.Random

/**
 * Inicio in Inmersivo changes its sections each time Kalena is opened (Rubén, 27-oct: «que cada vez
 * que entres cambien las secciones del Inicio para que no sean tan repetitivas»). A session lasts
 * from opening Kalena until it has been away for [AWAY_MS]: within it the order and the picks (the
 * artist, the album, the moods) stay put, so going to another tab and back, or a refresh, never
 * shuffles the screen under the finger.
 */
object HomeSession {
    /** Away from Kalena this long (in the background or closed), the next return is a new session. */
    const val AWAY_MS = 30 * 60_000L

    private val _seed = MutableStateFlow(Random.nextLong())
    val seed: StateFlow<Long> = _seed.asStateFlow()

    private var stoppedAt = 0L
    private var installed = false

    /** Follows the whole app's visibility (called once, from the Application). */
    fun install() {
        if (installed) return
        installed = true
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                stoppedAt = android.os.SystemClock.elapsedRealtime()
            }

            override fun onStart(owner: LifecycleOwner) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (startsNewSession(stoppedAt, now)) _seed.value = Random.nextLong()
            }
        })
    }

    /** True when coming back at [now] after leaving at [stoppedAt] (0: never left) starts a new session. */
    internal fun startsNewSession(stoppedAt: Long, now: Long): Boolean = stoppedAt > 0L && now - stoppedAt >= AWAY_MS
}

/**
 * The order of Inicio's sections for a session: «Accesos rápidos» first (the eight pills, as Apple
 * Music's grid at the top) and «Tus mezclas» right under them (Rubén, 28-oct), when they are on;
 * the rest shuffled with the session's [seed]. Only
 * the sections in [enabled] (Ajustes → Inicio), in a stable way: the same seed, the same order.
 */
fun homeOrder(enabled: Collection<HomeSection>, seed: Long): List<HomeSection> {
    val pinned = PINNED.filter { it in enabled }
    // «Según tu estado de ánimo» is gone from Inmersivo's Inicio (Rubén, 28-oct: «apenas lo uso»).
    val rest = HomeSection.entries.filter { it in enabled && it !in pinned && it !in HIDDEN }.shuffled(Random(seed))
    return pinned + rest
}

private val PINNED = listOf(HomeSection.QUICK_ACCESS, HomeSection.SMART_MIXES)

/** Sections Inmersivo's Inicio no longer shows (Galaxy keeps its own Inicio). */
private val HIDDEN = setOf(HomeSection.MOODS)

/** The part of the day «Para esta hora» speaks of, with the moods that fit it best. */
enum class DayPeriod(val title: String, val moods: List<Mood>) {
    MORNING("Para esta mañana", listOf(Mood.ENERGY, Mood.FOCUS, Mood.PARTY)),
    AFTERNOON("Para esta tarde", listOf(Mood.CHILL, Mood.NOSTALGIA, Mood.FOCUS)),
    EVENING("Para esta tarde-noche", listOf(Mood.PARTY, Mood.ROMANTIC, Mood.NOSTALGIA)),
    NIGHT("Para esta noche", listOf(Mood.NIGHT, Mood.ROMANTIC, Mood.CHILL)),
    LATE("Para esta madrugada", listOf(Mood.NIGHT, Mood.MELANCHOLY, Mood.CHILL)),
}

/** Morning 6–14, afternoon 14–19, evening 19–22, night 22–2, small hours 2–6. */
fun dayPeriod(hour: Int): DayPeriod = when (hour) {
    in 6..13 -> DayPeriod.MORNING
    in 14..18 -> DayPeriod.AFTERNOON
    in 19..21 -> DayPeriod.EVENING
    in 2..5 -> DayPeriod.LATE
    else -> DayPeriod.NIGHT
}

/** An album of «Un día como hoy» and how many years ago it came out. */
data class OnThisDay(val album: Album, val years: Int, val sameDay: Boolean)

/**
 * The albums that came out, in other years, within [window] days of [today] (also across New
 * Year): those of the very day first, then the closest, and the older the earlier among equals.
 * Albums without a full release date stay out (a year alone says nothing about the day).
 */
fun onThisDay(albums: List<Album>, today: LocalDate, window: Int = 3, limit: Int = 16): List<OnThisDay> =
    albums.asSequence()
        .mapNotNull { album ->
            val released = album.releaseDate?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
            if (released.year >= today.year) return@mapNotNull null
            val distance = dayDistance(released, today)
            if (distance > window) null else Triple(album, released, distance)
        }
        .distinctBy { it.first.id }
        .sortedWith(compareBy({ it.third }, { it.second.year }))
        .take(limit)
        .map { (album, released, distance) -> OnThisDay(album, today.year - released.year, distance == 0) }
        .toList()

/** Days between [released]'s day of the year and [today]'s, either way and across New Year. */
internal fun dayDistance(released: LocalDate, today: LocalDate): Int {
    // The release's day moved to this year (29 February: the 28th in years without it).
    val moved = runCatching { released.withYear(today.year) }.getOrElse { LocalDate.of(today.year, 2, 28) }
    val d = abs(ChronoUnit.DAYS.between(moved, today)).toInt()
    return minOf(d, today.lengthOfYear() - d)
}

/** A pick from [items] for the session's [seed] and a [salt] (each section its own), or null. */
fun <T> pickFor(items: List<T>, seed: Long, salt: Int): T? =
    if (items.isEmpty()) null else items[Random(seed xor (salt.toLong() * 0x9E3779B97F4A7C15uL.toLong())).nextInt(items.size)]
