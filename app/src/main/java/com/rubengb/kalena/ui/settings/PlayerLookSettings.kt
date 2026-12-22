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

private enum class PlayerDialog { NONE, SIZE, SHAPE, MOTION, CONTROLS, PROGRESS_STYLE, LYRICS_SIZE, LYRICS_POSITION, LYRICS_LOOK }

/** "Reproductor": cover, background and controls of the full player. */
@Composable
fun PlayerLookSettings(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    var dialog by remember { mutableStateOf(PlayerDialog.NONE) }
    val div: @Composable () -> Unit = { HorizontalDivider(color = Sonora.colors.divider) }

    // Only the look of Galaxy and Kalena's player: Material has its own, so not shown there
    // (Rubén, 18-nov, 3.3.0: «Ocultarlas en Material»; they did nothing in it).
    if (!com.rubengb.kalena.ui.theme.Sonora.visual.material) {
        SettingClick("Tamaño de la portada", s.artworkSize.label, onClick = { dialog = PlayerDialog.SIZE }, subtitle = "Lo grande que se ve en el reproductor."); div()
        SettingClick("Bordes de la portada", s.artworkShape.label, onClick = { dialog = PlayerDialog.SHAPE }, subtitle = "Esquinas más o menos redondeadas."); div()
        SettingSwitch("Sombra de la portada", "Una sombra suave bajo la portada.", s.artworkShadow, { v -> update { it.copy(artworkShadow = v) } }); div()
        SettingClick("Animación de la portada", s.artworkMotion.label, onClick = { dialog = PlayerDialog.MOTION }, subtitle = "Cómo se mueve mientras suena."); div()
        SettingClick("Tamaño de los controles", s.controlsSize.label, onClick = { dialog = PlayerDialog.CONTROLS }, subtitle = "Reproducir, siguiente y anterior."); div()
    }
    val carMode = s.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
        com.rubengb.kalena.data.settings.ScreenMode.CAR
    if (s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE && !carMode) {
        SettingSwitch(
            "Controles con el color de la portada",
            "Aleatorio, repetir y la barra con el color de la portada.",
            s.coverColorControls,
            { v -> update { it.copy(coverColorControls = v) } },
        ); div()
    }
    SettingSwitch("Botones aleatorio y repetir", "Junto a los controles del reproductor.", s.showShuffleRepeat, { v -> update { it.copy(showShuffleRepeat = v) } }); div()
    SettingSwitch("Botón de favorito", "El corazón junto al nombre de la canción.", s.showFavoriteButton, { v -> update { it.copy(showFavoriteButton = v) } }); div()
    SettingSwitch("Salida de audio", "Por dónde suena: altavoz, auriculares, Bluetooth o USB.", s.showOutputChip, { v -> update { it.copy(showOutputChip = v) } }); div()
    SettingSwitch("Información técnica", "Formato y calidad de lo que suena (p. ej. FLAC • 24-bit/96 kHz).", s.showTechInfo, { v -> update { it.copy(showTechInfo = v) } }); div()
    SettingSwitch("Barra de progreso", "Por dónde va la canción y cuánto le queda.", s.showProgressBar, { v -> update { it.copy(showProgressBar = v) } })
    // Galaxy always has its own bar (Jorge's note of 16-oct, point 5) and Inmersivo its one bar,
    // «punta difuminada» (Rubén's reform, 26-oct): the choice of style stays only for Coche.
    val car = s.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
        com.rubengb.kalena.data.settings.ScreenMode.CAR
    if (s.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.IMMERSIVE && car) {
        div()
        SettingClick(
            "Estilo de la barra de progreso",
            s.progressStyle.label,
            onClick = { dialog = PlayerDialog.PROGRESS_STYLE },
            subtitle = "Recta, ondulada u otras formas.",
            enabled = s.showProgressBar,
        )
    }

    when (dialog) {
        PlayerDialog.SIZE -> ChoiceDialog("Tamaño de la portada", ArtworkSize.entries, s.artworkSize, { it.label },
            onSelect = { v -> update { it.copy(artworkSize = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.SHAPE -> ChoiceDialog("Bordes de la portada", ArtworkShape.entries, s.artworkShape, { it.label },
            onSelect = { v -> update { it.copy(artworkShape = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.MOTION -> ChoiceDialog("Animación de la portada", ArtworkMotion.entries, s.artworkMotion, { it.label },
            description = {
                when (it) {
                    ArtworkMotion.SPIN -> "La portada se convierte en la etiqueta de un vinilo que gira mientras suena."
                    // Inmersivo (reform of 27-oct, §3): it sinks instead of shrinking.
                    ArtworkMotion.PULSE -> "En Inmersivo, la portada se hunde un poco y pierde la sombra."
                    else -> null
                }
            },
            onSelect = { v -> update { it.copy(artworkMotion = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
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
    SettingSwitch("Mostrar letras", "El botón de la letra en el reproductor y su panel en la tablet.", s.showLyrics, { v -> update { it.copy(showLyrics = v) } }); div()
    // The lyrics' look (size, typeface, side): Galaxy's and Kalena's; Material has its own (Rubén, 18-nov).
    if (!com.rubengb.kalena.ui.theme.Sonora.visual.material) {
        SettingClick("Tamaño de la letra", s.lyricsSize.label, onClick = { dialog = PlayerDialog.LYRICS_SIZE }, subtitle = "Lo grande que se ve el texto.", enabled = s.showLyrics); div()
        LyricsFontSetting(enabled = s.showLyrics); div()
        SettingClick(
            "Posición de las letras",
            s.lyricsPosition.label,
            onClick = { dialog = PlayerDialog.LYRICS_POSITION },
            subtitle = "En la tablet o en horizontal, a qué lado de los controles va.",
            enabled = s.showLyrics,
        ); div()
    }
    // Jorge, 21-dic: the two looks of the lyrics, in both styles.
    SettingClick(
        "Aspecto de la letra",
        s.lyricsLook.label,
        onClick = { dialog = PlayerDialog.LYRICS_LOOK },
        subtitle = "Como Apple Music: grande y lo que no suena difuminado. Como Spotify: la línea que suena más grande, el resto en el tono de la portada y todo legible.",
        enabled = s.showLyrics,
    ); div()
    SettingSwitch("Resaltar la línea actual", "La línea que suena, más brillante que las demás.", s.lyricsHighlight, { v -> update { it.copy(lyricsHighlight = v) } }, enabled = s.showLyrics); div()
    // Galaxy draws the lyrics line by line, as Spotify (Jorge, 10-nov): no karaoke to choose there.
    if (!com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) {
        SettingSwitch(
            "Modo karaoke",
            "Ilumina la letra palabra a palabra cuando la letra lo permite.",
            s.lyricsKaraoke,
            { v -> update { it.copy(lyricsKaraoke = v) } },
            enabled = s.showLyrics,
        ); div()
    }
    SettingSwitch("Desplazamiento suave", "Anima el paso de una línea a otra.", s.lyricsSmoothScroll, { v -> update { it.copy(lyricsSmoothScroll = v) } }, enabled = s.showLyrics)

    when (dialog) {
        PlayerDialog.LYRICS_SIZE -> ChoiceDialog("Tamaño de la letra", LyricsSize.entries, s.lyricsSize, { it.label },
            onSelect = { v -> update { it.copy(lyricsTextScale = v.scale) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.LYRICS_POSITION -> ChoiceDialog("Posición de las letras", LyricsPosition.entries, s.lyricsPosition, { it.label },
            onSelect = { v -> update { it.copy(lyricsPosition = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        PlayerDialog.LYRICS_LOOK -> ChoiceDialog("Aspecto de la letra", com.rubengb.kalena.data.settings.LyricsLook.entries, s.lyricsLook, { it.label },
            onSelect = { v -> update { it.copy(lyricsLook = v) } }, onDismiss = { dialog = PlayerDialog.NONE })
        else -> Unit
    }
}
