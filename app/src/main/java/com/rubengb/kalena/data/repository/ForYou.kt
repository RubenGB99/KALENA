package com.rubengb.kalena.data.repository

import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Song
import kotlin.random.Random

/**
 * Inicio «como una app de streaming, pero con la música de tu servidor» (Rubén, 22-dic: «secciones
 * más tipo de app de música de streaming pero adaptado a una de música de servidor… con contenido
 * que tenga sentido, que se actualice cada vez que entras»). Everything here is worked out from
 * what the user has really heard on their own Jellyfin: nothing is invented and nothing comes from
 * outside. Pure functions, so the tests can check them without a server.
 */
internal object ForYou {

    /** A song heard (or not yet) with what Jellyfin knows of it besides the [Song]. */
    data class Heard(val song: Song, val genres: List<String>, val lastPlayedMs: Long?)

    /** An artist of the user's, by how much they have been heard. */
    data class Ranked(val id: String, val name: String, val plays: Int, val genre: String?)

    /** «Various Artists» and the like are not anyone's favourite artist. */
    private val notAnArtist = setOf("various artists", "varios artistas", "varios", "va", "unknown artist", "artista desconocido")

    /** The user's artists, most heard first: the plays of their songs, and the genre they mostly have. */
    fun artists(heard: List<Heard>): List<Ranked> {
        val plays = LinkedHashMap<String, Int>()
        val names = HashMap<String, String>()
        val genres = HashMap<String, MutableMap<String, Int>>()
        for (h in heard) {
            val n = h.song.playCount.coerceAtLeast(1)
            for (a in h.song.artists) {
                val id = a.id ?: continue
                if (a.name.isBlank() || a.name.trim().lowercase() in notAnArtist) continue
                plays[id] = (plays[id] ?: 0) + n
                names.putIfAbsent(id, a.name)
                val g = genres.getOrPut(id) { HashMap() }
                h.genres.forEach { name -> g[name] = (g[name] ?: 0) + n }
            }
        }
        return plays.entries.sortedByDescending { it.value }.map { (id, p) ->
            Ranked(id, names[id] ?: "", p, genres[id]?.maxByOrNull { it.value }?.key)
        }
    }

    /**
     * «Tus mezclas» as Spotify's Daily Mix: the user's artists in groups of the same style (their
     * genre), each led by one of the most heard. Up to [max] groups of up to four artists; an
     * artist with no genre leads a group of their own. Which of the first groups show changes
     * with [rnd] (every time Inicio is opened), their order stays: the most heard first.
     */
    fun styleGroups(ranked: List<Ranked>, rnd: Random, max: Int = 6): List<List<Ranked>> {
        val pool = ranked.take(40)
        val used = HashSet<String>()
        val groups = mutableListOf<List<Ranked>>()
        for (lead in pool) {
            if (lead.id in used) continue
            val group = mutableListOf(lead)
            used += lead.id
            if (lead.genre != null) for (other in pool) {
                if (group.size == 4) break
                if (other.id !in used && other.genre == lead.genre) { group += other; used += other.id }
            }
            groups += group
            if (groups.size == max + 3) break
        }
        if (groups.size <= max) return groups
        // The first two always (the user's main styles); the rest of the places, by chance.
        val keep = (groups.take(2) + groups.drop(2).shuffled(rnd).take(max - 2)).toSet()
        return groups.filter { it in keep }
    }

    /**
     * «Novedades para ti» as Release Radar: what came into the server last, of the artists the
     * user listens to. Only theirs when there are at least three; otherwise topped up with the
     * rest of the newest, so the row is never one lonely card.
     */
    fun newForYou(added: List<Album>, ranked: List<Ranked>, limit: Int = 16): List<Album> {
        val ids = ranked.take(60).map { it.id }.toSet()
        val names = ranked.take(60).map { it.name.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val theirs = added.filter { a -> a.artists.any { (it.id != null && it.id in ids) || it.name.lowercase() in names } }
        if (theirs.size >= 3) return theirs.take(limit)
        return (theirs + added.filter { it !in theirs }).take(limit)
    }

    /**
     * «Favoritos olvidados» as YouTube Music's: songs heard a lot ([minPlays] or more) that have not
     * sounded for [daysAway] days, the most heard first; which of them show changes with [rnd].
     */
    fun forgotten(heard: List<Heard>, nowMs: Long, rnd: Random, daysAway: Int = 45, minPlays: Int = 3, limit: Int = 12): List<Song> {
        val before = nowMs - daysAway * 86_400_000L
        val candidates = heard.filter { it.song.playCount >= minPlays && it.lastPlayedMs != null && it.lastPlayedMs < before }
            .sortedByDescending { it.song.playCount }
            .distinctBy { it.song.title.lowercase() to it.song.artistLine.lowercase() }
            .take(limit * 3)
        return candidates.shuffled(rnd).take(limit).sortedByDescending { it.song.playCount }.map { it.song }
    }

    /**
     * «Descubre en tu biblioteca» as Discover Weekly: songs never heard, of the user's style. A
     * song of a genre they listen to counts most when its artist is new to them (that is the
     * discovery), a little less when it is an artist they already know; songs of other genres
     * only fill what is left. No more than three of one artist.
     */
    fun discover(unheard: List<Heard>, ranked: List<Ranked>, rnd: Random, limit: Int = 50): List<Song> {
        val genreWeight = HashMap<String, Int>()
        ranked.forEach { r -> r.genre?.let { genreWeight[it] = (genreWeight[it] ?: 0) + r.plays } }
        val top = genreWeight.values.maxOrNull()?.toDouble() ?: 1.0
        val known = ranked.map { it.id }.toSet()
        val scored = unheard.map { h ->
            val g = h.genres.maxOfOrNull { (genreWeight[it] ?: 0) / top } ?: 0.0
            val newArtist = h.song.artists.none { it.id in known }
            val score = g * (if (newArtist) 1.0 else 0.7) + rnd.nextDouble() * 0.25
            h to score
        }.sortedByDescending { it.second }
        val perArtist = HashMap<String, Int>()
        val out = mutableListOf<Song>()
        for ((h, _) in scored) {
            val who = h.song.artists.firstOrNull()?.let { it.id ?: it.name } ?: h.song.artistLine
            if ((perArtist[who] ?: 0) >= 3) continue
            perArtist[who] = (perArtist[who] ?: 0) + 1
            out += h.song
            if (out.size == limit) break
        }
        return out
    }

    /** «Viaje a los…»: one of the decades with three albums or more, always the same for the same [seed]. */
    fun decade(albums: List<Album>, seed: Long): DecadePick? = albums.filter { (it.year ?: 0) >= 1900 }
        .groupBy { it.year!! / 10 * 10 }
        .filterValues { it.size >= 3 }
        .toSortedMap().entries.toList().shuffled(Random(seed)).firstOrNull()
        ?.let { (start, theirs) -> DecadePick(start, theirs) }

    /** «Mezcla de A» and «Con B, C y D» for a group. */
    fun groupTitle(group: List<Ranked>): Pair<String, String> {
        val lead = group.first()
        val rest = group.drop(1).map { it.name }
        val subtitle = when {
            rest.isEmpty() -> lead.genre?.let { "$it · ${lead.name} y similares" } ?: "${lead.name} y similares"
            rest.size == 1 -> "Con ${rest[0]}"
            else -> "Con ${rest.dropLast(1).joinToString(", ")} y ${rest.last()}"
        }
        return "Mezcla de ${lead.name}" to subtitle
    }
}
