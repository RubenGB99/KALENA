package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.lyricsai.LibraryLyricsRun
import com.rubengb.kalena.lyricsai.LibraryLyricsWorker
import com.rubengb.kalena.lyricsai.LyricsAi
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora
import java.util.Locale

/**
 * Settings → Letras → «Karaoke para toda la biblioteca»: starts [com.rubengb.kalena.lyricsai.LibraryLyrics]
 * and shows how far it is (lyrics added, songs that already had them, without lyrics, AI results
 * waiting for review) and what it is doing now.
 */
@Composable
internal fun LibraryLyricsSetting() {
    val lib = LocalAppContainer.current.libraryLyrics
    var on by remember { mutableStateOf(lib.enabled) }
    var useAi by remember { mutableStateOf(lib.useAi) }
    val data by lib.data.collectAsState()
    val runFlow = remember { lib.run() }
    val run by runFlow.collectAsState(initial = LibraryLyricsRun.Idle)

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).testTag("library_lyrics")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Preparar todas las canciones", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Sonora.colors.textPrimary)
        }
        Spacer(Modifier.padding(3.dp))
        if (!on) {
            Text(
                "Sin ir canción por canción: a las canciones que no tienen ninguna letra, Kalena les busca en LRCLIB una " +
                    "sincronizada y la guarda en Jellyfin, así que tienen karaoke en todos tus dispositivos. Después, si quieres, " +
                    "la IA les prepara los tiempos palabra a palabra mientras el móvil carga con Wi-Fi; eso no se guarda hasta " +
                    "que lo revises en Editar → Letra.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
            )
            Spacer(Modifier.padding(2.dp))
            Text(
                "Las canciones que ya tienen letra no se tocan nunca. A lrclib.net solo se envían título, artista, álbum y " +
                    "duración (nunca tus credenciales).",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textTertiary,
            )
            TextButton(onClick = { lib.start(); on = true }, modifier = Modifier.testTag("library_lyrics_start")) {
                Text("Empezar", color = Sonora.colors.accent)
            }
            return@Column
        }

        val sum = data.summary()
        if (sum.total > 0) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat(sum.added, "letras añadidas", Sonora.colors.accent)
                Stat(sum.untouched, "ya tenían letra", Sonora.colors.textPrimary)
                Stat(sum.without, "sin letra", Sonora.colors.textTertiary)
            }
        }
        val pending = data.pending()
        if (pending.isNotEmpty()) {
            Text(
                "Pendientes de revisar (${count(pending.size)}): la IA ha preparado los tiempos palabra a palabra, sin guardarlos. " +
                    "Ábrelas en Editar → Letra para aplicarlos o descartarlos.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textPrimary,
                modifier = Modifier.padding(bottom = 4.dp).testTag("library_lyrics_pending"),
            )
            pending.take(PENDING_SHOWN).forEach { id ->
                Text("• " + (data.songs[id]?.title ?: id), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
            }
            if (pending.size > PENDING_SHOWN) {
                Text("y ${count(pending.size - PENDING_SHOWN)} más", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
            }
            Spacer(Modifier.padding(3.dp))
        }
        val status: String
        var progress: Float? = null
        when (val r = run) {
            is LibraryLyricsRun.Finding -> {
                status = if (r.total > 0) "Mirando qué canciones no tienen letra: ${count(r.done)} de ${count(r.total)}…" else "Mirando qué canciones no tienen letra…"
                progress = if (r.total > 0) r.done.toFloat() / r.total else 0f
            }
            is LibraryLyricsRun.Syncing -> {
                status = "IA preparando «${r.title}» (quedará pendiente de revisar). ${LyricsAi.stageText(r.stage)}"
                progress = r.progress
            }
            LibraryLyricsRun.WaitingCharger ->
                status = "La IA sigue con las ${count(data.forAi().size)} letras añadidas que quedan cuando pongas el móvil a cargar con Wi-Fi."
            LibraryLyricsRun.Idle -> status = when {
                sum.total == 0 -> "Empezará en cuanto haya conexión."
                useAi && data.forAi().isNotEmpty() -> "Quedan ${count(data.forAi().size)} letras añadidas por preparar con la IA."
                else -> "Al día. Las canciones nuevas se miran cada día mientras el móvil carga."
            }
        }
        Text(status, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, modifier = Modifier.testTag("library_lyrics_status"))
        progress?.let {
            Spacer(Modifier.padding(3.dp))
            if (it <= 0f) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Sonora.colors.accent)
            else LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth(), color = Sonora.colors.accent)
        }
        if (data.problem == LibraryLyricsWorker.NO_PERMISSION) {
            Spacer(Modifier.padding(3.dp))
            Text(
                "Tu usuario de Jellyfin no puede guardar letras. En Jellyfin: Panel de control → Usuarios → tu usuario → " +
                    "«Permitir la gestión de letras», y luego «Buscar ahora».",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.danger,
            )
        }

        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Palabra a palabra con IA", style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary)
                Text(
                    "Solo para las letras que añade Kalena, con el móvil cargando y con Wi-Fi. El resultado espera a que lo revises; " +
                        "no se guarda solo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textTertiary,
                )
            }
            Switch(
                checked = useAi,
                onCheckedChange = { useAi = it; lib.useAi = it },
                colors = SwitchDefaults.colors(checkedTrackColor = Sonora.colors.accent),
                modifier = Modifier.testTag("library_lyrics_ai"),
            )
        }
        Row {
            TextButton(onClick = { lib.start() }, enabled = run !is LibraryLyricsRun.Finding) {
                Text("Buscar ahora", color = if (run !is LibraryLyricsRun.Finding) Sonora.colors.accent else Sonora.colors.textTertiary)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { lib.stop(); on = false }, modifier = Modifier.testTag("library_lyrics_stop")) {
                Text("Detener", color = Sonora.colors.textSecondary)
            }
        }
    }
}

@Composable
private fun Stat(value: Int, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(count(value), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = color)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

private const val PENDING_SHOWN = 5

private fun count(n: Int): String = String.format(Locale("es", "ES"), "%,d", n)
