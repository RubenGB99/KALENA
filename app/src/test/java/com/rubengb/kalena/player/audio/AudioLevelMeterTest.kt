package com.rubengb.kalena.player.audio

import androidx.media3.common.C
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Galaxy's waves follow the music (Jorge's review of 2.46.0, point 12). */
class AudioLevelMeterTest {
    private fun pcm16(amplitude: Double, samples: Int = 2048): ByteBuffer {
        val b = ByteBuffer.allocate(samples * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until samples) b.putShort((amplitude * 32767 * kotlin.math.sin(i * 0.1)).toInt().toShort())
        b.flip()
        return b
    }

    @Test
    fun loudMusicRaisesTheLevelAndQuietLowersIt() {
        AudioLevelMeter.flush(44_100, 2, C.ENCODING_PCM_16BIT)
        repeat(30) { AudioLevelMeter.handleBuffer(pcm16(0.8)) }
        val loud = AudioLevelMeter.level
        assertTrue("loud $loud", loud > 0.8f)
        assertTrue(AudioLevelMeter.fresh)
        repeat(80) { AudioLevelMeter.handleBuffer(pcm16(0.005)) }
        val quiet = AudioLevelMeter.level
        assertTrue("quiet $quiet", quiet < 0.3f)
    }

    @Test
    fun theBufferItselfIsNotConsumed() {
        AudioLevelMeter.flush(44_100, 2, C.ENCODING_PCM_16BIT)
        val b = pcm16(0.5)
        val before = b.remaining()
        AudioLevelMeter.handleBuffer(b)
        assertTrue(b.remaining() == before)
    }
}
