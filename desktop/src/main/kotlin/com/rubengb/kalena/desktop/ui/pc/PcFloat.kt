package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import kotlinx.coroutines.delay

/** The side of the window of [PcFloat]: the cover, with room for its shadow. */
const val FLOAT_SIDE = 224

/**
 * What plays, over other programs while Kalena is minimised (Rubén, 29-dic: «un reproductor en pantalla al
 * tener Kalena en segundo plano, para cambiar de canción sin abrir Kalena»; of four, «me gusta la 3»): only the
 * cover; with the mouse over it, its buttons. When the song changes, its name shows for a moment by itself.
 */
@Composable
fun PcFloat(app: AppState, onOpen: () -> Unit, onClose: () -> Unit) = WithStill {
    val state = LocalStill.current
    val song = state.current?.let { Radio.shown(it, state.liveTitle) } ?: return@WithStill
    val radio = Radio.isRadio(state.current?.id)
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    var told by remember { mutableStateOf(false) }
    LaunchedEffect(song.id, song.title) { told = true; delay(3_500); told = false }
    val calm = app.look.reduceMotion
    val buttons by animateFloatAsState(if (hover) 1f else 0f, tween(if (calm) 0 else if (hover) 130 else 200), label = "buttons")
    val name by animateFloatAsState(if (hover || told) 1f else 0f, tween(if (calm) 0 else 200), label = "name")
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxSize().padding(12.dp).shadow(10.dp, shape).clip(shape).background(S.surfaceContainer).hoverable(source)) {
        SoftCover(app, song.art, 512, Modifier.fillMaxSize(), shape, "Portada de ${song.album ?: song.title}")
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = name }.background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = buttons }.background(Color.Black.copy(alpha = 0.45f)))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.graphicsLayer { alpha = name; translationY = 44.dp.toPx() * (1f - buttons) }, horizontalAlignment = Alignment.CenterHorizontally) {
                T(song.title, 14, FontWeight.Bold, Color.White); T(song.artistLine, 12, c = Color.White.copy(alpha = 0.78f))
            }
            Spacer(Modifier.height(7.dp))
            Row(Modifier.height(37.dp).graphicsLayer { alpha = buttons }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Press(Icons.Rounded.SkipPrevious, "Anterior", hover) { app.player?.previous() }
                Press(if (!state.playing) Icons.Rounded.PlayArrow else if (radio) Icons.Rounded.Stop else Icons.Rounded.Pause, if (state.playing) (if (radio) "Parar" else "Pausa") else "Reproducir", hover, main = true) { app.player?.togglePause() }
                Press(Icons.Rounded.SkipNext, "Siguiente", hover) { app.player?.next() }
            }
        }
        Row(Modifier.align(Alignment.TopEnd).padding(6.dp).graphicsLayer { alpha = buttons }) {
            Press(Icons.Rounded.OpenInFull, "Abrir Kalena", hover, 15, onOpen); Press(Icons.Rounded.Close, "Quitar", hover, 17, onClose)
        }
        if (!radio) Bar(Modifier.align(Alignment.BottomStart))
        Box(Modifier.fillMaxSize().border(1.dp, Color.White.copy(alpha = 0.10f), shape))
    }
}

/** How far the song is, along the foot. (Apart: only this is made again as it goes.) */
@Composable
private fun Bar(m: Modifier) {
    val s = LocalPlayerState.current
    Box(m.fillMaxWidth().height(3.dp).background(Color.Black.copy(alpha = 0.35f))) { Box(Modifier.fillMaxHeight().fillMaxWidth(if (s.durationMs > 0) (s.positionMs.toFloat() / s.durationMs).coerceIn(0f, 1f) else 0f).background(S.primary)) }
}

@Composable
private fun Press(icon: ImageVector, label: String, on: Boolean, size: Int, onClick: () -> Unit) = Press(icon, label, on, false, size, onClick)

/** A button over the cover (no words of its own by the pointer: they would not fit in the window). */
@Composable
private fun Press(icon: ImageVector, label: String, on: Boolean, main: Boolean = false, size: Int = 24, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Box(
        Modifier.size(if (main) 48.dp else if (size < 20) 28.dp else 36.dp, if (size < 20) 28.dp else 36.dp).clip(RoundedCornerShape(if (main) 12.dp else 9.dp)).background(if (main) S.primary else Color.Transparent)
            .background(if (hover) Color.White.copy(alpha = 0.16f) else Color.Transparent).hoverable(source).tap(label, on, source = source, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { I(icon, size, if (main) S.onPrimary else Color.White) }
}
