package com.rubengb.kalena.ui.radio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.ui.components.DropdownMenuItem
import com.rubengb.kalena.ui.components.IconButton
import com.rubengb.kalena.ui.components.TextButton
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.rememberListReorder
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.library.SearchField
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.delay

/**
 * Ajustes → Radio (Jorge's list of 26-oct): the stations added (drag ☰ to order them, ✕ to
 * remove one), «Emisoras de Kalena» to add, and one by its address. No search in Radio Browser
 * any more (Jorge's review of 2.57.0: only Kalena's stations and the ones added by hand).
 */
@Composable
fun RadioSettings(contentPadding: PaddingValues, header: @Composable () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val saved by container.radio.stations.collectAsStateWithLifecycle()
    val kalena by container.radio.kalena.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { container.radio.refresh() }
    // While dragging, the order lives here; it is saved when the row is let go.
    var shown by remember(saved) { mutableStateOf(saved) }
    val listState = rememberLazyListState()
    val reorder = rememberListReorder(
        listState,
        onMove = { from, to ->
            shown = shown.toMutableList().apply {
                val a = indexOfFirst { it.uuid == from }
                val b = indexOfFirst { it.uuid == to }
                if (a >= 0 && b >= 0) add(b, removeAt(a))
            }
        },
        onEnd = { container.radio.setOrder(shown.map { it.uuid }) },
        canMoveOver = { key -> shown.any { it.uuid == key } },
    )

    var editing by remember { mutableStateOf<RadioStation?>(null) }
    var addingByAddress by remember { mutableStateOf(false) }
    editing?.let { EditStationDialog(it) { editing = null } }
    if (addingByAddress) AddByAddressDialog { addingByAddress = false }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp),
    ) {
        item(key = "header") { header() }
        item(key = "mine") { Caption("Tus emisoras") }
        if (shown.isEmpty()) {
            item(key = "none") {
                Text(
                    "Todavía no hay ninguna. Añádelas abajo con ＋.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Sonora.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
                )
            }
        }
        items(shown, key = { it.uuid }) { station ->
            Row(
                Modifier
                    .draggedRow(reorder, station.uuid)
                    .fillMaxWidth()
                    .then(if (reorder.dragging == station.uuid) Modifier.background(Sonora.colors.background) else Modifier)
                    .padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(44.dp).reorderHandle(reorder, station.uuid, immediate = true),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.DragHandle, contentDescription = "Mover ${station.shownName}", tint = Sonora.colors.textTertiary)
                }
                StationLogo(station, Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                StationText(station, Modifier.weight(1f))
                IconButton(onClick = { editing = station }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Editar ${station.shownName}", tint = Sonora.colors.textSecondary)
                }
                IconButton(onClick = {
                    container.radio.remove(station.uuid)
                    messenger.show("«${station.shownName}» quitada")
                }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Quitar ${station.shownName}", tint = Sonora.colors.textSecondary)
                }
            }
        }

        // «Emisoras de Kalena» (point 15): official addresses and good logos, kept by Rubén and Jorge.
        if (kalena.isNotEmpty()) {
            item(key = "kalena-title") { Caption("Emisoras de Kalena") }
            items(kalena, key = { "k" + it.uuid }) { station ->
                AddableStation(station, added = saved.any { it.uuid == station.uuid }) {
                    container.radio.add(station)
                    messenger.show("«${station.name}» añadida a Radio")
                }
            }
        }

        item(key = "search-title") { Caption("Otra emisora") }
        item(key = "by-address") {
            TextButton(onClick = { addingByAddress = true }, modifier = Modifier.padding(horizontal = 20.dp)) {
                Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Añadir con dirección")
            }
        }
    }
}

/** A station that can be added: logo, name and ＋ (✓ once it is in Radio). */
@Composable
private fun AddableStation(station: RadioStation, added: Boolean, onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationLogo(station, Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        StationText(station, Modifier.weight(1f))
        IconButton(enabled = !added, onClick = onAdd) {
            Icon(
                if (added) Icons.Rounded.Check else Icons.Rounded.Add,
                contentDescription = if (added) "Ya está en Radio" else "Añadir ${station.name}",
                tint = if (added) Sonora.colors.accent else Sonora.colors.textPrimary,
            )
        }
    }
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = Sonora.colors.textSecondary,
        modifier = Modifier.padding(start = 32.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun StationText(station: RadioStation, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.Center) {
        Text(station.shownName, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val detail = listOfNotNull(
            if (station.customName != null) "«${station.name}»" else null,
            if (station.byAddress) "Añadida con dirección" else station.country,
            station.tags?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(3)?.joinToString(", ")?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
        if (detail.isNotEmpty()) {
            Text(detail, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
