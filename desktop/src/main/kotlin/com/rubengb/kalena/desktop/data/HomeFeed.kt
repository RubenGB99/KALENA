package com.rubengb.kalena.desktop.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.random.Random

/** The sections of Inicio, the phone's, in its order and with its names (Rubén, 31-dic: «faltan secciones que sí están en móvil y tablet»). */
enum class HomeSection(val title: String, val text: String? = null) {
    QUICK("Accesos rápidos", "Lo último que has escuchado"),
    MADE("Hecho para ti", "Mezclas personalizadas de tu biblioteca"),
    NEW("Novedades para ti", "Últimas incorporaciones de tus artistas"),
    ESSENTIALS("Esenciales de tus artistas", "Los éxitos de tus artistas más escuchados"),
    RADIOS("Radios para ti", "Emisoras basadas en tu música"),
    WEEK("Tu semana", "Lo más escuchado en los últimos 7 días"),
    FORGOTTEN("Favoritos olvidados", "Canciones que hace tiempo que no escuchas"),
    THIS_DAY("Un día como hoy", "Lo que escuchabas este día otro año"),
    PLAYLISTS("Tus playlists"),
    STATIONS("Tus emisoras"),
}

/** «Un día como hoy»: an album and the year it was heard. */
data class ThisDay(val album: Album, val year: Int)

/** What each section is made of, by the phone's rules (its `ForYou`): only what has really been heard on this Jellyfin. */
object ForYou {
    /** An artist by how much they have been heard. */
    data class Ranked(val id: String, val name: String, val plays: Int, val genre: String?)

    private val notAnArtist = setOf("various artists", "varios artistas", "varios", "va", "unknown artist", "artista desconocido")

    fun artists(heard: List<Song>): List<Ranked> {
        val plays = LinkedHashMap<String, Int>(); val names = HashMap<String, String>(); val genres = HashMap<String, MutableMap<String, Int>>()
        for (s in heard) for ((i, id) in s.artistIds.withIndex()) {
            val name = s.artists.getOrNull(i)?.trim().orEmpty()
            if (name.isEmpty() || name.lowercase() in notAnArtist) continue
            val n = s.plays.coerceAtLeast(1)
            plays[id] = (plays[id] ?: 0) + n
            names.putIfAbsent(id, name)
            s.genre?.let { g -> genres.getOrPut(id) { HashMap() }.merge(g, n, Int::plus) }
        }
        return plays.entries.sortedByDescending { it.value }.map { (id, p) -> Ranked(id, names[id]!!, p, genres[id]?.maxByOrNull { it.value }?.key) }
    }

    /** Up to [max] groups of up to four artists of one style, each led by one of the most heard; the first two always, the rest by chance. */
    fun groups(ranked: List<Ranked>, rnd: Random, max: Int = 6): List<List<Ranked>> {
        val pool = ranked.take(40); val used = HashSet<String>(); val all = ArrayList<List<Ranked>>()
        for (lead in pool) {
            if (!used.add(lead.id)) continue
            all += listOf(lead) + (if (lead.genre == null) emptyList() else pool.filter { it.id !in used && it.genre == lead.genre }.take(3).onEach { used += it.id })
            if (all.size == max + 3) break
        }
        if (all.size <= max) return all
        val keep = (all.take(2) + all.drop(2).shuffled(rnd).take(max - 2)).toSet()
        return all.filter { it in keep }
    }

    fun groupText(group: List<Ranked>): String {
        val rest = group.drop(1).map { it.name }
        return if (rest.isEmpty()) "${group.first().name} y similares" else if (rest.size == 1) "Con ${rest[0]}" else "Con ${rest.dropLast(1).joinToString(", ")} y ${rest.last()}"
    }

    /** The newest albums of the artists listened to; with fewer than three, the rest of the newest after them. */
    fun news(added: List<Album>, ranked: List<Ranked>, limit: Int = 24): List<Album> {
        val ids = ranked.take(60).map { it.id }.toSet(); val names = ranked.take(60).map { it.name.lowercase() }.toSet()
        val theirs = added.filter { a -> a.artistId in ids || a.artist.split(",").any { it.trim().lowercase() in names } }
        return (if (theirs.size >= 3) theirs else theirs + added.filter { it !in theirs }).take(limit)
    }

    /** Heard three times or more and not for 45 days, the most heard first; which of them, by chance. */
    fun forgotten(heard: List<Song>, now: Instant, rnd: Random, limit: Int = 12): List<Song> {
        val before = now.minusSeconds(45L * 86_400)
        return heard.filter { s -> s.plays >= 3 && s.lastPlayed?.let(::instant)?.isBefore(before) == true }.sortedByDescending { it.plays }
            .distinctBy { it.title.lowercase() to it.artistLine.lowercase() }.take(limit * 3).shuffled(rnd).take(limit).sortedByDescending { it.plays }
    }

    /** Never heard, of the user's style: most of all by artists new to them; three of one artist at most. */
    fun discover(unheard: List<Song>, ranked: List<Ranked>, rnd: Random, limit: Int = 50): List<Song> {
        val weight = HashMap<String, Int>(); ranked.forEach { r -> r.genre?.let { weight.merge(it, r.plays, Int::plus) } }
        val top = weight.values.maxOrNull()?.toDouble() ?: 1.0; val known = ranked.map { it.id }.toSet(); val of = HashMap<String, Int>()
        return unheard.map { s -> s to (weight[s.genre] ?: 0) / top * (if (s.artistIds.none { it in known }) 1.0 else 0.7) + rnd.nextDouble() * 0.25 }
            .sortedByDescending { it.second }.map { it.first }.filter { s -> of.merge(s.artistIds.firstOrNull() ?: s.artistLine, 1, Int::plus)!! <= 3 }.take(limit)
    }

    /** One of the decades with three albums or more. */
    fun decade(albums: List<Album>, rnd: Random): Pair<Int, List<Album>>? =
        albums.filter { (it.year ?: 0) >= 1900 }.groupBy { it.year!! / 10 * 10 }.filterValues { it.size >= 3 }.toSortedMap().entries.toList().shuffled(rnd).firstOrNull()?.let { it.key to it.value }

    fun decadeName(start: Int) = if (start in 1920..1990) "los ${start % 100}" else "los $start"

    /** What was heard most in the last seven days: the listens of the phones ([plays]) and, once each, what else Jellyfin says was heard. */
    fun week(plays: List<Listens.Play>, heard: List<Song>, now: Instant, limit: Int = 10): List<String> {
        val from = now.minusSeconds(7L * 86_400)
        val count = HashMap<String, Int>(); val last = HashMap<String, Long>()
        plays.filter { it.t in from.toEpochMilli()..now.toEpochMilli() }.forEach { p -> count.merge(p.id, 1, Int::plus); last.merge(p.id, p.t, ::maxOf) }
        heard.forEach { s -> val t = s.lastPlayed?.let(::instant) ?: return@forEach; if (t.isAfter(from)) { count.putIfAbsent(s.id, 1); last.merge(s.id, t.toEpochMilli(), ::maxOf) } }
        return count.keys.sortedWith(compareByDescending<String> { count[it] }.thenByDescending { last[it] }).take(limit)
    }

    /** The album heard longest on [today]'s day and month of an earlier year, the latest: its id and the year. */
    fun thisDay(plays: List<Listens.Play>, today: LocalDate, zone: ZoneId): Pair<String, Int>? {
        fun day(p: Listens.Play) = Instant.ofEpochMilli(p.t).atZone(zone).toLocalDate()
        val same = plays.filter { p -> p.albumId != null && day(p).let { it.year < today.year && it.monthValue == today.monthValue && it.dayOfMonth == today.dayOfMonth } }
        val year = same.maxOfOrNull { day(it).year } ?: return null
        return same.filter { day(it).year == year }.groupBy { it.albumId!! }.maxByOrNull { e -> e.value.sumOf { it.ms } }?.let { it.key to year }
    }

    internal fun instant(s: String): Instant? = runCatching { Instant.parse(s) }.getOrNull()
}

/** The listens the phones and the tablet keep in the user's own Jellyfin account (the phone's ListeningLogSync): only read here. */
class Listens(private val jellyfin: Jellyfin) {
    @Serializable
    data class Play(val t: Long, val id: String, val albumId: String? = null, val ms: Long = 0)

    private val json = Json { ignoreUnknownKeys = true }
    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private suspend fun custom(id: String) = jellyfin.displayPreferences(id, "kalena")["CustomPrefs"] as? JsonObject

    /** What was heard in [months], on every device; empty if it cannot be read soon. */
    suspend fun of(months: List<YearMonth>): List<Play> = try {
        withTimeoutOrNull(6_000) {
            val index = custom("kalena-listen-index")
            val since = index?.text("resetAt")?.toLongOrNull() ?: 0L
            val devices = index?.text("devices").orEmpty().split(',').filter { it.isNotBlank() }
            coroutineScope { devices.flatMap { d -> months.map { m -> async { month(d, m) } } }.awaitAll() }.flatten().filter { it.t >= since }
        }.orEmpty()
    } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }

    private suspend fun month(device: String, m: YearMonth): List<Play> = try {
        val c = custom("kalena-listen-$device-$m")
        val n = c?.text("parts")?.toIntOrNull() ?: 0
        if (n == 0) emptyList() else json.decodeFromString(ListSerializer(Play.serializer()), (0 until n).joinToString("") { c!!.text("part.$it").orEmpty() })
    } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }

    companion object {
        /** The listens began to be kept in 2025. */
        const val FIRST_YEAR = 2025
    }
}
