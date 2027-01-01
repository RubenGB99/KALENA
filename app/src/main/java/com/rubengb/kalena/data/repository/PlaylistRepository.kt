package com.rubengb.kalena.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.AppException
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.cache.JsonDiskCache
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.dto.CreatePlaylistRequest
import com.rubengb.kalena.data.jellyfin.dto.UpdatePlaylistRequest
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.File

/** Playlist editing. All changes are made in Jellyfin, so they appear on every client. */
class PlaylistRepository(
    private val context: Context,
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val cache: JsonDiskCache,
    private val settings: SettingsRepository,
) {
    /** Emits the id of a playlist that changed locally so open screens can refresh. */
    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val changes: SharedFlow<String> = _changes

    private fun uid() = session.activeSession()?.userId ?: throw AppException(AppError.SessionExpired)

    suspend fun create(name: String, songIds: List<String>): Outcome<String> = outcome {
        val result = api.createPlaylist(CreatePlaylistRequest(name = name.trim(), ids = songIds, userId = uid()))
        cache.clear(keep = setOf(LibraryRepository.ENTRIES_KEY, LibraryRepository.OVERVIEW_KEY))
        _changes.tryEmit(result.id)
        result.id
    }

    /** What [addSongs] did: how many songs went in, and how many were there already. */
    data class Added(val added: Int, val already: Int)

    /**
     * Adds [songIds] to the playlist, each only if it is not there yet (Jorge's note of 16-oct,
     * point 10: «Maniac» three times in «ClassicFest»). Checked by Jellyfin's id, not the title,
     * so two versions of a song can both be there.
     */
    suspend fun addSongs(playlistId: String, songIds: List<String>): Outcome<Added> = outcome {
        val there = contents(playlistId).keys
        val wanted = songIds.distinct().filterNot { it in there }
        // «Orden personalizado» (Jorge, 6-dic, said again at 21:00: «al principio, no al final, y
        // solo con Orden personalizado»): the new ones go first, in the order added. In the other
        // orders the list sorts itself, so Jellyfin's own place (the end) is left as it is.
        val onTop = wanted.isNotEmpty() && runCatching {
            com.rubengb.kalena.data.settings.PlaylistSortStore(context).sort(playlistId).first() == com.rubengb.kalena.data.settings.PlaylistSort.CUSTOM
        }.getOrDefault(false)
        val before = if (onTop) entryIds(playlistId) else emptyList()
        wanted.chunked(100).forEach { chunk ->
            api.addToPlaylist(playlistId, chunk.joinToString(","), uid()).orThrow()
        }
        if (onTop) {
            val after = entryIds(playlistId)
            val bySong = contents(playlistId)
            val fresh = after.filterNot { it in before }
            val inOrder = wanted.flatMap { id -> bySong[id].orEmpty().filter { it in fresh } }
            val added = inOrder + fresh.filterNot { it in inOrder }
            val rest = before.filter { it in after }
            if (after != added + rest && added.isNotEmpty()) {
                // One song at a time (review: Jellyfin's moves are worked out one or two at a
                // time, an album of three or more at once could not be placed). Added anyway if
                // moving fails: they stay where Jellyfin put them.
                runCatching {
                    moves.lock()
                    try {
                        for (k in added.indices) {
                            val placed = added.take(k + 1)
                            reorderNow(playlistId, placed + (added.drop(k + 1) + rest).let { left -> after.filter { it in left } })
                        }
                    } finally { moves.unlock() }
                }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            }
        }
        if (wanted.isNotEmpty()) changed(playlistId)
        Added(wanted.size, songIds.distinct().size - wanted.size)
    }

    /** The songs in the playlist (Jellyfin's id) and their entries in it. */
    suspend fun contents(playlistId: String): Map<String, List<String>> {
        val out = LinkedHashMap<String, MutableList<String>>()
        var start = 0
        while (true) {
            val page = api.playlistItems(
                playlistId,
                mapOf("userId" to uid(), "startIndex" to start.toString(), "limit" to "500", "enableImages" to "false", "enableUserData" to "false"),
            )
            page.items.forEach { out.getOrPut(it.id) { mutableListOf() } += (it.playlistItemId ?: it.id) }
            start += page.items.size
            if (page.items.isEmpty() || start >= page.totalRecordCount || start >= 5_000) break
        }
        return out
    }

    /** Takes [songId] out of the playlist (every time it is there). */
    suspend fun removeSong(playlistId: String, songId: String): Outcome<Unit> = outcome {
        val entries = contents(playlistId)[songId].orEmpty()
        if (entries.isNotEmpty()) {
            api.removeFromPlaylist(playlistId, entries.joinToString(",")).orThrow()
            changed(playlistId)
        }
    }

    suspend fun removeEntries(playlistId: String, entryIds: List<String>): Outcome<Unit> = outcome {
        // Many at once go in parts (Jellyfin reads them from the address, which has a limit), all of
        // them even if the page is left, and said once: a page read again halfway showed the rest.
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
            try {
                entryIds.chunked(80).forEach { api.removeFromPlaylist(playlistId, it.joinToString(",")).orThrow() }
            } finally {
                changed(playlistId)
            }
        }
    }

    /**
     * Puts the playlist in the order [wanted] (its entry ids, the same ones in another order: one
     * song moved). Jellyfin's own move does not land where asked in every version (see
     * [PlaylistMoves]), so the move is worked out for the server's way, and what the server then
     * holds is read back: if it is not the wanted order yet, the next likely way is tried.
     */
    suspend fun reorder(playlistId: String, wanted: List<String>): Outcome<Unit> = outcome {
        // One at a time: quick taps on the arrows each wait for the one before.
        moves.lock()
        try { reorderNow(playlistId, wanted) } finally { moves.unlock() }
    }

    private val moves = kotlinx.coroutines.sync.Mutex()

    private suspend fun reorderNow(playlistId: String, wanted: List<String>) {
        val version = runCatching { api.publicInfo().version }.getOrNull()
        val models = (knownModel?.let { listOf(it) }.orEmpty() + PlaylistMoves.modelsFor(version)).distinct()
        var current = entryIds(playlistId)
        var done = current == wanted
        for (model in models) {
            if (done) break
            val steps = PlaylistMoves.movesFor(model, current, wanted) ?: continue
            for ((entry, index) in steps) api.movePlaylistItem(playlistId, entry, index).orThrow()
            current = entryIds(playlistId)
            if (current == wanted) {
                knownModel = model
                done = true
            }
        }
        changed(playlistId)
        if (!done) throw AppException(AppError.Message("Jellyfin no ha podido mover la canción. Vuelve a intentarlo."))
    }

    /** The way this server moves songs, once seen to work. */
    @Volatile private var knownModel: PlaylistMoves.Model? = null

    /** The playlist's entry ids, in its order in Jellyfin. */
    private suspend fun entryIds(playlistId: String): List<String> {
        val ids = mutableListOf<String>()
        var start = 0
        while (true) {
            val page = api.playlistItems(
                playlistId,
                mapOf("userId" to uid(), "startIndex" to start.toString(), "limit" to "500", "enableImages" to "false", "enableUserData" to "false"),
            )
            ids += page.items.map { it.playlistItemId ?: it.id }
            start += page.items.size
            if (page.items.isEmpty() || start >= page.totalRecordCount || start >= 5_000) break
        }
        return ids
    }

    suspend fun rename(playlistId: String, name: String): Outcome<Unit> = outcome {
        api.updatePlaylist(playlistId, UpdatePlaylistRequest(name = name.trim())).orThrow()
        changed(playlistId)
    }

    private val _deleted = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    /** Deleted from here: gone at once from what was read before (3.13.0: the first of «Todo» opened again by itself). */
    val deleted: kotlinx.coroutines.flow.StateFlow<Set<String>> = _deleted

    suspend fun delete(playlistId: String): Outcome<Unit> = outcome {
        api.deleteItem(playlistId).orThrow()
        _deleted.value += playlistId
        changed(playlistId)
    }

    /**
     * Custom cover. Uploading images to Jellyfin requires administrator rights; for other users
     * the cover is stored locally on this device only (and the UI says so).
     */
    suspend fun setCover(playlistId: String, image: Uri, uploadToServer: Boolean): Outcome<Boolean> = outcome {
        val jpeg = withContext(Dispatchers.IO) { encodeJpeg(context, image, 1000) }
        if (uploadToServer) {
            val body = Base64.encodeToString(jpeg, Base64.NO_WRAP).toRequestBody("image/jpeg".toMediaType())
            api.uploadPrimaryImage(playlistId, body).orThrow()
            settings.update { it.copy(localPlaylistCovers = it.localPlaylistCovers - playlistId) }
            changed(playlistId)
            true
        } else {
            val file = withContext(Dispatchers.IO) {
                File(context.filesDir, "covers").apply { mkdirs() }.let { dir ->
                    File(dir, "$playlistId-${System.currentTimeMillis()}.jpg").apply { writeBytes(jpeg) }
                }
            }
            settings.update { s ->
                s.localPlaylistCovers[playlistId]?.let { old -> File(old).delete() }
                s.copy(localPlaylistCovers = s.localPlaylistCovers + (playlistId to file.absolutePath))
            }
            changed(playlistId)
            false
        }
    }

    suspend fun clearLocalCover(playlistId: String) {
        settings.update { s ->
            s.localPlaylistCovers[playlistId]?.let { File(it).delete() }
            s.copy(localPlaylistCovers = s.localPlaylistCovers - playlistId)
        }
        changed(playlistId)
    }

    private suspend fun changed(playlistId: String) {
        cache.clear(keep = setOf(LibraryRepository.ENTRIES_KEY, LibraryRepository.OVERVIEW_KEY))
        _changes.tryEmit(playlistId)
    }

    private fun Response<Unit>.orThrow() {
        if (!isSuccessful) throw retrofit2.HttpException(this)
    }

    companion object {
        /** Downscales and re-encodes a picked image (keeps uploads small, strips EXIF metadata). */
        fun encodeJpeg(context: Context, uri: Uri, maxSize: Int): ByteArray {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= maxSize && bounds.outHeight / (sample * 2) >= maxSize) sample *= 2
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: throw AppException(AppError.Unknown)
            val scale = maxSize.toFloat() / maxOf(bitmap.width, bitmap.height)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
            } else bitmap
            return ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.toByteArray()
            }
        }
    }
}
