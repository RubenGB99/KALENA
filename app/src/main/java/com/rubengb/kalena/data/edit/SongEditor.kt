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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.HttpException
import retrofit2.Response

/**
 * The songs whose own cover Kalena put (2.35.0): they show it instead of their album's, which is
 * what every other song shows (one picture per album, loaded once). Read from the copy in
 * Jellyfin when Kalena starts, so it is the same on every device.
 */
object CustomSongCovers {
    @Volatile
    var ids: Set<String> = emptySet()
}

/**
 * The artists whose photo was changed by hand in Kalena (Jorge, 10-nov): their photo in Jellyfin is
 * the one shown everywhere, never Apple Music's over it, and Apple's is never sent over it.
 */
object CustomArtistPhotos {
    @Volatile
    var ids: Set<String> = emptySet()

    fun has(artistId: String?) = artistId != null && artistId in ids
}

/**
 * The artists whose Apple Music pictures were taken away in Kalena (3.6.9, Jorge, 26-nov, Justice:
 * its page in Jellyfin's own app never loads): Kalena never puts or shows Apple's photo, wide
 * picture or logo for them again. Kept on the device and in the user's preferences in Jellyfin.
 */
object NoApplePictures {
    @Volatile
    var ids: Set<String> = emptySet()

    fun has(artistId: String?) = artistId != null && artistId in ids
}

/** An album's details that can be edited from Kalena. */
@Serializable
data class AlbumInfo(
    val title: String,
    val albumArtist: String,
    val year: Int?,
)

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

    // ------------------------------------------------------------------------------ Covers

    /** Reads which songs have a cover of their own ([CustomSongCovers]); once when Kalena starts. */
    suspend fun loadCustomCovers() {
        try {
            CustomSongCovers.ids = backup().keys.filter { it.startsWith(COVER) }.map { it.removePrefix(COVER) }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Without the list the songs show their album's cover, as before.
        }
    }

    /**
     * Puts [jpeg] as the cover of [itemId] in Jellyfin and locks the item, so a scan does not put
     * the old one back. A song ([song]) shows it from now on instead of its album's.
     */
    suspend fun setCover(itemId: String, image: CoverImage, song: Boolean): Outcome<Unit> = outcome {
        val userId = session.activeSession()?.userId ?: throw IllegalStateException()
        // With its own type: an animated WebP or GIF stays animated in Jellyfin (21-oct, point 1).
        val body = android.util.Base64.encodeToString(image.bytes, android.util.Base64.NO_WRAP)
            .toRequestBody(image.mime.toMediaType())
        api.uploadPrimaryImage(itemId, body).orThrow()
        api.updateItem(itemId, JsonObject(api.itemJson(itemId, userId) + mapOf(
            "LockData" to JsonPrimitive(true),
            // Left out, Jellyfin keeps them (3.12.5: 10.11 gives them in another order).
            "ArtistItems" to JsonNull, "AlbumArtists" to JsonNull,
        ))).orThrow()
        if (song) {
            remember(mapOf(COVER + itemId to "1"))
            CustomSongCovers.ids = CustomSongCovers.ids + itemId
        }
    }

    /** The song shows its album's cover again in Kalena (the picture stays in Jellyfin). */
    suspend fun useAlbumCover(songId: String): Outcome<Unit> = outcome {
        forget(COVER + songId)
        CustomSongCovers.ids = CustomSongCovers.ids - songId
    }

    // ------------------------------------------------------------------------------ Albums

    suspend fun albumInfo(albumId: String): Outcome<AlbumInfo> = outcome {
        val userId = session.activeSession()?.userId ?: throw IllegalStateException()
        api.itemJson(albumId, userId).toAlbumInfo()
    }

    /**
     * Saves [edited] in the album (locked) and what changed of it in each of its songs [songIds]
     * (their «Álbum», «Artista del álbum» and «Año»), keeping what each had before so it can be
     * restored.
     */
    suspend fun saveAlbum(albumId: String, original: AlbumInfo, edited: AlbumInfo, songIds: List<String>): Outcome<Unit> = outcome {
        val userId = session.activeSession()?.userId ?: throw IllegalStateException()
        api.updateItem(albumId, api.itemJson(albumId, userId).withAlbum(edited, lock = true)).orThrow()
        val values = mutableMapOf(ALBUM + albumId to json.encodeToString(AlbumInfo.serializer(), edited))
        val first = mutableMapOf(ALBUM_ORIGINAL + albumId to json.encodeToString(AlbumInfo.serializer(), original))
        for (id in songIds) {
            val item = api.itemJson(id, userId)
            val before = item.toInfo()
            val after = before.copy(
                album = if (edited.title.trim() != original.title.trim()) edited.title.trim() else before.album,
                albumArtist = if (edited.albumArtist.trim() != original.albumArtist.trim()) edited.albumArtist.trim() else before.albumArtist,
                year = if (edited.year != original.year) edited.year else before.year,
            )
            if (after == before) continue
            api.updateItem(id, item.with(after, lock = true)).orThrow()
            values[INFO + id] = json.encodeToString(SongInfo.serializer(), after)
            first[INFO_ORIGINAL + id] = json.encodeToString(SongInfo.serializer(), before)
        }
        remember(values, keepFirst = first)
    }

    /** The details the album had before Kalena first edited it, if it was. */
    suspend fun originalAlbum(albumId: String): AlbumInfo? =
        backup()[ALBUM_ORIGINAL + albumId]?.let { runCatching { json.decodeFromString(AlbumInfo.serializer(), it) }.getOrNull() }

    /** Puts the album and its songs [songIds] back as they were before Kalena edited them. */
    suspend fun restoreAlbum(albumId: String, songIds: List<String>): Outcome<Unit> = outcome {
        val original = originalAlbum(albumId) ?: throw IllegalStateException()
        val userId = session.activeSession()?.userId ?: throw IllegalStateException()
        api.updateItem(albumId, api.itemJson(albumId, userId).withAlbum(original, lock = false)).orThrow()
        forget(ALBUM + albumId, ALBUM_ORIGINAL + albumId)
        for (id in songIds) if (originalInfo(id) != null) {
            when (val r = restoreInfo(id)) {
                is Outcome.Failure -> throw com.rubengb.kalena.core.AppException(r.error)
                is Outcome.Success -> Unit
            }
        }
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
        private const val COVER = "cover:"
        private const val ALBUM = "album:"
        private const val ALBUM_ORIGINAL = "album-original:"

        internal fun JsonObject.toAlbumInfo(): AlbumInfo = AlbumInfo(
            title = string("Name").orEmpty(),
            albumArtist = string("AlbumArtist") ?: names("AlbumArtists").firstOrNull().orEmpty(),
            year = int("ProductionYear"),
        )

        /** The album with [info] written in. */
        internal fun JsonObject.withAlbum(info: AlbumInfo, lock: Boolean): JsonObject {
            val albumArtist = info.albumArtist.trim()
            return JsonObject(
                this + mapOf(
                    "Name" to JsonPrimitive(info.title.trim()),
                    "AlbumArtist" to JsonPrimitive(albumArtist),
                    "AlbumArtists" to buildJsonArray { if (albumArtist.isNotEmpty()) add(buildJsonObject { put("Name", JsonPrimitive(albumArtist)) }) },
                    "ProductionYear" to (info.year?.let { JsonPrimitive(it) } ?: JsonNull),
                    "LockData" to JsonPrimitive(lock),
                    "ArtistItems" to JsonNull, // Not edited here: Jellyfin keeps them (3.12.5).
                ),
            )
        }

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
