package com.rubengb.sonora.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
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
import com.rubengb.sonora.data.repository.MixSeed
import com.rubengb.sonora.domain.model.Album
import com.rubengb.sonora.domain.model.Artist
import com.rubengb.sonora.domain.model.Playlist
import com.rubengb.sonora.domain.model.Song
import com.rubengb.sonora.ui.theme.Sonora
import com.rubengb.sonora.ui.theme.glass

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onSeeAll: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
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
                Text("Ver todo", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.accent)
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(18.dp))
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
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
        items(items, key = key) { content(it) }
    }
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
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, role = Role.Button)
            .semantics(mergeDescendants = true) {}
    ) {
        Artwork(
            ref = album.artwork,
            contentDescription = "Portada de ${album.title}",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(album.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Sonora.colors.textPrimary)
        Text(
            listOfNotNull(album.artistLine.ifBlank { null }, album.year?.toString()).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = Sonora.colors.textSecondary,
        )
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
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, role = Role.Button)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(
            ref = artist.artwork,
            contentDescription = "Foto de ${artist.name}",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = CircleShape,
            placeholderIcon = Icons.Rounded.Person,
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
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, role = Role.Button)
            .semantics(mergeDescendants = true) {}
    ) {
        Artwork(
            ref = playlist.artwork,
            localPath = playlist.localCoverPath,
            contentDescription = "Portada de la playlist ${playlist.name}",
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(14.dp),
            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
        )
        Spacer(Modifier.height(8.dp))
        Text(playlist.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Sonora.colors.textPrimary)
        playlist.songCount?.let {
            Text(com.rubengb.sonora.core.pluralEs(it, "canción", "canciones"), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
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
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick, onLongClickLabel = "Más opciones", role = Role.Button)
            .semantics(mergeDescendants = true) {}
    ) {
        Artwork(
            ref = song.artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(8.dp))
        Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Sonora.colors.textPrimary)
        Text(song.artistLine, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Sonora.colors.textSecondary)
    }
}

/** Large "mix" tile with the artist image and a glass label. */
@Composable
fun MixCard(mix: MixSeed, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 180.dp) {
    Box(
        modifier = modifier
            .width(width)
            .aspectRatio(0.82f)
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, role = Role.Button)
            .semantics { contentDescription = "${mix.title}. ${mix.subtitle}" },
    ) {
        Artwork(
            ref = mix.artwork,
            contentDescription = null,
            modifier = Modifier.matchParentSizeCompat(),
            shape = RoundedCornerShape(20.dp),
            placeholderIcon = Icons.Rounded.AutoAwesome,
            size = ArtSize.MEDIUM,
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .glass(RoundedCornerShape(14.dp), strength = 1.4f)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(mix.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Sonora.colors.textPrimary)
            Text(mix.subtitle, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = Sonora.colors.textSecondary)
        }
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.then(Modifier.fillMaxWidth().aspectRatio(0.82f))

/** Convenience for LazyColumn-based screens. */
fun LazyListScope.header(title: String, subtitle: String? = null, onSeeAll: (() -> Unit)? = null) {
    item(key = "header_$title") { SectionHeader(title, subtitle = subtitle, onSeeAll = onSeeAll) }
}
