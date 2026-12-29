package com.rubengb.kalena.player.scrobble

import com.rubengb.kalena.core.msToTicks
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.dto.PlaybackProgressInfoDto
import com.rubengb.kalena.data.jellyfin.dto.PlaybackStopInfoDto
import kotlinx.coroutines.CancellationException

/**
 * Reports playback to Jellyfin's session API (`/Sessions/Playing[/Progress|/Stopped]`).
 *
 * Jellyfin adds a play (and «last played») the moment it is told a song *started*
 * (`SessionManager.OnPlaybackStart`: `PlayCount++`), so a song skipped after five seconds counted
 * as heard (Jorge, 11-dic: «las reproducciones cuentan al poner la canción, no cuando se escucha
 * entera»). Now the song is shown as playing with progress reports from its first second (which
 * never add a play), and the «started» report — the play — is sent only once it has been heard as
 * long as Kalena's own history asks ([ListeningLog.counts], 90 %), or when it plays to its end.
 */
class JellyfinPlaybackSink(
    private val api: JellyfinApi,
    /** Where a listen waits when Jellyfin cannot be told (3.19.15). */
    private val pending: PendingPlays? = null,
) : ScrobbleSink {

    /** When each play session began (real time), and the ones already counted. */
    private val began = HashMap<String, Long>()
    private val counted = HashSet<String>()

    override suspend fun onStart(event: PlayEvent) = safely {
        began[event.playSessionId] = event.timestampMs
        api.reportPlaybackProgress(event.toProgress())
    }

    override suspend fun onProgress(event: PlayEvent) = safely {
        countIfHeard(event, completed = false)
        api.reportPlaybackProgress(event.toProgress())
    }

    override suspend fun onStop(event: PlayEvent, completed: Boolean) = safely {
        countIfHeard(event, completed)
        began.remove(event.playSessionId)
        counted.remove(event.playSessionId)
        api.reportPlaybackStopped(
            PlaybackStopInfoDto(
                itemId = event.song.id,
                mediaSourceId = event.song.id,
                positionTicks = event.positionMs.msToTicks(),
                playSessionId = event.playSessionId,
            )
        )
    }

    /** The play, once: when heard 90 % (never more than real time since it began) or played to its end. */
    private suspend fun countIfHeard(event: PlayEvent, completed: Boolean) {
        val id = event.playSessionId
        if (id in counted) return
        val start = began[id] ?: return
        val duration = event.song.durationMs
        val heard = minOf(event.positionMs, duration.takeIf { it > 0 } ?: Long.MAX_VALUE, event.timestampMs - start)
        if (!completed && !com.rubengb.kalena.data.recap.ListeningLog.counts(heard, duration)) return
        counted += id
        when (PendingPlays.attempt { api.reportPlaybackStart(event.toProgress()).code() }) {
            PendingPlays.Sent.YES -> pending?.flush()
            PendingPlays.Sent.NO -> pending?.add(event.song.id, event.timestampMs, unsure = false)
            PendingPlays.Sent.UNSURE, PendingPlays.Sent.FAILED, PendingPlays.Sent.NOT_ASKED -> pending?.add(event.song.id, event.timestampMs, unsure = true)
            PendingPlays.Sent.REFUSED -> Unit
        }
    }

    private fun PlayEvent.toProgress() = PlaybackProgressInfoDto(
        itemId = song.id,
        mediaSourceId = song.id,
        positionTicks = positionMs.msToTicks(),
        isPaused = isPaused,
        playMethod = if (transcoded) "Transcode" else "DirectPlay",
        playSessionId = playSessionId,
        repeatMode = repeatMode,
        playbackOrder = if (shuffle) "Shuffle" else "Default",
        nowPlayingQueue = queue.mapIndexed { i, id -> com.rubengb.kalena.data.jellyfin.dto.QueueItemDto(id, "playlistItem$i") },
    )

    /** Reporting is best-effort: a failed report must never disturb playback. */
    private suspend fun safely(block: suspend () -> Any?) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
