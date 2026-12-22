package com.rubengb.kalena.ui.material

import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What Inicio in style Material shows under «Mezclas del día» that is worked out from Kalena's own
 * listening history (prototype of 2-nov): «Tu semana» (the five songs heard most the last seven
 * days) and «Un día como hoy» (the album heard most on this date in an earlier year).
 */
object HomeDay {
    /** «Un día como hoy»: an album and the year it was heard. */
    data class OnThisDay(val albumId: String, val album: String, val artist: String, val art: ArtworkRef?, val year: Int)

    /** Ids of the five songs heard most the last 7 days (ties: the one heard last first). */
    fun week(plays: List<ListeningLog.Play>, now: Long): List<String> {
        val from = now - 7L * 24 * 3600 * 1000
        return plays.filter { it.t in from..now }
            .groupBy { it.id }
            .entries
            .sortedWith(compareByDescending<Map.Entry<String, List<ListeningLog.Play>>> { it.value.size }.thenByDescending { e -> e.value.maxOf { it.t } })
            .take(5)
            .map { it.key }
    }

    /** The album heard longest on [today]'s day and month in an earlier year (the latest such year). */
    fun onThisDay(plays: List<ListeningLog.Play>, today: LocalDate, zone: ZoneId): OnThisDay? {
        val same = plays.filter { p ->
            val d = Instant.ofEpochMilli(p.t).atZone(zone).toLocalDate()
            d.year < today.year && d.monthValue == today.monthValue && d.dayOfMonth == today.dayOfMonth && p.albumId != null
        }
        if (same.isEmpty()) return null
        val year = same.maxOf { Instant.ofEpochMilli(it.t).atZone(zone).year }
        val ofYear = same.filter { Instant.ofEpochMilli(it.t).atZone(zone).year == year }
        val best = ofYear.groupBy { it.albumId!! }.maxByOrNull { e -> e.value.sumOf { it.ms } } ?: return null
        val p = best.value.first()
        return OnThisDay(best.key, p.album ?: p.title, p.artists.firstOrNull().orEmpty(), p.art, year)
    }

    /** The artist of the day: the same one all day, a different one each day. */
    fun <T> ofTheDay(candidates: List<T>, today: LocalDate): T? =
        if (candidates.isEmpty()) null else candidates[Math.floorMod(today.toEpochDay(), candidates.size.toLong()).toInt()]
}

/**
 * A shelf's heading (prototype `.shelf-head`: 20 above, 12 below, title-l 620). [action]: a text
 * button at its end («Ver todo», 3.3.0 as Galaxy's «Tus playlists»).
 */
@Composable
fun MaterialShelfHead(title: String, action: String? = null, onAction: () -> Unit = {}) {
    if (homeTrial == 2 && action == null) {
        // B «Revista»: the heading big, with what it is under it.
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 14.dp).semantics(mergeDescendants = true) { heading() }) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize * 1.3f, lineHeight = MaterialTheme.typography.titleLarge.lineHeight * 1.25f), color = MaterialTheme.colorScheme.onSurface)
            shelfSubtitle(title)?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)) }
        }
        return
    }
    if (action == null) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp).semantics { heading() },
        )
        return
    }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(action, MaterialTheme.colorScheme.primary, compact = true, onClick = onAction)
    }
}

/**
 * PROPUESTA DE INICIO (22-dic, Rubén: «sí» a rediseñar las pantallas con la marca, empezando por
 * Inicio): 0 como ahora, 1 «Portadas protagonistas», 2 «Revista»; «más ejemplos, no me convencen
 * esos»: 3 «Cuadrícula», 4 «Mezclas en grande», 5 «Dos filas», 6 «Carteles». Solo para las capturas;
 * se quita al elegir.
 */
var homeTrial = 0

/** B «Revista»: what each shelf is, under its heading. */
private fun shelfSubtitle(title: String): String? = when {
    title == "Mezclas del día" -> "Hechas para ti con tu biblioteca"
    title == "Tu semana" -> "Lo que más has escuchado estos siete días"
    title == "Nuevo en tu biblioteca" -> "Lo último que ha llegado a tu servidor"
    title == "Un día como hoy" -> "Lo que escuchabas en esta fecha"
    title == "Artista del día" -> "Alguien a quien volver hoy"
    title == "Redescubre" -> "Álbumes que hace tiempo que no suenan"
    title == "Sin estrenar" -> "Todavía no los has escuchado"
    else -> null
}

/** The prototype's album card: 148 wide, cover 16 corners, title-m 14/20 and the artist. */
@Composable
fun MaterialAlbumCard(title: String, subtitle: String?, art: ArtworkRef?, collection: com.rubengb.kalena.ui.components.CollectionRef? = null, onClick: () -> Unit) {
    // 3.8.10 (Rubén, 21-dic): held, the album's (playlist's) menu.
    val menu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
    val longClick: (() -> Unit)? = if (collection != null && menu != null) ({ menu(collection) }) else null
    if (homeTrial == 6) {
        // F «Carteles»: the name written over the cover's foot, as a poster.
        Box(
            Modifier.then(com.rubengb.kalena.ui.navigation.cardShellOrNot()).size(176.dp).clip(RoundedCornerShape(24.dp))
                .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = longClick, onLongClickLabel = if (longClick != null) "Más opciones" else null).semantics(mergeDescendants = true) {},
        ) {
            Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(24.dp), placeholderIcon = Icons.Rounded.Album)
            Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.5f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f))))
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750)), color = androidx.compose.ui.graphics.Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        return
    }
    if (homeTrial == 1 || homeTrial == 2 || homeTrial == 4) {
        // A «Portadas protagonistas» (196) and B «Revista» (156): the cover alone, no box round it, the name under it.
        val side = if (homeTrial == 1) 196.dp else if (homeTrial == 4) 164.dp else 156.dp
        Column(
            Modifier.then(com.rubengb.kalena.ui.navigation.cardShellOrNot()).width(side).clip(RoundedCornerShape(20.dp))
                .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = longClick, onLongClickLabel = if (longClick != null) "Más opciones" else null).padding(bottom = 10.dp).semantics(mergeDescendants = true) {},
        ) {
            Artwork(art, contentDescription = null, modifier = Modifier.size(side), size = ArtSize.MEDIUM, shape = RoundedCornerShape(if (homeTrial == 1) 22.dp else 16.dp), placeholderIcon = Icons.Rounded.Album)
            Text(title, style = (if (homeTrial == 1) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall).copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 10.dp))
            Text(subtitle ?: " ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
        }
        return
    }
    // The new Material (Rubén, 16-nov): the cover inside a card of its own colour, its name under it.
    val tint = rememberCardTint(art, amount = 0.70f)
    Column(
        // The whole card travels with its cover when its page opens or goes back (3.3.3).
        Modifier.then(com.rubengb.kalena.ui.navigation.cardShellOrNot()).width(164.dp).clip(RoundedCornerShape(24.dp)).background(tint)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = longClick, onLongClickLabel = if (longClick != null) "Más opciones" else null).padding(8.dp).semantics(mergeDescendants = true) {},
    ) {
        Artwork(art, contentDescription = null, modifier = Modifier.size(148.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp), placeholderIcon = Icons.Rounded.Album)
        Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(650)), color = onCard(tint), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
        Text(subtitle ?: " ", style = MaterialTheme.typography.bodyMedium, color = onCard(tint, variant = true), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp))
    }
}

/** A row of the prototype's album cards (16 at the sides, 8 between). */
fun LazyListScope.materialAlbumShelf(key: String, title: String, albums: List<Album>, onOpen: (Album) -> Unit) {
    if (albums.isEmpty()) return
    if (homeTrial == 3) {
        // C «Cuadrícula»: the first ones in a grid of big covers (2 across on the phone), «Ver todo» beside.
        item(key = key) {
            Column(Modifier.padding(bottom = 8.dp)) {
                MaterialShelfHead(title, action = "Ver todo", onAction = {})
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    val across = ((maxWidth + 12.dp) / 180.dp).toInt().coerceIn(2, 6)
                    val cell = (maxWidth - 12.dp * (across - 1)) / across
                    val shown = albums.take(if (across == 2) 4 else across)
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        shown.chunked(across).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                rowItems.forEach { a ->
                                    Column(Modifier.width(cell).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onOpen(a) }.padding(bottom = 8.dp)) {
                                        Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(cell), size = ArtSize.MEDIUM, shape = RoundedCornerShape(20.dp), placeholderIcon = Icons.Rounded.Album)
                                        Text(a.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 8.dp))
                                        Text(a.artistLine.ifBlank { " " }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        return
    }
    if (homeTrial == 5) {
        // E «Dos filas»: two rows of smaller covers sliding together (Apple Music's way).
        item(key = key) {
            Column(Modifier.padding(bottom = 8.dp)) {
                MaterialShelfHead(title)
                androidx.compose.foundation.lazy.grid.LazyHorizontalGrid(
                    androidx.compose.foundation.lazy.grid.GridCells.Fixed(2),
                    Modifier.fillMaxWidth().height(390.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(albums.size, key = { key + albums[it].id }) { i ->
                        val a = albums[i]
                        Column(Modifier.width(136.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onOpen(a) }) {
                            Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(136.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(16.dp), placeholderIcon = Icons.Rounded.Album)
                            Text(a.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 6.dp))
                            Text(a.artistLine.ifBlank { " " }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                        }
                    }
                }
            }
        }
        return
    }
    item(key = key) {
        Column(Modifier.padding(bottom = 8.dp)) {
            MaterialShelfHead(title)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(albums, key = { key + it.id }) { a -> MaterialAlbumCard(a.title, a.artistLine.ifBlank { null }, a.artwork, a.asCollectionRef()) { onOpen(a) } }
            }
        }
    }
}

/** «Tu semana»: numbered rows (number 20 wide, cover 48 with 8 corners, title body-l). */
@Composable
fun MaterialWeekList(songs: List<Song>, onPlay: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    if (homeTrial == 1) {
        // A: the five as big covers, the place in big figures over each one's corner.
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(songs.size, key = { "wk" + songs[it].id }) { i ->
                val s = songs[i]
                Column(Modifier.width(196.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onPlay(i) }.padding(bottom = 10.dp).semantics(mergeDescendants = true) {}) {
                    Box {
                        Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(196.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(22.dp))
                        Box(Modifier.matchParentSize().clip(RoundedCornerShape(22.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(0.55f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f))))
                        Text("${i + 1}", style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.displaySmall.fontSize * 1.6f, lineHeight = MaterialTheme.typography.displaySmall.lineHeight * 1.4f), color = androidx.compose.ui.graphics.Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 4.dp))
                    }
                    Text(s.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 10.dp))
                    Text(s.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp))
                }
            }
        }
        return
    }
    if (homeTrial == 2) {
        // B: a list with big figures, no box, a line between.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            val columns = ((maxWidth - 8.dp) / 340.dp).toInt().coerceIn(1, 3).coerceAtMost(songs.size.coerceAtLeast(1))
            val perColumn = (songs.size + columns - 1) / columns
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                for (c in 0 until columns) Column(Modifier.weight(1f)) {
                    for (i in c * perColumn until minOf(songs.size, (c + 1) * perColumn)) {
                        val s = songs[i]
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onPlay(i) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("${i + 1}", style = MaterialTheme.typography.displaySmall, color = scheme.primary, modifier = Modifier.width(48.dp))
                            Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(60.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(s.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (i < minOf(songs.size, (c + 1) * perColumn) - 1) Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant))
                    }
                }
            }
        }
        return
    }
    // The new Material: the five in one container (Expressive's grouped list), big numbers in colour.
    // Wide (a tablet, Jorge 16-nov: «esa parte vacía»): in columns of at least 340, read down
    // (1-2-3 | 4-5), so the container is never a strip of empty colour beside short titles.
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val columns = ((maxWidth - 8.dp) / 340.dp).toInt().coerceIn(1, 3).coerceAtMost(songs.size.coerceAtLeast(1))
        val perColumn = (songs.size + columns - 1) / columns
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainer).padding(vertical = 6.dp, horizontal = 4.dp)) {
            for (c in 0 until columns) {
                Column(Modifier.weight(1f)) {
                    for (i in c * perColumn until minOf(songs.size, (c + 1) * perColumn)) WeekRow(i, songs[i], onPlay)
                }
            }
        }
    }
}

@Composable
private fun WeekRow(i: Int, s: Song, onPlay: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // A long press opens the song's menu (anchored at the row's end).
    var open by remember { mutableStateOf(false) }
    val menu = rememberSongMenu(s)
    menu.dialogs()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).songRowClicks(onPlay = { onPlay(i) }, onMenu = { open = true }).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("${i + 1}", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750)), color = scheme.primary, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
        Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(52.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(14.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box { MaterialMenu(open, { open = false }, menu.entries, look = MenuLook.GROUPED) }
    }
}

/** «Un día como hoy»: a 28-corner card, the cover 72 with 16 corners, title-m and the artist. */
@Composable
fun MaterialOnThisDay(day: HomeDay.OnThisDay, onOpen: () -> Unit) {
    if (homeTrial == 1) {
        HeroCard(day.art, null, "${day.year}", day.album, day.artist, "${day.album}, de ${day.artist}. Lo escuchaste un día como hoy de ${day.year}", onOpen)
        return
    }
    // The new Material: a big card of the album's colour, its cover large and the year in a tag.
    val tint = rememberCardTint(day.art, amount = 0.85f)
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(tint, scheme.surfaceContainer)))
            .clickable(role = Role.Button, onClick = onOpen).padding(14.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${day.album}, de ${day.artist}. Lo escuchaste un día como hoy de ${day.year}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Artwork(day.art, contentDescription = null, modifier = Modifier.size(112.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(22.dp), placeholderIcon = Icons.Rounded.Album)
        Column(Modifier.weight(1f)) {
            Text(
                "${day.year}", style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onPrimaryContainer,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(scheme.primaryContainer).padding(horizontal = 10.dp, vertical = 3.dp),
            )
            Text(day.album, style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750)), color = onCard(tint), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            Text(day.artist, style = MaterialTheme.typography.bodyMedium, color = onCard(tint, variant = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** «Artista del día»: a 28-corner card, the photo 88 cut as a 9-lobe cookie, the name title-l. */
@Composable
fun MaterialArtistOfDay(artist: Artist, onOpen: () -> Unit) {
    if (homeTrial == 1) {
        HeroCard(artist.artwork ?: com.rubengb.kalena.domain.model.ArtworkRef(artist.id, null), artist.name, null, artist.name, "Artista", artist.name, onOpen)
        return
    }
    val scheme = MaterialTheme.colorScheme
    val tint = rememberCardTint(artist.artwork, amount = 0.85f)
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(scheme.surfaceContainer, tint)))
            .clickable(role = Role.Button, onClick = onOpen).padding(16.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // With no picture in Jellyfin it still says where it is (its initials stand in), so the artist's
        // page opens out of it and goes back into it as the prototype's (`openArtist(spot)`).
        Artwork(artist.artwork ?: com.rubengb.kalena.domain.model.ArtworkRef(artist.id, null), contentDescription = null, modifier = Modifier.size(112.dp), size = ArtSize.MEDIUM, shape = CookieShape, placeholderIcon = Icons.Rounded.Person, monogram = artist.name)
        Text(artist.name, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(750)), color = onCard(tint), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

/** D «Mezclas en grande»: a mix across the page, its four covers big and its name over them. */
@Composable
fun MixHeroCard(mix: com.rubengb.kalena.data.repository.SmartMix, width: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.width(width).height(width * 0.78f).clip(RoundedCornerShape(32.dp)).clickable(role = Role.Button, onClickLabel = "Reproducir mezcla", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}. ${mix.subtitle}" },
    ) {
        val covers = mix.covers
        Row(Modifier.fillMaxSize()) {
            for (c in 0 until 2) Column(Modifier.weight(1f)) {
                for (r in 0 until 2) Artwork(covers.getOrNull(r * 2 + c), contentDescription = null, modifier = Modifier.weight(1f).fillMaxWidth(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp))
            }
        }
        Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.35f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.8f))))
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(mix.title, style = if (width < 380.dp) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall, color = androidx.compose.ui.graphics.Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(mix.subtitle, style = MaterialTheme.typography.bodyMedium, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                MSym("play_arrow", tint = MaterialTheme.colorScheme.onPrimary, fill = true)
            }
        }
    }
}

/** A «Portadas protagonistas»: the picture across the page (up to 560 wide), its name big over its foot. */
@Composable
private fun HeroCard(art: ArtworkRef?, monogram: String?, tag: String?, title: String, subtitle: String, description: String, onOpen: () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        val w = minOf(maxWidth, 560.dp)
        Box(
            Modifier.width(w).height(w * 0.8f).clip(RoundedCornerShape(32.dp)).clickable(role = Role.Button, onClick = onOpen)
                .semantics(mergeDescendants = true) { contentDescription = description },
        ) {
            Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(32.dp), placeholderIcon = Icons.Rounded.Album, monogram = monogram)
            Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0.45f to androidx.compose.ui.graphics.Color.Transparent, 1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.75f))))
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                if (tag != null) Text(tag, style = MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 3.dp))
                Text(title, style = MaterialTheme.typography.displaySmall, color = androidx.compose.ui.graphics.Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                Text(subtitle, style = MaterialTheme.typography.titleMedium, color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** «Tus emisoras»: round logos of 88 (104 wide each) with the name under them. */
@Composable
fun MaterialStationsRow(stations: List<RadioStation>, onPlay: (RadioStation) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(stations, key = { "st" + it.uuid }) { s ->
            Column(
                Modifier.width(104.dp).clickable(role = Role.Button, onClickLabel = "Escuchar") { onPlay(s) }.semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.size(88.dp), size = ArtSize.SMALL, shape = CircleShape, placeholderIcon = Icons.Rounded.Radio, iconBehind = false)
                Text(s.shownName, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** A row of artists (3.3.0, Galaxy's «Artistas recientes»): round photos of 120 with the name under them. */
fun LazyListScope.materialArtistShelf(key: String, title: String, artists: List<Artist>, onOpen: (Artist) -> Unit) {
    if (artists.isEmpty()) return
    item(key = key) {
        val scheme = MaterialTheme.colorScheme
        Column(Modifier.padding(bottom = 8.dp)) {
            MaterialShelfHead(title)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(artists, key = { key + it.id }) { a ->
                    val artistMenu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
                    Column(
                        Modifier.width(128.dp).clip(RoundedCornerShape(20.dp))
                            .combinedClickable(role = Role.Button, onClick = { onOpen(a) }, onLongClick = artistMenu?.let { m -> { m(a.asCollectionRef()) } }, onLongClickLabel = "Más opciones")
                            .padding(vertical = 4.dp).semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Artwork(a.artwork ?: ArtworkRef(a.id, null), contentDescription = null, modifier = Modifier.size(120.dp), size = ArtSize.MEDIUM, shape = CircleShape, placeholderIcon = Icons.Rounded.Person, monogram = a.name)
                        Text(a.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp))
                    }
                }
            }
        }
    }
}

/**
 * A row of songs (3.3.0, Galaxy's «Lo que más escuchas», «Canciones recientes» and favourite songs):
 * the album card's look; a tap plays them from that one, a long press opens its menu.
 */
fun LazyListScope.materialSongShelf(key: String, title: String?, songs: List<Song>, onPlay: (Int) -> Unit) {
    if (songs.isEmpty()) return
    item(key = key) {
        Column(Modifier.padding(bottom = 8.dp)) {
            if (title != null) MaterialShelfHead(title)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(songs.size, key = { key + songs[it].id }) { i -> MaterialSongCard(songs[i]) { onPlay(i) } }
            }
        }
    }
}

@Composable
private fun MaterialSongCard(s: Song, onPlay: () -> Unit) {
    val tint = rememberCardTint(s.artwork, amount = 0.70f)
    var open by remember { mutableStateOf(false) }
    val menu = rememberSongMenu(s)
    menu.dialogs()
    Box {
        Column(
            // The whole card travels with its cover when its page opens or goes back (3.3.3).
        Modifier.then(com.rubengb.kalena.ui.navigation.cardShellOrNot()).width(164.dp).clip(RoundedCornerShape(24.dp)).background(tint)
                .songRowClicks(onPlay = onPlay, onMenu = { open = true }).padding(8.dp),
        ) {
            Artwork(s.artwork, contentDescription = null, modifier = Modifier.size(148.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp))
            Text(s.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(650)), color = onCard(tint), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
            Text(s.artistLine.ifBlank { " " }, style = MaterialTheme.typography.bodyMedium, color = onCard(tint, variant = true), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp))
        }
        MaterialMenu(open, { open = false }, menu.entries, look = MenuLook.GROUPED)
    }
}

/**
 * The way into Kalena Recap in Material (3.3.0, Galaxy has it at the top of Inicio): from 1
 * December to 15 January and with listening that year, a card under the mixes (never above Inicio's
 * pills, Rubén 15-nov) with the Recap's ring and what it is.
 */
@Composable
fun MaterialRecapEntry() {
    val year = com.rubengb.kalena.ui.recap.rememberRecapYear() ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainer)
            .clickable(role = Role.Button, onClickLabel = "Abrir") { context.startActivity(com.rubengb.kalena.ui.recap.RecapActivity.intent(context, year)) }
            .padding(12.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        com.rubengb.kalena.ui.recap.RecapHomeIcon()
        Column(Modifier.weight(1f)) {
            Text("Kalena Recap $year", style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onSurface)
            Text("Tu año en música, listo para ver", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        MSym("chevron_right", tint = scheme.onSurfaceVariant)
    }
}

private fun Album.asCollectionRef() = com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.ALBUM, id, title, artistLine.ifBlank { null }, artwork, artists.firstOrNull()?.id)
private fun Artist.asCollectionRef() = com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.ARTIST, id, name, null, artwork)
