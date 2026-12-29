package com.rubengb.kalena.data.recap

import com.rubengb.kalena.player.scrobble.PlayEvent
import com.rubengb.kalena.player.scrobble.ScrobbleSink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/**
 * The songs usually skipped (3.19.20), only on this phone: what «Reproducción automática» leaves out.
 * A song left in its first seconds counts as one, and hearing it to the end takes one away: skipped
 * once by chance is nothing.
 */
class SkipLog(private val file: File, private val json: Json) : ScrobbleSink {
    private val serializer = MapSerializer(String.serializer(), Int.serializer())
    private val mutex = Mutex()
    private var loaded: LinkedHashMap<String, Int>? = null

    /** Times each song was skipped, less the times it was heard. */
    suspend fun all(): Map<String, Int> = mutex.withLock { LinkedHashMap(read()) }

    suspend fun clear() = mutex.withLock { write(LinkedHashMap()) }

    /** Where the one playing began: a queue left paused halfway did not sound at all. */
    private var began: Pair<String, Long>? = null

    override suspend fun onStart(event: PlayEvent) { began = event.playSessionId to event.positionMs }

    override suspend fun onStop(event: PlayEvent, completed: Boolean) {
        val from = began?.takeIf { it.first == event.playSessionId }?.second ?: 0L
        val length = event.song.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        val id = event.song.id
        val change = when {
            completed || ListeningLog.counts(event.positionMs, event.song.durationMs) -> -1
            // Hardly begun, it is someone going through the queue, not a song disliked.
            event.skipped && event.positionMs - from >= FROM_MS && event.positionMs <= minOf(TO_MS, length / 2) -> 1
            else -> return
        }
        mutex.withLock {
            val all = read()
            val now = ((all[id] ?: 0) + change).coerceIn(0, MOST)
            if (now == (all[id] ?: 0)) return@withLock
            all.remove(id)
            if (now > 0) all[id] = now
            while (all.size > MAX) all.remove(all.keys.first())
            write(all)
        }
    }

    private suspend fun read(): LinkedHashMap<String, Int> = loaded ?: withContext(Dispatchers.IO) {
        try {
            if (file.exists()) LinkedHashMap(json.decodeFromString(serializer, file.readText())) else LinkedHashMap()
        } catch (_: Exception) {
            LinkedHashMap()
        }
    }.also { loaded = it }

    private suspend fun write(all: LinkedHashMap<String, Int>) {
        loaded = all
        withContext(Dispatchers.IO) {
            try {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json.encodeToString(serializer, all))
                tmp.renameTo(file)
            } catch (_: IOException) {
                // A convenience: it never disturbs playback.
            }
        }
    }

    private companion object {
        const val FROM_MS = 2_000L
        const val TO_MS = 30_000L
        const val MOST = 5
        const val MAX = 3_000
    }
}
