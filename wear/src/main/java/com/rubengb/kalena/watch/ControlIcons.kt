package com.rubengb.kalena.watch

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.wear.compose.material.Icon

/*
 * Galaxy watch controls (Jorge's note of 20-oct, G3): the same movements as on the phone, only
 * when pressed (nothing loops, nothing in «En reposo», none with «Reducir movimiento»):
 *  - previous / next: the bar swallows the arrow while a new small one grows in from the other side;
 *  - play / pause: the new symbol grows in from the left while the old one leaves to the right.
 */

/** How long the arrows and play / pause take (as on the phone's Galaxy). */
internal const val GALAXY_SKIP_MS = 300
internal const val GALAXY_PLAY_MS = 250

/**
 * "Next" / "previous" (arrow + bar): every time [trigger] changes, the arrow goes into the bar
 * and is cut off where it meets it (never seen beyond) while a new small one grows into place.
 */
@Composable
fun SkipIcon(next: Boolean, trigger: Int, tint: Color, still: Boolean, modifier: Modifier = Modifier) {
    val progress = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (still) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(GALAXY_SKIP_MS, easing = FastOutSlowInEasing))
    }
    Canvas(modifier) {
        val u = size.minDimension / 24f
        withTransform({ if (!next) scale(-1f, 1f, pivot = center) }) {
            val a = progress.value
            drawRoundRect(tint, topLeft = Offset(16f * u, 6f * u), size = Size(2f * u, 12f * u), cornerRadius = CornerRadius(u, u))
            if (a >= 1f) {
                drawArrow(tint, u, 0f, 1f)
                return@withTransform
            }
            // Leaving: whole into the bar, cut off at its edge; gone by 70 %.
            clipRect(right = 16f * u) { drawArrow(tint, u, dx = 10f * (a / 0.7f).coerceAtMost(1f), scale = 1f) }
            // Arriving: small from the left, growing into place.
            val inn = ((a - 0.15f) / 0.85f).coerceIn(0f, 1f)
            if (inn > 0f) drawArrow(tint.copy(alpha = tint.alpha * (inn * 3f).coerceAtMost(1f)), u, dx = -6f * (1f - inn), scale = 0.3f + 0.7f * inn)
        }
    }
}

/** Rounded arrow of the skip icon (24-unit grid), moved by [dx] units and scaled. */
private fun DrawScope.drawArrow(color: Color, u: Float, dx: Float, scale: Float) {
    val path = Path().apply {
        moveTo(7.2f * u, 7.8f * u)
        lineTo(7.2f * u, 16.2f * u)
        lineTo(13.2f * u, 12f * u)
        close()
    }
    translate(left = dx * u) {
        scale(scale, scale, pivot = Offset(9.6f * u, 12f * u)) {
            drawPath(path, color, style = Fill)
            drawPath(path, color, style = Stroke(width = 1.6f * u, join = StrokeJoin.Round))
        }
    }
}

/**
 * Play / pause that morphs whenever [isPlaying] changes: the new symbol grows in from the left,
 * small, while the old one leaves to the right, fading.
 */
@Composable
fun PlayPauseIcon(isPlaying: Boolean, tint: Color, still: Boolean, modifier: Modifier = Modifier) {
    var from by remember { mutableStateOf(isPlaying) }
    var to by remember { mutableStateOf(isPlaying) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(isPlaying) {
        if (isPlaying == to) return@LaunchedEffect
        from = to
        to = isPlaying
        if (still) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(GALAXY_PLAY_MS, easing = FastOutSlowInEasing))
    }
    fun iconFor(playing: Boolean) = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow
    Box(modifier) {
        if (progress.value < 1f) {
            Icon(
                iconFor(from),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val t = progress.value
                    translationX = size.width * 0.3f * t
                    scaleX = 1f - 0.5f * t
                    scaleY = 1f - 0.5f * t
                    alpha = (1f - t * 1.4f).coerceIn(0f, 1f)
                },
            )
        }
        Icon(
            iconFor(to),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val t = progress.value
                translationX = -size.width * 0.38f * (1f - t)
                val s = 0.2f + 0.8f * t
                scaleX = s
                scaleY = s
                alpha = t
            },
        )
    }
}

/**
 * What play / pause shows: at once the opposite when it is touched (the phone answers a moment
 * later), then whatever the phone says (it calls [settle]), or back after [TIMEOUT_MS] if it never does.
 */
internal class OptimisticPlaying {
    var touched: Boolean? by mutableStateOf(null)
        private set

    fun shown(playing: Boolean): Boolean = touched ?: playing

    fun touch(playing: Boolean) {
        touched = !shown(playing)
    }

    fun settle() {
        touched = null
    }

    companion object {
        const val TIMEOUT_MS = 2500L
    }
}
