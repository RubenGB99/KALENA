package com.rubengb.kalena.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Moving the rows of a list by hand (Jorge's note of 16-oct, point 7): hold a row's handle, drag
 * it, and the others make room as it passes over them ([onMove] with the keys of the dragged row
 * and the one it is over). [onEnd] when it is let go. Near the top or bottom edge the list scrolls
 * on its own, for as long as the finger stays there.
 */
class ListReorder internal constructor(
    private val state: LazyListState,
    private val scope: CoroutineScope,
    private val onMove: (from: Any, to: Any) -> Unit,
    private val onEnd: () -> Unit,
    private val canMoveOver: (Any) -> Boolean,
) {
    var dragging by mutableStateOf<Any?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set

    /**
     * The row let go last, while it glides from where the finger left it into its place ([offset]
     * goes back to 0 meanwhile). Rows that follow it use [offsetOf]; [draggedRow] does not.
     */
    var settling by mutableStateOf<Any?>(null)
        private set

    /** «Reducir movimiento»: let go, the row is in its place at once. */
    var calm = false

    private var scrolling: Job? = null
    private var settle: Job? = null
    private var speed = 0f

    /**
     * Where (in the list, px) the place [offset] is counted from: the held row's own place, which
     * changes as it takes others'. The list may lay the rows out in their new order a frame after
     * (Rubén, 27-oct: on the first row passed the song fell back a row for one frame), so the row
     * is drawn against where the list has it now ([offsetOf]), never against where it should be.
     */
    private var place = 0f

    /** How far the row [key] is drawn from where the list has it: held, or gliding back after being let go. */
    fun offsetOf(key: Any): Float {
        if (key != dragging && key != settling) return 0f
        val laid = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset ?: return offset
        return offset + place - laid
    }

    internal fun start(key: Any) {
        settle?.cancel()
        settling = null
        dragging = key
        offset = 0f
        place = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset?.toFloat() ?: 0f
    }

    internal fun drag(amount: Float) {
        if (dragging == null) return
        offset += amount
        follow()
        val me = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == dragging } ?: return
        val centre = place + me.size / 2f + offset
        val top = state.layoutInfo.viewportStartOffset + EDGE
        val bottom = state.layoutInfo.viewportEndOffset - EDGE
        speed = when {
            centre < top -> -SCROLL_STEP
            centre > bottom -> SCROLL_STEP
            else -> 0f
        }
        if (speed != 0f && scrolling?.isActive != true) {
            scrolling = scope.launch {
                while (isActive && speed != 0f && dragging != null) {
                    val moved = state.scrollBy(speed)
                    if (moved == 0f) break
                    offset += moved
                    place -= moved
                    follow()
                    delay(16)
                }
            }
        }
    }

    /**
     * Takes the place of a row once the dragged one's centre passes that row's middle (Rubén,
     * 21-oct: taken at its edge, the swap left the finger right on the border between the two,
     * and the slightest tremble swapped them back; on letting go the song was back where it was).
     * The furthest row passed, if a quick drag passed several.
     */
    private fun follow() {
        val key = dragging ?: return
        val items = state.layoutInfo.visibleItemsInfo
        if (items.none { it.key == key }) return
        // The held row where it is now taken to be (the list may not have laid it out there yet).
        val rows = items.filter { it.key == key || canMoveOver(it.key) }
            .map { ReorderRow(it.key, it.index, if (it.key == key) place.toInt() else it.offset, it.size) }
        val target = items.firstOrNull { it.key == reorderTarget(rows, key, offset) } ?: return
        // What is left of the finger's movement stays the same.
        offset += place - target.offset
        place = target.offset.toFloat()
        onMove(key, target.key)
    }

    internal fun end() {
        val key = dragging ?: return
        speed = 0f
        scrolling?.cancel()
        dragging = null
        onEnd()
        // From where it was let go into its place, in one movement (the offset is never reset
        // first: that made the row jump to its place for a frame, Rubén 27-oct).
        if (calm || offset == 0f) {
            offset = 0f
            return
        }
        settling = key
        settle = scope.launch {
            try {
                androidx.compose.animation.core.animate(offset, 0f, animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = SETTLE_STIFFNESS)) { v, _ -> offset = v }
            } finally {
                if (settling == key) {
                    settling = null
                    offset = 0f
                }
            }
        }
    }

    private companion object {
        const val EDGE = 160f
        const val SCROLL_STEP = 18f

        /** Let go, the row settles without a bounce (as it did before, from MovableRow). */
        const val SETTLE_STIFFNESS = 520f
    }
}

/** A row on screen, for [reorderTarget]. */
internal data class ReorderRow(val key: Any, val index: Int, val offset: Int, val size: Int)

/**
 * The row the dragged one [key] (moved [offset] from its place) takes the place of, among [rows]
 * it may move over: one whose middle its centre has passed, the furthest if several; null if none.
 */
internal fun reorderTarget(rows: List<ReorderRow>, key: Any, offset: Float): Any? {
    val me = rows.firstOrNull { it.key == key } ?: return null
    val centre = me.offset + me.size / 2f + offset
    val passed = rows.filter {
        it.key != key && when {
            it.index > me.index -> centre > it.offset + it.size / 2f
            it.index < me.index -> centre < it.offset + it.size / 2f
            else -> false
        }
    }
    return (if (offset > 0) passed.maxByOrNull { it.index } else passed.minByOrNull { it.index })?.key
}

@Composable
fun rememberListReorder(
    state: LazyListState,
    onMove: (from: Any, to: Any) -> Unit,
    onEnd: () -> Unit,
    canMoveOver: (Any) -> Boolean = { true },
): ListReorder {
    val scope = rememberCoroutineScope()
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val over by rememberUpdatedState(canMoveOver)
    return remember(state) { ListReorder(state, scope, { a, b -> move(a, b) }, { end() }, { over(it) }) }
}

/** The row [key]: while dragged it follows the finger, above the others. */
fun Modifier.draggedRow(reorder: ListReorder, key: Any): Modifier {
    val dragged = reorder.dragging == key
    return this
        .zIndex(if (dragged) 1f else 0f)
        .graphicsLayer {
            if (dragged) {
                translationY = reorder.offset
                shadowElevation = 16f
            }
        }
}

/**
 * The handle that picks the row [key] up: held, it is dragged; a soft tap when picked up and
 * dropped. [immediate]: it moves at once, without holding first (the queue's ☰, as Apple Music).
 */
@Composable
fun Modifier.reorderHandle(
    reorder: ListReorder,
    key: Any,
    immediate: Boolean = false,
    /**
     * Held and let go without moving (only when not [immediate]): what a long press does elsewhere,
     * e.g. the song's options, as iOS's lists (Inmersivo's queue, reform of 27-oct).
     */
    onHold: (() -> Unit)? = null,
): Modifier {
    val haptics = LocalHapticFeedback.current
    if (immediate) return pointerInput(key) {
        detectDragGestures(
            onDragStart = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                reorder.start(key)
            },
            onDrag = { change, amount ->
                change.consume()
                reorder.drag(amount.y)
            },
            onDragEnd = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                reorder.end()
            },
            onDragCancel = { reorder.end() },
        )
    }
    return pointerInput(key, onHold) {
        var moved = false
        detectDragGesturesAfterLongPress(
            onDragStart = {
                moved = false
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                reorder.start(key)
            },
            onDrag = { change, amount ->
                change.consume()
                if (amount.y != 0f) moved = true
                reorder.drag(amount.y)
            },
            onDragEnd = {
                reorder.end()
                if (moved || onHold == null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                else onHold()
            },
            onDragCancel = { reorder.end() },
        )
    }
}
