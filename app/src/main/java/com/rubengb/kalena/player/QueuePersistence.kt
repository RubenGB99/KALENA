package com.rubengb.kalena.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class PersistedQueue(
    val songs: List<Song>,
    val contexts: List<PlaybackContext?> = emptyList(),
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeatMode: Int,
    val savedAt: Long,
)

/**
 * Saves the queue, current song, position, shuffle and repeat so they survive the app being
 * closed or killed. Stored in the app's private files (not backed up).
 */
class QueuePersistence(private val file: File, private val json: Json) {

    fun snapshot(player: Player): PersistedQueue? {
        val count = player.mediaItemCount
        if (count == 0) return null
        val items = (0 until count).map { player.getMediaItemAt(it) }
        val songs = items.mapNotNull { MediaItems.song(it) }
        if (songs.size != items.size) return null
        return PersistedQueue(
            songs = songs,
            contexts = items.map { MediaItems.context(it) },
            index = player.currentMediaItemIndex.coerceIn(0, count - 1),
            positionMs = player.currentPosition.coerceAtLeast(0),
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            savedAt = System.currentTimeMillis(),
        )
    }

    suspend fun save(queue: PersistedQueue?) = withContext(Dispatchers.IO) {
        try {
            if (queue == null) {
                file.delete()
            } else {
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json.encodeToString(PersistedQueue.serializer(), queue))
                tmp.renameTo(file)
            }
        } catch (_: Exception) {
        }
        Unit
    }

    suspend fun load(): PersistedQueue? = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) null else json.decodeFromString(PersistedQueue.serializer(), file.readText())
        } catch (_: Exception) {
            null
        }
    }

    suspend fun clear() = save(null)

    fun toMediaItems(queue: PersistedQueue): List<MediaItem> =
        queue.songs.mapIndexed { i, song -> MediaItems.fromSong(song, queue.contexts.getOrNull(i)) }
}
