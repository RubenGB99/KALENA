package com.rubengb.kalena.ui.theme

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * What goes behind and under the cover over the whole player (Sonando, Móvil; Jorge's note and
 * spec of 13-oct, as Apple Music): the cover blurred, from a tiny copy ([BLUR_WIDTH] pixels wide,
 * box-blurred, drawn back big with smooth scaling: cheap, the same on every Android, no stripes),
 * the solid colour the screen ends in, taken from the cover's own bottom quarter, and whether that
 * bottom is light (a soft shade then goes behind the title). [aspect] is the cover's height over
 * its width. [dim]: how much black goes over the ambient background (the blurred cover filling
 * the whole screen behind the controls, Jorge's note of 13-oct, evening) so the controls read on
 * it as well as on [color].
 */
class CoverBackdrop(
    val blurred: ImageBitmap,
    val color: Color,
    val light: Boolean,
    val aspect: Float,
    val dim: Float,
    /** The ambient background: the lower part of the cover, so small it spreads into soft patches. */
    val ambient: ImageBitmap,
)

/**
 * The [CoverBackdrop] of [ref]'s cover, worked out off the main thread on small pictures. Once a
 * moving cover ([animatedUrl]) plays (its drawable is [startedWith]), it is worked out again from
 * a small frame every [FRAME_EVERY_MS], so the blur and the colour follow the animation; with
 * [stillOnly] («Reducir movimiento») only once. Null until known.
 */
@Composable
fun rememberCoverBackdrop(ref: ArtworkRef?, animatedUrl: String?, startedWith: Any?, stillOnly: Boolean): State<CoverBackdrop?> {
    val context = LocalContext.current
    val key = ref?.let { "${it.itemId}:${it.tag}:${it.type}" }
    val state = remember(key) { mutableStateOf(key?.let { backdrops.get(it) }) }
    LaunchedEffect(key) {
        if (ref == null || key == null || backdrops.get(key) != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(JellyfinUrls.image(ref.itemId, ref.tag, SOURCE_PX, ref.type))
            .size(SOURCE_PX)
            .allowHardware(false)
            // A still picture even when the cover is an animated file.
            .decoderFactory(coil.decode.BitmapFactoryDecoder.Factory())
            .build()
        val bitmap = ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val made = withContext(Dispatchers.Default) { backdropOf(bitmap) }
        backdrops.put(key, made)
        state.value = made
    }
    LaunchedEffect(key, animatedUrl, startedWith, stillOnly) {
        if (animatedUrl == null || startedWith == null || stillOnly) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(animatedUrl).size(SOURCE_PX).allowHardware(false).build()
        val d = (context.imageLoader.execute(request) as? SuccessResult)?.drawable ?: return@LaunchedEffect
        val moving = d as? android.graphics.drawable.Animatable ?: return@LaunchedEffect
        val w = d.intrinsicWidth.takeIf { it > 0 } ?: return@LaunchedEffect
        val h = d.intrinsicHeight.takeIf { it > 0 } ?: return@LaunchedEffect
        // Its own small copy of the animation: the cover on screen is never touched.
        val frameW = BLUR_WIDTH * 2
        val frameH = (frameW * h.toFloat() / w).toInt().coerceAtLeast(1)
        val frame = Bitmap.createBitmap(frameW, frameH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(frame)
        d.setBounds(0, 0, frameW, frameH)
        moving.start()
        try {
            while (true) {
                delay(FRAME_EVERY_MS)
                frame.eraseColor(0)
                if (runCatching { d.draw(canvas) }.isFailure) return@LaunchedEffect
                val copy = frame.copy(Bitmap.Config.ARGB_8888, false)
                state.value = withContext(Dispatchers.Default) { backdropOf(copy) }
            }
        } finally {
            moving.stop()
            frame.recycle()
        }
    }
    return state
}

private val backdrops = android.util.LruCache<String, CoverBackdrop>(40)

/** The blur, the colour and the light bottom of [bitmap] (run off the main thread). */
private fun backdropOf(bitmap: Bitmap): CoverBackdrop {
    val w = BLUR_WIDTH
    val h = (BLUR_WIDTH * bitmap.height.toFloat() / bitmap.width).toInt().coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
    val pixels = IntArray(w * h)
    small.getPixels(pixels, 0, w, 0, 0, w, h)
    val bottom = pixels.copyOfRange(w * (h * 3 / 4), pixels.size)
    val raw = dominantMix(bottom, BOTTOM_SHARE) ?: Color.Black
    repeat(BLUR_PASSES) { boxBlur(pixels, w, h, BLUR_RADIUS) }
    val out = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    if (small !== bitmap) small.recycle()
    val solid = solidColour(raw)
    // The ambient background: the lower part of the blurred copy (its colours are the ones that
    // go on under the controls), down to [AMBIENT_WIDTH] pixels: drawn big it is soft patches of
    // colour with nothing recognisable (Jorge: the bottom of Apple's is almost even).
    val lowerTop = (h * AMBIENT_FROM).toInt().coerceIn(0, h - 1)
    val lower = Bitmap.createBitmap(out, 0, lowerTop, w, h - lowerTop)
    val ambientH = (AMBIENT_WIDTH * lower.height.toFloat() / w).toInt().coerceAtLeast(1)
    val ambient = Bitmap.createScaledBitmap(lower, AMBIENT_WIDTH, ambientH, true)
    val ambientPixels = IntArray(AMBIENT_WIDTH * ambientH)
    ambient.getPixels(ambientPixels, 0, AMBIENT_WIDTH, 0, 0, AMBIENT_WIDTH, ambientH)
    return CoverBackdrop(
        out.asImageBitmap(), solid, raw.luminance() > LIGHT_BOTTOM, bitmap.height.toFloat() / bitmap.width,
        ambientDim(ambientPixels, AMBIENT_WIDTH, ambientH, solid), ambient.asImageBitmap(),
    )
}

/**
 * How much black to lay over the ambient background (the blurred [pixels], mixed with [solid] as
 * the player draws it, [AMBIENT_ALPHA]) so its lower part, behind the controls, is no lighter
 * than [solid], which already lets small white text read.
 */
internal fun ambientDim(pixels: IntArray, w: Int, h: Int, solid: Color): Float {
    var r = 0f
    var g = 0f
    var b = 0f
    var n = 0
    for (y in (h * 4 / 10) until h) for (x in 0 until w) {
        val p = pixels[y * w + x]
        r += ((p shr 16) and 0xFF) / 255f
        g += ((p shr 8) and 0xFF) / 255f
        b += (p and 0xFF) / 255f
        n++
    }
    if (n == 0) return MIN_DIM
    val a = AMBIENT_ALPHA
    val mixed = Color(r / n * a + solid.red * (1 - a), g / n * a + solid.green * (1 - a), b / n * a + solid.blue * (1 - a))
    return (1f - (solid.luminance() * AMBIENT_DEPTH + 0.02f) / (mixed.luminance() + 0.02f)).coerceIn(MIN_DIM, MAX_DIM)
}

/** The ambient background is the blurred cover at this much over the solid colour. */
const val AMBIENT_ALPHA = 0.5f
/** The ambient background comes from the cover below this share of its height. */
private const val AMBIENT_FROM = 0.4f
/** …made this many pixels wide. */
private const val AMBIENT_WIDTH = 6
/** Under the controls the ambient background ends a little deeper than the solid colour. */
private const val AMBIENT_DEPTH = 0.75f
private const val MIN_DIM = 0.15f
private const val MAX_DIM = 0.75f

/**
 * The solid colour under the cover from the colour of its bottom ([raw]): in HSL, saturation ×1.2
 * (0.85 at most), lightness between 0.10 and 0.55, then darkened until small white text on it
 * has at least 4.5:1 contrast (Jorge's spec of 13-oct; Apple Music: a deep maroon under Blinding
 * Lights, navy under Superestrella, bright pink under Azizam, dark teal under Al golpito).
 */
internal fun solidColour(raw: Color): Color {
    val (hue, saturation, lightness) = hslOf(raw)
    var c = Color.hsl(hue, (saturation * 1.2f).coerceAtMost(0.85f), lightness.coerceIn(0.10f, 0.55f))
    var guard = 0
    while (contrastWithWhite(c) < MIN_CONTRAST && guard < 60) {
        c = Color(c.red * 0.95f, c.green * 0.95f, c.blue * 0.95f)
        guard++
    }
    return c
}

/** [c] as hue (0–360), saturation and lightness (0–1). */
internal fun hslOf(c: Color): Triple<Float, Float, Float> {
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    val l = (max + min) / 2f
    val d = max - min
    if (d < 1e-6f) return Triple(0f, 0f, l)
    val s = d / (1f - kotlin.math.abs(2f * l - 1f))
    val h = when (max) {
        c.red -> 60f * (((c.green - c.blue) / d).mod(6f))
        c.green -> 60f * ((c.blue - c.red) / d + 2f)
        else -> 60f * ((c.red - c.green) / d + 4f)
    }
    return Triple(h, s.coerceIn(0f, 1f), l)
}

/** The contrast of white text on [c] (WCAG). */
internal fun contrastWithWhite(c: Color): Float = 1.05f / (c.luminance() + 0.05f)

/**
 * The colour the eye takes from [pixels] (ARGB; the hidden ones left out): the average of only
 * the colours that cover at least [share] of them (and always the biggest), so a thin stripe of
 * another colour does not muddy it (El Baifo's bottom: its blue sea, not a grey mixed with its
 * red reed and yellow sand). Null if none shows.
 */
internal fun dominantMix(pixels: IntArray, share: Float = 0.25f): Color? {
    // Colours grouped coarsely (4 steps per channel, 64 groups), counted.
    val count = IntArray(64)
    val r = LongArray(64)
    val g = LongArray(64)
    val b = LongArray(64)
    var all = 0
    for (p in pixels) {
        if ((p ushr 24) < 200) continue
        val pr = (p shr 16) and 0xFF
        val pg = (p shr 8) and 0xFF
        val pb = p and 0xFF
        val k = (pr shr 6) * 16 + (pg shr 6) * 4 + (pb shr 6)
        count[k]++
        r[k] += pr.toLong()
        g[k] += pg.toLong()
        b[k] += pb.toLong()
        all++
    }
    if (all == 0) return null
    val top = count.max()
    var sr = 0L
    var sg = 0L
    var sb = 0L
    var n = 0L
    for (k in 0 until 64) {
        if (count[k] == 0 || (count[k] != top && count[k] < all * share)) continue
        sr += r[k]
        sg += g[k]
        sb += b[k]
        n += count[k]
    }
    return Color((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
}

/** One pass of a box blur of [radius] over [pixels] ([w] × [h], ARGB), across then down; edges clamped. */
internal fun boxBlur(pixels: IntArray, w: Int, h: Int, radius: Int) {
    if (radius <= 0) return
    val tmp = IntArray(pixels.size)
    val span = radius * 2 + 1
    for (y in 0 until h) for (x in 0 until w) {
        var a = 0; var r = 0; var g = 0; var b = 0
        for (k in -radius..radius) {
            val p = pixels[y * w + (x + k).coerceIn(0, w - 1)]
            a += p ushr 24; r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
        }
        tmp[y * w + x] = ((a / span) shl 24) or ((r / span) shl 16) or ((g / span) shl 8) or (b / span)
    }
    for (y in 0 until h) for (x in 0 until w) {
        var a = 0; var r = 0; var g = 0; var b = 0
        for (k in -radius..radius) {
            val p = tmp[(y + k).coerceIn(0, h - 1) * w + x]
            a += p ushr 24; r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF
        }
        pixels[y * w + x] = ((a / span) shl 24) or ((r / span) shl 16) or ((g / span) shl 8) or (b / span)
    }
}

/** The tiny copy that is blurred: this many pixels wide. */
private const val BLUR_WIDTH = 48
private const val BLUR_RADIUS = 4
private const val BLUR_PASSES = 3
/** The size the still cover is loaded at for this (only its colours and big shapes matter). */
private const val SOURCE_PX = 160
/** How often a moving cover's backdrop is worked out again. */
const val FRAME_EVERY_MS = 450L
/** In the bottom quarter, a colour counts if it covers at least this share of it. */
private const val BOTTOM_SHARE = 0.2f
/** A bottom this light (luminance) or more gets a soft shade behind the title. */
private const val LIGHT_BOTTOM = 0.45f
private const val MIN_CONTRAST = 4.5f
