package com.rubengb.kalena.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import com.rubengb.kalena.ui.navigation.LocalAppContainer

/**
 * 3.8.10 (Rubén, 21-dic: «Mantener siguiente/anterior», as in Apple Music): held, the «next» (or
 * «previous») button goes forward (back) through the song instead of changing it: every 250 ms
 * 1,5 s (6×), past 2 s of holding 3 s (12×); one soft vibration when it starts. Let go, it plays on
 * from there and the button does nothing (its tap is not counted). A tap is still a tap.
 * Whole songs only (not a radio station, which has no time to go through).
 */
fun Modifier.holdToScrub(forward: Boolean, enabled: Boolean = true): Modifier = if (!enabled) this else composed {
    val player = LocalAppContainer.current.player
    holdToRepeat(enabled) { held ->
        val length = player.state.value.durationMs
        // Nothing to go through (a station, a length not known yet).
        if (length <= 0L) return@holdToRepeat
        val step = if (held > 2_000L) 3_000L else 1_500L
        val now = player.currentPositionNow()
        val to = if (forward) (now + step).coerceAtMost((length - 1_000L).coerceAtLeast(0L)) else (now - step).coerceAtLeast(0L)
        player.seekTo(to)
    }
}

/**
 * Held past the long-press time without moving (one soft vibration), [onTick] every [everyMs] with
 * how long it has been held, until let go; then nothing else of that touch reaches what is under it
 * (no tap). A quick tap, or a finger that moves away first (a drag), passes through untouched.
 * Timed by the touch's own clock: a resting finger keeps sending small moves (every 8-16 ms on a
 * real screen), which must not hold the ticks back (the review of 21-dic).
 */
fun Modifier.holdToRepeat(enabled: Boolean = true, everyMs: Long = 250L, onTick: (heldMs: Long) -> Unit): Modifier = if (!enabled) this else composed {
    val haptic = LocalHapticFeedback.current
    val tick = rememberUpdatedState(onTick)
    pointerInput(everyMs) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val longPress = viewConfiguration.longPressTimeoutMillis
            val slop = viewConfiguration.touchSlop
            // Until the long-press time: let go (a tap) or moved past the slop (a drag): not ours.
            var started = down.uptimeMillis + longPress
            val held = withTimeoutOrNull(longPress) {
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val c = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!c.pressed || c.isConsumed) return@withTimeoutOrNull false
                    if ((c.position - down.position).getDistance() > slop) return@withTimeoutOrNull false
                    if (c.uptimeMillis >= started) { started = c.uptimeMillis; return@withTimeoutOrNull true }
                }
                @Suppress("UNREACHABLE_CODE") false
            } ?: true
            if (!held) return@awaitEachGesture
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            var heldMs = 0L
            var nextTick = started + everyMs
            var clock = started
            while (true) {
                val event = withTimeoutOrNull((nextTick - clock).coerceAtLeast(1L)) { awaitPointerEvent(PointerEventPass.Initial) }
                if (event == null) {
                    clock = nextTick
                } else {
                    // Everything of this touch is ours now: the button under it does not count a tap.
                    event.changes.forEach { it.consume() }
                    clock = maxOf(clock, event.changes.maxOf { it.uptimeMillis })
                    if (event.changes.none { it.pressed }) break
                }
                while (clock >= nextTick) { heldMs += everyMs; tick.value(heldMs); nextTick += everyMs }
            }
        }
    }
}
