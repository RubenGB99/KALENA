package com.rubengb.kalena.ui.identify

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.data.recognition.AuddTokenStore
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.RecognitionState
import com.rubengb.kalena.data.recognition.RecognitionTrialLog
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SongRecognitionService
import com.rubengb.kalena.data.recognition.SpotifyCheck
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What "Identificar canción" shows. */
sealed interface IdentifyUiState {
    /** Waiting for the user to start (also after Android restores the screen: never starts alone). */
    data object Idle : IdentifyUiState
    /** No access to the identification service yet (test phase: no token typed). */
    data object NotConfigured : IdentifyUiState
    /** The microphone permission is missing; [permanentlyDenied] = only system settings can grant it. */
    data class NeedsPermission(val permanentlyDenied: Boolean = false) : IdentifyUiState
    data object Preparing : IdentifyUiState
    data class Listening(val remainingMs: Long, val totalMs: Long = remainingMs, val level: Float = 0f) : IdentifyUiState
    data object Identifying : IdentifyUiState
    /** [inLibrary]: the user's own copy of the song, when the library has it (3.6.12). */
    data class Found(val song: RecognizedSong, val spotify: SpotifyCheck, val inLibrary: Song? = null) : IdentifyUiState
    data object NoMatch : IdentifyUiState
    data class Failed(val error: RecognitionError) : IdentifyUiState
}

/**
 * State machine of song identification. It only talks to [SongRecognitionService] (no HTTP, no
 * AudD details). Listening starts exclusively from [start], called by a user action; leaving the
 * screen ([cancel]) stops the microphone and the request at once.
 */
class IdentifyViewModel(
    private val recognition: SongRecognitionService,
    private val tokens: AuddTokenStore,
    private val trialLog: RecognitionTrialLog,
    private val history: IdentifyHistory,
    /** Shares the history with the user's other devices; runs outside this screen's lifetime. */
    private val syncHistory: () -> Unit = {},
    /** The user's own copy of an identified song in the library, or null (3.6.12). */
    private val findInLibrary: suspend (RecognizedSong) -> Song? = { null },
) : ViewModel() {

    private val _state = MutableStateFlow<IdentifyUiState>(IdentifyUiState.Idle)
    val state: StateFlow<IdentifyUiState> = _state.asStateFlow()

    /** Whether a test token is saved. */
    val configured: StateFlow<Boolean?> =
        if (!recognition.needsToken) kotlinx.coroutines.flow.MutableStateFlow<Boolean?>(true).asStateFlow()
        else tokens.configured.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** AudD's test phase (its panel with the test record and the token); not with Shazam. */
    val trialPhase: Boolean get() = recognition.needsToken

    val trialCount: StateFlow<Int> = trialLog.count

    /** Songs already identified (no request needed to see them again). */
    val historyItems: StateFlow<List<IdentifyHistory.Item>> = history.items

    private var job: Job? = null

    /** The token could not be saved (shown under the field). */
    private val _tokenSaveFailed = MutableStateFlow(false)
    val tokenSaveFailed: StateFlow<Boolean> = _tokenSaveFailed.asStateFlow()

    init {
        viewModelScope.launch { safely { trialLog.load() } }
        viewModelScope.launch {
            safely { history.load() }
            syncHistory()
        }
    }

    /** Brings in what the user's other devices identified or removed (screen shown again). */
    fun refreshHistory() = syncHistory()

    /** Starts one identification (one request at most). Ignored while one is running. */
    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            try {
                collectRecognition()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anything unexpected (storage, keystore, audio driver) is an error on screen, never a crash.
                _state.value = IdentifyUiState.Failed(RecognitionError.SERVICE)
            }
        }
    }

    private suspend fun collectRecognition() {
        recognition.recognize().collect { step ->
            _state.value = when (step) {
                RecognitionState.Preparing -> IdentifyUiState.Preparing
                is RecognitionState.Listening -> IdentifyUiState.Listening(step.remainingMs, step.totalMs, step.level)
                RecognitionState.Identifying -> IdentifyUiState.Identifying
                RecognitionState.NoMatch -> IdentifyUiState.NoMatch
                is RecognitionState.Found -> {
                    safely { history.add(step.song, step.spotify.offeredUrl) }
                    syncHistory()
                    // On screen first, then the library is asked (its answer checks it is still shown).
                    IdentifyUiState.Found(step.song, step.spotify).also { _state.value = it; lookInLibrary(it) }
                }
                is RecognitionState.Failed -> when (step.error) {
                    RecognitionError.NOT_CONFIGURED -> IdentifyUiState.NotConfigured
                    RecognitionError.PERMISSION_DENIED -> IdentifyUiState.NeedsPermission()
                    else -> IdentifyUiState.Failed(step.error)
                }
            }
        }
    }

    /**
     * Looks for the song in the user's library while the result is already on screen; the card
     * gains «Ya la tienes» only if the result is still the one shown. A failure (no server) just
     * leaves the result as it is.
     */
    private fun lookInLibrary(found: IdentifyUiState.Found) {
        viewModelScope.launch {
            var copy: Song? = null
            safely { copy = findInLibrary(found.song) }
            val mine = copy ?: return@launch
            if (_state.value == found) _state.value = found.copy(inLibrary = mine)
        }
    }

    /** Result of the system permission request (granting it is itself the user's action to start). */
    fun onPermissionResult(granted: Boolean, permanentlyDenied: Boolean) {
        if (granted) start() else _state.value = IdentifyUiState.NeedsPermission(permanentlyDenied)
    }

    /** Stops the microphone / request immediately and goes back to waiting. */
    fun cancel() {
        job?.cancel()
        job = null
        if (_state.value.isBusy()) _state.value = IdentifyUiState.Idle
    }

    /** The song found has been seen (Material's window closed): ready for another. */
    fun seen() {
        if (_state.value is IdentifyUiState.Found) _state.value = IdentifyUiState.Idle
    }

    fun saveToken(token: String) {
        if (token.isBlank()) return
        viewModelScope.launch {
            _tokenSaveFailed.value = false
            try {
                tokens.save(token)
                _state.value = IdentifyUiState.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _tokenSaveFailed.value = true
            }
        }
    }

    fun forgetToken() {
        viewModelScope.launch {
            cancel()
            safely { tokens.clear() }
            _state.value = IdentifyUiState.Idle
        }
    }

    fun removeFromHistory(item: IdentifyHistory.Item) {
        viewModelScope.launch {
            safely { history.remove(item) }
            syncHistory()
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            safely { history.clear() }
            syncHistory()
        }
    }

    /** History, record and token storage are conveniences: a storage problem never closes the app. */
    private suspend fun safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ignored on purpose (see above).
        }
    }

    /** The test record as text, or null if it could not be read. */
    suspend fun exportTrialLog(): String? {
        var text: String? = null
        safely { text = trialLog.export() }
        return text
    }

    fun clearTrialLog() {
        viewModelScope.launch { safely { trialLog.clear() } }
    }

    override fun onCleared() {
        job?.cancel()
    }

    private fun IdentifyUiState.isBusy() =
        this is IdentifyUiState.Preparing || this is IdentifyUiState.Listening || this is IdentifyUiState.Identifying
}
