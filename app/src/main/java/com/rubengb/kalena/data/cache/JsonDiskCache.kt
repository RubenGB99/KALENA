package com.rubengb.kalena.data.cache

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Small metadata cache (home sections, album/artist/playlist pages). Used with a
 * stale-while-revalidate strategy: screens render instantly from cache and refresh from the
 * server. Entries are invalidated by Jellyfin WebSocket events ([com.rubengb.kalena.data.sync]).
 * Lives in the app's private cache dir (never backed up).
 */
class JsonDiskCache(
    private val dir: File,
    private val json: Json,
    /** Maximum number of entries kept on disk (0 = no limit). The least recently used go first. */
    private val maxEntries: Int = 0,
) {

    private val memory = LruCache<String, String>(64)

    /** Goes up each time something is removed or all is cleared: copies made before are stale. */
    @Volatile
    var generation: Int = 0
        private set
    private var writesSinceTrim = TRIM_EVERY

    init {
        dir.mkdirs()
    }

    suspend fun <T> get(key: String, serializer: KSerializer<T>): T? = withContext(Dispatchers.IO) {
        val text = memory.get(key) ?: fileFor(key).takeIf { it.exists() }?.let { file ->
            // Reading counts as a use, so the limit removes what has not been needed for longest.
            if (maxEntries > 0) file.setLastModified(System.currentTimeMillis())
            file.readText()
        }?.also { memory.put(key, it) }
        text?.let {
            try {
                json.decodeFromString(serializer, it)
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun <T> put(key: String, serializer: KSerializer<T>, value: T): Unit = withContext(Dispatchers.IO) {
        val text = json.encodeToString(serializer, value)
        memory.put(key, text)
        try {
            val file = fileFor(key)
            val tmp = File(dir, file.name + ".tmp")
            tmp.writeText(text)
            tmp.renameTo(file)
            if (maxEntries > 0 && ++writesSinceTrim >= TRIM_EVERY) {
                writesSinceTrim = 0
                trim()
            }
        } catch (_: Exception) {
            // Cache is best-effort.
        }
        Unit
    }

    suspend fun contains(key: String): Boolean = withContext(Dispatchers.IO) {
        memory.get(key) != null || fileFor(key).exists()
    }

    /** Number of entries and bytes used on disk. */
    suspend fun usage(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val files = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
        files.size to files.sumOf { it.length() }
    }

    private fun trim() {
        val files = dir.listFiles { f -> f.name.endsWith(".json") } ?: return
        if (files.size <= maxEntries) return
        files.sortedBy { it.lastModified() }.take(files.size - maxEntries).forEach { it.delete() }
        memory.evictAll()
    }

    suspend fun remove(key: String): Unit = withContext(Dispatchers.IO) {
        generation++
        memory.remove(key)
        fileFor(key).delete()
        Unit
    }

    suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        generation++
        memory.evictAll()
        dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    private companion object {
        /** The directory is only scanned every few writes. */
        const val TRIM_EVERY = 25
    }

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return File(dir, digest.joinToString("") { "%02x".format(it) } + ".json")
    }
}
