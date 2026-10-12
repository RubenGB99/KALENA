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
 * What the quality badge opens: only what is worth knowing about the file and how it is being
 * played (codec and resolution, original or transcoded, output device, processing, bit-perfect
 * with a USB DAC). The file's full technical data is in the song's page. Nothing is estimated.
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
    val unknown = "No disponible"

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
            Spacer(Modifier.height(8.dp))

            InfoSection("Archivo", null) {
                val f = file
                when {
                    f != null -> {
                        InfoRow("Códec", AudioQualityFormatter.codecName(f.codec, f.container) ?: unknown)
                        f.sampleRate?.let { InfoRow("Frecuencia de muestreo", AudioQualityFormatter.formatSampleRate(it)) }
                        f.bitDepth?.let { InfoRow("Profundidad de bits", "$it bits") }
                        f.bitrate?.let { InfoRow("Bitrate", AudioQualityFormatter.formatBitrate(it)) }
                        AudioQualityFormatter.channelsLabel(f.channels, null)?.let { InfoRow("Canales", it) }
                        when (f.spatial) {
                            SpatialFormat.DOLBY_ATMOS -> InfoRow("Formato inmersivo", "Dolby Atmos")
                            SpatialFormat.DTS_X -> InfoRow("Formato inmersivo", "DTS:X")
                            SpatialFormat.NONE -> Unit
                        }
                    }
                    fileLoaded -> Text("Jellyfin no ha proporcionado información técnica de este archivo.", color = Sonora.colors.textSecondary, fontWeight = Sonora.lightWeight)
                    else -> Text("Cargando…", color = Sonora.colors.textSecondary, fontWeight = Sonora.lightWeight)
                }
            }

            InfoSection("Reproducción", null) {
                InfoRow(
                    "Entrega",
                    when (delivery?.method) {
                        DeliveryMethod.ORIGINAL -> "Archivo original"
                        DeliveryMethod.TRANSCODED -> "Transcodificado a AAC" +
                            (delivery?.transcodeBitrate?.let { " ${AudioQualityFormatter.formatBitrate(it)}" } ?: "")
                        null -> unknown
                    },
                )
                if (delivery?.method == DeliveryMethod.TRANSCODED) delivery?.reason?.let { InfoRow("Motivo", it) }
                InfoRow("Dispositivo", device?.let { d -> d.name?.takeIf { it.isNotBlank() } ?: d.kind.label } ?: unknown)
                val processing = diagnostics.activeProcessing
                InfoRow("Procesamiento", if (processing.isEmpty()) "Ninguno" else processing.joinToString(", "))
                // Bit-perfect is only possible with a USB DAC: anywhere else it would always say «no».
                if (device?.kind == OutputKind.USB) InfoRow("Bit-perfect", diagnostics.bitPerfect.label)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
