package com.rubengb.kalena.domain.mapper

import com.rubengb.kalena.core.ticksToMs
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.UserDto
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.domain.model.ArtworkRef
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
        playlistItemId = playlistItemId,
    )
}

fun BaseItemDto.toAlbum(): Album = Album(
    id = id,
    title = name ?: "Sin título",
    artists = (albumArtists ?: artistItems).orEmpty().mapNotNull { p -> p.name?.let { ArtistRef(p.id, it) } }
        .ifEmpty { listOfNotNull(albumArtist?.let { ArtistRef(null, it) }) },
    year = productionYear,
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
    albumCount = albumCount,
    songCount = songCount,
)

fun BaseItemDto.toPlaylist(localCovers: Map<String, String> = emptyMap()): Playlist = Playlist(
    id = id,
    name = name ?: "Playlist",
    songCount = childCount,
    durationMs = (cumulativeRunTimeTicks ?: runTimeTicks)?.ticksToMs(),
    artwork = primaryArtwork(),
    localCoverPath = localCovers[id],
    canDelete = canDelete ?: false,
    dateCreated = dateCreated,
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
 *
 * The count is of the songs in the library, so an album kept only in part looks short. With its
 * songs known ([tracks]: name and track number), it is an album when:
 * - any track number is above 6;
 * - it is not named after one of its songs (singles are);
 * - the song it is named after is not the first track (a single opens with its song, an album
 *   like «Thriller» has it further in).
 * A track number above the songs kept also counts as songs (tracks 1 and 5 = at least 5).
 */
fun Album.releaseKind(tracks: List<Pair<String, Int?>>? = null): ReleaseKind {
    val t = title.lowercase()
    if (t.endsWith(" - single") || t.endsWith("(single)") || t.endsWith("[single]")) return ReleaseKind.SINGLE
    if (t.endsWith(" - ep") || t.endsWith(" ep") || t.endsWith("(ep)") || t.endsWith("[ep]")) return ReleaseKind.EP
    var count = songCount ?: return ReleaseKind.ALBUM
    if (tracks != null) {
        val highest = tracks.mapNotNull { it.second }.maxOrNull() ?: 0
        if (highest > 6) return ReleaseKind.ALBUM
        val name = releaseName(title)
        val titleSong = tracks.filter { releaseName(it.first) == name }.minByOrNull { it.second ?: 1 }
            ?: return ReleaseKind.ALBUM
        if ((titleSong.second ?: 1) > 1) return ReleaseKind.ALBUM
        count = maxOf(count, highest)
    }
    val minutes = (durationMs ?: 0L) / 60_000L
    return when {
        count <= 3 && minutes < 20 -> ReleaseKind.SINGLE
        count <= 6 && minutes < 30 -> ReleaseKind.EP
        else -> ReleaseKind.ALBUM
    }
}

/** A title without its extras («(feat. …)», «[Remix]», « - Radio Edit»), to compare names. */
private fun releaseName(title: String): String =
    title.lowercase()
        .replace(Regex("""\([^)]*\)|\[[^\]]*]"""), " ")
        .substringBefore(" - ")
        .filter { it.isLetterOrDigit() }
