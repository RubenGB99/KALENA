package com.rubengb.kalena.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora

/**
 * «Blur Focus» (Jorge, 9-dic, his video measured at 30 fps): what goes fades (and blurs, in
 * Galaxy) in ~130 ms; what comes fades in from a blur in ~200 ms, a touch small. Material has it
 * without the blur (Jorge: «también para Material pero sin el blur»). Used for Buscar's title, its
 * suggestions and its results.
 */
object FocusMotion {
    const val OUT_MS = 130
    const val IN_MS = 200
    val BLUR = 10.dp

    /** Whether this style blurs (Galaxy) and whether to move at all («Reducir movimiento»). */
    val blurs: Boolean @Composable get() = Sonora.visual.galaxy && !Sonora.visual.reduceMotion
}

/** The blur part of «Blur Focus», driven by an AnimatedVisibility / AnimatedContent's own transition. */
@Composable
fun Modifier.focusBlur(scope: AnimatedVisibilityScope): Modifier {
    if (!FocusMotion.blurs) return this
    val amount = scope.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) tween(FocusMotion.IN_MS, easing = LinearOutSlowInEasing)
            else tween(FocusMotion.OUT_MS, easing = FastOutLinearInEasing)
        },
        label = "focusBlur",
    ) { if (it == EnterExitState.Visible) 0f else 1f }
    return this.graphicsLayer {
        val r = amount.value * FocusMotion.BLUR.toPx()
        if (r > 0.5f) {
            renderEffect = BlurEffect(r, r, TileMode.Clamp)
            clip = true
        } else {
            renderEffect = null
        }
    }
}

/**
 * Swaps what is shown when [key] changes, with «Blur Focus»: the old goes first, the new comes
 * after. [key] says what is shown (e.g. «results for "cam"»), so each new search focuses in.
 */
@Composable
fun <K> FocusSwap(key: K, modifier: Modifier = Modifier, content: @Composable (K) -> Unit) {
    if (Sonora.visual.reduceMotion) {
        androidx.compose.foundation.layout.Box(modifier) { content(key) }
        return
    }
    AnimatedContent(
        targetState = key,
        modifier = modifier,
        contentAlignment = Alignment.TopStart,
        transitionSpec = {
            (fadeIn(tween(FocusMotion.IN_MS, delayMillis = FocusMotion.OUT_MS / 2, easing = LinearOutSlowInEasing)) +
                scaleIn(tween(FocusMotion.IN_MS, delayMillis = FocusMotion.OUT_MS / 2, easing = LinearOutSlowInEasing), initialScale = 0.98f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)))
                .togetherWith(fadeOut(tween(FocusMotion.OUT_MS, easing = FastOutLinearInEasing)))
        },
        label = "focusSwap",
    ) { k ->
        androidx.compose.foundation.layout.Box(Modifier.focusBlur(this)) { content(k) }
    }
}
