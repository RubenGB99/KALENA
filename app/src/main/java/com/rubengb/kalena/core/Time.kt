package com.rubengb.kalena.core

/** Jellyfin expresses durations in .NET ticks (100 ns). */
const val TICKS_PER_MS = 10_000L

fun Long.ticksToMs(): Long = this / TICKS_PER_MS
fun Long.msToTicks(): Long = this * TICKS_PER_MS

/** 3:07, 1:02:45 */
fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

/** "1 h 12 min", "43 min" */
fun formatLongDuration(ms: Long): String {
    val totalMinutes = (ms / 60_000L).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 && minutes > 0 -> "$hours h $minutes min"
        hours > 0 -> "$hours h"
        else -> "$minutes min"
    }
}

fun pluralEs(count: Int, singular: String, plural: String): String =
    "$count ${if (count == 1) singular else plural}"
