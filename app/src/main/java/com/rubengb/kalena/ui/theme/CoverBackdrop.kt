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
 * [strip]: what goes right under a vertical cover, as Apple Music (Rubén's recordings of 14-oct):
 * each part of the cover's bottom edge, very blurred, continuing down and blending into [edge]
 * ([STRIP_COLUMNS] × [STRIP_ROWS] pixels, drawn stretched with smooth scaling).
 */
class CoverBackdrop(val ambient: ImageBitmap, val dim: Float, val aspect: Float, val edge: Color, val strip: ImageBitmap)

/**
 * The [CoverBackdrop] of [ref]'s cover, worked out off the main thread on small pictures. Once a
 * moving cover ([animatedUrl]) plays (its drawable is [startedWith]), it is worked out again from
 * a small frame every [everyMs], so the blur and the colour follow the animation; with
 * [stillOnly] («Reducir movimiento») only once. Null until known.
 */
@Composable
fun rememberCoverBackdrop(
    ref: ArtworkRef?,
    animatedUrl: String?,
    startedWith: Any?,
    stillOnly: Boolean,
    /** How often a moving cover is worked out again (a vertical one follows its frames closely). */
    everyMs: Long = FRAME_EVERY_MS,
): State<CoverBackdrop?> {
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
                delay(everyMs)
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
    val all = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(all, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val background = backgroundColor(all, bitmap.width, bitmap.height)
    val strip = edgeStrip(edgePixels, bitmap.width, band, background)
    return CoverBackdrop(
        ambient.asImageBitmap(),
        ambientDim(ambientPixels, AMBIENT_WIDTH, ambientH),
        bitmap.height.toFloat() / bitmap.width,
        Color(background ?: edgeColor(edgePixels)),
        Bitmap.createBitmap(strip, STRIP_COLUMNS, STRIP_ROWS, Bitmap.Config.ARGB_8888).asImageBitmap(),
    )
}

/**
 * The colour of the cover's background ([pixels], [w] × [h]), darkened only if white text would
 * not read on it, or null when it has none of its own. Rubén (16-oct, «30»): under a vertical cover
 * the background goes on, not the face or the hair that reach its bottom edge. The background is
 * what surrounds the picture: the colour most found along its top, left and right sides (the
 * bottom is where the subject usually is), if it is at least [BACKGROUND_SHARE] of them.
 */
internal fun backgroundColor(pixels: IntArray, w: Int, h: Int): Int? {
    if (w <= 0 || h <= 0) return null
    val bandX = (w * FRAME_BAND).toInt().coerceAtLeast(1)
    val bandY = (h * FRAME_BAND).toInt().coerceAtLeast(1)
    val counts = IntArray(4096)
    val sums = Array(4096) { LongArray(3) }
    var total = 0
    for (y in 0 until h) for (x in 0 until w) {
        if (y >= bandY && x >= bandX && x < w - bandX) continue
        val p = pixels[y * w + x]
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        val bin = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
        counts[bin]++
        sums[bin][0] += r.toLong(); sums[bin][1] += g.toLong(); sums[bin][2] += b.toLong()
        total++
    }
    if (total == 0) return null
    // Each colour with the ones right next to it (a blurred background shades a little).
    fun near(bin: Int, block: (Int) -> Unit) {
        val r = bin shr 8; val g = (bin shr 4) and 0xF; val b = bin and 0xF
        for (dr in -1..1) for (dg in -1..1) for (db in -1..1) {
            val nr = r + dr; val ng = g + dg; val nb = b + db
            if (nr in 0..15 && ng in 0..15 && nb in 0..15) block((nr shl 8) or (ng shl 4) or nb)
        }
    }
    var best = -1
    var bestCount = 0
    for (bin in 0 until 4096) {
        if (counts[bin] == 0) continue
        var n = 0
        near(bin) { n += counts[it] }
        if (n > bestCount) { bestCount = n; best = bin }
    }
    if (best < 0 || bestCount < total * BACKGROUND_SHARE) return null
    var r = 0L; var g = 0L; var b = 0L
    near(best) { r += sums[it][0]; g += sums[it][1]; b += sums[it][2] }
    return readableOn(Color(r / bestCount / 255f, g / bestCount / 255f, b / bestCount / 255f)).toArgb()
}

/**
 * What goes under a vertical cover ([pixels]: its bottom edge, [w] × [h]): [STRIP_COLUMNS] parts
 * across, each the average of its part of the edge, blurred into its neighbours, darkened only if
 * white text would not read on it; down its [STRIP_ROWS] rows each part blends, gently, into one
 * colour, which is its last row: the cover's [background] if it has one (and then the parts of
 * the edge that are not background, a face or hair, give way to it), else the edge's ([edgeColor]).
 */
internal fun edgeStrip(pixels: IntArray, w: Int, h: Int, background: Int? = null): IntArray {
    val out = IntArray(STRIP_COLUMNS * STRIP_ROWS)
    if (w <= 0 || h <= 0) return out.also { it.fill(0xFF000000.toInt()) }
    val columns = IntArray(STRIP_COLUMNS) { c ->
        val x0 = c * w / STRIP_COLUMNS
        val x1 = ((c + 1) * w / STRIP_COLUMNS).coerceAtLeast(x0 + 1)
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (y in 0 until h) for (x in x0 until x1.coerceAtMost(w)) {
            val p = pixels[y * w + x]
            r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
        }
        (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }
    repeat(STRIP_BLUR_PASSES) { boxBlur(columns, STRIP_COLUMNS, 1, 1) }
    val flat = Color(background ?: edgeColor(pixels))
    val readable = IntArray(STRIP_COLUMNS) {
        val own = readableOn(Color(columns[it]))
        if (background == null) return@IntArray own.toArgb()
        // How unlike the background this part is: the more, the more it gives way to it.
        val gap = maxOf(kotlin.math.abs(own.red - flat.red), kotlin.math.abs(own.green - flat.green), kotlin.math.abs(own.blue - flat.blue))
        val t = ((gap - NOT_BACKGROUND_FROM) / (NOT_BACKGROUND_FULL - NOT_BACKGROUND_FROM)).coerceIn(0f, 1f)
        androidx.compose.ui.graphics.lerp(own, flat, t * t * (3f - 2f * t)).toArgb()
    }
    for (row in 0 until STRIP_ROWS) {
        val t = row.toFloat() / (STRIP_ROWS - 1)
        val k = t * t * (3f - 2f * t)
        for (c in 0 until STRIP_COLUMNS) {
            out[row * STRIP_COLUMNS + c] = androidx.compose.ui.graphics.lerp(Color(readable[c]), flat, k).toArgb()
        }
    }
    return out
}

/** [color] darkened, a little at a time, only until small white text on it gives 4.5:1. */
private fun readableOn(color: Color): Color {
    var c = color
    val allowed = 1.05f / MIN_CONTRAST - 0.05f
    var guard = 0
    while (c.luminance() > allowed && guard < 40) {
        c = Color(c.red * 0.94f, c.green * 0.94f, c.blue * 0.94f)
        guard++
    }
    return c
}

/**
 * The average colour of [pixels] (the cover's bottom edge), kept as vivid as it is and only
 * darkened, a little at a time, until small white text on it gives at least 4.5:1.
 */
internal fun edgeColor(pixels: IntArray): Int {
    if (pixels.isEmpty()) return 0xFF000000.toInt()
    var r = 0L; var g = 0L; var b = 0L
    for (p in pixels) { r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF }
    return readableOn(Color(r / pixels.size / 255f, g / pixels.size / 255f, b / pixels.size / 255f)).toArgb()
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

/** The cover's sides where its background is looked for ([backgroundColor]): this share of its width / height. */
private const val FRAME_BAND = 0.1f
/** The background's colour must be at least this share of those sides. */
private const val BACKGROUND_SHARE = 0.3f
/** Under a vertical cover, a part of its edge this unlike the background starts giving way to it, fully from this. */
private const val NOT_BACKGROUND_FROM = 0.1f
private const val NOT_BACKGROUND_FULL = 0.3f
/** The cover's bottom edge, for [CoverBackdrop.edge]: this share of its height. */
private const val EDGE_BAND = 0.08f
/** Under a vertical cover: its bottom edge in this many parts across, blending down over these rows. */
internal const val STRIP_COLUMNS = 12
internal const val STRIP_ROWS = 16
private const val STRIP_BLUR_PASSES = 2
/** A vertical moving cover is followed this closely (Apple's follows each flash of light). */
const val TALL_FRAME_EVERY_MS = 100L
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
