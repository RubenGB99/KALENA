package com.rubengb.sonora.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.rubengb.sonora.core.AppError
import com.rubengb.sonora.core.AppException
import com.rubengb.sonora.core.Outcome
import com.rubengb.sonora.core.outcome
import com.rubengb.sonora.data.cache.JsonDiskCache
import com.rubengb.sonora.data.jellyfin.JellyfinApi
import com.rubengb.sonora.data.jellyfin.dto.CreatePlaylistRequest
import com.rubengb.sonora.data.jellyfin.dto.UpdatePlaylistRequest
import com.rubengb.sonora.data.session.SessionManager
import com.rubengb.sonora.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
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
        cache.clear()
        _changes.tryEmit(result.id)
        result.id
    }

    suspend fun addSongs(playlistId: String, songIds: List<String>): Outcome<Unit> = outcome {
        songIds.chunked(100).forEach { chunk ->
            api.addToPlaylist(playlistId, chunk.joinToString(","), uid()).orThrow()
        }
        changed(playlistId)
    }

    suspend fun removeEntries(playlistId: String, entryIds: List<String>): Outcome<Unit> = outcome {
        api.removeFromPlaylist(playlistId, entryIds.joinToString(",")).orThrow()
        changed(playlistId)
    }

    suspend fun move(playlistId: String, entryId: String, newIndex: Int): Outcome<Unit> = outcome {
        api.movePlaylistItem(playlistId, entryId, newIndex).orThrow()
        changed(playlistId)
    }

    suspend fun rename(playlistId: String, name: String): Outcome<Unit> = outcome {
        api.updatePlaylist(playlistId, UpdatePlaylistRequest(name = name.trim())).orThrow()
        changed(playlistId)
    }

    suspend fun delete(playlistId: String): Outcome<Unit> = outcome {
        api.deleteItem(playlistId).orThrow()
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
        cache.clear()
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
