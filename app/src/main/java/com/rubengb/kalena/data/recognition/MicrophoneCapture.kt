package com.rubengb.kalena.data.recognition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive

/** A block of 16-bit little-endian mono PCM, captured [timestampMs] after the capture started. */
class AudioChunk(val pcm: ByteArray, val length: Int, val timestampMs: Long)

/** Where the audio to identify comes from (the microphone; a fake in tests). */
interface AudioSource {
    fun hasPermission(): Boolean
    fun chunks(sampleRateHz: Int): Flow<AudioChunk>
}

/**
 * Microphone audio for song identification. Audio only lives in memory while it is handed to
 * the recogniser: nothing is written to disk, recorded or uploaded anywhere by Kalena. The
 * microphone is opened when [chunks] is collected and released as soon as the collection
 * stops (match found, cancelled, timeout or error).
 */
class MicrophoneCapture(private val context: Context) : AudioSource {

    override fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /**
     * Captured audio at [sampleRateHz] in blocks of about [blockMs]. Fails with
     * [MicrophoneUnavailableException] when the microphone cannot be opened.
     */
    // RECORD_AUDIO is declared in the manifest and checked again right before opening.
    override fun chunks(sampleRateHz: Int): Flow<AudioChunk> = chunks(sampleRateHz, blockMs = 100)

    @SuppressLint("MissingPermission")
    fun chunks(sampleRateHz: Int, blockMs: Int): Flow<AudioChunk> = flow {
        if (!hasPermission()) throw SecurityException("RECORD_AUDIO not granted")
        val minBuffer = AudioRecord.getMinBufferSize(sampleRateHz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) throw MicrophoneUnavailableException()
        val blockBytes = (sampleRateHz * 2 * blockMs / 1000).coerceAtLeast(minBuffer)
        val record = try {
            AudioRecord(MediaRecorder.AudioSource.MIC, sampleRateHz, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, blockBytes * 2)
        } catch (e: IllegalArgumentException) {
            throw MicrophoneUnavailableException()
        }
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) throw MicrophoneUnavailableException()
            try {
                record.startRecording()
            } catch (e: IllegalStateException) {
                throw MicrophoneUnavailableException()
            }
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) throw MicrophoneUnavailableException()
            val start = SystemClock.elapsedRealtime()
            while (currentCoroutineContext().isActive) {
                val buffer = ByteArray(blockBytes)
                val read = record.read(buffer, 0, buffer.size)
                if (read < 0) throw MicrophoneUnavailableException()
                if (read > 0) emit(AudioChunk(buffer, read, SystemClock.elapsedRealtime() - start))
            }
        } finally {
            // Always give the microphone back.
            runCatching { record.stop() }
            record.release()
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        // 44.1 kHz is the one rate every Android device supports for recording.
        const val DEFAULT_SAMPLE_RATE = 44_100
    }
}

class MicrophoneUnavailableException : Exception("Microphone unavailable")

/** Whether the phone has a network with Internet (own check of the identifier). */
object InternetCheck {
    fun available(context: Context): Boolean {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
