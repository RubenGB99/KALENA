package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Trial (25-dic), captures only. */
internal object WholeCoverTrial { var on = false; /** 0: reflection above; 1: the cover at the very top; 2: a plain strip of [tint]. */ var above = 1; var tint = Color.Black }

/**
 * A cover whole and sharp ([side], at [top]) in a space of [w] × [h]: nothing of it is cut, blurred or
 * darkened, wherever its title is. What goes into the page is its own reflection beyond its edges.
 */
@Composable
internal fun WholeCover(side: Dp, top: Dp, w: Dp, h: Dp, bar: Dp, picture: @Composable (Modifier, Boolean) -> Unit) {
    val ground = MaterialTheme.colorScheme.surface; val none = ground.copy(alpha = 0f)
    fun Modifier.at(x: Dp, y: Dp) = layout { m, _ -> val s = side.roundToPx(); val p = m.measure(Constraints.fixed(s, s)); layout(0, 0) { p.place(x.roundToPx(), y.roundToPx()) } }
    // One reflection: continues the cover at its edge and is out of focus a little further on.
    @Composable
    fun Reflection(place: Modifier, x: Float, y: Float, across: Boolean, soft: Dp) = Box(place.graphicsLayer { scaleX = x; scaleY = y }) {
        picture(Modifier.fillMaxSize(), false)
        // (In the picture's own way up: what touches the cover is its foot below, its top above, its right side at the right.)
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            val d = soft.toPx(); val e = 2.dp.toPx()
            drawRect(
                if (across) Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = size.width - d, endX = size.width - e)
                else if (y < 0) Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - d, endY = size.height - e)
                else Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = e, endY = d),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }) { picture(Modifier.fillMaxSize().blur(26.dp), false) }
    }
    Box(Modifier.size(w, h).clipToBounds()) {
        // On a wide screen, what is below mirrors the cover and its right side as one: with no seam between them.
        if (h > top + side) {
            if (w > side) Box(Modifier.layout { m, _ -> val a = side.roundToPx(); val p = m.measure(Constraints.fixed(a * 2, a)); layout(0, 0) { p.place(0, (top + side).roundToPx()) } }.graphicsLayer { scaleY = -1f }) {
                @Composable fun Pair() { picture(Modifier.at(0.dp, 0.dp), false); picture(Modifier.at(side, 0.dp).graphicsLayer { scaleX = -1f }, false) }
                Pair()
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }.drawWithContent {
                    drawContent(); drawRect(Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - 12.dp.toPx(), endY = size.height - 2.dp.toPx()), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                }) { Box(Modifier.fillMaxSize().blur(26.dp)) { Pair() } }
            } else Reflection(Modifier.at(0.dp, top + side), 1f, -1f, false, 12.dp)
        }
        if (top > 0.dp && WholeCoverTrial.above == 0) Box(Modifier.at(0.dp, top - side).graphicsLayer { scaleY = -1f }) { Reflection(Modifier.fillMaxSize(), 1f, 1f, false, 16.dp) }
        if (w > side) Reflection(Modifier.at(side, top), -1f, 1f, true, 10.dp)
        picture(Modifier.at(0.dp, top), true)
        if (top > 0.dp && WholeCoverTrial.above == 2) Box(Modifier.fillMaxSize().drawBehind {
            val t = top.toPx(); val soft = 22.dp.toPx()
            drawRect(Brush.verticalGradient(0f to WholeCoverTrial.tint, t / (t + soft) to WholeCoverTrial.tint, 1f to WholeCoverTrial.tint.copy(alpha = 0f), startY = 0f, endY = t + soft), size = androidx.compose.ui.geometry.Size(size.width, t + soft))
        })
        Box(Modifier.fillMaxSize().drawBehind {
            val foot = (top + side).toPx()
            if (size.height > foot) drawRect(Brush.verticalGradient(0f to none, (if (w > side) 0.12f else 0.55f) to ground.copy(alpha = if (w > side) 0.62f else 0.72f), (if (w > side) 0.8f else 1f) to ground, startY = foot, endY = size.height), topLeft = androidx.compose.ui.geometry.Offset(0f, foot))
            if (w > side) drawRect(Brush.horizontalGradient(0f to none, 0.6f to ground.copy(alpha = 0.75f), 1f to ground, startX = side.toPx(), endX = size.width), topLeft = androidx.compose.ui.geometry.Offset(side.toPx(), 0f))
            if (bar > 0.dp && WholeCoverTrial.above != 2) drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 0.6f to Color.Black.copy(alpha = 0.34f), 1f to Color.Transparent, startY = 0f, endY = (bar + 14.dp).toPx()))
        })
    }
}
