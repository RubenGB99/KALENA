package com.rubengb.sonora.data.cache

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
 * server. Entries are invalidated by Jellyfin WebSocket events ([com.rubengb.sonora.data.sync]).
 * Lives in the app's private cache dir (never backed up).
 */
class JsonDiskCache(private val dir: File, private val json: Json) {

    private val memory = LruCache<String, String>(64)

    init {
        dir.mkdirs()
    }

    suspend fun <T> get(key: String, serializer: KSerializer<T>): T? = withContext(Dispatchers.IO) {
        val text = memory.get(key) ?: fileFor(key).takeIf { it.exists() }?.readText()?.also { memory.put(key, it) }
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
        } catch (_: Exception) {
            // Cache is best-effort.
        }
        Unit
    }

    suspend fun remove(key: String): Unit = withContext(Dispatchers.IO) {
        memory.remove(key)
        fileFor(key).delete()
        Unit
    }

    suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        memory.evictAll()
        dir.listFiles()?.forEach { it.delete() }
        Unit
    }

    private fun fileFor(key: String): File {
        val digest = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
        return File(dir, digest.joinToString("") { "%02x".format(it) } + ".json")
    }
}
