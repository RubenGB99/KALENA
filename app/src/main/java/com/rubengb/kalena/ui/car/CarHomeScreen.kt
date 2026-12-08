package com.rubengb.kalena.ui.car

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.core.pluralEs
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.SkeletonBox
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator

/**
 * Car mode's «Playlists»: the user's playlists as big rows (3.6.30, Android Auto's lists), in the
 * order chosen (held, they move when the order is «Personalizado»). Opening one shows the usual
 * playlist screen.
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
    val custom = order.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = com.rubengb.kalena.ui.components.rememberListReorder(
        listState,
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
    // Coche (3.6.30, Jorge, 4-dic): Android Auto's lists, big rows; Radio went to the side bar.
    CarListPage(
        "Playlists",
        contentPadding,
        state = listState,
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
        // Only the ones chosen for Coche (Jorge, 8-dic); moving them by hand keeps the others' places.
        val list = shown?.let(here)
        when {
            list == null && error != null -> item(key = "error") { ErrorState(error!!, onRetry = { reload++ }) }
            list == null -> items(4, key = { "sk$it" }) {
                SkeletonBox(Modifier.fillMaxWidth().height(ROW), androidx.compose.foundation.shape.RoundedCornerShape(22.dp))
            }
            list.isEmpty() -> item(key = "empty") {
                EmptyState("Sin playlists", "Crea tus playlists en Kalena o en Jellyfin y aparecerán aquí.")
            }
            else -> items(list, key = { it.id }) { playlist ->
                CarRow(
                    playlist.artwork,
                    playlist.name,
                    playlist.songCount?.let { pluralEs(it, "canción", "canciones") },
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    modifier = Modifier
                        .then(if (reorder.dragging == playlist.id) Modifier else Modifier.animateItem())
                        .then(if (custom) Modifier.draggedRow(reorder, playlist.id) else Modifier)
                        .then(if (custom) Modifier.reorderHandle(reorder, playlist.id) else Modifier),
                    localCover = playlist.localCoverPath,
                ) { navigator.openPlaylist(playlist.id) }
            }
        }
    }
}

