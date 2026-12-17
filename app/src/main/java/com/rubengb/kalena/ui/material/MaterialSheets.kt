package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.height
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.reorderHandle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.player.SleepTimer
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/*
 * Sheets of style Material that took the old ones' place (3.0.1, Rubén: «remodelar todo lo que
 * queda del antiguo diseño»): the prototype's bottom sheet ([MaterialSheet]) with its heading in
 * headline-s and rows as the prototype's (16 corners, icon in a 40 square of secondary-container,
 * body-l and body-m).
 */

/** A row of a Material sheet: [lead] (40), the title and a line under it, [end]. */
@Composable
fun SheetRow(title: String, subtitle: String?, onClick: () -> Unit, lead: @Composable () -> Unit, end: @Composable () -> Unit = {}) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        lead()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        end()
    }
}

/** The 40 square of secondary-container with a symbol, the lead of a sheet's row. */
@Composable
fun SheetIcon(name: String) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(scheme.secondaryContainer), contentAlignment = Alignment.Center) {
        MSym(name, tint = scheme.onSecondaryContainer)
    }
}

/** «Añadir a una playlist»: «Nueva playlist», then your playlists (✓ the ones that already have it). */
@Composable
fun MaterialAddToPlaylist(
    playlists: List<Playlist>?,
    error: String?,
    holding: Set<String>,
    onNew: () -> Unit,
    onPick: (Playlist) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    MaterialSheet(onDismiss) { _ ->
        Text("Añadir a una playlist", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, modifier = Modifier.padding(bottom = 12.dp))
        SheetRow("Nueva playlist", null, onNew, lead = { SheetIcon("add") })
        when {
            error != null -> Text(error, style = MaterialTheme.typography.bodyMedium, color = scheme.error, modifier = Modifier.padding(16.dp))
            playlists == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { com.rubengb.kalena.ui.components.Spinner(Modifier.size(28.dp), color = scheme.primary) }
            playlists.isEmpty() -> Text("Aún no tienes playlists.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(playlists, key = { it.id }) { p ->
                    SheetRow(
                        p.name, p.songCount?.let { com.rubengb.kalena.core.pluralEs(it, "canción", "canciones") }, { onPick(p) },
                        lead = { Artwork(p.artwork, localPath = p.localCoverPath, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp), placeholderIcon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic) },
                        end = { if (p.id in holding) MSym("check_circle", tint = scheme.primary, fill = true) },
                    )
                }
            }
        }
    }
}

/**
 * The sleep timer: some minutes, the end of the song, or off ([onPick]: null off, −1 end of song).
 * Material 3 Expressive (Rubén, 17-dic, «feas y sosas»): the minutes as a row of joined buttons (as
 * the player's), big numbers; the end of the song and «Apagar» in a group of blocks.
 */
@Composable
fun MaterialSleepTimer(on: Boolean, onPick: (Int?) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    MaterialSheet(onDismiss) { close ->
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.popIn().size(56.dp).clip(CookieShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                MSym("bedtime", tint = scheme.onPrimaryContainer, size = 28.dp)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
            Column {
                Text("Temporizador", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
                Text("La música se para sola.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        Text("Dentro de…", style = MaterialTheme.typography.labelLarge, color = scheme.primary, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp, start = 4.dp))
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val all = SleepTimer.MINUTES
            all.forEachIndexed { i, m ->
                // Pressed, it widens a little, squeezes and its inner corners round up (the button group's).
                val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val press = pressAmount(source)
                Column(
                    Modifier.weight(1f + 0.25f * press).height(72.dp).squeeze(press)
                        .clip(groupedShape(i == 0, i == all.lastIndex, press, vertical = false))
                        .background(scheme.secondaryContainer)
                        .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "$m minutos") { onPick(m); close() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text("$m", style = MaterialTheme.typography.titleLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700)), color = scheme.onSecondaryContainer)
                    Text("min", style = MaterialTheme.typography.labelSmall, color = scheme.onSecondaryContainer)
                }
            }
        }
        MaterialSettingsGroup {
            val endSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            MaterialSettingRow("Al acabar la canción", "Se para cuando termine la que suena", icon = "music_note", modifier = Modifier.squeeze(pressAmount(endSource), 0.98f).clickable(interactionSource = endSource, indication = androidx.compose.material3.ripple(), role = Role.Button) { onPick(-1); close() }, end = null)
            if (on) {
                MaterialRowDivider()
                val offSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                MaterialSettingRow("Apagar el temporizador", null, icon = "timer_off", modifier = Modifier.squeeze(pressAmount(offSource), 0.98f).clickable(interactionSource = offSource, indication = androidx.compose.material3.ripple(), role = Role.Button) { onPick(null); close() }, end = null)
            }
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
    }
}

/**
 * «Personalizado» (3.3.0, Galaxy's order of the playlists placed by hand): the playlists in a list,
 * each dragged by its ☰; the new order is kept when the sheet closes (in Jellyfin, every device).
 */
@Composable
fun MaterialArrangePlaylists(playlists: List<Playlist>, onDone: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var shown: List<Playlist> by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(playlists) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = com.rubengb.kalena.ui.components.rememberListReorder(
        list,
        onMove = { from, to ->
            shown = shown.toMutableList().apply {
                val a = indexOfFirst { it.id == from }
                val b = indexOfFirst { it.id == to }
                if (a >= 0 && b >= 0) add(b, removeAt(a))
            }
        },
        onEnd = {},
    )
    MaterialSheet({ if (shown.map { it.id } != playlists.map { it.id }) onDone(shown.map { it.id }); onDismiss() }) { close ->
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Ordenar a mano", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface, modifier = Modifier.weight(1f))
            TextButton("Hecho", scheme.primary) { close() }
        }
        Text("Arrastra cada playlist por ☰ hasta su sitio.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 12.dp))
        LazyColumn(Modifier.heightIn(max = 460.dp), state = list) {
            items(shown, key = { it.id }) { p ->
                val pos = shown.indexOf(p)
                fun moveTo(t: Int) { shown = shown.toMutableList().apply { add(t, removeAt(pos)) } }
                androidx.compose.foundation.layout.Row(
                    // The others slide as one passes (as the queue's); «Subir»/«Bajar» for a screen
                    // reader (review of 3.3.0).
                    Modifier.then(if (reorder.dragging == p.id) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null))
                        .fillMaxWidth().then(Modifier.draggedRow(reorder, p.id)).background(scheme.surfaceContainerHigh).padding(vertical = 6.dp)
                        .semantics {
                            customActions = listOfNotNull(
                                if (pos > 0) androidx.compose.ui.semantics.CustomAccessibilityAction("Subir") { moveTo(pos - 1); true } else null,
                                if (pos < shown.size - 1) androidx.compose.ui.semantics.CustomAccessibilityAction("Bajar") { moveTo(pos + 1); true } else null,
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(p.artwork, localPath = p.localCoverPath, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(12.dp), placeholderIcon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic)
                    Text(p.name, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 2, modifier = Modifier.weight(1f).padding(horizontal = 16.dp))
                    Box(
                        Modifier.size(48.dp).then(Modifier.reorderHandle(reorder, p.id, immediate = true))
                            .semantics { contentDescription = "Mover ${p.name}" },
                        contentAlignment = Alignment.Center,
                    ) { MSym("drag_handle", tint = scheme.onSurfaceVariant) }
                }
            }
        }
    }
}
