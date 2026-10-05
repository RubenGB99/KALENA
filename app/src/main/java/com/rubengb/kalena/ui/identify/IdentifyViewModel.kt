package com.rubengb.kalena.ui.identify

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.RecognitionState
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SongRecognitionService
import com.rubengb.kalena.data.recognition.SpotifyLinkResolver
import com.rubengb.kalena.data.recognition.SpotifyLinkResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What "Identificar canción" shows. */
sealed interface IdentifyUiState {
    /** The recogniser is not set up yet (no engine / token): nothing else is attempted. */
    data object NotConfigured : IdentifyUiState
    /** The microphone permission is missing; [permanentlyDenied] = only system settings can grant it. */
    data class NeedsPermission(val permanentlyDenied: Boolean = false) : IdentifyUiState
    data object Preparing : IdentifyUiState
    data object Listening : IdentifyUiState
    data object Searching : IdentifyUiState
    data class Found(val song: RecognizedSong, val spotify: SpotifyLinkState) : IdentifyUiState
    data object NoMatch : IdentifyUiState
    data class Failed(val error: RecognitionError) : IdentifyUiState
}

/** The Spotify link of an identified song. */
sealed interface SpotifyLinkState {
    data object Resolving : SpotifyLinkState
    data class Available(val url: String) : SpotifyLinkState
    data object NotFound : SpotifyLinkState
    /** No link service yet: the section is not shown. */
    data object NotConfigured : SpotifyLinkState
    data object Failed : SpotifyLinkState
}

/**
 * State machine of song identification. It only talks to [SongRecognitionService] and
 * [SpotifyLinkResolver], so the real engine and link service can be plugged in later without
 * changes here. Leaving the screen (or [cancel]) stops listening at once.
 */
class IdentifyViewModel(
    private val recognition: SongRecognitionService,
    private val spotify: SpotifyLinkResolver,
) : ViewModel() {

    private val _state = MutableStateFlow<IdentifyUiState>(IdentifyUiState.Preparing)
    val state: StateFlow<IdentifyUiState> = _state.asStateFlow()

    private var job: Job? = null

    /**
     * Starts (or restarts) listening. With the real engine this must only be called in response to
     * an explicit user action, never automatically when the screen is restored by Android.
     */
    fun start() {
        job?.cancel()
        job = viewModelScope.launch {
            recognition.recognize().collect { step ->
                when (step) {
                    RecognitionState.Preparing -> _state.value = IdentifyUiState.Preparing
                    RecognitionState.Listening -> _state.value = IdentifyUiState.Listening
                    RecognitionState.Searching -> _state.value = IdentifyUiState.Searching
                    RecognitionState.NoMatch -> _state.value = IdentifyUiState.NoMatch
                    is RecognitionState.Found -> {
                        _state.value = IdentifyUiState.Found(step.song, SpotifyLinkState.Resolving)
                        resolveSpotify(step.song)
                    }
                    is RecognitionState.Failed -> _state.value = when (step.error) {
                        RecognitionError.NOT_CONFIGURED -> IdentifyUiState.NotConfigured
                        RecognitionError.PERMISSION_DENIED -> IdentifyUiState.NeedsPermission()
                        else -> IdentifyUiState.Failed(step.error)
                    }
                }
            }
        }
    }

    /** Result of the system permission request. */
    fun onPermissionResult(granted: Boolean, permanentlyDenied: Boolean) {
        if (granted) start() else _state.value = IdentifyUiState.NeedsPermission(permanentlyDenied)
    }

    /** Stops listening immediately (the microphone is released by the service). */
    fun cancel() {
        job?.cancel()
        job = null
    }

    private fun resolveSpotify(song: RecognizedSong) {
        viewModelScope.launch {
            val link = try {
                when (val r = spotify.resolve(song)) {
                    is SpotifyLinkResult.Found -> SpotifyLinkState.Available(r.url)
                    SpotifyLinkResult.NotFound -> SpotifyLinkState.NotFound
                    SpotifyLinkResult.NotConfigured -> SpotifyLinkState.NotConfigured
                    SpotifyLinkResult.Failed -> SpotifyLinkState.Failed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SpotifyLinkState.Failed
            }
            _state.update { current -> if (current is IdentifyUiState.Found && current.song == song) current.copy(spotify = link) else current }
        }
    }

    override fun onCleared() {
        cancel()
    }
}
