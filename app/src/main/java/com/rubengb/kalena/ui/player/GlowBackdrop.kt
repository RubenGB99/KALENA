package com.rubengb.kalena.ui.player

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sonando's background with a still cover, Móvil (the design «Carátula en tarjeta sobre fondo
 * oscuro animado», Rubén, 13-oct): almost black, with three big, very soft glows of the cover's
 * colours in its lower half, drifting slowly (13, 17 and 21 s, back and forth). Still with
 * «Reducir movimiento» or without the dynamic background. Places, sizes and paths are the
 * design's, measured on its 390 × 844 screen.
 */
@Composable
fun GlowBackdrop(ref: ArtworkRef?, modifier: Modifier = Modifier) {
    val colors by rememberGlowColors(ref)
    val c1 by animateColorAsState(colors[0], tween(600), label = "glow1")
    val c2 by animateColorAsState(colors[1], tween(600), label = "glow2")
    val c3 by animateColorAsState(colors[2], tween(600), label = "glow3")
    val still = Sonora.visual.reduceMotion || !Sonora.visual.dynamicBackground
    var t1 = 0f
    var t2 = 0f
    var t3 = 0f
    if (!still) {
        val drift = rememberInfiniteTransition(label = "glows")
        fun cycle(ms: Int) = infiniteRepeatable<Float>(tween(ms, easing = LinearEasing), RepeatMode.Reverse)
        t1 = drift.animateFloat(0f, 1f, cycle(13_000), label = "glowA").value
        t2 = drift.animateFloat(0f, 1f, cycle(17_000), label = "glowB").value
        t3 = drift.animateFloat(0f, 1f, cycle(21_000), label = "glowC").value
    }
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(BASE)
                glow(GLOW_A, c1, t1)
                glow(GLOW_B, c2, t2)
                glow(GLOW_C, c3, t3)
            },
    )
}

/** One glow of the design: centre, size and opacity, and its path (three stops: start, middle, end). */
private class Glow(
    val x: Float, val y: Float, val diameter: Float, val alpha: Float,
    val dx: FloatArray, val dy: FloatArray, val scale: FloatArray,
)

private fun DrawScope.glow(g: Glow, color: Color, t: Float) {
    val unit = size.width / DESIGN_W
    // As CSS keyframes: each half of the path eased in and out.
    val half = if (t < 0.5f) 0 else 1
    val f = EASE.transform(if (half == 0) t * 2f else t * 2f - 1f)
    fun along(v: FloatArray) = v[half] + (v[half + 1] - v[half]) * f
    val centre = Offset(g.x * unit + along(g.dx) * unit, size.height * g.y / DESIGN_H + along(g.dy) * unit)
    // The design's circle: its colour fading out by 68 % of the radius, then blurred by 30 px.
    val r = g.diameter / 2f * unit * along(g.scale)
    val outer = r + BLUR * unit
    val c = color.copy(alpha = g.alpha)
    // The blur as a soft, eased edge around 68 % of the radius (no ring).
    val from = (r * 0.68f - BLUR * unit).coerceAtLeast(0f) / outer
    val to = (r * 0.68f + BLUR * unit) / outer
    val stops = Array(EDGE_STEPS + 3) { i ->
        when (i) {
            0 -> 0f to c
            EDGE_STEPS + 2 -> 1f to c.copy(alpha = 0f)
            else -> {
                val k = (i - 1).toFloat() / EDGE_STEPS
                (from + (to - from) * k) to c.copy(alpha = g.alpha * (1f - k * k * (3f - 2f * k)))
            }
        }
    }
    drawCircle(
        Brush.radialGradient(*stops, center = centre, radius = outer),
        radius = outer,
        center = centre,
    )
}

/** The three colours of [ref]'s cover for the glows (transparent until known). */
@Composable
private fun rememberGlowColors(ref: ArtworkRef?): State<List<Color>> {
    val context = LocalContext.current
    val key = ref?.let { "${it.itemId}:${it.tag}:${it.type}" }
    val state = remember(key) { mutableStateOf(key?.let { cache.get(it) } ?: NONE) }
    LaunchedEffect(key) {
        if (ref == null || key == null || cache.get(key) != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(JellyfinUrls.image(ref.itemId, ref.tag, 96, ref.type))
            .size(96)
            .allowHardware(false)
            .build()
        val bitmap = ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val colors = withContext(Dispatchers.Default) {
            val swatches = Palette.from(bitmap).maximumColorCount(16).generate().swatches.map { it.rgb to it.population }
            glowColorsOf(swatches).map { Color(it) }
        }
        cache.put(key, colors)
        state.value = colors
    }
    return state
}

private val cache = android.util.LruCache<String, List<Color>>(60)

/**
 * The three glow colours from a cover's colours ([swatches]: colour and how much of the cover it
 * covers): the most present ones, leaving out near black and near white (they would not glow on
 * the dark background) and repeats of one already chosen; each one brought to a medium lightness,
 * as the design's. If the cover has fewer, the first ones are used again.
 */
internal fun glowColorsOf(swatches: List<Pair<Int, Int>>): List<Int> {
    val chosen = mutableListOf<FloatArray>()
    for ((rgb, _) in swatches.sortedByDescending { it.second }) {
        val hsl = hslOf(rgb)
        if (hsl[2] < 0.12f || hsl[2] > 0.92f) continue
        if (chosen.any { close(it, hsl) }) continue
        chosen += hsl
        if (chosen.size == 3) break
    }
    if (chosen.isEmpty()) {
        // Black-and-white covers: a soft grey glow, nothing invented.
        chosen += floatArrayOf(0f, 0f, 0.45f)
    }
    return List(3) { i ->
        val hsl = chosen[i % chosen.size].copyOf()
        hsl[2] = hsl[2].coerceIn(MIN_LIGHT, MAX_LIGHT)
        rgbOf(hsl)
    }
}

/** Two colours too alike to be two glows. */
private fun close(a: FloatArray, b: FloatArray): Boolean {
    val hue = kotlin.math.abs(a[0] - b[0]).let { minOf(it, 360f - it) }
    val grey = a[1] < 0.15f || b[1] < 0.15f
    return if (grey) a[1] < 0.15f && b[1] < 0.15f && kotlin.math.abs(a[2] - b[2]) < 0.15f else hue < 20f && kotlin.math.abs(a[2] - b[2]) < 0.2f
}

internal fun hslOf(rgb: Int): FloatArray {
    val r = (rgb shr 16 and 0xFF) / 255f
    val g = (rgb shr 8 and 0xFF) / 255f
    val b = (rgb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    if (max == min) return floatArrayOf(0f, 0f, l)
    val d = max - min
    val s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
    val h = when (max) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f))
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    } * 60f
    return floatArrayOf(h, s, l)
}

internal fun rgbOf(hsl: FloatArray): Int {
    val (h, s, l) = Triple(hsl[0], hsl[1], hsl[2])
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(v: Float) = ((v + m) * 255f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

private const val DESIGN_W = 390f
private const val DESIGN_H = 844f
private const val BLUR = 30f
private const val EDGE_STEPS = 8
private val BASE = Color(0xFF0B0C0F)
private val NONE = List(3) { Color.Transparent }
private val EASE = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
/** Medium lightness, as the design's glows (#2E6AA7, #904588, #2D9DA8…). */
private const val MIN_LIGHT = 0.35f
private const val MAX_LIGHT = 0.6f

private val GLOW_A = Glow(80f, 590f, 380f, 0.6f, floatArrayOf(0f, 60f, -30f), floatArrayOf(0f, -50f, 30f), floatArrayOf(1f, 1.15f, 0.95f))
private val GLOW_B = Glow(320f, 740f, 400f, 0.55f, floatArrayOf(0f, -70f, 40f), floatArrayOf(0f, 40f, -60f), floatArrayOf(1f, 0.9f, 1.1f))
private val GLOW_C = Glow(210f, 860f, 340f, 0.45f, floatArrayOf(0f, 50f, -50f), floatArrayOf(0f, 50f, -20f), floatArrayOf(1.05f, 0.92f, 1.12f))
