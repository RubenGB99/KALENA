package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.identify.dayGroup
import com.rubengb.kalena.ui.identify.historyLookups
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import kotlinx.coroutines.sync.withPermit

/** Where a song's window grows from: the button that found it or the cover touched. [corner]: of its side, 0.5 = round. */
class GrowFrom(val rect: Rect, val corner: Float)

/** Whole, also what is scrolled out of sight. */
internal fun LayoutCoordinates.wholeInWindow(): Rect = Rect(positionInWindow(), Size(size.width.toFloat(), size.height.toFloat()))

/**
 * What has been identified, in Material (3.13.5; Rubén, 24-dic: a change «que pegue bien» with the
 * song's window): no box around, rows as Biblioteca's «Todo», one touch opens the song's window,
 * which grows from its cover. The ✓ of what is in the library goes by the artist.
 */
@Composable
fun MaterialIdentified(items: List<IdentifyHistory.Item>, onOpen: (IdentifyHistory.Item, GrowFrom?) -> Unit, onPlay: (Song) -> Unit, onAlbum: (String) -> Unit, onRemove: (IdentifyHistory.Item) -> Unit, onClear: () -> Unit) {
    val s = MaterialTheme.colorScheme
    var confirm by remember { mutableStateOf(false) }
    val today = remember { java.time.LocalDate.now() }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Identificadas", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(700)), color = s.onSurface)
            TextButton("Borrar", s.onSurfaceVariant) { confirm = true }
        }
        var day: String? = null
        items.forEachIndexed { i, item ->
            val d = dayGroup(item.time, today)
            if (d != day) {
                day = d
                Text(d, style = MaterialTheme.typography.titleSmall, color = s.onSurfaceVariant, modifier = Modifier.padding(top = if (i == 0) 4.dp else 16.dp, bottom = 4.dp).semantics { heading() })
            }
            key(item.time, item.title) { IdentifiedSong(item, onOpen, onPlay, onAlbum, onRemove) }
        }
    }
    if (confirm) ConfirmDialog(
        title = "Borrar historial", message = "Se borrarán todas las canciones identificadas de este dispositivo.",
        confirmLabel = "Borrar", onConfirm = onClear, onDismiss = { confirm = false },
    )
}

@Composable
private fun IdentifiedSong(item: IdentifyHistory.Item, onOpen: (IdentifyHistory.Item, GrowFrom?) -> Unit, onPlay: (Song) -> Unit, onAlbum: (String) -> Unit, onRemove: (IdentifyHistory.Item) -> Unit) {
    val s = MaterialTheme.colorScheme
    val container = LocalAppContainer.current
    val key = item.title + "|" + item.artist
    val yours = libraryMatches[key]
    // Asked again when the library changes and when Jellyfin is back; three at a time (up to 200 songs).
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    LaunchedEffect(key, libraryRound.intValue, (connection as? com.rubengb.kalena.data.network.ConnectionState.Connected)?.generation) {
        historyLookups.withPermit { askLibrary(container, item.title, item.artist, item.album) }
    }
    // Only when Jellyfin has answered: asking, or without connection, it says nothing.
    val missing = yours == null && key in libraryMatches
    // With big letters there is no room beside the title: under the artist.
    val below = missing && androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.2f
    val cover = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var menu by remember { mutableStateOf(false) }
    // (8 outwards: the covers stand in line with the titles, the touch reaches a little further.)
    Row(
        Modifier.layoutOutwards(8.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClickLabel = "Ver canción") { onOpen(item, cover[0]?.takeIf { it.isAttached }?.let { GrowFrom(it.wholeInWindow(), 0.22f) }) }.padding(start = 8.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(64.dp).onGloballyPositioned { cover[0] = it }.clip(RoundedCornerShape(14.dp)).background(s.surfaceContainerHigh), contentAlignment = Alignment.Center) {
            MSym("music_note", size = 26.dp, tint = s.onSurfaceVariant)
            if (item.artworkUrl != null) coil3.compose.AsyncImage(item.artworkUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 4.dp)) {
            Text(item.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(600), fontSize = 17.sp), color = s.onSurface, maxLines = if (missing) 2 else 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (yours != null) MSym("check_circle", Modifier.semantics { contentDescription = "En tu biblioteca" }, size = 16.dp, fill = true, tint = s.primary)
                Text(item.artist, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (below) Text("No la tienes", style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1)
        }
        if (missing && !below) Text(
            "No la tienes", style = MaterialTheme.typography.labelMedium, color = s.onSurfaceVariant, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(s.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 7.dp),
        )
        Box {
            IconButton48("more_vert", "Opciones de ${item.title}") { menu = true }
            MaterialMenu(menu, { menu = false }, look = MenuLook.GROUPED, entries = listOfNotNull(
                yours?.let { MenuEntry("play_arrow", "Reproducir") { onPlay(it) } },
                yours?.albumId?.let { MenuEntry("album", "Ver álbum") { onAlbum(it) } },
                MenuEntry("delete", "Quitar de la lista") { onRemove(item) },
            ))
        }
    }
}

private fun Modifier.layoutOutwards(by: androidx.compose.ui.unit.Dp) = layout { m, c ->
    val o = by.roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + 2 * o, maxWidth = c.maxWidth + 2 * o))
    layout(c.maxWidth, p.height) { p.place(-o, 0) }
}
