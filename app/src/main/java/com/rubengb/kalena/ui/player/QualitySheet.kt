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
    var loaded by remember(song.id) { mutableStateOf<FileAudioInfo?>(null) }
    var fileLoaded by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        loaded = try {
            container.library.fileInfo(song.id)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
        fileLoaded = true
    }
    // As heard (3.6.51): with two sounds in the file, the one playing.
    val playing by container.player.state.collectAsStateWithLifecycle()
    val file = FileAudioInfo.asPlayed(loaded, playing.playingAudioMime.takeIf { playing.current?.id == song.id })
    val delivery = diagnostics.delivery
    val unknown = "No disponible"

    // Material (3.0.1): the prototype's sheet, the badge with its official logos and the file's
    // data in a group of rows, as Ajustes'.
    if (Sonora.visual.material) {
        val scheme = MaterialTheme.colorScheme
        val playerState by container.player.state.collectAsStateWithLifecycle()
        com.rubengb.kalena.ui.material.MaterialSheet(onDismiss) { _ ->
            Text("Calidad de audio", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
            Text(song.title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            com.rubengb.kalena.ui.material.QualityBadge(file, playerState) {}
            val f = file
            val rows = buildList {
                if (f != null) {
                    add("Códec" to (AudioQualityFormatter.codecName(f.codec, f.container) ?: unknown))
                    f.sampleRate?.let { add("Frecuencia de muestreo" to AudioQualityFormatter.formatSampleRate(it)) }
                    f.bitDepth?.let { add("Profundidad de bits" to "$it bits") }
                    f.bitrate?.let { add("Bitrate" to AudioQualityFormatter.formatBitrate(it)) }
                    AudioQualityFormatter.channelsLabel(f.channels, null)?.let { add("Canales" to it) }
                    when (f.spatial) {
                        SpatialFormat.DOLBY_ATMOS -> add("Formato inmersivo" to "Dolby Atmos")
                        SpatialFormat.DTS_X -> add("Formato inmersivo" to "DTS:X")
                        SpatialFormat.REALITY_360 -> add("Formato inmersivo" to "360 Reality Audio")
                        SpatialFormat.NONE -> Unit
                    }
                    // Jorge's Housewife (3.6.51): the file brings more than one sound; this device plays one.
                    if (f.audioStreams > 1) add("Pistas de audio" to "${f.audioStreams} en el archivo (suena la que este aparato puede reproducir)")
                }
            }
            Column(Modifier.padding(top = 12.dp)) {
                when {
                    rows.isNotEmpty() -> com.rubengb.kalena.ui.material.MaterialSettingsGroup {
                        rows.forEachIndexed { i, (k, v) ->
                            if (i > 0) com.rubengb.kalena.ui.material.MaterialRowDivider()
                            com.rubengb.kalena.ui.material.MaterialSettingRow(k, v, end = null)
                        }
                    }
                    fileLoaded -> Text("Jellyfin no ha proporcionado información técnica de este archivo.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    else -> Text("Cargando…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
        }
        return
    }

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
                            SpatialFormat.REALITY_360 -> InfoRow("Formato inmersivo", "360 Reality Audio")
                            SpatialFormat.NONE -> Unit
                        }
                        if (f.audioStreams > 1) InfoRow("Pistas de audio", "${f.audioStreams} en el archivo (suena la que este aparato puede reproducir)")
                    }
                    fileLoaded -> Text("Jellyfin no ha proporcionado información técnica de este archivo.", color = Sonora.colors.textSecondary)
                    else -> Text("Cargando…", color = Sonora.colors.textSecondary)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
