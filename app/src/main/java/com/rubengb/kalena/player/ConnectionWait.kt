package com.rubengb.kalena.player

/**
 * How long the music waits for Jellyfin after a cut (3.19.15, Rubén 28-dic, «Kalena fuera de casa»):
 * a long tunnel or a stretch of road without coverage took longer than the two minutes it waited, and
 * play had to be pressed again. Android keeps a player that has stopped in the foreground for ten
 * minutes, so that is as long as it can be relied on to come back by itself; after that it is paused,
 * and it never starts on its own much later.
 */
internal object ConnectionWait {
    /** Until this, nothing but the current song is tried. */
    const val FIRST_MS = 15_000L
    /** Until this, the notice is still «Reconectando…». */
    const val SHORT_MS = 105_000L
    const val TOTAL_MS = 9 * 60_000L + 30_000L

    enum class End { BACK, LEFT, GIVEN_UP }

    /**
     * Waits for the connection. [connected]: waits up to that long, whether it came. [waiting]: the
     * player still stands where it was cut. [other]: something else saved on the phone goes on
     * sounding (true: it does). [long]: the wait is going to be long (said once).
     */
    suspend fun run(
        connected: suspend (Long) -> Boolean,
        waiting: () -> Boolean,
        other: () -> Boolean,
        long: () -> Unit,
    ): End {
        var left = TOTAL_MS
        suspend fun turn(ms: Long): End? {
            val back = connected(ms)
            left -= ms
            return when {
                !waiting() -> End.LEFT
                back -> End.BACK
                else -> null
            }
        }
        turn(FIRST_MS)?.let { return it }
        if (other()) return End.LEFT
        turn(SHORT_MS)?.let { return it }
        long()
        while (left > 0) turn(minOf(left, 30_000L))?.let { return it }
        return End.GIVEN_UP
    }
}
