package com.rubengb.kalena.lyricsai

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.nio.ByteOrder

/**
 * The song as the separation model wants it: 44.1 kHz stereo, one FloatArray per channel. Any
 * format Android can decode (FLAC, ALAC, MP3, AAC, E-AC-3 / Dolby Atmos…); surround is folded
 * into stereo like ffmpeg does (centre and surrounds at -3 dB, LFE left out).
 */
object AudioLoader {
    const val RATE = 44_100

    fun decodeStereo(file: File, progress: (Float) -> Unit = {}): Array<FloatArray> {
        val extractor = MediaExtractor()
        extractor.setDataSource(file.absolutePath)
        val track = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IOException("El archivo no tiene audio")
        extractor.selectTrack(track)
        val format = extractor.getTrackFormat(track)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        val codec = MediaCodec.createDecoderByType(mime)
        // Floats when the decoder offers them (no loss for 24-bit files).
        runCatching { format.setInteger(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_FLOAT) }
        codec.configure(format, null, null, 0)
        codec.start()
        var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var encoding = android.media.AudioFormat.ENCODING_PCM_16BIT
        val left = FloatList()
        val right = FloatList()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        try {
            while (!outputDone) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buffer = codec.getInputBuffer(i)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                            if (durationUs > 0) progress((extractor.sampleTime.toDouble() / durationUs).toFloat().coerceIn(0f, 1f))
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        encoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        else android.media.AudioFormat.ENCODING_PCM_16BIT
                    }
                    o >= 0 -> {
                        val buffer = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val frame = FloatArray(channels)
                        if (encoding == android.media.AudioFormat.ENCODING_PCM_FLOAT) {
                            val fb = buffer.asFloatBuffer()
                            while (fb.remaining() >= channels) {
                                fb.get(frame)
                                fold(frame, channels, left, right)
                            }
                        } else {
                            val sb = buffer.asShortBuffer()
                            while (sb.remaining() >= channels) {
                                for (c in 0 until channels) frame[c] = sb.get() / 32768f
                                fold(frame, channels, left, right)
                            }
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            codec.stop()
            codec.release()
            extractor.release()
        }
        val l = left.toArray()
        val r = right.toArray()
        if (l.isEmpty()) throw IOException("No se ha podido leer el audio")
        return if (rate == RATE) arrayOf(l, r) else arrayOf(Dsp.resample(l, rate, RATE), Dsp.resample(r, rate, RATE))
    }

    /**
     * Folds a frame into stereo. Layouts by channel count (Android's order): 1 mono, 2 L R,
     * 6 L R C LFE Ls Rs, 8 L R C LFE Ls Rs Lb Rb (others: the first two channels).
     */
    private fun fold(frame: FloatArray, channels: Int, left: FloatList, right: FloatList) {
        val k = 0.70710677f
        when (channels) {
            1 -> { left.add(frame[0]); right.add(frame[0]) }
            6 -> {
                left.add(frame[0] + k * frame[2] + k * frame[4])
                right.add(frame[1] + k * frame[2] + k * frame[5])
            }
            8 -> {
                left.add(frame[0] + k * frame[2] + k * frame[4] + k * frame[6])
                right.add(frame[1] + k * frame[2] + k * frame[5] + k * frame[7])
            }
            else -> { left.add(frame[0]); right.add(frame[1]) }
        }
    }

    /** A growable float array (a song has millions of samples: no boxing). */
    private class FloatList {
        private var data = FloatArray(1 shl 20)
        private var size = 0
        fun add(v: Float) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
        fun toArray(): FloatArray = data.copyOf(size)
    }
}
