package com.rubengb.kalena.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onSeeAll: (() -> Unit)? = null,
) {
    // Style Material (prototype): 16 dp margins, the heading alone (no line under it).
    val material = Sonora.visual.material
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (material) Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp) else Modifier.padding(horizontal = 20.dp, vertical = 8.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            // Galaxy's Inicio in One UI (3.17.5, Jorge 27-dic): bold titles without the line under them, as Samsung's apps.
            val oneUi = com.rubengb.kalena.ui.home.LocalGalaxyHomeLook.current == com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI
            // Over the aurora (Galaxy): a soft shadow, so a light patch never swallows the title (Jorge, 31-dic).
            Text(title, style = if (oneUi) MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 21.sp, shadow = if (Sonora.colors.isDark) AuroraTextShadow else null) else MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary)
            if (subtitle != null && !material) {
                Text(subtitle, style = if (oneUi) MaterialTheme.typography.bodySmall.copy(shadow = if (Sonora.colors.isDark) AuroraTextShadow else null) else MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
            }
        }
        if (onSeeAll != null) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .combinedClickable(role = Role.Button, onClickLabel = "Ver todo", onClick = onSeeAll)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // One UI over the cover's aurora (3.20.10): the page's text colour; the accent (red) was lost on a red cover.
                val seeAll = if (com.rubengb.kalena.ui.home.LocalGalaxyHomeLook.current == com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI) Sonora.colors.textPrimary else Sonora.colors.accent
                Text("Ver todo", style = MaterialTheme.typography.labelLarge, color = seeAll)
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = seeAll, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Horizontal carousel with consistent padding. */
@Composable
fun <T> Carousel(
    items: List<T>,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    spacing: Dp = 14.dp,
    content: @Composable (T) -> Unit,
) {
    val material = Sonora.visual.material
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = if (material) 16.dp else 20.dp),
        horizontalArrangement = Arrangement.spacedBy(if (material) minOf(spacing, 8.dp) else spacing),
    ) {
        items(items, key = key) { content(it) }
    }
}

/**
 * An album's picture; with none in Jellyfin, one of its songs' (Jorge, 1-ene: Karol G's albums with the «K»), in every
 * style and every place an album is drawn. What is already known comes in the first frame (no frame without a cover).
 */
@Composable
fun rememberAlbumArtwork(albumId: String, artwork: com.rubengb.kalena.domain.model.ArtworkRef?): com.rubengb.kalena.domain.model.ArtworkRef? {
    if (artwork != null) return artwork
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    val kept = container.library.keptFallbackCover(albumId)
    return androidx.compose.runtime.produceState(kept?.orElse(null), albumId) {
        if (kept == null) value = runCatching { container.library.fallbackCover(albumId) }.getOrNull()
    }.value
}

@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 156.dp,
    onLongClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .width(width)
            // 3.8.10: held, its menu (unless the screen gives its own).
            .combinedClickable(onClick = onClick, onLongClick = onLongClick ?: LocalCollectionMenu.current?.let { m -> { m(album.asCollection()) } }, onLongClickLabel = "Más opciones", role = Role.Button)
            .semantics(mergeDescendants = true) {}
    ) {
        val ref = rememberAlbumArtwork(album.id, album.artwork)
        Artwork(
            ref = ref,
            contentDescription = "Portada de ${album.title}",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = if (Sonora.visual.material) RoundedCornerShape(16.dp) else KalenaShapes.art,
        )
        Spacer(Modifier.height(8.dp))
        // Album names in Kalena's own font only in Galaxy; in Inmersivo the app's font (Rubén, 19-oct).
        // What does not fit moves in a loop, both lines together (Jorge, 30-dic).
        SyncedLines(album.id) {
            LoopText(album.title, if (Sonora.visual.galaxy) com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.titleSmall, album.title) else MaterialTheme.typography.titleSmall, Sonora.colors.textPrimary)
            LoopText(listOfNotNull(album.artistLine.ifBlank { null }, album.year?.toString()).joinToString(" · "), MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
        }
    }
}

@Composable
fun ArtistCard(
    artist: Artist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 128.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .combinedClickable(onClick = onClick, onLongClick = LocalCollectionMenu.current?.let { m -> { m(artist.asCollection()) } }, onLongClickLabel = "Más opciones", role = Role.Button)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(
            ref = artist.artwork,
            contentDescription = "Foto de ${artist.name}",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = CircleShape,
            placeholderIcon = Icons.Rounded.Person,
            monogram = artist.name,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            artist.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            color = Sonora.colors.textPrimary,
        )
    }
}

@Composable
fun PlaylistCard(
    playlist: Playlist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 156.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .combinedClickable(onClick = onClick, onLongClick = LocalCollectionMenu.current?.let { m -> { m(playlist.asCollection()) } }, onLongClickLabel = "Más opciones", role = Role.Button)
            .semantics(mergeDescendants = true) {}
    ) {
        Artwork(
            ref = playlist.artwork,
            localPath = playlist.localCoverPath,
            contentDescription = "Portada de la playlist ${playlist.name}",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = KalenaShapes.art,
            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
            mark = CoverMark(playlist.name, outline = true),
        )
        val names = Sonora.visual.playlistNames
        if (names.nameBelow || (names.countBelow && playlist.songCount != null)) Spacer(Modifier.height(8.dp))
        if (names.nameBelow) {
            LoopText(playlist.name, MaterialTheme.typography.titleSmall, Sonora.colors.textPrimary)
        }
        if (names.countBelow) playlist.songCount?.let {
            Text(com.rubengb.kalena.core.pluralEs(it, "canción", "canciones"), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
        }
    }
}

/** Square card for a song inside a carousel (recently played, favourites…). */
@Composable
fun SongCard(
    song: Song,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 140.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Más opciones", role = Role.Button)
            .semantics(mergeDescendants = true) {}
    ) {
        Artwork(
            ref = song.artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = KalenaShapes.art,
        )
        Spacer(Modifier.height(8.dp))
        SyncedLines(song.id) {
            LoopText(song.title, MaterialTheme.typography.titleSmall, Sonora.colors.textPrimary)
            LoopText(song.artistLine, MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
        }
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.then(Modifier.fillMaxWidth().aspectRatio(0.82f))

/** Convenience for LazyColumn-based screens. */
fun LazyListScope.header(title: String, subtitle: String? = null, onSeeAll: (() -> Unit)? = null) {
    item(key = "header_$title") { SectionHeader(title, subtitle = subtitle, onSeeAll = onSeeAll) }
}

/** A soft shadow for text right on Galaxy's aurora (only in the dark theme: dark text in the light one needs none). */
val AuroraTextShadow = androidx.compose.ui.graphics.Shadow(color = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.45f), offset = androidx.compose.ui.geometry.Offset(0f, 1f), blurRadius = 8f)
