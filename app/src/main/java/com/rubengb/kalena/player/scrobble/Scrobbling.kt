package com.rubengb.kalena.player.scrobble

import com.rubengb.kalena.domain.model.Song

/**
 * Extension point for play tracking. Jellyfin itself is the first sink (it updates play count
 * and "last played", and server plugins such as Last.fm / ListenBrainz can scrobble from
 * there). External scrobblers can be added later by implementing this interface — no external
 * dependency is included in this version.
 */
interface ScrobbleSink {
    suspend fun onStart(event: PlayEvent) {}
    suspend fun onProgress(event: PlayEvent) {}
    suspend fun onStop(event: PlayEvent, completed: Boolean) {}
}

data class PlayEvent(
    val song: Song,
    val playSessionId: String,
    val positionMs: Long,
    val isPaused: Boolean,
    val transcoded: Boolean,
    val repeatMode: String,
    val shuffle: Boolean,
    /** Song ids of the queue in play order, for Kalena Connect (other devices see it). */
    val queue: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis(),
    /** At its stop: left for another of the queue (3.19.20), not by closing Kalena or putting on something else. */
    val skipped: Boolean = false,
)
