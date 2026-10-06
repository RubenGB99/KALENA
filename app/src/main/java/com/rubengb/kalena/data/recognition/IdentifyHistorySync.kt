package com.rubengb.kalena.data.recognition

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Shares the identified-songs history between the user's devices through their own Jellyfin
 * account: it is kept among Kalena's display preferences («client» = kalena), which Jellyfin
 * stores per user in its database. Nothing leaves the user's server; only what the history
 * already shows (titles, artists, artwork and links) is stored, never audio or the AudD token.
 *
 * Each sync joins the server copy with this device's ([IdentifyHistory.merge]) and writes the
 * result back when it changed. Failures (offline, old server) are silent: the history keeps
 * working on the device and catches up on the next sync.
 */
class IdentifyHistorySync(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val history: IdentifyHistory,
    private val json: Json,
    private val prefsId: String = PREFS_ID,
) {
    private val mutex = Mutex()

    /** True when the history is up to date with the server. */
    suspend fun sync(): Boolean = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                val userId = session.activeSession()?.userId ?: return@withContext false
                val prefs = api.displayPreferences(prefsId, userId, CLIENT)
                val custom = (prefs[CUSTOM_PREFS] as? JsonObject) ?: JsonObject(emptyMap())
                val remote = decode(custom)
                val merged = history.mergeWith(remote)
                if (merged == remote) return@withContext true
                val updated = JsonObject(prefs + (CUSTOM_PREFS to JsonObject(encode(custom, merged))))
                api.updateDisplayPreferences(prefsId, userId, CLIENT, updated).isSuccessful
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
        }
    }

    private fun decode(custom: JsonObject): IdentifyHistory.Snapshot = try {
        val count = custom.text(KEY_COUNT)?.toIntOrNull() ?: 0
        if (count <= 0) {
            IdentifyHistory.Snapshot()
        } else {
            val text = (0 until count).joinToString("") { custom.text("$KEY_PART$it") ?: throw IllegalStateException("missing part") }
            json.decodeFromString(IdentifyHistory.Snapshot.serializer(), text)
        }
    } catch (e: Exception) {
        // An unreadable copy (half written, another version) is replaced by this device's.
        IdentifyHistory.Snapshot()
    }

    /** The other display preferences of the client are kept; the history goes in parts. */
    private fun encode(custom: JsonObject, snapshot: IdentifyHistory.Snapshot): Map<String, JsonPrimitive> {
        val parts = json.encodeToString(IdentifyHistory.Snapshot.serializer(), snapshot).chunked(PART_SIZE)
        val kept = custom.filterKeys { it != KEY_COUNT && !it.startsWith(KEY_PART) }
            .mapNotNull { (k, v) -> (v as? JsonPrimitive)?.let { k to it } }
        return kept.toMap() + (KEY_COUNT to JsonPrimitive(parts.size.toString())) +
            parts.mapIndexed { i, part -> "$KEY_PART$i" to JsonPrimitive(part) }
    }

    private fun JsonObject.text(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    companion object {
        const val CLIENT = "kalena"
        const val PREFS_ID = "kalena-identify-history"
        private const val CUSTOM_PREFS = "CustomPrefs"
        private const val KEY_COUNT = "identifyHistory.parts"
        private const val KEY_PART = "identifyHistory.part."
        /** Short values, so no server column limit is ever reached. */
        private const val PART_SIZE = 4000
    }
}
