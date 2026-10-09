package com.rubengb.kalena.lyricsai

import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager

/**
 * Looks after the phone while the AI works: before each piece of work it asks Android how warm
 * the phone is and how much battery is left. If it is getting hot it waits for it to cool down;
 * with little battery (and not charging) it waits until it is plugged in. The work is exactly the
 * same (same result), it just takes longer when it has to rest. [onResting] gets why it is
 * resting («enfriando», «bateria») and null when it goes on.
 */
class Cooling(context: Context, private val onResting: (String?) -> Unit = {}) {
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val battery = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    /** True when the phone is warm enough to rest before going on. */
    private fun hot(threshold: Float): Boolean {
        if (Build.VERSION.SDK_INT >= 30) {
            // 1.0 = the point where Android starts slowing the phone down; forecast 10 s ahead.
            val headroom = power.getThermalHeadroom(10)
            if (!headroom.isNaN() && headroom > 0f) return headroom >= threshold
        }
        return Build.VERSION.SDK_INT >= 29 && power.currentThermalStatus >= PowerManager.THERMAL_STATUS_LIGHT
    }

    /** Little battery left and not charging. */
    private fun lowBattery(limit: Int): Boolean {
        if (battery.isCharging) return false
        val level = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return level in 1 until limit
    }

    /** Waits while the battery is low (until charging) or the phone is hot. Called between pieces of work. */
    fun waitIfHot(checkCancelled: () -> Unit) {
        if (lowBattery(LOW_BATTERY)) {
            onResting("bateria")
            try {
                // Goes on when it is plugged in (or has a bit more battery again).
                while (lowBattery(LOW_BATTERY + 5)) {
                    checkCancelled()
                    Thread.sleep(5_000)
                }
            } finally {
                onResting(null)
            }
        }
        if (!hot(HOT)) return
        onResting("enfriando")
        try {
            val end = System.currentTimeMillis() + MAX_REST_MS
            // Goes on once it has cooled down a little (not just back under the line), so it
            // does not stop and start every few seconds.
            while (System.currentTimeMillis() < end && hot(COOL)) {
                checkCancelled()
                Thread.sleep(2_000)
            }
        } finally {
            onResting(null)
        }
    }

    companion object {
        private const val HOT = 0.75f
        private const val COOL = 0.6f
        private const val MAX_REST_MS = 3 * 60_000L
        private const val LOW_BATTERY = 20
    }
}
