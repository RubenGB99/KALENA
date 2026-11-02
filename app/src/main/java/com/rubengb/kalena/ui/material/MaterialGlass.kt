package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.LocalHazeState
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur

/**
 * The floating bar and mini-player of style Material: what is behind them blurred and tinted with
 * the scheme's container colour, as the prototype (backdrop-filter: blur(24px) saturate(1.5),
 * over surface-container at about three quarters). No glass edge or highlight: Material's
 * surfaces are flat. Where blur is not possible, the same colour solid.
 */
@Composable
fun Modifier.materialGlass(shape: Shape, elevation: Dp = 6.dp): Modifier {
    val tint = MaterialTheme.colorScheme.surfaceContainer
    val surface = MaterialTheme.colorScheme.surface
    val state = LocalHazeState.current
    val shadowed = if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)) else Modifier
    val backdrop = if (state != null) Modifier.hazeBlur(
        HazeInput.Sources(state),
        style = HazeBlurStyle {
            backgroundColor(surface)
            colorEffects(listOf(HazeColorEffect.tint(tint.copy(alpha = 0.74f))))
            blurRadius(24.dp)
            noiseFactor(0f)
            fallbackColorEffect(HazeColorEffect.tint(tint.copy(alpha = 0.96f)))
        },
    ) else Modifier.background(tint.copy(alpha = 0.96f))
    return this.then(shadowed).clip(shape).then(backdrop)
}
