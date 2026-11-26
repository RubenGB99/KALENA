package com.rubengb.kalena.data.edit

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * Where [NoApplePictures] is kept (3.6.9): a file on the device, read at once on starting, and the
 * user's preferences in Jellyfin («kalena-noapple»), so the user's other devices do the same.
 */
class NoApplePicturesStore(private val api: JellyfinApi, private val session: SessionManager, private val file: File) {
    private val lock = kotlinx.coroutines.sync.Mutex()

    fun loadLocal() {
        NoApplePictures.ids = runCatching { file.takeIf { it.exists() }?.readLines()?.filter { it.isNotBlank() }?.toSet() }.getOrNull().orEmpty()
    }

    /** Adds what another device of the user marked (never takes anything away). */
    suspend fun mergeFromJellyfin(): Unit = lock.withLock {
        val user = session.activeSession()?.userId ?: return@withLock
        val there = try { read(user) } catch (e: CancellationException) { throw e } catch (_: Exception) { return@withLock }
        if (!NoApplePictures.ids.containsAll(there)) {
            NoApplePictures.ids = NoApplePictures.ids + there
            saveLocal()
        }
    }

    suspend fun add(artistId: String): Unit = lock.withLock {
        NoApplePictures.ids = NoApplePictures.ids + artistId
        saveLocal()
        val user = session.activeSession()?.userId ?: return@withLock
        try {
            val prefs = try { api.displayPreferences(PREFS_ID, user, CLIENT) } catch (e: retrofit2.HttpException) { if (e.code() == 404) JsonObject(emptyMap()) else throw e }
            val ids = read(prefs) + NoApplePictures.ids
            api.updateDisplayPreferences(PREFS_ID, user, CLIENT, JsonObject(prefs + ("CustomPrefs" to JsonObject(mapOf(KEY to JsonPrimitive(ids.joinToString(",")))))))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // On this device all the same.
        }
    }

    fun clear() {
        NoApplePictures.ids = emptySet()
        file.delete()
    }

    private suspend fun read(user: String): Set<String> {
        val prefs = try { api.displayPreferences(PREFS_ID, user, CLIENT) } catch (e: retrofit2.HttpException) { if (e.code() == 404) return emptySet() else throw e }
        return read(prefs)
    }

    private fun read(prefs: JsonObject): Set<String> =
        ((prefs["CustomPrefs"] as? JsonObject)?.get(KEY) as? JsonPrimitive)?.content?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()

    private suspend fun saveLocal() = withContext(Dispatchers.IO) { runCatching { file.writeText(NoApplePictures.ids.joinToString("\n")) } }

    private companion object {
        const val PREFS_ID = "kalena-noapple"
        const val CLIENT = "kalena"
        const val KEY = "ids"
    }
}
