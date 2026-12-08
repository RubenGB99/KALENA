package com.rubengb.kalena.player.scrobble

import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.data.recap.ListeningLogSync
import kotlinx.coroutines.CancellationException

/**
 * Writes each finished listen to Kalena's own listening history (the source of Kalena Recap)
 * and shares the month with the user's other devices now and then.
 */
class ListeningLogSink(
    private val log: ListeningLog,
    private val sync: ListeningLogSync,
) : ScrobbleSink {

    /** Start time of each play session (the stop event carries where it ended, not when it began). */
    private val started = HashMap<String, Long>()

    override suspend fun onStart(event: PlayEvent) {
        started[event.playSessionId] = event.timestampMs
    }

    override suspend fun onStop(event: PlayEvent, completed: Boolean) {
        val start = started.remove(event.playSessionId) ?: return
        val song = event.song
        // Where it stopped, never more than the song and never more than real time.
        val heard = minOf(event.positionMs, song.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE, event.timestampMs - start)
        // Jorge, 8-dic: a listen only from 90 % of the song, so a minute of a test never reaches the
        // history, the statistics or Kalena Recap.
        // Played to its end always counts (a crossfade or a faster speed ends it before 90 % of real time).
        if (!completed && !ListeningLog.counts(heard, song.durationMs)) return
        try {
            val month = log.record(
                ListeningLog.Play(
                    t = start,
                    id = song.id,
                    title = song.title,
                    artists = song.artists.map { it.name }.ifEmpty { listOfNotNull(song.albumArtist) },
                    artistId = song.primaryArtist?.id,
                    album = song.album,
                    albumId = song.albumId,
                    year = song.year,
                    art = song.artwork,
                    ms = heard,
                    dur = song.durationMs,
                )
            ) ?: return
            sync.upload(month)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The history is a convenience: it never disturbs playback.
        }
    }
}
