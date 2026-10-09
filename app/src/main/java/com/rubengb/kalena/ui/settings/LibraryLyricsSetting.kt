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
 * and shows how far it is (word by word, by lines, without lyrics) and what it is doing now.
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
                "Sin ir canción por canción: Kalena busca en LRCLIB la letra sincronizada de cada canción que no la tenga y la " +
                    "guarda en Jellyfin, así que el karaoke funciona al momento en todos tus dispositivos. Después, si quieres, " +
                    "la IA las pone palabra a palabra mientras el móvil carga con Wi-Fi, las más escuchadas primero.",
                style = MaterialTheme.typography.bodySmall,
                color = Sonora.colors.textSecondary,
            )
            Spacer(Modifier.padding(2.dp))
            Text(
                "A lrclib.net solo se envían título, artista, álbum y duración (nunca tus credenciales). Las canciones que ya " +
                    "están palabra a palabra no se tocan.",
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
                Stat(sum.exact, "palabra a palabra", Sonora.colors.accent)
                Stat(sum.lines, "por líneas", Sonora.colors.textPrimary)
                Stat(sum.without, "sin letra", Sonora.colors.textTertiary)
            }
        }
        val status: String
        var progress: Float? = null
        when (val r = run) {
            is LibraryLyricsRun.Finding -> {
                status = if (r.total > 0) "Buscando letras sincronizadas: ${count(r.done)} de ${count(r.total)} canciones…" else "Buscando letras sincronizadas…"
                progress = if (r.total > 0) r.done.toFloat() / r.total else 0f
            }
            is LibraryLyricsRun.Syncing -> {
                status = "IA: «${r.title}». ${LyricsAi.stageText(r.stage)}"
                progress = r.progress
            }
            LibraryLyricsRun.WaitingCharger ->
                status = "La IA sigue con las ${count(data.forAi().size)} que quedan por líneas cuando pongas el móvil a cargar con Wi-Fi."
            LibraryLyricsRun.Idle -> status = when {
                sum.total == 0 -> "Empezará en cuanto haya conexión."
                useAi && data.forAi().isNotEmpty() -> "Quedan ${count(data.forAi().size)} por pasar a palabra a palabra."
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
                    "Solo con el móvil cargando y con Wi-Fi, una canción tras otra. Lo que la IA no tiene claro se queda por líneas.",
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

private fun count(n: Int): String = String.format(Locale("es", "ES"), "%,d", n)
