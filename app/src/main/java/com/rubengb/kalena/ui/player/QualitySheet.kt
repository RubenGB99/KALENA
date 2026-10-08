package com.rubengb.kalena.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.audio.OutputKind
import com.rubengb.kalena.ui.components.InfoRow
import com.rubengb.kalena.ui.components.InfoSection
import com.rubengb.kalena.ui.components.QualityBadge
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/**
 * What the quality badge opens: in plain words, what is playing (the song's format and quality),
 * how it reaches the phone and where it sounds. Only what matters to a listener; the file's full
 * technical data is in the song's page. Nothing is estimated: unknown values are left out.
 */
@Composable
fun QualitySheet(song: Song, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    var file by remember(song.id) { mutableStateOf<FileAudioInfo?>(null) }
    var fileLoaded by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        file = try {
            container.library.fileInfo(song.id)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
        fileLoaded = true
    }
    val delivery = diagnostics.delivery
    val device = diagnostics.device

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = com.rubengb.kalena.ui.theme.frostedSurface(Sonora.colors)) {
        com.rubengb.kalena.ui.theme.FrostedBackdrop()
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
        ) {
            Text("Calidad de audio", style = MaterialTheme.typography.headlineSmall, color = Sonora.colors.textPrimary)
            Spacer(Modifier.height(8.dp))
            AudioQualityFormatter.compactLabel(file, delivery)?.let { QualityBadge(it) }
            AudioQualityFormatter.plainSummary(file, delivery)?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary)
            }
            Spacer(Modifier.height(8.dp))

            InfoSection("La canción", null) {
                val f = file
                when {
                    f != null -> {
                        AudioQualityFormatter.plainFormat(f)?.let { InfoRow("Formato", it) }
                        AudioQualityFormatter.plainResolution(f)?.let { InfoRow("Calidad", it) }
                        AudioQualityFormatter.plainSound(f)?.let { InfoRow("Sonido", it) }
                    }
                    fileLoaded -> Text("Jellyfin no tiene datos de este archivo.", color = Sonora.colors.textSecondary)
                    else -> Text("Cargando…", color = Sonora.colors.textSecondary)
                }
            }

            InfoSection("Cómo la escuchas", null) {
                when (delivery?.method) {
                    DeliveryMethod.ORIGINAL -> InfoRow("Llega", "El archivo original, sin cambios")
                    DeliveryMethod.TRANSCODED -> InfoRow(
                        "Llega",
                        "Comprimida a AAC" + (delivery?.transcodeBitrate?.let { " ${AudioQualityFormatter.formatBitrate(it)}" } ?: ""),
                    )
                    null -> Unit
                }
                device?.let { d -> InfoRow("Suena por", d.name?.takeIf { it.isNotBlank() } ?: d.kind.label) }
                val effects = buildList {
                    if (diagnostics.normalizationDb != null) add("Normalización de volumen")
                    if (diagnostics.equalizerActive) add("Ecualizador")
                    if (diagnostics.crossfadeActive) add("Fundido entre canciones")
                }
                if (effects.isNotEmpty()) InfoRow("Efectos", effects.joinToString(", "))
                // Bit-perfect only matters (and is only possible) with a USB DAC.
                if (device?.kind == OutputKind.USB) InfoRow("Bit-perfect", diagnostics.bitPerfect.label)

                val notes = buildList {
                    if (delivery?.method == DeliveryMethod.TRANSCODED) add(
                        if (delivery?.reason?.startsWith("Formato") == true) "Tu móvil no puede reproducir el archivo original, así que Jellyfin lo convierte."
                        else "Es por tu ajuste de calidad de streaming (Ajustes → Reproducción)."
                    )
                    if (device?.kind == OutputKind.BLUETOOTH) add("Por Bluetooth el sonido siempre se vuelve a comprimir antes de llegar a los auriculares.")
                    if (file?.spatial == SpatialFormat.DOLBY_ATMOS) add("Para oírlo en Dolby Atmos, tu móvil o tus auriculares tienen que ser compatibles con Dolby Atmos.")
                }
                notes.forEach {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
