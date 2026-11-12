package com.rubengb.kalena.desktop

import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Jellyfin.Companion.str
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.player.Player
import com.rubengb.kalena.desktop.player.Repeat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/** Another device of the user's that Kalena Connect can send the music to, or bring it from. */
data class ConnectDevice(
    val sessionId: String,
    val deviceId: String?,
    val name: String,
    val client: String?,
    val nowPlayingId: String?,
    val nowPlayingTitle: String?,
    val nowPlayingArtist: String?,
    val positionMs: Long,
    val paused: Boolean,
    val queueIds: List<String>,
) {
    val playing: Boolean get() = nowPlayingId != null && !paused
}

/**
 * Kalena Connect on Windows (Jorge, 12-nov: «Kalena Connect también en Windows»), as on the phone:
 *
 * - This computer can be controlled: it tells Jellyfin so and listens on its socket for the
 *   orders of the other Kalenas (play these songs from this second, pause, next, the volume,
 *   shuffle, repeat), so the phone or the tablet can send the music here or take it from here.
 *   What plays here goes to Jellyfin with its queue and volume, as the phone reads it.
 * - From here: «Reproducir en» lists the other devices; one sends this computer's music there at
 *   the same second (this one pauses), and with nothing here, the music of one that plays comes
 *   here (that one pauses).
 */
class Connect(private val app: AppState, private val jellyfin: Jellyfin, private val scope: CoroutineScope) {
    private val json = Json { ignoreUnknownKeys = true }
    private var loop: Job? = null
    private var socket: WebSocket? = null
    private var keepAlive: Job? = null

    /** Starts (or restarts, after signing in again) listening; quiet while there is no session. */
    fun start() {
        loop?.cancel()
        loop = scope.launch {
            var backoff = 2_000L
            while (isActive) {
                if (jellyfin.session == null) return@launch
                runCatching { jellyfin.reportCapabilities() }
                val closed = CompletableDeferred<Unit>()
                socket = jellyfin.openSocket(object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        backoff = 2_000L
                        // The socket makes a new session: it must say again what it can do.
                        scope.launch { runCatching { jellyfin.reportCapabilities() } }
                    }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        scope.launch { handle(webSocket, text) }
                    }
                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { closed.complete(Unit) }
                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { closed.complete(Unit) }
                }) ?: return@launch
                try {
                    closed.await()
                } finally {
                    keepAlive?.cancel()
                }
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(60_000L)
            }
        }
        watchPlayer()
    }

    fun stop() {
        loop?.cancel()
        keepAlive?.cancel()
        socket?.close(1000, null)
        socket = null
    }

    private var watching: Job? = null

    /** A pause, a jump or a new queue goes to Jellyfin at once (not only every 10 s), for the other devices. */
    private fun watchPlayer() {
        if (watching != null) return
        val player = app.player ?: return
        watching = scope.launch {
            player.state
                .map { s -> listOf(s.current?.id, s.playing, s.shuffle, s.repeat, s.volume, s.queue.size) }
                .distinctUntilChanged()
                // A moment's wait, so dragging the volume sends one report and not fifty.
                .collectLatest { delay(400); report() }
        }
    }

    /** What plays here, with Kalena Connect's part (the queue around it, the volume, shuffle, repeat). */
    fun extra(): Jellyfin.Extra? {
        val s = app.player?.state?.value ?: return null
        if (s.current == null || Radio.isRadio(s.current?.id)) return null
        val from = (s.index - 10).coerceAtLeast(0)
        val ids = s.queue.subList(from, (from + MAX_TRANSFER).coerceAtMost(s.queue.size)).map { it.id }
        val repeat = when (s.repeat) { Repeat.OFF -> "RepeatNone"; Repeat.ALL -> "RepeatAll"; Repeat.ONE -> "RepeatOne" }
        return Jellyfin.Extra(ids, s.volume, s.shuffle, repeat)
    }

    private suspend fun report() {
        val s = app.player?.state?.value ?: return
        val song = s.current ?: return
        if (Radio.isRadio(song.id)) return
        jellyfin.reportProgress(song.id, s.positionMs, !s.playing, extra())
    }

    // ---------------------------------------------------------------- Obeying

    private suspend fun handle(webSocket: WebSocket, text: String) {
        val message = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return
        val type = message.str("MessageType")
        val data = message["Data"]
        try {
            when (type) {
                "ForceKeepAlive" -> {
                    val seconds = (data as? JsonPrimitive)?.intOrNull ?: 60
                    keepAlive?.cancel()
                    keepAlive = scope.launch {
                        while (isActive) {
                            webSocket.send("{\"MessageType\":\"KeepAlive\"}")
                            delay((seconds * 1000L / 2).coerceAtLeast(5_000L))
                        }
                    }
                }
                "Play" -> (data as? JsonObject)?.let { play(it) }
                "Playstate" -> (data as? JsonObject)?.let { playstate(it) }
                "GeneralCommand" -> (data as? JsonObject)?.let { general(it) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // An order that cannot be understood or carried out is ignored.
        }
    }

    private suspend fun play(data: JsonObject) {
        val player = app.player ?: return
        val ids = (data["ItemIds"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val list = jellyfin.songsByIds(ids)
        if (list.isEmpty()) return
        when (data.str("PlayCommand")) {
            "PlayNext" -> if (player.state.value.current == null) player.play(list, 0, CONTEXT) else player.playNext(list)
            "PlayLast" -> if (player.state.value.current == null) player.play(list, 0, CONTEXT) else player.addToQueue(list)
            else -> {
                val start = ((data["StartIndex"] as? JsonPrimitive)?.intOrNull ?: 0).coerceIn(0, list.lastIndex)
                val at = ((data["StartPositionTicks"] as? JsonPrimitive)?.longOrNull ?: 0L) / 10_000
                player.play(list, start, CONTEXT, shuffle = data.str("PlayCommand") == "PlayShuffle", startMs = at)
            }
        }
    }

    private fun playstate(data: JsonObject) {
        val player = app.player ?: return
        val s = player.state.value
        when (data.str("Command")) {
            "Stop", "Pause" -> if (s.playing) player.togglePause()
            "Unpause" -> if (!s.playing) player.togglePause()
            "PlayPause" -> player.togglePause()
            "NextTrack" -> player.next()
            "PreviousTrack" -> player.previous()
            "Seek" -> (data["SeekPositionTicks"] as? JsonPrimitive)?.longOrNull?.let { player.seek(it / 10_000) }
            "Rewind" -> player.seek((s.positionMs - 10_000).coerceAtLeast(0))
            "FastForward" -> player.seek(s.positionMs + 30_000)
        }
    }

    private var beforeMute = 100

    private fun general(data: JsonObject) {
        val player = app.player ?: return
        val args = data["Arguments"] as? JsonObject
        val volume = player.state.value.volume
        fun setVolume(v: Int) { player.setVolume(v.coerceIn(0, 100)); app.saveVolume(v.coerceIn(0, 100)) }
        when (data.str("Name")) {
            "SetVolume" -> args?.str("Volume")?.toIntOrNull()?.let(::setVolume)
            "VolumeUp" -> setVolume(volume + 5)
            "VolumeDown" -> setVolume(volume - 5)
            "Mute" -> if (volume > 0) { beforeMute = volume; setVolume(0) }
            "Unmute" -> if (volume == 0) setVolume(beforeMute)
            "ToggleMute" -> if (volume > 0) { beforeMute = volume; setVolume(0) } else setVolume(beforeMute)
            "SetShuffleQueue" -> {
                val on = args?.str("ShuffleMode").equals("Shuffle", ignoreCase = true)
                if (player.state.value.shuffle != on) player.toggleShuffle()
            }
            "SetRepeatMode" -> {
                val want = when (args?.str("RepeatMode")) { "RepeatAll" -> Repeat.ALL; "RepeatOne" -> Repeat.ONE; else -> Repeat.OFF }
                repeat(Repeat.entries.size) { if (player.state.value.repeat != want) player.cycleRepeat() }
            }
        }
    }

    // ------------------------------------------------------------- From here

    /** The user's other devices that can be controlled (Kalena first, the ones playing before). */
    suspend fun devices(): List<ConnectDevice> = jellyfin.sessions()
        .filter { s ->
            s.str("DeviceId") != jellyfin.deviceId &&
                (s["SupportsRemoteControl"] as? JsonPrimitive)?.booleanOrNull == true &&
                (s.str("Client") == "Kalena" || (s["PlayableMediaTypes"] as? JsonArray).orEmpty().any { (it as? JsonPrimitive)?.contentOrNull == "Audio" })
        }
        .map(::device)
        .distinctBy { it.deviceId ?: it.sessionId }
        .sortedWith(compareByDescending<ConnectDevice> { it.playing }.thenByDescending { it.client == "Kalena" }.thenBy { it.name })

    private fun device(s: JsonObject): ConnectDevice {
        val item = s["NowPlayingItem"] as? JsonObject
        val state = s["PlayState"] as? JsonObject
        return ConnectDevice(
            sessionId = s.str("Id") ?: "",
            deviceId = s.str("DeviceId"),
            name = s.str("DeviceName")?.takeIf { it.isNotBlank() } ?: s.str("Client") ?: "Dispositivo",
            client = s.str("Client"),
            nowPlayingId = item?.str("Id"),
            nowPlayingTitle = item?.str("Name"),
            nowPlayingArtist = (item?.get("Artists") as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.joinToString(", ").ifBlank { item?.str("AlbumArtist") },
            positionMs = ((state?.get("PositionTicks") as? JsonPrimitive)?.longOrNull ?: 0L) / 10_000,
            paused = (state?.get("IsPaused") as? JsonPrimitive)?.booleanOrNull ?: true,
            queueIds = (s["NowPlayingQueue"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.str("Id") },
        )
    }

    /** True when choosing [device] sends this computer's music there (else it brings its music here). */
    fun sends(device: ConnectDevice): Boolean {
        val s = app.player?.state?.value ?: return false
        val current = s.current ?: return false
        return !Radio.isRadio(current.id) && (s.playing || !device.playing)
    }

    /** Sends the music there at the same second (this one pauses), or brings it here (that one pauses). */
    fun choose(device: ConnectDevice) {
        scope.launch {
            try {
                if (sends(device)) sendTo(device) else bringFrom(device)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                app.say("«${device.name}» no ha respondido")
            }
        }
    }

    private suspend fun sendTo(device: ConnectDevice) {
        val player = app.player ?: return
        val s = player.state.value
        val from = (s.index - 10).coerceAtLeast(0)
        val ids = s.queue.subList(from, (from + MAX_TRANSFER).coerceAtMost(s.queue.size)).map { it.id }
        jellyfin.playOn(device.sessionId, ids, s.index - from, player.state.value.positionMs)
        if (player.state.value.playing) player.togglePause()
        app.say("Sonando en «${device.name}»")
    }

    private suspend fun bringFrom(device: ConnectDevice) {
        val player = app.player ?: return
        // Read again: the second where it is now.
        val fresh = devices().firstOrNull { it.sessionId == device.sessionId } ?: device
        val playingId = fresh.nowPlayingId
        if (playingId == null) {
            app.say("En «${device.name}» no suena nada")
            return
        }
        val ids = fresh.queueIds.ifEmpty { listOf(playingId) }.take(MAX_TRANSFER)
        val list = jellyfin.songsByIds(ids)
        if (list.isEmpty()) return
        val index = list.indexOfFirst { it.id == playingId }.coerceAtLeast(0)
        runCatching { jellyfin.playstateOn(fresh.sessionId, "Pause") }
        player.play(list, index, PlayContext(PlayContext.Kind.SEARCH, fresh.name), startMs = fresh.positionMs)
        app.say("Sonando en este equipo")
    }

    companion object {
        /** At most these songs go from one device to another (as on the phone). */
        const val MAX_TRANSFER = 100
        private val CONTEXT = PlayContext(PlayContext.Kind.SEARCH, "Kalena Connect")
    }
}
