package com.rubengb.kalena.ui.material

import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.R
import com.rubengb.kalena.domain.model.ArtworkRef

/**
 * Kalena's mark on a playlist's cover in style Material (Jorge's list of 8-nov, the design he chose
 * on 9-nov): a thin frame inside the cover's edge, following its corners, in a light tone of the
 * cover's most vivid colour, and — on covers big enough to read it (from 80 dp) — the K at the top
 * right inside Material's 9-lobe cookie, the cookie in a deep tone of that colour and the K in the
 * frame's. Galaxy keeps its own mark (CoverMarkOverlay). Put it over the cover, the same size.
 */
@Composable
fun MaterialPlaylistMark(
    ref: ArtworkRef?, localPath: String?, shape: Shape, modifier: Modifier = Modifier,
    /** The name written on the cover (Ajustes → «Nombre de las playlists»), or none. */
    title: String? = null,
) {
    val vivid = com.rubengb.kalena.ui.theme.rememberArtworkColors(ref, localPath, fallback = com.rubengb.kalena.ui.theme.LogoFallbackColors).vibrant
    val (_, chroma, hue) = com.rubengb.kalena.ui.theme.oklchOf(vivid.toArgb())
    val c = chroma.coerceAtMost(0.16f)
    val light by animateColorAsState(Color(com.rubengb.kalena.ui.theme.rgbOfOklch(0.84f, c * 0.8f, hue)), com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "markLight")
    val deep by animateColorAsState(Color(com.rubengb.kalena.ui.theme.rgbOfOklch(0.3f, c * 0.7f, hue)), com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "markDeep")
    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = maxWidth
        val stroke = (w * 0.012f).coerceIn(1.5.dp, 3.dp)
        // Jorge, 9-nov: the frame «tiene fallo en las esquinas» (a border apart from the cover's
        // clip did not meet it at the corners). Now drawn on the cover's own outline: a stroke
        // twice as thick on the edge, clipped to it, so only its inner half shows.
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val path = androidx.compose.ui.graphics.Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
                val px = stroke.toPx() * 2f
                onDrawBehind {
                    clipPath(path) { drawPath(path, light.copy(alpha = 0.92f), style = androidx.compose.ui.graphics.drawscope.Stroke(px)) }
                }
            },
        )
        // The name on the cover when «Nombre de las playlists» says so (Jorge, 10-nov: in Material it
        // went its own way), over a shade kept inside the frame, as the wide cards'.
        if (title != null && w >= 96.dp) {
            Box(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().fillMaxHeight(0.5f).padding(stroke)
                    .clip(shape)
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f))),
            )
            androidx.compose.material3.Text(
                title,
                // Its size as Galaxy's (CoverMarkOverlay: 8,8 % of the cover, 12 to 30): Jorge, 18-nov,
                // «estandarizar el tamaño de los textos» (here it was always 16, small on the tablet).
                style = com.rubengb.kalena.ui.theme.overCoverStyle(androidx.compose.material3.MaterialTheme.typography.titleMedium).copy(
                    fontSize = (w.value * 0.088f).coerceIn(12f, 30f).sp,
                    lineHeight = 1.12.em,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = w * 0.065f, end = w * 0.065f, bottom = w * 0.06f),
            )
        }
        // The K: half the size it was, in the top right corner (Jorge, 9-nov: «excesivo»; the
        // playlists' cards have no ⋮ there now).
        if (w >= 80.dp) {
            // The K 8.5 % (at least 20), as Galaxy's (Jorge, 10-nov: «un poquito más grande, sobre
            // todo en tablet»): its cookie 14.5 %, at least 33 (11-nov: «amplía un poco las galletas»;
            // the K keeps its size).
            // Small covers (the pinned ones, 84 dp) in proportion, not at the minimum (11-nov: «demasiado grande»).
            // Jorge, 17-nov: «las K de las playlists no son del mismo tamaño que en Galaxy». The K itself
            // now exactly Galaxy's (CoverMarkOverlay: 8.5 % of the cover, at least 20), its cookie
            // around it as before (the K 68 % of it); it was 9.9 % of the cover, bigger than Galaxy's.
            val badge = if (w >= 120.dp) (w * 0.085f).coerceAtLeast(20.dp) / 0.68f else w * 0.2f
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = w * 0.045f + stroke, end = w * 0.045f + stroke).size(badge)
                    .clip(CookieShape).background(deep.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                // The K 68 % of its cookie (it was 54 %): 7.5 % of the cover, as Galaxy's (Jorge, 10-nov).
                Image(painterResource(R.drawable.kalena_logo_white), null, Modifier.size(badge * 0.68f), colorFilter = ColorFilter.tint(light))
            }
        }
    }
}
