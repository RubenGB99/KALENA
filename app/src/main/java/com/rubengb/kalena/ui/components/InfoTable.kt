package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.ui.theme.Sonora
import java.util.Locale

@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, modifier = Modifier.width(150.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textPrimary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
fun InfoSection(title: String, source: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary)
        if (source != null) {
            Text(source, style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textTertiary)
        }
        HorizontalDivider(color = Sonora.colors.divider, modifier = Modifier.padding(vertical = 6.dp))
        content()
    }
}

/** File properties exactly as reported by Jellyfin; unknown values are shown as such. */
@Composable
fun FileInfoRows(file: FileAudioInfo, row: (@Composable (String, String) -> Unit)? = null) {
    @Suppress("LocalVariableName") val InfoRow: @Composable (String, String) -> Unit = row ?: { l, v -> InfoRow(l, v) }
    val unknown = "No reportado"
    InfoRow("Códec", AudioQualityFormatter.codecName(file.codec, file.container) ?: unknown)
    InfoRow("Contenedor", file.container?.uppercase(Locale.ROOT) ?: unknown)
    file.profile?.takeIf { it.isNotBlank() }?.let { InfoRow("Perfil", it) }
    InfoRow("Frecuencia de muestreo", file.sampleRate?.let { AudioQualityFormatter.formatSampleRate(it) } ?: unknown)
    InfoRow("Profundidad de bits", file.bitDepth?.let { "$it bits" } ?: unknown)
    InfoRow("Bitrate", file.bitrate?.let { AudioQualityFormatter.formatBitrate(it) } ?: unknown)
    InfoRow("Canales", AudioQualityFormatter.channelsLabel(file.channels, file.channelLayout) ?: unknown)
    InfoRow(
        "Sin pérdida",
        when (AudioQualityFormatter.isLossless(file.codec)) {
            true -> "Sí (códec sin pérdida)"
            false -> "No (códec con pérdida)"
            null -> "Desconocido"
        },
    )
    InfoRow(
        "Hi-Res",
        when {
            AudioQualityFormatter.isHiRes(file) -> "Sí"
            AudioQualityFormatter.isLossless(file.codec) == true && (file.bitDepth == null && file.sampleRate == null) -> "No verificable"
            else -> "No"
        },
    )
    InfoRow(
        "Formato inmersivo",
        when (file.spatial) {
            SpatialFormat.DOLBY_ATMOS -> "Dolby Atmos (detectado por Jellyfin)"
            SpatialFormat.DTS_X -> "DTS:X (detectado por Jellyfin)"
            SpatialFormat.REALITY_360 -> "360 Reality Audio (MPEG-H 3D Audio)"
            SpatialFormat.NONE -> if ((file.channels ?: 0) > 2) "Multicanal, sin Atmos detectado" else "No"
        },
    )
    file.sizeBytes?.let { InfoRow("Tamaño", String.format(Locale.US, "%.1f MB", it / 1_048_576.0)) }
}
