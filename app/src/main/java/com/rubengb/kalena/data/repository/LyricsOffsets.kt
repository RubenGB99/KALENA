package com.rubengb.kalena.data.repository

import android.content.SharedPreferences
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.concurrent.ConcurrentHashMap

/**
 * «Sincronizar letra» (3.6.8, Jorge, 26-nov: lyrics half a second to a second early or late, a
 * different way in each song, the same on every device): how much each song's lyrics are moved,
 * in ms (negative: earlier). Kept on this device at once and in Jellyfin, in the user's display
 * preferences («kalena-sync-<song>», as the edited lyrics' mark), so every device of the user has it;
 * the lyrics themselves are not touched (another version of them keeps the adjustment).
 */
class LyricsOffsets(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
) {
    private val _offsets = MutableStateFlow(load())
    val offsets: StateFlow<Map<String, Long>> = _offsets.asStateFlow()

    private val readAt = ConcurrentHashMap<String, Long>()
    private val writing = ConcurrentHashMap<String, Job>()

    fun of(songId: String): Long = _offsets.value[songId] ?: 0L

    /** Changed here: at once on screen and on this device; in Jellyfin a moment later (the last value). */
    fun set(songId: String, ms: Long) {
        val v = ms.coerceIn(-MAX_MS, MAX_MS)
        put(songId, v)
        writing.remove(songId)?.cancel()
        writing[songId] = scope.launch {
            delay(WRITE_AFTER_MS)
            write(songId, v)
            writing.remove(songId)
        }
    }

    /** Read again from Jellyfin (another device may have adjusted it), at most every few minutes. */
    suspend fun refresh(songId: String) {
        val now = System.currentTimeMillis()
        if (now - (readAt[songId] ?: 0L) < READ_EVERY_MS || writing.containsKey(songId)) return
        val userId = session.activeSession()?.userId ?: return
        val read = try {
            val custom = api.displayPreferences(prefsId(songId), userId, CLIENT)["CustomPrefs"] as? JsonObject
            (custom?.get(KEY) as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
        } catch (e: CancellationException) {
            throw e
        } catch (e: retrofit2.HttpException) {
            if (e.code() == 404) 0L else return
        } catch (_: Exception) {
            return
        }
        readAt[songId] = now
        if (!writing.containsKey(songId)) put(songId, read)
    }

    private suspend fun write(songId: String, ms: Long) {
        val userId = session.activeSession()?.userId ?: return
        try {
            val current = try { api.displayPreferences(prefsId(songId), userId, CLIENT) } catch (e: retrofit2.HttpException) { if (e.code() == 404) JsonObject(emptyMap()) else throw e }
            val custom = JsonObject(mapOf(KEY to JsonPrimitive(ms.toString())))
            api.updateDisplayPreferences(prefsId(songId), userId, CLIENT, JsonObject(current + ("CustomPrefs" to custom)))
            readAt[songId] = System.currentTimeMillis()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Kept on this device; Jellyfin gets it with the next change.
        }
    }

    private fun put(songId: String, ms: Long) {
        _offsets.update { m -> if (ms == 0L) m - songId else m + (songId to ms) }
        prefs.edit().apply { if (ms == 0L) remove(songId) else putLong(songId, ms) }.apply()
    }

    private fun load(): Map<String, Long> = prefs.all.mapNotNull { (k, v) -> (v as? Long)?.let { k to it } }.toMap()

    private fun prefsId(songId: String) = "kalena-sync-" + songId.replace("-", "")

    companion object {
        private const val CLIENT = "kalena"
        private const val KEY = "offsetMs"
        const val MAX_MS = 10_000L
        private const val WRITE_AFTER_MS = 1_200L
        private const val READ_EVERY_MS = 5 * 60_000L
    }
}
