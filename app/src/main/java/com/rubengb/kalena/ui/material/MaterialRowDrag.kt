package com.rubengb.kalena.ui.material

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Moving Material's playlists by hand in Biblioteca (Rubén, 19-nov: «está el orden personalizado
 * pero si mantienes pulsado no se pueden mover como en Galaxy»): with «A mano» chosen, hold a
 * playlist and drag it; the others make room as it passes over them. Material's grid is rows of
 * cells in the page's list (not a grid of its own), so each cell's place on the screen is kept
 * ([place]) and the one under the finger found among them. Near the top or the bottom of the
 * screen the page scrolls on its own. As Galaxy's [com.rubengb.kalena.ui.components.GridReorder].
 */
class MaterialRowDrag internal constructor(
    private val list: LazyListState,
    private val scope: CoroutineScope,
    private val onMove: (from: String, to: String) -> Unit,
    private val onEnd: () -> Unit,
    private val canMoveOver: (String) -> Boolean,
    private val edges: () -> Pair<Float, Float>,
) {
    var dragging by mutableStateOf<String?>(null)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    internal val places = mutableStateMapOf<String, Rect>()
    private var scrolling: Job? = null

    internal fun start(key: String) {
        dragging = key
        offset = Offset.Zero
    }

    internal fun drag(amount: Offset) {
        val key = dragging ?: return
        offset += amount
        val me = places[key] ?: return
        val center = me.center + offset
        val target = places.entries.firstOrNull { (k, r) -> k != key && canMoveOver(k) && r.contains(center) }
        if (target != null) {
            // It takes the other's place: what is left of the finger's movement stays the same.
            offset += me.topLeft - target.value.topLeft
            places[key] = target.value
            onMove(key, target.key)
        }
        val (top, bottom) = edges()
        val speed = when {
            center.y < top -> -SCROLL_STEP
            center.y > bottom -> SCROLL_STEP
            else -> 0f
        }
        if (speed != 0f && scrolling?.isActive != true) {
            scrolling = scope.launch {
                val moved = list.scrollBy(speed)
                // Its place went up with the page: the finger stays where it is.
                places[key]?.let { places[key] = it.translate(0f, -moved) }
                offset += Offset(0f, moved)
            }
        }
    }

    internal fun end() {
        if (dragging == null) return
        dragging = null
        offset = Offset.Zero
        onEnd()
    }

    private companion object {
        const val SCROLL_STEP = 24f
    }
}

@Composable
fun rememberMaterialRowDrag(
    list: LazyListState,
    onMove: (from: String, to: String) -> Unit,
    onEnd: () -> Unit,
    canMoveOver: (String) -> Boolean,
): MaterialRowDrag {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val over by rememberUpdatedState(canMoveOver)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val window = androidx.compose.ui.platform.LocalWindowInfo.current
    return remember(list) {
        MaterialRowDrag(list, scope, { a, b -> move(a, b) }, { end() }, { over(it) }) {
            // Under the tabs at the top; above the mini player and the bar at the bottom.
            with(density) { 220.dp.toPx() } to window.containerSize.height - with(density) { 220.dp.toPx() }
        }
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())

/**
 * A cell that can be dragged ([enabled]): its place kept, raised and following the finger while
 * held. The hold and the drag are read by [materialDragArea] on the whole page, not here: a cell is
 * rebuilt in another row as it passes (Material's rows are by position), which would end a drag
 * held by the cell itself.
 */
@Composable
fun Modifier.materialDraggable(drag: MaterialRowDrag, key: String, enabled: Boolean): Modifier {
    androidx.compose.runtime.DisposableEffect(key, enabled) {
        onDispose { if (drag.dragging != key) drag.places.remove(key) }
    }
    if (!enabled) return this
    val held = drag.dragging == key
    return this
        .onGloballyPositioned { if (drag.dragging != key) drag.places[key] = it.boundsInRoot() }
        .zIndex(if (held) 1f else 0f)
        .graphicsLayer {
            if (held) {
                translationX = drag.offset.x
                translationY = drag.offset.y
                scaleX = 1.05f
                scaleY = 1.05f
                shadowElevation = 24f
            }
        }
}

/**
 * The page that holds [materialDraggable] cells: a long press on one of them (not moving) picks it
 * up, and then the finger drags it — read before the page's own scroll, which does not move then.
 */
@Composable
fun Modifier.materialDragArea(drag: MaterialRowDrag): Modifier {
    val haptics = LocalHapticFeedback.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    return this
        .onGloballyPositioned { origin = it.boundsInRoot().topLeft }
        .pointerInput(drag) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val at = down.position + origin
                val key = drag.places.entries.firstOrNull { it.value.contains(at) }?.key ?: return@awaitEachGesture
                val slop = viewConfiguration.touchSlop
                // The hold: the finger still for the long-press time.
                val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                        if (!c.pressed || (c.position - down.position).getDistance() > slop || c.isConsumed) return@withTimeoutOrNull false
                    }
                    @Suppress("UNREACHABLE_CODE") false
                }
                if (held != null) return@awaitEachGesture
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                drag.start(key)
                try {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { c.consume(); break }
                        val amount = c.position - c.previousPosition
                        c.consume()
                        if (amount != Offset.Zero) drag.drag(amount)
                    }
                } finally {
                    drag.end()
                }
            }
        }
}
