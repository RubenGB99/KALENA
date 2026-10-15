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
    val tone by animateColorAsState(target.tone, tween(600), label = "tone")
    return ArtworkColors(dominant, vibrant, dark, tone)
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
    val tone = pickTone(palette.swatches.map { it.rgb to it.population })?.let { Color(it) } ?: dominant
    return ArtworkColors(dominant = darken(dominant, 0.18f), vibrant = ensureVisible(vibrant), dark = dark, tone = tone)
}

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
