package com.rubengb.kalena.data.cache

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/** The phone's small cache of answers, for what is shared with it ([com.rubengb.kalena.data.artwork.AppleLooks]); that one is Android's. */
class JsonDiskCache(private val dir: File, private val json: Json) {
    suspend fun <T> get(key: String, serializer: KSerializer<T>): T? = withContext(Dispatchers.IO) {
        runCatching { fileFor(key).takeIf { it.exists() }?.readText()?.let { json.decodeFromString(serializer, it) } }.getOrNull()
    }

    suspend fun <T> put(key: String, serializer: KSerializer<T>, value: T): Unit = withContext(Dispatchers.IO) {
        runCatching { dir.mkdirs(); fileFor(key).writeText(json.encodeToString(serializer, value)) }
        Unit
    }

    private fun fileFor(key: String) = File(dir, MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) } + ".json")
}
