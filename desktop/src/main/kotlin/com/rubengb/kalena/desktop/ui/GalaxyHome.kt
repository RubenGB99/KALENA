package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.HorizontalScrollbar
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.LibraryTab
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Album
import com.rubengb.kalena.desktop.data.Artist
import com.rubengb.kalena.desktop.data.LibrarySort
import com.rubengb.kalena.desktop.data.Playlist
import com.rubengb.kalena.desktop.data.LibraryRow
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip

/** The size of the covers in «Biblioteca»'s rows and the room between them (the design's). */
private val HOME_COVER = 168.dp
private val HOME_GAP = 20.dp

/** How many artists and albums each row shows (Jorge: the first seven, as their pages order them). */
private const val HOME_FIRST = 7

/**
 * «Biblioteca» in Galaxy, as the phone's (Jorge, 13-nov: «que cada pestaña sea independiente como
 * en Android»): its tabs at the top — Canciones, Álbumes, Artistas and Playlists, the ones switched
 * on in Ajustes → Biblioteca — each its whole page of its own (its order, its «Visualización», its
 * scroll kept while the others are open). The tab open stays when coming back from an album.
 */
@Composable
fun GalaxyHome(app: AppState) {
    val hidden = app.prefs.libraryHidden
    val tabs = LibraryRow.entries.filter { it.name !in hidden }.ifEmpty { LibraryRow.entries }
    val tab = tabs.firstOrNull { it == app.libraryTab } ?: tabs.first()
    val saved = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            tabs.forEach { t -> LibraryTabTitle(t.label, t == tab) { app.libraryTab = t } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            saved.SaveableStateProvider(tab.name) {
                when (tab) {
                    LibraryRow.CANCIONES -> LibraryScreen(app, LibraryTab.SONGS)
                    LibraryRow.ALBUMES -> LibraryScreen(app, LibraryTab.ALBUMS)
                    LibraryRow.ARTISTAS -> LibraryScreen(app, LibraryTab.ARTISTS)
                    LibraryRow.PLAYLISTS -> PlaylistsScreen(app)
                }
            }
        }
    }
}

/** A tab of Biblioteca: its name (the open one white and bold) with Galaxy's gold line under it, as the phone's. */
@Composable
private fun LibraryTabTitle(label: String, selected: Boolean, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val line by animateDpAsState(if (selected) 28.dp else 0.dp, tween(200))
    Column(
        Modifier.hoverable(hover).clickable(onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            label,
            style = TextStyle(fontFamily = LocalLook.current.display, fontWeight = FontWeight.Normal, fontSize = 24.sp,
                color = if (selected) GalaxyText else if (hovered) GalaxyText.copy(alpha = 0.8f) else GalaxyTextSecondary),
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Box(Modifier.width(line).height(3.dp).clip(RoundedCornerShape(2.dp)).background(GalaxyAccent))
    }
}

/** A row: its title in ZunekiKalena 28, «Ver todos ›» at the right if it has a page, and what it holds. */
@Composable
private fun HomeRow(title: String, more: (() -> Unit)?, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, bottom = 26.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.Bottom) {
            Text(title, style = TextStyle(fontFamily = LocalLook.current.display, fontWeight = FontWeight.Normal, fontSize = 28.sp, color = GalaxyText), modifier = Modifier.weight(1f))
            if (more != null) {
                Text(
                    "Ver todos ›",
                    style = Fluent.style(14, color = GalaxyAccent),
                    modifier = Modifier.clickable(onClickLabel = "Ver todos los $title".lowercase().replaceFirstChar { it.uppercase() }, onClick = more)
                        .pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
        }
        content()
    }
}

/**
 * All the playlists in a row that slides sideways (its thin bar shows with the pointer over it).
 * Dragging one places it: the order becomes «Personalizado», the phone's too.
 */
@Composable
private fun PlaylistsRow(app: AppState, all: List<Playlist>?) {
    if (all == null) { RowPlaceholder(); return }
    if (all.isEmpty()) { Text("Todavía no tienes playlists.", style = Fluent.style(14, color = GalaxyTextSecondary)); return }
    val ordered = remember(all, app.playlistOrder) { app.playlistOrder.apply(all) }
    val byId = remember(all) { all.associateBy { it.id } }
    val drag = remember { DragOrder(ordered.map { it.id }) }
    LaunchedEffect(ordered) { drag.reset(ordered.map { it.id }) }
    val list = drag.items.mapNotNull(byId::get)
    val state = rememberLazyListState()
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Column(Modifier.hoverable(hover)) {
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(HOME_GAP),
            contentPadding = PaddingValues(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 10.dp),
        ) {
            items(list, key = { it.id }) { p ->
                Box(Modifier.dragToOrder(drag, p.id, enabled = true) { ids -> app.setPlaylistCustom(ids) }) {
                    Lifted { PlaylistCover(app, p.art, p.name, Modifier.size(HOME_COVER).clickable(onClickLabel = p.name) { app.go(Route.Playlist(p.id, p.name)) }, showName = true) }
                }
            }
        }
        HorizontalScrollbar(
            rememberScrollbarAdapter(state),
            Modifier.fillMaxWidth().height(3.dp),
            style = ScrollbarStyle(
                minimalHeight = 24.dp,
                thickness = 3.dp,
                shape = RoundedCornerShape(2.dp),
                hoverDurationMillis = 200,
                // Only seen with the pointer over the row.
                unhoverColor = Color.White.copy(alpha = if (hovered) 0.12f else 0f),
                hoverColor = Color.White.copy(alpha = 0.28f),
            ),
        )
    }
}

/** The first artists, round, only the name under them. */
@Composable
private fun FirstArtists(app: AppState, artists: List<Artist>?) {
    if (artists == null) { RowPlaceholder(); return }
    Row(Modifier.fillMaxWidth().clipToBounds().padding(top = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(HOME_GAP)) {
        artists.forEach { a ->
            Lifted {
                Column(
                    Modifier.width(HOME_COVER).clickable(onClickLabel = a.name) { app.go(Route.Artist(a.id, a.name)) }.pointerHoverIcon(PointerIcon.Hand),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Cover(app.images, a.art, 400, Modifier.size(HOME_COVER), shape = CircleShape, description = a.name)
                    Text(a.name, style = Fluent.style(14, FontWeight.SemiBold, GalaxyText), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                }
            }
        }
    }
}

/** The first albums, with the artist under them. */
@Composable
private fun FirstAlbums(app: AppState, albums: List<Album>?) {
    if (albums == null) { RowPlaceholder(); return }
    Row(Modifier.fillMaxWidth().clipToBounds().padding(top = 4.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(HOME_GAP)) {
        albums.forEach { a ->
            Lifted {
                Column(Modifier.width(HOME_COVER).clickable(onClickLabel = a.title) { app.go(Route.Album(a.id)) }.pointerHoverIcon(PointerIcon.Hand)) {
                    Cover(app.images, a.art, 400, Modifier.size(HOME_COVER), shape = coverCorner(10.dp, 24.dp), description = "Carátula de ${a.title}")
                    Text(a.title, style = Fluent.style(14, FontWeight.SemiBold, GalaxyText), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
                    if (a.artist.isNotBlank()) Text(a.artist, style = Fluent.style(12, color = GalaxyTextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

/** A card rises 3 dp while the pointer is over it (the design's). */
@Composable
private fun Lifted(content: @Composable () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val reduce = LocalLook.current.reduceMotion
    val lift by animateDpAsState(if (hovered && !reduce) (-3).dp else 0.dp, tween(150), label = "lift")
    Box(Modifier.hoverable(hover).offset(y = lift)) { content() }
}

/** While a row loads: its room kept, so nothing jumps when it comes. */
@Composable
private fun RowPlaceholder() {
    Spacer(Modifier.height(HOME_COVER + 44.dp))
}
