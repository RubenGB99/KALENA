package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.recognition.AudioChunk
import com.rubengb.kalena.data.recognition.AudioClip
import com.rubengb.kalena.data.recognition.AudioSource
import com.rubengb.kalena.data.recognition.ProviderAvailability
import com.rubengb.kalena.data.recognition.ProviderResult
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.RecognitionProvider
import com.rubengb.kalena.data.recognition.RecognitionState
import com.rubengb.kalena.data.recognition.RecognitionTrialLog
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SongRecognitionService
import com.rubengb.kalena.data.recognition.SpotifyCheck
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongRecognitionServiceTest {

    /** 1 kHz mono: 2000 bytes per second, in 200-byte blocks every 100 ms. */
    private class FakeAudio(private val permission: Boolean = true) : AudioSource {
        var open = false
        var opened = 0
        override fun hasPermission() = permission
        override fun chunks(sampleRateHz: Int): Flow<AudioChunk> = flow {
            open = true
            opened++
            try {
                var t = 0L
                while (true) {
                    emit(AudioChunk(ByteArray(200) { 7 }, 200, t))
                    delay(100)
                    t += 100
                }
            } finally {
                open = false
            }
        }
    }

    private class FakeProvider(
        private val availability: ProviderAvailability = ProviderAvailability.Ready,
        private val answer: ProviderResult = ProviderResult.NoMatch(),
    ) : RecognitionProvider {
        override val name = "fake"
        val clips = mutableListOf<AudioClip>()
        var sizeSeen = 0
        var nonZeroSeen = false
        override suspend fun availability() = availability
        override suspend fun identify(clip: AudioClip): ProviderResult {
            clips += clip
            sizeSeen = clip.wav.size
            nonZeroSeen = clip.wav.drop(AudioClip.WAV_HEADER_BYTES).any { it != 0.toByte() }
            return answer
        }
    }

    private fun service(provider: RecognitionProvider, audio: AudioSource, records: MutableList<RecognitionTrialLog.Entry>, internet: Boolean = true) =
        SongRecognitionService(provider, audio, record = { records += it }, hasInternet = { internet }, sampleRateHz = 1000)

    @Test
    fun notConfiguredNeverOpensTheMicrophone() = runTest {
        val audio = FakeAudio()
        val records = mutableListOf<RecognitionTrialLog.Entry>()
        val states = service(FakeProvider(ProviderAvailability.NotConfigured), audio, records).recognize(1000).toList()
        assertEquals(listOf(RecognitionState.Preparing, RecognitionState.Failed(RecognitionError.NOT_CONFIGURED)), states)
        assertEquals(0, audio.opened)
        assertTrue(records.isEmpty())
    }

    @Test
    fun exhaustedQuotaSendsNothing() = runTest {
        val provider = FakeProvider(ProviderAvailability.Unavailable(RecognitionError.QUOTA_EXHAUSTED))
        val states = service(provider, FakeAudio(), mutableListOf()).recognize(1000).toList()
        assertEquals(RecognitionState.Failed(RecognitionError.QUOTA_EXHAUSTED), states.last())
        assertTrue(provider.clips.isEmpty())
    }

    @Test
    fun missingPermissionOrInternet() = runTest {
        val noMic = service(FakeProvider(), FakeAudio(permission = false), mutableListOf()).recognize(1000).toList()
        assertEquals(RecognitionState.Failed(RecognitionError.PERMISSION_DENIED), noMic.last())
        val offline = service(FakeProvider(), FakeAudio(), mutableListOf(), internet = false).recognize(1000).toList()
        assertEquals(RecognitionState.Failed(RecognitionError.NO_INTERNET), offline.last())
    }

    @Test
    fun recordsOneClipSendsOneRequestAndReleasesEverything() = runTest {
        val audio = FakeAudio()
        val song = RecognizedSong(title = "Ain't In LA", artist = "ADÉLA")
        val provider = FakeProvider(answer = ProviderResult.Match(song))
        val records = mutableListOf<RecognitionTrialLog.Entry>()
        val states = service(provider, audio, records).recognize(1000).toList()

        assertEquals(RecognitionState.Preparing, states.first())
        assertTrue(states.any { it is RecognitionState.Listening })
        assertTrue(states.contains(RecognitionState.Identifying))
        assertEquals(RecognitionState.Found(song, SpotifyCheck.Absent), states.last())
        // One second at 1 kHz, 16-bit mono = 2000 bytes, plus the WAV header.
        assertEquals(1, provider.clips.size)
        assertEquals(AudioClip.WAV_HEADER_BYTES + 2000, provider.sizeSeen)
        assertTrue(provider.nonZeroSeen)
        // Microphone closed and samples wiped once the request is over.
        assertFalse(audio.open)
        assertEquals(1, audio.opened)
        assertTrue(provider.clips.single().wav.all { it == 0.toByte() })
        assertEquals("found", records.single().outcome)
        assertEquals("Ain't In LA", records.single().title)
    }

    @Test
    fun noMatchAndErrorsAreReportedAndRecorded() = runTest {
        val records = mutableListOf<RecognitionTrialLog.Entry>()
        val none = service(FakeProvider(answer = ProviderResult.NoMatch(mapOf("result" to "null"))), FakeAudio(), records).recognize(1000).toList()
        assertEquals(RecognitionState.NoMatch, none.last())
        val failed = service(FakeProvider(answer = ProviderResult.Error(RecognitionError.SERVICE)), FakeAudio(), records).recognize(1000).toList()
        assertEquals(RecognitionState.Failed(RecognitionError.SERVICE), failed.last())
        assertEquals(listOf("no_match", "error"), records.map { it.outcome })
        assertEquals("null", records.first().details["result"])
    }
}
