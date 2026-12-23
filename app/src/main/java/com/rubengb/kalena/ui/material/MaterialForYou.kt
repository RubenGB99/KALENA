package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.RadioPick
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/**
 * Inicio «tipo app de streaming, con la música de tu servidor» (Rubén, 22-dic), in the look he
 * chose of three («me quedo con la de Apple Music»): «Hecho para ti» as big cards first, bold
 * headings with a short line under them («de forma más profesional y breve»), the new albums in
 * two rows, round radios and the forgotten favourites as a list in pages.
 */

/** A section's heading: bold, a short line under it; [action] a text button at its end («Ver todo»). */
@Composable
fun ForYouHead(title: String, subtitle: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (action != null) 4.dp else 16.dp, top = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(750)), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (action != null) com.rubengb.kalena.ui.material.TextButton(action, MaterialTheme.colorScheme.primary, compact = true, onClick = onAction)
    }
}

/**
 * «Hecho para ti»: «Descubre» and the mixes as big cards, the picture (the four covers of a mix)
 * with its name on a dark foot. One and a bit across the phone; 320 wide on the tablet.
 */
@Composable
fun MadeForYouCarousel(items: List<SmartMix>, compact: Boolean, onPlay: (SmartMix) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = if (compact) maxWidth - 72.dp else 320.dp
        FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items.size, key = { "made" + items[it].key }) { i ->
                val m = items[i]
                Box(
                    Modifier.width(w).height(w * 1.18f).clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(m) }
                        .semantics(mergeDescendants = true) { contentDescription = "${m.title}. ${m.subtitle}" },
                ) {
                    if (m.covers.size >= 4) Column(Modifier.fillMaxSize()) {
                        for (r in 0 until 2) Row(Modifier.weight(1f)) {
                            for (c in 0 until 2) Artwork(m.covers[r * 2 + c], contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
                        }
                    } else Artwork(m.covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.Album)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
                    Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                        Text(
                            if (m.source is MixSource.Songs) "DESCUBRIR" else "MEZCLA",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)), color = Color.White.copy(alpha = 0.8f),
                        )
                        Text(m.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight(750)), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(m.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** «Novedades para ti»: two rows of covers sliding together; held, the album's menu. */
@Composable
fun TwoRowAlbums(albums: List<Album>, compact: Boolean, onAlbum: (String) -> Unit) {
    val side = if (compact) 132.dp else 150.dp
    val menu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
    // Each row: the cover, 6 above the texts and their two lines (in sp: they grow with the system's text size).
    val texts = with(androidx.compose.ui.platform.LocalDensity.current) {
        (MaterialTheme.typography.titleSmall.lineHeight.toDp() + MaterialTheme.typography.bodySmall.lineHeight.toDp())
    }
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    LazyHorizontalGrid(
        GridCells.Fixed(2), state = grid, modifier = Modifier.rowEdgeFade {
            val info = grid.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            when {
                last == null || !grid.canScrollForward -> 0f
                last.index < info.totalItemsCount - 1 -> Float.MAX_VALUE
                else -> (last.offset.x + last.size.width + info.afterContentPadding - info.viewportEndOffset).toFloat().coerceAtLeast(0f)
            }
        }.fillMaxWidth().height(side * 2 + (texts + 6.dp) * 2 + 10.dp + 8.dp), contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(albums.size, key = { "nfy" + albums[it].id }) { i ->
            val a = albums[i]
            val ref = com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.ALBUM, a.id, a.title, a.artistLine.ifBlank { null }, a.artwork, a.artists.firstOrNull()?.id)
            Column(
                Modifier.width(side).clip(RoundedCornerShape(10.dp))
                    .combinedClickable(role = Role.Button, onClick = { onAlbum(a.id) }, onLongClick = menu?.let { m -> { m(ref) } }, onLongClickLabel = if (menu != null) "Más opciones" else null)
                    .semantics(mergeDescendants = true) {},
            ) {
                Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(side), size = ArtSize.MEDIUM, shape = RoundedCornerShape(10.dp), placeholderIcon = Icons.Rounded.Album)
                Text(a.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Text(a.artistLine.ifBlank { " " }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** «Esenciales de tus artistas»: the artist's picture, the name and «Sus mejores canciones»; a tap plays them. */
@Composable
fun EssentialsRow(artists: List<Artist>, compact: Boolean, onPlay: (Artist) -> Unit) {
    val side = if (compact) 160.dp else 176.dp
    FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(artists.size, key = { "ess" + artists[it].id }) { i ->
            val a = artists[i]
            Column(
                Modifier.width(side).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(a) }
                    .semantics(mergeDescendants = true) { contentDescription = "Esenciales de ${a.name}" },
            ) {
                Artwork(a.artwork ?: ArtworkRef(a.id, null), contentDescription = null, modifier = Modifier.size(side), size = ArtSize.MEDIUM, shape = RoundedCornerShape(12.dp), placeholderIcon = Icons.Rounded.Person, monogram = a.name)
                Text(a.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
                Text("Sus mejores canciones", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
            }
        }
    }
}

/** «Radios para ti»: round pictures (an artist's) or rounded covers (a song's) with «Radio» on them. */
@Composable
fun RadiosRow(radios: List<RadioPick>, compact: Boolean, onPlay: (RadioPick) -> Unit) {
    val side = if (compact) 128.dp else 144.dp
    FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(radios.size, key = { "rad" + radios[it].itemId }) { i ->
            val r = radios[i]
            val name = r.title.removePrefix("Radio de ").removeSurrounding("«", "»")
            Column(
                Modifier.width(side).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = "Reproducir") { onPlay(r) }
                    .semantics(mergeDescendants = true) { contentDescription = "${r.title}. ${r.subtitle}" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Artwork(r.artwork, contentDescription = null, modifier = Modifier.size(side), size = ArtSize.MEDIUM, shape = if (r.fromArtist) CircleShape else RoundedCornerShape(16.dp), placeholderIcon = Icons.Rounded.Person, monogram = name)
                    Text(
                        "Radio", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight(700)), color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Text(name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
                Text(r.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

/** «Favoritos olvidados»: the songs as a list, four to a page, pages side by side; held, the song's menu. */
@Composable
fun SongPages(songs: List<Song>, compact: Boolean, onPlay: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = if (compact) maxWidth - 64.dp else 380.dp
        val pages = songs.indices.chunked(4)
        FadingRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(pages.size, key = { "fpage$it" }) { p ->
                Column(Modifier.width(w), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    pages[p].forEach { i -> PagedSongRow(songs[i]) { onPlay(i) } }
                }
            }
        }
    }
}

@Composable
private fun PagedSongRow(s: Song, onPlay: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val menu = rememberSongMenu(s)
    menu.dialogs()
    Box {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).songRowClicks(onPlay = onPlay, onMenu = { open = true }).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.artistLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        MaterialMenu(open, { open = false }, menu.entries, look = MenuLook.GROUPED)
    }
}
