package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/**
 * PROPUESTA (22-dic, no publicar): Buscar «tipo app de streaming, con tu servidor». Rubén: «Debería
 * ver ejemplos antes de decirte algo». The same content in three looks ([searchTrial] 1, 2, 3):
 * géneros de la biblioteca, décadas, atajos; sugerencias al escribir; la página de un género.
 */
var searchTrial = 0

data class ExploreItem(val id: String, val title: String, val covers: List<ArtworkRef?>, val count: Int = 0)

/** Filled by the tests for the captures (the real ones would come from Jellyfin's MusicGenres and years). */
object SearchExploreData {
    var genres: List<ExploreItem> = emptyList()
    var decades: List<ExploreItem> = emptyList()
}

@Composable
private fun Head(title: String, look: Int) {
    if (look == 3) Text(title.uppercase(), style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)),
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp))
    else Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(if (look == 2) 750 else 600)),
        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 12.dp))
}

/** «Explorar» before writing: genres, decades and the shortcuts, in the look [look]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchExplore(look: Int, columns: Int, shortcuts: List<SearchCategory>, onOpen: (String) -> Unit) {
    val genres = SearchExploreData.genres
    val decades = SearchExploreData.decades
    Column {
        when (look) {
            1 -> {
                Head("Explorar por género", look)
                TileGrid(genres, columns, Modifier.padding(horizontal = 16.dp), onOpen)
                Head("Por década", look)
                TileGrid(decades, columns, Modifier.padding(horizontal = 16.dp), onOpen, big = true)
                if (shortcuts.isNotEmpty()) {
                    Head("Atajos", look)
                    SearchCategoryGrid(shortcuts, columns, onOpen = { onOpen(it.id) }, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            2 -> {
                Head("Géneros", look)
                ImageCardGrid(genres, columns, onOpen)
                Head("Décadas", look)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(decades.size) { i -> DecadeCard(decades[i], if (columns > 2) 200.dp else 148.dp) { onOpen(decades[i].id) } }
                }
                if (shortcuts.isNotEmpty()) {
                    Head("Atajos", look)
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(shortcuts.size) { i ->
                            val c = shortcuts[i]
                            Column(Modifier.width(if (columns > 2) 168.dp else 132.dp).clickable { onOpen(c.id) }) {
                                Artwork(c.art, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = RoundedCornerShape(12.dp), placeholderIcon = Icons.Rounded.Album)
                                Text(c.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                                Text(c.kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
            else -> {
                Head("Géneros", look)
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    genres.forEach { g -> Chip(g) { onOpen(g.id) } }
                }
                Head("Décadas", look)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    decades.forEach { d -> Chip(d) { onOpen(d.id) } }
                }
                if (shortcuts.isNotEmpty()) {
                    Head("Atajos", look)
                    Column(Modifier.padding(horizontal = 8.dp)) {
                        shortcuts.forEach { c ->
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(c.id) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Artwork(c.art, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp), placeholderIcon = Icons.Rounded.Album)
                                Column(Modifier.weight(1f)) {
                                    Text(c.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(c.kind, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                                MSym("chevron_right", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 1: Spotify's tiles: the picture's deep colour, the name at the top and a tilted cover at the corner. */
@Composable
private fun TileGrid(items: List<ExploreItem>, columns: Int, modifier: Modifier, onOpen: (String) -> Unit, big: Boolean = false) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { g ->
                    val colours = com.rubengb.kalena.ui.theme.rememberKnownArtworkColors(g.covers.firstOrNull())
                    val bg by androidx.compose.animation.animateColorAsState(colours?.vibrant?.let(::deepTone) ?: MaterialTheme.colorScheme.surfaceContainerHigh, label = "tile")
                    Box(Modifier.weight(1f).height(if (big) 100.dp else 96.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable { onOpen(g.id) }) {
                        Artwork(
                            g.covers.firstOrNull(), contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.align(Alignment.BottomEnd).size(68.dp).graphicsLayer { rotationZ = 25f; translationX = 14.dp.toPx(); translationY = 6.dp.toPx() },
                        )
                        Text(
                            g.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = (if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium).copy(fontWeight = FontWeight(750)),
                            modifier = Modifier.padding(start = 12.dp, top = 10.dp, end = 56.dp),
                        )
                    }
                }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** 2: Apple Music's image cards: the cover across, the name on a dark foot. */
@Composable
private fun ImageCardGrid(items: List<ExploreItem>, columns: Int, onOpen: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { g ->
                    Box(Modifier.weight(1f).aspectRatio(1.45f).clip(RoundedCornerShape(14.dp)).clickable { onOpen(g.id) }) {
                        Artwork(g.covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.Album)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
                        Text(g.title, color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(750)), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                    }
                }
                repeat(columns - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** 2: a decade: four of its covers, darkened, and the decade written big on them. */
@Composable
private fun DecadeCard(d: ExploreItem, side: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(Modifier.size(side).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)) {
        Column(Modifier.fillMaxSize()) {
            for (r in 0 until 2) Row(Modifier.weight(1f)) {
                for (c in 0 until 2) Artwork(d.covers.getOrNull(r * 2 + c), contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp))
            }
        }
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)))
        Text(d.title, color = Color.White, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), modifier = Modifier.align(Alignment.Center))
    }
}

/** 3: a pill: a small round cover and the name. */
@Composable
private fun Chip(g: ExploreItem, onClick: () -> Unit) {
    Row(
        Modifier.height(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onClick).padding(start = 6.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Artwork(g.covers.firstOrNull(), contentDescription = null, modifier = Modifier.size(32.dp), size = ArtSize.SMALL, shape = CircleShape)
        Text(g.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
    }
}

/** A suggestion while writing: what it is, its picture, and the written part in bold. */
data class Suggestion(val kind: String, val title: String, val detail: String?, val art: ArtworkRef?)

@Composable
fun SearchSuggestions(query: String, items: List<Suggestion>, onPick: (Suggestion) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        items.forEach { s ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(s) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Artwork(s.art, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = if (s.kind == "Artista") CircleShape else RoundedCornerShape(8.dp),
                    placeholderIcon = if (s.kind == "Artista") Icons.Rounded.Person else Icons.Rounded.Album, monogram = s.title)
                Column(Modifier.weight(1f)) {
                    val at = s.title.lowercase().indexOf(query.lowercase())
                    Text(buildAnnotatedString {
                        if (at < 0) append(s.title) else {
                            append(s.title.substring(0, at))
                            withStyle(SpanStyle(fontWeight = FontWeight(750))) { append(s.title.substring(at, at + query.length)) }
                            append(s.title.substring(at + query.length))
                        }
                    }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(s.kind, s.detail).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // ↖: put it in the search box (as Google's and Spotify's suggestions).
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Completar", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = 45f })
            }
        }
    }
}

/** The page of a genre (or decade): its picture, «Reproducir mezcla», its most heard songs, albums and artists. */
@Composable
fun GenrePage(look: Int, g: ExploreItem, songs: List<com.rubengb.kalena.domain.model.Song>, albums: List<com.rubengb.kalena.domain.model.Album>, artists: List<com.rubengb.kalena.domain.model.Artist>, tablet: Boolean) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
        item {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val h = if (tablet) 260.dp else 300.dp
                Box(Modifier.fillMaxWidth().height(h)) {
                    Row(Modifier.fillMaxSize()) {
                        for (i in 0 until (if (tablet) 4 else 2)) Artwork(g.covers.getOrNull(i), contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp))
                    }
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.2f to Color.Transparent, 1f to scheme.surface)))
                    Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                        Text(if (g.id.startsWith("decade")) "DÉCADA" else "GÉNERO", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)), color = scheme.onSurfaceVariant)
                        Text(g.title, style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight(800)), color = scheme.onSurface)
                        Text("${g.count} canciones en tu biblioteca", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.height(48.dp).clip(CircleShape).background(scheme.primary).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MSym("play_arrow", tint = scheme.onPrimary, fill = true)
                    Text("Reproducir mezcla", style = MaterialTheme.typography.titleSmall, color = scheme.onPrimary)
                }
                Row(Modifier.height(48.dp).clip(CircleShape).background(scheme.secondaryContainer).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MSym("shuffle", tint = scheme.onSecondaryContainer)
                    Text("Aleatorio", style = MaterialTheme.typography.titleSmall, color = scheme.onSecondaryContainer)
                }
            }
        }
        item { Head("Lo más escuchado", look) }
        items(songs.size) { i ->
            val s = songs[i]
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${i + 1}", style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant, modifier = Modifier.width(22.dp))
                Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        item { Head("Álbumes", look) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(albums.size) { i ->
                    val a = albums[i]
                    Column(Modifier.width(140.dp)) {
                        Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(140.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(12.dp))
                        Text(a.title, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        Text(a.artistLine, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        item { Head("Artistas", look) }
        item {
            LazyRow(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(artists.size) { i ->
                    val a = artists[i]
                    Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(112.dp), size = ArtSize.MEDIUM, shape = CircleShape, placeholderIcon = Icons.Rounded.Person, monogram = a.name)
                        Text(a.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
}
