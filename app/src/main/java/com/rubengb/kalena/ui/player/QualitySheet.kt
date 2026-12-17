package com.rubengb.kalena.ui.player

import com.rubengb.kalena.ui.material.popIn
import com.rubengb.kalena.ui.material.riseIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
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
fun QualitySheet(song: Song, onDismiss: () -> Unit, /** As if Jellyfin had sent it (the tests). */ shown: FileAudioInfo? = null) {
    val container = LocalAppContainer.current
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    var loaded by remember(song.id) { mutableStateOf<FileAudioInfo?>(null) }
    var fileLoaded by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        loaded = shown ?: try {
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
            // Material 3 Expressive (Rubén, 17-dic, «feas y sosas… más bonita visualmente»): a shaped
            // picture by the title, each fact in its own block with its icon, and a card when Jellyfin
            // says nothing.
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box(
                    Modifier.popIn().size(52.dp).clip(com.rubengb.kalena.ui.material.CookieShape).background(scheme.primaryContainer),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { com.rubengb.kalena.ui.material.MSym("high_quality", tint = scheme.onPrimaryContainer) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Calidad de audio", style = MaterialTheme.typography.headlineSmall, color = scheme.onSurface)
                    Text(song.title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(16.dp))
            com.rubengb.kalena.ui.material.QualityBadge(file, playerState) {}
            val f = file
            // (label, value, icon)
            val rows = buildList {
                if (f != null) {
                    add(Triple("Códec", AudioQualityFormatter.codecName(f.codec, f.container) ?: unknown, "audiotrack"))
                    f.sampleRate?.let { add(Triple("Frecuencia de muestreo", AudioQualityFormatter.formatSampleRate(it), "graphic_eq")) }
                    f.bitDepth?.let { add(Triple("Profundidad de bits", "$it bits", "bar_chart")) }
                    f.bitrate?.let { add(Triple("Bitrate", AudioQualityFormatter.formatBitrate(it), "speed")) }
                    AudioQualityFormatter.channelsLabel(f.channels, null)?.let { add(Triple("Canales", it, "speaker")) }
                    when (f.spatial) {
                        SpatialFormat.DOLBY_ATMOS -> add(Triple("Formato inmersivo", "Dolby Atmos", "spatial_audio"))
                        SpatialFormat.DTS_X -> add(Triple("Formato inmersivo", "DTS:X", "spatial_audio"))
                        SpatialFormat.REALITY_360 -> add(Triple("Formato inmersivo", "360 Reality Audio", "spatial_audio"))
                        SpatialFormat.NONE -> Unit
                    }
                    // Jorge's Housewife (3.6.51): the file brings more than one sound; this device plays one.
                    if (f.audioStreams > 1) add(Triple("Pistas de audio", "${f.audioStreams} en el archivo (suena la que este aparato puede reproducir)", "album"))
                }
            }
            Column(Modifier.padding(top = 12.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)) {
                when {
                    rows.isNotEmpty() -> rows.forEachIndexed { i, (k, v, icon) ->
                        val big = 24.dp
                        val small = 6.dp
                        val first = i == 0
                        val last = i == rows.lastIndex
                        androidx.compose.foundation.layout.Row(
                            Modifier.riseIn(i).fillMaxWidth()
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(topStart = if (first) big else small, topEnd = if (first) big else small, bottomStart = if (last) big else small, bottomEnd = if (last) big else small))
                                .background(scheme.surfaceContainerHigh).padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            androidx.compose.foundation.layout.Box(Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(scheme.primaryContainer), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                com.rubengb.kalena.ui.material.MSym(icon, tint = scheme.onPrimaryContainer)
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(k, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                                Text(v, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
                            }
                        }
                    }
                    else -> androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)).background(scheme.surfaceContainerHigh).padding(16.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        com.rubengb.kalena.ui.material.MSym("info", tint = scheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (fileLoaded) "Jellyfin no ha dado los datos técnicos de este archivo." else "Cargando…",
                            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                        )
                    }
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
