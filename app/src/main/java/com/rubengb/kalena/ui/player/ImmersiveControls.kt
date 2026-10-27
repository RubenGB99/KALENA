package com.rubengb.kalena.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.components.PlayPauseIcon
import com.rubengb.kalena.ui.components.RepeatModeIcon
import com.rubengb.kalena.ui.components.ShuffleIcon
import com.rubengb.kalena.ui.components.SkipIcon
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import com.rubengb.kalena.ui.theme.ImmersiveShapes
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * Inmersivo's controls (Rubén's reform of 27-oct, §5), as Apple Music's: previous, play/pause and
 * next big, white and without any background. Pressed, a button shrinks a little while a
 * see-through circle lights up behind it and fades; the arrows move the way of the jump and the
 * play symbol morphs into the pause one. Shuffle and repeat are white too, with a glass box behind
 * them while they are on (and the «1» dropping into repeat for «repetir una»).
 */
@Composable
fun ImmersiveTransport(
    state: PlayerUiState,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
    /** Size setting of the player controls (1 = normal). */
    scale: Float = 1f,
    showShuffleRepeat: Boolean = true,
) {
    var prevTaps by remember { mutableIntStateOf(0) }
    var nextTaps by remember { mutableIntStateOf(0) }
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showShuffleRepeat) {
            GlassToggle(
                on = state.shuffle,
                label = if (state.shuffle) "Desactivar aleatorio" else "Activar aleatorio",
                stateLabel = if (state.shuffle) "Aleatorio activado" else "Aleatorio desactivado",
                onClick = onShuffle,
            ) { ShuffleIcon(enabled = state.shuffle, tint = Color.White, modifier = Modifier.size(ImmersiveShapes.ROW_ICON)) }
        } else Spacer(Modifier.size(48.dp))
        PressButton(size = ImmersiveShapes.SKIP_TOUCH * scale, label = "Anterior", onClick = { prevTaps++; onPrevious() }) {
            SkipIcon(next = false, trigger = prevTaps, tint = Color.White, modifier = Modifier.size(ImmersiveShapes.SKIP_ICON * scale))
        }
        PressButton(size = ImmersiveShapes.PLAY_TOUCH * scale, label = if (state.isPlaying) "Pausar" else "Reproducir", onClick = onPlayPause) {
            PlayPauseIcon(
                isPlaying = state.isPlaying,
                tint = Color.White,
                modifier = Modifier.size(ImmersiveShapes.PLAY_ICON * scale),
                durationMs = ImmersiveMotion.PLAY_MORPH_MS,
            )
            if (state.isBuffering && state.playWhenReady) {
                CircularProgressIndicator(color = Color.White.copy(alpha = 0.35f), strokeWidth = 2.dp, modifier = Modifier.size(ImmersiveShapes.PLAY_TOUCH * scale - 8.dp))
            }
        }
        PressButton(
            size = ImmersiveShapes.SKIP_TOUCH * scale,
            label = "Siguiente",
            enabled = state.hasNext,
            onClick = { nextTaps++; onNext() },
        ) {
            SkipIcon(
                next = true,
                trigger = nextTaps,
                tint = if (state.hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                modifier = Modifier.size(ImmersiveShapes.SKIP_ICON * scale),
            )
        }
        if (showShuffleRepeat) {
            val on = state.repeatMode != Player.REPEAT_MODE_OFF
            val (label, stateLabel) = when (state.repeatMode) {
                Player.REPEAT_MODE_ONE -> "Desactivar repetir" to "Repetir una"
                Player.REPEAT_MODE_ALL -> "Repetir una" to "Repetir todo"
                else -> "Repetir todo" to "Repetir desactivado"
            }
            GlassToggle(on = on, label = label, stateLabel = stateLabel, onClick = onRepeat) {
                RepeatModeIcon(one = state.repeatMode == Player.REPEAT_MODE_ONE, tint = Color.White, contentDescription = null)
            }
        } else Spacer(Modifier.size(48.dp))
    }
}

/** A big control: shrinks while pressed, with the see-through circle lighting up behind it. */
@Composable
private fun PressButton(
    size: androidx.compose.ui.unit.Dp,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val flash = rememberGlassFlash(source)
    Box(
        Modifier
            .size(size)
            .drawBehind {
                val a = flash()
                if (a > 0f) drawCircle(Color.White.copy(alpha = ImmersiveMotion.FLASH_ALPHA * a), radius = this.size.minDimension / 2f)
            }
            .then(pressShrink(source))
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Shuffle / repeat (and the bottom row's lyrics / queue): white, with the glass box while on. */
@Composable
internal fun GlassToggle(
    on: Boolean,
    label: String,
    stateLabel: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(48.dp)
            .glassBox(on)
            .then(pressShrink(source))
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = stateLabel
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * The glass box behind what is on (Inmersivo's shuffle, repeat, lyrics and queue): a rounded
 * square of frosted white that fades in growing a little, and goes the same way. Read while
 * drawing, so switching it never recomposes the button.
 */
@Composable
internal fun Modifier.glassBox(on: Boolean): Modifier {
    val calm = Sonora.visual.reduceMotion
    val shown = animateFloatAsState(
        if (on) 1f else 0f,
        if (calm) tween(ImmersiveMotion.CALM_FADE_MS) else ImmersiveMotion.quick(),
        label = "glassBox",
    )
    return drawBehind {
        val a = shown.value
        if (a <= 0f) return@drawBehind
        val k = if (calm) 1f else ImmersiveMotion.GLASS_BOX_FROM + (1f - ImmersiveMotion.GLASS_BOX_FROM) * a
        val side = ImmersiveShapes.GLASS_BOX_SIZE.toPx() * k
        val r = ImmersiveShapes.GLASS_BOX_RADIUS.toPx() * k
        drawRoundRect(
            Color.White.copy(alpha = ImmersiveShapes.GLASS_FILL * a),
            topLeft = Offset((size.width - side) / 2f, (size.height - side) / 2f),
            size = Size(side, side),
            cornerRadius = CornerRadius(r, r),
        )
    }
}

/** Shrinks to [ImmersiveMotion.PRESS_SCALE] while pressed, back with a soft spring (never with «Reducir movimiento»). */
@Composable
private fun pressShrink(source: MutableInteractionSource): Modifier {
    val calm = Sonora.visual.reduceMotion
    val pressed = remember { Animatable(1f) }
    LaunchedEffect(source, calm) {
        if (calm) return@LaunchedEffect
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> launch { pressed.animateTo(ImmersiveMotion.PRESS_SCALE, ImmersiveMotion.quick()) }
                is PressInteraction.Release, is PressInteraction.Cancel -> launch { pressed.animateTo(1f, ImmersiveMotion.smooth()) }
            }
        }
    }
    return Modifier.graphicsLayer {
        scaleX = pressed.value
        scaleY = pressed.value
    }
}

/**
 * 0..1: how lit the circle behind a pressed control is. It lights up quickly when touched and
 * fades when let go; a quick tap shows it whole. Nothing with «Reducir movimiento».
 */
@Composable
private fun rememberGlassFlash(source: MutableInteractionSource): () -> Float {
    val flash = remember { Animatable(0f) }
    val calm = Sonora.visual.reduceMotion
    LaunchedEffect(source, calm) {
        if (calm) return@LaunchedEffect
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> launch { flash.animateTo(1f, tween(ImmersiveMotion.FLASH_IN_MS)) }
                is PressInteraction.Release, is PressInteraction.Cancel -> launch {
                    // Let the light reach its peak first, so a quick tap is seen.
                    flash.animateTo(1f, tween(((1f - flash.value) * ImmersiveMotion.FLASH_IN_MS).toInt()))
                    flash.animateTo(0f, tween(ImmersiveMotion.FLASH_OUT_MS, easing = ImmersiveMotion.EaseOut))
                }
            }
        }
    }
    return { flash.value }
}
