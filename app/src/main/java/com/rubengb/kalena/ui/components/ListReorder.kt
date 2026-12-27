package com.rubengb.kalena.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Moving the rows of a list by hand (Jorge's note of 16-oct, point 7): take a row's handle, drag
 * it, and the others make room as it passes over them ([onMove] with the keys of the dragged row
 * and the one whose place it takes). [onEnd] when it is let go. Near the top or bottom edge the
 * list goes on by itself, faster the nearer, for as long as the finger stays there.
 *
 * 3.16.5 (Rubén, 26-dic: «va bugueada al mover canciones, me gustaría que se comportara como la de
 * Apple Music»): what is kept is where the row is on screen ([top]), not how far it is from its
 * place, and it is drawn there from wherever the list has it at that moment ([draggedRow]). Before,
 * the distance was corrected by hand at every swap and scroll, and any other change of the list (a
 * heading between two rows, the first row on screen, the song changing) took it off the finger.
 */
class ListReorder internal constructor(
    private val state: LazyListState,
    private val scope: CoroutineScope,
    /** Pixels in a dp. */
    private val density: Float,
    private val onMove: (from: Any, to: Any) -> Unit,
    private val onEnd: () -> Unit,
    private val canMoveOver: (Any) -> Boolean,
    private val calm: () -> Boolean,
    private val moreBeyond: (key: Any, up: Boolean) -> Boolean,
    /** The rows the list goes past at its edges: more than the ones the held row may change place with. */
    private val passes: (Any) -> Boolean,
    /** The row held goes wherever the finger does, out of the list too (it is drawn over all by whoever shows it). */
    private val free: Boolean,
) {
    var dragging by mutableStateOf<Any?>(null)
        private set
    /** The row let go, on its way to its place. */
    private var settling by mutableStateOf<Any?>(null)
    /** Its way there, 0 (where it was let go) – 1. */
    private val settle = Animatable(0f)
    /** Where the row held is drawn, from the list's top. */
    internal var top by mutableFloatStateOf(0f)
        private set
    private var from = 0f
    private var running: Job? = null
    /** A tick each time it takes another's place. */
    internal var onSwap: () -> Unit = {}

    // After a swap, the list on screen still shows the old order until it is laid out again. A
    // second look before that saw the old places and swapped the two back (Jorge's video of 9-nov).
    // Until the row shows in its new place (or [SETTLE_NS] pass, if the list did not take it) no other.
    private var waitIndex = -1
    private var waitSince = 0L
    /** The height of the row held, for when its place is out of sight. */
    private var size = 0
    private var waitFrames = 0
    /** Its place in the list the last time it was in sight. */
    private var seenAt = 0
    /** Taken away from the edge once: from then on, any edge makes the list go on. */
    private var roamed = false

    /** The row held has really been moved (not just its handle touched). */
    var carried by mutableStateOf(false)
        private set

    /** The row in the hand, or on its way to its place. */
    val lifted: Any? get() = dragging ?: settling

    /** Let go and still far from its place: its card stays, or its words cross those it goes over. */
    val travelling: Boolean by androidx.compose.runtime.derivedStateOf { settling != null && settle.value < 0.7f }

    /** Where the row lifted is drawn now, from the list's top, for who draws it over the list. */
    fun liftedTop(): Float {
        // (Already home, not yet taken off the screen: it stays where it was, not at the top.)
        val key = lifted ?: return lastTop
        val info = state.layoutInfo
        // (Its place out of sight: just beyond the edge it is on.)
        val rest = rest(key) ?: if (seenAt < (info.visibleItemsInfo.firstOrNull()?.index ?: 0)) -2f * size else (info.viewportSize.height + size).toFloat()
        return drawnAt(key, rest).also { lastTop = it }
    }
    private var lastTop = 0f

    internal val drawnApart get() = free

    /** What keeps the held row alive with its place out of sight. */
    internal var pin: androidx.compose.ui.layout.PinnableContainer.PinnedHandle? = null

    /** Held, or on its way to its place: drawn over the others and not animated by the list. */
    fun isLifted(key: Any): Boolean = dragging == key || settling == key

    /** Where the row [key] is drawn, its own place in the list being [rest]. */
    internal fun drawnAt(key: Any, rest: Float, height: Int = 0): Float = when (key) {
        // Always whole in the list, even with the finger past its edge.
        dragging -> inSight(top, height)
        settling -> top + (rest - top) * settle.value
        else -> rest
    }

    private fun inSight(y: Float, height: Int): Float = if (free) y else
        y.coerceIn(0f, (state.layoutInfo.viewportSize.height - height).toFloat().coerceAtLeast(0f))

    private fun rest(key: Any): Float? =
        state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.let { (it.offset - state.layoutInfo.viewportStartOffset).toFloat() }

    /** One at a time: a second finger on another handle does nothing. */
    internal fun start(key: Any) {
        if (dragging != null) return
        val place = rest(key) ?: run { pin?.release(); pin = null; return }
        top = drawnAt(key, place)
        from = top
        state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.let { size = it.size; seenAt = it.index }
        settling = null
        dragging = key
        waitIndex = -1
        roamed = false
        running?.cancel()
        running = null
    }

    /**
     * Frame by frame only while there is something to do with the finger still: the list going on at an
     * edge, or a swap waiting to be laid out. Otherwise the finger's own moves are enough.
     */
    private fun keepGoing() {
        if (running?.isActive == true || (edgeSpeed() == 0f && waitIndex < 0 && !lost())) return
        running = scope.launch {
            var last = 0L
            var quiet = 0
            while (dragging != null && quiet < QUIET_FRAMES) withFrameNanos { now ->
                val passed = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                if (waitIndex >= 0) waitFrames++
                // Never with a swap still to be laid out (3.16.6, Rubén's video of 26-dic, 21:05: «se queda
                // atascado a veces»): scrolling made the list measure itself in its old order, hold on to
                // the row that was giving way and leave the held one's place off the screen; from there on
                // nothing found it, and all stood still.
                val speed = if (waiting()) 0f else edgeSpeed()
                val moved = if (speed != 0f) state.dispatchRawDelta(upToTheEnd(speed * passed)) else 0f
                follow()
                if (moved == 0f && waitIndex < 0 && !lost()) quiet++ else quiet = 0
            }
        }
    }

    internal fun drag(key: Any, amount: Float) {
        if (dragging != key) return
        top += amount
        if (kotlin.math.abs(top - from) > START * density) carried = true
        follow()
        keepGoing()
    }

    /** How fast the list goes on by itself (px a second) with the row held near an edge; 0 elsewhere. */
    private fun edgeSpeed(): Float {
        val key = dragging ?: return 0f
        val info = state.layoutInfo
        val rows = info.visibleItemsInfo
        val zone = EDGE * density
        val height = info.viewportEndOffset - info.viewportStartOffset - info.afterContentPadding
        val up = (zone - top) / zone
        val down = (top + size - (height - zone)) / zone
        val near = maxOf(up, down).coerceIn(0f, 1f)
        val back = up > down
        // Only towards where the finger went: a row picked up beside the edge stays still.
        // (Back at the same height after going elsewhere, it does go on: it looked stuck.)
        if (near == 0f) { if (carried) roamed = true; return 0f }
        if (!roamed && (if (back) top > from - START * density else top < from + START * density)) return 0f
        // And only while there is somewhere to leave it that way.
        val shown = rows.filter { it.key == key || passes(it.key) }
        val last = (if (back) shown.firstOrNull() else shown.lastOrNull()) ?: return 0f
        if (!moreBeyond(last.key, back)) {
            if (if (back) last.offset >= info.viewportStartOffset else last.offset + last.size <= info.viewportEndOffset - info.afterContentPadding) return 0f
        } else if (rows.count { if (back) it.index < last.index else it.index > last.index } > 1) return 0f
        return (if (back) -1f else 1f) * density * (SLOW + (FAST - SLOW) * near * near)
    }

    /** [step], cut where the first (or last) place it may take is whole in sight: beyond it there is nothing to see. */
    private fun upToTheEnd(step: Float): Float {
        val info = state.layoutInfo
        val up = step < 0f
        val rows = info.visibleItemsInfo.filter { it.key == dragging || passes(it.key) }
        val end = (if (up) rows.firstOrNull() else rows.lastOrNull())?.takeIf { !moreBeyond(it.key, up) } ?: return step
        return if (up) maxOf(step, (end.offset - info.viewportStartOffset).toFloat().coerceAtMost(0f))
        else minOf(step, (end.offset + end.size - (info.viewportEndOffset - info.afterContentPadding)).toFloat().coerceAtLeast(0f))
    }

    /** Takes the place of a row once it covers more than half of it ([reorderTarget]). */
    private fun follow() {
        val key = dragging ?: return
        val info = state.layoutInfo
        val items = info.visibleItemsInfo
        if (waiting()) return
        val me = items.firstOrNull { it.key == key } ?: return bringBack(key)
        size = me.size
        seenAt = me.index
        val rows = items.filter { it.key == key || canMoveOver(it.key) }.map { ReorderRow(it.key, it.index, it.offset, it.size) }
        val target = items.firstOrNull { it.key == reorderTarget(rows, key, top + info.viewportStartOffset - me.offset) } ?: return
        // The list keeps its first row in place, wherever it goes: with that row moving, all the
        // others ran after it. Told to stay where it is.
        val first = state.firstVisibleItemIndex
        val scrolled = state.firstVisibleItemScrollOffset
        onMove(key, target.key)
        if (first in minOf(me.index, target.index)..maxOf(me.index, target.index)) state.requestScrollToItem(first, scrolled)
        onSwap()
        waitIndex = me.index
        waitSince = System.nanoTime()
        waitFrames = 0
    }

    /** Its place out of sight with others it could take in sight (alone past its own, it is where it has to be). */
    private fun lost() = !inPlace() && state.layoutInfo.visibleItemsInfo.any { canMoveOver(it.key) }

    private fun inPlace() = state.layoutInfo.visibleItemsInfo.any { it.key == dragging }

    /** Whether the last swap is still to be laid out. */
    private fun waiting(): Boolean {
        if (waitIndex < 0) return false
        val at = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == dragging }?.index
        if ((at == waitIndex || at == null) && (System.nanoTime() - waitSince < SETTLE_NS || waitFrames < 3)) return true
        waitIndex = -1
        return false
    }

    /** Its place went out of sight (whatever the reason): it takes the one of the row it is over. */
    private fun bringBack(key: Any) {
        val info = state.layoutInfo
        val centre = top + info.viewportStartOffset + size / 2f
        // (Not the first on screen: the list holds on to it, and taking its place would leave this one above;
        // nor the last, behind which it may not be seen. Only if there is no other.)
        val rows = info.visibleItemsInfo
        fun List<androidx.compose.foundation.lazy.LazyListItemInfo>.free() = filter { canMoveOver(it.key) }
        val near = rows.drop(1).dropLast(1).free().ifEmpty { rows.drop(1).free() }.ifEmpty { rows.free() }
        val over = near.minByOrNull { kotlin.math.abs(it.offset + it.size / 2f - centre) } ?: return
        if (over.index == state.firstVisibleItemIndex) state.requestScrollToItem(over.index, 0)
        onMove(key, over.key)
        waitIndex = Int.MAX_VALUE
        waitSince = System.nanoTime()
        waitFrames = 0
    }

    internal fun end(key: Any) {
        if (dragging != key) return
        running?.cancel()
        // (Let go with its place still lost: it stays where the finger leaves it.)
        if (lost()) bringBack(key)
        state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.let { top = inSight(top, it.size) }
        settling = key
        dragging = null
        val held = pin
        pin = null
        carried = false
        onEnd()
        running = scope.launch {
            try {
                settle.snapTo(0f)
                if (!calm()) settle.animateTo(1f, spring(dampingRatio = 1f, stiffness = 520f))
                settling = null
            } finally { held?.release() }
        }
    }

    private companion object {
        /** Dp from an edge where the list starts going on by itself. */
        const val EDGE = 56f
        /** Dp the finger has to go towards it first. */
        const val START = 8f
        /** Dp a second, just inside [EDGE] and at the edge itself. */
        const val SLOW = 90f
        const val FAST = 900f
        const val SETTLE_NS = 200_000_000L
        /** Frames with nothing to do before it stops asking. */
        const val QUIET_FRAMES = 20
    }
}

/** A row on screen, for [reorderTarget]. */
internal data class ReorderRow(val key: Any, val index: Int, val offset: Int, val size: Int)

/** How much of a row has to be covered to take its place: a little over half, so that a tremble of the finger does not swap them back. */
private const val COVERED = 0.6f

/**
 * The row the dragged one [key] (moved [offset] from its place) takes the place of, among [rows]
 * it may move over: one it covers more than half of ([COVERED]), the furthest if several; null if none.
 *
 * (21-oct: taken at its edge, the slightest tremble swapped them back. Until 3.16.5 it had to pass
 * its middle with its own, a whole row of finger: the others were late.)
 */
internal fun reorderTarget(rows: List<ReorderRow>, key: Any, offset: Float): Any? {
    val me = rows.firstOrNull { it.key == key } ?: return null
    val start = me.offset + offset
    val end = start + me.size
    val passed = rows.filter {
        it.key != key && when {
            it.index > me.index -> end > it.offset + it.size * COVERED
            it.index < me.index -> start < it.offset + it.size * (1f - COVERED)
            else -> false
        }
    }
    return (if (offset > 0) passed.maxByOrNull { it.index }?.takeIf { it.index > me.index } else passed.minByOrNull { it.index }?.takeIf { it.index < me.index })?.key
}

@Composable
fun rememberListReorder(
    state: LazyListState,
    onMove: (from: Any, to: Any) -> Unit,
    onEnd: () -> Unit,
    canMoveOver: (Any) -> Boolean = { true },
    /** Whether there are more places for a row up (or down) from where it is: at the last one the list stays. */
    moreBeyond: (key: Any, up: Boolean) -> Boolean = { _, _ -> true },
    /** The rows the list goes past at its edges, if more than those. */
    passes: (Any) -> Boolean = canMoveOver,
    free: Boolean = false,
): ListReorder {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val move by rememberUpdatedState(onMove)
    val end by rememberUpdatedState(onEnd)
    val over by rememberUpdatedState(canMoveOver)
    val more by rememberUpdatedState(moreBeyond)
    val past by rememberUpdatedState(passes)
    val calm by rememberUpdatedState(com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion)
    val haptics = rememberUpdatedState(LocalHapticFeedback.current)
    return remember(state, density, free) {
        ListReorder(state, scope, density, { a, b -> move(a, b) }, { end() }, { over(it) }, { calm }, { k, up -> more(k, up) }, { past(it) }, free)
            .also { it.onSwap = { haptics.value.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) } }
    }
}

/**
 * The row [key], at the root of its place in the list: while held it is drawn under the finger, over
 * the others, and once let go it slides to its place. [shape]: the row's, for its shadow.
 */
fun Modifier.draggedRow(reorder: ListReorder, key: Any, shape: Shape = RectangleShape, shadow: Float = 16f): Modifier {
    val lifted = reorder.isLifted(key)
    // Drawn over the list by whoever shows it: here, only its room.
    if (lifted && reorder.drawnApart) return this.layout { m, c -> m.measure(c).run { layout(width, height) { placeWithLayer(0, 0) { alpha = 0f } } } }
    if (!lifted) return this.zIndex(0f).layout { m, c -> m.measure(c).run { layout(width, height) { placeWithLayer(0, 0) } } }
    return this
        .zIndex(1f)
        .layout { m, c ->
            val row = m.measure(c)
            layout(row.width, row.height) {
                // Read here, its place is always the one of this very frame.
                val rest = coordinates?.let { me -> me.parentLayoutCoordinates?.localPositionOf(me, Offset.Zero)?.y } ?: 0f
                row.placeWithLayer(0, (reorder.drawnAt(key, rest, row.height) - rest).roundToInt()) {
                    shadowElevation = shadow
                    this.shape = shape
                }
            }
        }
}

/**
 * The handle that picks the row [key] up: held, it is dragged; a soft tap when picked up and
 * dropped. [immediate]: it is picked up as soon as it is touched (the queue's ☰, as Apple Music).
 */
@Composable
fun Modifier.reorderHandle(reorder: ListReorder, key: Any, immediate: Boolean = false): Modifier {
    val haptics = LocalHapticFeedback.current
    // Kept alive while it is held, even if the list goes past its place.
    val pinned = rememberUpdatedState(LocalPinnableContainer.current)
    // Its place on screen: the finger is measured there (a row drawn bigger while held shortened its steps).
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    fun PointerInputChange.goneDown(): Float {
        val at = here[0]?.takeIf { it.isAttached } ?: return position.y - previousPosition.y
        return at.localToRoot(position).y - at.localToRoot(previousPosition).y
    }
    return onPlaced { here[0] = it }.pointerInput(reorder, key, immediate) {
        if (immediate) awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            val mine = reorder.dragging == null
            if (mine) reorder.pin = pinned.value?.pin()
            try {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                reorder.start(key)
                drag(down.id) { change ->
                    reorder.drag(key, change.goneDown())
                    change.consume()
                }
                haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
            } finally {
                reorder.end(key)
            }
        } else {
            fun done() = reorder.end(key)
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    if (reorder.dragging == null) reorder.pin = pinned.value?.pin()
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    reorder.start(key)
                },
                onDrag = { change, _ ->
                    reorder.drag(key, change.goneDown())
                    change.consume()
                },
                onDragEnd = {
                    haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    done()
                },
                onDragCancel = { done() },
            )
        }
    }
}
