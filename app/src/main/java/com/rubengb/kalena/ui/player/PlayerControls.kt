package com.rubengb.kalena.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableIntStateOf
import com.rubengb.kalena.ui.components.PlayPauseIcon
import com.rubengb.kalena.ui.components.ShuffleIcon
import com.rubengb.kalena.ui.components.SkipIcon
import com.rubengb.kalena.ui.components.popOnChange
import com.rubengb.kalena.ui.components.pressScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.player.PlayerUiState

/**
 * Seek bar with a thin track that grows while dragging. Supports tap-to-seek, drag and
 * TalkBack's "set progress" action.
 */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    /** Shown centred between the elapsed and remaining times (e.g. the quality badge). */
    center: (@Composable () -> Unit)? = null,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    // Position just asked for: shown until the player reports it, so the bar never jumps back
    // to the old position for a moment after releasing it.
    var pendingMs by remember { mutableStateOf<Long?>(null) }
    val pending = pendingMs
    val currentPosition by rememberUpdatedState(positionMs)
    LaunchedEffect(pending) {
        if (pending == null) return@LaunchedEffect
        kotlinx.coroutines.withTimeoutOrNull(2_000) {
            snapshotFlow { currentPosition }.first { kotlin.math.abs(it - pending) < 1_500 }
        }
        pendingMs = null
    }
    val latestOnSeek by rememberUpdatedState(onSeek)
    val seekNow: (Long) -> Unit = { ms ->
        pendingMs = ms
        latestOnSeek(ms)
    }
    val basePosition = pending ?: positionMs
    val fraction = if (durationMs <= 0) 0f else if (dragging) dragFraction else (basePosition.toFloat() / durationMs).coerceIn(0f, 1f)
    val thickness by animateFloatAsState(if (dragging) 10f else 5f, label = "thickness")
    val shownPosition = if (dragging) (dragFraction * durationMs).toLong() else basePosition

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics {
                    contentDescription = "Posición de reproducción"
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        seekNow((target.coerceIn(0f, 1f) * durationMs).toLong())
                        true
                    }
                }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0) seekNow(((offset.x / size.width).coerceIn(0f, 1f) * durationMs).toLong())
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (durationMs > 0) seekNow((dragFraction * durationMs).toLong())
                            dragging = false
                        },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            dragFraction = (dragFraction + dx / size.width).coerceIn(0f, 1f)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val h = thickness.dp.toPx() / 2
                val y = (size.height - h) / 2
                drawRoundRect(color.copy(alpha = 0.25f), Offset(0f, y), Size(size.width, h), CornerRadius(h, h))
                drawRoundRect(color, Offset(0f, y), Size(size.width * fraction, h), CornerRadius(h, h))
                if (dragging) drawCircle(color, radius = h * 1.6f, center = Offset(size.width * fraction, size.height / 2))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(formatDuration(shownPosition), style = MaterialTheme.typography.labelSmall, color = color.copy(alpha = 0.7f))
            Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { center?.invoke() }
            Text(
                "-" + formatDuration((durationMs - shownPosition).coerceAtLeast(0)),
                style = MaterialTheme.typography.labelSmall,
                color = color.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
fun TransportControls(
    state: PlayerUiState,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = true,
    /** Size setting of the player controls (1 = normal). */
    scale: Float = 1f,
    showShuffleRepeat: Boolean = true,
) {
    val main = (if (large) 76.dp else 60.dp) * scale
    val skip = 56.dp * scale
    val skipIcon = 40.dp * scale
    var prevTaps by remember { mutableIntStateOf(0) }
    var nextTaps by remember { mutableIntStateOf(0) }
    val prevSource = remember { MutableInteractionSource() }
    val nextSource = remember { MutableInteractionSource() }
    val playSource = remember { MutableInteractionSource() }
    val shuffleSource = remember { MutableInteractionSource() }
    val shuffleTint by animateColorAsState(if (state.shuffle) Color.White else Color.White.copy(alpha = 0.5f), label = "shuffleTint")
    val repeatTint by animateColorAsState(if (state.repeatMode != Player.REPEAT_MODE_OFF) Color.White else Color.White.copy(alpha = 0.5f), label = "repeatTint")
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!showShuffleRepeat) Spacer(Modifier.size(48.dp)) else IconButton(
            onClick = onShuffle,
            modifier = Modifier.pressScale(shuffleSource),
            interactionSource = shuffleSource,
        ) {
            ShuffleIcon(
                enabled = state.shuffle,
                tint = shuffleTint,
                modifier = Modifier
                    .size(24.dp)
                    .popOnChange(state.shuffle)
                    .semantics { contentDescription = if (state.shuffle) "Desactivar aleatorio" else "Activar aleatorio" },
            )
        }
        IconButton(
            onClick = { prevTaps++; onPrevious() },
            modifier = Modifier.size(skip).pressScale(prevSource),
            interactionSource = prevSource,
        ) {
            SkipIcon(
                next = false,
                trigger = prevTaps,
                tint = Color.White,
                modifier = Modifier.size(skipIcon).semantics { contentDescription = "Anterior" },
            )
        }
        Box(
            Modifier
                .size(main)
                .pressScale(playSource, pressedScale = 0.92f)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = onPlayPause, modifier = Modifier.size(main), interactionSource = playSource) {
                PlayPauseIcon(
                    isPlaying = state.isPlaying,
                    tint = Color.Black,
                    modifier = Modifier
                        .size((if (large) 42.dp else 34.dp) * scale)
                        .semantics { contentDescription = if (state.isPlaying) "Pausar" else "Reproducir" },
                )
            }
            if (state.isBuffering && state.playWhenReady) {
                CircularProgressIndicator(color = Color.Black.copy(alpha = 0.35f), strokeWidth = 2.dp, modifier = Modifier.size(main - 8.dp))
            }
        }
        IconButton(
            onClick = { nextTaps++; onNext() },
            modifier = Modifier.size(skip).pressScale(nextSource),
            enabled = state.hasNext,
            interactionSource = nextSource,
        ) {
            SkipIcon(
                next = true,
                trigger = nextTaps,
                tint = if (state.hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                modifier = Modifier.size(skipIcon).semantics { contentDescription = "Siguiente" },
            )
        }
        if (!showShuffleRepeat) Spacer(Modifier.size(48.dp)) else IconButton(onClick = onRepeat) {
            val (icon, label) = when (state.repeatMode) {
                Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne to "Repetir una (pulsa para desactivar)"
                Player.REPEAT_MODE_ALL -> Icons.Rounded.Repeat to "Repetir todo (pulsa para repetir una)"
                else -> Icons.Rounded.Repeat to "Repetir desactivado (pulsa para repetir todo)"
            }
            Icon(icon, contentDescription = label, tint = repeatTint, modifier = Modifier.popOnChange(state.repeatMode, turn = true))
        }
    }
}
