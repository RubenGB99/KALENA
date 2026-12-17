package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.pluralEs
import com.rubengb.kalena.data.library.CollaborationSplitter
import com.rubengb.kalena.data.library.Collaborations
import com.rubengb.kalena.ui.theme.Sonora

/**
 * «Separar colaboraciones» (Rubén, 15-oct): the artists of the library with several names joined,
 * each with what it will become; the ones ticked as «Un solo artista» are kept whole (Jellyfin's
 * «lista blanca»), e.g. «Tyler, The Creator».
 */
@Composable
fun CollaborationsDialog(
    state: CollaborationSplitter.State?,
    onSplit: (CollaborationSplitter.State.Ready, Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    when (state) {
        is CollaborationSplitter.State.Ready -> ReadyDialog(state, onSplit, onDismiss)
        is CollaborationSplitter.State.Failed -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Separar colaboraciones") },
            text = { Text(state.error) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        )
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Separar colaboraciones") },
            text = {
                Column {
                    Text("Buscando en Jellyfin los artistas con varios nombres juntos…")
                    Spacer(Modifier.height(16.dp))
                    com.rubengb.kalena.ui.components.LineProgress(null, Modifier.fillMaxWidth(), color = Sonora.colors.accent)
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun ReadyDialog(
    ready: CollaborationSplitter.State.Ready,
    onSplit: (CollaborationSplitter.State.Ready, Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val whole = remember(ready) { mutableStateListOf<String>().apply { addAll(ready.candidates.filter { it.whole }.map { it.name }) } }
    val whitelist = ready.whitelistWith(whole)
    val toSplit = ready.candidates.count { it.name !in whole && Collaborations.split(it.name, ready.delimiters, whitelist).size > 1 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Separar colaboraciones") },
        text = {
            Column {
                Text(
                    if (ready.candidates.isEmpty()) {
                        "No hay artistas con varios nombres juntos. Se dejará activado en Jellyfin para que la música que añadas se separe sola."
                    } else {
                        "Jellyfin separará estos artistas en uno por nombre, cada uno con su página, en Jellyfin y en todas tus apps. " +
                            "Marca los que son un solo artista aunque lleven coma (como «Tyler, The Creator»). " +
                            "Las canciones afectadas se vuelven a leer de sus archivos; reproducciones y favoritos no se tocan."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (ready.candidates.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(Modifier.heightIn(max = 340.dp)) {
                        items(ready.candidates, key = { it.id }) { c ->
                            val keep = c.name in whole
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Checkbox) { if (keep) whole.remove(c.name) else whole.add(c.name) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = keep, onCheckedChange = null)
                                Spacer(Modifier.width(8.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(c.name, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary)
                                    Text(
                                        if (keep) "Un solo artista" else Collaborations.split(c.name, ready.delimiters, whitelist).joinToString("  ·  "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Sonora.colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSplit(ready, whole.toSet()) }) {
                Text(if (ready.candidates.isEmpty()) "Activar" else "Separar ${pluralEs(toSplit, "artista", "artistas")}")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
