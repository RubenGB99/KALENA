package com.rubengb.kalena.data.settings

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * «Dónde aparece» shared by every device of the account (Jorge, 9-dic: hidden from Móvil on the
 * phone, the tablet still ticked Móvil). Kept in Jellyfin, as the identified songs are; each device
 * keeps its own copy too, so it works without the server.
 */
class PlaylistModesSync(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val settings: SettingsRepository,
    private val json: Json,
) {
    private val lock = Mutex()
    private var lastPull = 0L
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    /** Takes the server's choice (at most once a minute); the first time, sends this device's up. */
    suspend fun pull(force: Boolean = false) = withContext(Dispatchers.IO) {
        lock.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - lastPull < 60_000) return@withLock
            lastPull = now
            try {
                val userId = session.activeSession()?.userId ?: return@withLock
                val custom = api.displayPreferences(PREFS_ID, userId, CLIENT)["CustomPrefs"] as? JsonObject
                val stored = (custom?.get(KEY) as? JsonPrimitive)?.contentOrNull
                if (stored == null) {
                    val mine = settings.load().playlistModes
                    if (mine.isNotEmpty()) write(userId, mine)
                    return@withLock
                }
                val theirs = json.decodeFromString(serializer, stored)
                if (theirs != settings.load().playlistModes) settings.update { it.copy(playlistModes = theirs) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Kept on the device anyway.
            }
        }
    }

    /** Sends the choice up after it changed on this device. */
    suspend fun push(modes: Map<String, String>) = withContext(Dispatchers.IO) {
        lock.withLock {
            try {
                val userId = session.activeSession()?.userId ?: return@withLock
                write(userId, modes)
                lastPull = System.currentTimeMillis()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Kept on the device anyway; sent with the next change.
            }
        }
    }

    private suspend fun write(userId: String, modes: Map<String, String>) {
        val prefs = api.displayPreferences(PREFS_ID, userId, CLIENT)
        val custom = (prefs["CustomPrefs"] as? JsonObject).orEmpty() + (KEY to JsonPrimitive(json.encodeToString(serializer, modes)))
        api.updateDisplayPreferences(PREFS_ID, userId, CLIENT, JsonObject(prefs + ("CustomPrefs" to JsonObject(custom))))
    }

    private companion object {
        const val PREFS_ID = "kalena-playlist-modes"
        const val CLIENT = "kalena"
        const val KEY = "modes"
    }
}
