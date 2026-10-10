package com.rubengb.kalena.data.edit

import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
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

/** What this user may change in Jellyfin. */
data class EditPermissions(val info: Boolean, val lyrics: Boolean) {
    val any: Boolean get() = info || lyrics
}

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

sealed interface LyricsSaveResult {
    data object Saved : LyricsSaveResult
    /** Jellyfin keeps showing a lyrics file next to the song instead of the new lyrics. */
    data object Shadowed : LyricsSaveResult
    data class Failed(val error: AppError) : LyricsSaveResult
}

/**
 * Edits a song's details and lyrics in Jellyfin, so the change is the same in every app.
 *
 * - Every save also **locks** the song in Jellyfin (the lock of «Editar metadatos»): scans and
 *   «Reemplazar todos los metadatos» then leave it as it was edited. The audio file itself is
 *   never written.
 * - Lyrics are uploaded to Jellyfin, which keeps them as the song's lyrics file; afterwards
 *   Kalena reads them back to be sure they are the ones shown (a lyrics file next to the song
 *   can win over them: [LyricsSaveResult.Shadowed]).
 * - A copy of each edit and of what the song had before is kept in the user's own data in
 *   Jellyfin («kalena-edits»): if something ever puts the old lyrics back, Kalena puts the edited
 *   ones again ([reconcileLyrics]), and the original can always be restored.
 */
class SongEditor(
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val lyrics: LyricsRepository,
    private val json: Json,
) {
    private val mutex = Mutex()
    /** The copy in Jellyfin, read once per session (null: not read yet). */
    private var backup: MutableMap<String, String>? = null
    private var backupUser: String? = null
    private var canLyrics: Boolean? = null

    suspend fun permissions(): EditPermissions = try {
        val policy = api.me().policy
        val admin = policy?.isAdministrator == true
        EditPermissions(info = admin, lyrics = admin || policy?.enableLyricManagement == true).also { canLyrics = it.lyrics }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        EditPermissions(info = false, lyrics = false)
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

    // ------------------------------------------------------------------------------ Lyrics

    /** The lyrics as Kalena shows them now (Jellyfin, or the external source), or null. */
    suspend fun currentLyrics(song: Song): Lyrics? = (lyrics.lyricsFor(song) as? LyricsResult.Found)?.lyrics

    /**
     * [keepCopy] false: the lyrics are not copied to «kalena-edits» (it holds whole lyrics and is
     * sent again on every save, so that is only for edits made by hand, not for «Karaoke para toda
     * la biblioteca»); only that the song had none is noted, so «Recuperar original» still leaves
     * it as it was.
     */
    suspend fun saveLyrics(song: Song, edited: Lyrics, original: Lyrics?, keepCopy: Boolean = true): LyricsSaveResult {
        val lrc = LrcWriter.write(edited)
        return try {
            upload(song.id, lrc)
            // Locked, so «Reemplazar todos los metadatos» does not bring back the file's own lyrics.
            lock(song.id)
            if (keepCopy) {
                remember(
                    mapOf(LYRICS + song.id to lrc),
                    keepFirst = mapOf(LYRICS_ORIGINAL + song.id to (original?.let { LrcWriter.write(it) } ?: NO_LYRICS)),
                )
            } else if (original == null) {
                remember(emptyMap(), keepFirst = mapOf(LYRICS_ORIGINAL + song.id to NO_LYRICS))
            }
            lyrics.invalidate(song.id)
            val wanted = LrcWriter.fingerprint(edited)
            // Jellyfin may still be refreshing the song (after its details were saved, a scan…) and
            // show the old lyrics for a moment: it is asked again, and the lyrics sent once more.
            var shown = settled(song.id, wanted)
            if (LrcWriter.fingerprint(shown) != wanted) {
                upload(song.id, lrc)
                shown = settled(song.id, wanted)
            }
            lastReadBack = shown?.lines?.joinToString(" / ") { it.text }
            if (LrcWriter.fingerprint(shown) == wanted) {
                lyrics.replace(song.id, shown ?: edited)
                LyricsSaveResult.Saved
            } else {
                LyricsSaveResult.Shadowed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LyricsSaveResult.Failed(AppError.from(e))
        }
    }

    /** The lyrics the song had before Kalena first edited them (null: none were saved). */
    suspend fun originalLyrics(songId: String): String? = backup()[LYRICS_ORIGINAL + songId]

    /** Puts the original lyrics back (or none, if the song had none). */
    suspend fun restoreLyrics(song: Song): LyricsSaveResult {
        val original = originalLyrics(song.id) ?: return LyricsSaveResult.Failed(AppError.NotFound)
        return try {
            if (original == NO_LYRICS) api.deleteLyrics(song.id).orThrow() else upload(song.id, original)
            forget(LYRICS + song.id, LYRICS_ORIGINAL + song.id)
            lyrics.invalidate(song.id)
            lyrics.forget(song.id)
            LyricsSaveResult.Saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LyricsSaveResult.Failed(AppError.from(e))
        }
    }

    /**
     * Called when lyrics arrive from Jellyfin: if they are the original ones again for a song
     * whose lyrics were edited (a «reemplazar todos los metadatos» without the lock, another
     * app…), the edited lyrics go back to Jellyfin and are the ones shown. Any other change
     * made since (in Jellyfin's web, another device) is respected.
     */
    suspend fun reconcileLyrics(songId: String, fetched: Lyrics?): Lyrics? {
        val map = runCatching { backup() }.getOrNull() ?: return fetched
        val edited = map[LYRICS + songId] ?: return fetched
        val original = map[LYRICS_ORIGINAL + songId]
        val originalPrint = if (original == null || original == NO_LYRICS) "" else LrcWriter.fingerprint(parse(original))
        if (LrcWriter.fingerprint(fetched) != originalPrint) return fetched
        val restored = parse(edited) ?: return fetched
        if (canLyrics != false) runCatching { upload(songId, edited); lock(songId) }
        return restored
    }

    // ------------------------------------------------------------------------------ Jellyfin

    private suspend fun upload(songId: String, lrc: String) {
        // Named after the audio file, as Jellyfin names lyrics files («01 Canción.lrc»).
        val base = try {
            session.activeSession()?.userId?.let { api.itemJson(songId, it).string("Path") }
                ?.substringAfterLast('/')?.substringAfterLast('\\')?.substringBeforeLast('.')
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val name = (base?.takeIf { it.isNotBlank() } ?: "lyrics") + ".lrc"
        api.uploadLyrics(songId, name, lrc.toRequestBody("text/plain; charset=utf-8".toMediaType())).orThrow()
    }

    /** Locks the song (needs administrator rights: without them the lyrics still save). */
    private suspend fun lock(songId: String) {
        val userId = session.activeSession()?.userId ?: return
        try {
            val item = api.itemJson(songId, userId)
            if ((item["LockData"] as? JsonPrimitive)?.content == "true") return
            api.updateItem(songId, JsonObject(item + ("LockData" to JsonPrimitive(true)))).orThrow()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    /** What Jellyfin showed the last time lyrics were saved (for the end-to-end test's log). */
    @Volatile
    var lastReadBack: String? = null
        private set

    /** The lyrics Jellyfin shows, asked a few times until they are [wanted] (or it gives up). */
    private suspend fun settled(songId: String, wanted: String): Lyrics? {
        var shown: Lyrics? = null
        for (wait in READ_BACK_WAITS_MS) {
            kotlinx.coroutines.delay(wait)
            shown = readBack(songId)
            if (LrcWriter.fingerprint(shown) == wanted) break
        }
        return shown
    }

    private suspend fun readBack(songId: String): Lyrics? = try {
        Lyrics.fromJellyfin(api.lyrics(songId))
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        if (e.code() == 404) null else throw e
    }

    private fun parse(lrc: String): Lyrics? = LrcParser.parse(lrc, "Jellyfin") ?: LrcParser.plain(lrc, "Jellyfin")

    /**
     * The copy in Jellyfin. [fresh] reads it again: others write to it too (Kalena on another
     * device, the «Kalena Letras» add-on), so it is always re-read right before changing it.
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
        private const val LYRICS = "lyrics:"
        private const val LYRICS_ORIGINAL = "lyrics-original:"
        /** The song had no lyrics before its first edit. */
        private const val NO_LYRICS = "\u0000"
        private val READ_BACK_WAITS_MS = listOf(0L, 400L, 800L, 1_500L)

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
