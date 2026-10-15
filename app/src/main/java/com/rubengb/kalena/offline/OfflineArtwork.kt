package com.rubengb.kalena.offline

import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Covers of downloaded content, stored next to the downloads so they show without connection
 * even if the image cache has been cleared. Each image is fetched once (same item + tag = same
 * file) and the [com.rubengb.kalena.ui.components.Artwork] composable picks the local copy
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

    /**
     * Local copy of [ref], if one was saved: of its still cover (the album's «Miniatura») first,
     * else of the cover itself (saved before the album had one).
     */
    fun pathFor(ref: ArtworkRef?): String? {
        val d = dir ?: return null
        if (ref == null) return null
        return listOf(ref.still(), ref).map(::fileName).firstOrNull { it in present }?.let { File(d, it).path }
    }

    /** Saves the cover as it shows standing still (the album's «Miniatura» if it has one). */
    suspend fun save(cover: ArtworkRef?, client: OkHttpClient) = withContext(Dispatchers.IO) {
        val d = dir ?: return@withContext
        val ref = cover?.still() ?: return@withContext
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
