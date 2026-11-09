package com.rubengb.kalena.ui.material

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
fun MaterialPlaylistMark(ref: ArtworkRef?, localPath: String?, shape: Shape, modifier: Modifier = Modifier) {
    val vivid = com.rubengb.kalena.ui.theme.rememberArtworkColors(ref, localPath, fallback = com.rubengb.kalena.ui.theme.LogoFallbackColors).vibrant
    val (_, chroma, hue) = com.rubengb.kalena.ui.theme.oklchOf(vivid.toArgb())
    val c = chroma.coerceAtMost(0.16f)
    val light by animateColorAsState(Color(com.rubengb.kalena.ui.theme.rgbOfOklch(0.84f, c * 0.8f, hue)), tween(400), label = "markLight")
    val deep by animateColorAsState(Color(com.rubengb.kalena.ui.theme.rgbOfOklch(0.3f, c * 0.7f, hue)), tween(400), label = "markDeep")
    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics {}) {
        val w = maxWidth
        Box(Modifier.fillMaxSize().border((w * 0.012f).coerceIn(1.5.dp, 3.dp), light.copy(alpha = 0.92f), shape))
        if (w >= 80.dp) {
            val badge = w * 0.2f
            Box(
                Modifier.align(Alignment.TopEnd).padding(top = w * 0.06f, end = w * 0.06f).size(badge)
                    .clip(CookieShape).background(deep.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Image(painterResource(R.drawable.kalena_logo_white), contentDescription = null, modifier = Modifier.size(badge * 0.52f), colorFilter = ColorFilter.tint(light))
            }
        }
    }
}
