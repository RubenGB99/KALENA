package com.rubengb.kalena.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Kalena's mark on a playlist cover: the official logo in the top-right corner and,
 * when the cover is big enough to read it, the name at the bottom. Drawn by Kalena over the
 * picture (never baked into it), so it is sharp at any size and follows renames.
 * [title] = null shows only the logo (e.g. when the name is already drawn over the cover).
 */
data class CoverMark(val title: String?)

/** Below this width the name would not read: only the logo. */
private val TITLE_MIN_WIDTH = 96.dp

/** Below this width not even the logo is drawn. */
private val LOGO_MIN_WIDTH = 36.dp

@Composable
internal fun CoverMarkOverlay(
    mark: CoverMark,
    round: Boolean,
    /**
     * Colour of the area behind the logo and the name: taken from each cover's own colours (like
     * Spotify's labels), so every cover gets its own. The picture itself is never recoloured.
     */
    tone: Color = com.rubengb.kalena.ui.theme.ArtworkColors.Default.dominant,
) {
    val showName = com.rubengb.kalena.ui.theme.Sonora.visual.playlistCoverName
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = maxWidth
        if (w < LOGO_MIN_WIDTH) return@BoxWithConstraints
        val wPx = constraints.maxWidth.toFloat()
        val inset = (w * 0.065f).coerceIn(4.dp, 18.dp)
        val logo = (w * 0.13f).coerceIn(9.dp, 30.dp)
        // A soft shade of the cover's colour from the logo's corner, so the white mark reads on
        // light covers too (no badge: the logo sits on the picture itself).
        val corner = if (round) Offset(wPx / 2f, 0f) else Offset(wPx, 0f)
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    0f to tone.copy(alpha = 0.62f),
                    1f to Color.Transparent,
                    center = corner,
                    radius = wPx * 0.42f,
                )
            )
        )
        val title = mark.title?.takeIf { it.isNotBlank() && w >= TITLE_MIN_WIDTH && showName }
        if (title != null) {
            val fontSize = (w.value * 0.088f).coerceIn(12f, 30f).sp
            // The name sits on a band of the cover's colour (soft top edge), like Spotify's labels;
            // the band wraps the text, which keeps its place and look.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(0f to tone.copy(alpha = 0f), 0.4f to tone.copy(alpha = 0.88f), 1f to tone.copy(alpha = 0.94f)))
                    .padding(top = inset * 2f),
            ) {
                Text(
                    title,
                    style = TextStyle(
                        color = Color.White,
                        fontSize = fontSize,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 1.12.em,
                        letterSpacing = (-0.01).em,
                        shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 6f),
                        textAlign = if (round) TextAlign.Center else TextAlign.Start,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (round) w * 0.17f else inset,
                            end = if (round) w * 0.17f else inset,
                            bottom = if (round) w * 0.14f else inset,
                        ),
                )
            }
        }
        CoverLogo(
            logo,
            Modifier
                .align(if (round) Alignment.TopCenter else Alignment.TopEnd)
                .padding(top = if (round) w * 0.07f else inset, end = if (round) 0.dp else inset),
        )
    }
}

/** The white logo with a soft shadow under it (Android 12+), part of the picture rather than a badge. */
@Composable
fun CoverLogo(size: Dp, modifier: Modifier) {
    Box(modifier) {
        if (Build.VERSION.SDK_INT >= 31) {
            KalenaLogo(
                size = size,
                tint = Color.Black.copy(alpha = 0.45f),
                modifier = Modifier.offset(y = 1.dp).blur(size * 0.12f, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded),
            )
        }
        KalenaLogo(size = size, tint = Color.White.copy(alpha = 0.94f))
    }
}
