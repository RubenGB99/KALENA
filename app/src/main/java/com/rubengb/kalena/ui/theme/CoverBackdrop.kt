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
import androidx.compose.ui.graphics.toArgb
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
 * The ambient background of the cover over the whole player (Sonando, Móvil; Jorge's note of
 * 13-oct, evening, after Samsung Music): the same cover, enlarged, blurred and darkened, behind
 * the title and the controls, so they sit on the cover's own colours. [ambient] is a tiny copy of
 * the whole cover ([AMBIENT_WIDTH] pixels wide, box-blurred): drawn big with smooth scaling it is
 * soft patches of colour, cheap and the same on every Android. [dim]: how much black goes over it
 * so the controls read. [aspect]: the cover's height over its width. [edge]: the colour of the
 * cover's own bottom edge, flat and as vivid as it is (only darkened if white text would not read
 * on it): what Apple Music shows under a vertical cover (Rubén's recordings of 14-oct).
 */
class CoverBackdrop(val ambient: ImageBitmap, val dim: Float, val aspect: Float, val edge: Color)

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

/** The ambient background of [bitmap] (run off the main thread). */
private fun backdropOf(bitmap: Bitmap): CoverBackdrop {
    val w = BLUR_WIDTH
    val h = (BLUR_WIDTH * bitmap.height.toFloat() / bitmap.width).toInt().coerceAtLeast(1)
    val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
    val pixels = IntArray(w * h)
    small.getPixels(pixels, 0, w, 0, 0, w, h)
    if (small !== bitmap) small.recycle()
    repeat(BLUR_PASSES) { boxBlur(pixels, w, h, BLUR_RADIUS) }
    val blurred = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    val ambientH = (AMBIENT_WIDTH * h.toFloat() / w).toInt().coerceAtLeast(1)
    val ambient = Bitmap.createScaledBitmap(blurred, AMBIENT_WIDTH, ambientH, true)
    blurred.recycle()
    val ambientPixels = IntArray(AMBIENT_WIDTH * ambientH)
    ambient.getPixels(ambientPixels, 0, AMBIENT_WIDTH, 0, 0, AMBIENT_WIDTH, ambientH)
    val band = (bitmap.height * EDGE_BAND).toInt().coerceAtLeast(1)
    val edgePixels = IntArray(bitmap.width * band)
    bitmap.getPixels(edgePixels, 0, bitmap.width, 0, bitmap.height - band, bitmap.width, band)
    return CoverBackdrop(
        ambient.asImageBitmap(),
        ambientDim(ambientPixels, AMBIENT_WIDTH, ambientH),
        bitmap.height.toFloat() / bitmap.width,
        Color(edgeColor(edgePixels)),
    )
}

/**
 * The average colour of [pixels] (the cover's bottom edge), kept as vivid as it is and only
 * darkened, a little at a time, until small white text on it gives at least 4.5:1.
 */
internal fun edgeColor(pixels: IntArray): Int {
    if (pixels.isEmpty()) return 0xFF000000.toInt()
    var r = 0L; var g = 0L; var b = 0L
    for (p in pixels) { r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF }
    var c = Color(r / pixels.size / 255f, g / pixels.size / 255f, b / pixels.size / 255f)
    val allowed = 1.05f / MIN_CONTRAST - 0.05f
    var guard = 0
    while (c.luminance() > allowed && guard < 40) {
        c = Color(c.red * 0.94f, c.green * 0.94f, c.blue * 0.94f)
        guard++
    }
    return c.toArgb()
}

/**
 * How much black to lay over the ambient background ([pixels], [w] × [h]) so that, behind the
 * title and the controls (its lower part, where the screen fills with it), even its lightest
 * patch gives small white text at least 4.5:1. Never less than [MIN_DIM]: it is always darkened.
 */
internal fun ambientDim(pixels: IntArray, w: Int, h: Int): Float {
    var lightest = 0f
    for (y in (h * CONTROLS_FROM).toInt() until h) for (x in 0 until w) {
        val p = pixels[y * w + x]
        val c = Color(((p shr 16) and 0xFF) / 255f, ((p shr 8) and 0xFF) / 255f, (p and 0xFF) / 255f)
        lightest = maxOf(lightest, c.luminance())
    }
    // White on the darkened colour: 1.05 / (L × (1 − dim) + 0.05) ≥ 4.5, taking the black as
    // lowering the luminance in proportion (it lowers it more than that: on the safe side).
    val allowed = 1.05f / MIN_CONTRAST - 0.05f
    val needed = if (lightest <= allowed) 0f else 1f - allowed / lightest
    return needed.coerceIn(MIN_DIM, MAX_DIM)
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

/** The cover's bottom edge, for [CoverBackdrop.edge]: this share of its height. */
private const val EDGE_BAND = 0.08f
/** The copy that is blurred: this many pixels wide. */
private const val BLUR_WIDTH = 48
private const val BLUR_RADIUS = 4
private const val BLUR_PASSES = 3
/** The ambient background is the blurred cover made this many pixels wide. */
private const val AMBIENT_WIDTH = 10
/** The size the still cover is loaded at for this (only its colours and big shapes matter). */
private const val SOURCE_PX = 160
/** How often a moving cover's backdrop is worked out again. */
const val FRAME_EVERY_MS = 450L
/** Behind the title and the controls: the ambient background below this share of its height. */
private const val CONTROLS_FROM = 0.5f
private const val MIN_CONTRAST = 4.5f
/** Always somewhat darkened, never black. */
private const val MIN_DIM = 0.3f
private const val MAX_DIM = 0.85f
