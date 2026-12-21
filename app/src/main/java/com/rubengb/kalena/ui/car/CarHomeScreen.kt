package com.rubengb.kalena.ui.car

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.core.pluralEs
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.SkeletonBox
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator

/**
 * Car mode's «Playlists»: the user's playlists as big covers in a grid (Jorge, 8-dic; big rows
 * before), in the order chosen. Opening one shows the usual playlist screen.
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
    val here = com.rubengb.kalena.ui.components.rememberPlaylistsHere()
    val order by store.order.collectAsState()
    LaunchedEffect(Unit) { store.sync() }
    val ordered = remember(playlists, order) { playlists?.let(order::apply) }
    var shown by remember(ordered) { mutableStateOf(ordered) }
    LaunchedEffect(ordered) { ordered?.let { list -> store.shown(list.map { it.id }) } }
    var sortMenu by remember { mutableStateOf(false) }
    // As many covers across as fit at about 240 wide beside the side bar (three on a car's screen).
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val columns = ((screenW - 120.dp - SIDE * 2) / TILE_MIN).toInt().coerceIn(2, 5)
    // Coche (3.6.30, Jorge, 4-dic): Android Auto's lists, big rows; Radio went to the side bar.
    CarListPage(
        "Playlists",
        contentPadding,
        actions = {
            Box {
                CarPill(null, "Orden: ${order.sort.label}") { sortMenu = true }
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
        },
    ) {
        // Only the ones chosen for Coche (Jorge, 8-dic).
        val list = shown?.let(here)
        when {
            list == null && error != null -> item(key = "error") { ErrorState(error!!, onRetry = { reload++ }, plain = true) }
            list == null -> items(4, key = { "sk$it" }) {
                SkeletonBox(Modifier.fillMaxWidth().height(ROW), androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
            }
            list.isEmpty() -> item(key = "empty") {
                EmptyState("Sin playlists", "Crea tus playlists en Kalena o en Jellyfin y aparecerán aquí.", plain = true)
            }
            // Jorge, 8-dic (a capture of the tablet's Material «Playlists»): big covers in a grid, the
            // name on the cover with the K, an edge of the cover's colour and the songs under it.
            // In rows of [columns] so the page stays a list (the order chosen is kept; moving them
            // by hand is done in the menu's «Orden» or on the phone).
            // Fewer playlists than fit across: they share the whole width (Jorge, 21-dic, a photo of the car with
            // three covers and the right side empty: «que se adapte al ancho»).
            else -> items(list.chunked(minOf(columns, list.size)), key = { row -> row.first().id }) { row ->
                val across = minOf(columns, list.size)
                Row(Modifier.fillMaxWidth().animateItem(), horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                    row.forEach { playlist ->
                        CarPlaylistTile(playlist, Modifier.weight(1f)) { navigator.openPlaylist(playlist.id) }
                    }
                    repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}


/** A playlist as a big cover: its name on it with the K, an edge of its colour, its songs below. */
@Composable
internal fun CarPlaylistTile(playlist: Playlist, modifier: Modifier, onClick: () -> Unit) {
    val colors = com.rubengb.kalena.ui.theme.Sonora.colors
    val tint = com.rubengb.kalena.ui.material.rememberCardTint(playlist.artwork, playlist.localCoverPath, 0.70f, vivid = true)
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp)
    Column(modifier.clip(shape).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)) {
        com.rubengb.kalena.ui.components.Artwork(
            ref = playlist.artwork,
            contentDescription = playlist.name,
            localPath = playlist.localCoverPath,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).border(3.dp, tint, shape),
            size = com.rubengb.kalena.ui.components.ArtSize.LARGE,
            shape = shape,
            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
            mark = com.rubengb.kalena.ui.components.CoverMark(playlist.name, alwaysName = true),
        )
        playlist.songCount?.let {
            Text(
                pluralEs(it, "canción", "canciones"),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = 10.dp, start = 4.dp),
            )
        }
    }
}

private val TILE_MIN = 240.dp
private val TILE_GAP = 22.dp
