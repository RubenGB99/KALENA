package com.rubengb.kalena.artwork

import com.rubengb.kalena.data.artwork.AnimatedCovers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedCoversTest {

    private fun webp(chunk: String, flags: Int): ByteArray {
        val b = ByteArray(32)
        "RIFF".forEachIndexed { i, c -> b[i] = c.code.toByte() }
        "WEBP".forEachIndexed { i, c -> b[8 + i] = c.code.toByte() }
        chunk.forEachIndexed { i, c -> b[12 + i] = c.code.toByte() }
        b[20] = flags.toByte()
        return b
    }

    @Test
    fun animatedWebpAndGifAreSpotted() {
        assertTrue(AnimatedCovers.isAnimated(webp("VP8X", 0x02)))
        assertTrue(AnimatedCovers.isAnimated(webp("VP8X", 0x12)))
        assertTrue(AnimatedCovers.isAnimated("GIF89a".toByteArray() + ByteArray(26)))
    }

    @Test
    fun stillPicturesAreNot() {
        assertFalse(AnimatedCovers.isAnimated(webp("VP8X", 0x10))) // extended WebP with alpha only
        assertFalse(AnimatedCovers.isAnimated(webp("VP8 ", 0x00))) // simple WebP
        assertFalse(AnimatedCovers.isAnimated(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()) + ByteArray(29))) // JPEG
        assertFalse(AnimatedCovers.isAnimated(ByteArray(0)))
    }

    @Test
    fun sizesAreReadFromTheFirstBytes() {
        // VP8X: canvas width and height minus one, 24 bits each, little-endian.
        val tall = webp("VP8X", 0x02).also {
            it[24] = (719 and 0xFF).toByte(); it[25] = (719 shr 8).toByte(); it[26] = 0
            it[27] = (959 and 0xFF).toByte(); it[28] = (959 shr 8).toByte(); it[29] = 0
        }
        assertEquals(720 to 960, AnimatedCovers.sizeOf(tall))
        val gif = "GIF89a".toByteArray() + byteArrayOf(0x20, 0x03, 0x58, 0x02) + ByteArray(22)
        assertEquals(800 to 600, AnimatedCovers.sizeOf(gif))
        assertNull(AnimatedCovers.sizeOf(webp("VP8 ", 0x00)))
    }
}
