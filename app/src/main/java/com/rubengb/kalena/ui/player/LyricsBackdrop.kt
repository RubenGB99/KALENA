package com.rubengb.kalena.ui.player

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ImageRequest
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.theme.ArtworkColors
import com.rubengb.kalena.ui.theme.ImmersiveLayout
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import kotlinx.coroutines.flow.first

/**
 * The lyrics' background as in Apple Music (Rubén's recordings of 13-oct): the song's own cover,
 * very blurred, over the whole screen and with its colours alive (Apple's measured about as
 * bright and saturated as the cover; Kalena's was almost black), drifting slowly so the colours
 * flow. With «Reducir movimiento» it stays still.
 *
 * The drift runs on its own clock, read only while drawing (nothing recomposes per frame). In
 * Inmersivo (reform of 27-oct, §2) it brakes slowly on pause and gets going again as softly
 * ([playing]), and the next song's background comes in with a long fade ([fadeChange]).
 */
@Composable
fun LyricsBackdrop(
    ref: ArtworkRef?,
    colors: ArtworkColors,
    motion: Boolean,
    modifier: Modifier = Modifier,
    /** How much faster than the lyrics' own pace the colours flow (Sonando with a still cover: [PLAYER_SPEED]). */
    speed: Float = 1f,
    /** Inmersivo: the drift brakes on pause (always moving elsewhere). */
    playing: Boolean = true,
    /** Inmersivo: the next song's background fades in over the old one instead of replacing it. */
    fadeChange: Boolean = false,
) {
    val data: Any? = com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { java.io.File(it) }
        ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, 96, it.type) }
    // Livelier colours: the blur mixes them and they would go grey.
    val vivid = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(SATURATION) }) }

    // The drift's own time (ms of drift). It advances with the pace: 0 paused, 1 playing, times the speed.
    val clock = remember { mutableFloatStateOf(0f) }
    val pace = remember { Animatable(if (playing) 1f else 0f) }
    val rate = remember { Animatable(speed) }
    LaunchedEffect(playing) {
        pace.animateTo(
            if (playing) 1f else 0f,
            tween(if (playing) ImmersiveMotion.BACKDROP_START_MS else ImmersiveMotion.BACKDROP_BRAKE_MS, easing = ImmersiveMotion.EaseInOut),
        )
    }
    // Opening the lyrics (speed 1) from Sonando (2.5): the colours slow down, never jump.
    LaunchedEffect(speed) { rate.animateTo(speed, tween(ImmersiveMotion.BACKDROP_START_MS, easing = ImmersiveMotion.EaseInOut)) }
    LaunchedEffect(motion) {
        if (!motion) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            // Stopped: wait without asking for frames until it moves again.
            if (pace.value == 0f && !pace.isRunning) {
                snapshotFlow { pace.value }.first { it > 0f }
                last = withFrameNanos { it }
            }
            withFrameNanos { now ->
                clock.floatValue += (now - last) / 1_000_000f * pace.value * rate.value
                last = now
            }
        }
    }
    val spinA: () -> Float = { if (motion) (clock.floatValue / SPIN_A_MS * 360f) % 360f else 20f }
    val spinB: () -> Float = { if (motion) 360f - (clock.floatValue / SPIN_B_MS * 360f) % 360f else 200f }
    val drift: () -> Float = { if (motion) kotlin.math.sin(clock.floatValue / DRIFT_MS * Math.PI.toFloat()) else 0f }

    // The background being left stays under the new one while it fades in.
    var shown by remember { mutableStateOf(data) }
    var leaving by remember { mutableStateOf<Any?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(data, fadeChange) {
        if (data == shown) return@LaunchedEffect
        if (!fadeChange) {
            shown = data
            leaving = null
            return@LaunchedEffect
        }
        // Skipping again in the middle of a fade: the one that shows most stays underneath.
        if (leaving == null || fade.value >= 0.5f) leaving = shown
        shown = data
        fade.snapTo(0f)
        fade.animateTo(1f, tween(ImmersiveMotion.BACKDROP_CHANGE_MS, easing = ImmersiveMotion.EaseInOut))
        leaving = null
    }
    val base by animateColorAsState(
        colors.dominant,
        if (fadeChange) tween(ImmersiveMotion.BACKDROP_CHANGE_MS, easing = ImmersiveMotion.EaseInOut) else snap(),
        label = "backdropBase",
    )

    val blurred = if (Build.VERSION.SDK_INT >= 31) Modifier.blur(BLUR, BlurredEdgeTreatment.Rectangle) else Modifier
    Box(modifier.fillMaxSize().background(base)) {
        Box(Modifier.fillMaxSize().then(blurred)) {
            // (Fading out on its own when the new song has no cover to come in over it.)
            leaving?.let { CoverSwirl(it, vivid, spinA, spinB, drift, alpha = { if (shown == null) 1f - fade.value else 1f }) }
            shown?.let { CoverSwirl(it, vivid, spinA, spinB, drift, alpha = { if (leaving != null) fade.value else 1f }) }
        }
        // A little darker, so the white lyrics always read (Apple's is about this much below the cover).
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = DIM)))
    }
}

/** Two copies of the cover turning slowly in opposite directions: the colours flow. */
@Composable
private fun CoverSwirl(
    model: Any,
    vivid: ColorFilter,
    spinA: () -> Float,
    spinB: () -> Float,
    drift: () -> Float,
    alpha: () -> Float,
) {
    val context = LocalContext.current
    val request = remember(model) {
        ImageRequest.Builder(context).data(model).size(96).decoderFactory(BitmapFactoryDecoder.Factory()).build()
    }
    Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha() }) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = vivid,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.7f
                scaleY = 1.7f
                rotationZ = spinA()
                translationX = size.width * 0.08f * drift()
            },
        )
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            colorFilter = vivid,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 2.1f
                scaleY = 2.1f
                rotationZ = spinB()
                translationY = size.height * 0.06f * drift()
                this.alpha = 0.55f
            },
        )
    }
}

/**
 * Inmersivo's vignette (reform of 27-oct, §2): the edges of the player darkened, as an ellipse
 * fitted to the screen, so the middle stands out and the white texts read on any cover, also a
 * very light one.
 */
internal fun Modifier.immersiveVignette(): Modifier = drawWithCache {
    // A circle in a square as tall as the box, stretched to its width: every edge darkens alike.
    val h = size.height.coerceAtLeast(1f)
    val brush = Brush.radialGradient(
        0f to Color.Transparent,
        ImmersiveLayout.VIGNETTE_START to Color.Transparent,
        1f to Color.Black.copy(alpha = ImmersiveLayout.VIGNETTE_ALPHA),
        center = Offset(h / 2f, h / 2f),
        radius = h / 2f * SQRT2,
    )
    onDrawWithContent {
        drawContent()
        scale(scaleX = size.width / h, scaleY = 1f, pivot = Offset.Zero) {
            drawRect(brush, size = Size(h, h))
        }
    }
}

private const val SQRT2 = 1.4142135f
private val BLUR = 70.dp
private const val SATURATION = 1.25f
private const val DIM = 0.32f
private const val SPIN_A_MS = 90_000f
private const val SPIN_B_MS = 120_000f
/** Half a sway of the drift (one side to the other). */
private const val DRIFT_MS = 23_000f

/**
 * Behind a still cover in Sonando the colours flow this much faster than behind the lyrics: in
 * Rubén's recording of Apple Music (15-oct, «Colors») each part of the screen changes colour in a
 * few seconds (green, blue, purple in about 15 s).
 */
const val PLAYER_SPEED = 2.5f
