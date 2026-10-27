package com.rubengb.kalena.player

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song

/**
 * Media browsing tree for Android Auto (and other media browsers). Android Auto renders its own
 * driver-safe UI from these items; the phone UI is never reused there.
 *
 * Ids: folders are `root`, `recent`, `favorites`, `playlists`, `albums`, `artists`,
 * `playlist:<id>`, `album:<id>`, `artist:<id>`. Playable songs inside a folder use
 * `ctx|<folder>|<songId>` so that tapping a song queues the whole folder from that song.
 */
class BrowseTree(
    private val library: LibraryRepository,
    /** «Favoritos» on (off: no favourites folder in the car). */
    private val favorites: () -> Boolean = { true },
    /** The radio stations added in Ajustes → Radio (none: no «Radio» folder in the car). */
    private val stations: () -> List<com.rubengb.kalena.data.radio.RadioStation> = { emptyList() },
) {

    fun root(): MediaItem = folder(ROOT, "Kalena", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    suspend fun children(parentId: String): List<MediaItem> = when {
        parentId == ROOT -> listOfNotNull(
            folder(RECENT, "Escuchado recientemente", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            folder(RADIO, "Radio", MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS).takeIf { stations().isNotEmpty() },
            folder(FAVORITES, "Canciones favoritas", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED).takeIf { favorites() },
            folder(PLAYLISTS, "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS),
            folder(ALBUMS, "Álbumes recientes", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
            folder(ARTISTS, "Artistas", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
        )
        parentId == RECENT -> songsIn(RECENT, recentSongs())
        parentId == RADIO -> songsIn(RADIO, stations().map(com.rubengb.kalena.data.radio.Radio::song))
        parentId == FAVORITES -> songsIn(FAVORITES, library.favoriteSongs(shuffle = false).take(200))
        parentId == PLAYLISTS -> library.playlists().map {
            folder("$PLAYLIST_PREFIX${it.id}", it.name, MediaMetadata.MEDIA_TYPE_PLAYLIST, it.artwork, subtitle = it.songCount?.let { n -> com.rubengb.kalena.core.pluralEs(n, "canción", "canciones") })
        }
        parentId == ALBUMS -> recentAlbums().map { (id, title, subtitle, art) ->
            folder("$ALBUM_PREFIX$id", title, MediaMetadata.MEDIA_TYPE_ALBUM, art, subtitle)
        }
        parentId == ARTISTS -> artists()
        parentId.startsWith(PLAYLIST_PREFIX) -> songsIn(parentId, library.playlistSongs(parentId.removePrefix(PLAYLIST_PREFIX)))
        parentId.startsWith(ALBUM_PREFIX) -> songsIn(parentId, library.albumSongs(parentId.removePrefix(ALBUM_PREFIX)))
        parentId.startsWith(ARTIST_PREFIX) -> artistAlbums(parentId.removePrefix(ARTIST_PREFIX))
        else -> emptyList()
    }

    suspend fun search(query: String): List<MediaItem> {
        val results = library.search(query)
        return songsIn("search", results.songs) +
            results.albums.map { folder("$ALBUM_PREFIX${it.id}", it.title, MediaMetadata.MEDIA_TYPE_ALBUM, it.artwork, it.artistLine) } +
            results.artists.map { folder("$ARTIST_PREFIX${it.id}", it.name, MediaMetadata.MEDIA_TYPE_ARTIST, it.artwork) }
    }

    /**
     * Expands a `ctx|folder|songId` item into the full folder queue, starting at that song.
     * Returns null for plain ids.
     */
    suspend fun expand(mediaId: String): Pair<List<MediaItem>, Int>? {
        if (!mediaId.startsWith("ctx|")) return null
        val parts = mediaId.split('|')
        if (parts.size != 3) return null
        val folderId = parts[1]
        val songId = parts[2]
        val (songs, context) = when {
            folderId == RADIO -> stations().map(com.rubengb.kalena.data.radio.Radio::song) to PlaybackContext(ContextType.QUEUE, title = "Radio")
            folderId == RECENT -> recentSongs() to PlaybackContext(ContextType.QUEUE, title = "Escuchado recientemente")
            folderId == FAVORITES -> library.favoriteSongs(false) to PlaybackContext(ContextType.FAVORITES, title = "Favoritos")
            folderId.startsWith(PLAYLIST_PREFIX) -> {
                val id = folderId.removePrefix(PLAYLIST_PREFIX)
                library.playlistSongs(id) to PlaybackContext(ContextType.PLAYLIST, id)
            }
            folderId.startsWith(ALBUM_PREFIX) -> {
                val id = folderId.removePrefix(ALBUM_PREFIX)
                library.albumSongs(id) to PlaybackContext(ContextType.ALBUM, id)
            }
            else -> library.songsByIds(listOf(songId)) to PlaybackContext(ContextType.SEARCH)
        }
        if (songs.isEmpty()) return null
        val start = songs.indexOfFirst { it.id == songId }.coerceAtLeast(0)
        return songs.map { MediaItems.fromSong(it, context) } to start
    }

    private suspend fun recentSongs(): List<Song> = library.librarySongsRecent()

    private suspend fun recentAlbums(): List<AlbumEntry> = library.recentAlbumsForBrowse().map {
        AlbumEntry(it.id, it.title, it.artistLine, it.artwork)
    }

    private suspend fun artists(): List<MediaItem> = library.albumArtistsForBrowse().map {
        folder("$ARTIST_PREFIX${it.id}", it.name, MediaMetadata.MEDIA_TYPE_ARTIST, it.artwork)
    }

    private suspend fun artistAlbums(artistId: String): List<MediaItem> = library.artistAlbumsForBrowse(artistId).map {
        folder("$ALBUM_PREFIX${it.id}", it.title, MediaMetadata.MEDIA_TYPE_ALBUM, it.artwork, it.year?.toString())
    }

    private fun songsIn(folderId: String, songs: List<Song>): List<MediaItem> = songs.map { song ->
        val base = MediaItems.fromSong(song)
        base.buildUpon().setMediaId("ctx|$folderId|${song.id}").build()
    }

    private data class AlbumEntry(val id: String, val title: String, val subtitle: String, val artwork: ArtworkRef?)

    private fun folder(id: String, title: String, type: Int, artwork: ArtworkRef? = null, subtitle: String? = null): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(type)
                    .setArtworkUri(artwork?.let { ArtworkProvider.uriFor(it) })
                    .build()
            )
            .build()

    companion object {
        const val ROOT = "root"
        const val RECENT = "recent"
        const val RADIO = "radio"
        const val FAVORITES = "favorites"
        const val PLAYLISTS = "playlists"
        const val ALBUMS = "albums"
        const val ARTISTS = "artists"
        const val PLAYLIST_PREFIX = "playlist:"
        const val ALBUM_PREFIX = "album:"
        const val ARTIST_PREFIX = "artist:"
    }
}
