package com.rubengb.kalena.ui.material

import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.rubengb.kalena.player.PlayerUiState

/**
 * Style Material's playback controls, exactly the prototype's `.group`: previous and next 76 wide
 * in secondary-container, play / pause 132 wide in primary, all 96 high and 8 apart, round (48).
 * Pressing one, it widens 16 and its neighbours give way 8 (each width on the spatial-fast spring),
 * and its corners go to 20 (200 ms, standard curve). The icons are Material Symbols, filled
 * (32; play / pause 40), swapped at once as the prototype does.
 */
@Composable
fun MaterialTransport(
    state: PlayerUiState,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    /** Smaller screens (and the tablet's panel) scale the group down; 1 = the prototype's sizes. */
    scale: Float = 1f,
    previousLabel: String = "Anterior",
    nextLabel: String = "Siguiente",
) {
    val scheme = MaterialTheme.colorScheme
    val playing = state.isPlaying || (state.playWhenReady && state.isBuffering)
    var pressed by remember { mutableIntStateOf(-1) }
    Row(
        modifier.fillMaxWidth().height(96.dp * scale),
        horizontalArrangement = Arrangement.spacedBy(8.dp * scale, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val v = com.rubengb.kalena.ui.theme.Sonora.visual
        // Color tonal: previous and next on the tertiary container (15-nov).
        val side = if (v.tonal) scheme.tertiaryContainer else scheme.secondaryContainer
        val onSide = if (v.tonal) scheme.onTertiaryContainer else scheme.onSecondaryContainer
        GroupButton(0, pressed, { pressed = it }, "skip_previous", previousLabel, 76f, 32.dp, scale, side, onSide, enabled = true, onClick = onPrevious)
        if (v.shapes) MorphingPlayButton(playing, if (playing) "Pausar" else "Reproducir", scale, scheme.primary, scheme.onPrimary, enabled = state.hasMedia, onClick = onPlayPause)
        else GroupButton(1, pressed, { pressed = it }, if (playing) "pause" else "play_arrow", if (playing) "Pausar" else "Reproducir", 132f, 40.dp, scale, scheme.primary, scheme.onPrimary, enabled = state.hasMedia, onClick = onPlayPause)
        GroupButton(2, pressed, { pressed = it }, "skip_next", nextLabel, 76f, 32.dp, scale, side, onSide, enabled = state.hasNext, onClick = onNext)
    }
}

@Composable
private fun GroupButton(
    index: Int,
    pressed: Int,
    setPressed: (Int) -> Unit,
    icon: String,
    label: String,
    baseWidth: Float,
    iconSize: Dp,
    scale: Float,
    container: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val me by source.collectIsPressedAsState()
    LaunchedEffect(me) { if (me) setPressed(index) else if (pressed == index) setPressed(-1) }
    val target = when {
        pressed < 0 -> baseWidth
        pressed == index -> baseWidth + 16f
        else -> baseWidth - 8f
    }
    val width by animateFloatAsState(target, spring(dampingRatio = 0.6f, stiffness = 800f), label = "groupWidth")
    val corner by animateDpAsState(if (pressed == index) 20.dp else 48.dp, tween(200, easing = StandardEasing), label = "groupCorner")
    val tint = if (enabled) content else content.copy(alpha = 0.38f)
    Box(
        Modifier
            .width(width.dp * scale)
            .height(96.dp * scale)
            .clip(RoundedCornerShape(corner * scale))
            .background(if (enabled) container else container.copy(alpha = 0.38f))
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        MSym(icon, size = iconSize * scale, fill = true, tint = tint)
    }
}

/** The row under the group (`.extras`): plain icons spread out, an «on» one in a primary-container circle. */
@Composable
fun MaterialExtras(
    state: PlayerUiState,
    onShuffle: () -> Unit,
    onOutput: () -> Unit,
    onQueue: (() -> Unit)?,
    onRepeat: () -> Unit,
    showShuffleRepeat: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
        if (showShuffleRepeat) ExtraButton("shuffle", if (state.shuffle) "Desactivar aleatorio" else "Aleatorio", state.shuffle, ExtraMotion.SHUFFLE, onShuffle)
        ExtraButton("speaker_group", "Kalena Connect", false, onClick = onOutput)
        if (onQueue != null) ExtraButton("queue_music", "Cola", false, onClick = onQueue)
        if (showShuffleRepeat) ExtraButton(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) "repeat_one" else "repeat",
            when (state.repeatMode) { Player.REPEAT_MODE_OFF -> "Repetir"; Player.REPEAT_MODE_ALL -> "Repetir una"; else -> "No repetir" },
            state.repeatMode != Player.REPEAT_MODE_OFF,
            ExtraMotion.REPEAT,
            onRepeat,
        )
    }
}

/** How a button of the row moves when it is pressed (3.0.1, Rubén: «animaciones con sentido»). */
enum class ExtraMotion { NONE, SHUFFLE, REPEAT }

/**
 * A 48 round icon of the player (`.icon-btn`), on: on-primary-container on primary-container.
 *
 * Animations that say what the button does (Rubén, 3-nov):
 *  - its «on» circle grows from the middle on a springy curve (and shrinks away when off);
 *  - shuffle: turning it on, the icon's arrows cross — a quick side-to-side shake with a little
 *    tilt, as if mixing; off, it settles back;
 *  - repeat: each change turns the icon one full lap (the loop it stands for), and «repetir una»
 *    pops its «1» in;
 *  - every button gives a little under the finger (95 %).
 */
@Composable
fun ExtraButton(icon: String, label: String, on: Boolean, motion: ExtraMotion = ExtraMotion.NONE, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val circle by animateFloatAsState(if (on) 1f else 0f, if (reduce) tween(120) else spring(dampingRatio = 0.55f, stiffness = 500f), label = "extraCircle")
    val tint by animateColorAsState(if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant, label = "extraTint")
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.6f, stiffness = 800f), label = "extraPress")
    // Shuffle's shake and repeat's lap, started by a change (not on the first frame).
    val turn = remember { androidx.compose.animation.core.Animatable(0f) }
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(on, icon) {
        if (first) { first = false; return@LaunchedEffect }
        if (reduce) return@LaunchedEffect
        when (motion) {
            ExtraMotion.REPEAT -> { turn.snapTo(0f); turn.animateTo(1f, tween(520, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
            ExtraMotion.SHUFFLE -> if (on) {
                shake.snapTo(0f)
                shake.animateTo(1f, tween(460, easing = androidx.compose.animation.core.LinearEasing))
                shake.snapTo(0f)
            }
            ExtraMotion.NONE -> Unit
        }
    }
    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .clip(CircleShape)
            .drawBehind { if (circle > 0.001f) drawCircle(scheme.primaryContainer, radius = size.minDimension / 2 * circle.coerceAtMost(1.08f)) }
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(bounded = true), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = icon,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(spring(dampingRatio = 0.5f, stiffness = 600f), initialScale = 0.6f) + androidx.compose.animation.fadeIn(tween(120))) togetherWith
                    (androidx.compose.animation.scaleOut(tween(120), targetScale = 0.6f) + androidx.compose.animation.fadeOut(tween(100)))
            },
            label = "extraIcon",
        ) { name ->
            MSym(
                name, tint = tint,
                modifier = Modifier.graphicsLayer {
                    if (motion == ExtraMotion.REPEAT) rotationZ = 360f * turn.value
                    if (motion == ExtraMotion.SHUFFLE && shake.value > 0f) {
                        // Three swings that die out (≈ sin with a falling envelope).
                        val t = shake.value
                        val swing = kotlin.math.sin(t * 3f * 2f * Math.PI.toFloat()) * (1f - t)
                        translationX = swing * 4.dp.toPx()
                        rotationZ = swing * 10f
                    }
                },
            )
        }
    }
}


/**
 * Formas (15-nov): play / pause as Material Expressive's morphing button. Paused, a 9-point
 * cookie; playing, it becomes a 10-point soft burst (a spring, Material's expressive spatial one)
 * that turns slowly while the music plays.
 */
@Composable
private fun MorphingPlayButton(playing: Boolean, label: String, scale: Float, container: Color, content: Color, enabled: Boolean, onClick: () -> Unit) {
    val morph = remember { androidx.graphics.shapes.Morph(ExpressiveShapes.cookie9, ExpressiveShapes.softBurst) }
    val p = remember { androidx.compose.animation.core.Animatable(if (playing) 1f else 0f) }
    LaunchedEffect(playing) { p.animateTo(if (playing) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 380f)) }
    val turn = remember { androidx.compose.animation.core.Animatable(0f) }
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    LaunchedEffect(playing, still) {
        if (playing && !still) {
            while (true) turn.animateTo(turn.value + 360f, tween(20000, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    val shape = remember(morph) { MorphShape(morph) { p.value } }
    val tint = if (enabled) content else content.copy(alpha = 0.38f)
    Box(
        Modifier
            .size(96.dp * scale)
            .graphicsLayer { rotationZ = turn.value % 360f }
            .clip(shape)
            .background(if (enabled) container else container.copy(alpha = 0.38f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { rotationZ = -(turn.value % 360f) }) {
            MSym(if (playing) "pause" else "play_arrow", size = 40.dp * scale, fill = true, tint = tint)
        }
    }
}
