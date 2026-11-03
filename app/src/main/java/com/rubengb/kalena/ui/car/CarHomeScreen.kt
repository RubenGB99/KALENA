package com.rubengb.kalena.ui.car

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.rubengb.kalena.ui.components.reorderable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.core.pluralEs
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.SkeletonBox
import com.rubengb.kalena.ui.components.SonoraWordmark
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Car mode: the Kalena header and the user's playlists as big, easy-to-hit cards that use the
 * whole screen. Opening one
 * shows the usual playlist screen; the mini-player and the profile live at the bottom.
 */
@Composable
fun CarHomeScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        when (val r = outcome { container.library.playlists() }) {
            is Outcome.Success -> { playlists = r.value; error = null }
            is Outcome.Failure -> error = r.error
        }
    }
    // The opening animation zooms into Coche once the playlists (or the error) are here.
    LaunchedEffect(playlists, error) {
        if (playlists != null || error != null) com.rubengb.kalena.ui.components.StartIntroState.markReady()
    }
    // Created, renamed or deleted playlists show up at once.
    LaunchedEffect(Unit) { container.playlists.changes.collect { reload++ } }
    // The order chosen for the playlists (the same as on the phone and the tablet).
    val store = container.playlistOrder
    val order by store.order.collectAsState()
    LaunchedEffect(Unit) { store.sync() }
    val ordered = remember(playlists, order) { playlists?.let(order::apply) }
    var shown by remember(ordered) { mutableStateOf(ordered) }
    LaunchedEffect(ordered) { ordered?.let { list -> store.shown(list.map { it.id }) } }
    val custom = order.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val reorder = com.rubengb.kalena.ui.components.rememberGridReorder(
        gridState,
        onMove = { from, to ->
            shown = shown?.toMutableList()?.apply {
                val a = indexOfFirst { it.id == from }
                val b = indexOfFirst { it.id == to }
                if (a >= 0 && b >= 0) add(b, removeAt(a))
            }
        },
        onEnd = { shown?.let { list -> store.setCustom(list.map { it.id }) } },
        canMoveOver = { key -> shown?.any { it.id == key } == true },
    )
    var sortMenu by remember { mutableStateOf(false) }
    // Galaxy (Jorge's review of 2.57.0): Coche with Galaxy's look, as the phone's pages: the deep
    // black, see-through pills for the buttons and the names in the header font, with Coche's sizes.
    val galaxy = Sonora.visual.galaxy
    val pill = if (galaxy) Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(GALAXY_PILL_RADIUS)).background(androidx.compose.ui.graphics.Color.White.copy(alpha = GALAXY_PILL_ALPHA)) else Modifier
    val buttonColor = if (galaxy) Sonora.colors.textPrimary else Sonora.colors.accent

    // Big cards that fill the screen: as many columns and rows as fit comfortably, sized from
    // the real space left between the header and the mini-player (no large empty areas).
    BoxWithConstraints(Modifier.fillMaxSize().then(if (galaxy) Modifier.background(com.rubengb.kalena.ui.theme.GalaxyBlack) else Modifier)) {
        val list = shown
        val density = LocalDensity.current
        val top = with(density) { WindowInsets.statusBars.getTop(this).toDp() } + HEADER_HEIGHT
        val bottom = contentPadding.calculateBottomPadding() + 8.dp
        val usable = (maxHeight - top - bottom).coerceAtLeast(160.dp)
        val count = list?.size ?: 3
        var rows = if (usable >= 480.dp) 2 else 1
        val artHeightGuess = (usable - GAP * (rows - 1)) / rows - CARD_TEXT
        var columns = ((maxWidth - SIDE * 2) / (artHeightGuess * 1.35f)).toInt().coerceIn(2, 5)
        if (count in 1 until columns) columns = count
        rows = rows.coerceAtMost(((count + columns - 1) / columns).coerceAtLeast(1))
        val cardHeight = (usable - GAP * (rows - 1)) / rows
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SIDE, end = SIDE, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.statusBarsPadding().height(HEADER_HEIGHT - GAP), contentAlignment = Alignment.CenterStart) {
                    SonoraWordmark(Modifier, home = true)
                    // How the playlists are ordered, with big touch targets for the car.
                    Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (galaxy) 10.dp else 0.dp)) {
                    // Radio (Jorge's list of 26-oct): the stations, also in the car.
                    com.rubengb.kalena.ui.components.TextButton(
                        onClick = { navigator.openRadio() },
                        modifier = Modifier.height(52.dp).then(pill),
                    ) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Radio, contentDescription = null, tint = buttonColor)
                        Spacer(Modifier.width(8.dp))
                        Text("Radio", style = MaterialTheme.typography.titleMedium, color = buttonColor)
                    }
                    Box {
                        com.rubengb.kalena.ui.components.TextButton(
                            onClick = { sortMenu = true },
                            modifier = Modifier.height(52.dp).then(pill),
                        ) {
                            Text("Orden: ${order.sort.label}", style = MaterialTheme.typography.titleMedium, color = buttonColor)
                        }
                        androidx.compose.material3.DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            com.rubengb.kalena.data.repository.PlaylistSort.entries.forEach { sort ->
                                com.rubengb.kalena.ui.components.DropdownMenuItem(
                                    text = { Text(sort.label, style = MaterialTheme.typography.titleMedium) },
                                    onClick = { store.setSort(sort); sortMenu = false },
                                    modifier = Modifier.height(56.dp),
                                )
                            }
                        }
                    }
                    }
                }
            }
            when {
                list == null && error != null -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(error!!, onRetry = { reload++ })
                }
                list == null -> items(columns * rows, key = { "sk$it" }) {
                    SkeletonBox(Modifier.fillMaxWidth().height(cardHeight - CARD_TEXT), KalenaShapes.art)
                }
                list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState("Sin playlists", "Crea tus playlists en Kalena o en Jellyfin y aparecerán aquí.")
                }
                else -> items(list, key = { it.id }) { playlist ->
                    CarPlaylistCard(
                        playlist,
                        Modifier
                            .height(cardHeight)
                            .then(if (reorder.dragging == playlist.id) Modifier else Modifier.animateItem())
                            .reorderable(reorder, playlist.id, enabled = custom),
                    ) { navigator.openPlaylist(playlist.id) }
                }
            }
        }
    }
}

private val SIDE = 24.dp

/** Galaxy's see-through pills (as its phone pages: white at 8 %, very round). */
private val GALAXY_PILL_RADIUS = 22.dp
private const val GALAXY_PILL_ALPHA = 0.08f
private val GAP = 20.dp
private val HEADER_HEIGHT = 64.dp

/** Height of the name and song count under each cover. */
private val CARD_TEXT = 64.dp

@Composable
private fun CarPlaylistCard(playlist: Playlist, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Abrir playlist", onClick = onClick)
            .semantics(mergeDescendants = true) {},
    ) {
        Artwork(
            ref = playlist.artwork,
            localPath = playlist.localCoverPath,
            contentDescription = "Portada de la playlist ${playlist.name}",
            modifier = Modifier.fillMaxWidth().weight(1f),
            size = ArtSize.LARGE,
            shape = KalenaShapes.art,
            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
            mark = com.rubengb.kalena.ui.components.CoverMark(playlist.name, outline = true),
        )
        val names = Sonora.visual.playlistNames
        if (names.nameBelow || (names.countBelow && playlist.songCount != null)) Spacer(Modifier.height(8.dp))
        if (names.nameBelow) {
            val nameStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
            Text(
                playlist.name,
                // Galaxy: the names in the header font, as its album cards.
                style = if (Sonora.visual.galaxy) com.rubengb.kalena.ui.theme.headerStyle(nameStyle, playlist.name) else nameStyle,
                color = Sonora.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (names.countBelow) playlist.songCount?.let {
            Text(pluralEs(it, "canción", "canciones"), style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textSecondary, maxLines = 1)
        }
    }
}
