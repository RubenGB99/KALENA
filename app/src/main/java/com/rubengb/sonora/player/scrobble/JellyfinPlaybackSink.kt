package com.rubengb.sonora.player.scrobble

import com.rubengb.sonora.core.msToTicks
import com.rubengb.sonora.data.jellyfin.JellyfinApi
import com.rubengb.sonora.data.jellyfin.dto.PlaybackProgressInfoDto
import com.rubengb.sonora.data.jellyfin.dto.PlaybackStopInfoDto
import kotlinx.coroutines.CancellationException

/** Reports playback to Jellyfin's session API (`/Sessions/Playing[/Progress|/Stopped]`). */
class JellyfinPlaybackSink(private val api: JellyfinApi) : ScrobbleSink {

    override suspend fun onStart(event: PlayEvent) = safely {
        api.reportPlaybackStart(event.toProgress())
    }

    override suspend fun onProgress(event: PlayEvent) = safely {
        api.reportPlaybackProgress(event.toProgress())
    }

    override suspend fun onStop(event: PlayEvent, completed: Boolean) = safely {
        api.reportPlaybackStopped(
            PlaybackStopInfoDto(
                itemId = event.song.id,
                mediaSourceId = event.song.id,
                positionTicks = event.positionMs.msToTicks(),
                playSessionId = event.playSessionId,
            )
        )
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
