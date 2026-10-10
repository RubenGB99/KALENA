package com.rubengb.kalena.data.edit

import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import retrofit2.Response

/** What this user may change in Jellyfin (the details need an administrator). */
data class EditPermissions(val info: Boolean)

/** The song's details that can be edited from Kalena. */
@Serializable
data class SongInfo(
    val title: String,
    val artists: List<String>,
    val albumArtist: String,
    val album: String,
    val year: Int?,
    val track: Int?,
    val disc: Int?,
)

/**
 * Edits a song's details in Jellyfin, so the change is the same in every app.
 *
 * - Every save also **locks** the song in Jellyfin (the lock of «Editar metadatos»): scans and
 *   «Reemplazar todos los metadatos» then leave it as it was edited. The audio file itself is
 *   never written.
 * - A copy of each edit and of what the song had before is kept in the user's own data in
 *   Jellyfin («kalena-edits»), so the original can always be restored.
 */
class SongEditor(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val json: Json,
) {
    private val mutex = Mutex()
    /** The copy in Jellyfin, read once per session (null: not read yet). */
    private var backup: MutableMap<String, String>? = null
    private var backupUser: String? = null

    suspend fun permissions(): EditPermissions = try {
        EditPermissions(info = api.me().policy?.isAdministrator == true)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        EditPermissions(info = false)
    }

    // ------------------------------------------------------------------------------ Details

    suspend fun info(songId: String): Outcome<SongInfo> = outcome {
        val userId = session.activeSession()?.userId ?: throw IllegalStateException()
        api.itemJson(songId, userId).toInfo()
    }

    /** Saves [edited] (and locks the song); [original] is kept once so it can be restored. */
    suspend fun saveInfo(songId: String, original: SongInfo, edited: SongInfo): Outcome<Unit> = outcome {
        val userId = session.activeSession()?.userId ?: throw IllegalStateException()
        val item = api.itemJson(songId, userId)
        api.updateItem(songId, item.with(edited, lock = true)).orThrow()
        remember(mapOf(INFO + songId to json.encodeToString(SongInfo.serializer(), edited)), keepFirst = mapOf(INFO_ORIGINAL + songId to json.encodeToString(SongInfo.serializer(), original)))
    }

    /** The details the song had before Kalena first edited it, if it was. */
    suspend fun originalInfo(songId: String): SongInfo? =
        backup()[INFO_ORIGINAL + songId]?.let { runCatching { json.decodeFromString(SongInfo.serializer(), it) }.getOrNull() }

    /** Puts the original details back and unlocks the song (the file's tags rule again). */
    suspend fun restoreInfo(songId: String): Outcome<Unit> = outcome {
        val original = originalInfo(songId) ?: throw IllegalStateException()
        val userId = session.activeSession()?.userId ?: throw IllegalStateException()
        api.updateItem(songId, api.itemJson(songId, userId).with(original, lock = false)).orThrow()
        forget(INFO + songId, INFO_ORIGINAL + songId)
    }

    // ------------------------------------------------------------------------------ Jellyfin

    /**
     * The copy in Jellyfin. [fresh] reads it again: others write to it too (Kalena on another
     * device), so it is always re-read right before changing it.
     */
    private suspend fun backup(fresh: Boolean = false): MutableMap<String, String> = mutex.withLock {
        val userId = session.activeSession()?.userId ?: return@withLock mutableMapOf()
        if (!fresh) backup?.takeIf { backupUser == userId }?.let { return@withLock it }
        val custom = api.displayPreferences(BACKUP_ID, userId, CLIENT)["CustomPrefs"] as? JsonObject
        val map = custom.orEmpty().mapNotNull { (k, v) -> (v as? JsonPrimitive)?.contentOrNull?.let { k to it } }.toMap().toMutableMap()
        backup = map
        backupUser = userId
        map
    }

    /** Adds [values] (and [keepFirst] only where there is nothing yet) to the copy in Jellyfin. */
    private suspend fun remember(values: Map<String, String>, keepFirst: Map<String, String> = emptyMap()) {
        val userId = session.activeSession()?.userId ?: return
        val map = backup(fresh = true)
        mutex.withLock {
            map.putAll(values)
            keepFirst.forEach { (k, v) -> map.putIfAbsent(k, v) }
            write(userId, map)
        }
    }

    private suspend fun forget(vararg keys: String) {
        val userId = session.activeSession()?.userId ?: return
        val map = backup(fresh = true)
        mutex.withLock {
            keys.forEach { map.remove(it) }
            write(userId, map)
        }
    }

    private suspend fun write(userId: String, map: Map<String, String>) {
        try {
            val prefs = api.displayPreferences(BACKUP_ID, userId, CLIENT)
            val custom = JsonObject(map.mapValues { JsonPrimitive(it.value) })
            api.updateDisplayPreferences(BACKUP_ID, userId, CLIENT, JsonObject(prefs + ("CustomPrefs" to custom)))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The edit itself is saved; only the safety copy could not be updated.
        }
    }

    private fun Response<*>.orThrow() {
        if (!isSuccessful) throw HttpException(this)
    }

    companion object {
        private const val BACKUP_ID = "kalena-edits"
        private const val CLIENT = "kalena"
        private const val INFO = "info:"
        private const val INFO_ORIGINAL = "info-original:"

        /** The editable details of an item as Jellyfin sends it. */
        internal fun JsonObject.toInfo(): SongInfo = SongInfo(
            title = string("Name").orEmpty(),
            artists = strings("Artists"),
            albumArtist = string("AlbumArtist") ?: names("AlbumArtists").firstOrNull().orEmpty(),
            album = string("Album").orEmpty(),
            year = int("ProductionYear"),
            track = int("IndexNumber"),
            disc = int("ParentIndexNumber"),
        )

        /** The item with [info] written in (Jellyfin replaces every field with what it receives). */
        internal fun JsonObject.with(info: SongInfo, lock: Boolean): JsonObject {
            val artists = info.artists.map { it.trim() }.filter { it.isNotEmpty() }
            val albumArtist = info.albumArtist.trim()
            val changed: Map<String, JsonElement> = mapOf(
                "Name" to JsonPrimitive(info.title.trim()),
                "Artists" to JsonArray(artists.map { JsonPrimitive(it) }),
                "ArtistItems" to buildJsonArray { artists.forEach { add(buildJsonObject { put("Name", JsonPrimitive(it)) }) } },
                "AlbumArtist" to JsonPrimitive(albumArtist),
                "AlbumArtists" to buildJsonArray { if (albumArtist.isNotEmpty()) add(buildJsonObject { put("Name", JsonPrimitive(albumArtist)) }) },
                "Album" to JsonPrimitive(info.album.trim()),
                "ProductionYear" to (info.year?.let { JsonPrimitive(it) } ?: JsonNull),
                "IndexNumber" to (info.track?.let { JsonPrimitive(it) } ?: JsonNull),
                "ParentIndexNumber" to (info.disc?.let { JsonPrimitive(it) } ?: JsonNull),
                "LockData" to JsonPrimitive(lock),
            )
            return JsonObject(this + changed)
        }

        internal fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
        private fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.intOrNull
        private fun JsonObject.strings(key: String): List<String> =
            (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
        private fun JsonObject.names(key: String): List<String> =
            (this[key] as? JsonArray)?.mapNotNull { ((it as? JsonObject)?.get("Name") as? JsonPrimitive)?.contentOrNull } ?: emptyList()
    }
}
