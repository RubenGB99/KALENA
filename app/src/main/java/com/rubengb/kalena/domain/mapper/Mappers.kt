package com.rubengb.kalena.domain.mapper

import com.rubengb.kalena.core.ticksToMs
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.UserDto
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Genre
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.ReleaseKind
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.domain.model.UserProfile

private fun BaseItemDto.primaryArtwork(): ArtworkRef? =
    imageTags?.get("Primary")?.let { ArtworkRef(id, it) }

fun BaseItemDto.toSong(): Song {
    val own = primaryArtwork()
    val albumArt = if (albumId != null && albumPrimaryImageTag != null) ArtworkRef(albumId, albumPrimaryImageTag) else null
    val artistRefs = artistItems?.mapNotNull { pair -> pair.name?.let { ArtistRef(pair.id, it) } }
        ?.takeIf { it.isNotEmpty() }
        ?: artists?.map { ArtistRef(null, it) }
        ?: albumArtists?.mapNotNull { pair -> pair.name?.let { ArtistRef(pair.id, it) } }
        ?: emptyList()
    return Song(
        id = id,
        title = name ?: "Sin título",
        artists = artistRefs,
        albumArtist = albumArtist,
        album = album,
        albumId = albumId,
        durationMs = runTimeTicks?.ticksToMs() ?: 0L,
        trackNumber = indexNumber,
        discNumber = parentIndexNumber,
        year = productionYear,
        // Album artwork first: it is shared by all tracks, so it is cached once.
        artwork = albumArt ?: own,
        isFavorite = userData?.isFavorite ?: false,
        playCount = userData?.playCount ?: 0,
        container = container ?: mediaSources?.firstOrNull()?.container,
        trackGainDb = normalizationGain,
        albumGainDb = albumNormalizationGain,
        hasLyrics = hasLyrics,
        genres = genres.orEmpty(),
        playlistItemId = playlistItemId,
    )
}

fun BaseItemDto.toAlbum(): Album = Album(
    id = id,
    title = name ?: "Sin título",
    artists = (albumArtists ?: artistItems).orEmpty().mapNotNull { p -> p.name?.let { ArtistRef(p.id, it) } }
        .ifEmpty { listOfNotNull(albumArtist?.let { ArtistRef(null, it) }) },
    year = productionYear,
    genres = genres.orEmpty(),
    songCount = childCount ?: songCount,
    durationMs = (cumulativeRunTimeTicks ?: runTimeTicks)?.ticksToMs(),
    artwork = primaryArtwork(),
    isFavorite = userData?.isFavorite ?: false,
    dateAdded = dateCreated,
    overview = overview,
)

fun BaseItemDto.toArtist(): Artist = Artist(
    id = id,
    name = name ?: "Artista desconocido",
    artwork = primaryArtwork(),
    backdrop = backdropImageTags?.firstOrNull()?.let { ArtworkRef(id, it, "Backdrop") },
    overview = overview,
    isFavorite = userData?.isFavorite ?: false,
    genres = genres.orEmpty(),
    albumCount = albumCount,
    songCount = songCount,
)

fun BaseItemDto.toGenre(): Genre = Genre(
    id = id,
    name = name ?: "Género",
    artwork = primaryArtwork(),
    songCount = songCount,
    albumCount = albumCount,
)

fun BaseItemDto.toPlaylist(localCovers: Map<String, String> = emptyMap()): Playlist = Playlist(
    id = id,
    name = name ?: "Playlist",
    songCount = childCount,
    durationMs = (cumulativeRunTimeTicks ?: runTimeTicks)?.ticksToMs(),
    artwork = primaryArtwork(),
    localCoverPath = localCovers[id],
    canDelete = canDelete ?: false,
)

fun UserDto.toProfile(): UserProfile = UserProfile(
    id = id,
    name = name ?: "",
    imageTag = primaryImageTag,
    isAdministrator = policy?.isAdministrator ?: false,
    lastLogin = lastLoginDate,
    canManageLyrics = policy?.isAdministrator == true || policy?.enableLyricManagement == true,
)

/**
 * Jellyfin has no "release type" field, so singles/EPs are *inferred*: explicit naming first
 * ("… - Single", "(EP)"), then track count / duration. The UI labels this section generically
 * ("Singles y EPs") so an occasional misclassification is harmless.
 */
fun Album.releaseKind(): ReleaseKind {
    val t = title.lowercase()
    if (t.endsWith(" - single") || t.endsWith("(single)") || t.endsWith("[single]")) return ReleaseKind.SINGLE
    if (t.endsWith(" - ep") || t.endsWith(" ep") || t.endsWith("(ep)") || t.endsWith("[ep]")) return ReleaseKind.EP
    val count = songCount ?: return ReleaseKind.ALBUM
    val minutes = (durationMs ?: 0L) / 60_000L
    return when {
        count <= 3 && minutes < 20 -> ReleaseKind.SINGLE
        count <= 6 && minutes < 30 -> ReleaseKind.EP
        else -> ReleaseKind.ALBUM
    }
}
