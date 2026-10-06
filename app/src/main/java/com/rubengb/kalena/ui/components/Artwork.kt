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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.Sonora
import java.io.File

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
    /** Kalena's mark (logo, and name when it fits) over album and playlist covers. */
    mark: CoverMark? = null,
) {
    val context = LocalContext.current
    val data: Any? = localPath?.let { File(it.substringBefore('?')) }
        ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { File(it) }
        ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, size.px, it.type) }
    val colors = Sonora.colors
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (transparentPlaceholder) Modifier else Modifier.background(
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
        if (!transparentPlaceholder) Icon(
            imageVector = placeholderIcon,
            contentDescription = null,
            tint = colors.textPrimary.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxSize(0.38f),
        )
        if (data != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(data)
                    .memoryCacheKey(localPath)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (mark != null) CoverMarkOverlay(mark, round = shape == androidx.compose.foundation.shape.CircleShape)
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
                model = ImageRequest.Builder(context).data(data).size(64).crossfade(true).build(),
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
