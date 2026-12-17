package com.rubengb.kalena.ui.player

import com.rubengb.kalena.ui.material.popIn
import com.rubengb.kalena.ui.material.squeeze
import androidx.compose.ui.platform.testTag
import androidx.compose.material3.LocalContentColor
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import com.rubengb.kalena.ui.components.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/**
 * «Sincronizar letra» (3.6.8, Jorge, 26-nov): moves this song's lyrics earlier or later, in steps
 * of a tenth and of half a second, while the line being sung shows under it (if the song plays),
 * so the change is seen at once. Kept for the song on every device (LyricsOffsets).
 */
@Composable
fun LyricsSyncSheet(song: Song, onDismiss: () -> Unit) {
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialSheet(onDismiss) { _ ->
            val scheme = MaterialTheme.colorScheme
            // Material 3 Expressive (Rubén, 17-dic): a shaped picture by the title, the offset big,
            // the line being sung in a card and the four steps as joined buttons (as the timer's).
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(
                    Modifier.popIn().size(52.dp).clip(com.rubengb.kalena.ui.material.CookieShape).background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) { com.rubengb.kalena.ui.material.MSym("sync", tint = scheme.onPrimaryContainer) }
                androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Sincronizar letra", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
                    Text(song.title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 16.dp)) { MaterialSyncBody(song) }
        }
    } else {
        com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, com.rubengb.kalena.ui.components.SheetHeader.Picture(song.artwork, "Sincronizar letra", song.title)) {
            Column(Modifier.padding(horizontal = 24.dp).verticalScroll(rememberScrollState())) { SyncBody(song) }
        }
    }
}

@Composable
private fun ColumnScope.SyncBody(song: Song) {
    val container = LocalAppContainer.current
    val offsets by container.lyricsOffsets.offsets.collectAsStateWithLifecycle()
    val offset = offsets[song.id] ?: 0L
    val state by container.player.state.collectAsStateWithLifecycle()
    val playing = state.current?.id == song.id
    val scheme = MaterialTheme.colorScheme
    Text(syncLabel(offset), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.padding(bottom = 4.dp))
    Text(
        if (playing) "Mira la línea de abajo mientras suena y ajústala hasta que salga a la vez que la voz."
        else "Pon la canción para ver el cambio mientras suena.",
        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
    )
    if (playing) {
        // The line being sung, as the lyrics show it (moved), in the sheet's own colours (Galaxy's
        // light sheet too: the review of 26-nov) and without asking for a translation.
        val shown = rememberPreviewLyrics(song)?.takeIf { it.first == song.id }?.second
        if (shown != null) {
            var position by remember { mutableLongStateOf(container.player.currentPositionNow()) }
            LaunchedEffect(shown) { while (true) withFrameMillis { t -> position = container.player.voicePosition(t) } }
            val i = shown.activeLineIndex(position)
            val line = (i downTo 0).firstOrNull { shown.lines[it].text.isNotBlank() }?.let { shown.lines[it].text } ?: "…"
            Text(
                line, style = MaterialTheme.typography.titleLarge, color = scheme.primary, maxLines = 2,
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = 64.dp),
            )
        }
    }
    fun move(by: Long) = container.lyricsOffsets.move(song.id, by)
    StepRow("Que salga antes", listOf("0,5 s" to -500L, "0,1 s" to -100L), ::move)
    StepRow("Que salga después", listOf("0,1 s" to 100L, "0,5 s" to 500L), ::move)
    if (offset != 0L) {
        TextButton(onClick = { container.lyricsOffsets.set(song.id, 0L) }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp)) { Text("Dejarla como venía") }
    }
    Text(
        "Se guarda para esta canción en todos tus dispositivos.",
        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp),
    )
}

@Composable
private fun StepRow(label: String, steps: List<Pair<String, Long>>, onStep: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        steps.forEach { (text, by) -> FilledTonalButton(onClick = { onStep(by) }) { Text(text) } }
    }
}

@Composable
private fun ColumnScope.MaterialSyncBody(song: Song) {
    val container = LocalAppContainer.current
    val offsets by container.lyricsOffsets.offsets.collectAsStateWithLifecycle()
    val offset = offsets[song.id] ?: 0L
    val state by container.player.state.collectAsStateWithLifecycle()
    val playing = state.current?.id == song.id
    val scheme = MaterialTheme.colorScheme
    // The offset, big: «0,5 s» and under it «antes» / «después» / «como viene».
    Column(
        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
            .background(androidx.compose.animation.animateColorAsState(if (offset == 0L) scheme.surfaceContainerHigh else scheme.primaryContainer, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "syncCard").value)
            .padding(vertical = 18.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val fg = if (offset == 0L) scheme.onSurface else scheme.onPrimaryContainer
        val amount = if (offset == 0L) "0,0 s" else "%.1f s".format(java.util.Locale.forLanguageTag("es-ES"), kotlin.math.abs(offset) / 1000.0)
        // The amount rolls to its new value: up when the lyrics go later, down when earlier.
        var before by remember { mutableLongStateOf(offset) }
        val later = offset >= before
        androidx.compose.runtime.SideEffect { before = offset }
        com.rubengb.kalena.ui.material.RollingText(amount, later, MaterialTheme.typography.displaySmall, fg, Modifier.testTag("lyrics_sync_amount"))
        com.rubengb.kalena.ui.material.RollingText(
            when { offset == 0L -> "La letra va como viene"; offset < 0 -> "La letra sale antes"; else -> "La letra sale después" },
            later, MaterialTheme.typography.bodyMedium, fg.copy(alpha = 0.85f),
        )
    }
    if (playing) {
        val shown = rememberPreviewLyrics(song)?.takeIf { it.first == song.id }?.second
        if (shown != null) {
            var position by remember { mutableLongStateOf(container.player.currentPositionNow()) }
            LaunchedEffect(shown) { while (true) withFrameMillis { t -> position = container.player.voicePosition(t) } }
            val i = shown.activeLineIndex(position)
            val line = (i downTo 0).firstOrNull { shown.lines[it].text.isNotBlank() }?.let { shown.lines[it].text } ?: "…"
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp))
                    .background(scheme.surfaceContainerHigh).padding(16.dp),
            ) {
                Text("Suena ahora", style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                // Each new line rises in as the old one leaves.
                com.rubengb.kalena.ui.material.RollingText(line, true, MaterialTheme.typography.titleLarge, scheme.onSurface, Modifier.padding(top = 4.dp).heightIn(min = 56.dp))
            }
        }
    }
    Text(
        if (playing) "Mira la línea mientras suena y ajústala hasta que salga a la vez que la voz."
        else "Pon la canción para ver el cambio mientras suena.",
        style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp),
    )
    // Four joined buttons: earlier on the left, later on the right.
    val steps = listOf(Triple("0,5", "antes", -500L), Triple("0,1", "antes", -100L), Triple("0,1", "después", 100L), Triple("0,5", "después", 500L))
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        steps.forEachIndexed { k, (n, word, by) ->
            // Pressed: wider, squeezed, inner corners rounded up (the button group's).
            val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            val press = com.rubengb.kalena.ui.material.pressAmount(source)
            val shape = com.rubengb.kalena.ui.material.groupedShape(k == 0, k == steps.lastIndex, press, vertical = false)
            val bg = if (by < 0) scheme.secondaryContainer else scheme.tertiaryContainer
            val fg = if (by < 0) scheme.onSecondaryContainer else scheme.onTertiaryContainer
            Column(
                Modifier.weight(1f + 0.25f * press).height(76.dp).squeeze(press).clip(shape).background(bg)
                    .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "$n segundos $word") { container.lyricsOffsets.move(song.id, by) }
                    .testTag("lyrics_sync_$by"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                com.rubengb.kalena.ui.material.MSym(if (by < 0) "fast_rewind" else "fast_forward", tint = fg)
                Text("$n s", style = MaterialTheme.typography.titleMedium, color = fg)
                Text(word, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.85f))
            }
        }
    }
    com.rubengb.kalena.ui.material.GrowIn(offset != 0L, Modifier.align(Alignment.CenterHorizontally)) {
        androidx.compose.material3.FilledTonalButton(
            onClick = { container.lyricsOffsets.set(song.id, 0L) },
            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
            modifier = Modifier.padding(top = 12.dp),
        ) {
            com.rubengb.kalena.ui.material.MSym("restart_alt", tint = LocalContentColor.current)
            androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
            Text("Dejarla como venía")
        }
    }
    Text(
        "Se guarda para esta canción en todos tus dispositivos.",
        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
    )
}

/** «Como viene», «0,5 s antes», «1,2 s después». */
internal fun syncLabel(offsetMs: Long): String {
    if (offsetMs == 0L) return "La letra va como viene"
    val s = "%.1f".format(java.util.Locale.forLanguageTag("es-ES"), kotlin.math.abs(offsetMs) / 1000.0)
    return "La letra sale $s s " + if (offsetMs < 0) "antes" else "después"
}
