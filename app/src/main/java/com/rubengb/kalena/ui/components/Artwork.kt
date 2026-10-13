package com.rubengb.kalena.ui.components

import android.os.Build
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.BitmapFactoryDecoder
import coil.request.ImageRequest
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.Sonora
import java.io.File

/**
 * The original file of [ref] when the picture uploaded to Jellyfin is animated and covers may move
 * («Portadas animadas» on, no «Reducir movimiento», Android 9+); null otherwise or until known.
 */
@Composable
fun rememberAnimatedCoverUrl(ref: ArtworkRef?): String? {
    if (ref == null || Sonora.visual.reduceMotion || !Sonora.visual.animatedCovers || Build.VERSION.SDK_INT < 28) return null
    val covers = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.animatedCovers
    // Starts from what is already known, so a cover seen before never flickers through «still».
    return androidx.compose.runtime.produceState(covers.knownAnimatedUrl(ref), ref) { value = covers.animatedUrl(ref) }.value
}

/**
 * Whether [ref] is an animated file in Jellyfin, whatever Kalena's settings: with «Reducir
 * movimiento» or the animated covers off it is shown still, but it is still a moving cover.
 */
@Composable
fun rememberIsAnimatedCover(ref: ArtworkRef?): Boolean {
    if (ref == null) return false
    val covers = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.animatedCovers
    return androidx.compose.runtime.produceState(covers.knownAnimatedUrl(ref) != null, ref) { value = covers.animatedUrl(ref) != null }.value
}

/** The vertical animated cover of [albumId] (a tall «Fondo» in Jellyfin), or null. */
@Composable
fun rememberTallCover(albumId: String?): ArtworkRef? {
    if (albumId == null) return null
    val covers = com.rubengb.kalena.ui.navigation.LocalAppContainer.current.tallCovers
    return androidx.compose.runtime.produceState(covers.known(albumId), albumId) { value = covers.of(albumId) }.value
}

/** Requested sizes are bucketed so the same image is cached once per bucket. */
enum class ArtSize(val px: Int) { SMALL(160), MEDIUM(400), LARGE(800), XL(1200) }

@Composable
fun Artwork(
    ref: ArtworkRef?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: ArtSize = ArtSize.MEDIUM,
    shape: Shape = KalenaShapes.art,
    localPath: String? = null,
    placeholderIcon: ImageVector = Icons.Rounded.MusicNote,
    /** No background or icon while loading (for an image layered over another one). */
    transparentPlaceholder: Boolean = false,
    /** Kalena's mark (logo, and name when it fits) over playlist covers. */
    mark: CoverMark? = null,
    /**
     * Artists: the name whose initials stand in for a missing photo. Server "no photo" pictures
     * (a figure on a transparent background) are treated as missing too.
     */
    monogram: String? = null,
    /**
     * The player's cover, the album's header and the albums grid: if the picture uploaded to
     * Jellyfin is animated, it moves. Never with «Reducir movimiento», nor for pictures kept on
     * the device.
     */
    animate: Boolean = false,
    /** An animated cover stands still for now (e.g. while its grid is being scrolled). */
    paused: Boolean = false,
    /** Receives the moving picture once it plays (the full-screen cover reads its frames). */
    onAnimated: ((android.graphics.drawable.Drawable) -> Unit)? = null,
    /** Which part stays when the picture is cropped to fill (the centre by default). */
    alignment: Alignment = Alignment.Center,
    /** Receives the picture once loaded (the artist's header reads its shape). */
    onPicture: ((android.graphics.drawable.Drawable) -> Unit)? = null,
) {
    val context = LocalContext.current
    val reduceMotion = Sonora.visual.reduceMotion
    val animatedUrl = if (animate && localPath == null) rememberAnimatedCoverUrl(ref) else null
    val data: Any? = animatedUrl
        ?: localPath?.let { File(it.substringBefore('?')) }
        ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { File(it) }
        ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, size.px, it.type) }
    val colors = Sonora.colors
    var rejected by remember(data) { mutableStateOf(false) }
    var moving by remember(data) { mutableStateOf<android.graphics.drawable.Animatable?>(null) }
    androidx.compose.runtime.LaunchedEffect(moving, paused) {
        moving?.let { if (paused) it.stop() else it.start() }
    }
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (transparentPlaceholder || monogram != null) Modifier else Modifier.background(
                    Brush.linearGradient(
                        listOf(
                            colors.accent.copy(alpha = 0.35f),
                            colors.accentSecondary.copy(alpha = 0.20f),
                            colors.backgroundElevated,
                        )
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (monogram != null) {
            Monogram(monogram)
        } else if (!transparentPlaceholder) Icon(
            imageVector = placeholderIcon,
            contentDescription = null,
            tint = colors.textPrimary.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxSize(0.38f),
        )
        if (data != null && !rejected) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(data)
                    .memoryCacheKey(localPath)
                    .crossfade(true)
                    // Pixels are read to spot a "no photo" picture, so not a hardware bitmap.
                    .apply { if (monogram != null) allowHardware(false) }
                    // Everywhere else a cover stands still, even if Jellyfin sends the animated
                    // file itself (it does when the picture is smaller than the size asked for).
                    .apply { if (animatedUrl == null) decoderFactory(BitmapFactoryDecoder.Factory()) }
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                alignment = alignment,
                modifier = Modifier.fillMaxSize(),
                onSuccess = if (monogram == null && animatedUrl == null && onPicture == null) null else { state ->
                    onPicture?.invoke(state.result.drawable)
                    if (animatedUrl != null) {
                        moving = state.result.drawable as? android.graphics.drawable.Animatable
                        onAnimated?.invoke(state.result.drawable)
                    }
                    if (monogram != null) {
                        val bitmap = (state.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                        if (bitmap != null && isNoPhotoPicture(bitmap)) rejected = true
                    }
                },
            )
        }
        if (mark != null) {
            // Kalena's logo takes this cover's most vivid colour (white until it is known).
            val vibrant = com.rubengb.kalena.ui.theme.rememberArtworkColors(
                ref,
                localPath ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref),
                fallback = com.rubengb.kalena.ui.theme.LogoFallbackColors,
            ).vibrant
            CoverMarkOverlay(
                mark,
                round = shape == androidx.compose.foundation.shape.CircleShape,
                logoTint = com.rubengb.kalena.ui.theme.logoTintOf(vibrant),
                shape = shape,
            )
        }
    }
}

/**
 * Immersive background derived from a cover: a very low-resolution copy of the artwork scaled
 * up (naturally soft, and blurred with RenderEffect on Android 12+) under a gradient that keeps
 * text readable. Cheap enough to use behind the full player and detail headers.
 */
@Composable
fun ArtworkBackdrop(
    ref: ArtworkRef?,
    colors: ArtworkColors,
    modifier: Modifier = Modifier,
    height: Dp? = null,
    fadeTo: Color = Sonora.colors.background,
    localPath: String? = null,
    /** Blur of the cover image; null = default. */
    blur: Dp? = null,
    /** false = only the colour gradient taken from the cover. */
    showImage: Boolean = true,
) {
    val context = LocalContext.current
    val dynamic = Sonora.visual.dynamicBackground && showImage
    val sized = if (height != null) modifier.fillMaxWidth().height(height) else modifier.fillMaxSize()
    Box(sized.background(Brush.verticalGradient(listOf(colors.dominant, colors.dark, fadeTo)))) {
        val data: Any? = localPath?.let { File(it.substringBefore('?')) }
            ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { File(it) }
            ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, 64, it.type) }
        if (dynamic && data != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(data).size(64).crossfade(true)
                    .decoderFactory(BitmapFactoryDecoder.Factory()).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.55f)
                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(blur ?: 48.dp) else Modifier),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.10f),
                        0.55f to fadeTo.copy(alpha = 0.55f),
                        1f to fadeTo,
                    )
                )
        )
    }
}

/**
 * A server's "no photo" picture: a figure drawn on a transparent background (all four corners
 * see-through). Real photos are opaque.
 */
internal fun isNoPhotoPicture(bitmap: android.graphics.Bitmap): Boolean {
    if (!bitmap.hasAlpha() || bitmap.width < 4 || bitmap.height < 4) return false
    val w = bitmap.width - 2
    val h = bitmap.height - 2
    return listOf(1 to 1, w to 1, 1 to h, w to h).all { (x, y) -> android.graphics.Color.alpha(bitmap.getPixel(x, y)) < 24 }
}

/** Initials of an artist's name (up to two words), e.g. «Rosalía» → «R», «Lola Índigo» → «LÍ». */
internal fun monogramOf(name: String): String =
    name.split(' ', '-', '_', '.', '&', '/')
        .mapNotNull { word -> word.firstOrNull { it.isLetterOrDigit() } }
        .take(2)
        .joinToString("") { it.uppercase() }
        .ifEmpty { "♪" }

/**
 * Stand-in for an artist without a photo: the initials on a soft gradient whose hue comes from
 * the name, so each artist keeps the same colour (like contacts in One UI).
 */
@Composable
private fun Monogram(name: String) {
    val hue = ((name.lowercase().hashCode() % 360) + 360) % 360f
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        Color.hsl(hue, 0.42f, 0.46f),
                        Color.hsl((hue + 28f) % 360f, 0.48f, 0.28f),
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        val initials = monogramOf(name)
        val side = minOf(maxWidth, maxHeight)
        androidx.compose.material3.Text(
            initials,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = (side.value * if (initials.length > 1) 0.34f else 0.42f).sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
