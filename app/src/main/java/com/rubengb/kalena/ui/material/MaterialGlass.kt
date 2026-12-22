package com.rubengb.kalena.ui.material

import androidx.compose.ui.graphics.asImageBitmap
import com.rubengb.kalena.ui.theme.liquidGlass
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
    // PROPUESTA (22-dic, Rubén: «me refiero a la textura de la barra»): 1 cristal esmerilado de
    // verdad; 2 translúcida sin desenfoque; 3 del color de la portada.
    when (com.rubengb.kalena.ui.navigation.BarTrial.texture) {
        1 -> return this.liquidGlass(shape, elevation = elevation, tint = tint)
        2 -> return this
            .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)) else Modifier)
            .clip(shape).background(tint.copy(alpha = 0.72f)).border(1.dp, Color.White.copy(alpha = 0.10f), shape)
        3 -> return this
            .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)) else Modifier)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(scheme.primaryContainer, androidx.compose.ui.graphics.lerp(scheme.primaryContainer, scheme.surfaceContainerHigh, 0.55f))))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
        // 4: sin cápsula, sobre un degradado del fondo (MainScaffold lo dibuja detrás).
        4 -> if (kind == GlassKind.BAR) return this.clip(shape)
        // 5: contorno: el fondo de la página casi opaco y un borde marcado.
        5 -> return this.clip(shape).background(scheme.background).border(1.5.dp, scheme.outlineVariant, shape)
        // 6: mate con grano fino.
        6 -> {
            val grain = androidx.compose.runtime.remember { grainBrush() }
            return this
                .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)) else Modifier)
                .clip(shape).background(tint).drawWithContent { drawRect(grain, alpha = 0.10f); drawContent() }
                .border(1.dp, Color.White.copy(alpha = 0.05f), shape)
        }
        // 7: satinado: más clara arriba, con brillo y borde que se apaga hacia abajo.
        7 -> return this
            .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.45f)) else Modifier)
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(scheme.surfaceContainerHighest, Color.White, 0.10f), scheme.surfaceContainer)))
            .border(1.dp, androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.02f))), shape)
        // 8: oscura con un toque del color de la canción.
        8 -> return this
            .then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)) else Modifier)
            .clip(shape).background(androidx.compose.ui.graphics.lerp(tint, scheme.primary, 0.14f))
            .border(1.dp, scheme.primary.copy(alpha = 0.18f), shape)
    }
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

/** PROPUESTA: a fine grain (random greys, tiled). */
private fun grainBrush(): androidx.compose.ui.graphics.Brush {
    val n = 96
    val bmp = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    val r = java.util.Random(7)
    for (y in 0 until n) for (x in 0 until n) { val v = r.nextInt(256); bmp.setPixel(x, y, android.graphics.Color.argb(255, v, v, v)) }
    return androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(bmp.asImageBitmap(), androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
}
