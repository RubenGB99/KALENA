package com.rubengb.kalena.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.LibraryEntry
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.home.GalaxyHomeLook
import com.rubengb.kalena.ui.home.OneUi
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MoreVert
import com.rubengb.kalena.ui.theme.Sonora

private fun iconOf(e: LibraryEntry) = when (e.kind) {
    "artist" -> Icons.Rounded.Person
    "playlist" -> Icons.AutoMirrored.Rounded.QueueMusic
    else -> Icons.Rounded.Album
}

private fun whatOf(e: LibraryEntry) = when (e.kind) {
    "artist" -> "Artista"
    "playlist" -> listOf("Playlist", e.by).filter { it.isNotBlank() }.joinToString(" · ")
    else -> listOf("Álbum", e.by).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * «One UI» for Biblioteca (Jorge, 27-dic: «Galaxy tiene que representar One UI», One UI 9 as on his phone):
 * the title to the left with plain icons, the sections as One UI's pill segmented tabs («Todo» first, as
 * Material's of 3.13.0), the filters as outlined tiles (as Galaxy Themes' «Mis cosas, Nuevo…»), the pinned
 * as covers under a bold title with ›, and «Todo» as rows in rounded cards, as One UI's Ajustes.
 */
@Composable
internal fun GalaxyLibraryOneUi(entries: List<LibraryEntry>, pinned: List<LibraryEntry>, wide: Boolean, onOpen: (LibraryEntry) -> Unit) {
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val icons = listOf(Icons.Rounded.Search to "Buscar en la biblioteca", Icons.Rounded.GridView to "Visualización", Icons.Rounded.MoreVert to "Más opciones")
    val tint = com.rubengb.kalena.ui.theme.rememberArtworkColors(pinned.firstOrNull()?.artwork ?: entries.firstOrNull()?.artwork).vibrant
    Box(Modifier.fillMaxSize().background(OneUi.page)) {
    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 160.dp)) {
        item(key = "bar") {
            // «Color arriba» (27-dic): washed in the colour of what is pinned first.
            com.rubengb.kalena.ui.home.OneUiWash(tint)
            Box(Modifier.statusBarsPadding()) { com.rubengb.kalena.ui.home.OneUiTopBar("Biblioteca", icons) }
        }
        // Material's order.
        item(key = "tabs") { com.rubengb.kalena.ui.home.OneUiSegmented(listOf("Todo", "Playlists", "Artistas", "Álbumes", "Canciones"), 0) }
        item(key = "filters") {
            // Material's: the order, «Favoritos» and «Descargadas».
            com.rubengb.kalena.ui.home.OneUiTiles(listOf(
                Triple("Recientes", Icons.Rounded.Schedule, Color(0xFF3E8BFF)), Triple("Favoritos", Icons.Rounded.Favorite, Color(0xFFFF4D6A)),
                Triple("Descargadas", Icons.Rounded.DownloadDone, Color(0xFF22B573)),
            ))
        }
        if (pinned.isNotEmpty()) item(key = "pinned") {
            Column(Modifier.padding(top = 10.dp)) {
                com.rubengb.kalena.ui.components.SectionHeader("Fijados", onSeeAll = {})
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(pinned, key = { "p" + it.kind + it.id }) { e ->
                        Column(Modifier.width(118.dp).clickable(role = Role.Button) { onOpen(e) }.semantics(mergeDescendants = true) {}) {
                            Artwork(ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = Modifier.size(118.dp),
                                shape = if (e.kind == "artist") CircleShape else RoundedCornerShape(18.dp), placeholderIcon = iconOf(e), monogram = if (e.kind == "artist") e.title else null)
                            Spacer(Modifier.height(8.dp))
                            Text(e.title, style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(whatOf(e), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item(key = "all_head") {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Todo", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = androidx.compose.ui.unit.TextUnit(21f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
                Text("${entries.size}", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary)
            }
        }
        // As One UI's Ajustes: rows in rounded cards of a few, a fine line between them.
        val groups = entries.chunked(if (wide) 8 else 4)
        items(groups.size, key = { "g$it" }) { gi ->
            val rows = if (wide) groups[gi].chunked(2) else groups[gi].map { listOf(it) }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).clip(OneUi.shape).background(OneUi.block).padding(vertical = 4.dp)) {
                rows.forEachIndexed { i, pair ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 82.dp, end = 18.dp), color = OneUi.line)
                    Row { pair.forEach { e ->
                        Row(
                            Modifier.weight(1f).clickable(role = Role.Button) { onOpen(e) }.semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL,
                                shape = if (e.kind == "artist") CircleShape else RoundedCornerShape(14.dp), placeholderIcon = iconOf(e), monogram = if (e.kind == "artist") e.title else null)
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(e.title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(whatOf(e), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }; if (pair.size == 1 && wide) Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    val scrolled by com.rubengb.kalena.ui.home.rememberScrolledFrom(list)
    com.rubengb.kalena.ui.home.OneUiScrolledBar(scrolled, icons)
    }
}
