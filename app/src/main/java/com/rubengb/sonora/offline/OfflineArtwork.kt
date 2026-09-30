package com.rubengb.sonora.offline

import com.rubengb.sonora.data.jellyfin.JellyfinUrls
import com.rubengb.sonora.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Covers of downloaded content, stored next to the downloads so they show without connection
 * even if the image cache has been cleared. Each image is fetched once (same item + tag = same
 * file) and the [com.rubengb.sonora.ui.components.Artwork] composable picks the local copy
 * automatically.
 */
object OfflineArtwork {
    private var dir: File? = null
    private val present = ConcurrentHashMap.newKeySet<String>()

    fun init(directory: File) {
        directory.mkdirs()
        dir = directory
        directory.listFiles()?.forEach { present += it.name }
    }

    private fun fileName(ref: ArtworkRef) = "${ref.itemId}_${ref.type}_${ref.tag ?: "x"}.jpg"

    /** Local copy of [ref], if one was saved. */
    fun pathFor(ref: ArtworkRef?): String? {
        val d = dir ?: return null
        if (ref == null) return null
        val name = fileName(ref)
        return if (name in present) File(d, name).path else null
    }

    suspend fun save(ref: ArtworkRef?, client: OkHttpClient) = withContext(Dispatchers.IO) {
        val d = dir ?: return@withContext
        if (ref == null) return@withContext
        val name = fileName(ref)
        if (name in present) return@withContext
        try {
            val request = Request.Builder().url(JellyfinUrls.image(ref.itemId, ref.tag, 800, ref.type)).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use
                val tmp = File(d, "$name.tmp")
                response.body?.byteStream()?.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (tmp.length() > 0 && tmp.renameTo(File(d, name))) present += name
            }
        } catch (_: Exception) {
            // Best effort: the regular image cache is still there.
        }
    }
}
