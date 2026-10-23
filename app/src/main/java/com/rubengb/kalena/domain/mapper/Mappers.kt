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

/**
 * The tag of the album's «Miniatura», its still cover. Only the album's own: without one, Jellyfin
 * hands down the artist's instead, which is not a cover.
 */
private fun BaseItemDto.albumThumb(): String? =
    parentThumbImageTag?.takeIf { albumId != null && sameId(parentThumbItemId, albumId) }

private fun sameId(a: String?, b: String): Boolean = a != null && a.replace("-", "").equals(b.replace("-", ""), ignoreCase = true)

fun BaseItemDto.toSong(): Song {
    val own = primaryArtwork()
    val albumArt = if (albumId != null && albumPrimaryImageTag != null) ArtworkRef(albumId, albumPrimaryImageTag, stillTag = albumThumb()) else null
    val artistRefs = songArtists(
        artistItems?.mapNotNull { pair -> pair.name?.let { ArtistRef(pair.id, it) } }.orEmpty(),
        artists.orEmpty(),
    ).ifEmpty { albumArtists?.mapNotNull { pair -> pair.name?.let { ArtistRef(pair.id, it) } }.orEmpty() }
    val mainArtists = albumArtists.orEmpty().mapNotNull { pair -> pair.name?.let { ArtistRef(pair.id, it) } }
    return Song(
        id = id,
        title = name ?: "Sin título",
        artists = withMainArtist(artistRefs, mainArtists),
        albumArtist = albumArtist,
        album = album,
        albumId = albumId,
        durationMs = runTimeTicks?.ticksToMs() ?: 0L,
        trackNumber = indexNumber,
        discNumber = parentIndexNumber,
        year = productionYear,
        // Album artwork first: it is shared by all tracks, so it is cached once. A cover put in
        // Kalena for this song alone (2.35.0) goes before it.
        artwork = own?.takeIf { id in com.rubengb.kalena.data.edit.CustomSongCovers.ids } ?: albumArt ?: own,
        isFavorite = userData?.isFavorite ?: false,
        playCount = userData?.playCount ?: 0,
        container = container ?: mediaSources?.firstOrNull()?.container,
        trackGainDb = normalizationGain,
        albumGainDb = albumNormalizationGain,
        hasLyrics = hasLyrics,
        playlistItemId = playlistItemId,
    )
}

/**
 * The song's artists in their order ([names], Jellyfin's «Artists»), each with its page ([items],
 * «ArtistItems») when it has one. An artist Jellyfin has no page for yet keeps its name (Rubén,
 * 15-oct: right after «Separar colaboraciones», until the library scan made Judeline's page, songs
 * showed only KAROL G).
 */
internal fun songArtists(items: List<ArtistRef>, names: List<String>): List<ArtistRef> {
    if (names.isEmpty()) return items
    val named = names.map { n -> items.firstOrNull { it.name.equals(n, ignoreCase = true) } ?: ArtistRef(null, n) }
    return named + items.filter { item -> named.none { it.name.equals(item.name, ignoreCase = true) } }
}

/**
 * The song's artists with the album's main artist first when the file left it out (Rubén, 2.17.5:
 * «Havana (feat. Young Thug)» showed only «Young Thug», the song being Camila Cabello's). Only
 * when none of the album's artists is among the song's and the album is not a compilation
 * («Varios artistas»). Jellyfin is not changed.
 */
internal fun withMainArtist(artists: List<ArtistRef>, albumArtists: List<ArtistRef>): List<ArtistRef> {
    val main = albumArtists.filterNot { isVarious(it.name) }
    if (main.isEmpty() || artists.isEmpty()) return artists
    val present = artists.any { a -> main.any { m -> sameArtist(a, m) } }
    return if (present) artists else main + artists
}

/** The same artist, or [a] names [b] among others («Camila Cabello & Young Thug» has Camila Cabello). */
private fun sameArtist(a: ArtistRef, b: ArtistRef): Boolean =
    (a.id != null && a.id == b.id) || a.name.trim().equals(b.name.trim(), ignoreCase = true) ||
        Regex("""(^|\W)""" + Regex.escape(b.name.trim()) + """(\W|$)""", RegexOption.IGNORE_CASE).containsMatchIn(a.name)

private val VARIOUS = Regex("""^\s*(various( artists)?|varios( artistas)?|va|artistes divers|vários artistas|verschiedene interpreten)\s*$""", RegexOption.IGNORE_CASE)

private fun isVarious(name: String): Boolean = VARIOUS.matches(name)

fun BaseItemDto.toAlbum(): Album = Album(
    id = id,
    title = name ?: "Sin título",
    artists = (albumArtists ?: artistItems).orEmpty().mapNotNull { p -> p.name?.let { ArtistRef(p.id, it) } }
        .ifEmpty { listOfNotNull(albumArtist?.let { ArtistRef(null, it) }) },
    year = productionYear,
    songCount = childCount ?: songCount,
    durationMs = (cumulativeRunTimeTicks ?: runTimeTicks)?.ticksToMs(),
    artwork = primaryArtwork()?.copy(stillTag = imageTags?.get(ArtworkRef.THUMB)),
    isFavorite = userData?.isFavorite ?: false,
    dateAdded = dateCreated,
    overview = overview,
    releaseDate = premiereDate,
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
    logo = imageTags?.get("Logo")?.let { ArtworkRef(id, it, "Logo") },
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
 * Jellyfin has no "release type" field and only knows the songs kept in the library, so a count
 * of songs cannot tell an album kept in part from a single. Rubén's rule (10-oct): every release
 * is an album unless its title says otherwise («… - Single», «(EP)»).
 */
fun Album.releaseKind(): ReleaseKind {
    val t = title.lowercase()
    if (t.endsWith(" - single") || t.endsWith("(single)") || t.endsWith("[single]")) return ReleaseKind.SINGLE
    if (t.endsWith(" - ep") || t.endsWith(" ep") || t.endsWith("(ep)") || t.endsWith("[ep]")) return ReleaseKind.EP
    return ReleaseKind.ALBUM
}
