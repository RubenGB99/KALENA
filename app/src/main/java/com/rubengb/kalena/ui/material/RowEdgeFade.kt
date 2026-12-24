package com.rubengb.kalena.ui.material

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** How far the player is open beside the page (tablet, Material): 0 closed, 1 open. */
val LocalPlayerBeside = staticCompositionLocalOf<() -> Float> { { 0f } }

/** Tried in the captures (RowFadeShots). */
internal object RowFade {
    var width = 144.dp
    var curve: (Float) -> Float = ::soft

    /**
     * What is left of the picture at [t] of the fade (0 where it begins, 1 at the edge). A straight
     * line shows where it begins and still ends in a cut; this one leaves flat, falls in the middle
     * and arrives flat (Perlin's smootherstep), so neither end can be seen.
     */
    fun soft(t: Float): Float { val x = t.coerceIn(0f, 1f); return 1f - x * x * x * (x * (x * 6f - 15f) + 10f) }
    private const val STEPS = 16
    fun stops(): Array<Pair<Float, Color>> = Array(STEPS + 1) { i -> (i / STEPS.toFloat()).let { t -> t to Color.Black.copy(alpha = curve(t)) } }
}

/**
 * 3.12.5: beside the player, a row that slides fades out softly over its last stretch instead of being cut (Rubén,
 * 22-dic: «que no se vea un corte brusco», «queda mejor el fundido largo»). Only the rows: a
 * page's lists end at their margin, and fading the whole page dimmed their ⋮ and hearts. At the
 * row's end there is nothing more to the right, so its last card shows whole ([left]: px still to slide).
 */
@Composable
fun Modifier.rowEdgeFade(left: () -> Float): Modifier {
    val open = LocalPlayerBeside.current
    val stops = androidx.compose.runtime.remember { RowFade.stops() }
    return graphicsLayer { compositingStrategy = if (open() > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
        .drawWithContent {
            drawContent()
            val w = minOf(RowFade.width.toPx(), left()) * open()
            if (w > 0f) drawRect(
                Brush.horizontalGradient(*stops, startX = size.width - w, endX = size.width),
                blendMode = BlendMode.DstIn,
            )
        }
}

/** [LazyRow] with [rowEdgeFade]. */
@Composable
fun FadingRow(modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(), horizontalArrangement: Arrangement.Horizontal = Arrangement.Start, content: LazyListScope.() -> Unit) {
    val state = rememberLazyListState()
    LazyRow(
        modifier.rowEdgeFade {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            when {
                last == null || !state.canScrollForward -> 0f
                last.index < info.totalItemsCount - 1 -> Float.MAX_VALUE
                else -> (last.offset + last.size + info.afterContentPadding - info.viewportEndOffset).toFloat().coerceAtLeast(0f)
            }
        },
        state = state, contentPadding = contentPadding, horizontalArrangement = horizontalArrangement, content = content,
    )
}

/** A short fade at the edge a row of chips goes on past, always (not only beside the player): cut there, a chip read as a fault. */
@Composable
internal fun Modifier.rowFade(list: androidx.compose.foundation.lazy.LazyListState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val w = 40.dp.toPx()
        if (list.canScrollForward) drawRect(Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = size.width - w, endX = size.width), blendMode = BlendMode.DstIn)
        if (list.canScrollBackward) drawRect(Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = 0f, endX = w), blendMode = BlendMode.DstIn)
    }

/** A plain row's horizontalScroll, with [rowEdgeFade] (3.12.5). */
@Composable
fun Modifier.fadingScroll(): Modifier {
    val state = androidx.compose.foundation.rememberScrollState()
    return rowEdgeFade { (state.maxValue - state.value).toFloat().coerceAtLeast(0f) }.horizontalScroll(state)
}
