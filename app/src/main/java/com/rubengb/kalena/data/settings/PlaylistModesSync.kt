package com.rubengb.kalena.data.settings

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import java.io.File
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
 *
 * A change that could not be sent (no network) is marked as [pending] (a file, it outlives the app):
 * until it goes up, this device's choice wins over the server's, so it is never undone by an old one.
 */
class PlaylistModesSync(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val settings: SettingsRepository,
    private val json: Json,
    private val pending: File,
) {
    private val lock = Mutex()
    private val lastPull = HashMap<String, Long>()
    /** Bumped by every local change, so a fetch that started before it does not undo it. */
    @Volatile private var version = 0
    private val serializer = MapSerializer(String.serializer(), String.serializer())

    /** Takes the server's choice (at most once a minute per account); sends this device's up if it has one pending. */
    suspend fun pull(force: Boolean = false) = withContext(Dispatchers.IO) {
        val userId = session.activeSession()?.userId ?: return@withContext
        val now = System.currentTimeMillis()
        if (!force && now - (lastPull[userId] ?: 0L) < 60_000) return@withContext
        lastPull[userId] = now
        lock.withLock {
            try {
                if (pending.exists()) {
                    write(userId, settings.load().playlistModes)
                    pending.delete()
                    return@withLock
                }
                val started = version
                val custom = api.displayPreferences(PREFS_ID, userId, CLIENT)["CustomPrefs"] as? JsonObject
                val stored = (custom?.get(KEY) as? JsonPrimitive)?.contentOrNull ?: return@withLock
                val theirs = clean(json.decodeFromString(serializer, stored))
                if (version != started) return@withLock
                settings.update { s -> if (version != started || s.playlistModes == theirs) s else s.copy(playlistModes = theirs) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Kept on the device anyway.
            }
        }
    }

    /**
     * Saves the choice of one playlist ([modes] as stored, null for all of them) on this device and
     * sends it up (the others as the server has them).
     */
    suspend fun push(playlistId: String, modes: String?) = withContext(Dispatchers.IO) {
        version++
        settings.update { s -> s.copy(playlistModes = if (modes == null) s.playlistModes - playlistId else s.playlistModes + (playlistId to modes)) }
        runCatching { pending.parentFile?.mkdirs(); pending.writeText("1") }
        lock.withLock {
            try {
                val userId = session.activeSession()?.userId ?: return@withLock
                // Only this playlist changes on the server: another device's change to another one stays.
                val prefs = api.displayPreferences(PREFS_ID, userId, CLIENT)
                val stored = ((prefs["CustomPrefs"] as? JsonObject)?.get(KEY) as? JsonPrimitive)?.contentOrNull
                val base = stored?.let { clean(json.decodeFromString(serializer, it)) } ?: settings.load().playlistModes
                val merged = if (modes == null) base - playlistId else base + (playlistId to modes)
                write(userId, merged, prefs)
                pending.delete()
                if (merged != settings.load().playlistModes) settings.update { it.copy(playlistModes = merged) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Stays pending: sent on the next fetch.
            }
        }
    }

    private suspend fun write(userId: String, modes: Map<String, String>, read: JsonObject? = null) {
        val prefs = read ?: api.displayPreferences(PREFS_ID, userId, CLIENT)
        val custom = (prefs["CustomPrefs"] as? JsonObject).orEmpty() + (KEY to JsonPrimitive(json.encodeToString(serializer, modes)))
        val sent = api.updateDisplayPreferences(PREFS_ID, userId, CLIENT, JsonObject(prefs + ("CustomPrefs" to JsonObject(custom))))
        if (!sent.isSuccessful) error("DisplayPreferences ${sent.code()}")
    }

    /** Only entries with some mode, and not all of them (a playlist in none would vanish everywhere). */
    private fun clean(map: Map<String, String>): Map<String, String> = map.mapNotNull { (id, value) ->
        val modes = value.split(',').mapNotNull { n -> ScreenMode.entries.firstOrNull { it.name == n } }.toSet()
        if (modes.isEmpty() || modes.size == ScreenMode.entries.size) null
        else id to ScreenMode.entries.filter { it in modes }.joinToString(",") { it.name }
    }.toMap()

    private companion object {
        const val PREFS_ID = "kalena-playlist-modes"
        const val CLIENT = "kalena"
        const val KEY = "modes"
    }
}
