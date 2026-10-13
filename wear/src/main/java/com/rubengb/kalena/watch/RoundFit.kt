package com.rubengb.kalena.watch

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * A list item that gets smaller as it nears the top or the bottom of the round screen, so it is
 * never cut by the edge (Jorge's note of 13-oct: the pills of «Recientes» were), as in Wear OS's
 * own lists: drawn smaller around its centre, the same across and down, until it fits the width
 * the circle leaves at its farthest edge (less [margin] each side).
 */
fun Modifier.fitRound(margin: Dp = 6.dp): Modifier = this then FitRoundElement(margin)

private data class FitRoundElement(val margin: Dp) : ModifierNodeElement<FitRoundNode>() {
    override fun create() = FitRoundNode(margin)
    override fun update(node: FitRoundNode) {
        node.margin = margin
    }
    override fun InspectorInfo.inspectableProperties() {
        name = "fitRound"
    }
}

private class FitRoundNode(var margin: Dp) : Modifier.Node(), DrawModifierNode, GlobalPositionAwareModifierNode {
    // Scrolling moves the item without redrawing it: drawn again whenever it moves.
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) = invalidateDraw()

    override fun ContentDrawScope.draw() {
        val bounds = requireLayoutCoordinates().boundsInRoot()
        val screen = requireLayoutCoordinates().let { c ->
            var root = c
            while (root.parentLayoutCoordinates != null) root = root.parentLayoutCoordinates!!
            root.size
        }
        val sx = roundFitScale(
            top = bounds.top, bottom = bounds.bottom, width = bounds.width,
            screenWidth = screen.width.toFloat(), screenHeight = screen.height.toFloat(), margin = margin.toPx(),
        )
        if (sx >= 1f) {
            drawContent()
        } else {
            // The same in both directions: smaller, never squashed (Jorge's note of 13-oct, night:
            // squeezed only across, the letters and covers were deformed).
            scale(sx, sx, pivot = Offset(size.width / 2f, size.height / 2f)) { this@draw.drawContent() }
        }
    }
}

/**
 * How much narrower (1 = as it is) an item from [top] to [bottom], [width] wide, must be drawn to
 * fit inside a round screen [screenWidth] × [screenHeight] at its edge farthest from the centre.
 */
internal fun roundFitScale(top: Float, bottom: Float, width: Float, screenWidth: Float, screenHeight: Float, margin: Float): Float {
    if (width <= 0f) return 1f
    val r = minOf(screenWidth, screenHeight) / 2f
    val cy = screenHeight / 2f
    val d = maxOf(abs(top - cy), abs(bottom - cy)).coerceAtMost(r)
    val room = 2f * sqrt(r * r - d * d) - 2f * margin
    return (room / width).coerceIn(MIN_SCALE, 1f)
}

/** Never narrower than this (an item at the very edge is mostly off the screen anyway). */
private const val MIN_SCALE = 0.55f
