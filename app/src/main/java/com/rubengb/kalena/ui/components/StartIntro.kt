package com.rubengb.kalena.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.Sonora

/** True once the opening animation has finished in this run of the app. */
object StartIntroState {
    var done by mutableStateOf(false)
}

/**
 * Opening of Kalena (once per launch): the logo appears with a soft zoom and a small turn, the
 * name slides out from behind it, both rest for a moment and the whole mark fades away while
 * growing slightly, revealing the app. With «Reducir movimiento» it is a short fade only.
 * Touches are blocked while it is on screen.
 */
@Composable
fun StartIntro() {
    if (StartIntroState.done) return
    val reduceMotion = Sonora.visual.reduceMotion
    val t = remember { Animatable(0f) }
    var finished by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        t.animateTo(1f, tween(if (reduceMotion) 700 else TOTAL_MS, easing = LinearEasing))
        finished = true
        StartIntroState.done = true
    }
    if (finished) return
    val colors = Sonora.colors
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - phase(t.value, OUT_START, 1f) }
            .background(colors.background)
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .clearAndSetSemantics { contentDescription = "Kalena" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.graphicsLayer {
                // Gentle growth while it fades out.
                val out = phase(t.value, OUT_START, 1f)
                scaleX = 1f + 0.05f * out
                scaleY = 1f + 0.05f * out
            },
        ) {
            ThemedKalenaLogo(
                size = 64.dp,
                modifier = Modifier.graphicsLayer {
                    val p = if (reduceMotion) 1f else phase(t.value, 0f, LOGO_END)
                    alpha = if (reduceMotion) phase(t.value, 0f, 0.4f) else p
                    val s = 0.62f + 0.38f * p
                    scaleX = s
                    scaleY = s
                    rotationZ = -10f * (1f - p)
                },
            )
            // The name slides out from behind the logo.
            Box(Modifier.clipToBounds()) {
                Text(
                    "Kalena",
                    style = TextStyle(fontFamily = KalenaWordmarkFont, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = (-0.5).sp),
                    color = colors.textPrimary,
                    modifier = Modifier.graphicsLayer {
                        val p = if (reduceMotion) phase(t.value, 0f, 0.4f) else phase(t.value, NAME_START, NAME_END)
                        alpha = p
                        translationX = if (reduceMotion) 0f else -size.width * 0.6f * (1f - p)
                    },
                )
            }
        }
    }
}

private const val TOTAL_MS = 1_700
private const val LOGO_END = 0.34f
private const val NAME_START = 0.2f
private const val NAME_END = 0.56f
private const val OUT_START = 0.76f

/** 0 → 1 between [from] and [to] of the whole animation, eased (quick start, soft landing). */
private fun phase(t: Float, from: Float, to: Float): Float =
    KalenaMotion.Decelerate.transform(((t - from) / (to - from)).coerceIn(0f, 1f))
