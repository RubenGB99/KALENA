package com.rubengb.kalena.ui.material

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
        GroupButton(0, pressed, { pressed = it }, "skip_previous", previousLabel, 76f, 32.dp, scale, scheme.secondaryContainer, scheme.onSecondaryContainer, enabled = true, onClick = onPrevious)
        GroupButton(1, pressed, { pressed = it }, if (playing) "pause" else "play_arrow", if (playing) "Pausar" else "Reproducir", 132f, 40.dp, scale, scheme.primary, scheme.onPrimary, enabled = state.hasMedia, onClick = onPlayPause)
        GroupButton(2, pressed, { pressed = it }, "skip_next", nextLabel, 76f, 32.dp, scale, scheme.secondaryContainer, scheme.onSecondaryContainer, enabled = state.hasNext, onClick = onNext)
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
        if (showShuffleRepeat) ExtraButton("shuffle", if (state.shuffle) "Desactivar aleatorio" else "Aleatorio", state.shuffle, onShuffle)
        ExtraButton("speaker_group", "Kalena Connect", false, onOutput)
        if (onQueue != null) ExtraButton("queue_music", "Cola", false, onQueue)
        if (showShuffleRepeat) ExtraButton(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) "repeat_one" else "repeat",
            when (state.repeatMode) { Player.REPEAT_MODE_OFF -> "Repetir"; Player.REPEAT_MODE_ALL -> "Repetir una"; else -> "No repetir" },
            state.repeatMode != Player.REPEAT_MODE_OFF,
            onRepeat,
        )
    }
}

/** A 48 round icon of the player (`.icon-btn`), on: on-primary-container on primary-container. */
@Composable
fun ExtraButton(icon: String, label: String, on: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (on) scheme.primaryContainer else Color.Transparent, label = "extraBg")
    val tint by animateColorAsState(if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant, label = "extraTint")
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        MSym(icon, tint = tint)
    }
}
