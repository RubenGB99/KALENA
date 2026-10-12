package com.rubengb.kalena.watch

import android.app.Application
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.wearlink.WearControl
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearPlaylist
import com.rubengb.kalena.wearlink.WearResponse
import com.rubengb.kalena.wearlink.WearSearchResults
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the watch shows, as the phone last told it. */
data class WatchUi(
    /** Null while they arrive. */
    val playlists: List<WearPlaylist>? = null,
    val state: WearState? = null,
    val art: ImageBitmap? = null,
    /** The phone could not be reached, or could not do it: a sentence to show. */
    val problem: String? = null,
    val results: WearSearchResults? = null,
    val searching: Boolean = false,
)

class WatchViewModel(app: Application) : AndroidViewModel(app) {

    private val link = PhoneLink(app)
    private val _ui = MutableStateFlow(WatchUi())
    val ui: StateFlow<WatchUi> = _ui.asStateFlow()
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Short notices (shown for a moment). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()
    private var artKey: String? = null

    fun loadPlaylists() {
        viewModelScope.launch {
            call { link.playlists() }?.let { r ->
                if (r.error != null) _ui.update { it.copy(problem = r.error) }
                else _ui.update { it.copy(playlists = r.playlists.orEmpty(), problem = null) }
            }
        }
    }

    /** What is playing now (asked every few seconds while the watch shows Kalena). */
    suspend fun refreshState() {
        call(quiet = true) { link.state() }?.let { apply(it) }
    }

    fun play(item: WearItem) {
        viewModelScope.launch {
            call { link.play(item) }?.let { r ->
                r.error?.let { _messages.tryEmit(it) }
                apply(r)
            }
        }
    }

    fun control(action: String, minutes: Int? = null) {
        viewModelScope.launch {
            call { link.control(WearControl(action, minutes)) }?.let { apply(it) }
        }
    }

    fun search(query: String) {
        _ui.update { it.copy(searching = true, results = null) }
        viewModelScope.launch {
            val r = call { link.search(query) }
            _ui.update { it.copy(searching = false, results = r?.results ?: WearSearchResults(query)) }
            r?.error?.let { _messages.tryEmit(it) }
        }
    }

    private suspend fun apply(r: WearResponse) {
        val state = r.state ?: return
        _ui.update { it.copy(state = state, problem = null) }
        if (state.artKey != artKey) {
            artKey = state.artKey
            val image = if (state.artKey == null) null else loadArt()
            _ui.update { it.copy(art = image) }
        }
    }

    private suspend fun loadArt(): ImageBitmap? {
        val bytes = call(quiet = true) { link.art() } ?: return null
        if (bytes.isEmpty()) return null
        return withContext(Dispatchers.Default) {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }

    /** Runs a request; when the phone is not reachable, says so ([quiet]: only on screen). */
    private suspend fun <T> call(quiet: Boolean = false, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: PhoneUnreachable) {
        _ui.update { it.copy(problem = e.message) }
        if (!quiet) _messages.tryEmit(e.message.orEmpty())
        null
    } catch (e: Exception) {
        if (!quiet) _messages.tryEmit("No se ha podido hacer. Inténtalo otra vez.")
        null
    }
}
