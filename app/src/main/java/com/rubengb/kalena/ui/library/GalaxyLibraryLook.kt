package com.rubengb.kalena.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.repository.LibraryEntry
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.CollectionRef
import com.rubengb.kalena.ui.home.OneUi
import com.rubengb.kalena.ui.home.oneUiGlass
import com.rubengb.kalena.ui.material.AllSort
import com.rubengb.kalena.ui.material.LIBRARY_FAVORITES
import com.rubengb.kalena.ui.material.LibraryAllViewModel
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/*
 * Biblioteca of Galaxy in One UI 9 (Jorge, 27/28-dic: «Galaxy tiene que representar One UI», «que si cambio
 * de estilo solo note diferencia de diseño no de uso», «formas propias, más sólidas»): the same sections as
 * Material's, in its order («Todo | Artistas | Álbumes | Canciones | Playlists | Descargadas»), as One UI's
 * pill tabs; «Todo» as One UI's Ajustes: rows in solid rounded cards, a fine line between them.
 */

/** Material's order of the tabs (Rubén, 27-dic), for Galaxy's too. */
internal val ONE_UI_ORDER = listOf(LibraryTab.ARTISTS, LibraryTab.ALBUMS, LibraryTab.SONGS, LibraryTab.PLAYLISTS)

// (Jorge's mock-ups, 29-dic: the chosen one white with black letters; the others grey pills.)
private val selectedPill @Composable get() = Sonora.colors.textPrimary

/** One UI 9's segmented tabs: pills, the chosen one filled (as «Destacado | Mejores» in Galaxy Themes). */
@Composable
internal fun OneUiSegmented(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, side: androidx.compose.ui.unit.Dp = 16.dp) {
    val state = rememberLazyListState()
    // The chosen one always in sight (chosen with a swipe on the list, too).
    LaunchedEffect(selected) {
        val seen = state.layoutInfo.visibleItemsInfo
        val hit = seen.firstOrNull { v -> v.index == selected }
        if (hit == null || hit.offset < 0 || hit.offset + hit.size > state.layoutInfo.viewportEndOffset) state.animateScrollToItem((selected - 1).coerceAtLeast(0))
    }
    LazyRow(Modifier.selectableGroup(), state = state, contentPadding = PaddingValues(horizontal = side - 4.dp, vertical = 0.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(labels) { i, t ->
            val on = i == selected
            val bg by androidx.compose.animation.animateColorAsState(if (on) selectedPill else OneUi.block, androidx.compose.animation.core.tween(180), label = "pill")
            Text(
                t,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium),
                color = if (on) OneUi.page else Sonora.colors.textPrimary,
                maxLines = 1,
                // 48 to touch (the pill itself 40, centred in it).
                modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 4.dp).clip(CircleShape).background(bg)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { this.selected = on }
                    .padding(horizontal = 18.dp, vertical = 10.dp),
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

/**
 * «Todo» worked out as Material's ([com.rubengb.kalena.ui.material.libraryEverything]: «Favoritas», then the
 * rest by [sort]); [down]: only what is on the phone. Null: not read yet. The pinned are not put first: Galaxy
 * shows them in their own row above the tabs.
 */
@Composable
internal fun rememberGalaxyAll(down: Boolean, query: String, sort: AllSort, kinds: Set<String>, favCount: Int?): Pair<LibraryAllViewModel, List<LibraryEntry>?> {
    val container = LocalAppContainer.current
    val vm: LibraryAllViewModel = viewModel(key = "galaxy-library-all") { LibraryAllViewModel(container.library, container.sync, container.playlists.changes) }
    val here = com.rubengb.kalena.ui.components.rememberPlaylistsHere()
    val playlistOrder by container.playlistOrder.order.collectAsStateWithLifecycle()
    val heard by LibraryOrderStore.heardFlow.collectAsStateWithLifecycle()
    val gone by container.playlists.deleted.collectAsStateWithLifecycle()
    val offline by container.offline.collections.collectAsStateWithLifecycle()
    val downloadedIds = com.rubengb.kalena.ui.components.LocalDownloadedIds.current
    val favoritesShown = Sonora.visual.favorites
    // What is on the phone, from its own list: there without Jellyfin too.
    val phone = remember(down, offline, downloadedIds) {
        if (!down) null else offline.map {
            LibraryEntry(if (it.type == com.rubengb.kalena.offline.OfflineCollection.Type.ALBUM) "album" else "playlist", it.id, it.title, it.subtitle.orEmpty(), it.artwork, it.localCover)
        } + container.offline.completedSongs().flatMap { it.artists }.filter { it.id != null }.distinctBy { it.id }
            .map { LibraryEntry("artist", it.id!!, it.name, "", com.rubengb.kalena.domain.model.ArtworkRef(it.id, null)) }
    }
    val kept = if (down) vm.shownDown else vm.shown
    val list by produceState(kept?.takeIf { it.first == sort }?.second, vm.entries, phone, kinds, sort, query, playlistOrder.lastPlayed, heard, here, gone, favCount, favoritesShown) {
        val read = vm.entries ?: if (phone == null) return@produceState else null
        val heardAt = LibraryOrderStore.heard + playlistOrder.lastPlayed
        val worked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val known = if (phone == null) emptyMap() else read.orEmpty().associateBy { it.kind + it.id }
            val source = (phone?.map { e -> known[e.kind + e.id]?.let { e.copy(added = it.added, heard = it.heard, by = e.by.ifBlank { it.by }) } ?: e } ?: read)?.filter { it.id !in gone }
            com.rubengb.kalena.ui.material.libraryEverything(
                source, kinds, emptyList(), sort, query, phone?.mapTo(HashSet()) { it.id }, heardAt,
                hidden = { id -> query.isEmpty() && here(listOf(com.rubengb.kalena.domain.model.Playlist(id, "", null, null, null))).isEmpty() },
                favorites = if (favoritesShown) LibraryEntry("playlist", LIBRARY_FAVORITES, "Favoritas", favCount?.let { if (it == 1) "1 canción" else "$it canciones" }.orEmpty(), null) else null,
            )
        }
        value = worked
        // Back from an album it is there at once, in its place.
        if (down) vm.shownDown = sort to worked else vm.shown = sort to worked
    }
    // Jellyfin is back: what could not be read is read by itself, as the other lists.
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    val generation = (connection as? com.rubengb.kalena.data.network.ConnectionState.Connected)?.generation
    LaunchedEffect(generation) { if (generation != null && (vm.error != null || vm.stale)) vm.load() }
    return vm to list?.filter { it.id !in gone }
}

/**
 * «Todo» of Galaxy: rows in solid cards of [GROUP] (two across on a tablet), or covers in a grid ([grid]).
 * [looseSongs]: in «Descargadas», how many songs are on the phone (the way to them, first). [onSongs]: to
 * Canciones (the songs of [query], or those on the phone).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GalaxyAllTab(
    vm: LibraryAllViewModel, list: List<LibraryEntry>?, grid: Boolean, down: Boolean, query: String, looseSongs: Int, songsShown: Boolean,
    contentPadding: PaddingValues, onOpen: (LibraryEntry) -> Unit, onSongs: () -> Unit,
    sort: AllSort? = null, onSort: ((AllSort) -> Unit)? = null,
) {
    val state = rememberLazyListState()
    ReportScrolled { state.canScrollBackward }
    val menu = com.rubengb.kalena.ui.components.LocalCollectionMenu.current
    val hold: (LibraryEntry) -> (() -> Unit)? = { e ->
        if (menu == null || e.id == LIBRARY_FAVORITES) null else ({
            menu(CollectionRef(when (e.kind) { "album" -> CollectionRef.Kind.ALBUM; "artist" -> CollectionRef.Kind.ARTIST; else -> CollectionRef.Kind.PLAYLIST }, e.id, e.title, e.by.ifBlank { null }, e.artwork))
        })
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Beside the pane (tablet sideways) one column, as Material's; two only with the list alone and room.
        val tablet = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
        val inPane = LocalGalaxyPane.current
        val wide = maxWidth >= 600.dp && !inPane
        // The tablet's margins, 24 (MaterialGutter), also beside the pane; the phone's, 16.
        val side = if (tablet) 24.dp else 16.dp
        val loose = down && query.isEmpty() && looseSongs > 0 && songsShown
        LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = contentPadding) {
            // «214 elementos» and the order at the right (Jorge's mock-ups).
            if (sort != null && onSort != null && list != null && list.isNotEmpty()) item(key = "allCount") {
                CountAndOrder(list.size, sort, onSort, side)
            }
            if (loose && list != null) item(key = "downSongs") {
                WayRow(Icons.Rounded.DownloadDone, "Canciones descargadas", if (looseSongs == 1) "1 canción" else "$looseSongs canciones", side, onSongs)
            }
            when {
                list == null -> item(key = "allState") {
                    val err = vm.error
                    if (err != null) com.rubengb.kalena.ui.components.ErrorState(err, onRetry = { vm.load() })
                    else com.rubengb.kalena.ui.components.ListSkeleton(Modifier, rows = 8)
                }
                list.isEmpty() && down && query.isEmpty() -> if (!loose) item(key = "allNone") {
                    com.rubengb.kalena.ui.components.EmptyState("Nada descargado", "Descarga canciones, álbumes o playlists para escucharlos sin conexión.")
                }
                list.isEmpty() -> item(key = "allNone") {
                    if (query.isNotEmpty()) com.rubengb.kalena.ui.components.EmptyState("Sin resultados", "Ninguna playlist, artista o álbum coincide con «$query».")
                    else com.rubengb.kalena.ui.components.EmptyState("Tu biblioteca está vacía", "Aquí aparecerá tu música.")
                }
                grid -> {
                    val cols = if (wide) (maxWidth / 170.dp).toInt().coerceIn(4, 6) else if (inPane) 2 else 3
                    val rows = list.chunked(cols)
                    items(rows.size, key = { "g" + rows[it].first().kind + rows[it].first().id }) { r ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = side, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            rows[r].forEach { e -> Box(Modifier.weight(1f)) { EntryCard(e, { onOpen(e) }, hold(e)) } }
                            repeat(cols - rows[r].size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                else -> {
                    val cols = if (wide) 2 else 1
                    val rows = list.chunked(cols)
                    items(rows.size, key = { "r" + rows[it].first().kind + rows[it].first().id }) { r ->
                        val first = r % GROUP == 0
                        val last = r % GROUP == GROUP - 1 || r == rows.lastIndex
                        val shape = RoundedCornerShape(
                            topStart = if (first) CORNER else 0.dp, topEnd = if (first) CORNER else 0.dp,
                            bottomStart = if (last) CORNER else 0.dp, bottomEnd = if (last) CORNER else 0.dp,
                        )
                        // Glass, not grey (Jorge, 29-dic: «en Todo cambia los cuadros grises por cristal»).
                        Column(Modifier.padding(start = side, end = side, top = if (first && r > 0) 12.dp else 0.dp).clip(shape).background(OneUi.block)) {
                            if (!first) HorizontalDivider(Modifier.padding(start = 86.dp, end = 18.dp), color = OneUi.line)
                            Row(Modifier.padding(vertical = if (first) 4.dp else 0.dp).padding(bottom = if (last) 4.dp else 0.dp)) {
                                rows[r].forEach { e -> Box(Modifier.weight(1f)) { EntryRow(e, { onOpen(e) }, hold(e)) } }
                                repeat(cols - rows[r].size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
            // Songs are not in «Todo»: the same search there, one touch away (as Material's).
            if (query.isNotEmpty() && songsShown) item(key = "allSongs") {
                WayRow(Icons.Rounded.MusicNote, "Buscar «$query» en Canciones", null, side, onSongs)
            }
        }
    }
}

// One card for the whole list (the mock-ups).
private const val GROUP = Int.MAX_VALUE
private val CORNER = 26.dp

// Artists square too (Jorge, 29-dic: «en la página de artistas las fotos ponlas cuadradas»).
private fun shapeOf(@Suppress("UNUSED_PARAMETER") e: LibraryEntry, corner: androidx.compose.ui.unit.Dp): Shape = RoundedCornerShape(corner)

@Composable
private fun Cover(e: LibraryEntry, modifier: Modifier, corner: androidx.compose.ui.unit.Dp, size: ArtSize) {
    if (e.id == LIBRARY_FAVORITES) com.rubengb.kalena.ui.material.FavoritesCover(modifier, RoundedCornerShape(corner))
    else Artwork(
        ref = e.artwork, localPath = e.localCover, contentDescription = null, modifier = modifier, size = size,
        shape = shapeOf(e, corner), placeholderIcon = iconOf(e), monogram = if (e.kind == "artist") e.title else null,
        // A playlist keeps Kalena's frame and K, as everywhere (Jorge, 12-nov).
        mark = if (e.kind == "playlist") com.rubengb.kalena.ui.components.CoverMark(e.title) else null,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryRow(e: LibraryEntry, onClick: () -> Unit, onLong: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLong, onLongClickLabel = onLong?.let { "Más opciones" })
            .semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(e, Modifier.size(56.dp), 14.dp, ArtSize.SMALL)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(e.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(whatOf(e), style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EntryCard(e: LibraryEntry, onClick: () -> Unit, onLong: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLong, onLongClickLabel = onLong?.let { "Más opciones" })
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.Start,
    ) {
        Cover(e, Modifier.fillMaxWidth().aspectRatio(1f), 20.dp, ArtSize.MEDIUM)
        Spacer(Modifier.height(8.dp))
        Text(e.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(whatOf(e), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A way to somewhere else in the list (the songs on the phone, the search in Canciones): a solid card. */
@Composable
private fun WayRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String?, side: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = side, vertical = 8.dp).clip(RoundedCornerShape(CORNER)).background(OneUi.block)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Sonora.colors.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Sonora.colors.accent, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, maxLines = 1)
        }
    }
}

/** True beside Biblioteca's pane (tablet sideways): the list narrow, one column. */
internal val LocalGalaxyPane = androidx.compose.runtime.staticCompositionLocalOf { false }

/** «N elementos» at the left, the order at the right with its arrow (Jorge's mock-ups, 29-dic). */
@Composable
private fun CountAndOrder(n: Int, sort: AllSort, onSort: (AllSort) -> Unit, side: androidx.compose.ui.unit.Dp) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = side + 4.dp, end = side - 4.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (n == 1) "1 elemento" else "$n elementos", style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textSecondary, modifier = Modifier.weight(1f))
        Box {
            Row(
                Modifier.clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Cambiar el orden") { open = true }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = Sonora.colors.textSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(sort.label, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textSecondary)
                Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = Sonora.colors.textSecondary, modifier = Modifier.padding(start = 4.dp).size(16.dp))
            }
            com.rubengb.kalena.ui.components.KalenaMenu(expanded = open, onDismissRequest = { open = false }, header = com.rubengb.kalena.ui.components.SheetHeader.Plain(Icons.AutoMirrored.Rounded.Sort, "Ordenar")) {
                AllSort.entries.forEach { o -> androidx.compose.material3.DropdownMenuItem(text = { Text(o.label) }, onClick = { onSort(o); open = false }) }
            }
        }
    }
}
