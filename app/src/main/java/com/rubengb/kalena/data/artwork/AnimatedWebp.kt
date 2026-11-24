package com.rubengb.kalena.data.artwork

import java.io.ByteArrayOutputStream

/**
 * An animated WebP put together by hand from still WebP pictures (3.6.0, Jorge, 24-nov: the
 * moving covers of Apple Music in Jellyfin «como las pongo yo a mano»). Android writes still WebP
 * ([android.graphics.Bitmap.compress]) but not animated ones: each frame is compressed on its own and
 * its picture data (the «VP8 » chunk, with «ALPH» if it had one) goes into an «ANMF» frame of the
 * file. Every frame fills the whole picture, so none is blended over the one before.
 *
 * Format: https://developers.google.com/speed/webp/docs/riff_container
 */
class AnimatedWebp(private val width: Int, private val height: Int) {
    private val frames = ByteArrayOutputStream()
    var count = 0
        private set

    /** Bytes so far (to keep the file under its size). */
    val size: Int get() = frames.size() + HEADER_BYTES

    /** Adds [stillWebp] (a whole still WebP file of [width] × [height]) shown for [durationMs]. */
    fun add(stillWebp: ByteArray, durationMs: Int) {
        val data = pictureChunks(stillWebp)
        val payload = ByteArrayOutputStream()
        payload.u24(0) // X offset / 2
        payload.u24(0) // Y offset / 2
        payload.u24(width - 1)
        payload.u24(height - 1)
        payload.u24(durationMs.coerceIn(1, 0xFFFFFF))
        payload.write(NO_BLEND) // Not blended over the one before, nothing disposed.
        payload.write(data)
        frames.chunk("ANMF", payload.toByteArray())
        count++
    }

    /** The finished file: loops forever, black behind (never seen: every frame is opaque and whole). */
    fun finish(): ByteArray {
        val body = ByteArrayOutputStream()
        body.write("WEBP".toByteArray(Charsets.US_ASCII))
        val vp8x = ByteArrayOutputStream()
        vp8x.write(ANIMATION_FLAG)
        vp8x.write(0); vp8x.write(0); vp8x.write(0)
        vp8x.u24(width - 1)
        vp8x.u24(height - 1)
        body.chunk("VP8X", vp8x.toByteArray())
        body.chunk("ANIM", byteArrayOf(0, 0, 0, 0xFF.toByte(), 0, 0)) // Background (BGRA), loop count 0 = forever.
        frames.writeTo(body)
        val out = ByteArrayOutputStream(body.size() + 8)
        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        out.u32(body.size())
        body.writeTo(out)
        return out.toByteArray()
    }

    companion object {
        private const val ANIMATION_FLAG = 0x02
        private const val NO_BLEND = 0x02
        /** RIFF, WEBP, VP8X and ANIM. */
        private const val HEADER_BYTES = 12 + 18 + 14

        /**
         * The picture data of a still WebP: its «VP8 » or «VP8L» chunk, and «ALPH» before it when
         * it has one, as they are written (whole chunks, with their padding). Not its «VP8X»,
         * colour profile or other details.
         */
        fun pictureChunks(webp: ByteArray): ByteArray {
            require(webp.size >= 20 && text(webp, 0, "RIFF") && text(webp, 8, "WEBP")) { "not a WebP" }
            val out = ByteArrayOutputStream()
            var at = 12
            while (at + 8 <= webp.size) {
                val name = String(webp, at, 4, Charsets.US_ASCII)
                val length = u32(webp, at + 4)
                val whole = 8 + length + (length and 1)
                if (length < 0 || at + 8 + length > webp.size) break
                if (name == "VP8 " || name == "VP8L" || name == "ALPH") out.write(webp, at, minOf(whole, webp.size - at))
                at += whole
            }
            val data = out.toByteArray()
            require(data.isNotEmpty()) { "no picture in the WebP" }
            return data
        }

        /** How long each of [count] frames at [fps] shows, in whole milliseconds that add up right (41, 42, 42… at 24). */
        fun durations(count: Int, fps: Int): List<Int> =
            (0 until count).map { i -> Math.round((i + 1) * 1000.0 / fps).toInt() - Math.round(i * 1000.0 / fps).toInt() }

        private fun text(b: ByteArray, at: Int, value: String) = value.indices.all { b[at + it] == value[it].code.toByte() }
        private fun u32(b: ByteArray, at: Int) =
            (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)

        private fun ByteArrayOutputStream.u24(v: Int) {
            write(v and 0xFF); write((v shr 8) and 0xFF); write((v shr 16) and 0xFF)
        }

        private fun ByteArrayOutputStream.u32(v: Int) {
            u24(v); write((v shr 24) and 0xFF)
        }

        private fun ByteArrayOutputStream.chunk(name: String, payload: ByteArray) {
            write(name.toByteArray(Charsets.US_ASCII))
            u32(payload.size)
            write(payload)
            if (payload.size % 2 == 1) write(0)
        }
    }
}
