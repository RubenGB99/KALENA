package com.rubengb.kalena.data

import com.rubengb.kalena.data.edit.CoverImages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Jorge's note of 21-oct, point 1: animated covers go to Jellyfin as they are, with their type. */
class CoverImagesTest {
    private fun webp(flags: Int): ByteArray =
        "RIFF".toByteArray() + byteArrayOf(0, 0, 0, 0) + "WEBPVP8X".toByteArray() + byteArrayOf(10, 0, 0, 0, flags.toByte()) + ByteArray(20)

    @Test
    fun animatedWebp() = assertEquals("image/webp", CoverImages.animatedMime(webp(0x02)))

    @Test
    fun stillWebp() = assertNull(CoverImages.animatedMime(webp(0x00)))

    @Test
    fun loopingGif() = assertEquals("image/gif", CoverImages.animatedMime("GIF89a".toByteArray() + ByteArray(10) + "NETSCAPE2.0".toByteArray()))

    @Test
    fun gifWithTwoFrames() {
        val frame = byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0, 0, 0, 0, 0)
        assertEquals("image/gif", CoverImages.animatedMime("GIF89a".toByteArray() + ByteArray(10) + frame + frame))
    }

    @Test
    fun gifWithOneFrameIsStill() {
        val frame = byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0, 0, 0, 0, 0)
        assertNull(CoverImages.animatedMime("GIF89a".toByteArray() + ByteArray(10) + frame))
    }

    @Test
    fun jpegIsStill() = assertNull(CoverImages.animatedMime(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(30)))
}
