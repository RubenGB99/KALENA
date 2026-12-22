package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.layout
import com.rubengb.kalena.data.repository.HomeFeed
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.material.MSym
import com.rubengb.kalena.ui.material.MaterialShelfHead

/**
 * PROPUESTA DE INICIO, segunda ronda (22-dic, Rubén: «no veo un gran cambio… hazme esos ejemplos en
 * imágenes»): Inicios distintos de verdad, uno por idea. 7 «Inmersivo», 8 «Tipo Apple Music»,
 * 9 «Píldoras en una fila», 10 «Tablero» (la de sorpresa). Solo para las capturas; se quita al elegir.
 */
internal fun LazyListScope.conceptHome(
    trial: Int,
    feed: HomeFeed,
    extras: MaterialHomeExtras,
    mixes: List<SmartMix>,
    compact: Boolean,
    playingContextId: String?,
    onQuick: (QuickItem) -> Unit,
    onPlayMix: (SmartMix) -> Unit,
    onPlayWeek: (Int) -> Unit,
    onAlbum: (String) -> Unit,
    onArtist: (String) -> Unit,
) {
    val lead = feed.quickAccess.firstOrNull()
    when (trial) {
        7 -> {
            // The last thing heard fills the top, big and soft, behind the pills; the rest floats under it.
            if (feed.quickAccess.isNotEmpty()) item(key = "quick") {
                Box(Modifier.fillMaxWidth()) {
                    // Laid out behind, taking no room of its own (from 120 above the pills to 520 under their top).
                    Box(Modifier.zIndex(-1f).fillMaxWidth().layout { m, c ->
                        val h = 640.dp.roundToPx()
                        val p = m.measure(c.copy(minHeight = h, maxHeight = h))
                        layout(c.maxWidth, 0) { p.place(0, -120.dp.roundToPx()) }
                    }) {
                        Artwork(lead?.artwork, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.blur(48.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), localPath = lead?.localCover)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.6f to MaterialTheme.colorScheme.surface.copy(alpha = 0.6f), 1f to MaterialTheme.colorScheme.surface)))
                    }
                    Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                        QuickAccessGrid(feed.quickAccess, if (compact) 2 else 4, playingContextId, onQuick)
                    }
                }
            }
            item(key = "continue") {
                Column(Modifier.padding(top = 16.dp, bottom = 8.dp)) {
                    MaterialShelfHead("Sigue escuchando")
                    val keep = (feed.recentAlbums + feed.recentlyAdded).distinctBy { it.id }
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(keep.size) { i -> PosterCard(keep[i].artwork, null, keep[i].title, keep[i].artistLine, null, 260.dp, 260.dp) { onAlbum(keep[i].id) } }
                    }
                }
            }
            mixRow(mixes, compact, onPlayMix)
            weekCovers(extras, onPlayWeek)
            posterShelf("Redescubre", feed.rediscover.map { Triple(it.artwork, it.title, it.artistLine) }, 200.dp) { onAlbum(feed.rediscover[it].id) }
        }
        8 -> {
            if (feed.quickAccess.isNotEmpty()) item(key = "quick") {
                Box(Modifier.padding(top = 8.dp, bottom = 4.dp)) { QuickAccessGrid(feed.quickAccess, if (compact) 2 else 4, playingContextId, onQuick) }
            }
            mixRow(mixes, compact, onPlayMix)
            item(key = "picks") {
                Column(Modifier.padding(top = 8.dp)) {
                    MaterialShelfHead("Para ti")
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val w = if (compact) maxWidth - 64.dp else 320.dp
                        val picks = buildList {
                            extras.onThisDay?.let { add(Pick(it.art, null, "Un día como hoy · ${it.year}", it.album, it.artist) { onAlbum(it.albumId) }) }
                            com.rubengb.kalena.ui.material.HomeDay.ofTheDay(feed.recentArtists, java.time.LocalDate.now())?.let { a -> add(Pick(a.artwork ?: ArtworkRef(a.id, null), a.name, "Artista del día", a.name, "Vuelve a escucharle") { onArtist(a.id) }) }
                            feed.undiscovered.firstOrNull()?.let { a -> add(Pick(a.artwork, null, "Sin estrenar", a.title, a.artistLine) { onAlbum(a.id) }) }
                            feed.rediscover.firstOrNull()?.let { a -> add(Pick(a.artwork, null, "Redescubre", a.title, a.artistLine) { onAlbum(a.id) }) }
                        }
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(picks.size) { i -> val p = picks[i]; PosterCard(p.art, p.monogram, p.title, p.subtitle, p.tag, w, w * 1.25f, p.onClick) }
                        }
                    }
                }
            }
            weekCovers(extras, onPlayWeek)
            posterShelf("Nuevo en tu biblioteca", feed.recentlyAdded.map { Triple(it.artwork, it.title, it.artistLine) }, 220.dp) { onAlbum(feed.recentlyAdded[it].id) }
        }
        9 -> {
            // The pills in one row that slides; under them, one big highlight across the screen.
            if (feed.quickAccess.isNotEmpty()) item(key = "quick") {
                LazyRow(Modifier.padding(top = 8.dp, bottom = 12.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(feed.quickAccess.size) { i ->
                        val q = feed.quickAccess[i]
                        Row(
                            Modifier.height(56.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(role = Role.Button) { onQuick(q) }.padding(start = 6.dp, end = 18.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Artwork(q.artwork, contentDescription = null, modifier = Modifier.size(44.dp), size = ArtSize.SMALL, shape = if (q.kind == com.rubengb.kalena.domain.model.ContextType.ARTIST) CircleShape else RoundedCornerShape(22.dp), localPath = q.localCover)
                            Text(q.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        }
                    }
                }
            }
            mixes.firstOrNull()?.let { m ->
                item(key = "feature") {
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        val w = if (compact) maxWidth else minOf(maxWidth, 720.dp)
                        Box(Modifier.width(w).height(if (compact) w * 1.15f else 420.dp).clip(RoundedCornerShape(36.dp)).clickable(role = Role.Button) { onPlayMix(m) }) {
                            Row(Modifier.fillMaxSize()) {
                                for (c in 0 until 2) Column(Modifier.weight(1f)) {
                                    for (r in 0 until 2) Artwork(m.covers.getOrNull(r * 2 + c), contentDescription = null, modifier = Modifier.weight(1f).fillMaxWidth(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
                                }
                            }
                            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
                            Column(Modifier.align(Alignment.BottomStart).padding(24.dp)) {
                                Text("HOY PARA TI", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.8f))
                                Text(m.title, style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize * 1.25f, lineHeight = MaterialTheme.typography.displaySmall.lineHeight * 1.2f), color = Color.White)
                                Text(m.subtitle, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.85f))
                                Row(Modifier.padding(top = 16.dp).height(52.dp).clip(RoundedCornerShape(26.dp)).background(Color.White).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MSym("play_arrow", tint = Color.Black, fill = true)
                                    Text("Reproducir", style = MaterialTheme.typography.titleMedium, color = Color.Black)
                                }
                            }
                        }
                    }
                }
            }
            mixRow(mixes.drop(1), compact, onPlayMix, title = "Más mezclas")
            weekCovers(extras, onPlayWeek)
            posterShelf("Nuevo en tu biblioteca", feed.recentlyAdded.map { Triple(it.artwork, it.title, it.artistLine) }, 200.dp) { onAlbum(feed.recentlyAdded[it].id) }
        }
        10 -> {
            // «Tablero»: Inicio as a board of tiles of different sizes, each a thing to play or open.
            if (feed.quickAccess.isNotEmpty()) item(key = "quick") {
                Box(Modifier.padding(top = 8.dp, bottom = 4.dp)) { QuickAccessGrid(feed.quickAccess, if (compact) 2 else 4, playingContextId, onQuick) }
            }
            item(key = "board") {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
                    val gap = 12.dp
                    val cols = if (compact) 2 else 4
                    val cell = (maxWidth - gap * (cols - 1)) / cols
                    val big = cell * 2 + gap
                    val mix = mixes.firstOrNull()
                    val day = extras.onThisDay
                    val artist = com.rubengb.kalena.ui.material.HomeDay.ofTheDay(feed.recentArtists, java.time.LocalDate.now())
                    val week = extras.week
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            if (mix != null) Tile(mix.covers.firstOrNull(), null, "Mezcla del día", mix.subtitle, big, big, mix.covers) { onPlayMix(mix) }
                            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                if (day != null) Tile(day.art, null, day.album, "Un día como hoy · ${day.year}", cell, cell) { onAlbum(day.albumId) }
                                if (artist != null) Tile(artist.artwork ?: ArtworkRef(artist.id, null), artist.name, artist.name, "Artista del día", cell, cell, round = true) { onArtist(artist.id) }
                            }
                            if (!compact) Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                                mixes.drop(1).take(2).forEach { m -> Tile(m.covers.firstOrNull(), null, m.title, m.subtitle, cell, cell, m.covers) { onPlayMix(m) } }
                            }
                        }
                        if (week.isNotEmpty()) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp)) {
                            Column {
                                Text("Tu semana", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    week.take(if (compact) 4 else 5).forEachIndexed { i, s ->
                                        Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onPlayWeek(i) }) {
                                            Artwork(s.artwork, contentDescription = null, modifier = Modifier.fillMaxWidth().height(if (compact) 80.dp else 120.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(16.dp))
                                            Text("${i + 1}", style = MaterialTheme.typography.headlineMedium, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp))
                                        }
                                    }
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            feed.recentlyAdded.take(cols).forEach { a -> Tile(a.artwork, null, a.title, a.artistLine, cell, cell) { onAlbum(a.id) } }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            if (compact) {
                                mixes.drop(1).take(2).forEach { m -> Tile(m.covers.firstOrNull(), null, m.title, m.subtitle, cell, cell, m.covers) { onPlayMix(m) } }
                            } else feed.rediscover.take(cols).forEach { a -> Tile(a.artwork, null, a.title, a.artistLine, cell, cell) { onAlbum(a.id) } }
                        }
                    }
                }
            }
        }
    }
}

private class Pick(val art: ArtworkRef?, val monogram: String?, val tag: String, val title: String, val subtitle: String, val onClick: () -> Unit)

private fun LazyListScope.mixRow(mixes: List<SmartMix>, compact: Boolean, onPlayMix: (SmartMix) -> Unit, title: String = "Mezclas del día") {
    if (mixes.isEmpty()) return
    item(key = "mixes_" + title) {
        Column(Modifier.padding(bottom = 8.dp)) {
            MaterialShelfHead(title)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val w = if (compact) maxWidth - 56.dp else minOf((maxWidth - 48.dp) / 2, 520.dp)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(mixes.size) { i -> com.rubengb.kalena.ui.material.MixHeroCard(mixes[i], w) { onPlayMix(mixes[i]) } }
                }
            }
        }
    }
}

private fun LazyListScope.weekCovers(extras: MaterialHomeExtras, onPlayWeek: (Int) -> Unit) {
    if (extras.week.isEmpty()) return
    item(key = "week") {
        Column(Modifier.padding(bottom = 8.dp)) {
            MaterialShelfHead("Tu semana")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(extras.week.size) { i ->
                    val s = extras.week[i]
                    PosterCard(s.artwork, null, s.title, s.artistLine, "${i + 1}", 180.dp, 180.dp) { onPlayWeek(i) }
                }
            }
        }
    }
}

private fun LazyListScope.posterShelf(title: String, items: List<Triple<ArtworkRef?, String, String>>, side: Dp, onOpen: (Int) -> Unit) {
    if (items.isEmpty()) return
    item(key = "poster_$title") {
        Column(Modifier.padding(bottom = 8.dp)) {
            MaterialShelfHead(title)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items.size) { i -> PosterCard(items[i].first, null, items[i].second, items[i].third, null, side, side) { onOpen(i) } }
            }
        }
    }
}

/** A picture with its name over its foot (the cover is the card). */
@Composable
private fun PosterCard(art: ArtworkRef?, monogram: String?, title: String, subtitle: String, tag: String?, w: Dp, h: Dp, onClick: () -> Unit) {
    Box(Modifier.width(w).height(h).clip(RoundedCornerShape(28.dp)).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = "$title, $subtitle" }) {
        Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(28.dp), monogram = monogram)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            if (tag != null) Text(tag, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 3.dp))
            Text(title, style = if (w >= 240.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A tile of «Tablero»: one picture (or four, a mix) with its name over it. */
@Composable
private fun Tile(art: ArtworkRef?, monogram: String?, title: String, subtitle: String, w: Dp, h: Dp, four: List<ArtworkRef?>? = null, round: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.width(w).height(h).clip(RoundedCornerShape(28.dp)).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = "$title, $subtitle" }) {
        if (four != null && four.size >= 4) Row(Modifier.fillMaxSize()) {
            for (c in 0 until 2) Column(Modifier.weight(1f)) { for (r in 0 until 2) Artwork(four[r * 2 + c], contentDescription = null, modifier = Modifier.weight(1f).fillMaxWidth(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp)) }
        } else Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(if (round) 0.dp else 28.dp), monogram = monogram)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
        Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, style = if (w >= 300.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750)), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
