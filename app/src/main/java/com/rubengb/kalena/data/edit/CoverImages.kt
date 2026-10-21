package com.rubengb.kalena.data.edit

import android.content.Context
import android.net.Uri
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.AppException
import com.rubengb.kalena.data.repository.PlaylistRepository

/** A cover ready to go to Jellyfin: its bytes and their type («image/jpeg», «image/gif», «image/webp»). */
class CoverImage(val bytes: ByteArray, val mime: String) {
    val animated: Boolean get() = mime != JPEG
}

/** What a picture from the phone is before it is sent: animated or not (and its type), and how big. */
data class CoverInfo(val animatedMime: String?, val bytes: Long) {
    /** An animated picture this big is asked about first (Jorge's note of 21-oct, point 1). */
    val big: Boolean get() = animatedMime != null && bytes > CoverImages.BIG_BYTES
    val megabytes: String get() = "%.1f".format(java.util.Locale("es", "ES"), bytes / 1_048_576.0)
}

private const val JPEG = "image/jpeg"

/**
 * Covers picked from the phone (Jorge's note of 21-oct, point 1: an animated WebP was uploaded
 * still, also in Jellyfin's web). An animated WebP or GIF goes as it is, untouched, with its own
 * type, so Jellyfin keeps it moving; any other picture is made a JPEG of at most the size asked,
 * as before.
 */
object CoverImages {
    /** Animated pictures bigger than this are asked about before uploading (never shrunk silently). */
    const val BIG_BYTES = 8L * 1_048_576

    /** Whether the picture at [uri] is animated, and how big it is. */
    fun info(context: Context, uri: Uri): CoverInfo {
        val resolver = context.contentResolver
        val size = runCatching {
            resolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
            }
        }.getOrNull()
        // Only the header for a WebP (or anything else); a GIF is read whole to count its frames.
        val head = resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(HEADER_BYTES)
            var got = 0
            while (got < HEADER_BYTES) {
                val n = input.read(buffer, got, HEADER_BYTES - got)
                if (n < 0) break
                got += n
            }
            buffer.copyOf(got)
        } ?: throw AppException(AppError.Unknown)
        val bytes = if (head.size >= 4 && String(head, 0, 4, Charsets.US_ASCII) == "GIF8") {
            resolver.openInputStream(uri)?.use { it.readBytes() } ?: head
        } else head
        // No size from the phone: the file's own length, or counted by reading it through (a WebP's
        // header alone says nothing of it; a GIF or a tiny file was read whole already).
        val whole = bytes !== head || head.size < HEADER_BYTES
        val total = size ?: if (whole) bytes.size.toLong() else {
            runCatching { resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull()?.takeIf { it > 0 }
                ?: resolver.openInputStream(uri)?.use(::countBytes) ?: bytes.size.toLong()
        }
        return CoverInfo(animatedMime(bytes), total)
    }

    /** The picture at [uri] as it goes to Jellyfin: animated as it is; otherwise a JPEG of [maxSize] at most. */
    fun read(context: Context, uri: Uri, maxSize: Int): CoverImage {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw AppException(AppError.Unknown)
        animatedMime(bytes)?.let { return CoverImage(bytes, it) }
        return CoverImage(PlaylistRepository.encodeJpeg(context, uri, maxSize), JPEG)
    }

    /**
     * «image/webp» or «image/gif» when [bytes] are an animated picture; null for a still one. A
     * WebP says so in its header (VP8X, the animation flag); a GIF by having more than one frame,
     * or the loop block animated GIFs carry.
     */
    fun animatedMime(bytes: ByteArray): String? {
        if (bytes.size >= 21 && bytes.ascii(0, 4) == "RIFF" && bytes.ascii(8, 4) == "WEBP" && bytes.ascii(12, 4) == "VP8X") {
            return if (bytes[20].toInt() and WEBP_ANIMATION != 0) "image/webp" else null
        }
        if (bytes.size >= 6 && bytes.ascii(0, 4) == "GIF8") {
            if (bytes.contains("NETSCAPE2.0".toByteArray())) return "image/gif"
            var frames = 0
            for (i in 0 until bytes.size - 2) {
                // A graphic control block before each frame: 0x21 0xF9 0x04.
                if (bytes[i] == 0x21.toByte() && bytes[i + 1] == 0xF9.toByte() && bytes[i + 2] == 0x04.toByte() && ++frames > 1) return "image/gif"
            }
        }
        return null
    }

    private fun countBytes(input: java.io.InputStream): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return total
            total += n
        }
    }

    private const val WEBP_ANIMATION = 0x02
    private const val HEADER_BYTES = 64

    private fun ByteArray.ascii(from: Int, length: Int): String = String(this, from, length, Charsets.US_ASCII)

    private fun ByteArray.contains(part: ByteArray): Boolean {
        outer@ for (i in 0..size - part.size) {
            for (j in part.indices) if (this[i + j] != part[j]) continue@outer
            return true
        }
        return false
    }
}
