package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.recognition.AudioChunk
import com.rubengb.kalena.data.recognition.AudioSource
import com.rubengb.kalena.data.recognition.EngineAvailability
import com.rubengb.kalena.data.recognition.EngineResult
import com.rubengb.kalena.data.recognition.MatchCandidate
import com.rubengb.kalena.data.recognition.MatchEvaluator
import com.rubengb.kalena.data.recognition.MatchVerdict
import com.rubengb.kalena.data.recognition.NotConfiguredMatchEvaluator
import com.rubengb.kalena.data.recognition.NotConfiguredRecognitionEngine
import com.rubengb.kalena.data.recognition.RecognitionEngine
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.RecognitionSession
import com.rubengb.kalena.data.recognition.RecognitionState
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SongRecognitionService
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SongRecognitionServiceTest {

    private class FakeAudio(private val permission: Boolean = true) : AudioSource {
        var open = false
        override fun hasPermission() = permission
        override fun chunks(sampleRateHz: Int): Flow<AudioChunk> = flow {
            open = true
            try {
                var t = 0L
                while (true) {
                    emit(AudioChunk(ByteArray(10), 10, t))
                    delay(100)
                    t += 100
                }
            } finally {
                open = false
            }
        }
    }

    /** Engine that answers with [script] after [afterMs] of audio. */
    private class FakeEngine(private val script: List<EngineResult>, private val afterMs: Long = 500) : RecognitionEngine {
        var closed = false
        override suspend fun availability() = EngineAvailability.Ready
        override suspend fun openSession(sampleRateHz: Int) = object : RecognitionSession {
            val out = Channel<EngineResult>(Channel.UNLIMITED)
            var sent = false
            override fun feed(pcm: ByteArray, length: Int, timestampMs: Long) {
                if (!sent && timestampMs >= afterMs) {
                    sent = true
                    script.forEach { out.trySend(it) }
                }
            }
            override val results: Flow<EngineResult> = out.receiveAsFlow()
            override fun close() { closed = true }
        }
    }

    private val song = RecognizedSong("Ain't In LA", "ADÉLA")
    private val acceptAll = MatchEvaluator { m -> MatchVerdict.Reliable(m.candidates.first().song) }

    @Test
    fun notConfiguredStopsBeforeTouchingTheMicrophone() = runTest {
        val audio = FakeAudio()
        val states = SongRecognitionService(NotConfiguredRecognitionEngine, NotConfiguredMatchEvaluator, audio).recognize().toList()
        assertEquals(listOf(RecognitionState.Preparing, RecognitionState.Failed(RecognitionError.NOT_CONFIGURED)), states)
        assertTrue(!audio.open)
    }

    @Test
    fun missingPermissionIsReported() = runTest {
        val engine = FakeEngine(emptyList())
        val states = SongRecognitionService(engine, acceptAll, FakeAudio(permission = false)).recognize().toList()
        assertEquals(RecognitionState.Failed(RecognitionError.PERMISSION_DENIED), states.last())
    }

    @Test
    fun noInternetIsReportedWithoutListening() = runTest {
        val audio = FakeAudio()
        val states = SongRecognitionService(FakeEngine(emptyList()), acceptAll, audio, hasInternet = { false }).recognize().toList()
        assertEquals(RecognitionState.Failed(RecognitionError.NO_INTERNET), states.last())
        assertTrue(!audio.open)
    }

    @Test
    fun reliableMatchIsFoundAndEverythingIsReleased() = runTest {
        val audio = FakeAudio()
        val engine = FakeEngine(listOf(EngineResult.Match(listOf(MatchCandidate(song)))))
        val states = SongRecognitionService(engine, acceptAll, audio).recognize().toList()
        assertEquals(RecognitionState.Found(song), states.last())
        assertTrue(engine.closed)
        assertTrue(!audio.open)
    }

    @Test
    fun unreliableMatchIsNeverShownAndEndsAsNoMatch() = runTest {
        val audio = FakeAudio()
        val engine = FakeEngine(listOf(EngineResult.Match(listOf(MatchCandidate(song)))))
        val states = SongRecognitionService(engine, NotConfiguredMatchEvaluator, audio).recognize(timeoutMs = 5_000, searchingAfterMs = 1_000).toList()
        assertTrue(states.none { it is RecognitionState.Found })
        assertTrue(RecognitionState.Searching in states)
        assertEquals(RecognitionState.NoMatch, states.last())
        assertTrue(engine.closed)
        assertTrue(!audio.open)
    }

    @Test
    fun engineErrorIsReported() = runTest {
        val engine = FakeEngine(listOf(EngineResult.Error(RecognitionError.SERVICE)))
        val states = SongRecognitionService(engine, acceptAll, FakeAudio()).recognize().toList()
        assertEquals(RecognitionState.Failed(RecognitionError.SERVICE), states.last())
        assertTrue(engine.closed)
    }
}
