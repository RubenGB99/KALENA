package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.ui.DragOrder
import kotlin.math.roundToInt

/*
 * How things move in Material's window for a PC (Rubén, 29-dic: animations of their own, not the
 * phone's). With a mouse everything answers at once: short (90 to 320 ms), from where the pointer is,
 * and nothing waits for them. «Reducir movimiento» takes them all away.
 */

/** Quick to leave and soft to arrive. */
internal val Arrive = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** A song's cover that changes softly: the one there was stays until the next is read, and one goes into the other. */
@Composable
internal fun SoftCover(app: AppState, art: Art?, size: Int, modifier: Modifier, shape: Shape, description: String? = null, small: Int = size) {
    fun here(a: Art?): ImageBitmap? = a?.let { app.images.cached(it, size) ?: app.images.cached(it, small) }
    var now by remember { mutableStateOf(here(art)) }
    var nowOf by remember { mutableStateOf(art) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    val seen = remember { Animatable(1f) }
    val calm = app.look.reduceMotion
    LaunchedEffect(art, size) {
        // Cut half way by the song after: it stays on the cover that was coming in until the next is read.
        before = null
        seen.snapTo(1f)
        suspend fun put(b: ImageBitmap?) {
            if (b === now) return
            // The same picture, sharper: no fade.
            val same = nowOf == art
            before = if (same || calm) null else now
            now = b
            nowOf = art
            if (!same && !calm) { seen.snapTo(0f); seen.animateTo(1f, tween(220)); before = null }
        }
        if (art == null) put(null)
        else {
            val ready = app.images.cached(art, size)
            if (ready == null && nowOf != art) app.images.cached(art, small)?.let { put(it) }
            put(ready ?: app.images.load(art, size) ?: here(art))
        }
    }
    val back = S.surfaceContainerHighest
    Box(modifier.clip(shape).background(back).then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier), contentAlignment = Alignment.Center) {
        before?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        val b = now
        if (b != null) Image(b, null, Modifier.fillMaxSize().graphicsLayer { alpha = if (before != null) seen.value else 1f }, contentScale = ContentScale.Crop)
        else I(Icons.Rounded.MusicNote, 20)
    }
}

/** What opens over the window: it comes from a little smaller and goes in a blink, with what it said until it is gone. */
@Composable
internal fun <T : Any> Over(app: AppState, value: T?, content: @Composable (T) -> Unit) {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    val calm = app.look.reduceMotion
    AnimatedVisibility(value != null, enter = fadeIn(tween(if (calm) 0 else 110)), exit = fadeOut(tween(if (calm) 0 else 90))) {
        last?.let { content(it) }
        // Going away it hears nothing more: a second click does not do it twice.
        if (value == null) Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() } } })
    }
}

/** The card itself grows to its size from [from] (a menu, from the corner by the pointer). */
@Composable
internal fun Modifier.grow(app: AppState, from: TransformOrigin = TransformOrigin.Center): Modifier {
    if (app.look.reduceMotion) return this
    val g = remember { Animatable(0.94f) }
    LaunchedEffect(Unit) { g.animateTo(1f, tween(160, easing = Arrive)) }
    return graphicsLayer { scaleX = g.value; scaleY = g.value; transformOrigin = from }
}

/** A row that goes to its new place when the list is ordered or a song goes out. */
@Composable
internal fun LazyItemScope.placed(app: AppState, dragged: Boolean): Modifier =
    if (app.look.reduceMotion || dragged) Modifier else Modifier.animateItem(fadeInSpec = null, placementSpec = tween(240, easing = Arrive), fadeOutSpec = null)

/**
 * While a row is dragged: near the top or the foot the list goes on, and the row stays under the
 * mouse; and the list does not run after the row when it was the first in sight.
 */
@Composable
internal fun <K : Any> DragScroll(drag: DragOrder<K>, list: LazyListState, top: Float = 0f, place: () -> Rect?) {
    // By the places the list gives, not where the rows are seen on their way to them; past an end, the row at the end.
    remember(drag, list) {
        drag.under = { p ->
            place()?.let { r ->
                val y = p.y.coerceIn(r.top + top + 2f, r.bottom - 2f) - r.top
                val rows = list.layoutInfo.visibleItemsInfo.filter { it.key in drag.items }
                val first = rows.firstOrNull()?.let { drag.items.indexOf(it.key) } ?: 0
                // (Moved and not laid out again yet: those places are the old ones.)
                @Suppress("UNCHECKED_CAST")
                if (rows.withIndex().any { (i, x) -> drag.items.getOrNull(first + i) != x.key }) null
                else rows.firstOrNull { y >= it.offset && y < it.offset + it.size }?.key as K?
            }
        }
    }
    val items = drag.items
    val dragging = drag.dragging != null
    remember(items) { if (dragging) list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset); items }
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    LaunchedEffect(dragging) {
        if (!dragging) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val r = place() ?: continue
            val y = drag.at.y
            val by = when { y < r.top + top + edge -> -((r.top + top + edge - y) / edge).coerceAtMost(1f); y > r.bottom - edge -> ((y - r.bottom + edge) / edge).coerceAtMost(1f); else -> 0f }
            if (by != 0f) { list.scrollBy(by * edge * 0.25f); drag.drag(Offset.Zero) }
        }
    }
}

// ------------------------------------------------------------- Arrastrar a una playlist

/** Songs carried by the mouse to a playlist of the menu; [over]: the one under it. */
internal class Carry(val songs: List<Song>) {
    var at by mutableStateOf(Offset.Zero)
    var over by mutableStateOf<String?>(null)
}

/** What is carried, by the pointer. */
@Composable
internal fun Carried(app: AppState) {
    val c = app.pc.carry ?: return
    val name = app.pc.playlists?.firstOrNull { it.id == c.over }?.name
    Box(Modifier.offset { IntOffset(c.at.x.roundToInt() + 14.dp.roundToPx(), c.at.y.roundToInt() + 10.dp.roundToPx()) }.shadow(14.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp)).background(if (name != null) S.primary else S.surfaceContainerHighest)) {
        Row(Modifier.height(34.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val ink = if (name != null) S.onPrimary else S.onSurface
            I(if (name != null) Icons.AutoMirrored.Rounded.PlaylistAdd else Icons.Rounded.MusicNote, 16, ink); Spacer(Modifier.width(8.dp))
            T(if (name != null) "Añadir a «$name»" else c.songs.singleOrNull()?.title ?: countText(c.songs.size), 13, FontWeight.SemiBold, ink)
        }
    }
}

// ----------------------------------------------------------------- Bordes que se arrastran

private val Sides = PointerIcon(java.awt.Cursor(java.awt.Cursor.E_RESIZE_CURSOR))

/** The gap between two parts, dragged to give one more room; a double click leaves it as it came. */
@Composable
internal fun Edge(label: String, onMove: (dp: Float) -> Unit, onDone: () -> Unit, onReset: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    var pulling by remember { mutableStateOf(false) }
    val move by rememberUpdatedState(onMove); val done by rememberUpdatedState(onDone); val reset by rememberUpdatedState(onReset)
    var place by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    Box(
        Modifier.width(8.dp).fillMaxHeight().onGloballyPositioned { place = it }.hoverable(source).pointerHoverIcon(Sides).semantics { contentDescription = label }.pointerInput(Unit) {
            var before = 0L
            awaitEachGesture {
                val down = awaitFirstDown(); down.consume()
                if (down.uptimeMillis - before < 400) { before = 0; reset(); done(); return@awaitEachGesture }
                before = down.uptimeMillis
                pulling = true
                // Measured in the window: the edge itself moves with the drag.
                var x = place?.localToWindow(down.position)?.x ?: return@awaitEachGesture
                try {
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull() ?: break
                        if (!c.pressed) break
                        c.consume()
                        val to = place?.takeIf { it.isAttached }?.localToWindow(c.position)?.x ?: break
                        if (to != x) { before = 0; move((to - x) / density); x = to }
                    }
                } finally { pulling = false; done() }
            }
        },
        contentAlignment = Alignment.Center,
    ) { Box(Modifier.width(2.dp).fillMaxHeight().padding(vertical = 14.dp).background(if (pulling) S.primary else if (hover) S.onSurface.copy(alpha = 0.25f) else Color.Transparent, RoundedCornerShape(1.dp))) }
}
