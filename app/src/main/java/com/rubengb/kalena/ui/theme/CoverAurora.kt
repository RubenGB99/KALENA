package com.rubengb.kalena.ui.theme

import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/**
 * Galaxy's aurora since 3.20.5 (Jorge, 30-dic, of four ways, after seeing it move with his covers: «nos
 * quedamos con la aurora C»): the cover of what plays itself, very blurred, two copies turning slowly one
 * against the other (as Apple Music's), fading to the next cover when the song changes. Inicio, Biblioteca,
 * the player and the Radio. No cover: [fallback] (the page's own gradient).
 *
 * The blur is Android 12's; before it, the cover's smallest size stretched over the screen is soft enough by
 * itself. The turning is an infinite transition (stopped by «Reducir movimiento», by [paused] when nothing
 * sees it, and in the tests, which do not wait for an endless animation).
 */
@Composable
fun CoverAurora(
    art: ArtworkRef?,
    modifier: Modifier = Modifier,
    localPath: String? = null,
    /** Over a light page: a white veil instead of the dark one, so the page's dark text reads. */
    light: Boolean = false,
    paused: Boolean = false,
    fallback: @Composable () -> Unit = { Box(Modifier.fillMaxSize().background(GalaxyBlack)) },
) {
    val motion = !Sonora.visual.reduceMotion && !paused
    val turn = if (motion) rememberInfiniteTransition(label = "coverAurora") else null
    val still = remember { mutableFloatStateOf(0f) }
    val a: State<Float> = turn?.animateFloat(0f, 360f, infiniteRepeatable(tween(38_000, easing = LinearEasing), RepeatMode.Restart), label = "a") ?: still
    val b: State<Float> = turn?.animateFloat(360f, 0f, infiniteRepeatable(tween(52_000, easing = LinearEasing), RepeatMode.Restart), label = "b") ?: still
    val breathe: State<Float> = turn?.animateFloat(0f, 1f, infiniteRepeatable(tween(19_000, easing = LinearEasing), RepeatMode.Reverse), label = "c") ?: still
    val blur = with(LocalDensity.current) { 55.dp.toPx() }
    Box(modifier.fillMaxSize().clipToBounds().background(if (light) Color.White else GalaxyBlack)) {
        Crossfade(art to localPath, animationSpec = tween(1600), label = "coverAuroraArt") { (ref, path) ->
            if (ref == null && path == null) fallback()
            else Box(Modifier.fillMaxSize()) {
                Layer(ref, path, blur) { rotationZ = a.value; val s = 2.3f + 0.25f * breathe.value; scaleX = s; scaleY = s; translationX = size.width * 0.05f * breathe.value }
                Layer(ref, path, blur) { rotationZ = b.value; val s = 2.6f - 0.25f * breathe.value; scaleX = s; scaleY = s; alpha = 0.55f; translationY = size.height * 0.04f * breathe.value }
            }
        }
        // The veil the text reads on.
        Box(
            Modifier.fillMaxSize().background(
                if (light) Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 1f to Color.White.copy(alpha = 0.7f))
                else Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.22f), 1f to Color.Black.copy(alpha = 0.48f)),
            ),
        )
    }
}

@Composable
private fun Layer(ref: ArtworkRef?, path: String?, blur: Float, transform: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit) {
    Artwork(
        ref, localPath = path, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp),
        modifier = Modifier.fillMaxSize().graphicsLayer {
            transform()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) renderEffect = BlurEffect(blur, blur, TileMode.Clamp)
        },
    )
}
