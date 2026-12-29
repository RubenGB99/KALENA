package com.rubengb.kalena.data.repository

import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

/**
 * «Reproducción automática» chosen for its user (3.19.20, Rubén 29-dic: «similar a Spotify o Apple
 * Music»). Jellyfin's Instant Mix goes by genre and chance; this goes on from what has just been heard
 * (the last songs, not only the last one) with what goes with it: songs that share a playlist of the
 * user's, the same genre, the same time, artists they listen to. Out: what was heard a little while ago
 * and what they usually skip. Never two of one artist together. Pure, for the tests.
 */
internal object KeepGoing {
    class Candidate(
        val id: String,
        val title: String,
        val artists: List<String>,
        val genre: String?,
        val year: Int?,
        val plays: Int,
        val favorite: Boolean = false,
    )

    class Taste(
        /** Songs in the user's playlists: each one's ids. */
        val playlists: Collection<Set<String>> = emptyList(),
        /** Jellyfin's own Instant Mix, best first. */
        val alike: List<String> = emptyList(),
        /** When each song was last heard (epoch ms), of the lately heard ones. */
        val heard: Map<String, Long> = emptyMap(),
        /** Times each song was skipped ([com.rubengb.kalena.data.recap.SkipLog]). */
        val skips: Map<String, Int> = emptyMap(),
    )

    /**
     * [count] songs of [library] to go on with after [last] (what was heard, the latest at the end).
     * [not]: already in the queue or brought lately.
     */
    fun pick(library: List<Candidate>, last: List<String>, not: Set<String>, taste: Taste, nowMs: Long, count: Int, rnd: Random): List<String> {
        val byId = library.associateBy { it.id }
        val seeds = last.takeLast(SEEDS).mapNotNull { byId[it] }
        if (seeds.isEmpty()) return emptyList()
        // The latest weighs most.
        val weights = seeds.indices.associate { seeds[it].id to (it + 1.0) / seeds.size }
        val total = weights.values.sum()
        val genres = HashMap<String, Double>()
        val artists = HashMap<String, Double>()
        seeds.forEach { s ->
            val w = weights.getValue(s.id) / total
            s.genre?.let { genres.merge(it.lowercase(), w, Double::plus) }
            s.artists.forEach { artists.merge(it, w, Double::plus) }
        }
        // Playlists where the songs heard are: a small one says more than one with everything in it.
        val together = HashMap<String, Double>()
        taste.playlists.forEach { p ->
            val w = seeds.sumOf { if (it.id in p) weights.getValue(it.id) / total else 0.0 }
            if (w > 0 && p.size > 1) p.forEach { together.merge(it, w / ln(2.0 + p.size), Double::plus) }
        }
        val alike = taste.alike.withIndex().associate { it.value to 1.0 - it.index / (taste.alike.size + 1.0) }
        val artistPlays = HashMap<String, Int>()
        library.forEach { c -> if (c.plays > 0) c.artists.forEach { artistPlays.merge(it, c.plays, Int::plus) } }
        val mostArtist = ln(1.0 + (artistPlays.values.maxOrNull() ?: 0)).coerceAtLeast(1.0)
        val mostPlays = ln(1.0 + (library.maxOfOrNull { it.plays } ?: 0)).coerceAtLeast(1.0)
        val year = seeds.last().year ?: seeds.firstNotNullOfOrNull { it.year }
        val titles = seeds.mapTo(HashSet()) { sameSong(it) }

        fun score(c: Candidate): Double? {
            if (c.id in not || c.id in weights || sameSong(c) in titles) return null
            val since = taste.heard[c.id]?.let { nowMs - it }
            if (since != null && since < JUST_HEARD_MS) return null
            val skips = taste.skips[c.id] ?: 0
            if (skips >= DISLIKED) return null
            val genre = c.genre?.let { genres[it.lowercase()] } ?: 0.0
            val artist = c.artists.maxOfOrNull { artists[it] ?: 0.0 } ?: 0.0
            val with = ((together[c.id] ?: 0.0) * SMALL_PLAYLIST).coerceAtMost(1.0)
            val mix = alike[c.id] ?: 0.0
            // Something has to join it to what was sounding: being heard a lot is not enough.
            val near = 2.0 * genre + 1.0 * artist + 3.2 * with + 0.8 * mix
            if (near <= 0.0) return null
            val time = if (year != null && c.year != null) (1.0 - abs(year - c.year) / 20.0).coerceAtLeast(0.0) else 0.3
            val liked = 0.5 * ln(1.0 + c.plays) / mostPlays + 0.5 * ln(1.0 + (c.artists.maxOfOrNull { artistPlays[it] ?: 0 } ?: 0)) / mostArtist
            var s = near + 0.5 * time + 0.8 * liked + (if (c.favorite) 0.3 else 0.0)
            if (since != null && since < LATELY_MS) s -= 0.8 * (1.0 - since.toDouble() / LATELY_MS)
            s -= 0.4 * skips
            // Not the same every time.
            return s + rnd.nextDouble() * 0.8
        }

        val ranked = library.mapNotNull { c -> score(c)?.let { c to it } }.sortedByDescending { it.second }.map { it.first }
        return spread(ranked, seeds.last().artists.firstOrNull(), count)
    }

    /** The best ones with no artist twice in a row, nor more than [PER_ARTIST] times, nor a song twice in two albums. */
    private fun spread(ranked: List<Candidate>, lastArtist: String?, count: Int): List<String> {
        val out = ArrayList<Candidate>()
        val times = HashMap<String, Int>()
        val titles = HashSet<String>()
        val pool = LinkedHashSet(ranked.take(count * 12))
        var before = lastArtist
        while (out.size < count) {
            fun fits(c: Candidate, strict: Boolean): Boolean {
                val a = c.artists.firstOrNull() ?: return sameSong(c) !in titles
                return sameSong(c) !in titles && (!strict || (a != before && (times[a] ?: 0) < PER_ARTIST))
            }
            // A library of one artist goes on with that artist.
            val next = pool.firstOrNull { fits(it, true) } ?: pool.firstOrNull { fits(it, false) } ?: break
            pool -= next
            out += next
            titles += sameSong(next)
            before = next.artists.firstOrNull()
            before?.let { times.merge(it, 1, Int::plus) }
        }
        return out.map { it.id }
    }

    /** The same song in a single, an album and a compilation. */
    private fun sameSong(c: Candidate) = c.title.lowercase().substringBefore(" (").substringBefore(" - ").trim() + "|" + c.artists.firstOrNull().orEmpty()

    private const val SEEDS = 5
    private const val PER_ARTIST = 3
    /** One of some twenty songs says all it can say; one of five hundred, half. */
    private val SMALL_PLAYLIST = ln(22.0)
    private const val DISLIKED = 3
    private const val JUST_HEARD_MS = 6 * 3_600_000L
    private const val LATELY_MS = 3 * 86_400_000L
}
