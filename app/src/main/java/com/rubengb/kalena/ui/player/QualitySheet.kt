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
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.InfoRow
import com.rubengb.kalena.ui.components.InfoSection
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
    val unknown = "No disponible"

    com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, com.rubengb.kalena.ui.components.SheetHeader.Picture(song.artwork, "Calidad de audio", song.title)) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
        ) {
            if (!com.rubengb.kalena.ui.components.LocalSheetTinted.current) {
                Text("Calidad de audio", style = MaterialTheme.typography.headlineSmall, color = Sonora.colors.textPrimary)
                Spacer(Modifier.height(8.dp))
            }
            com.rubengb.kalena.ui.components.QualityTag(file, delivery, content = Sonora.colors.textPrimary)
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
                    fileLoaded -> Text("Jellyfin no ha proporcionado información técnica de este archivo.", color = Sonora.colors.textSecondary)
                    else -> Text("Cargando…", color = Sonora.colors.textSecondary)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
