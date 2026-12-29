package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex

/**
 * Placing things by hand (Windows list 3, point 10, as on the phone): a playlist's card or a song
 * is held with the mouse and dragged; the others make room as it passes over them, and it is left
 * where the mouse is let go. [items] is the order as it is now, while dragging too.
 */
class DragOrder<K : Any>(initial: List<K>) {
    var items by mutableStateOf(initial)
        private set
    var dragging by mutableStateOf<K?>(null)
        private set
    private var pointer by mutableStateOf(Offset.Zero)
    private var grab = Offset.Zero
    private var before: List<K> = initial
    /** Where each one is in the window (laid out, before any drag moves it). */
    internal val bounds = mutableStateMapOf<K, Rect>()

    /** A new list from outside (read again): taken unless one is being dragged. */
    fun reset(list: List<K>) {
        if (dragging == null) items = list
    }

    /** Where the mouse is while it drags (the window's pixels). */
    internal val at: Offset get() = pointer
    /** What is under the mouse, when the list says it better than [bounds] (its rows go to their places moving). */
    internal var under: ((Offset) -> K?)? = null

    internal fun start(key: K, at: Offset) {
        val b = bounds[key] ?: return
        before = items
        dragging = key
        grab = at
        pointer = b.topLeft + at
    }

    internal fun drag(delta: Offset) {
        val key = dragging ?: return
        pointer += delta
        val find = under
        val over = (if (find != null) find(pointer)?.takeIf { it != key && it in items } else bounds.entries.firstOrNull { (k, r) -> k != key && k in items && r.contains(pointer) }?.key) ?: return
        val from = items.indexOf(key)
        val to = items.indexOf(over)
        if (from < 0 || to < 0 || from == to) return
        items = items.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Let go: the new order, or null if nothing moved. */
    internal fun end(): List<K>? {
        dragging ?: return null
        dragging = null
        return items.takeIf { it != before }
    }

    internal fun cancel() {
        dragging ?: return
        dragging = null
        items = before
    }

    /** How far [key] is drawn from its place: under the mouse while it is dragged. */
    internal fun offsetOf(key: K): Offset {
        if (key != dragging) return Offset.Zero
        val b = bounds[key] ?: return Offset.Zero
        return pointer - grab - b.topLeft
    }
}

/** [key] of [order] can be dragged ([enabled]); [onDrop] gets the new order when it is let go. */
fun <K : Any> Modifier.dragToOrder(order: DragOrder<K>, key: K, enabled: Boolean, onDrop: (List<K>) -> Unit): Modifier {
    // Where it is laid out is read outside the drag's own move, so the move does not feed back.
    val placed = this.onGloballyPositioned { order.bounds[key] = it.boundsInRoot() }
    if (!enabled) return placed
    return placed
        .zIndex(if (order.dragging == key) 1f else 0f)
        .graphicsLayer {
            val o = order.offsetOf(key)
            translationX = o.x
            translationY = o.y
            if (order.dragging == key) {
                shadowElevation = 24f
                alpha = 0.92f
            }
        }
        .pointerInput(key) {
            detectDragGestures(
                onDragStart = { at -> order.start(key, at) },
                onDragEnd = { order.end()?.let(onDrop) },
                onDragCancel = { order.cancel() },
            ) { change, delta ->
                change.consume()
                order.drag(delta)
            }
        }
}
