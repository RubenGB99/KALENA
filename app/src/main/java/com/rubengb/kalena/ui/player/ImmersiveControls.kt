package com.rubengb.kalena.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import com.rubengb.kalena.ui.theme.ImmersiveShapes
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * Inmersivo's controls (Rubén's reform of 27-oct, §5), as Apple Music's, measured on Apple's own
 * screenshots of Now Playing: previous and next two rounded triangles (39 × 22 pt) 107 pt either
 * side of play / pause (40 pt tall), all white and without any background. Pressed, a button shrinks
 * a little while a see-through circle lights up behind it and fades; the triangles move the way of
 * the jump and play morphs into pause. As in Music, shuffle and repeat are not here but at the top
 * of the queue (Rubén, 27-oct, after seeing Apple's measures crowd them).
 */
@Composable
fun ImmersiveTransport(
    state: PlayerUiState,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    /** Size setting of the player controls (1 = normal). */
    scale: Float = 1f,
) {
    var prevTaps by remember { mutableIntStateOf(0) }
    var nextTaps by remember { mutableIntStateOf(0) }
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = remember { CentredArrangement(floatArrayOf(-ImmersiveShapes.SKIP_OFFSET, 0f, ImmersiveShapes.SKIP_OFFSET)) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PressButton(size = ImmersiveShapes.SKIP_TOUCH * scale, label = "Anterior", onClick = { prevTaps++; onPrevious() }) {
            AppleSkipIcon(next = false, trigger = prevTaps, tint = Color.White, modifier = Modifier.width(ImmersiveShapes.SKIP_GLYPH_W * scale).height(ImmersiveShapes.SKIP_GLYPH_H * scale))
        }
        PressButton(size = ImmersiveShapes.PLAY_TOUCH * scale, label = if (state.isPlaying) "Pausar" else "Reproducir", onClick = onPlayPause) {
            ApplePlayPauseIcon(isPlaying = state.isPlaying, tint = Color.White, modifier = Modifier.size(ImmersiveShapes.PLAY_GLYPH_H * scale))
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
            AppleSkipIcon(
                next = true,
                trigger = nextTaps,
                tint = if (state.hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                modifier = Modifier.width(ImmersiveShapes.SKIP_GLYPH_W * scale).height(ImmersiveShapes.SKIP_GLYPH_H * scale),
            )
        }
    }
}

/**
 * Places each child with its centre at the row's middle plus [centres] × the row's width (−0.5 and
 * 0.5: against the start and the end), as Music measures its controls from the middle; a child
 * never goes past the row's edges.
 */
internal class CentredArrangement(private val centres: FloatArray) : Arrangement.Horizontal {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, layoutDirection: LayoutDirection, outPositions: IntArray) {
        for (i in sizes.indices) {
            val f = centres.getOrElse(i) { 0f } * if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
            val centre = totalSize / 2f + f * totalSize
            outPositions[i] = (centre - sizes[i] / 2f).toInt().coerceIn(0, (totalSize - sizes[i]).coerceAtLeast(0))
        }
    }

    override fun equals(other: Any?) = other is CentredArrangement && other.centres.contentEquals(centres)
    override fun hashCode() = centres.contentHashCode()
}

/** A big control: shrinks while pressed, with the see-through circle lighting up behind it. */
@Composable
private fun PressButton(
    size: Dp,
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

/**
 * Shuffle / repeat (and the bottom row's lyrics / queue): white; on, Music's light circle behind
 * it and the icon dark ([content] gets the tint to use).
 */
@Composable
internal fun OnToggle(
    on: Boolean,
    label: String,
    stateLabel: String,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val shown = rememberOnState(on)
    val tint by animateColorAsState(
        if (on) Color.Black.copy(alpha = ImmersiveShapes.ON_ICON_ALPHA) else Color.White,
        if (Sonora.visual.reduceMotion) tween(ImmersiveMotion.CALM_FADE_MS) else ImmersiveMotion.quick(),
        label = "onTint",
    )
    Box(
        Modifier
            .size(48.dp)
            .onCircle(shown)
            .then(pressShrink(source))
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                stateDescription = stateLabel
            },
        contentAlignment = Alignment.Center,
    ) { content(tint) }
}

/** 0..1: how much of the «on» circle shows (fades in growing a little; at once with «Reducir movimiento»). */
@Composable
internal fun rememberOnState(on: Boolean): State<Float> = animateFloatAsState(
    if (on) 1f else 0f,
    if (Sonora.visual.reduceMotion) tween(ImmersiveMotion.CALM_FADE_MS) else ImmersiveMotion.quick(),
    label = "onCircle",
)

/**
 * Music's light circle behind what is on ([ImmersiveShapes.ON_CIRCLE] across, white at
 * [ImmersiveShapes.ON_FILL]); it fades in growing from [ImmersiveMotion.GLASS_BOX_FROM]. Read while
 * drawing.
 */
internal fun Modifier.onCircle(shown: State<Float>): Modifier = drawBehind {
    val a = shown.value
    if (a <= 0f) return@drawBehind
    val k = ImmersiveMotion.GLASS_BOX_FROM + (1f - ImmersiveMotion.GLASS_BOX_FROM) * a
    drawCircle(Color.White.copy(alpha = ImmersiveShapes.ON_FILL * a), radius = ImmersiveShapes.ON_CIRCLE.toPx() / 2f * k)
}

/**
 * Music's play / pause (SF Symbols' play.fill and pause.fill, measured: 40 pt tall, play 36 pt wide,
 * pause two bars of 11.5 pt with 6.2 pt between them, rounded corners). Each change morphs one
 * into the other: the bars fold into the two halves of the triangle and back.
 */
@Composable
fun ApplePlayPauseIcon(
    isPlaying: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    corner: Float = GLYPH_CORNER,
    /** Each pause bar and the gap between them, as shares of the height (the mini-player's are its own). */
    barShare: Float = PAUSE_BAR,
    gapShare: Float = PAUSE_GAP,
) {
    // 0: play (triangle), 1: pause (bars).
    val morph = remember { Animatable(if (isPlaying) 1f else 0f) }
    val calm = Sonora.visual.reduceMotion
    LaunchedEffect(isPlaying, calm) {
        val target = if (isPlaying) 1f else 0f
        if (calm) morph.snapTo(target) else morph.animateTo(target, tween(ImmersiveMotion.PLAY_MORPH_MS, easing = ImmersiveMotion.EaseInOut))
    }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Canvas(modifier) {
        // A little taller than the box as play: its rounding takes that off the tips (measured).
        val t = morph.value
        val h = size.height * (1f + (PLAY_ROUNDING_FILL - 1f) * (1f - t))
        val cx = size.width / 2f
        val top = (size.height - h) / 2f
        val bottom = top + h
        // Pause: two bars.
        val bar = h * barShare
        val gap = h * gapShare
        val pw = bar * 2 + gap
        val pl = cx - pw / 2f
        // Play: a triangle pointing right, its middle split in two (the bars' places), a little to
        // the right so it looks centred.
        val tw = h * PLAY_WIDTH
        val tl = cx - tw / 2f + h * PLAY_NUDGE
        val mid = tl + tw / 2f
        val apex = tl + tw
        // At the triangle's middle line its height is half of the full one.
        val midTop = top + h / 4f
        val midBottom = bottom - h / 4f
        fun quad(a: Offset, b: Offset, c: Offset, d: Offset) = android.graphics.Path().apply {
            moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
        }
        fun mix(play: Offset, pause: Offset) = Offset(play.x + (pause.x - play.x) * t, play.y + (pause.y - play.y) * t)
        val left = quad(
            mix(Offset(tl, top), Offset(pl, top)),
            mix(Offset(mid, midTop), Offset(pl + bar, top)),
            mix(Offset(mid, midBottom), Offset(pl + bar, bottom)),
            mix(Offset(tl, bottom), Offset(pl, bottom)),
        )
        val right = quad(
            mix(Offset(mid, midTop), Offset(pl + bar + gap, top)),
            mix(Offset(apex, top + h / 2f), Offset(pl + pw, top)),
            mix(Offset(apex, top + h / 2f), Offset(pl + pw, bottom)),
            mix(Offset(mid, midBottom), Offset(pl + bar + gap, bottom)),
        )
        // One outline for both halves, so only its outer corners are rounded; as play, the triangle
        // itself (the halves' meeting points would leave a notch).
        if (t <= 0f) {
            left.reset()
            left.moveTo(tl, top); left.lineTo(apex, top + h / 2f); left.lineTo(tl, bottom); left.close()
        } else {
            left.op(right, android.graphics.Path.Op.UNION)
        }
        paint.color = tint.toArgb()
        // Play's tips are rounder than pause's bars (measured: 0.14 and 0.08 of the height).
        paint.pathEffect = android.graphics.CornerPathEffect(h * (corner + (PAUSE_CORNER - corner) * t))
        drawIntoCanvas { it.nativeCanvas.drawPath(left, paint) }
    }
}

/**
 * Music's previous / next (SF Symbols' backward.fill / forward.fill: two rounded triangles touching,
 * 39 × 22 pt). Every time [trigger] changes the pair moves one triangle the way of the jump: the
 * front one goes out fading while a new one grows in behind.
 */
@Composable
fun AppleSkipIcon(next: Boolean, trigger: Int, tint: Color, modifier: Modifier = Modifier, corner: Float = SKIP_CORNER, overlap: Float = SKIP_OVERLAP) {
    val step = remember { Animatable(1f) }
    val calm = Sonora.visual.reduceMotion
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (calm) return@LaunchedEffect
        step.snapTo(0f)
        step.animateTo(1f, tween(ImmersiveMotion.SKIP_MOVE_MS, easing = ImmersiveMotion.EaseInOut))
    }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Canvas(modifier) {
        // Each triangle's width: the two share [overlap] of one, the back one's tip under the front one.
        val w = size.width * SKIP_ROUNDING_FILL_X / (2f - overlap)
        val adv = w * (1f - overlap)
        // Centred in the box (the pair is a little wider than it).
        val shift = (size.width - (w + adv)) / 2f
        val h = size.height
        val s = step.value
        paint.pathEffect = android.graphics.CornerPathEffect(h * corner)
        // Drawn pointing right (next) and mirrored for previous.
        val mirror = !next
        fun triangle(left: Float, k: Float, alpha: Float) {
            if (k <= 0.01f || alpha <= 0.01f) return
            val cx = shift + left + w / 2f
            val cy = h / 2f
            val tw = w * k
            // A little taller than the box: the rounding takes that off the tips (measured).
            val th = h * k * SKIP_ROUNDING_FILL
            val path = android.graphics.Path().apply {
                moveTo(cx - tw / 2f, cy - th / 2f)
                lineTo(cx + tw / 2f, cy)
                lineTo(cx - tw / 2f, cy + th / 2f)
                close()
            }
            paint.color = tint.copy(alpha = tint.alpha * alpha).toArgb()
            drawIntoCanvas { it.nativeCanvas.drawPath(path, paint) }
        }
        drawGlyph(mirror) {
            if (s >= 1f) {
                triangle(0f, 1f, 1f)
                triangle(adv, 1f, 1f)
            } else {
                // The front one leaves forwards, shrinking and fading; the back one takes its place;
                // a new one grows in at the back.
                triangle(adv + adv * s, 1f - s, 1f - s)
                triangle(adv * s, 1f, 1f)
                triangle(0f, s, s)
            }
        }
    }
}

private inline fun DrawScope.drawGlyph(mirror: Boolean, block: DrawScope.() -> Unit) {
    if (!mirror) {
        block()
        return
    }
    drawContext.transform.scale(-1f, 1f, Offset(size.width / 2f, size.height / 2f))
    block()
    drawContext.transform.scale(-1f, 1f, Offset(size.width / 2f, size.height / 2f))
}

/** Pause's bars and the gap between them, and play's width, as shares of the glyph's height (measured). */
private const val PAUSE_BAR = 11.5f / 39.7f
private const val PAUSE_GAP = 6.2f / 39.7f
/** (Apple's play is 35 × 39; drawn rounded it came out 73.7 dp wide for 70, so a little narrower.) */
private const val PLAY_WIDTH = 35f / 39f * 70f / 73.7f
/** Play's triangle moved right this share of its height, as SF Symbols centre it by eye (its weight is on the left). */
private const val PLAY_NUDGE = 0.04f
/** Corner rounding of the glyphs, as a share of their height (Apple's icons: ≈ 3 of 39 px). */
private const val GLYPH_CORNER = 0.14f
private const val PAUSE_CORNER = 0.08f
private const val SKIP_CORNER = 0.1f
/** How much of a triangle's width the two of previous / next share. */
private const val SKIP_OVERLAP = 0.05f

/**
 * Rounded, a triangle loses some of its size at its tips: drawn this much bigger so what is seen
 * is the measured size (rendered at 80 dp and measured: play came out 76 dp tall, next 77.3 dp
 * tall and 135.7 dp wide for 140).
 */
private const val PLAY_ROUNDING_FILL = 1.10f
private const val SKIP_ROUNDING_FILL = 1.072f
private const val SKIP_ROUNDING_FILL_X = 1.032f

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
