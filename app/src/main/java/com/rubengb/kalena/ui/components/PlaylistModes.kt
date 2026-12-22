package com.rubengb.kalena.ui.components

import com.rubengb.kalena.ui.material.chosen
import com.rubengb.kalena.ui.material.onChosen

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.settings.ScreenMode
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * Where each playlist shows (Jorge, 8-dic, «por playlist»): Móvil, Tablet and Coche, chosen in the
 * playlist's menu. This keeps the ones of the mode in use; the order and everything else stay as
 * they are (only what is drawn is filtered, never what is stored).
 */
@Composable
fun rememberPlaylistsHere(): (List<Playlist>) -> List<Playlist> {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    // What another device chose (Jorge, 9-dic): fetched when a list of playlists opens.
    androidx.compose.runtime.LaunchedEffect(Unit) { container.playlistModesSync.pull() }
    val mode = settings.effectiveScreenMode(LocalConfiguration.current.smallestScreenWidthDp >= 600)
    val chosen = settings.playlistModes
    return remember(mode, chosen) {
        { all -> if (chosen.isEmpty()) all else all.filter { mode in settings.playlistModesOf(it.id) } }
    }
}

/** The modes a playlist shows in, to tick (at least one, or it would vanish everywhere). */
@Composable
fun PlaylistModesDialog(playlistId: String, name: String, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    // The latest from the other devices first (it may have changed there).
    androidx.compose.runtime.LaunchedEffect(Unit) { container.playlistModesSync.pull(force = true) }
    // What another device chose shows here, until the boxes are touched (then what is ticked stays).
    var touched by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(settings.playlistModesOf(playlistId)) }
    val fromSettings = settings.playlistModesOf(playlistId)
    if (!touched && picked != fromSettings) picked = fromSettings
    val save = { close: Boolean ->
        val chosen = picked
        container.appScope.launch {
            val all = chosen.size == ScreenMode.entries.size
            // Here and on every device of the account (Jorge, 9-dic).
            container.playlistModesSync.push(playlistId, if (all) null else ScreenMode.entries.filter { it in chosen }.joinToString(",") { it.name })
        }
        // MaterialDialog closes itself before onConfirm.
        if (close) onDismiss()
    }
    val body: @Composable () -> Unit = {
        Column {
            Text(
                "Elige en qué modos aparece «$name». Donde no aparezca la puedes encontrar en Buscar y volver a marcarla aquí.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            if (Sonora.visual.material) {
                // 3.8.0 (Rubén, 17-dic): each mode a block that lights up with a tick when it is on.
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                    ScreenMode.entries.forEachIndexed { k, mode ->
                        val on = mode in picked
                        val locked = on && picked.size == 1
                        val scheme = MaterialTheme.colorScheme
                        val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        val press = com.rubengb.kalena.ui.material.pressAmount(source)
                        val bg by androidx.compose.animation.animateColorAsState(if (on) scheme.chosen else scheme.surfaceContainerHighest, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "mode")
                        val fg = if (on) scheme.onChosen else scheme.onSurface
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).squeeze(press, 0.98f)
                                .clip(com.rubengb.kalena.ui.material.groupedShape(k == 0, k == ScreenMode.entries.lastIndex, press)).background(bg)
                                .toggleable(value = on, enabled = !locked, interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Checkbox) { touched = true; picked = if (on) picked - mode else picked + mode }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge, color = fg, modifier = Modifier.weight(1f))
                            // The last one on cannot be taken off: its tick dimmed, as Galaxy's greyed box.
                            com.rubengb.kalena.ui.material.PopSymbol(if (on) "check_circle" else "add_circle_outline", tint = if (locked) fg.copy(alpha = 0.45f) else if (on) fg else scheme.onSurfaceVariant)
                        }
                    }
                }
            } else ScreenMode.entries.forEach { mode ->
                val on = mode in picked
                // The last one ticked stays: a playlist in no mode would be lost.
                val locked = on && picked.size == 1
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !locked, role = Role.Checkbox) { touched = true; picked = if (on) picked - mode else picked + mode }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = null, enabled = !locked)
                    Text(mode.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialDialog(
            icon = "playlist_play", title = "Dónde aparece", text = null, confirm = "Guardar",
            onConfirm = { save(false) }, onDismiss = onDismiss, body = body,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Dónde aparece") },
        text = body,
        confirmButton = { TextButton(onClick = { save(true) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
