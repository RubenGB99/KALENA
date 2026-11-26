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
    /** Changes made here, by song (a read from Jellyfin started before one is not taken). */
    private val version = ConcurrentHashMap<String, Long>()

    fun of(songId: String): Long = _offsets.value[songId] ?: 0L

    /** Changed here: at once on screen and on this device; in Jellyfin a moment later (the last value). */
    fun set(songId: String, ms: Long) {
        val v = ms.coerceIn(-MAX_MS, MAX_MS)
        version.merge(songId, 1L, Long::plus)
        put(songId, v)
        markPending(songId, true)
        writing.remove(songId)?.cancel()
        lateinit var job: Job
        job = scope.launch {
            delay(WRITE_AFTER_MS)
            if (write(songId, v)) markPending(songId, false)
            writing.remove(songId, job)
        }
        writing[songId] = job
    }

    /** Moves it by [byMs] from what it is now (two quick taps are two steps). */
    fun move(songId: String, byMs: Long) = set(songId, of(songId) + byMs)

    /**
     * Read again from Jellyfin (another device may have adjusted it), at most every few minutes.
     * Not while a change made here has not reached Jellyfin (it would be put back): that change
     * is sent instead.
     */
    suspend fun refresh(songId: String) {
        val now = System.currentTimeMillis()
        if (now - (readAt[songId] ?: 0L) < READ_EVERY_MS || writing.containsKey(songId)) return
        if (isPending(songId)) {
            readAt[songId] = now
            if (write(songId, of(songId))) markPending(songId, false)
            return
        }
        val userId = session.activeSession()?.userId ?: return
        val before = version[songId] ?: 0L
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
        // Changed here meanwhile: that one stays.
        if ((version[songId] ?: 0L) == before && !isPending(songId)) put(songId, read)
    }

    private suspend fun write(songId: String, ms: Long): Boolean {
        val userId = session.activeSession()?.userId ?: return false
        return try {
            val current = try { api.displayPreferences(prefsId(songId), userId, CLIENT) } catch (e: retrofit2.HttpException) { if (e.code() == 404) JsonObject(emptyMap()) else throw e }
            val custom = JsonObject(mapOf(KEY to JsonPrimitive(ms.toString())))
            api.updateDisplayPreferences(prefsId(songId), userId, CLIENT, JsonObject(current + ("CustomPrefs" to custom)))
            readAt[songId] = System.currentTimeMillis()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Kept on this device, marked to send: Jellyfin gets it the next time the song is shown.
            false
        }
    }

    private fun put(songId: String, ms: Long) {
        _offsets.update { m -> if (ms == 0L) m - songId else m + (songId to ms) }
        prefs.edit().apply { if (ms == 0L) remove(songId) else putLong(songId, ms) }.apply()
    }

    private fun markPending(songId: String, on: Boolean) {
        prefs.edit().apply { if (on) putBoolean(PENDING + songId, true) else remove(PENDING + songId) }.apply()
    }

    private fun isPending(songId: String) = prefs.getBoolean(PENDING + songId, false)

    private fun load(): Map<String, Long> = prefs.all.mapNotNull { (k, v) -> if (k.startsWith(PENDING)) null else (v as? Long)?.let { k to it } }.toMap()

    private fun prefsId(songId: String) = "kalena-sync-" + songId.replace("-", "")

    companion object {
        private const val CLIENT = "kalena"
        private const val KEY = "offsetMs"
        private const val PENDING = "pending:"
        const val MAX_MS = 10_000L
        private const val WRITE_AFTER_MS = 1_200L
        private const val READ_EVERY_MS = 5 * 60_000L
    }
}
