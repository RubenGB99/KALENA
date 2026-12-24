package com.rubengb.kalena.data.library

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
 * Biblioteca's pinned row (style Material, prototype of 2-nov): playlists, albums and artists held
 * down in the library and pinned, at most [MAX], newest first, kept on this device.
 */
class LibraryPins(private val file: File, private val json: Json) {
    @Serializable
    data class Pin(
        /** «playlist», «album» or «artist». */
        val kind: String,
        val id: String,
        val title: String,
        val itemId: String? = null,
        val tag: String? = null,
        val imageType: String = "Primary",
        val localPath: String? = null,
    ) {
        val artwork: ArtworkRef? get() = itemId?.let { ArtworkRef(it, tag, imageType) }
    }

    private val mutex = Mutex()
    private val _pins = MutableStateFlow<List<Pin>>(emptyList())
    val pins: StateFlow<List<Pin>> = _pins.asStateFlow()
    @Volatile private var loaded = false

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (loaded) return@withLock
            _pins.value = runCatching { json.decodeFromString(ListSerializer(Pin.serializer()), file.readText()) }.getOrDefault(emptyList())
            loaded = true
        }
    }

    fun isPinned(kind: String, id: String) = _pins.value.any { it.kind == kind && it.id == id }

    /** What [toggle] did. */
    enum class Toggle { PINNED, UNPINNED, FULL }

    /**
     * Pins [pin] at the end of the row, or unpins it when it already was (prototype's `togglePin`);
     * with [MAX] pinned already nothing changes ([Toggle.FULL]: «Quita uno para fijar otro»).
     */
    suspend fun toggle(pin: Pin): Toggle = withContext(Dispatchers.IO) {
        load()
        mutex.withLock {
            val was = _pins.value.any { it.kind == pin.kind && it.id == pin.id }
            if (!was && _pins.value.size >= MAX) return@withLock Toggle.FULL
            val next = if (was) _pins.value.filterNot { it.kind == pin.kind && it.id == pin.id } else _pins.value + pin
            _pins.value = next
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(json.encodeToString(ListSerializer(Pin.serializer()), next))
            }
            if (was) Toggle.UNPINNED else Toggle.PINNED
        }
    }

    /** What is not in Jellyfin any more does not stay pinned with nothing behind (3.13.0). */
    suspend fun remove(ids: Set<String>) { load(); _pins.value.filter { it.id in ids }.forEach { toggle(it) } }

    companion object {
        const val MAX = 8
    }
}
