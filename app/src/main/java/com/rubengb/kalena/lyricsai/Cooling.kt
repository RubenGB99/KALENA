package com.rubengb.kalena.lyricsai

import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * Keeps the phone from heating up while the AI works: before each piece of work it asks Android
 * how warm the phone is and, if it is getting hot, waits for it to cool down. The work is exactly
 * the same (same result), it just takes longer when it has to rest.
 */
class Cooling(context: Context, private val onResting: (Boolean) -> Unit = {}) {
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager

    /** True when the phone is warm enough to rest before going on. */
    private fun hot(threshold: Float): Boolean {
        if (Build.VERSION.SDK_INT >= 30) {
            // 1.0 = the point where Android starts slowing the phone down; forecast 10 s ahead.
            val headroom = power.getThermalHeadroom(10)
            if (!headroom.isNaN() && headroom > 0f) return headroom >= threshold
        }
        return Build.VERSION.SDK_INT >= 29 && power.currentThermalStatus >= PowerManager.THERMAL_STATUS_LIGHT
    }

    /** Waits (up to a few minutes) while the phone is hot. Called between pieces of work. */
    fun waitIfHot(checkCancelled: () -> Unit) {
        if (!hot(HOT)) return
        onResting(true)
        try {
            val end = System.currentTimeMillis() + MAX_REST_MS
            // Goes on once it has cooled down a little (not just back under the line), so it
            // does not stop and start every few seconds.
            while (System.currentTimeMillis() < end && hot(COOL)) {
                checkCancelled()
                Thread.sleep(2_000)
            }
        } finally {
            onResting(false)
        }
    }

    companion object {
        private const val HOT = 0.75f
        private const val COOL = 0.6f
        private const val MAX_REST_MS = 3 * 60_000L
    }
}
