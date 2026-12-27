package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.LocalHazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** Which of the prototype's frosted surfaces: the bar (and its round buttons) or the mini-player. */
enum class GlassKind { BAR, MINI }

/**
 * The prototype's frosted bar and mini-player (`#nav, #mini, #nav-profile`): what scrolls behind
 * blurred 24 and tinted with the scheme — the bar surface-container-high at 62 %, the mini-player
 * surface-container-highest at 60 % —, a shadow `0 8 24 #00000059`, a 1-px ring of white at 5 %
 * and a 1-px highlight of white at 8 % along the top (`inset 0 1px 0 #ffffff14`). Where blur is
 * not possible, the same colour solid (the prototype's `@supports not` fallback).
 */
@Composable
fun Modifier.materialGlass(shape: Shape, kind: GlassKind = GlassKind.BAR, elevation: Dp = 12.dp): Modifier {
    val scheme = MaterialTheme.colorScheme
    val tint = if (kind == GlassKind.MINI) scheme.surfaceContainerHighest else scheme.surfaceContainerHigh
    val amount = if (kind == GlassKind.MINI) 0.60f else 0.62f
    // Solid since Jorge's list of 8-nov («quitar el cristal esmerilado de las barras inferiores en
    // Material»): the tint at full, without the blur of what scrolls behind.
    val backdrop = Modifier.background(tint)
    val shadowed = if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)) else Modifier
    return this
        .then(shadowed)
        .clip(shape)
        .then(backdrop)
        .drawWithContent {
            drawContent()
            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, 0.5f), Offset(size.width, 0.5f), strokeWidth = 1.dp.toPx())
        }
        .border(1.dp, Color.White.copy(alpha = 0.05f), shape)
}

/**
 * The bottom's pieces (Rubén, 27-dic, «Me gusta la 8»): cards of 24 corners (20 folded), flat, in the
 * grey of Biblioteca's tabs, with no edge drawn; what is chosen and play, 60 × 46 with 17, in the
 * colour of the cover that plays; the mini's cover, whole, with 16 (the card's 24 less its 8 of air).
 */
internal object BarCard {
    val corner = 24.dp
    val foldedCorner = 20.dp
    val pieceW = 60.dp
    val pieceH = 46.dp
    val pieceCorner = 17.dp
    val cover = 52.dp
    val foldedCover = 44.dp
    val coverCorner = 16.dp
    val foldedCoverCorner = 13.dp
}

@Composable
internal fun Modifier.barCard(shape: Shape, elevation: Dp = 10.dp): Modifier = this
    .shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
    .clip(shape)
    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
