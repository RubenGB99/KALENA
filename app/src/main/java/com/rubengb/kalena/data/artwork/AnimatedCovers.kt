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
    /** Width and height of the animated ones, read from the same first bytes. */
    private val sizes = ConcurrentHashMap<String, Pair<Int, Int>>()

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
                    if (isAnimated(head)) sizeOf(head)?.let { sizes[key] = it }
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

    /** Width and height of [ref] if it is an animated file, null otherwise (or if unknown). */
    suspend fun animatedSize(ref: ArtworkRef): Pair<Int, Int>? {
        animatedUrl(ref) ?: return null
        return sizes["${ref.itemId}:${ref.tag}:${ref.type}"]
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

        /** Width and height of a GIF or of a WebP with a VP8X chunk, from its first bytes; null otherwise. */
        fun sizeOf(head: ByteArray): Pair<Int, Int>? {
            fun u(at: Int) = head[at].toInt() and 0xFF
            fun text(at: Int, value: String) = head.size >= at + value.length && value.indices.all { head[at + it] == value[it].code.toByte() }
            if (text(0, "GIF8") && head.size >= 10) return (u(6) or (u(7) shl 8)) to (u(8) or (u(9) shl 8))
            if (text(0, "RIFF") && text(8, "WEBP") && text(12, "VP8X") && head.size >= 30) {
                return (1 + (u(24) or (u(25) shl 8) or (u(26) shl 16))) to (1 + (u(27) or (u(28) shl 8) or (u(29) shl 16)))
            }
            return null
        }
    }
}
