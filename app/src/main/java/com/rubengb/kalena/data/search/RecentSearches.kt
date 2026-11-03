package com.rubengb.kalena.data.search

import com.rubengb.kalena.domain.model.ArtworkRef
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
 * Buscar's «Recientes» (style Material, prototype of 2-nov): what was opened from a search, newest
 * first, at most [MAX] — an artist, an album, a playlist or a song, with its picture — so it is one
 * touch away next time. Kept on this device only.
 */
class RecentSearches(private val file: File, private val json: Json) {
    @Serializable
    data class Item(
        /** «artist», «album», «playlist» or «song». */
        val kind: String,
        val id: String,
        val title: String,
        val itemId: String? = null,
        val tag: String? = null,
        val imageType: String = "Primary",
        /** A song: the album it is in (to play it from there). */
        val albumId: String? = null,
    ) {
        val artwork: ArtworkRef? get() = itemId?.let { ArtworkRef(it, tag, imageType) }
    }

    private val mutex = Mutex()
    private val _items = MutableStateFlow<List<Item>>(emptyList())
    val items: StateFlow<List<Item>> = _items.asStateFlow()
    @Volatile private var loaded = false

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (loaded) return@withLock
            _items.value = runCatching { json.decodeFromString(ListSerializer(Item.serializer()), file.readText()) }.getOrDefault(emptyList())
            loaded = true
        }
    }

    suspend fun add(item: Item) = change { listOf(item) + it.filterNot { o -> o.kind == item.kind && o.id == item.id } }

    suspend fun remove(item: Item) = change { it.filterNot { o -> o.kind == item.kind && o.id == item.id } }

    suspend fun clear() = change { emptyList() }

    private suspend fun change(f: (List<Item>) -> List<Item>) = withContext(Dispatchers.IO) {
        load()
        mutex.withLock {
            val next = f(_items.value).take(MAX)
            _items.value = next
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(json.encodeToString(ListSerializer(Item.serializer()), next))
            }
        }
    }

    companion object {
        const val MAX = 12
    }
}
