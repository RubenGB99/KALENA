package com.rubengb.kalena.ui.theme

import android.os.Build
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
import androidx.compose.runtime.setValue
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
    // (Not cards to open an album from: the whole screen would be the cover the album flies from.)
    androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
    Box(modifier.fillMaxSize().clipToBounds().background(if (light) Color.White else GalaxyBlack)) {
        // The cover on show stays whole; the next fades in over it only once its picture is there (never a
        // flash of the ground between two songs, nor the grey of a cover still loading).
        val want = art to localPath
        var base by remember { androidx.compose.runtime.mutableStateOf(want) }
        CoverPair(base, blur, a, b, breathe, fallback, onPicture = {})
        if (want != base) androidx.compose.runtime.key(want) {
            val fade = remember { androidx.compose.animation.core.Animatable(0f) }
            var loaded by remember { androidx.compose.runtime.mutableStateOf(want.first == null && want.second == null) }
            androidx.compose.runtime.LaunchedEffect(loaded) {
                if (loaded) { fade.animateTo(1f, tween(1200)); base = want }
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }) { CoverPair(want, blur, a, b, breathe, fallback, onPicture = { loaded = true }) }
        }
        // The veil the text reads on (at least 0.35 at the top: white titles over a pale cover).
        Box(
            Modifier.fillMaxSize().background(
                if (light) Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 1f to Color.White.copy(alpha = 0.7f))
                else Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.36f), 1f to Color.Black.copy(alpha = 0.52f)),
            ),
        )
    }
    }
}

/** The two turning copies of one cover (or the fallback with none). Scaled 2.6× at least: turned, they still cover a 20:9 phone's corners. */
@Composable
private fun CoverPair(
    which: kotlin.Pair<ArtworkRef?, String?>, blur: Float, a: State<Float>, b: State<Float>, breathe: State<Float>,
    fallback: @Composable () -> Unit, onPicture: () -> Unit,
) {
    val (ref, path) = which
    if (ref == null && path == null) { fallback(); return }
    Box(Modifier.fillMaxSize()) {
        Layer(ref, path, blur, onPicture) { rotationZ = a.value; val s = 2.6f + 0.25f * breathe.value; scaleX = s; scaleY = s; translationX = size.width * 0.05f * breathe.value }
        Layer(ref, path, blur, onPicture) { rotationZ = b.value; val s = 2.85f - 0.25f * breathe.value; scaleX = s; scaleY = s; alpha = 0.55f; translationY = size.height * 0.04f * breathe.value }
    }
}

@Composable
private fun Layer(ref: ArtworkRef?, path: String?, blur: Float, onPicture: () -> Unit, transform: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit) {
    Artwork(
        ref, localPath = path, contentDescription = null, size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp),
        transparentPlaceholder = true, onPicture = { onPicture() },
        modifier = Modifier.fillMaxSize().graphicsLayer {
            transform()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) renderEffect = BlurEffect(blur, blur, TileMode.Clamp)
        },
    )
}

/** True while the full player covers the page (its aurora need not turn); read without recomposing every frame. */
@Composable
fun coverAuroraPaused(): Boolean {
    val morph = com.rubengb.kalena.ui.player.LocalPlayerMorph.current
    val paused by remember(morph) { androidx.compose.runtime.derivedStateOf { morph.progress.value >= 1f } }
    return paused
}
