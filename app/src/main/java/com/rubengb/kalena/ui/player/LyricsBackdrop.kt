package com.rubengb.kalena.ui.player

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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

/**
 * The lyrics' background as in Apple Music (Rubén's recordings of 13-oct): the song's own cover,
 * very blurred, over the whole screen and with its colours alive (Apple's measured about as
 * bright and saturated as the cover; Kalena's was almost black), drifting slowly so the colours
 * flow. With «Reducir movimiento» it stays still.
 */
@Composable
fun LyricsBackdrop(
    ref: ArtworkRef?,
    colors: ArtworkColors,
    motion: Boolean,
    modifier: Modifier = Modifier,
    /** How much faster than the lyrics' own pace the colours flow (Sonando with a still cover: [PLAYER_SPEED]). */
    speed: Float = 1f,
) {
    val context = LocalContext.current
    val data: Any? = com.rubengb.kalena.offline.OfflineArtwork.pathFor(ref)?.let { java.io.File(it) }
        ?: ref?.let { JellyfinUrls.image(it.itemId, it.tag, 96, it.type) }
    // Livelier colours: the blur mixes them and they would go grey.
    val vivid = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(SATURATION) }) }
    val turn = rememberInfiniteTransition(label = "lyricsBackdrop")
    val spinA = if (motion) turn.animateFloat(0f, 360f, infiniteRepeatable(tween((SPIN_A_MS / speed).toInt(), easing = LinearEasing)), label = "a").value else 20f
    val spinB = if (motion) turn.animateFloat(360f, 0f, infiniteRepeatable(tween((SPIN_B_MS / speed).toInt(), easing = LinearEasing)), label = "b").value else 200f
    val drift = if (motion) turn.animateFloat(-1f, 1f, infiniteRepeatable(tween((DRIFT_MS / speed).toInt()), RepeatMode.Reverse), label = "drift").value else 0f
    val blurred = if (Build.VERSION.SDK_INT >= 31) Modifier.blur(BLUR, BlurredEdgeTreatment.Rectangle) else Modifier
    Box(modifier.fillMaxSize().background(colors.dominant)) {
        if (data != null) {
            val request = remember(data) {
                ImageRequest.Builder(context).data(data).size(96).decoderFactory(BitmapFactoryDecoder.Factory()).build()
            }
            Box(Modifier.fillMaxSize().then(blurred)) {
                // Two copies of the cover turning slowly in opposite directions: the colours flow.
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = vivid,
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        scaleX = 1.7f
                        scaleY = 1.7f
                        rotationZ = spinA
                        translationX = size.width * 0.08f * drift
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
                        rotationZ = spinB
                        translationY = size.height * 0.06f * drift
                        alpha = 0.55f
                    },
                )
            }
        }
        // A little darker, so the white lyrics always read (Apple's is about this much below the cover).
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = DIM)))
    }
}

private val BLUR = 70.dp
private const val SATURATION = 1.25f
private const val DIM = 0.32f
private const val SPIN_A_MS = 90_000
private const val SPIN_B_MS = 120_000
private const val DRIFT_MS = 23_000

/**
 * Behind a still cover in Sonando the colours flow this much faster than behind the lyrics: in
 * Rubén's recording of Apple Music (15-oct, «Colors») each part of the screen changes colour in a
 * few seconds (green, blue, purple in about 15 s).
 */
const val PLAYER_SPEED = 2.5f
