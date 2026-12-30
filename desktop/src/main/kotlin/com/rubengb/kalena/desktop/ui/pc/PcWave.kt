package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * The song's bar, the phone's own (Rubén, 30-dic: «la barra de progreso no es la de Material»): Material 3's
 * wavy progress with its thumb ([drawSeekWave], the same measures). It waves while it plays; flat when paused,
 * near the ends, with «Reducir movimiento» and with another program in front (it would redraw for nobody).
 */
@Composable
internal fun PcWave(app: AppState, modifier: Modifier, high: Dp = 24.dp, colour: Color = S.primary, rest: Color = S.secondaryContainer) {
    val state = LocalPlayerState.current
    val length = state.durationMs
    val waves = state.playing && !app.look.reduceMotion && !app.slowScreen && (app.windowFocused || app.miniShown)
    val at = rememberClock(state, if (waves) 0 else 250)
    var amp by remember { mutableFloatStateOf(0f) }
    var phase by remember { mutableFloatStateOf(0f) }
    var dragged by remember { mutableStateOf<Float?>(null) }
    fun part() = if (length > 0) (at.value.toFloat() / length).coerceIn(0f, 1f) else 0f
    // The place drawn, by thousandths: at rest the bar draws itself again when it is seen to move, not at every picture.
    val seen by remember(length) { androidx.compose.runtime.derivedStateOf { kotlin.math.round(part() * 2_000f) / 2_000f } }
    val seek by rememberUpdatedState { f: Float -> if (length > 0) app.player?.seek((f * length).toLong()) }
    LaunchedEffect(waves, length) {
        var last = 0L
        while (waves || amp > 0f) withFrameNanos { n ->
            val dt = if (last == 0L) 16f else ((n - last) / 1e6f).coerceIn(0f, 100f)
            last = n
            // Material's: none near the ends; it comes and goes in about 300 ms.
            val target = if (waves && part() > 0.1f && part() < 0.95f) 1f else 0f
            amp += (target - amp) * (1f - kotlin.math.exp(-dt / 100f))
            if (target == 0f && amp < 0.001f) amp = 0f
            if (waves) phase = (phase + dt / 1000f) % 1_000f
        }
    }
    Canvas(
        modifier.height(high).then(if (length > 0) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier).semantics { contentDescription = "Progreso, ${clock(state.positionMs)} de ${clock(length)}" }
            .pointerInput(length > 0) {
                if (length <= 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false); down.consume()
                    fun to(x: Float) = (x / size.width).coerceIn(0f, 1f)
                    dragged = to(down.position.x)
                    try {
                        while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) break; c.consume(); dragged = to(c.position.x) }
                        dragged?.let { seek(it) }
                    } finally { dragged = null }
                }
            },
    ) { drawSeekWave(dragged ?: if (waves) part() else seen, amp, phase, colour, rest, high.toPx()) }
}

/** Material 3's wavy indicator measures (dp). */
private const val WAVE_STROKE_DP = 4f
private const val WAVE_HEIGHT_DP = 3f
private const val WAVE_LENGTH_DP = 40f
private const val WAVE_GAP_DP = 6f
private const val WAVE_THUMB_W_DP = 4f
private const val WAVE_STOP_DP = 4f

/**
 * Draws the seek bar at [fraction] (see [Wave]); [amplitude] 0 (flat) … 1; [phase] in waves (one a
 * second).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSeekWave(fraction: Float, amplitude: Float, phase: Float, played: Color, rest: Color, thumbHigh: Float) {
    val stroke = WAVE_STROKE_DP.dp.toPx()
    val half = stroke / 2f
    val mid = size.height / 2f
    val thumbW = WAVE_THUMB_W_DP.dp.toPx()
    val gap = WAVE_GAP_DP.dp.toPx()
    // The thumb never leaves the bar; the lines' round ends stay inside it.
    val x = (half + (size.width - 2f * half) * fraction.coerceIn(0f, 1f)).coerceIn(thumbW / 2f, size.width - thumbW / 2f)
    // The rest, up to Material's stop dot at the end.
    val restFrom = x + thumbW / 2f + gap + half
    val restTo = size.width - half
    if (restFrom < restTo) drawLine(rest, Offset(restFrom, mid), Offset(restTo, mid), strokeWidth = stroke, cap = StrokeCap.Round)
    val stop = WAVE_STOP_DP.dp.toPx()
    if (restTo - restFrom > stop) drawCircle(played, radius = stop / 2f, center = Offset(size.width - half, mid))
    // The played part: from the start to the gap before the thumb.
    val playedTo = x - thumbW / 2f - gap - half
    if (playedTo > half) {
        val a = WAVE_HEIGHT_DP.dp.toPx() * amplitude
        if (a < 0.1f) {
            drawLine(played, Offset(half, mid), Offset(playedTo, mid), strokeWidth = stroke, cap = StrokeCap.Round)
        } else {
            val length = WAVE_LENGTH_DP.dp.toPx()
            // The wave grows over its first half wave (no step at the start).
            fun y(px: Float): Float {
                val ramp = ((px - half) / (length / 2f)).coerceIn(0f, 1f)
                return mid + a * ramp * sin((2.0 * PI * (px / length - phase)).toFloat())
            }
            // Curves, as Material draws its wave (eight to a wave, each matching the sine's slope
            // at both ends): smooth at any width and light for the screen to draw (straight pieces
            // of 2 showed their corners on the tablet, and many tiny ones weigh on every frame).
            fun slope(px: Float): Float { val e = 0.5f; return (y(px + e) - y(px - e)) / (2f * e) }
            val path = Path()
            path.moveTo(half, y(half))
            val step = length / 8f
            var x0 = half
            while (x0 < playedTo) {
                val x1 = min(x0 + step, playedTo)
                val h = (x1 - x0) / 3f
                val y0 = y(x0); val y1 = y(x1)
                path.cubicTo(x0 + h, y0 + h * slope(x0), x1 - h, y1 - h * slope(x1), x1, y1)
                x0 = x1
            }
            drawPath(path, played, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
    val thumbH = thumbHigh
    drawRoundRect(played, topLeft = Offset(x - thumbW / 2f, mid - thumbH / 2f), size = androidx.compose.ui.geometry.Size(thumbW, thumbH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(thumbW / 2f))
}

