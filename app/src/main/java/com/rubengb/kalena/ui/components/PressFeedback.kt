package com.rubengb.kalena.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * How Kalena shows something pressed or held with the finger (Rubén, 13-oct: Android's grey
 * square spreading from the finger looked ugly): it sinks a little and darkens slightly, and on
 * letting go comes back with a soft bounce, as in Apple Music. No patch of colour, so nothing
 * square on round or rounded things. It stays sunk while held. With «Reducir movimiento» it only
 * darkens. Used for every tap in the app (the theme's indication).
 */
data class KalenaPress(val reduceMotion: Boolean) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, reduceMotion)
}

private class PressNode(
    private val source: InteractionSource,
    private val reduceMotion: Boolean,
) : Modifier.Node(), DrawModifierNode {

    private val progress = Animatable(0f)
    private var animation: Job? = null
    private val paint = Paint()

    override fun onAttach() {
        coroutineScope.launch {
            val presses = mutableListOf<PressInteraction.Press>()
            source.interactions.collect { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> presses += interaction
                    is PressInteraction.Release -> presses -= interaction.press
                    is PressInteraction.Cancel -> presses -= interaction.press
                    else -> return@collect
                }
                val pressed = presses.isNotEmpty()
                animation?.cancel()
                animation = coroutineScope.launch {
                    if (pressed) progress.animateTo(1f, tween(PRESS_IN_MS))
                    else progress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 700f))
                    invalidateDraw()
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        // A bounce can go a hair past 0 on the way back: never darker or bigger than at rest.
        val p = progress.value.coerceIn(0f, 1f)
        if (p == 0f) {
            drawContent()
            return
        }
        val s = if (reduceMotion) 1f else 1f - (1f - PRESSED_SCALE) * progress.value.coerceAtMost(1f)
        val content = this
        scale(s, s, pivot = center) {
            paint.alpha = 1f - PRESSED_DIM * p
            drawContext.canvas.saveLayer(Rect(0f, 0f, size.width, size.height), paint)
            content.drawContent()
            drawContext.canvas.restore()
        }
    }

    private companion object {
        /** How much it sinks: enough to feel, not so much that a long row jumps. */
        const val PRESSED_SCALE = 0.96f
        /** How much it darkens (the page shows through a little more). */
        const val PRESSED_DIM = 0.28f
        const val PRESS_IN_MS = 90
    }
}
