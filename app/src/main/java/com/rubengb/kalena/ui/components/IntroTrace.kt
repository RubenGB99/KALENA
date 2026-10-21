package com.rubengb.kalena.ui.components

import android.util.Log
import com.rubengb.kalena.BuildConfig

/**
 * How the opening animation ran, in test builds only (e2e/startup-probe.sh reads it): how long its
 * moving part took on the clock of the wall, how many frames, the longest gap between two and how
 * many gaps passed 50 ms. Numbers only, one line per launch.
 */
internal object IntroTrace {
    private var first = 0L
    private var last = 0L
    private var frames = 0
    private var longest = 0L
    private var slow = 0

    fun begin() {
        first = 0L
        frames = 0
        longest = 0L
        slow = 0
    }

    fun frame(at: Long) {
        if (!BuildConfig.DEBUG) return
        if (first == 0L) first = at else {
            val gap = at - last
            if (gap > longest) longest = gap
            if (gap > SLOW_MS) slow++
        }
        last = at
        frames++
    }

    fun end() {
        if (!BuildConfig.DEBUG || frames == 0) return
        Log.i("KalenaIntro", "moving=${last - first} frames=$frames longest=$longest over50=$slow")
    }

    private const val SLOW_MS = 50L
}
