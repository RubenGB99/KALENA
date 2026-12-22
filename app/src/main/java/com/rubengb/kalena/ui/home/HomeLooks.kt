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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.repository.HomeFeed
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.material.MSym

/**
 * PROPUESTA (22-dic, Rubén: «busca otros diseños, no me acaban de convencer»): the same sections
 * of Inicio «tipo app de streaming» in three looks, only for the captures (homeTrial 11, 12, 13).
 * 11 «Portadas propias»: every mix, radio and «esenciales» gets a cover of its own (the picture
 * with its name written on it, Spotify's way), no boxes round anything, the texts under it.
 * 12 «Tipo Apple Music»: a big «Hecho para ti» carousel first, headings with an arrow, two rows of
 * covers, round radios and the forgotten songs as a list in pages.
 * 13 «Lista»: smaller and denser: covers with the name beside them in two rows, round artists,
 * the forgotten songs as a list.
 */
internal fun LazyListScope.lookHome(
    look: Int,
    feed: HomeFeed,
    extras: MaterialHomeExtras,
    mixes: List<SmartMix>,
    stations: List<RadioStation>,
    compact: Boolean,
    playingContextId: String?,
    onQuick: (QuickItem) -> Unit,
    onPlayMix: (SmartMix) -> Unit,
    onPlayWeek: (Int) -> Unit,
    onPlaySongs: (List<Song>, Int) -> Unit,
    onAlbum: (String) -> Unit,
    onStation: (RadioStation) -> Unit,
) {
    val essentials = feed.essentials.map { a -> SmartMix("ess_" + a.id, a.name, "Sus mejores canciones", MixSource.Essentials(a.id), listOfNotNull(a.artwork ?: ArtworkRef(a.id, null))) }
    val radios = feed.radios.map { r -> r.mix.copy(title = r.title.removePrefix("Radio de ").removeSurrounding("«", "»"), subtitle = if (r.fromArtist) "Y artistas parecidos" else "Y canciones parecidas") }
    val radioRound = feed.radios.associate { "radio_" + it.itemId to it.fromArtist }

    // The pills, as always, first (Rubén, 15-nov: nothing above them).
    if (feed.quickAccess.isNotEmpty()) item(key = "quick") {
        Box(Modifier.padding(top = 8.dp, bottom = 4.dp)) { QuickAccessGrid(feed.quickAccess, if (compact) 2 else 4, playingContextId, onQuick) }
    }
    when (look) {
        11 -> {
            item(key = "mixes") { Section("Tus mezclas", "Una por cada estilo que escuchas") { CoverRow(mixes, "MEZCLA", compact, nameOf = { it.title.removePrefix("Mezcla de ") }, onPlayMix) } }
            item(key = "nfy") { Section("Novedades para ti", "Lo último que ha llegado de tus artistas") { AlbumRow(feed.newForYou, compact, onAlbum) } }
            item(key = "ess") { Section("Esenciales de tus artistas", "Lo mejor de quien más escuchas") { CoverRow(essentials, "ESENCIALES", compact, nameOf = { it.title }, onPlayMix) } }
            item(key = "rad") { Section("Radios para ti", "Empiezan por algo tuyo y siguen con música parecida") { CoverRow(radios, "RADIO", compact, nameOf = { it.title }, onPlayMix) } }
            week(extras, onPlayWeek)
            feed.discover?.let { d -> item(key = "disc") { Box(Modifier.padding(top = 20.dp, bottom = 8.dp)) { DiscoverRowCard(d, compact) { onPlayMix(d) } } } }
            item(key = "forg") { Section("Favoritos olvidados", "Las ponías mucho y llevan tiempo sin sonar") { SongCoverRow(feed.forgottenFavorites, compact) { onPlaySongs(feed.forgottenFavorites, it) } } }
        }
        12 -> {
            val made = listOfNotNull(feed.discover) + mixes
            item(key = "made") { Section("Hecho para ti", null, arrow = true) { BigCarousel(made, compact, onPlayMix) } }
            item(key = "nfy") { Section("Novedades para ti", null, arrow = true) { TwoRowAlbums(feed.newForYou, compact, onAlbum) } }
            item(key = "ess") { Section("Esenciales de tus artistas", null, arrow = true) { CoverRow(essentials, "ESENCIALES", compact, nameOf = { it.title }, onPlayMix, plainCover = true) } }
            item(key = "rad") { Section("Radios para ti", null, arrow = true) { RoundRow(radios, radioRound, compact, onPlayMix) } }
            week(extras, onPlayWeek, arrow = true)
            item(key = "forg") { Section("Favoritos olvidados", null, arrow = true) { SongPages(feed.forgottenFavorites, compact) { onPlaySongs(feed.forgottenFavorites, it) } } }
        }
        else -> {
            item(key = "mixes") { Section("Tus mezclas", "Una por cada estilo que escuchas", small = true) { MosaicRow(mixes, compact, onPlayMix) } }
            item(key = "nfy") { Section("Novedades para ti", "Lo último de tus artistas", small = true) { WideRows(feed.newForYou.map { SmartMix(it.id, it.title, it.artistLine, MixSource.Songs(emptyList()), listOfNotNull(it.artwork)) }, emptyMap(), compact) { m -> onAlbum(m.key) } } }
            item(key = "ess") { Section("Esenciales de tus artistas", "Sus mejores canciones, listas para poner", small = true) { RoundRow(essentials, essentials.associate { it.key to true }, compact, onPlayMix, label = "Esenciales") } }
            item(key = "rad") { Section("Radios para ti", "Empiezan por algo tuyo y siguen con música parecida", small = true) { WideRows(radios, radioRound, compact, onPlayMix) } }
            week(extras, onPlayWeek, small = true)
            feed.discover?.let { d -> item(key = "disc") { Box(Modifier.padding(top = 20.dp, bottom = 8.dp)) { DiscoverRowCard(d, compact) { onPlayMix(d) } } } }
            item(key = "forg") { Section("Favoritos olvidados", "Las ponías mucho y llevan tiempo sin sonar", small = true) { SongPages(feed.forgottenFavorites, compact) { onPlaySongs(feed.forgottenFavorites, it) } } }
        }
    }
    extras.onThisDay?.let { day ->
        item(key = "otd") { Section("Un día como hoy", null, arrow = look == 12, small = look == 13) { com.rubengb.kalena.ui.material.MaterialOnThisDay(day) { onAlbum(day.albumId) } } }
    }
    if (stations.isNotEmpty()) item(key = "stations") { Section("Tus emisoras", null, arrow = look == 12, small = look == 13) { com.rubengb.kalena.ui.material.MaterialStationsRow(stations, onStation) } }
}

private fun LazyListScope.week(extras: MaterialHomeExtras, onPlayWeek: (Int) -> Unit, arrow: Boolean = false, small: Boolean = false) {
    if (extras.week.isEmpty()) return
    item(key = "week") { Section("Tu semana", if (arrow) null else "Lo que más has escuchado estos siete días", arrow = arrow, small = small) { com.rubengb.kalena.ui.material.MaterialWeekList(extras.week, onPlayWeek) } }
}

/** A section: its heading (11: title and a line under it; 12: Apple's, an arrow beside; 13: a small label over the title). */
@Composable
private fun Section(title: String, subtitle: String?, arrow: Boolean = false, small: Boolean = false, content: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(bottom = 8.dp)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (small) 18.dp else 22.dp, bottom = 12.dp).semantics(mergeDescendants = true) { heading() }) {
            if (small && subtitle != null) Text(subtitle.uppercase(), style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.8.sp, fontWeight = FontWeight(600)), color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = if (arrow) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(750)) else MaterialTheme.typography.titleLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (arrow) MSym("chevron_right", tint = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 2.dp))
            }
            if (!small && subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        content()
    }
}

/** A cover of its own: the picture, and over its foot a dark band with what it is and its name (Spotify's Daily Mix). */
@Composable
private fun OwnCover(art: ArtworkRef?, label: String, name: String, side: Dp, round: Boolean = false) {
    Box(Modifier.size(side).clip(RoundedCornerShape(12.dp))) {
        if (round) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
            Artwork(art, contentDescription = null, modifier = Modifier.align(Alignment.TopCenter).padding(top = side * 0.08f).size(side * 0.56f), size = ArtSize.MEDIUM, shape = CircleShape, placeholderIcon = Icons.Rounded.Person, monogram = name)
        } else Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.Album, monogram = name)
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Color.Black.copy(alpha = 0.62f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)), color = Color.White.copy(alpha = 0.78f))
            Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(750)), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun coverSide(compact: Boolean) = if (compact) 160.dp else 176.dp

/** A row of covers with their texts under them, no box round them (11; 12's «Esenciales» with the plain picture). */
@Composable
private fun CoverRow(items: List<SmartMix>, label: String, compact: Boolean, nameOf: (SmartMix) -> String, onPlay: (SmartMix) -> Unit, plainCover: Boolean = false) {
    val side = coverSide(compact)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(items.size, key = { items[it].key }) { i ->
            val m = items[i]
            Column(Modifier.width(side).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onPlay(m) }) {
                if (plainCover) Box(Modifier.size(side)) {
                    Artwork(m.covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(12.dp), placeholderIcon = Icons.Rounded.Person, monogram = m.title)
                } else OwnCover(m.covers.firstOrNull(), label, nameOf(m), side)
                Text(if (plainCover) m.title else m.subtitle, style = if (plainCover) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, color = if (plainCover) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
                if (plainCover) Text(m.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
            }
        }
    }
}

@Composable
private fun AlbumRow(albums: List<Album>, compact: Boolean, onAlbum: (String) -> Unit) {
    val side = coverSide(compact)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(albums.size, key = { "al" + albums[it].id }) { i ->
            val a = albums[i]
            Column(Modifier.width(side).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onAlbum(a.id) }) {
                Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(side), size = ArtSize.MEDIUM, shape = RoundedCornerShape(12.dp), placeholderIcon = Icons.Rounded.Album)
                Text(a.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
                Text(a.artistLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
            }
        }
    }
}

@Composable
private fun SongCoverRow(songs: List<Song>, compact: Boolean, onPlay: (Int) -> Unit) =
    AlbumRow(songs.map { Album(it.id, it.title, it.artists, null, null, null, it.artwork, false, null) }, compact) { id -> onPlay(songs.indexOfFirst { it.id == id }) }

/** 11 and 13: «Descubre» as one card across: its four covers in a square, what it is beside them. */
@Composable
private fun DiscoverRowCard(mix: SmartMix, compact: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val side = if (compact) 104.dp else 152.dp
        Column(Modifier.size(side).clip(RoundedCornerShape(12.dp))) {
            for (r in 0 until 2) Row(Modifier.weight(1f)) {
                for (c in 0 until 2) Artwork(mix.covers.getOrNull(r * 2 + c), contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text("HECHO PARA TI", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)), color = scheme.primary)
            Text(mix.title, style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge).copy(fontWeight = FontWeight(750)), color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            Text(mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(52.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
            MSym("play_arrow", tint = scheme.onPrimary, fill = true)
        }
    }
}

/** 12: «Hecho para ti», big cards (the picture above, its name on a dark foot), one and a bit across the phone. */
@Composable
private fun BigCarousel(items: List<SmartMix>, compact: Boolean, onPlay: (SmartMix) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = if (compact) maxWidth - 72.dp else 320.dp
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items.size, key = { "big" + items[it].key }) { i ->
                val m = items[i]
                Box(Modifier.width(w).height(w * 1.18f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onPlay(m) }) {
                    if (m.covers.size >= 4) Column(Modifier.fillMaxSize()) {
                        for (r in 0 until 2) Row(Modifier.weight(1f)) {
                            for (c in 0 until 2) Artwork(m.covers[r * 2 + c], contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
                        }
                    } else Artwork(m.covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.Album)
                    Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
                    Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                        Text(if (m.source is MixSource.Songs) "PARA DESCUBRIR" else "MEZCLA", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)), color = Color.White.copy(alpha = 0.8f))
                        Text(m.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight(750)), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(m.subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** 12: two rows of smaller covers sliding together. */
@Composable
private fun TwoRowAlbums(albums: List<Album>, compact: Boolean, onAlbum: (String) -> Unit) {
    val side = if (compact) 132.dp else 150.dp
    LazyHorizontalGrid(GridCells.Fixed(2), Modifier.fillMaxWidth().height(side * 2 + 110.dp), contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(albums.size, key = { "tr" + albums[it].id }) { i ->
            val a = albums[i]
            Column(Modifier.width(side).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { onAlbum(a.id) }) {
                Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(side), size = ArtSize.MEDIUM, shape = RoundedCornerShape(10.dp), placeholderIcon = Icons.Rounded.Album)
                Text(a.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                Text(a.artistLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 12's radios and 13's «Esenciales»: round pictures with the name and what it is under them. */
@Composable
private fun RoundRow(items: List<SmartMix>, round: Map<String, Boolean>, compact: Boolean, onPlay: (SmartMix) -> Unit, label: String = "Radio") {
    val side = if (compact) 128.dp else 144.dp
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(items.size, key = { "rr" + items[it].key }) { i ->
            val m = items[i]
            Column(Modifier.width(side).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onPlay(m) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    Artwork(m.covers.firstOrNull(), contentDescription = null, modifier = Modifier.size(side), size = ArtSize.MEDIUM, shape = if (round[m.key] == true) CircleShape else RoundedCornerShape(16.dp), placeholderIcon = Icons.Rounded.Person, monogram = m.title)
                    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight(700)), color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                Text(m.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                Text(m.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** 13: the mixes as their four covers in a square, the name and who is in it under it, no box. */
@Composable
private fun MosaicRow(items: List<SmartMix>, compact: Boolean, onPlay: (SmartMix) -> Unit) {
    val side = coverSide(compact)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(items.size, key = { "mo" + items[it].key }) { i ->
            val m = items[i]
            Column(Modifier.width(side).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onPlay(m) }) {
                Column(Modifier.size(side).clip(RoundedCornerShape(12.dp))) {
                    for (r in 0 until 2) Row(Modifier.weight(1f)) {
                        for (c in 0 until 2) Artwork(m.covers.getOrNull(r * 2 + c), contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp))
                    }
                }
                Text(m.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
                Text(m.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
            }
        }
    }
}

/** 13: two rows of wide entries, the picture small and the name beside it. */
@Composable
private fun WideRows(items: List<SmartMix>, round: Map<String, Boolean>, compact: Boolean, onPlay: (SmartMix) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = if (compact) maxWidth - 64.dp else 320.dp
        LazyHorizontalGrid(GridCells.Fixed(2), Modifier.fillMaxWidth().height(64.dp * 2 + 12.dp), contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items.size, key = { "wr" + items[it].key }) { i ->
                val m = items[i]
                Row(Modifier.width(w).height(64.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onPlay(m) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Artwork(m.covers.firstOrNull(), contentDescription = null, modifier = Modifier.size(64.dp), size = ArtSize.SMALL, shape = if (round[m.key] == true) CircleShape else RoundedCornerShape(10.dp), placeholderIcon = Icons.Rounded.Album, monogram = m.title)
                    Column(Modifier.weight(1f)) {
                        Text(m.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(m.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** 12 and 13: songs as a list, four to a page, pages side by side. */
@Composable
private fun SongPages(songs: List<Song>, compact: Boolean, onPlay: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = if (compact) maxWidth - 64.dp else 380.dp
        val pages = songs.indices.chunked(4)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(pages.size, key = { "sp$it" }) { p ->
                Column(Modifier.width(w), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    pages[p].forEach { i ->
                        val s = songs[i]
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { onPlay(i) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.artistLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
