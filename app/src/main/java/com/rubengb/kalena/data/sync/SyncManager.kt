package com.rubengb.kalena.data.sync

import android.util.Log
import com.rubengb.kalena.BuildConfig
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.data.jellyfin.dto.LibraryUpdateInfoDto
import com.rubengb.kalena.data.jellyfin.dto.OutgoingSocketMessage
import com.rubengb.kalena.data.jellyfin.dto.SocketMessage
import com.rubengb.kalena.data.jellyfin.dto.UserDataChangeInfoDto
import com.rubengb.kalena.data.network.ActiveEndpoint
import com.rubengb.kalena.data.network.EndpointManager
import com.rubengb.kalena.data.repository.FavoritesStore
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.session.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonElement
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import kotlin.coroutines.coroutineContext

sealed interface LibraryEvent {
    /** Items were added/updated/removed on the server (new music, metadata or artwork edits…). */
    data class Changed(val added: List<String>, val updated: List<String>, val removed: List<String>) : LibraryEvent

    /** Favourites / play counts changed (possibly from another client). */
    data class UserData(val itemIds: List<String>) : LibraryEvent

    /** We may have missed events (socket was down): refresh everything visible. */
    data object FullRefresh : LibraryEvent
}

enum class SyncStatus { DISCONNECTED, CONNECTING, CONNECTED }

/**
 * Real-time synchronisation through Jellyfin's WebSocket (`/socket`). The server pushes
 * `LibraryChanged` and `UserDataChanged`; the client answers `ForceKeepAlive` with periodic
 * `KeepAlive` messages. No polling is done while the socket is up. After a disconnection the
 * app emits [LibraryEvent.FullRefresh] on reconnect because events may have been missed.
 */
class SyncManager(
    private val scope: CoroutineScope,
    private val client: OkHttpClient,
    private val json: Json,
    private val session: SessionManager,
    private val endpoints: EndpointManager,
    private val favorites: FavoritesStore,
    private val onInvalidate: suspend () -> Unit,
) {
    /** Kalena Connect: «Play», «Playstate» and «GeneralCommand» sent by other devices. */
    private val _remoteCommands = MutableSharedFlow<SocketMessage>(extraBufferCapacity = 16)
    val remoteCommands: SharedFlow<SocketMessage> = _remoteCommands

    /** Kalena Connect: the user's sessions, pushed by Jellyfin on every change while [watchSessions] is on. */
    private val _sessionsPush = MutableSharedFlow<JsonElement>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val sessionsPush: SharedFlow<JsonElement> = _sessionsPush

    /** Whether Jellyfin should push the sessions (re-sent after every reconnection). */
    @Volatile
    private var sessionsWanted = false

    /** Completed to cut short the wait before reconnecting. */
    @Volatile
    private var wake = kotlinx.coroutines.CompletableDeferred<Unit>()

    private val _events = MutableSharedFlow<LibraryEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<LibraryEvent> = _events

    private val _status = MutableStateFlow(SyncStatus.DISCONNECTED)
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private var socket: WebSocket? = null
    private var keepAliveJob: Job? = null
    private var hadConnection = false

    fun start() {
        scope.launch {
            combine(
                session.state.map { (it as? SessionState.Active)?.session?.userId }.distinctUntilChanged(),
                endpoints.activeEndpoint,
            ) { userId, endpoint -> userId to endpoint }
                .collectLatest { (userId, endpoint) ->
                    close()
                    if (userId == null || endpoint == null) return@collectLatest
                    connectLoop(endpoint)
                }
        }
    }

    private suspend fun connectLoop(endpoint: ActiveEndpoint) {
        var backoff = 2_000L
        while (coroutineContext.isActive) {
            val closed = kotlinx.coroutines.CompletableDeferred<Unit>()
            _status.value = SyncStatus.CONNECTING
            val request = Request.Builder().url(JellyfinUrls.SOCKET_URL).build()
            socket = client.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _status.value = SyncStatus.CONNECTED
                    backoff = 2_000L
                    if (hadConnection) {
                        scope.launch {
                            onInvalidate()
                            _events.emit(LibraryEvent.FullRefresh)
                        }
                    }
                    hadConnection = true
                    if (sessionsWanted) sendSessionsWatch(webSocket, true)
                    log("connected to ${endpoint.kind}")
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handle(webSocket, text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    closed.complete(Unit)
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    log("socket failure: ${t.javaClass.simpleName}")
                    closed.complete(Unit)
                }
            })
            closed.await()
            _status.value = SyncStatus.DISCONNECTED
            keepAliveJob?.cancel()
            val woken = wake
            withTimeoutOrNull(backoff) { woken.await() }
            if (woken.isCompleted) wake = kotlinx.coroutines.CompletableDeferred()
            backoff = (backoff * 2).coerceAtMost(60_000L)
        }
    }

    private fun handle(webSocket: WebSocket, text: String) {
        val message = try {
            json.decodeFromString(SocketMessage.serializer(), text)
        } catch (_: Exception) {
            return
        }
        when (message.messageType) {
            "ForceKeepAlive" -> {
                val timeoutSeconds = (message.data as? JsonPrimitive)?.intOrNull ?: 60
                startKeepAlive(webSocket, (timeoutSeconds * 1000L / 2).coerceAtLeast(5_000L))
            }
            "LibraryChanged" -> {
                val info = message.data?.let {
                    try { json.decodeFromJsonElement(LibraryUpdateInfoDto.serializer(), it) } catch (_: Exception) { null }
                } ?: return
                scope.launch {
                    onInvalidate()
                    _events.emit(LibraryEvent.Changed(info.itemsAdded, info.itemsUpdated, info.itemsRemoved))
                }
            }
            "UserDataChanged" -> {
                val info = message.data?.let {
                    try { json.decodeFromJsonElement(UserDataChangeInfoDto.serializer(), it) } catch (_: Exception) { null }
                } ?: return
                val ownUser = session.activeSession()?.userId
                if (ownUser != null && info.userId != null && !sameId(ownUser, info.userId)) return
                favorites.setAll(info.userDataList.mapNotNull { d -> d.itemId?.let { it to d.isFavorite } }.toMap())
                scope.launch { _events.emit(LibraryEvent.UserData(info.userDataList.mapNotNull { it.itemId })) }
            }
            "ServerRestarting", "ServerShuttingDown" -> endpoints.refresh()
            "Play", "Playstate", "GeneralCommand" -> _remoteCommands.tryEmit(message)
            "Sessions" -> message.data?.let { _sessionsPush.tryEmit(it) }
        }
    }

    /** Reconnects now if the socket is waiting to (Kalena came back to the screen). */
    fun reconnectNow() {
        if (_status.value == SyncStatus.DISCONNECTED) wake.complete(Unit)
    }

    /** Kalena Connect: asks Jellyfin to push the sessions on every change (or to stop). */
    fun watchSessions(on: Boolean) {
        if (sessionsWanted == on) return
        sessionsWanted = on
        val s = socket
        if (s != null && _status.value == SyncStatus.CONNECTED) sendSessionsWatch(s, on)
    }

    private fun sendSessionsWatch(webSocket: WebSocket, on: Boolean) {
        val message = if (on) OutgoingSocketMessage("SessionsStart", "0,1000") else OutgoingSocketMessage("SessionsStop")
        webSocket.send(json.encodeToString(OutgoingSocketMessage.serializer(), message))
    }

    private fun startKeepAlive(webSocket: WebSocket, periodMs: Long) {
        keepAliveJob?.cancel()
        keepAliveJob = scope.launch {
            val payload = json.encodeToString(OutgoingSocketMessage.serializer(), OutgoingSocketMessage("KeepAlive"))
            while (isActive) {
                webSocket.send(payload)
                delay(periodMs)
            }
        }
    }

    private fun close() {
        keepAliveJob?.cancel()
        socket?.close(1000, null)
        socket = null
        _status.value = SyncStatus.DISCONNECTED
    }

    private fun sameId(a: String, b: String) = a.replace("-", "").equals(b.replace("-", ""), ignoreCase = true)

    private fun log(msg: String) {
        if (BuildConfig.DEBUG) Log.d("SonoraSync", msg)
    }
}
