package com.rubengb.kalena.player.audio

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * How loud what Kalena plays is right now, 0..1 (Jorge's review of 2.46.0, point 12: Galaxy's
 * waves follow the music, as One UI's). It listens only to Kalena's own sound inside its player,
 * just before it goes to the speaker: no microphone, no permission, nothing from outside. With
 * nothing playing here (paused, Kalena Connect, Cast) [fresh] is false and the waves go back to
 * their own steady animation.
 *
 * Cheap: a sum of squares over the buffers the player already has, read by the bar each frame.
 */
@UnstableApi
object AudioLevelMeter : TeeAudioProcessor.AudioBufferSink {
    @Volatile private var encoding = C.ENCODING_INVALID
    @Volatile private var smoothed = 0f
    @Volatile private var updatedAt = 0L

    /** The last buffer's loudness in dB of full scale, unsmoothed (the sound log, 3.6.13). */
    @Volatile var lastDb: Double = -120.0
        private set

    /** The level, eased: quick to rise (a drum hit), slower to fall. */
    val level: Float get() = smoothed

    /** Sound went through the player a moment ago. */
    val fresh: Boolean get() = System.nanoTime() - updatedAt < FRESH_NS

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        this.encoding = encoding
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val b = buffer.duplicate().order(ByteOrder.nativeOrder())
        var sum = 0.0
        var n = 0
        when (encoding) {
            C.ENCODING_PCM_16BIT -> while (b.remaining() >= 2) {
                val v = b.short / 32768.0
                sum += v * v
                n++
            }
            C.ENCODING_PCM_FLOAT -> while (b.remaining() >= 4) {
                val v = b.float.toDouble()
                sum += v * v
                n++
            }
            else -> return
        }
        if (n == 0) return
        val rms = sqrt(sum / n)
        // From quiet (-40 dB) to loud (-6 dB) of full scale, as 0..1.
        val db = if (rms <= 1e-6) -120.0 else 20 * log10(rms)
        lastDb = db
        val target = ((db + 40.0) / 34.0).coerceIn(0.0, 1.0).toFloat()
        smoothed += (target - smoothed) * (if (target > smoothed) ATTACK else RELEASE)
        updatedAt = System.nanoTime()
    }

    private const val ATTACK = 0.45f
    private const val RELEASE = 0.08f
    private const val FRESH_NS = 400_000_000L
}
