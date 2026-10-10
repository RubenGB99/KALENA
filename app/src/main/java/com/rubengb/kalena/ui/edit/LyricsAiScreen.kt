package com.rubengb.kalena.ui.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.lyrics.AiNeed
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.lyricsai.AiModelsState
import com.rubengb.kalena.lyricsai.AiStage
import com.rubengb.kalena.lyricsai.AiSyncResult
import com.rubengb.kalena.lyricsai.AiSyncState
import com.rubengb.kalena.lyricsai.AiTimings
import com.rubengb.kalena.lyricsai.Dispute
import com.rubengb.kalena.lyricsai.LyricsAi
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.delay

/** The steps shown while the AI works, in order, with the stages that belong to each one. */
private enum class AiStep(val label: String, val stages: Set<String>, val weight: Float) {
    AUDIO("Preparando el audio", setOf("descarga", "audio"), 0.05f),
    VOICE("Separando la voz", setOf(AiStage.SEPARATING_LEAD.name), 0.55f),
    WORDS("Colocando las palabras", setOf(AiStage.ALIGNING.name), 0.10f),
    REVIEW("Repasando las dudosas", setOf(AiStage.SEPARATING_VOCALS.name), 0.25f),
    FINISH("Terminando", setOf(AiStage.FINISHING.name), 0.05f);

    companion object {
        fun of(stage: String?): AiStep? = entries.firstOrNull { stage in it.stages }
    }
}

/**
 * «Sincronizando con IA»: what the AI will do (only what the sources did not give), its steps as
 * it goes and the time, and the result to see in the karaoke. It runs in the background: the
 * screen can be closed and the result waits in the editor. Nothing is saved until «Guardar».
 */
@Composable
fun LyricsAiScreen(
    song: Song,
    lines: List<LyricLine>,
    need: AiNeed,
    /** Where the line times come from («LRCLIB»…), for the explanation; null: none. */
    linesFrom: String?,
    onApply: (AiSyncResult) -> Unit,
    /** [AiNeed.REFINE_WORDS]: the words two sources disagree on (only those are listened to). */
    disputes: List<Dispute> = emptyList(),
    onSkip: () -> Unit,
    onClose: () -> Unit,
) {
    val ai = LocalAppContainer.current.lyricsAi
    val flow = remember(song.id) { ai.state(song.id) }
    val state by flow.collectAsState(initial = ai.result(song.id)?.let { AiSyncState.Done(it) } ?: AiSyncState.Idle)
    val models by ai.models.state.collectAsState()
    var asking by remember { mutableStateOf(false) }
    var onlyCharging by remember { mutableStateOf(ai.onlyWhileCharging) }

    GuidePage(
        when (state) {
            is AiSyncState.Running -> "Sincronizando con IA"
            is AiSyncState.Done -> "IA terminada"
            else -> "IA rápida"
        },
        onBack = onClose,
        tag = "guide_ai",
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GuideSong(song)
            when (val s = state) {
                is AiSyncState.Running -> Running(song, s, need, linesFrom, onCancel = { ai.cancel(song.id) })
                is AiSyncState.Done -> Done(s.result, lines, onApply = { onApply(s.result) }, onDiscard = { ai.forget(song.id) })
                else -> {
                    Proposal(need, linesFrom, disputes.size, failed = (s as? AiSyncState.Failed)?.message)
                    Row(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Solo mientras se carga", style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary)
                            Text("Espera a que pongas el móvil a cargar: no gasta batería.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
                        }
                        Switch(
                            checked = onlyCharging,
                            onCheckedChange = { onlyCharging = it; ai.onlyWhileCharging = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = Sonora.colors.accent),
                        )
                    }
                    GuidePrimary(
                        when (need) {
                            AiNeed.FULL -> "Sincronizar con IA"
                            AiNeed.REFINE_WORDS -> if (disputes.size == 1) "Repasar 1 palabra con IA" else "Repasar ${disputes.size} palabras con IA"
                            else -> "Colocar las palabras con IA"
                        },
                        "guide_ai_start",
                        enabled = lines.any { it.text.isNotBlank() },
                    ) { if (models is AiModelsState.Ready) ai.start(song.id, song.title, lines, disputes) else asking = true }
                    GuideSecondary(
                        when (need) {
                            AiNeed.FULL -> "Ahora no"
                            AiNeed.REFINE_WORDS -> "Dejarlas como están"
                            else -> "Dejarla por líneas"
                        },
                        "guide_ai_skip",
                        onClick = onSkip,
                    )
                }
            }
        }
    }

    if (asking) {
        AskAiDownload(onStart = { asking = false; ai.start(song.id, song.title, lines, disputes) }, onDismiss = { asking = false })
    }
}

@Composable
private fun Proposal(need: AiNeed, linesFrom: String?, disputed: Int, failed: String?) {
    Column(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        failed?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.danger) }
        Text(
            when (need) {
                AiNeed.FULL -> "Ninguna fuente tiene tiempos para esta letra"
                AiNeed.REFINE_WORDS -> "Las fuentes no coinciden en algunas palabras"
                else -> "Tu letra ya tiene el tiempo de cada línea"
            },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Sonora.colors.textPrimary,
        )
        Text(
            when (need) {
                AiNeed.FULL -> "La IA escucha la canción entera en este móvil y pone el tiempo de cada palabra. Es lo más lento."
                AiNeed.REFINE_WORDS -> "En $disputed palabras las fuentes no coinciden (más de 0,15 s). La IA escucha solo esos trozos de la canción y, " +
                    "en cada palabra, se queda con la fuente que acierta. Lo demás no se toca. Si no está segura, la palabra se queda como está y su línea, marcada."
                else -> (linesFrom?.let { "Los tiempos de línea vienen de $it. " } ?: "") +
                    "La IA escucha la canción en este móvil y coloca cada palabra dentro de su línea, usando esos tiempos como guía."
            },
            style = MaterialTheme.typography.bodySmall,
            color = Sonora.colors.textSecondary,
        )
        Text(
            "Puedes cerrar esta pantalla y seguir usando Kalena: te avisamos al terminar. Mejor con el móvil cargando. Nada se guarda hasta que pulses «Guardar».",
            style = MaterialTheme.typography.bodySmall,
            color = Sonora.colors.textTertiary,
        )
    }
}

@Composable
private fun Running(song: Song, s: AiSyncState.Running, need: AiNeed, linesFrom: String?, onCancel: () -> Unit) {
    val ai = LocalAppContainer.current.lyricsAi
    // The step it is on (kept while it rests to cool down), and when each step started on this screen.
    var current by remember { mutableIntStateOf(-1) }
    val began = remember { mutableStateMapOf<Int, Long>() }
    val took = remember { mutableStateMapOf<Int, Long>() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val step = AiStep.of(s.stage)
    LaunchedEffect(step) {
        val i = step?.ordinal ?: return@LaunchedEffect
        if (i == current) return@LaunchedEffect
        val t = System.currentTimeMillis()
        if (current >= 0) began[current]?.let { took[current] = t - it }
        began[i] = t
        current = i
    }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val started = remember(song.id) { ai.startedAt(song.id) }
    val elapsed = started?.let { now - it }
    val done = AiStep.entries.filter { it.ordinal < current }.sumOf { it.weight.toDouble() }
    val overall = if (current < 0) 0f else (done + AiStep.entries[current].weight * s.progress).toFloat().coerceIn(0f, 1f)
    val resting = s.stage == "enfriando" || s.stage == "bateria" || s.stage == "carga"

    Column(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AiStep.entries.forEach { st ->
            // Without lines to review again, that step is skipped.
            val skipped = st.ordinal < current && st.ordinal !in began && st == AiStep.REVIEW
            if (skipped) return@forEach
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                when {
                    st.ordinal < current -> Box(Modifier.size(22.dp).clip(CircleShape).background(Sonora.colors.accent), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Sonora.colors.background, modifier = Modifier.size(15.dp))
                    }
                    st.ordinal == current -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp, color = Sonora.colors.accent)
                    else -> Box(Modifier.size(22.dp).clip(CircleShape).border(1.5.dp, Sonora.colors.divider, CircleShape))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    st.label + if (st.ordinal == current && resting) " (pausa)" else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (st.ordinal <= current) Sonora.colors.textPrimary else Sonora.colors.textTertiary,
                    modifier = Modifier.weight(1f),
                )
                took[st.ordinal]?.let { Text(AiTimings.clock(it), style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary) }
            }
        }
        if (resting) Text(LyricsAi.stageText(s.stage), style = MaterialTheme.typography.bodySmall, color = GuideAmber)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator(
                progress = { overall },
                modifier = Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Sonora.colors.accent,
                trackColor = Sonora.colors.textPrimary.copy(alpha = 0.12f),
                drawStopIndicator = {},
            )
            Spacer(Modifier.width(10.dp))
            Text("${(overall * 100).toInt()} %", style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textSecondary)
        }
        elapsed?.let { e ->
            Text("Tiempo transcurrido: ${AiTimings.clock(e)}", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
            if (overall > 0.08f && !resting) {
                val left = (e * (1 - overall) / overall).toLong()
                Text("Tiempo restante aproximado: ${AiTimings.clock(left)}", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
            }
        }
    }
    Row(
        Modifier.fillMaxWidth().clip(KalenaShapes.container).background(Sonora.colors.accent.copy(alpha = 0.10f))
            .border(1.dp, Sonora.colors.accent.copy(alpha = 0.5f), KalenaShapes.container).padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(if (need == AiNeed.FULL) "Canción entera" else "Procesamiento selectivo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = Sonora.colors.accent)
            Text(
                if (need == AiNeed.FULL) "Ninguna fuente tenía tiempos: la IA escucha toda la canción."
                else if (need == AiNeed.REFINE_WORDS) "Se reutilizan los tiempos de las fuentes y la IA solo escucha los trozos con palabras en duda."
                else "Se reutilizan los tiempos de línea" + (linesFrom?.let { " de $it" } ?: "") + " y la IA solo coloca las palabras dentro de cada línea.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
            )
        }
    }
    Text(
        "Puedes cerrar esta pantalla y seguir usando Kalena: te avisamos al terminar.",
        style = MaterialTheme.typography.bodySmall,
        color = Sonora.colors.textTertiary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    GuideSecondary("Cancelar", "guide_ai_cancel", onClick = onCancel)
}

@Composable
private fun Done(r: AiSyncResult, lines: List<LyricLine>, onApply: () -> Unit, onDiscard: () -> Unit) {
    Column(Modifier.fillMaxWidth().glass(KalenaShapes.container).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (r.fromLibrary) {
            Text("Preparado por «Karaoke para toda la biblioteca».", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.accent, modifier = Modifier.testTag("ai_sync_from_library"))
        }
        Text(
            if (r.disputed > 0) "${r.disputed} palabras repasadas" else "${r.timedLines} de ${r.totalLines} líneas palabra a palabra",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = Sonora.colors.textPrimary,
        )
        if (r.disputed > 0) {
            Text(
                "${r.changed} con el tiempo de la otra fuente y ${r.confirmed} confirmadas; las demás se quedan como estaban.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
            )
        }
        Text(
            (if (r.doubtful.isNotEmpty()) "Las ${r.doubtful.size} líneas de las que no estaba segura se quedan como estaban y las verás marcadas. " else "") +
                "Tardó ${AiTimings.clock(r.seconds * 1000L)}. Aún no está guardado.",
            style = MaterialTheme.typography.bodySmall,
            color = Sonora.colors.textSecondary,
        )
        val changed = r.base != null && r.base != com.rubengb.kalena.data.edit.LrcWriter.write(
            com.rubengb.kalena.domain.model.Lyrics(lines, com.rubengb.kalena.data.edit.LrcWriter.syncOf(lines), "Jellyfin"),
        )
        if (changed) {
            Text("La letra ha cambiado desde que la IA la preparó: al usarla se perderían esos cambios.", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.danger)
        }
        r.timings?.let { Text(timingsText(it), style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"), color = Sonora.colors.textTertiary) }
    }
    GuidePrimary("Ver el karaoke", "ai_sync_apply", onClick = onApply)
    GuideSecondary("Descartar", "guide_ai_discard", onClick = onDiscard)
}
