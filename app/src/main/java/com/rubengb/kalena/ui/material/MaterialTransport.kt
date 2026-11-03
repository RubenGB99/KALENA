package com.rubengb.kalena.ui.material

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
 * Style Material's playback controls (prototype, 2-nov): Material 3 Expressive's button group —
 * previous and next tonal (secondary container), play / pause wide in primary, all 96 dp tall —
 * whose corners tighten while pressed (the «shape morph» of Expressive's buttons), then a row of
 * plain icons: shuffle, where it sounds, the queue and repeat (on: primary container).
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
) {
    val scheme = MaterialTheme.colorScheme
    val playing = state.isPlaying || (state.playWhenReady && state.isBuffering)
    Row(
        modifier.fillMaxWidth().height(96.dp * scale),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupButton(Icons.Rounded.SkipPrevious, "Anterior", 76.dp * scale, 96.dp * scale, 32.dp * scale, scheme.secondaryContainer, scheme.onSecondaryContainer, enabled = true, onClick = onPrevious)
        GroupButton(null, if (playing) "Pausar" else "Reproducir", 132.dp * scale, 96.dp * scale, 40.dp * scale, scheme.primary, scheme.onPrimary, enabled = state.hasMedia, onClick = onPlayPause) { tint, size ->
            com.rubengb.kalena.ui.components.PlayPauseIcon(isPlaying = playing, tint = tint, modifier = Modifier.size(size))
        }
        GroupButton(Icons.Rounded.SkipNext, "Siguiente", 76.dp * scale, 96.dp * scale, 32.dp * scale, scheme.secondaryContainer, scheme.onSecondaryContainer, enabled = state.hasNext, onClick = onNext)
    }
}

@Composable
private fun GroupButton(
    icon: ImageVector?,
    label: String,
    width: Dp,
    height: Dp,
    iconSize: Dp,
    container: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    custom: (@Composable (Color, Dp) -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    // Expressive: a full pill at rest, tighter corners while the finger is on it.
    val corner by animateDpAsState(if (pressed) height * 0.3f else height / 2, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), label = "groupCorner")
    val fill by animateColorAsState(if (enabled) container else container.copy(alpha = 0.38f), label = "groupFill")
    Box(
        Modifier
            .size(width, height)
            .clip(RoundedCornerShape(corner))
            .background(fill)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) content else content.copy(alpha = 0.38f)
        if (custom != null) custom(tint, iconSize) else if (icon != null) Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
    }
}

/** The row under the group: plain icons, an «on» one in a primary-container circle. */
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
        if (showShuffleRepeat) ExtraButton(Icons.Rounded.Shuffle, if (state.shuffle) "Desactivar aleatorio" else "Activar aleatorio", state.shuffle, onShuffle)
        ExtraButton(Icons.Rounded.SpeakerGroup, "Elegir dónde suena", false, onOutput)
        if (onQueue != null) ExtraButton(Icons.AutoMirrored.Rounded.QueueMusic, "Cola", false, onQueue)
        if (showShuffleRepeat) ExtraButton(
            if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            when (state.repeatMode) { Player.REPEAT_MODE_OFF -> "Repetir"; Player.REPEAT_MODE_ALL -> "Repetir una"; else -> "No repetir" },
            state.repeatMode != Player.REPEAT_MODE_OFF,
            onRepeat,
        )
    }
}

@Composable
private fun ExtraButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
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
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
    }
}

