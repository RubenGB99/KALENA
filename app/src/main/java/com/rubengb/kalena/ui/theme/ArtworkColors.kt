package com.rubengb.kalena.ui.theme

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Colours derived from a cover, used for backgrounds and accents behind that cover. */
@Immutable
data class ArtworkColors(
    val dominant: Color,
    val vibrant: Color,
    val dark: Color,
) {
    companion object {
        val Default = ArtworkColors(Color(0xFF2A1B3D), Color(0xFFFF4F7B), Color(0xFF0B0B10))
    }
}

private val paletteCache = LruCache<String, ArtworkColors>(120)

/**
 * Extracts colours from a small (96 px) version of the artwork off the main thread. Results are
 * cached, and the returned colours animate smoothly when the artwork changes.
 */
@Composable
fun rememberArtworkColors(
    ref: ArtworkRef?,
    /** A cover kept on the device (e.g. a playlist's own picture) takes precedence over [ref]. */
    localPath: String? = null,
    /** Colours shown until the cover's are known (and when there is no cover). */
    fallback: ArtworkColors = ArtworkColors.Default,
): ArtworkColors {
    val local = localPath?.substringBefore('?')
    val key = local?.let { "file:$localPath" } ?: ref?.let { "${it.itemId}:${it.tag}:${it.type}" }
    val data: Any? = local?.let { java.io.File(it) } ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, 96, it.type) }
    return rememberColors(key, data, fallback)
}

/** Colours of a picture bundled with Kalena (e.g. a mood illustration). */
@Composable
fun rememberImageColors(
    @androidx.annotation.DrawableRes image: Int,
    fallback: ArtworkColors = ArtworkColors.Default,
): ArtworkColors = rememberColors("res:$image", image, fallback)

/** Colours of a picture from the Internet (e.g. the cover of a song identified with the microphone). */
@Composable
fun rememberUrlColors(url: String?, fallback: ArtworkColors = ArtworkColors.Default): ArtworkColors =
    rememberColors(url?.let { "url:$it" }, url, fallback)

@Composable
private fun rememberColors(key: String?, data: Any?, fallback: ArtworkColors): ArtworkColors {
    val context = LocalContext.current
    var target by remember(key) { mutableStateOf(key?.let { paletteCache.get(it) } ?: fallback) }
    LaunchedEffect(key) {
        if (key == null || data == null || paletteCache.get(key) != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(data)
            .size(96)
            .allowHardware(false)
            .build()
        val result = context.imageLoader.execute(request)
        val bitmap = ((result as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val colors = withContext(Dispatchers.Default) { extract(bitmap) }
        paletteCache.put(key, colors)
        target = colors
    }
    val dominant by animateColorAsState(target.dominant, tween(600), label = "dominant")
    val vibrant by animateColorAsState(target.vibrant, tween(600), label = "vibrant")
    val dark by animateColorAsState(target.dark, tween(600), label = "dark")
    return ArtworkColors(dominant, vibrant, dark)
}

private fun extract(bitmap: Bitmap): ArtworkColors {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val fallback = ArtworkColors.Default
    val dominant = palette.dominantSwatch?.rgb?.let { Color(it) } ?: fallback.dominant
    val vibrant = (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.mutedSwatch)?.rgb?.let { Color(it) }
        ?: dominant
    val darkBase = (palette.darkVibrantSwatch ?: palette.darkMutedSwatch)?.rgb?.let { Color(it) } ?: dominant
    // Keep the background dark enough for white text (WCAG contrast).
    val dark = darken(darkBase, targetLuminance = 0.06f)
    return ArtworkColors(dominant = darken(dominant, 0.18f), vibrant = ensureVisible(vibrant), dark = dark)
}

private fun darken(color: Color, targetLuminance: Float): Color {
    var c = color
    var guard = 0
    while (c.luminance() > targetLuminance && guard < 20) {
        c = Color(c.red * 0.85f, c.green * 0.85f, c.blue * 0.85f, 1f)
        guard++
    }
    return c
}

private fun ensureVisible(color: Color): Color =
    if (color.luminance() < 0.08f) Color(
        (color.red + 0.35f).coerceAtMost(1f),
        (color.green + 0.35f).coerceAtMost(1f),
        (color.blue + 0.35f).coerceAtMost(1f),
    ) else color

/** Colours that start (and stay, without a cover) white: for Kalena's logo on covers. */
val LogoFallbackColors = ArtworkColors(Color.White, Color.White, Color.White)

/**
 * The logo's colour on a cover: the cover's most vivid colour, made bright and saturated enough
 * to read on the dark shade behind the logo. White stays white.
 */
fun logoTintOf(vibrant: Color): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(android.graphics.Color.argb(255, (vibrant.red * 255).toInt(), (vibrant.green * 255).toInt(), (vibrant.blue * 255).toInt()), hsl)
    if (hsl[1] < 0.12f) return vibrant
    hsl[1] = hsl[1].coerceIn(0.7f, 1f)
    hsl[2] = 0.68f
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

private val edgeCache = LruCache<String, Color>(120)

/**
 * The colour of the lower edge of a cover (its bottom rows, where it is cropped to fill the
 * player): the full-screen animated cover melts into it and it fills the player below, as in
 * Apple Music (Rubén's recordings of 13-oct: blue under a blue floor, near black under dark
 * grass, teal under the sea, pink under pink). Null until known.
 */
@Composable
fun rememberBottomEdgeColor(ref: ArtworkRef?, centreShare: Float = 1f): Color? {
    val context = LocalContext.current
    val key = ref?.let { "${it.itemId}:${it.tag}:${it.type}:$centreShare" }
    var color by remember(key) { mutableStateOf(key?.let { edgeCache.get(it) }) }
    LaunchedEffect(key) {
        if (ref == null || key == null || edgeCache.get(key) != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context)
            .data(JellyfinUrls.image(ref.itemId, ref.tag, 160, ref.type))
            .size(160)
            .allowHardware(false)
            .build()
        val bitmap = ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        val raw = withContext(Dispatchers.Default) { rawBottomEdge(bitmap, centreShare) }
        val edge = readableUnderWhite(raw)
        lightEdges[key] = raw.luminance() > LIGHT_EDGE
        edgeCache.put(key, edge)
        color = edge
    }
    return color
}

/** Covers whose lower edge is light (by [rememberBottomEdgeColor]'s key). */
private val lightEdges = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

/**
 * Whether the lower edge of [ref]'s cover is light (white, pale yellow…), as found by
 * [rememberBottomEdgeColor] with the same [centreShare]: white text over it needs a soft shade.
 */
fun isLightBottomEdge(ref: ArtworkRef?, centreShare: Float = 1f): Boolean =
    ref?.let { lightEdges["${it.itemId}:${it.tag}:${it.type}:$centreShare"] } == true

/** A lower edge this light (luminance) or more counts as light for [isLightBottomEdge]. */
private const val LIGHT_EDGE = 0.4f

/**
 * The colour of the bottom [EDGE_ROWS] share of [bitmap] ([dominantMix]), over its centre
 * [centreShare] of the width (the part that shows), as it is (not yet darkened for the text).
 */
private fun rawBottomEdge(bitmap: Bitmap, centreShare: Float): Color {
    val w = bitmap.width
    val h = bitmap.height
    val x0 = ((1f - centreShare.coerceIn(0.1f, 1f)) / 2f * w).toInt().coerceIn(0, w - 1)
    val x1 = (w - x0).coerceAtLeast(x0 + 1)
    val y0 = (h * (1f - EDGE_ROWS)).toInt().coerceIn(0, h - 1)
    val pixels = IntArray((x1 - x0) * (h - y0))
    bitmap.getPixels(pixels, 0, x1 - x0, x0, y0, x1 - x0, h - y0)
    return dominantMix(pixels) ?: Color.Black
}

/**
 * The colour the eye takes from [pixels] (ARGB; the hidden ones left out): the average of only
 * the colours that cover a good part of them, so a thin stripe of another colour does not muddy
 * it (El Baifo's lower edge: blue sea and green reeds give Apple Music's deep teal; with its red
 * reed averaged in too it turned a dull grey-purple, Rubén 13-oct). Null if none shows.
 */
internal fun dominantMix(pixels: IntArray): Color? {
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
        // The biggest group always counts; the others only if they cover enough.
        if (count[k] == 0 || (count[k] != top && count[k] < all * DOMINANT_SHARE)) continue
        sr += r[k]
        sg += g[k]
        sb += b[k]
        n += count[k]
    }
    return Color((sr / n).toInt(), (sg / n).toInt(), (sb / n).toInt())
}

/** A colour group counts in [dominantMix] if it covers at least this share of the pixels. */
private const val DOMINANT_SHARE = 0.25f

/** [color], darkened just enough for white text to read on it (a very light edge, e.g. white). */
internal fun readableUnderWhite(color: Color): Color {
    var c = color
    var step = 0
    while (c.luminance() > MAX_EDGE_LUMINANCE && step < 20) {
        c = androidx.compose.ui.graphics.lerp(c, Color.Black, 0.08f)
        step++
    }
    return c
}

/** The bottom 6 % of the cover gives the edge colour. */
private const val EDGE_ROWS = 0.06f

/** White text needs about 3:1 against the background: luminance at most ~0.3. */
private const val MAX_EDGE_LUMINANCE = 0.3f

/**
 * The colour of the lower edge of the moving cover at [url] as it plays, read again on every frame
 * the screen draws: under a moving cover the colour moves together with it, never behind (Apple
 * Music's recordings: the blue under «Superestrella» darkens and comes back with the light of the
 * video). It reads its own small copy of the animation, started when the one on screen starts
 * ([startedWith] changes then), so the cover on screen is never touched (drawing it here too could
 * make it skip frames). Only the centre [centreShare] of the width counts (the part that shows).
 * Null until read.
 */
@Composable
fun rememberLiveBottomEdgeColor(url: String?, startedWith: Any?, centreShare: Float = 1f): androidx.compose.runtime.State<Color?> {
    val context = LocalContext.current
    // A state read only where it is drawn: changing every frame, it never recomposes the screen.
    val state = remember(url) { mutableStateOf<Color?>(null) }
    var color by state
    LaunchedEffect(url, startedWith, centreShare) {
        if (url == null || startedWith == null) return@LaunchedEffect
        // A small copy: cheap to decode frame by frame (only its colours matter).
        val request = ImageRequest.Builder(context).data(url).size(LIVE_COPY_PX).allowHardware(false).build()
        val d = (context.imageLoader.execute(request) as? SuccessResult)?.drawable ?: return@LaunchedEffect
        val moving = d as? android.graphics.drawable.Animatable ?: return@LaunchedEffect
        val w = d.intrinsicWidth.takeIf { it > 0 } ?: return@LaunchedEffect
        val h = d.intrinsicHeight.takeIf { it > 0 } ?: return@LaunchedEffect
        d.setBounds(0, 0, w, h)
        val sample = Bitmap.createBitmap(EDGE_SAMPLE_W, EDGE_SAMPLE_H, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(sample)
        val pixels = IntArray(EDGE_SAMPLE_W * EDGE_SAMPLE_H)
        moving.start()
        try {
            while (true) {
                sample.eraseColor(0)
                val share = centreShare.coerceIn(0.1f, 1f)
                canvas.save()
                // The bottom strip of the picture (its centre part) drawn into a tiny bitmap.
                canvas.scale(EDGE_SAMPLE_W / (w * share), EDGE_SAMPLE_H / (h * EDGE_ROWS))
                canvas.translate(-(w * (1f - share) / 2f), -(h * (1f - EDGE_ROWS)))
                // A picture that cannot be drawn here keeps the still colour (never a crash).
                val drawn = runCatching { d.draw(canvas) }.isSuccess
                canvas.restore()
                if (!drawn) return@LaunchedEffect
                sample.getPixels(pixels, 0, EDGE_SAMPLE_W, 0, 0, EDGE_SAMPLE_W, EDGE_SAMPLE_H)
                dominantMix(pixels)?.let { color = readableUnderWhite(it) }
                // A few times a second (Jorge's note of 13-oct: every frame warmed the phone); the
                // player fades from one to the next.
                kotlinx.coroutines.delay(LIVE_EVERY_MS)
            }
        } finally {
            moving.stop()
            sample.recycle()
        }
    }
    return state
}

/** How often the colour of a moving cover is read again. */
const val LIVE_EVERY_MS = 250L

/** The size of the copy of a moving cover read for its colour. */
private const val LIVE_COPY_PX = 64

private const val EDGE_SAMPLE_W = 24
private const val EDGE_SAMPLE_H = 4


