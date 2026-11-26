package com.rubengb.kalena.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
            Text("Sincronizar letra", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(song.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) { SyncBody(song) }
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

/** «Como viene», «0,5 s antes», «1,2 s después». */
internal fun syncLabel(offsetMs: Long): String {
    if (offsetMs == 0L) return "La letra va como viene"
    val s = "%.1f".format(java.util.Locale.forLanguageTag("es-ES"), kotlin.math.abs(offsetMs) / 1000.0)
    return "La letra sale $s s " + if (offsetMs < 0) "antes" else "después"
}
