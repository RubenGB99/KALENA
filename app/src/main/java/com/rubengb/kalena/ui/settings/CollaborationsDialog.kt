package com.rubengb.kalena.ui.settings

import com.rubengb.kalena.ui.material.chosen
import com.rubengb.kalena.ui.material.onChosen

import androidx.compose.animation.togetherWith
import com.rubengb.kalena.ui.material.riseIn
import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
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
import com.rubengb.kalena.ui.components.StyleTextButton as TextButton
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
            icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("group") } } else null,
            title = { Text("Separar colaboraciones") },
            text = { if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogNote(state.error, symbol = "error") else Text(state.error) },
            confirmButton = { TextButton(onClick = onDismiss) { Text("Cerrar") } },
        )
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("group") } } else null,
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
    if (Sonora.visual.material) {
        MaterialReadyDialog(ready, whole, toSplit, whitelist, onSplit, onDismiss)
        return
    }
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

/**
 * Material 3 Expressive (Rubén, 17-dic, «feas y sosas… más intuitivas»): each artist in a block
 * showing what it becomes, the names as pills; a tap marks it «Un solo artista» (coloured, with a
 * tick) instead of a small box to tick.
 */
@Composable
private fun MaterialReadyDialog(
    ready: CollaborationSplitter.State.Ready,
    whole: MutableList<String>,
    toSplit: Int,
    whitelist: List<String>,
    onSplit: (CollaborationSplitter.State.Ready, Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { com.rubengb.kalena.ui.material.MaterialDialogIcon("group") },
        title = { Text("Separar colaboraciones") },
        text = {
            Column {
                if (ready.candidates.isEmpty()) {
                    Text("No hay artistas con varios nombres juntos. Se dejará activado en Jellyfin para que la música que añadas se separe sola.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Jellyfin separará estos artistas en uno por nombre, cada uno con su página.", style = MaterialTheme.typography.bodyMedium)
                    com.rubengb.kalena.ui.material.MaterialDialogNote(
                        "Toca los que son un solo artista aunque lleven coma, como «Tyler, The Creator». Reproducciones y favoritos no se tocan.",
                        Modifier.padding(top = 12.dp), symbol = "info",
                    )
                    Spacer(Modifier.height(12.dp))
                    val seen = com.rubengb.kalena.ui.material.rememberRiseSeen()
                    LazyColumn(Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        items(ready.candidates.size, key = { ready.candidates[it].id }) { k ->
                            val c = ready.candidates[k]
                            val keep = c.name in whole
                            // Pressed, it squeezes and rounds up; the tick pops in, the names swap with a fade.
                            val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            val press = com.rubengb.kalena.ui.material.pressAmount(source)
                            val shape = com.rubengb.kalena.ui.material.groupedShape(k == 0, k == ready.candidates.lastIndex, press)
                            val bg by androidx.compose.animation.animateColorAsState(if (keep) scheme.chosen else scheme.surfaceContainerHighest, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "whole")
                            val fg = if (keep) scheme.onChosen else scheme.onSurface
                            Row(
                                Modifier.riseIn(k, seen, c.id).fillMaxWidth().squeeze(press, 0.98f).clip(shape).background(bg)
                                    .toggleable(value = keep, interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Checkbox) { if (keep) whole.remove(c.name) else whole.add(c.name) }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(c.name, style = MaterialTheme.typography.bodyLarge, color = fg)
                                    androidx.compose.animation.AnimatedContent(keep, transitionSpec = {
                                        (androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.effects()) + androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.spatial(), initialScale = 0.9f))
                                            .togetherWith(androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()))
                                            .using(androidx.compose.animation.SizeTransform(clip = false))
                                    }, label = "whole") { one ->
                                    if (one) {
                                        Text("Un solo artista", style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.85f))
                                    } else {
                                        Row(Modifier.horizontalScroll(androidx.compose.foundation.rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Collaborations.split(c.name, ready.delimiters, whitelist).forEach { part ->
                                                Text(
                                                    part, style = MaterialTheme.typography.labelMedium, color = scheme.onTertiaryContainer, maxLines = 1,
                                                    modifier = Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(50)).background(scheme.tertiaryContainer).padding(horizontal = 10.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                com.rubengb.kalena.ui.material.PopSymbol(if (keep) "check_circle" else "group", tint = if (keep) fg else scheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            com.rubengb.kalena.ui.material.MaterialDialogButton(
                if (ready.candidates.isEmpty()) "Activar" else "Separar ${pluralEs(toSplit, "artista", "artistas")}",
                onClick = { onSplit(ready, whole.toSet()) },
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
