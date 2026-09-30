package com.rubengb.sonora.data.repository

import com.rubengb.sonora.data.jellyfin.ItemQuery
import com.rubengb.sonora.domain.model.Album
import com.rubengb.sonora.domain.model.Artist
import com.rubengb.sonora.domain.model.ArtworkRef
import com.rubengb.sonora.domain.model.FileAudioInfo
import com.rubengb.sonora.domain.model.Genre
import com.rubengb.sonora.domain.model.Playlist
import com.rubengb.sonora.domain.model.Song

enum class SongSort(val label: String, val sortBy: Array<String>, val descending: Boolean = false) {
    TITLE("Título", arrayOf(ItemQuery.SORT_NAME)),
    ARTIST("Artista", arrayOf(ItemQuery.ARTIST, ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX)),
    ALBUM("Álbum", arrayOf(ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX)),
    YEAR("Año", arrayOf(ItemQuery.PRODUCTION_YEAR, ItemQuery.ALBUM, ItemQuery.PARENT_INDEX, ItemQuery.INDEX), true),
    ADDED("Añadido recientemente", arrayOf(ItemQuery.DATE_CREATED, ItemQuery.SORT_NAME), true),
    DURATION("Duración", arrayOf(ItemQuery.RUNTIME, ItemQuery.SORT_NAME), true),
    PLAYS("Más escuchadas", arrayOf(ItemQuery.PLAY_COUNT, ItemQuery.SORT_NAME), true),
    RANDOM("Aleatorio", arrayOf(ItemQuery.RANDOM)),
}

enum class AlbumSort(val label: String, val sortBy: Array<String>, val descending: Boolean = false) {
    TITLE("Título", arrayOf(ItemQuery.SORT_NAME)),
    ARTIST("Artista", arrayOf(ItemQuery.ALBUM_ARTIST, ItemQuery.SORT_NAME)),
    YEAR("Año", arrayOf(ItemQuery.PRODUCTION_YEAR, ItemQuery.SORT_NAME), true),
    ADDED("Añadido recientemente", arrayOf(ItemQuery.DATE_CREATED, ItemQuery.SORT_NAME), true),
    PLAYS("Más escuchados", arrayOf(ItemQuery.PLAY_COUNT, ItemQuery.SORT_NAME), true),
    RANDOM("Aleatorio", arrayOf(ItemQuery.RANDOM)),
}

enum class ArtistSort(val label: String, val sortBy: Array<String>, val descending: Boolean = false) {
    NAME("Nombre", arrayOf(ItemQuery.SORT_NAME)),
    ADDED("Añadido recientemente", arrayOf(ItemQuery.DATE_CREATED, ItemQuery.SORT_NAME), true),
    RANDOM("Aleatorio", arrayOf(ItemQuery.RANDOM)),
}

data class LibraryFilter(
    val search: String = "",
    val favoritesOnly: Boolean = false,
    val genre: Genre? = null,
    val year: Int? = null,
) {
    val isActive: Boolean get() = favoritesOnly || genre != null || year != null
}

data class MixSeed(val itemId: String, val title: String, val subtitle: String, val artwork: ArtworkRef?)

data class HomeFeed(
    val recentSongs: List<Song> = emptyList(),
    val recentAlbums: List<Album> = emptyList(),
    val recentArtists: List<Artist> = emptyList(),
    val recentlyAdded: List<Album> = emptyList(),
    val favoriteSongs: List<Song> = emptyList(),
    val favoriteAlbums: List<Album> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val mostPlayed: List<Song> = emptyList(),
    val rediscover: List<Album> = emptyList(),
    val mixes: List<MixSeed> = emptyList(),
) {
    val isEmpty: Boolean
        get() = recentSongs.isEmpty() && recentlyAdded.isEmpty() && playlists.isEmpty() && rediscover.isEmpty() &&
            favoriteAlbums.isEmpty() && favoriteSongs.isEmpty()
}

/** Summary of the verified technical quality of an album's tracks. */
data class AlbumQuality(val label: String, val detail: String?)

data class AlbumDetail(
    val album: Album,
    val songs: List<Song>,
    val discCount: Int,
    val quality: AlbumQuality?,
    val moreFromArtist: List<Album>,
)

data class ArtistDetail(
    val artist: Artist,
    val topSongs: List<Song>,
    val albums: List<Album>,
    val singlesAndEps: List<Album>,
    val appearsOn: List<Album>,
    val similar: List<Artist>,
)

data class GenreDetail(val genre: Genre, val albums: List<Album>, val songs: List<Song>)

data class PlaylistDetail(val playlist: Playlist, val songs: List<Song>)

data class SongDetail(val song: Song, val file: FileAudioInfo?, val album: Album?, val sizeBytes: Long?)

data class SearchResults(
    val query: String,
    val songs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val genres: List<Genre> = emptyList(),
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty() && genres.isEmpty()
}
