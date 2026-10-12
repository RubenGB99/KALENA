package com.rubengb.kalena.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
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
 * [outline]: a thin border in the logo's colour around the cover, so playlists stand out from
 * albums at a glance (on covers shown as tiles; not on small covers next to their title in a list).
 * [alwaysName]: the name is written whatever the «Nombre de las playlists» setting says (views
 * with no text at all next to the cover).
 */
data class CoverMark(val title: String?, val outline: Boolean = false, val alwaysName: Boolean = false)

/** Below this width the name would not read: only the logo. */
private val TITLE_MIN_WIDTH = 96.dp

/** Below this width not even the logo is drawn. */
private val LOGO_MIN_WIDTH = 36.dp

@Composable
internal fun CoverMarkOverlay(
    mark: CoverMark,
    round: Boolean,
    /** Colour of the logo: the most vivid colour of each cover (the name stays white). */
    logoTint: Color = Color.White,
    /** Shape of the cover, for the [CoverMark.outline]. */
    shape: Shape = RectangleShape,
) {
    val showName = mark.alwaysName || com.rubengb.kalena.ui.theme.Sonora.visual.playlistNames.onCover
    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = maxWidth
        if (mark.outline) {
            // Inside the cover's edge (never reaching a neighbour), as thick as the cover is big.
            val outline by animateColorAsState(logoTint, tween(400), label = "outline")
            Box(Modifier.fillMaxSize().border((w * 0.011f).coerceIn(1.dp, 3.dp), outline.copy(alpha = 0.9f), shape))
        }
        if (w < LOGO_MIN_WIDTH) return@BoxWithConstraints
        val wPx = constraints.maxWidth.toFloat()
        val inset = (w * 0.065f).coerceIn(4.dp, 18.dp)
        val logo = (w * 0.13f).coerceIn(9.dp, 30.dp)
        // A soft shade from the logo's corner, so the white mark reads on light covers too
        // (no badge: the logo sits on the picture itself).
        val corner = if (round) Offset(wPx / 2f, 0f) else Offset(wPx, 0f)
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    0f to Color.Black.copy(alpha = 0.34f),
                    1f to Color.Transparent,
                    center = corner,
                    radius = wPx * 0.42f,
                )
            )
        )
        val title = mark.title?.takeIf { it.isNotBlank() && w >= TITLE_MIN_WIDTH && showName }
        if (title != null) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.66f))))
            val fontSize = (w.value * 0.088f).coerceIn(12f, 30f).sp
            Text(
                title,
                style = com.rubengb.kalena.ui.theme.nameStyle(TextStyle(
                    color = Color.White,
                    fontSize = fontSize,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 1.12.em,
                    letterSpacing = (-0.01).em,
                    shadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), 6f),
                    textAlign = if (round) TextAlign.Center else TextAlign.Start,
                )),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(if (round) Alignment.BottomCenter else Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        start = if (round) w * 0.17f else inset,
                        end = if (round) w * 0.17f else inset,
                        bottom = if (round) w * 0.14f else inset,
                    ),
            )
        }
        CoverLogo(
            logo,
            tint = logoTint,
            modifier = Modifier
                .align(if (round) Alignment.TopCenter else Alignment.TopEnd)
                .padding(top = if (round) w * 0.07f else inset, end = if (round) 0.dp else inset),
        )
    }
}

/**
 * The logo (white, or [tint]) with a dark blurred shade all around it (Android 12+), so it reads
 * on any cover, also when its colour is the cover's (Jorge's option A, 12 October): two layers,
 * a short strong one hugging the logo and a wide soft one; no outline, no circle behind. In
 * Jorge's canvas, for a logo of about 28 px, 2 px at 80 % and 7 px at 55 %; here in proportion.
 */
@Composable
fun CoverLogo(size: Dp, modifier: Modifier, tint: Color = Color.White) {
    Box(modifier) {
        if (Build.VERSION.SDK_INT >= 31) {
            val unbounded = androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded
            KalenaLogo(size = size, tint = Color.Black.copy(alpha = 0.55f), modifier = Modifier.blur(size * WIDE_SHADE, unbounded))
            KalenaLogo(size = size, tint = Color.Black.copy(alpha = 0.8f), modifier = Modifier.blur(size * TIGHT_SHADE, unbounded))
        }
        KalenaLogo(size = size, tint = tint.copy(alpha = 0.94f))
    }
}

/** The two shades, as parts of the logo's height (2 px and 7 px for a 28 px logo). */
private const val TIGHT_SHADE = 2f / 28f
private const val WIDE_SHADE = 7f / 28f
