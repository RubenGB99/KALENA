package com.rubengb.kalena.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import kotlin.math.max

/** Part of the disc diameter covered by the album cover (the record label). */
private const val LABEL_FRACTION = 0.46f

/**
 * The cover as a vinyl record: a black disc with fine grooves, the album art as the centre
 * label and a spindle hole. Only the record layer rotates ([rotation] is read in the graphics
 * layer, so turning it never recomposes); the light reflection is a separate, fixed layer on
 * top — like the glare of a lamp on a real spinning record.
 */
@Composable
fun VinylRecord(
    artwork: ArtworkRef?,
    tint: Color,
    rotation: () -> Float,
    modifier: Modifier = Modifier,
    shadow: Boolean = true,
) {
    Box(
        modifier
            .then(if (shadow) Modifier.shadow(28.dp, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        // Rotating layer: disc + grooves + label.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation() }
                .drawWithCache {
                    val r = size.minDimension / 2
                    val c = Offset(size.width / 2, size.height / 2)
                    val base = lerp(Color(0xFF0C0C0E), tint, 0.06f)
                    val disc = Brush.radialGradient(
                        0f to lerp(base, Color.White, 0.06f),
                        0.45f to base,
                        1f to lerp(base, Color.Black, 0.35f),
                        center = c,
                        radius = r,
                    )
                    val labelR = r * LABEL_FRACTION
                    val grooveStart = labelR * 1.18f
                    val grooveEnd = r * 0.97f
                    val grooveCount = 46
                    val step = (grooveEnd - grooveStart) / grooveCount
                    val thin = max(1f, r / 420f)
                    onDrawWithContent {
                        drawCircle(disc, r, c)
                        // Fine concentric grooves with slightly varying brightness (subtle).
                        for (i in 0..grooveCount) {
                            val alpha = if (i % 7 == 0) 0.085f else 0.04f
                            drawCircle(Color.White.copy(alpha = alpha), grooveStart + i * step, c, style = Stroke(thin))
                        }
                        // Smooth run-in and run-out areas.
                        drawCircle(Color.Black.copy(alpha = 0.55f), labelR * 1.12f, c)
                        drawCircle(Color.White.copy(alpha = 0.10f), r - thin, c, style = Stroke(thin * 1.5f))
                        drawContent() // the label (album cover)
                        // Spindle hole.
                        drawCircle(Color.Black.copy(alpha = 0.85f), r * 0.028f, c)
                        drawCircle(Color.White.copy(alpha = 0.25f), r * 0.028f, c, style = Stroke(thin))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // The label changes with a soft crossfade while the record keeps turning.
            androidx.compose.animation.Crossfade(
                targetState = artwork,
                animationSpec = com.rubengb.kalena.ui.theme.KalenaMotion.change(com.rubengb.kalena.ui.theme.KalenaMotion.LONG),
                modifier = Modifier.fillMaxWidth(LABEL_FRACTION).aspectRatio(1f),
                label = "vinylLabel",
            ) { ref ->
                Artwork(
                    ref = ref,
                    contentDescription = null,
                    size = ArtSize.MEDIUM,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Fixed reflections: two soft light wedges, as a lamp would draw on the vinyl.
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            val c = Offset(size.width / 2, size.height / 2)
            val sheen = Brush.sweepGradient(
                0.00f to Color.Transparent,
                0.08f to Color.White.copy(alpha = 0.10f),
                0.16f to Color.Transparent,
                0.50f to Color.Transparent,
                0.58f to Color.White.copy(alpha = 0.07f),
                0.66f to Color.Transparent,
                1.00f to Color.Transparent,
                center = c,
            )
            drawCircle(sheen, r, c, blendMode = BlendMode.Screen)
        }
    }
}
