package com.rubengb.kalena.data.artwork

import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

/**
 * Animated covers (animated WebP or GIF uploaded to Jellyfin). Kalena normally asks Jellyfin for a
 * resized copy of each picture, which comes back still; for the big covers (player and the header
 * of an album or playlist) it first reads only the first bytes of the original file to see if it
 * moves, and only then loads the original. The answer is remembered per picture (its tag changes
 * when the picture does).
 */
class AnimatedCovers(private val client: OkHttpClient) {

    private val known = ConcurrentHashMap<String, Boolean>()

    /** What is already known about [ref], without asking Jellyfin: its file if animated, else null. */
    fun knownAnimatedUrl(ref: ArtworkRef): String? =
        if (known["${ref.itemId}:${ref.tag}:${ref.type}"] == true) JellyfinUrls.originalImage(ref.itemId, ref.tag, ref.type) else null

    /** The original file of [ref] if it is animated, null otherwise (or if it cannot be read). */
    suspend fun animatedUrl(ref: ArtworkRef): String? {
        val key = "${ref.itemId}:${ref.tag}:${ref.type}"
        val url = JellyfinUrls.originalImage(ref.itemId, ref.tag, ref.type)
        known[key]?.let { return if (it) url else null }
        val animated = withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).header("Range", "bytes=0-$HEADER_BYTES").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val source = response.body?.source() ?: return@use null
                    source.request(HEADER_BYTES.toLong())
                    val head = source.buffer.snapshot().toByteArray().copyOf(HEADER_BYTES)
                    isAnimated(head)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        } ?: return null
        known[key] = animated
        return if (animated) url else null
    }

    companion object {
        private const val HEADER_BYTES = 32

        /**
         * An animated WebP (RIFF…WEBP with a VP8X chunk whose animation flag is set) or a GIF
         * (a GIF with a single frame simply shows still).
         */
        fun isAnimated(head: ByteArray): Boolean {
            fun text(at: Int, value: String) = head.size >= at + value.length && value.indices.all { head[at + it] == value[it].code.toByte() }
            if (text(0, "GIF8")) return true
            return text(0, "RIFF") && text(8, "WEBP") && text(12, "VP8X") && head.size > 20 && (head[20].toInt() and 0x02) != 0
        }
    }
}
