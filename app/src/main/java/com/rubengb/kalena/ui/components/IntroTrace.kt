package com.rubengb.kalena.ui.components

import android.os.SystemClock
import android.util.Log
import com.rubengb.kalena.BuildConfig

/**
 * How the opening animation ran, in test builds only (e2e/startup-probe.sh reads it): how long its
 * moving part took on the clock of the wall, how many frames, the longest gap between two, how
 * many gaps passed 50 ms, when (from the start of the movement) each gap over 80 ms ended, and
 * what happened meanwhile (Inicio read again, the player's state…). Numbers and names of steps
 * only, one line per launch.
 */
internal object IntroTrace {
    private var first = 0L
    private var last = 0L
    private var frames = 0
    private var longest = 0L
    private var slow = 0
    private var startedAt = 0L
    private val gaps = StringBuilder()
    private val notes = StringBuilder()

    fun begin() {
        first = 0L
        frames = 0
        longest = 0L
        slow = 0
        gaps.setLength(0)
        notes.setLength(0)
        startedAt = SystemClock.uptimeMillis()
    }

    /** The animation's own clock (ms of the sketch), for the gaps: where in the animation they fall. */
    var clock = 0f

    fun frame(at: Long) {
        if (!BuildConfig.DEBUG) return
        android.os.Trace.beginSection("KalenaIntro z=${clock.toInt()}")
        android.os.Trace.endSection()
        if (first == 0L) first = at else {
            val gap = at - last
            if (gap > longest) longest = gap
            if (gap > SLOW_MS) slow++
            if (gap > NOTED_MS) gaps.append(' ').append(at - first).append(':').append(gap).append("(z").append(clock.toInt()).append(')')
        }
        last = at
        frames++
    }

    /** Something that changed the screen under the animation while it moved. */
    fun note(what: String) {
        if (!BuildConfig.DEBUG || startedAt == 0L) return
        notes.append(' ').append(what).append('@').append(SystemClock.uptimeMillis() - startedAt)
    }

    fun end() {
        if (!BuildConfig.DEBUG || frames == 0) return
        Log.i("KalenaIntro", "moving=${last - first} frames=$frames longest=$longest over50=$slow gaps=[$gaps ] notes=[$notes ]")
        startedAt = 0L
    }

    private const val SLOW_MS = 50L
    private const val NOTED_MS = 80L
}
