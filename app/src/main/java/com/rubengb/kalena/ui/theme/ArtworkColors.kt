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
): ArtworkColors {
    val local = localPath?.substringBefore('?')
    val key = local?.let { "file:$localPath" } ?: ref?.let { "${it.itemId}:${it.tag}:${it.type}" }
    val data: Any? = local?.let { java.io.File(it) } ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, 96, it.type) }
    return rememberColors(key, data)
}

/** Colours of a picture bundled with Kalena (e.g. a mood illustration). */
@Composable
fun rememberImageColors(@androidx.annotation.DrawableRes image: Int): ArtworkColors = rememberColors("res:$image", image)

@Composable
private fun rememberColors(key: String?, data: Any?): ArtworkColors {
    val context = LocalContext.current
    var target by remember(key) { mutableStateOf(key?.let { paletteCache.get(it) } ?: ArtworkColors.Default) }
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
