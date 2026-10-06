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
 *
 * The same history is shared by the user's devices through their Jellyfin account
 * ([IdentifyHistorySync]); removals and «clear» are remembered ([Snapshot.removed],
 * [Snapshot.clearedAt]) so they reach the other devices instead of coming back from them.
 */
class IdentifyHistory(
    private val file: File,
    private val json: Json,
    private val now: () -> Long = System::currentTimeMillis,
) {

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
        fun sameSongAs(other: Item): Boolean = sameSong(isrc, title, artist, other.isrc, other.title, other.artist)
    }

    /** A song taken out of the history at [at] (it comes back only if identified again later). */
    @Serializable
    data class Removal(
        val at: Long,
        val title: String,
        val artist: String,
        val isrc: String? = null,
    ) {
        fun matches(item: Item): Boolean = sameSong(isrc, title, artist, item.isrc, item.title, item.artist)
    }

    /** Everything that is stored (on the device and in the user's Jellyfin account). */
    @Serializable
    data class Snapshot(
        val items: List<Item> = emptyList(),
        val removed: List<Removal> = emptyList(),
        /** «Clear» at this time: anything identified up to then is gone on every device. */
        val clearedAt: Long = 0,
    )

    private val mutex = Mutex()
    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock { _items.value = read().items }
    }

    suspend fun add(song: RecognizedSong, spotifyUrl: String?, time: Long = now()) = withContext(Dispatchers.IO) {
        val item = Item(time, song.title, song.artist, song.album, song.releaseDate, song.artworkUrl, song.isrc, spotifyUrl, song.previewUrl)
        mutex.withLock {
            val current = read()
            write(current.copy(items = (listOf(item) + current.items.filterNot { it.sameSongAs(item) }).take(MAX_ITEMS)))
        }
    }

    suspend fun remove(item: Item) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = read()
            val removal = Removal(maxOf(now(), item.time), item.title, item.artist, item.isrc)
            write(
                current.copy(
                    items = current.items.filterNot { it.time == item.time && it.sameSongAs(item) },
                    removed = (listOf(removal) + current.removed).take(MAX_REMOVED),
                )
            )
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = read()
            write(Snapshot(clearedAt = maxOf(now(), current.items.maxOfOrNull { it.time } ?: 0L)))
        }
    }

    /** What is stored now (for [IdentifyHistorySync]). */
    suspend fun snapshot(): Snapshot = withContext(Dispatchers.IO) { mutex.withLock { read() } }

    /**
     * Joins [other] (the copy in the user's account) into this device's history and returns the
     * result, which is also what should be stored there.
     */
    suspend fun mergeWith(other: Snapshot): Snapshot = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = read()
            val merged = merge(current, other)
            if (merged != current) write(merged)
            merged
        }
    }

    private fun read(): Snapshot = try {
        if (!file.exists()) {
            Snapshot()
        } else {
            val text = file.readText()
            // Up to 1.7.1 the file was the bare list of items.
            if (text.trimStart().startsWith("[")) Snapshot(items = json.decodeFromString(ListSerializer(Item.serializer()), text))
            else json.decodeFromString(Snapshot.serializer(), text)
        }
    } catch (e: Exception) {
        // A damaged file must never break the screen: start again.
        Snapshot()
    }

    private fun write(snapshot: Snapshot) {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(Snapshot.serializer(), snapshot))
        _items.value = snapshot.items
    }

    companion object {
        const val MAX_ITEMS = 200
        const val MAX_REMOVED = 200

        private fun sameSong(isrcA: String?, titleA: String, artistA: String, isrcB: String?, titleB: String, artistB: String): Boolean =
            if (isrcA != null && isrcB != null) isrcA.equals(isrcB, ignoreCase = true)
            else titleA.equals(titleB, ignoreCase = true) && artistA.equals(artistB, ignoreCase = true)

        /**
         * Two copies of the history joined: every song once (its latest identification), newest
         * first, without what was removed or cleared on either side after it was identified.
         */
        fun merge(a: Snapshot, b: Snapshot): Snapshot {
            val clearedAt = maxOf(a.clearedAt, b.clearedAt)
            val removed = (a.removed + b.removed)
                .filter { it.at > clearedAt }
                .distinct()
                .sortedByDescending { it.at }
                .take(MAX_REMOVED)
            val items = mutableListOf<Item>()
            for (item in (a.items + b.items).sortedByDescending { it.time }) {
                if (item.time <= clearedAt) continue
                if (removed.any { it.matches(item) && it.at >= item.time }) continue
                if (items.any { it.sameSongAs(item) }) continue
                items += item
                if (items.size == MAX_ITEMS) break
            }
            return Snapshot(items, removed, clearedAt)
        }
    }
}
