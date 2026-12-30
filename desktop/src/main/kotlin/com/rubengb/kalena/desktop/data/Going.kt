package com.rubengb.kalena.desktop.data

import com.rubengb.kalena.data.repository.KeepGoing
import com.rubengb.kalena.data.search.SearchIndex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant

/** Songs skipped on this computer (the phone's SkipLog, the same rules): fewer of them go on by themselves. */
class Skips(private val file: File) {
    private val kind = MapSerializer(String.serializer(), Int.serializer())
    private val all: LinkedHashMap<String, Int> by lazy { LinkedHashMap(runCatching { Json.decodeFromString(kind, file.readText()) }.getOrDefault(emptyMap())) }

    @Synchronized fun counts(): Map<String, Int> = LinkedHashMap(all)

    /** The song [id] stopped at [at] of [length], having begun at [from]. */
    @Synchronized fun stopped(id: String, from: Long, at: Long, length: Long) {
        val change = when {
            length > 0 && at >= length * 9 / 10 -> -1
            at - from >= 2_000 && at <= minOf(30_000L, if (length > 0) length / 2 else Long.MAX_VALUE) -> 1
            else -> return
        }
        val now = ((all[id] ?: 0) + change).coerceIn(0, 5)
        if (now == (all[id] ?: 0)) return
        all.remove(id)
        if (now > 0) all[id] = now
        while (all.size > 3_000) all.remove(all.keys.first())
        // (Apart: it is pressing «siguiente» that brings here.)
        val text = Json.encodeToString(kind, all)
        Store.apart { file.parentFile?.mkdirs(); file.writeText(text) }
    }
}

/** «Reproducción automática» as on the phone since 3.19.20 ([KeepGoing]): by what sounded, the playlists and what is heard most. */
class Going(private val jellyfin: Jellyfin, private val skips: Skips) {
    private var playlists: List<Set<String>> = emptyList()
    private var playlistsAt = 0L
    private val heardHere = HashMap<String, Long>()

    @Synchronized fun heard(id: String) { heardHere[id] = System.currentTimeMillis() }
    @Synchronized private fun heardNow() = HashMap(heardHere)
    @Synchronized fun forget() { playlists = emptyList(); playlistsAt = 0; heardHere.clear() }

    suspend fun warm() { lists() }

    private suspend fun lists(): List<Set<String>> {
        if (System.currentTimeMillis() - playlistsAt < 3_600_000) return playlists
        val read = runCatching { jellyfin.playlists().take(60).map { p -> jellyfin.playlistSongs(p.id).mapTo(HashSet()) { it.id } } }
            .getOrElse { if (it is CancellationException) throw it; return playlists }
        playlists = read
        playlistsAt = System.currentTimeMillis()
        return read
    }

    /** What goes on after [last] (the latest at the end), of [library]; Jellyfin's own mix while the library is not read. */
    suspend fun after(last: List<Song>, library: List<Song>?, not: Set<String>, count: Int = 25): List<Song> {
        val seed = last.lastOrNull() ?: return emptyList()
        val mix = runCatching { jellyfin.instantMix(seed.id) }.getOrElse { if (it is CancellationException) throw it; emptyList() }
        if (library.isNullOrEmpty()) return mix
        // Not read yet and slow to come: without them, rather than a silence.
        val lists = kotlinx.coroutines.withTimeoutOrNull(1_500) { lists() } ?: playlists
        return withContext(Dispatchers.Default) {
            val heard = HashMap<String, Long>()
            library.forEach { s -> s.lastPlayed?.let { t -> runCatching { Instant.parse(t).toEpochMilli() }.getOrNull()?.let { heard[s.id] = it } } }
            heardNow().forEach { (id, t) -> heard.merge(id, t, ::maxOf) }
            val pool = library.map { s -> KeepGoing.Candidate(s.id, s.title, s.artistIds.ifEmpty { s.artists }, s.genre, s.year, s.plays, s.favorite) }
            val byId = library.associateBy { it.id }
            KeepGoing.pick(pool, last.map { it.id }, not, KeepGoing.Taste(lists, mix.map { it.id }, heard, skips.counts()), System.currentTimeMillis(), count, kotlin.random.Random.Default)
                .mapNotNull(byId::get)
        }.ifEmpty { mix }
    }
}

/**
 * Buscar that forgives mistakes, as on the phone since 3.19.20 ([SearchIndex]): the names of the
 * library, kept in memory, joined to what Jellyfin finds; the likeliest first.
 */
class Names(private val songs: List<Song>, artistsRead: List<Artist>) {
    private val songById = songs.associateBy { it.id }
    private val albums = LinkedHashMap<String, Album>()
    private val artists = LinkedHashMap<String, Artist>()
    private val songIndex: SearchIndex
    private val albumIndex: SearchIndex
    private val artistIndex: SearchIndex

    init {
        val artistPlays = HashMap<String, Int>()
        val albumPlays = HashMap<String, Int>()
        val pictures = artistsRead.associateBy { it.id }
        songs.forEach { s ->
            s.artistIds.forEachIndexed { i, id -> artists.getOrPut(id) { pictures[id] ?: Artist(id, s.artists[i], null) }; artistPlays.merge(id, s.plays, Int::plus) }
            if (s.albumId != null && s.album != null) {
                albums.getOrPut(s.albumId) { Album(s.albumId, s.album, s.artists.firstOrNull().orEmpty(), s.artistIds.firstOrNull(), s.year, null, null, s.art, false) }
                albumPlays.merge(s.albumId, s.plays, Int::plus)
            }
        }
        artistsRead.forEach { artists.putIfAbsent(it.id, it) }
        songIndex = SearchIndex(songs.map { SearchIndex.Item(it.id, it.title, it.artistLine + " " + it.album.orEmpty(), it.plays) })
        albumIndex = SearchIndex(albums.values.map { SearchIndex.Item(it.id, it.title, it.artist, albumPlays[it.id] ?: 0) })
        artistIndex = SearchIndex(artists.values.map { SearchIndex.Item(it.id, it.name, "", artistPlays[it.id] ?: 0) })
    }

    /** [term] in the library with [server], what Jellyfin found (it may have songs come in a moment ago), and the [lists]. */
    fun find(term: String, server: SearchResults, lists: List<Playlist>): SearchResults {
        val t = term.trim()
        val s = ranked(t, songIndex.search(t, LIMIT), server.songs.map { SearchIndex.Item(it.id, it.title, it.artistLine) })
        val al = ranked(t, albumIndex.search(t, LIMIT), server.albums.map { SearchIndex.Item(it.id, it.title, it.artist) })
        val ar = ranked(t, artistIndex.search(t, LIMIT), server.artists.map { SearchIndex.Item(it.id, it.name) })
        val all = (server.playlists + lists).distinctBy { it.id }
        val pl = ranked(t, SearchIndex(all.map { SearchIndex.Item(it.id, it.name) }).search(t, 10), server.playlists.map { SearchIndex.Item(it.id, it.name) })
        val sv = server.songs.associateBy { it.id }; val av = server.albums.associateBy { it.id }; val rv = server.artists.associateBy { it.id }; val lv = all.associateBy { it.id }
        return SearchResults(
            s.mapNotNull { songById[it.id] ?: sv[it.id] }.take(LIMIT), al.mapNotNull { av[it.id] ?: albums[it.id] }.take(LIMIT),
            // Twice in Jellyfin with the same name: once, the one with a photo.
            ar.mapNotNull { h -> (rv[h.id] ?: artists[h.id])?.let { if (it.art == null) artists[h.id] ?: it else it } }.groupBy { it.name.trim().lowercase() }.values.map { same -> same.firstOrNull { it.art != null } ?: same.first() }.take(LIMIT),
            pl.mapNotNull { lv[it.id] },
            best = listOfNotNull(ar.firstOrNull()?.let { it to "a" }, al.firstOrNull()?.let { it to "d" }, s.firstOrNull()?.let { it to "s" }, pl.firstOrNull()?.let { it to "p" })
                .minWithOrNull(compareBy<Pair<SearchIndex.Hit, String>> { it.first.guessed }.thenByDescending { it.first.score })?.let { it.second + it.first.id },
        )
    }

    /** (The phone's: what only Jellyfin found has what was written in it, so it goes before any guess.) */
    private fun ranked(term: String, hits: List<SearchIndex.Hit>, server: List<SearchIndex.Item>): List<SearchIndex.Hit> {
        val known = hits.filter { !it.guessed }.mapTo(HashSet()) { it.id }
        val only = server.filter { it.id !in known }
        val scored = SearchIndex(only).search(term, only.size).associateBy { it.id }
        val theirs = only.map { SearchIndex.Hit(it.id, scored[it.id]?.score ?: SearchIndex.WHOLE_PART, guessed = false) }
        val ids = only.mapTo(HashSet()) { it.id }
        val all = hits.filter { it.id !in ids } + theirs
        return (if (all.count { !it.guessed } >= SearchIndex.ENOUGH) all.filter { !it.guessed } else all)
            .sortedWith(compareBy<SearchIndex.Hit> { it.guessed }.thenByDescending { it.score })
    }

    private companion object { const val LIMIT = 40 }
}
