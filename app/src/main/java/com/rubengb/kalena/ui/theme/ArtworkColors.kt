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
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.allowHardware
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Colours derived from a cover, used for backgrounds and accents behind that cover. [tone] is the
 * picture's own colour for a page behind it (album and artist pages): the one that best stands
 * for the picture, plentiful and with colour, not a grey that happens to cover more of it.
 */
@Immutable
data class ArtworkColors(
    val dominant: Color,
    val vibrant: Color,
    val dark: Color,
    val tone: Color = dominant,
    /** «Galaxia»: the three glows of the background, from the picture (see [glowColours]). */
    val glows: List<Color> = GalaxyNeutral,
    /** Galaxy's progress bar (Jorge's note of 20-oct, G2): its colour first, then three tones for the waves (see [barTones]). */
    val bars: List<Color> = barTones(emptyList(), vibrant.toArgbInt()).map { Color(it) },
    /**
     * Inmersivo's controls (Rubén's reform, 26-oct): the cover's most characteristic colour (the
     * most vivid and plentiful, made bright; soft white when it has none: [bars]' first), passing
     * to a new cover's in ≈ 600 ms.
     */
    val signature: Color = bars.first(),
    /** Galaxy's aurora (Jorge, 30-dic): the picture's two most vivid colours, none if it has no colour (see [auroraVivid]). */
    val vivid: List<Color> = emptyList(),
    /** How light the picture is overall, 0 (black) to 1 (white): Galaxy's aurora darkens its veil over light covers (3.22.0). */
    val brightness: Float = 0.4f,
) {
    companion object {
        val Default = ArtworkColors(Color(0xFF2A1B3D), Color(0xFFFF4F7B), Color(0xFF0B0B10))
    }
}

// 3000 (16-nov): Biblioteca's cards take their cover's colour now, and a big library has hundreds;
// with 300, going back up (or back from an album) read them again and faded each card in anew.
// Each entry is a few colours: some hundred kB in all.
private val paletteCache = LruCache<String, ArtworkColors>(3000)

/** A cover's colours if they were read already (no work, no waiting): for a place-holder of its colour. */
fun cachedArtworkColors(ref: ArtworkRef?, localPath: String? = null): ArtworkColors? =
    (localPath?.let { "file:$it" } ?: ref?.let { "${it.itemId}:${it.tag}:${it.type}" })?.let { paletteCache.get(it) }

/**
 * A cover's colours once they are known, null until then: no fallback colours to fade from (the
 * new Material keeps what it showed, or the page's own colour, until the cover's are read; the
 * review of 16-nov: fading from Kalena's default pink flashed it on every card).
 */
@Composable
fun rememberKnownArtworkColors(ref: ArtworkRef?, localPath: String? = null): ArtworkColors? {
    val context = LocalContext.current
    val local = localPath?.substringBefore('?')
    val key = local?.let { "file:$localPath" } ?: ref?.let { "${it.itemId}:${it.tag}:${it.type}" }
    val data: Any? = local?.let { java.io.File(it) }
        ?: ref?.let { com.rubengb.kalena.data.radio.Radio.bundledLogoUri(it) ?: JellyfinUrls.image(it.itemId, it.tag, 96, it.type) }
    var known by remember(key) { mutableStateOf(key?.let { paletteCache.get(it) }) }
    LaunchedEffect(key) {
        if (key == null || data == null || known != null) return@LaunchedEffect
        val colors = loadColors(context, context.imageLoader, data) ?: return@LaunchedEffect
        paletteCache.put(key, colors)
        known = colors
    }
    return known
}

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
    // A station's logo that travels with Kalena is read from the APK, as Artwork does (#158).
    val data: Any? = local?.let { java.io.File(it) }
        ?: ref?.let { com.rubengb.kalena.data.radio.Radio.bundledLogoUri(it) ?: JellyfinUrls.image(it.itemId, it.tag, 96, it.type) }
    return rememberColors(key, data, fallback)
}

/** A picture from the Internet's colours once they are known, null until then (Galaxy's Identificar, 3.6.25). */
@Composable
fun rememberKnownUrlColors(url: String?): ArtworkColors? {
    val context = LocalContext.current
    val key = url?.let { "url:$it" }
    var known by remember(key) { mutableStateOf(key?.let { paletteCache.get(it) }) }
    LaunchedEffect(key) {
        val u = url ?: return@LaunchedEffect
        if (key == null || known != null) return@LaunchedEffect
        val colors = loadColors(context, context.imageLoader, u) ?: return@LaunchedEffect
        paletteCache.put(key, colors)
        known = colors
    }
    return known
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
        val colors = loadColors(context, context.imageLoader, data) ?: return@LaunchedEffect
        paletteCache.put(key, colors)
        target = colors
    }
    // Material (Rubén, 16-dic): colour changes on Material 3 Expressive's slow effects spring.
    val expressive = Sonora.visual.material && !Sonora.visual.reduceMotion
    fun fade(ms: Int): androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.graphics.Color> =
        if (expressive) com.rubengb.kalena.ui.theme.Expressive.slowEffects() else tween(ms)
    val dominant by animateColorAsState(target.dominant, fade(600), label = "dominant")
    val vibrant by animateColorAsState(target.vibrant, fade(600), label = "vibrant")
    val dark by animateColorAsState(target.dark, fade(600), label = "dark")
    val tone by animateColorAsState(target.tone, fade(600), label = "tone")
    // New song: the glows fade to the new picture's colours.
    val glow0 by animateColorAsState(target.glows[0], fade(GLOW_FADE_MS), label = "glow0")
    val glow1 by animateColorAsState(target.glows[1], fade(GLOW_FADE_MS), label = "glow1")
    val glow2 by animateColorAsState(target.glows[2], fade(GLOW_FADE_MS), label = "glow2")
    val bar0 by animateColorAsState(target.bars[0], fade(GLOW_FADE_MS), label = "bar0")
    val bar1 by animateColorAsState(target.bars[1], fade(GLOW_FADE_MS), label = "bar1")
    val bar2 by animateColorAsState(target.bars[2], fade(GLOW_FADE_MS), label = "bar2")
    val bar3 by animateColorAsState(target.bars[3], fade(GLOW_FADE_MS), label = "bar3")
    val signature by animateColorAsState(target.bars[0], fade(600), label = "signature")
    return ArtworkColors(dominant, vibrant, dark, tone, listOf(glow0, glow1, glow2), listOf(bar0, bar1, bar2, bar3), signature, target.vivid, target.brightness)
}

/**
 * [ref]'s colours read now from the phone's copy of its small picture (none asked of the server),
 * for [rememberKnownArtworkColors] to have them from the first frame: Inicio's pills, read ahead as
 * Kalena opens (ArtworkPrefetch), come in their colour at once instead of fading into it (and ask
 * nothing; HomePillsLoadShots, 16-nov). Whether they are known now.
 */
suspend fun warmArtworkColors(context: android.content.Context, loader: coil3.ImageLoader, ref: ArtworkRef): Boolean {
    val key = "${ref.itemId}:${ref.tag}:${ref.type}"
    if (paletteCache.get(key) != null) return true
    val data = com.rubengb.kalena.data.radio.Radio.bundledLogoUri(ref) ?: JellyfinUrls.image(ref.itemId, ref.tag, 96, ref.type)
    val colors = loadColors(context, loader, data, network = false) ?: return false
    paletteCache.put(key, colors)
    return true
}

/**
 * The colours of [data] (a small copy of it), or null if it cannot be read. An animated cover too
 * (Rubén, 16-oct: its page and Sonando got Kalena's own purple and grey, as the animation came
 * back as a moving picture the colours were never read from): read as a still picture, its first
 * frame; and whatever kind of picture comes back, its pixels are read.
 */
internal suspend fun loadColors(context: android.content.Context, loader: coil3.ImageLoader, data: Any, network: Boolean = true): ArtworkColors? {
    val request = ImageRequest.Builder(context)
        .data(data)
        .apply { if (!network) networkCachePolicy(coil3.request.CachePolicy.DISABLED) }
        .size(96)
        .allowHardware(false)
        .decoderFactory(coil3.decode.BitmapFactoryDecoder.Factory())
        .build()
    val drawable = (loader.execute(request) as? SuccessResult)?.image?.asDrawable(context.resources) ?: return null
    val bitmap = (drawable as? BitmapDrawable)?.bitmap
        ?: runCatching { drawable.toBitmap(96, 96, Bitmap.Config.ARGB_8888) }.getOrNull()
        ?: return null
    return withContext(Dispatchers.Default) { extract(bitmap) }
}

/**
 * A picture's own colour (3.6.90, Rubén, 15-dic: one colour per picture, the same on its card, its
 * page and the app's scheme): [pickTone] of its palette, the colour plentiful and with colour.
 */
fun toneOf(bitmap: Bitmap): Int? {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    return pickTone(palette.swatches.map { it.rgb to it.population }) ?: palette.dominantSwatch?.rgb
}

internal fun extract(bitmap: Bitmap): ArtworkColors {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val fallback = ArtworkColors.Default
    val dominant = palette.dominantSwatch?.rgb?.let { Color(it) } ?: fallback.dominant
    val vibrant = (palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.mutedSwatch)?.rgb?.let { Color(it) }
        ?: dominant
    val darkBase = (palette.darkVibrantSwatch ?: palette.darkMutedSwatch)?.rgb?.let { Color(it) } ?: dominant
    // Keep the background dark enough for white text (WCAG contrast).
    val dark = darken(darkBase, targetLuminance = 0.06f)
    val swatches = palette.swatches.map { it.rgb to it.population }
    val tone = pickTone(swatches)?.let { Color(it) } ?: dominant
    val glows = glowColours(swatches).map { Color(it) }
    val bars = barTones(swatches, vibrant.toArgbInt()).map { Color(it) }
    return ArtworkColors(dominant = darken(dominant, 0.18f), vibrant = ensureVisible(vibrant), dark = dark, tone = tone, glows = glows, bars = bars, vivid = auroraVivid(swatches).map { Color(it) }, brightness = coverBrightness(swatches))
}

/**
 * Galaxy's aurora (Jorge, 30-dic, with Sia's «This Is Acting», all grey wall but for its rainbow tears and
 * red circle): the picture's two most vivid colours ([swatches]: ARGB and pixel count), for two patches of
 * colour over the blurred cover. Only colours with colour (saturation 0.45, value 0.35 at least), grouped by
 * hue in twelve slices of 30°; the two slices with most colour (pixels × saturation) give their mean colour.
 * A picture with no such colour gives none.
 */
internal fun auroraVivid(swatches: List<Pair<Int, Int>>): List<Int> {
    class Slice { var weight = 0f; var r = 0.0; var g = 0.0; var b = 0.0; var n = 0 }
    val slices = Array(12) { Slice() }
    for ((rgb, population) in swatches) {
        val (h, sat, v) = hsvOf(rgb).let { Triple(it[0], it[1], it[2]) }
        if (sat < VIVID_MIN_SATURATION || v < VIVID_MIN_VALUE || population <= 0) continue
        val slice = slices[(h / 30f).toInt().coerceIn(0, 11)]
        slice.weight += population * sat
        slice.r += (rgb shr 16 and 0xFF) * population.toDouble(); slice.g += (rgb shr 8 and 0xFF) * population.toDouble(); slice.b += (rgb and 0xFF) * population.toDouble()
        slice.n += population
    }
    return slices.filter { it.n > 0 }.sortedByDescending { it.weight }.take(2).map {
        (0xFF shl 24) or ((it.r / it.n).toInt() shl 16) or ((it.g / it.n).toInt() shl 8) or (it.b / it.n).toInt()
    }
}

private const val VIVID_MIN_SATURATION = 0.45f
private const val VIVID_MIN_VALUE = 0.35f

/**
 * «Galaxia» (Jorge's note of 14-oct): three colours for the background's glows, from the picture's
 * ([swatches]: ARGB and pixel count): the ones with most presence and colour, each different
 * enough from the others, toned down (never too bright or too saturated, so white text always
 * reads over them). A picture with almost no colour gives a soft neutral instead.
 */
internal fun glowColours(swatches: List<Pair<Int, Int>>): List<Int> {
    fun weight(p: Pair<Int, Int>): Float = hsvOf(p.first).let { p.second * (0.1f + it[1] * it[2]) }
    val colourful = swatches.filter { hsvOf(it.first).let { c -> c[1] * c[2] > GLOW_MIN_CHROMA } }.sortedByDescending(::weight)
    if (colourful.isEmpty()) return GalaxyNeutral.map { it.toArgbInt() }
    val picked = mutableListOf<Int>()
    for ((rgb, _) in colourful) {
        val h = hsvOf(rgb)[0]
        if (picked.none { hueGap(hsvOf(it)[0], h) < GLOW_MIN_HUE_GAP }) picked += rgb
        if (picked.size == 3) break
    }
    // Fewer than three different colours: the first again, a little lighter or darker.
    while (picked.size < 3) picked += withValue(picked[0], if (picked.size == 1) 1.15f else 0.8f)
    return picked.map(::toneDown)
}

/**
 * Galaxy's progress bar (Jorge's note of 20-oct, G2, as One UI's lock screen): four vivid,
 * saturated colours from the picture ([swatches]: ARGB and pixel count). The first, the bar's,
 * is its most vivid and dominant one ([vibrant] if none has colour enough); the
 * other three, the waves', are other colours of the picture that look different enough or, if it
 * has few, neighbouring tones of the first. A picture with no colour at all gives soft whites.
 */
internal fun barTones(swatches: List<Pair<Int, Int>>, vibrant: Int): List<Int> {
    fun chroma(rgb: Int) = hsvOf(rgb).let { it[1] * it[2] }
    val colourful = swatches.filter { chroma(it.first) > BAR_MIN_CHROMA }
    // The most vivid and dominant colour of the picture, as One UI (Jorge, 22-oct, G7: «Bailé con
    // mi ex» magenta, not the blue violet Android's «vibrant» picked): how much of it, by how vivid.
    // Jorge's video of 4-nov (One UI's card beside Kalena's, «Cuando la noche arriba»): One UI took
    // the red of the title, a small part of the cover, where Kalena took the skin's soft orange.
    // How vivid now weighs much more than how much (to the fourth).
    val base = colourful.maxByOrNull { chroma(it.first).let { c -> it.second * c * c * c * c } }?.first
        ?: vibrant.takeIf { chroma(it) > BAR_MIN_CHROMA }
        ?: return listOf(0xFFF2F2F2, 0xFFFFFFFF, 0xFFD8D8D8, 0xFFE6E6E6).map { it.toInt() }
    val picked = mutableListOf(barTone(base))
    for ((rgb, _) in colourful.sortedByDescending { it.second * (0.1f + chroma(it.first)) }) {
        val h = hsvOf(rgb)[0]
        if (picked.none { hueGap(hsvOf(it)[0], h) < BAR_MIN_HUE_GAP }) picked += barTone(rgb)
        if (picked.size == 4) break
    }
    // Few colours: tones next to the bar's, either side and a lighter one.
    val (h, sat, v) = hsvOf(picked[0]).let { Triple(it[0], it[1], it[2]) }
    val near = listOf(rgbOf((h + 24f) % 360f, sat, v), rgbOf((h + 336f) % 360f, sat, v), rgbOf(h, sat * 0.6f, 1f))
    var i = 0
    while (picked.size < 4) picked += near[i++]
    return picked
}

/**
 * The bar's colour as One UI's (Jorge's video of 2-nov, its media notification beside Kalena's
 * player with the same song): the cover's own hue, light and clear (lightness [BAR_LIGHTNESS],
 * colourfulness between [BAR_MIN_OK_CHROMA] and [BAR_MAX_OK_CHROMA], in OKLCH, whose hues stay put
 * when lightened: a dark blue gives a sky blue, not a lavender). One UI's #2EA5FC is L .70 C .163.
 * Making it saturated in HSV, as before, gave a dark violet blue (#2259DF) for the same cover.
 */
internal fun barTone(rgb: Int): Int {
    val (_, c, h) = oklchOf(rgb)
    // 4-nov: One UI's red (#E42D00, L .59 C .22) is vivid, not the washed salmon a fixed L .70 and
    // C .17 at most gave (#E17D66). Colourful ones keep their colour and are a little darker, as
    // One UI's; the 2-nov blue stays its sky blue.
    val chroma = c.coerceIn(BAR_MIN_OK_CHROMA, BAR_MAX_OK_CHROMA)
    val lightness = BAR_LIGHTNESS - BAR_VIVID_DARKER * ((chroma - 0.17f) / (BAR_MAX_OK_CHROMA - 0.17f)).coerceIn(0f, 1f)
    return rgbOfOklch(lightness, chroma, h)
}

private const val BAR_MIN_CHROMA = 0.1f
private const val BAR_MIN_HUE_GAP = 22f
internal const val BAR_LIGHTNESS = 0.70f
private const val BAR_MIN_OK_CHROMA = 0.15f
private const val BAR_MAX_OK_CHROMA = 0.24f
/** How much darker the most colourful bars are (OKLCH lightness), as One UI's red. */
private const val BAR_VIVID_DARKER = 0.08f

/** OKLCH of [rgb]: lightness 0–1, chroma (about 0–0.37), hue 0–360. Plain Kotlin, tested on the computer. */
internal fun oklchOf(rgb: Int): Triple<Float, Float, Float> {
    fun lin(c: Int): Double = (c / 255.0).let { if (it <= 0.04045) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) }
    val r = lin(rgb shr 16 and 0xFF)
    val g = lin(rgb shr 8 and 0xFF)
    val b = lin(rgb and 0xFF)
    val l = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
    val m = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
    val s = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
    val lightness = 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
    val a = 1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s
    val bb = 0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s
    val h = (Math.toDegrees(Math.atan2(bb, a)) + 360.0) % 360.0
    return Triple(lightness.toFloat(), Math.hypot(a, bb).toFloat(), h.toFloat())
}

/** The ARGB colour of OKLCH ([l], [c], [h]); out of the screen's range, it is clipped. */
internal fun rgbOfOklch(l: Float, c: Float, h: Float): Int {
    val a = c * Math.cos(Math.toRadians(h.toDouble()))
    val bb = c * Math.sin(Math.toRadians(h.toDouble()))
    val lc = l + 0.3963377774 * a + 0.2158037573 * bb
    val mc = l - 0.1055613458 * a - 0.0638541728 * bb
    val sc = l - 0.0894841775 * a - 1.2914855480 * bb
    val ll = lc * lc * lc
    val mm = mc * mc * mc
    val ss = sc * sc * sc
    fun srgb(v: Double): Int {
        val e = if (v <= 0.0031308) 12.92 * v else 1.055 * Math.pow(v.coerceAtLeast(0.0), 1 / 2.4) - 0.055
        return (e * 255 + 0.5).toInt().coerceIn(0, 255)
    }
    val r = srgb(4.0767416621 * ll - 3.3077115913 * mm + 0.2309699292 * ss)
    val g = srgb(-1.2684380046 * ll + 2.6097574011 * mm - 0.3413193965 * ss)
    val b = srgb(-0.0041960863 * ll - 0.7034186147 * mm + 1.7076147010 * ss)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun hueGap(a: Float, b: Float): Float = kotlin.math.abs(a - b).let { minOf(it, 360f - it) }

/** Hue (0–360), saturation and value (0–1) of [rgb]; plain Kotlin, so it is tested on the computer. */
internal fun hsvOf(rgb: Int): FloatArray {
    val r = (rgb shr 16 and 0xFF) / 255f
    val g = (rgb shr 8 and 0xFF) / 255f
    val b = (rgb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val d = max - minOf(r, g, b)
    val h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * ((b - r) / d + 2f)
        else -> 60f * ((r - g) / d + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return floatArrayOf(h, if (max == 0f) 0f else d / max, max)
}

internal fun rgbOf(h: Float, s: Float, v: Float): Int {
    val c = v * s
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    fun ch(f: Float) = ((f + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
}

private fun withValue(rgb: Int, by: Float): Int = hsvOf(rgb).let { rgbOf(it[0], it[1], (it[2] * by).coerceIn(0f, 1f)) }

/** Not too saturated nor too bright: glows, not lights. */
private fun toneDown(rgb: Int): Int = hsvOf(rgb).let {
    rgbOf(it[0], it[1].coerceAtMost(GLOW_MAX_SATURATION), it[2].coerceIn(GLOW_MIN_VALUE, GLOW_MAX_VALUE))
}

private fun Color.toArgbInt(): Int =
    (((alpha * 255).toInt() and 0xFF) shl 24) or (((red * 255).toInt() and 0xFF) shl 16) or (((green * 255).toInt() and 0xFF) shl 8) or ((blue * 255).toInt() and 0xFF)

/** «Galaxia»: the glows of a picture with almost no colour (or no picture): a soft neutral. */
val GalaxyNeutral = listOf(Color(0xFF4A5468), Color(0xFF5A5668), Color(0xFF3E5060))

private const val GLOW_FADE_MS = 900
private const val GLOW_MIN_CHROMA = 0.12f
private const val GLOW_MIN_HUE_GAP = 28f
private const val GLOW_MAX_SATURATION = 0.62f
private const val GLOW_MIN_VALUE = 0.42f
private const val GLOW_MAX_VALUE = 0.72f

/**
 * The colour that stands for a picture ([swatches]: ARGB and how many pixels have it): how much
 * of it there is, weighed up by how much colour it has, so a red that fills a third of a cover
 * wins over a grey background that fills half, while a picture that is truly grey stays grey.
 */
internal fun pickTone(swatches: List<Pair<Int, Int>>): Int? =
    swatches.maxByOrNull { (rgb, population) ->
        val r = (rgb shr 16 and 0xFF) / 255f
        val g = (rgb shr 8 and 0xFF) / 255f
        val b = (rgb and 0xFF) / 255f
        population * (TONE_BASE + maxOf(r, g, b) - minOf(r, g, b))
    }?.first

/** How much a colourless swatch still counts in [pickTone] (a colourful one adds up to 1 more). */
private const val TONE_BASE = 0.15f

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

/** A lighter, easy-to-read version of [c] for icons on the player (Inmersivo's controls). */
fun lighterTone(c: Color, amount: Float = 0.3f): Color = androidx.compose.ui.graphics.lerp(c, Color.White, amount)

/** A very dark tone of [c]'s own hue (the play symbol on its pill). */
fun deepTone(c: Color): Color {
    val hsv = hsvOf(c.toArgbInt())
    return Color(rgbOf(hsv[0], hsv[1].coerceAtMost(0.85f), 0.16f))
}

/** How light a picture is overall ([swatches]: ARGB and pixel count), 0 black to 1 white. */
internal fun coverBrightness(swatches: List<Pair<Int, Int>>): Float {
    var sum = 0.0; var n = 0L
    for ((rgb, population) in swatches) {
        val r = (rgb shr 16 and 0xFF) / 255.0; val g = (rgb shr 8 and 0xFF) / 255.0; val b = (rgb and 0xFF) / 255.0
        sum += (0.2126 * r + 0.7152 * g + 0.0722 * b) * population; n += population
    }
    return if (n == 0L) 0.4f else (sum / n).toFloat()
}
