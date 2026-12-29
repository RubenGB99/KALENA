package com.rubengb.kalena.desktop.data

/** A picture of Jellyfin's: the item it belongs to and its tag (changes when the picture does). */
data class Art(val itemId: String, val tag: String)

data class Song(
    val id: String,
    val title: String,
    val artists: List<String>,
    val album: String?,
    val albumId: String?,
    val durationMs: Long,
    val track: Int?,
    val disc: Int?,
    val art: Art?,
    val favorite: Boolean,
    val year: Int?,
    /** Its place in a playlist (Jellyfin's PlaylistItemId), to move it there (Windows list 3, point 10). */
    val entryId: String? = null,
    /** When it came into the library (ISO date), where it was asked for. */
    val added: String? = null,
    /** Times played, as Jellyfin counts them. */
    val plays: Int = 0,
    /** When it was last heard (ISO date). */
    val lastPlayed: String? = null,
    /** The ids of [artists], in their order, when Jellyfin gives them all (empty: it does not). */
    val artistIds: List<String> = emptyList(),
    val genre: String? = null,
) {
    val artistLine: String get() = artists.joinToString(", ")
}

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String?,
    val year: Int?,
    val songCount: Int?,
    val durationMs: Long?,
    val art: Art?,
    val favorite: Boolean,
    /** What Jellyfin tells about it (its description), where it was asked for. */
    val overview: String? = null,
)

data class Artist(val id: String, val name: String, val art: Art?)

data class Playlist(val id: String, val name: String, val songCount: Int?, val art: Art?, val created: String? = null)

/** One line of lyrics; [startMs] null when they are not synced. */
data class LyricLine(val text: String, val startMs: Long?)

/** Where the music being played comes from («REPRODUCIENDO DESDE»). */
data class PlayContext(val kind: Kind, val title: String) {
    enum class Kind { ALBUM, PLAYLIST, ARTIST, LIBRARY, SEARCH }
}

/** How the library lists are ordered (the chips «Título», «Favoritos», «Año»). */
enum class LibrarySort { TITLE, FAVORITES, YEAR }

data class SearchResults(
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    /** The likeliest of all: «s», «a», «d» or «p» (song, artist, album, playlist) and its id. */
    val best: String? = null,
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}

/** The profile (Windows list 2, point 5): who is signed in, the server and how much music there is. */
data class Profile(
    val name: String,
    val picture: Art?,
    val serverName: String?,
    val serverVersion: String?,
    val songs: Int?,
    val albums: Int?,
    val artists: Int?,
)

/** A signed-in session: server, user and the token Jellyfin gave (kept encrypted, never shown). */
data class Session(val server: String, val userId: String, val userName: String, val token: String)

/** «3:42» from milliseconds. */
fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "${s / 3600}:${((s % 3600) / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    else "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** «25 min», «1 h 5 min». */
fun lengthText(ms: Long): String {
    val m = ((ms + 30_000) / 60_000).toInt()
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

/** «1 canción», «8 canciones». */
fun songsText(n: Int): String = if (n == 1) "1 canción" else "$n canciones"

/** What Jellyfin knows of a song's file, and the gains it measured. */
class SongFile(val file: com.rubengb.kalena.domain.model.FileAudioInfo?, val trackGain: Float?, val albumGain: Float?, val genres: List<String>)
