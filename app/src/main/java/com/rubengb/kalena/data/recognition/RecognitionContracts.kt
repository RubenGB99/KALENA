package com.rubengb.kalena.data.recognition

/**
 * The song identification service. It receives one short clip and answers once (one request
 * per call, never retried on its own). Today: [AuddRecognitionProvider]. Moving the requests to
 * Kalena's own server later only changes the provider's endpoint, not this contract.
 */
interface RecognitionProvider {
    /** Short name stored with each test record ("audd"). */
    val name: String

    /** Whether it needs a token typed by the user (AudD's test phase); Shazam needs none. */
    val needsToken: Boolean get() = false

    suspend fun availability(): ProviderAvailability

    suspend fun identify(clip: AudioClip): ProviderResult
}

/**
 * A recorded clip, only in memory: WAV bytes (16-bit mono PCM with its header). [clear] wipes
 * the samples as soon as the request is over.
 */
class AudioClip(val wav: ByteArray, val durationMs: Long) {
    fun clear() = wav.fill(0)

    companion object {
        /** Wraps 16-bit little-endian mono [pcm] (first [length] bytes) in a WAV header. */
        fun fromPcm(pcm: ByteArray, length: Int, sampleRateHz: Int): AudioClip {
            val wav = ByteArray(WAV_HEADER_BYTES + length)
            val byteRate = sampleRateHz * 2
            fun putInt(at: Int, v: Int) {
                wav[at] = v.toByte(); wav[at + 1] = (v shr 8).toByte(); wav[at + 2] = (v shr 16).toByte(); wav[at + 3] = (v shr 24).toByte()
            }
            fun putShort(at: Int, v: Int) {
                wav[at] = v.toByte(); wav[at + 1] = (v shr 8).toByte()
            }
            fun putAscii(at: Int, s: String) = s.forEachIndexed { i, c -> wav[at + i] = c.code.toByte() }
            putAscii(0, "RIFF"); putInt(4, 36 + length); putAscii(8, "WAVE")
            putAscii(12, "fmt "); putInt(16, 16); putShort(20, 1); putShort(22, 1)
            putInt(24, sampleRateHz); putInt(28, byteRate); putShort(32, 2); putShort(34, 16)
            putAscii(36, "data"); putInt(40, length)
            System.arraycopy(pcm, 0, wav, WAV_HEADER_BYTES, length)
            return AudioClip(wav, length * 1000L / byteRate)
        }

        const val WAV_HEADER_BYTES = 44
    }
}
