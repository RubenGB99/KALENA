package com.rubengb.kalena.data.recognition

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Songs already identified, kept on the device so the same song does not have to be identified
 * (and paid for) again. Only what the provider returned; the Spotify link is kept only when it
 * was offered (it passed [SpotifyLinks.check]). Newest first, at most [MAX_ITEMS]; identifying a
 * song that is already here moves it to the top instead of repeating it.
 */
class IdentifyHistory(private val file: File, private val json: Json) {

    @Serializable
    data class Item(
        val time: Long,
        val title: String,
        val artist: String,
        val album: String? = null,
        val releaseDate: String? = null,
        val artworkUrl: String? = null,
        val isrc: String? = null,
        val spotifyUrl: String? = null,
        val previewUrl: String? = null,
    ) {
        /** Same recording: same ISRC when both have one, otherwise same title and artist. */
        fun sameSongAs(other: Item): Boolean =
            if (isrc != null && other.isrc != null) isrc.equals(other.isrc, ignoreCase = true)
            else title.equals(other.title, ignoreCase = true) && artist.equals(other.artist, ignoreCase = true)
    }

    private val mutex = Mutex()
    private val serializer = ListSerializer(Item.serializer())
    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock { _items.value = read() }
    }

    suspend fun add(song: RecognizedSong, spotifyUrl: String?, time: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val item = Item(time, song.title, song.artist, song.album, song.releaseDate, song.artworkUrl, song.isrc, spotifyUrl, song.previewUrl)
        mutex.withLock {
            val updated = (listOf(item) + read().filterNot { it.sameSongAs(item) }).take(MAX_ITEMS)
            write(updated)
        }
    }

    suspend fun remove(item: Item) = withContext(Dispatchers.IO) {
        mutex.withLock { write(read().filterNot { it.time == item.time && it.sameSongAs(item) }) }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            file.delete()
            _items.value = emptyList()
        }
    }

    private fun read(): List<Item> = try {
        if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
    } catch (e: Exception) {
        // A damaged file must never break the screen: start again.
        emptyList()
    }

    private fun write(items: List<Item>) {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(serializer, items))
        _items.value = items
    }

    companion object {
        const val MAX_ITEMS = 200
    }
}
