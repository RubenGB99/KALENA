package com.rubengb.kalena.domain.model

import kotlinx.serialization.Serializable

/**
 * Reference to an image stored in Jellyfin (item id + cache tag). [stillTag] is the tag of the
 * album's «Miniatura» (Thumb) picture: its still cover when the «Primaria» is the animated one
 * (Rubén, 15-oct), shown everywhere the cover stands still.
 */
@Serializable
data class ArtworkRef(val itemId: String, val tag: String?, val type: String = "Primary", val stillTag: String? = null) {
    /**
     * The picture to show standing still: the album's «Miniatura» when its cover is an animated
     * one (it stands for it), else the cover itself. Jorge's note of 20-oct, point 1: many albums
     * have a «Miniatura» Jellyfin downloaded on its own; a new cover put in Jellyfin never showed,
     * since the old «Miniatura» was shown in its place everywhere (lists, widget, watch…).
     */
    fun still(): ArtworkRef =
        if (stillTag != null && type == "Primary" && AnimatedPrimaries.isAnimated(this)) ArtworkRef(itemId, stillTag, THUMB) else this

    companion object {
        /** Jellyfin's «Miniatura» picture type. */
        const val THUMB = "Thumb"
    }
}

/**
 * Which covers are animated, as far as Kalena already knows (filled by
 * [com.rubengb.kalena.data.artwork.AnimatedCovers] when it starts): only theirs stand still as
 * their «Miniatura».
 */
object AnimatedPrimaries {
    @Volatile
    var isAnimated: (ArtworkRef) -> Boolean = { false }
}

@Serializable
data class ArtistRef(val id: String?, val name: String)

@Serializable
data class Song(
    val id: String,
    val title: String,
    val artists: List<ArtistRef>,
    val albumArtist: String?,
    val album: String?,
    val albumId: String?,
    val durationMs: Long,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    val artwork: ArtworkRef?,
    val isFavorite: Boolean,
    val playCount: Int,
    val container: String?,
    /** ReplayGain-style track gain in dB, as reported by Jellyfin (null when unknown). */
    val trackGainDb: Float?,
    /** Album gain in dB (Jellyfin 12+). */
    val albumGainDb: Float?,
    val hasLyrics: Boolean?,
    /** Entry id inside a playlist (needed to remove/move the entry). */
    val playlistItemId: String? = null,
) {
    val artistLine: String
        get() = artists.joinToString(", ") { it.name }.ifBlank { albumArtist.orEmpty() }

    val primaryArtist: ArtistRef? get() = artists.firstOrNull { it.id != null } ?: artists.firstOrNull()
}

data class Album(
    val id: String,
    val title: String,
    val artists: List<ArtistRef>,
    val year: Int?,
    val songCount: Int?,
    val durationMs: Long?,
    val artwork: ArtworkRef?,
    val isFavorite: Boolean,
    val dateAdded: String?,
    val overview: String? = null,
    /** The day it came out, as Jellyfin has it («2011-01-21T00:00:00Z»), when it knows it. */
    val releaseDate: String? = null,
) {
    val artistLine: String get() = artists.joinToString(", ") { it.name }
}

data class Artist(
    val id: String,
    val name: String,
    val artwork: ArtworkRef?,
    val backdrop: ArtworkRef?,
    val overview: String?,
    val isFavorite: Boolean,
    val albumCount: Int? = null,
    val songCount: Int? = null,
    /** The artist's logo in Jellyfin (a name drawn in its own lettering, transparent background). */
    val logo: ArtworkRef? = null,
)

data class Playlist(
    val id: String,
    val name: String,
    val songCount: Int?,
    val durationMs: Long?,
    val artwork: ArtworkRef?,
    val localCoverPath: String? = null,
    val canDelete: Boolean = false,
    /** When it was created in Jellyfin (ISO 8601), for «Fecha de creación». */
    val dateCreated: String? = null,
)

data class UserProfile(
    val id: String,
    val name: String,
    val imageTag: String?,
    val isAdministrator: Boolean,
    val lastLogin: String?,
    /** May edit lyrics in Jellyfin (administrators always can). */
    val canManageLyrics: Boolean = isAdministrator,
)

data class LibraryCounts(val songs: Int, val albums: Int, val artists: Int)

/** How a release is presented on an artist page. */
enum class ReleaseKind { ALBUM, EP, SINGLE }

/** Where playback was started from; drives contextual behaviour (smart normalization, mixes). */
@Serializable
data class PlaybackContext(val type: ContextType, val id: String? = null, val title: String? = null) {
    /** Songs Kalena added by itself when the queue ran out («Reproducción automática»). */
    val isAutoplay: Boolean get() = type == ContextType.MIX && id == AUTOPLAY_ID

    companion object {
        const val AUTOPLAY_ID = "autoplay"
        val Autoplay = PlaybackContext(ContextType.MIX, AUTOPLAY_ID, "Reproducción automática")
    }
}

@Serializable
enum class ContextType { ALBUM, ARTIST, PLAYLIST, SONG, LIBRARY, FAVORITES, SEARCH, MIX, QUEUE }
