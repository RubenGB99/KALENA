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
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.audio.BitPerfectStatus
import com.rubengb.kalena.player.audio.OutputKind
import com.rubengb.kalena.ui.components.FileInfoRows
import com.rubengb.kalena.ui.components.InfoRow
import com.rubengb.kalena.ui.components.InfoSection
import com.rubengb.kalena.ui.components.QualityBadge
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Detailed audio path, separating what is *known* from each source:
 * file (Jellyfin), stream (what the app downloads/decodes), output (what Android receives)
 * and whether the result can be called bit-perfect. Nothing is estimated.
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

            InfoSection("1 · Archivo", "Fuente: análisis del archivo por Jellyfin (ffprobe)") {
                when {
                    file != null -> FileInfoRows(file!!)
                    fileLoaded -> Text("Jellyfin no ha proporcionado información técnica de este archivo.", color = Sonora.colors.textSecondary)
                    else -> Text("Cargando…", color = Sonora.colors.textSecondary)
                }
            }

            InfoSection("2 · Stream", "Fuente: lo que la app ha pedido a Jellyfin y lo que ExoPlayer ha recibido") {
                InfoRow(
                    "Entrega",
                    when (delivery?.method) {
                        DeliveryMethod.ORIGINAL -> "Archivo original, sin transcodificar"
                        DeliveryMethod.TRANSCODED -> "Transcodificado por Jellyfin a AAC" +
                            (delivery?.transcodeBitrate?.let { " (${AudioQualityFormatter.formatBitrate(it)} solicitados)" } ?: "")
                        null -> unknown
                    },
                )
                delivery?.reason?.let { InfoRow("Motivo", it) }
                val stream = diagnostics.stream
                InfoRow("Formato recibido", stream?.mimeType?.removePrefix("audio/")?.uppercase() ?: unknown)
                InfoRow("Frecuencia", stream?.sampleRate?.let { AudioQualityFormatter.formatSampleRate(it) } ?: unknown)
                InfoRow("Canales", stream?.channels?.let { AudioQualityFormatter.channelsLabel(it, null) } ?: unknown)
                stream?.bitrate?.let { InfoRow("Bitrate declarado", AudioQualityFormatter.formatBitrate(it)) }
                stream?.decoderName?.let { InfoRow("Decodificador", it) }
            }

            InfoSection("3 · Salida", "Fuente: configuración del AudioTrack de Android y dispositivo de salida") {
                val output = diagnostics.output
                InfoRow("Entregado a Android", output?.encodingLabel ?: unknown)
                InfoRow("Frecuencia de salida", output?.sampleRate?.let { AudioQualityFormatter.formatSampleRate(it) } ?: unknown)
                InfoRow("Canales de salida", output?.channelCount?.let { AudioQualityFormatter.channelsLabel(it, null) } ?: unknown)
                if (output?.offload == true) InfoRow("Offload", "Decodificación por hardware (bajo consumo)")
                val device = diagnostics.device
                InfoRow(
                    "Dispositivo",
                    device?.let { d -> listOfNotNull(d.kind.label, d.name).joinToString(" · ") + if (!d.certain) " (probable)" else "" } ?: unknown,
                )
                if (device?.kind == OutputKind.BLUETOOTH) {
                    Text(
                        "Por Bluetooth el audio siempre se vuelve a comprimir con el códec del enlace (SBC, AAC, aptX, LDAC…); " +
                            "Android no permite a las apps consultar cuál se está usando.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                    )
                }
                if (file?.spatial == com.rubengb.kalena.domain.model.SpatialFormat.DOLBY_ATMOS) {
                    Text(
                        "El archivo contiene Dolby Atmos según Jellyfin. Que se escuche como Atmos depende de que tu dispositivo " +
                            "decodifique E-AC-3 JOC / TrueHD o lo envíe sin procesar a un receptor compatible; la salida real es la indicada arriba.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                    )
                }
            }

            InfoSection("4 · Procesamiento", "Lo que la app modifica antes de la salida") {
                val processing = diagnostics.activeProcessing
                InfoRow("Activo", if (processing.isEmpty()) "Ninguno" else processing.joinToString(", "))
            }

            InfoSection("5 · Bit-perfect", null) {
                val status = diagnostics.bitPerfect
                InfoRow("Estado", status.label)
                diagnostics.mixerFormat?.let { InfoRow("Mezclador USB", it) }
                Text(status.explanation, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
                if (status != BitPerfectStatus.ACTIVE) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Sin el modo bit-perfect, Android puede remuestrear (por ejemplo a 48 kHz) y mezclar el audio con el sistema. " +
                            "La calidad del archivo y del stream sigue siendo la indicada, pero no se garantiza que la salida sea idéntica bit a bit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Sonora.colors.textTertiary,
                    )
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
