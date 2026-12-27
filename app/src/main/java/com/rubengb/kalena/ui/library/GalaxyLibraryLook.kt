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
import com.rubengb.kalena.ui.home.OneUiViewingArea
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
 * «One UI» for Biblioteca (Jorge, 27-dic: «Galaxy tiene que representar One UI»): the title big in the
 * viewing area; the sections as One UI's coloured category tiles (as Mis archivos), the pinned in a
 * block, and «Todo» (Material's, 3.13.0) as a grouped list.
 */
@Composable
internal fun GalaxyLibraryOneUi(entries: List<LibraryEntry>, pinned: List<LibraryEntry>, wide: Boolean, onOpen: (LibraryEntry) -> Unit) {
    val block = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
    LazyColumn(Modifier.fillMaxSize().background(OneUi.page).statusBarsPadding(), contentPadding = PaddingValues(bottom = 160.dp)) {
        item(key = "view") { OneUiViewingArea("Biblioteca", "${entries.size} en tu biblioteca · ${pinned.size} fijados", wide) }
        item(key = "actions") {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                for ((icon, label) in listOf(Icons.Rounded.Search to "Buscar en la biblioteca", Icons.Rounded.GridView to "Visualización", Icons.Rounded.MoreVert to "Más opciones")) {
                    Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label) {}, contentAlignment = Alignment.Center) {
                        Icon(icon, label, tint = Sonora.colors.textPrimary, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
        item(key = "sections") {
            val cats = listOf(
                Triple("Canciones", Icons.Rounded.MusicNote, Color(0xFF3E8BFF)), Triple("Álbumes", Icons.Rounded.Album, Color(0xFFFF8A3D)),
                Triple("Artistas", Icons.Rounded.Person, Color(0xFF9466FF)), Triple("Playlists", Icons.AutoMirrored.Rounded.QueueMusic, Color(0xFF22B573)),
                Triple("Favoritas", Icons.Rounded.Favorite, Color(0xFFFF4D6A)), Triple("Descargadas", Icons.Rounded.DownloadDone, Color(0xFF13AFC0)),
            )
            Column(block.clip(OneUi.shape).background(OneUi.block).padding(vertical = 14.dp, horizontal = 6.dp)) {
                cats.chunked(if (wide) 6 else 3).forEach { row ->
                    Row(Modifier.fillMaxWidth()) {
                        row.forEach { (t, icon, c) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) {}.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                // One UI's squircle icons: a white symbol on its colour.
                                Box(Modifier.size(52.dp).clip(RoundedCornerShape(17.dp)).background(c), contentAlignment = Alignment.Center) {
                                    Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(t, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        if (pinned.isNotEmpty()) item(key = "pinned") {
            Column(block.fillMaxWidth().clip(OneUi.shape).background(OneUi.block).padding(vertical = 14.dp)) {
                Text("Fijados", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, modifier = Modifier.padding(start = 18.dp, bottom = 10.dp))
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(pinned, key = { "p" + it.kind + it.id }) { e ->
                        Column(Modifier.width(92.dp).clickable(role = Role.Button) { onOpen(e) }.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                            Artwork(ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = Modifier.size(92.dp),
                                shape = if (e.kind == "artist") CircleShape else RoundedCornerShape(22.dp), placeholderIcon = iconOf(e), monogram = if (e.kind == "artist") e.title else null)
                            Spacer(Modifier.height(6.dp))
                            Text(e.title, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        item(key = "all") {
            Column(block.clip(OneUi.shape).background(OneUi.block).padding(vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Todo", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, modifier = Modifier.weight(1f))
                    Row(Modifier.clip(CircleShape).background(OneUi.tile).clickable(role = Role.Button, onClickLabel = "Ordenar") {}.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, null, tint = Sonora.colors.textPrimary, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp))
                        Text("Recientes", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary)
                    }
                }
                val rows = if (wide) entries.chunked(2) else entries.map { listOf(it) }
                rows.forEachIndexed { i, pair ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 86.dp, end = 18.dp), color = OneUi.line)
                    Row { pair.forEach { e ->
                        Row(
                            Modifier.weight(1f).clickable(role = Role.Button) { onOpen(e) }.semantics(mergeDescendants = true) {}.padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = Modifier.size(54.dp), size = ArtSize.SMALL,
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
}
