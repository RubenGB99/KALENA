package com.rubengb.kalena.ui.components

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Moving the items of a grid by hand: hold one, drag it, and the others make room as it passes
 * over them ([onMove] with the keys of the dragged item and the one it is over). [onEnd] when it
 * is let go. Near the top or bottom edge the grid scrolls on its own.
 */
class GridReorder internal constructor(
    private val state: LazyGridState,
    private val scope: CoroutineScope,
    private val onMove: (from: Any, to: Any) -> Unit,
    private val onEnd: () -> Unit,
    private val canMoveOver: (Any) -> Boolean,
) {
    var dragging by mutableStateOf<Any?>(null)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    private var scrolling: Job? = null

    internal fun start(key: Any) {
        dragging = key
        offset = Offset.Zero
    }

    internal fun drag(amount: Offset) {
        val key = dragging ?: return
        offset += amount
        val items = state.layoutInfo.visibleItemsInfo
        val me = items.firstOrNull { it.key == key } ?: return
        val center = Offset(me.offset.x + me.size.width / 2f, me.offset.y + me.size.height / 2f) + offset
        val target = items.firstOrNull {
            it.key != key && canMoveOver(it.key) &&
                center.x >= it.offset.x && center.x <= it.offset.x + it.size.width &&
                center.y >= it.offset.y && center.y <= it.offset.y + it.size.height
        }
        if (target != null) {
            // It takes the other's place: what is left of the finger's movement stays the same.
            offset += Offset((me.offset.x - target.offset.x).toFloat(), (me.offset.y - target.offset.y).toFloat())
            onMove(key, target.key)
        }
        val top = state.layoutInfo.viewportStartOffset + EDGE
        val bottom = state.layoutInfo.viewportEndOffset - EDGE
        val speed = when {
            center.y < top -> -SCROLL_STEP
            center.y > bottom -> SCROLL_STEP
            else -> 0f
        }
        if (speed != 0f && scrolling?.isActive != true) {
            scrolling = scope.launch {
                val moved = state.scrollBy(speed)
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
        const val EDGE = 140f
        const val SCROLL_STEP = 24f
    }
}

@Composable
fun rememberGridReorder(
    state: LazyGridState,
    onMove: (from: Any, to: Any) -> Unit,
    onEnd: () -> Unit,
    canMoveOver: (Any) -> Boolean = { true },
): GridReorder {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val over by rememberUpdatedState(canMoveOver)
    return remember(state) { GridReorder(state, scope, { a, b -> move(a, b) }, { end() }, { over(it) }) }
}

/**
 * An item that can be held and dragged ([enabled]); while dragged it follows the finger, a little
 * bigger and above the others.
 */
@Composable
fun Modifier.reorderable(reorder: GridReorder, key: Any, enabled: Boolean): Modifier {
    if (!enabled) return this
    val haptics = LocalHapticFeedback.current
    val dragged = reorder.dragging == key
    return this
        .zIndex(if (dragged) 1f else 0f)
        .graphicsLayer {
            if (dragged) {
                translationX = reorder.offset.x
                translationY = reorder.offset.y
                scaleX = 1.05f
                scaleY = 1.05f
                shadowElevation = 24f
            }
        }
        .pointerInput(key) {
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    reorder.start(key)
                },
                onDrag = { change, amount ->
                    change.consume()
                    reorder.drag(amount)
                },
                onDragEnd = { reorder.end() },
                onDragCancel = { reorder.end() },
            )
        }
}
