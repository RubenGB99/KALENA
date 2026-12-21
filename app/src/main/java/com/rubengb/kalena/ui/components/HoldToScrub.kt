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
        val step = if (held > 2_000L) 3_000L else 1_500L
        val now = player.currentPositionNow()
        val length = player.state.value.durationMs
        val to = if (forward) (now + step).coerceAtMost((length - 1_000L).coerceAtLeast(0L)) else (now - step).coerceAtLeast(0L)
        player.seekTo(to)
    }
}

/**
 * Held past the long-press time (one soft vibration), [onTick] every [everyMs] with how long it has
 * been held, until let go; then nothing else of that touch reaches what is under it (no tap). A
 * quick tap passes through untouched.
 */
fun Modifier.holdToRepeat(enabled: Boolean = true, everyMs: Long = 250L, onTick: (heldMs: Long) -> Unit): Modifier = if (!enabled) this else composed {
    val haptic = LocalHapticFeedback.current
    val tick = rememberUpdatedState(onTick)
    pointerInput(everyMs) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val up = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation(PointerEventPass.Initial) }
            if (up != null) return@awaitEachGesture
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            var held = 0L
            while (true) {
                val event = withTimeoutOrNull(everyMs) { awaitPointerEvent(PointerEventPass.Initial) }
                if (event == null) { held += everyMs; tick.value(held); continue }
                // Everything of this touch is ours now: the button under it does not count a tap.
                event.changes.forEach { it.consume() }
                if (event.changes.none { it.pressed }) break
            }
        }
    }
}
