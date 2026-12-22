package com.rubengb.kalena.player

import kotlin.math.abs

/**
 * The song's place for the lyrics filling syllable by syllable, frame by frame, without jumps
 * (Rubén, 10-nov, 18:29: «a veces a las lyrics le dan unos tic nerviosos mientras se rellena»).
 *
 * The app's player is a MediaController: it does not ask the player for the position, it guesses
 * it from the last one the session sent plus the time since. Every 3 s (Media3's
 * `DEFAULT_SESSION_POSITION_UPDATE_DELAY_MS`, and with any other change of the session) a new
 * one arrives and the guess jumps to it, forwards or backwards. Rubén's video of 18:33 («heart»,
 * 87 fps): the fill went back 30 px in one frame, some 165 ms of song, and sang «ea» again.
 *
 * Here the place moves with the frames' own clock (vsync) and only leans towards what the player
 * says: an error under [SNAP_MS] is absorbed over ~[PULL_MS], never faster or slower than ±[MAX_LEAN]
 * of real time, so it never goes back and never jumps. A seek, a new song or a pause (error over
 * [SNAP_MS], or not playing) is followed at once.
 */
class VoiceClock {
    // In fractions of a ms: frames of 16,67 ms rounded down would make it run 4 % slow.
    private var shown = Double.NaN
    private var lastFrameMs = Long.MIN_VALUE
    // After a seek (3.8.15): until this frame time a way back of [JUMP_BACK_MS] or more is followed.
    private var backOpenUntil = Long.MIN_VALUE
    private var jumpPending = false

    /** The place to draw for the frame at [frameMs] (a monotonic frame time) when the player says [reported]. */
    fun at(frameMs: Long, reported: Long, playing: Boolean, speed: Float = 1f): Long {
        if (frameMs == lastFrameMs) return shown.toLong() // every line drawn in a frame, the same place
        val dt = if (lastFrameMs == Long.MIN_VALUE) 0L else (frameMs - lastFrameMs).coerceAtLeast(0L)
        lastFrameMs = frameMs
        if (jumpPending) { jumpPending = false; backOpenUntil = frameMs + JUMP_WINDOW_MS }
        if (shown.isNaN()) { shown = reported.toDouble(); return reported }
        // Jorge, 11-dic (video, the «e» of «house» unfilled and filled again): every way back to the
        // player's word went back with it when the player was a little behind — a pause, a frame
        // stall over [MAX_FRAME_GAP_MS], an error over [SNAP_MS]. Now a small way back (under
        // [BACK_SNAP_MS]) is never shown: the place waits there until the song catches up. Only a
        // real jump back (a seek, a new song) is followed.
        val behind = shown - reported
        // Just after a seek a way back of [JUMP_BACK_MS] or more is the seek itself (a tap on the verse
        // before, the same verse again), shown at once; less is still the player settling, waited out.
        val seekBack = frameMs < backOpenUntil && behind >= JUMP_BACK_MS
        val smallBack = behind > 0 && behind < BACK_SNAP_MS && !seekBack
        if (!playing || dt > MAX_FRAME_GAP_MS) {
            if (!smallBack) shown = reported.toDouble()
            return shown.toLong()
        }
        val advance = dt * speed.toDouble()
        val predicted = shown + advance
        val error = reported - predicted
        if (error > SNAP_MS) { shown = reported.toDouble(); return reported }
        if (error < -SNAP_MS) {
            if (!smallBack) { shown = reported.toDouble(); return reported }
            // Ahead of the song by more than it can lean off: still until it catches up.
            return shown.toLong()
        }
        val lean = (error * dt / PULL_MS).coerceIn(-MAX_LEAN * advance, MAX_LEAN * advance)
        shown = maxOf(predicted + lean, shown)
        return shown.toLong()
    }

    /**
     * The song was moved on purpose (a seek: a tap on a verse, the wave, the lock screen): for
     * [JUMP_WINDOW_MS] from the next frame, a way back of [JUMP_BACK_MS] or more is followed at once
     * (3.8.15: a tap on the verse just before stayed on the later one up to 1,5 s, waiting for the song
     * to catch up). A window, not one frame: the new place may come a few frames later (another
     * device, the controller), and the player's own settling after it (under [JUMP_BACK_MS]) is still
     * never shown going back (the review of 21-dic).
     */
    fun jump() { jumpPending = true }

    companion object {
        const val SNAP_MS = 350f
        const val JUMP_WINDOW_MS = 1_000L
        const val JUMP_BACK_MS = 400.0
        const val PULL_MS = 300f
        const val MAX_LEAN = 0.25f
        /** Frames this far apart (the screen was off, the app away): start again from the player. */
        const val MAX_FRAME_GAP_MS = 500L
        /** Further back than this is a seek or a new song (followed at once); less is waited out. */
        const val BACK_SNAP_MS = 1_500L
    }
}
