package com.rubengb.kalena.ui.edit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.lyricsai.AiModelsState
import com.rubengb.kalena.lyricsai.AiSyncState
import com.rubengb.kalena.lyricsai.AiTimings
import com.rubengb.kalena.lyricsai.LyricsAi
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.launch

/**
 * «Sincronizar palabras con IA» in the lyrics editor: the lyric written here gets the time of
 * every word, worked out on this device in the background. The result is offered here to apply
 * (then «Guardar» saves it in Jellyfin like any edit) or to discard.
 */
@Composable
fun AiSyncCard(song: Song, lines: List<LyricLine>, onApply: (lines: List<LyricLine>, doubtful: Set<Int>) -> Unit) {
    val ai = LocalAppContainer.current.lyricsAi
    val scope = rememberCoroutineScope()
    val flow = remember(song.id) { ai.state(song.id) }
    val state by flow.collectAsState(initial = AiSyncState.Idle)
    val models by ai.models.state.collectAsState()
    var asking by remember { mutableStateOf(false) }
    var tips by remember { mutableStateOf(false) }
    var onlyCharging by remember { mutableStateOf(ai.onlyWhileCharging) }
    val hasLyrics = lines.any { it.text.isNotBlank() }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).glass(KalenaShapes.container).padding(14.dp).testTag("ai_sync"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Sincronizar palabras con IA", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
        }
        Spacer(Modifier.padding(3.dp))
        when (val s = state) {
            is AiSyncState.Running -> {
                Text(LyricsAi.stageText(s.stage), style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary)
                Spacer(Modifier.padding(4.dp))
                if (s.stage == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Sonora.colors.accent)
                else LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth(), color = Sonora.colors.accent)
                Spacer(Modifier.padding(4.dp))
                Text(
                    "Puedes cerrar esta ventana y seguir usando Kalena: te avisaremos al terminar. Mejor con el móvil cargando.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textTertiary,
                )
                TextButton(onClick = { ai.cancel(song.id) }) { Text("Cancelar", color = Sonora.colors.danger) }
            }
            is AiSyncState.Done -> {
                val r = s.result
                // Made from other lyrics than the ones here now (edited since): applying it would undo that.
                val changed = r.base != null && r.base != LrcWriter.write(Lyrics(lines, LrcWriter.syncOf(lines), "Jellyfin"))
                if (r.fromLibrary) {
                    Text(
                        "Preparado por «Karaoke para toda la biblioteca». Todavía no está guardado.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.accent,
                        modifier = Modifier.testTag("ai_sync_from_library"),
                    )
                    Spacer(Modifier.padding(2.dp))
                }
                Text(
                    "Lista: ${r.timedLines} de ${r.totalLines} líneas sincronizadas palabra por palabra. " +
                        "Las demás se quedan como estaban.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Sonora.colors.textPrimary,
                )
                if (changed) {
                    Spacer(Modifier.padding(2.dp))
                    Text(
                        "La letra ha cambiado desde que la IA la preparó: al aplicarla se perderían esos cambios.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.danger,
                        modifier = Modifier.testTag("ai_sync_changed"),
                    )
                }
                Row {
                    TextButton(onClick = { onApply(r.lines, r.doubtful.toSet()); ai.forget(song.id) }, modifier = Modifier.testTag("ai_sync_apply")) {
                        Text(if (changed) "Aplicar igualmente" else "Aplicar", color = if (changed) Sonora.colors.danger else Sonora.colors.accent)
                    }
                    TextButton(onClick = { ai.forget(song.id) }) { Text("Descartar", color = Sonora.colors.textSecondary) }
                }
                Text("Después pulsa «Guardar» para guardarla en Jellyfin.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
                r.timings?.let { TimingsDetails(it) }
            }
            else -> {
                if (s is AiSyncState.Failed) {
                    Text(s.message, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.danger)
                    Spacer(Modifier.padding(2.dp))
                }
                Text(
                    "La IA escucha la canción en este móvil y coloca cada palabra de la letra en su momento. " +
                        "Pon los coros entre paréntesis para que los sincronice aparte.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { if (models is AiModelsState.Ready) ai.start(song.id, song.title, lines) else asking = true },
                        enabled = hasLyrics,
                        modifier = Modifier.testTag("ai_sync_start"),
                    ) {
                        Text(if (hasLyrics) "Sincronizar" else "Escribe primero la letra", color = if (hasLyrics) Sonora.colors.accent else Sonora.colors.textTertiary)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { tips = !tips }, modifier = Modifier.testTag("ai_sync_tips")) {
                        Text(if (tips) "Ocultar consejos" else "Consejos", color = Sonora.colors.textSecondary)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Solo mientras se carga", style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary)
                        Text(
                            "Espera a que pongas el móvil a cargar para empezar: no gasta batería.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Sonora.colors.textTertiary,
                        )
                    }
                    Switch(
                        checked = onlyCharging,
                        onCheckedChange = { onlyCharging = it; ai.onlyWhileCharging = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Sonora.colors.accent),
                        modifier = Modifier.testTag("ai_only_charging"),
                    )
                }
                AnimatedVisibility(tips) {
                    Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp)) {
                        TIPS.forEach { tip ->
                            Row(Modifier.padding(vertical = 3.dp)) {
                                Text("•", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.accent, modifier = Modifier.width(14.dp))
                                Text(tip, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (asking) {
        AskAiDownload(onStart = { asking = false; scope.launch { ai.start(song.id, song.title, lines) } }, onDismiss = { asking = false })
    }
}

/** The first time: the AI is downloaded (its size, read from the models' list) before the sync starts. */
@Composable
internal fun AskAiDownload(onStart: () -> Unit, onDismiss: () -> Unit) {
    val ai = LocalAppContainer.current.lyricsAi
    val models by ai.models.state.collectAsState()
    LaunchedEffect(Unit) { ai.models.checkSize() }
    val bytes = (models as? AiModelsState.Missing)?.bytes
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Descargar la IA") },
        text = {
            Text(
                "La primera vez Kalena descarga los modelos de IA" +
                    (bytes?.let { " (" + formatSize(it) + ")" } ?: "") +
                    ". Mejor con Wi-Fi. Después se queda en el móvil, funciona sin límites y puedes borrarla en Ajustes → Letras.",
            )
        },
        confirmButton = { TextButton(onClick = onStart) { Text("Descargar y sincronizar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Ahora no") } },
    )
}

/** How to write the lyric so the AI places every word well. */
private val TIPS = listOf(
    "Escríbela tal y como se canta: los estribillos enteros cada vez que suenan, sin «(x2)», «[Estribillo]» ni «Verso 1».",
    "Los coros, entre paréntesis. Los «oh», «yeah» o «eh» del cantante, escríbelos si se oyen claros.",
    "Las palabras como se pronuncian: «pa'» o «na'» si es lo que dice.",
    "Si la letra ya tiene tiempos por línea, la IA los usa como guía y acierta más. Puedes marcarlos reproduciéndola arriba.",
)

internal fun formatSize(bytes: Long): String =
    if (bytes >= 1_000_000_000) String.format(java.util.Locale("es", "ES"), "%.1f GB", bytes / 1e9)
    else "${bytes / 1_000_000} MB"

/** «Detalles»: how long each part of the sync took on this phone, to compare with the same song later. */
@Composable
private fun TimingsDetails(t: AiTimings) {
    var open by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val text = remember(t) { timingsText(t) }
    TextButton(onClick = { open = !open }, modifier = Modifier.testTag("ai_sync_details")) {
        Text(if (open) "Ocultar detalles" else "Detalles", color = Sonora.colors.textSecondary)
    }
    AnimatedVisibility(open) {
        Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp)) {
            Text(text, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = Sonora.colors.textSecondary)
            TextButton(onClick = { clipboard.setText(AnnotatedString(text)) }) { Text("Copiar", color = Sonora.colors.accent) }
        }
    }
}

internal fun timingsText(t: AiTimings): String = buildString {
    appendLine("${t.device}")
    appendLine("Canción: ${AiTimings.clock(t.songSeconds * 1000L)}")
    t.parts().forEach { (name, ms) -> appendLine("$name: ${AiTimings.clock(ms)}") }
    appendLine("Total: ${AiTimings.clock(t.totalMs)}")
    appendLine("  de ello, cargar los modelos: ${AiTimings.clock(t.loadMs)}")
    appendLine("  de ello, descansos (calor o batería): ${AiTimings.clock(t.restingMs)}")
    appendLine("Memoria máxima: ${t.peakMemoryMb} MB")
    if (t.modelsDownloadMs > 0) append("Descarga de la IA (solo la primera vez, aparte): ${AiTimings.clock(t.modelsDownloadMs)}")
}
