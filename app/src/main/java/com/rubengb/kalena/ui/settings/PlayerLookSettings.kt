package com.rubengb.kalena.ui.settings

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.ArtworkMotion
import com.rubengb.kalena.data.settings.ArtworkShape
import com.rubengb.kalena.data.settings.ArtworkSize
import com.rubengb.kalena.data.settings.ControlsSize
import com.rubengb.kalena.data.settings.LyricsPosition
import com.rubengb.kalena.data.settings.LyricsSize
import com.rubengb.kalena.data.settings.PlayerBackground
import com.rubengb.kalena.data.settings.ProgressStyle
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora

private enum class PlayerDialog { NONE, SIZE, SHAPE, MOTION, BACKGROUND, CONTROLS, PROGRESS_STYLE, LYRICS_SIZE, LYRICS_POSITION }

/** "Reproductor": cover, background and controls of the full player. */
@Composable
fun PlayerLookSettings(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    var dialog by remember { mutableStateOf(PlayerDialog.NONE) }
    val div: @Composable () -> Unit = { HorizontalDivider(color = Sonora.colors.divider) }

    SettingClick("Tamaño de la portada", s.artworkSize.label, onClick = { dialog = PlayerDialog.SIZE }); div()
    SettingClick("Bordes de la portada", s.artworkShape.label, onClick = { dialog = PlayerDialog.SHAPE }); div()
    SettingSwitch("Sombra de la portada", null, s.artworkShadow, { v -> update { it.copy(artworkShadow = v) } }); div()
    SettingClick("Animación de la portada", s.artworkMotion.label, onClick = { dialog = PlayerDialog.MOTION }); div()
    SettingClick("Fondo del reproductor", s.playerBackground.label, onClick = { dialog = PlayerDialog.BACKGROUND }); div()
    if (s.playerBackground == PlayerBackground.BLURRED) {
        SettingSlider(
            title = "Intensidad del desenfoque",
            valueLabel = "${(s.backgroundBlur * 100).toInt()} %",
            value = s.backgroundBlur,
            range = 0f..1f,
            steps = 9,
            onChange = { v -> update { it.copy(backgroundBlur = v) } },
        )
        div()
    }
    SettingClick("Tamaño de los controles", s.controlsSize.label, onClick = { dialog = PlayerDialog.CONTROLS }); div()
    SettingSwitch("Botones aleatorio y repetir", null, s.showShuffleRepeat, { v -> update { it.copy(showShuffleRepeat = v) } }); div()
    SettingSwitch("Botón de favorito", null, s.showFavoriteButton, { v -> update { it.copy(showFavoriteButton = v) } }); div()
    SettingSwitch("Salida de audio (Bluetooth, USB…)", null, s.showOutputChip, { v -> update { it.copy(showOutputChip = v) } }); div()
    SettingSwitch("Información técnica", "Formato, bits y frecuencia verificados (p. ej. FLAC • 24-bit/96 kHz).", s.showTechInfo, { v -> update { it.copy(showTechInfo = v) } }); div()
    SettingSwitch("Barra de progreso", null, s.showProgressBar, { v -> update { it.copy(showProgressBar = v) } }); div()
    SettingClick(
        "Estilo de la barra de progreso",
        s.progressStyle.label,
        onClick = { dialog = PlayerDialog.PROGRESS_STYLE },
        enabled = s.showProgressBar,
    )

    when (dialog) {
        PlayerDialog.SIZE -> ChoiceDialog("Tamaño de la portada", ArtworkSize.entries, s.artworkSize, { it.label },
            onSelect = { v -> update { it.copy(artworkSize = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.SHAPE -> ChoiceDialog("Bordes de la portada", ArtworkShape.entries, s.artworkShape, { it.label },
            onSelect = { v -> update { it.copy(artworkShape = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.MOTION -> ChoiceDialog("Animación de la portada", ArtworkMotion.entries, s.artworkMotion, { it.label },
            description = { if (it == ArtworkMotion.SPIN) "La portada se convierte en la etiqueta de un vinilo que gira mientras suena." else null },
            onSelect = { v -> update { it.copy(artworkMotion = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.BACKGROUND -> ChoiceDialog("Fondo del reproductor", PlayerBackground.entries, s.playerBackground, { it.label },
            onSelect = { v -> update { it.copy(playerBackground = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.CONTROLS -> ChoiceDialog("Tamaño de los controles", ControlsSize.entries, s.controlsSize, { it.label },
            onSelect = { v -> update { it.copy(controlsSize = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.PROGRESS_STYLE -> ChoiceDialog("Estilo de la barra de progreso", ProgressStyle.entries, s.progressStyle, { it.label },
            description = { it.description },
            preview = { style ->
                com.rubengb.kalena.ui.player.ProgressTrack(
                    style = style,
                    fraction = 0.42f,
                    color = Sonora.colors.textPrimary,
                    dragging = false,
                    playing = true,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp).width(180.dp).height(20.dp),
                )
            },
            onSelect = { v -> update { it.copy(progressStyle = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        else -> Unit
    }
}

/** Display options of the lyrics (the external source switch stays in the same group). */
@Composable
fun LyricsLookSettings(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    var dialog by remember { mutableStateOf(PlayerDialog.NONE) }
    val div: @Composable () -> Unit = { HorizontalDivider(color = Sonora.colors.divider) }
    SettingSwitch("Mostrar letras", "Botón de letra en el reproductor y panel en tablet.", s.showLyrics, { v -> update { it.copy(showLyrics = v) } }); div()
    SettingClick("Tamaño de la letra", s.lyricsSize.label, onClick = { dialog = PlayerDialog.LYRICS_SIZE }, enabled = s.showLyrics); div()
    LyricsFontSetting(enabled = s.showLyrics); div()
    SettingClick(
        "Posición de las letras",
        s.lyricsPosition.label,
        onClick = { dialog = PlayerDialog.LYRICS_POSITION },
        subtitle = "En tablet o en horizontal, junto a los controles.",
        enabled = s.showLyrics,
    ); div()
    SettingSwitch("Resaltar la línea actual", null, s.lyricsHighlight, { v -> update { it.copy(lyricsHighlight = v) } }, enabled = s.showLyrics); div()
    SettingSwitch(
        "Modo karaoke",
        "La línea que suena se ilumina palabra a palabra, en la letra completa y en la vista previa del reproductor. " +
            "Solo con letras sincronizadas palabra por palabra (Jellyfin 10.11+ o .lrc mejorado); las sincronizadas por líneas se resaltan línea a línea.",
        s.lyricsKaraoke,
        { v -> update { it.copy(lyricsKaraoke = v) } },
        enabled = s.showLyrics,
    ); div()
    SettingSwitch("Desplazamiento suave", "Anima el paso de una línea a otra.", s.lyricsSmoothScroll, { v -> update { it.copy(lyricsSmoothScroll = v) } }, enabled = s.showLyrics)

    when (dialog) {
        PlayerDialog.LYRICS_SIZE -> ChoiceDialog("Tamaño de la letra", LyricsSize.entries, s.lyricsSize, { it.label },
            onSelect = { v -> update { it.copy(lyricsTextScale = v.scale) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.LYRICS_POSITION -> ChoiceDialog("Posición de las letras", LyricsPosition.entries, s.lyricsPosition, { it.label },
            onSelect = { v -> update { it.copy(lyricsPosition = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        else -> Unit
    }
}
