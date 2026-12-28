package com.rubengb.kalena.ui

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether something is being moved on the screen: a finger on it, or a page changing, and a moment
 * after for what they set in motion (Rubén, 28-dic: «siento que van a 30 fps»). While music plays
 * the mini's line of progress asks the screen for its normal rate (60 Hz, enough for it and kind to
 * the battery), and as nobody asked for more, that was the rate of everything else too: now it asks
 * for the highest while this is true.
 */
object ScreenMotion {
    var moving by mutableStateOf(false)
        private set

    private var until = 0L
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val check = object : Runnable {
        override fun run() {
            val left = until - SystemClock.uptimeMillis()
            if (left <= 0) moving = false else main.postDelayed(this, left)
        }
    }

    /** Something starts, or goes on, moving. On the main thread. */
    fun poke(forMs: Long = AFTER_MS) {
        until = maxOf(until, SystemClock.uptimeMillis() + forMs)
        if (moving) return
        moving = true
        main.postDelayed(check, forMs)
    }

    /** A fling and the longest of Kalena's transitions end within this. */
    private const val AFTER_MS = 1_500L
}
