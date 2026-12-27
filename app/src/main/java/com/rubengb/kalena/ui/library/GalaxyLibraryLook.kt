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
import com.rubengb.kalena.ui.home.CoverGlow
import com.rubengb.kalena.ui.home.GalaxyHomeLook
import com.rubengb.kalena.ui.home.homeGlass
import com.rubengb.kalena.ui.home.OneUi
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MoreVert
import com.rubengb.kalena.ui.theme.Sonora

/**
 * 27-dic, Jorge: Galaxy's Biblioteca «plano, simple y aburrido». The two looks proposed for Inicio
 * ([GalaxyHomeLook.AURORA], [GalaxyHomeLook.GLASS]) on Biblioteca, with «Todo» first as Material's
 * (3.13.0: playlists, artists and albums together, the pinned on top; the same [libraryEntries] and
 * the same order). Only for the captures until Jorge chooses.
 */
@Composable
internal fun GalaxyLibraryProposal(
    look: GalaxyHomeLook,
    /** What «Todo» lists, in its order ([com.rubengb.kalena.ui.material.libraryEverything]). */
    entries: List<LibraryEntry>,
    pinned: List<LibraryEntry>,
    wide: Boolean,
    onOpen: (LibraryEntry) -> Unit,
) {
    val glass = look == GalaxyHomeLook.GLASS
    androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.home.LocalGalaxyHomeLook provides look) {
    Box(Modifier.fillMaxSize()) {
        if (glass) com.rubengb.kalena.ui.home.HomeStars()
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 160.dp)) {
            item(key = "top") {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Biblioteca", style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, "Biblioteca"), color = Color.White, modifier = Modifier.weight(1f))
                    for ((icon, label) in listOf(Icons.Rounded.DownloadDone to "Descargas", Icons.Rounded.Search to "Buscar en la biblioteca", Icons.Rounded.GridView to "Visualización")) {
                        Box(Modifier.padding(4.dp).size(40.dp).homeGlass(CircleShape, 0.10f).clickable(role = Role.Button, onClickLabel = label) {}, contentAlignment = Alignment.Center) {
                            Icon(icon, label, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            if (pinned.isNotEmpty()) item(key = "pinned") { Pinned(pinned, look, onOpen) }
            item(key = "tabs") { Tabs() }
            item(key = "sort") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.homeGlass(CircleShape, 0.10f).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = Color.White, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                        Text("Recientes", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    Text("${entries.size} en tu biblioteca", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f))
                }
            }
            if (glass) {
                // Every row in one glass panel, a fine line between them.
                item(key = "panel") {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).homeGlass(RoundedCornerShape(28.dp), 0.07f).padding(vertical = 6.dp)) {
                        entries.forEachIndexed { i, e ->
                            if (i > 0) HorizontalDivider(Modifier.padding(start = 86.dp, end = 16.dp), color = Color.White.copy(alpha = 0.08f))
                            EntryRow(e, look) { onOpen(e) }
                        }
                    }
                }
            } else if (wide) {
                // Tablet: two across.
                items(entries.chunked(2), key = { "r" + it.first().kind + it.first().id }) { pair ->
                    Row(Modifier.padding(horizontal = 12.dp)) { pair.forEach { e -> Box(Modifier.weight(1f)) { EntryRow(e, look) { onOpen(e) } } }; if (pair.size == 1) Spacer(Modifier.weight(1f)) }
                }
            } else items(entries, key = { "e" + it.kind + it.id }) { e -> EntryRow(e, look) { onOpen(e) } }
        }
    }
    }
}

@Composable
private fun Pinned(pinned: List<LibraryEntry>, look: GalaxyHomeLook, onOpen: (LibraryEntry) -> Unit) {
    if (look == GalaxyHomeLook.AURORA) {
        // Big covers that glow in their colour.
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(pinned, key = { "p" + it.kind + it.id }) { e ->
                Column(Modifier.width(124.dp).clickable(role = Role.Button) { onOpen(e) }.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    CoverGlow(e.artwork) {
                        Artwork(ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = Modifier.size(124.dp),
                            shape = if (e.kind == "artist") CircleShape else RoundedCornerShape(24.dp), placeholderIcon = iconOf(e), monogram = if (e.kind == "artist") e.title else null)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(e.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
    } else {
        // In a glass panel, as now (small, round) but on the aurora.
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp).homeGlass(RoundedCornerShape(28.dp), 0.07f).padding(vertical = 12.dp)) {
            Text("Fijados", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(start = 16.dp, bottom = 8.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(pinned, key = { "p" + it.kind + it.id }) { e ->
                    Column(Modifier.width(76.dp).clickable(role = Role.Button) { onOpen(e) }.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                        Artwork(ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = Modifier.size(68.dp), shape = if (e.kind == "artist") CircleShape else RoundedCornerShape(18.dp), placeholderIcon = iconOf(e), monogram = if (e.kind == "artist") e.title else null)
                        Spacer(Modifier.height(6.dp))
                        Text(e.title, style = MaterialTheme.typography.labelMedium, color = Color.White, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** The sections as glass pills, «Todo» first and lit in the accent. */
@Composable
private fun Tabs() {
    val labels = listOf("Todo", "Canciones", "Álbumes", "Artistas", "Playlists")
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(labels) { i, t ->
            val on = i == 0
            Text(
                t, style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
                color = Color.White.copy(alpha = if (on) 1f else 0.75f),
                modifier = Modifier.then(if (on) Modifier.clip(CircleShape).background(Sonora.colors.accent) else Modifier.homeGlass(CircleShape, 0.10f))
                    .clickable(role = Role.Tab) {}.padding(horizontal = 16.dp, vertical = 9.dp),
            )
        }
    }
}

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

@Composable
private fun EntryRow(e: LibraryEntry, look: GalaxyHomeLook, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}
            .padding(horizontal = if (look == GalaxyHomeLook.GLASS) 14.dp else 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverGlow(e.artwork) {
            Artwork(ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = Modifier.size(60.dp), size = ArtSize.SMALL,
                shape = if (e.kind == "artist") CircleShape else RoundedCornerShape(14.dp), placeholderIcon = iconOf(e), monogram = if (e.kind == "artist") e.title else null)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(e.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(whatOf(e), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.62f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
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
        item(key = "tabs") { com.rubengb.kalena.ui.home.OneUiSegmented(listOf("Todo", "Canciones", "Álbumes", "Artistas", "Playlists"), 0) }
        item(key = "filters") {
            com.rubengb.kalena.ui.home.OneUiTiles(listOf(
                Triple("Recientes", Icons.Rounded.Schedule, Color(0xFF3E8BFF)), Triple("Favoritas", Icons.Rounded.Favorite, Color(0xFFFF4D6A)),
                Triple("Descargadas", Icons.Rounded.DownloadDone, Color(0xFF22B573)), Triple("Artistas", Icons.Rounded.Person, Color(0xFF9466FF)),
                Triple("Álbumes", Icons.Rounded.Album, Color(0xFFFF8A3D)),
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
