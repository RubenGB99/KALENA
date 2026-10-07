package com.rubengb.kalena.connect

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.rubengb.kalena.core.msToTicks
import com.rubengb.kalena.data.jellyfin.DeviceIdentity
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.GeneralCommandDto
import com.rubengb.kalena.data.jellyfin.dto.PlayRequestDto
import com.rubengb.kalena.data.jellyfin.dto.PlaystateRequestDto
import com.rubengb.kalena.data.jellyfin.dto.SessionInfoDto
import com.rubengb.kalena.data.jellyfin.dto.SocketMessage
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.MediaItems
import com.rubengb.kalena.player.PlaybackService
import com.rubengb.kalena.player.PlayerConnection
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Another device of the same user with Kalena (or another Jellyfin app) that can be controlled. */
data class ConnectDevice(
    val sessionId: String,
    val deviceId: String?,
    val name: String,
    val client: String?,
    /** Song playing there (or paused), null when nothing is loaded. */
    val nowPlayingId: String?,
    val nowPlayingTitle: String?,
    val nowPlayingArtist: String?,
    val durationMs: Long,
    val positionMs: Long,
    val isPaused: Boolean,
    val queueIds: List<String>,
    val volume: Int?,
    /** When this was read, to move the position on while it plays. */
    val readAtMs: Long,
) {
    val isKalena: Boolean get() = client.equals("Kalena", ignoreCase = true)
    val isPlaying: Boolean get() = nowPlayingId != null && !isPaused

    fun positionNow(now: Long = System.currentTimeMillis()): Long =
        if (isPlaying) (positionMs + (now - readAtMs)).coerceAtMost(durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE) else positionMs
}

/**
 * Kalena Connect between devices, through the user's own Jellyfin (no other server):
 *
 * - This device tells Jellyfin it can be controlled (capabilities) and obeys the «Play»,
 *   «Playstate» and «GeneralCommand» messages that arrive through the socket ([SyncManager]).
 * - It lists the user's other sessions and can control one: while it does, the player shows
 *   what plays there ([PlayerConnection.showRemote]) and its buttons act on it.
 * - The music can move: to another device (its queue from the current song, at the same
 *   second; this one pauses) or back here (the other one pauses).
 *
 * [scope] runs on the main thread (media controllers live there).
 */
class KalenaConnect(
    private val context: Context,
    private val scope: CoroutineScope,
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val identity: DeviceIdentity,
    private val library: LibraryRepository,
    private val player: PlayerConnection,
    sync: SyncManager,
    private val settings: com.rubengb.kalena.data.settings.SettingsRepository,
) {
    private val _devices = MutableStateFlow<List<ConnectDevice>>(emptyList())
    /** Other devices that can be controlled, refreshed while the device list is open. */
    val devices: StateFlow<List<ConnectDevice>> = _devices.asStateFlow()

    private val _controlling = MutableStateFlow<ConnectDevice?>(null)
    /** The device whose playback the player shows and controls (null: this one). */
    val controlling: StateFlow<ConnectDevice?> = _controlling.asStateFlow()

    private var pollJob: Job? = null
    private var positionJob: Job? = null
    private val songs = HashMap<String, Song>()
    private val commandLock = Mutex()

    init {
        scope.launch { sync.remoteCommands.collect { obey(it) } }
        watchHeadphones()
    }

    // ------------------------------------------------------------- Following the headphones

    /**
     * Headphones that arrive here (Bluetooth, wired, USB) may come from another of the user's
     * devices, where they just paused the music: then it follows them ([handoff]). Devices
     * already connected when Kalena starts do not count.
     */
    private fun watchHeadphones() {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        val known = HashSet<Int>()
        var primed = false
        audio.registerAudioDeviceCallback(object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>) {
                val fresh = added.filter { it.isSink && it.id !in known }
                fresh.forEach { known += it.id }
                if (!primed) {
                    primed = true
                    return
                }
                if (fresh.any { it.type in HEADPHONES } && settings.current.followHeadphones) scope.launch { handoff() }
            }

            override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>) {
                removed.forEach { known -= it.id }
            }
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }

    /**
     * This device's music paused because its headphones left (Android's «becoming noisy»):
     * noted in the user's Jellyfin for a little while, so the device they go to can carry on.
     */
    fun markHeadphonesLeft() {
        scope.launch { writeMarker(identity.deviceId, System.currentTimeMillis()) }
    }

    /**
     * Headphones just arrived: if another device paused for them a moment ago, its queue goes on
     * here at the same second, and that device is told to show and control this one.
     */
    private suspend fun handoff() {
        // The other device may still be writing its note: a few tries.
        var marker: Pair<String, Long>? = null
        for (attempt in 0 until 4) {
            marker = readMarker()?.takeIf { (device, at) -> device != identity.deviceId && System.currentTimeMillis() - at in 0..HANDOFF_WINDOW_MS }
            if (marker != null) break
            delay(1_500)
        }
        val (from, _) = marker ?: return
        val source = read()?.firstOrNull { it.deviceId == from && it.nowPlayingId != null } ?: return
        val playingId = source.nowPlayingId ?: return
        val list = try {
            library.songsByIds(source.queueIds.ifEmpty { listOf(playingId) })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        if (list.isEmpty()) return
        val index = list.indexOfFirst { it.id == playingId }.coerceAtLeast(0)
        var started = false
        withService { c ->
            if (c.isPlaying) return@withService
            val context = PlaybackContext(ContextType.QUEUE, null, source.name)
            c.shuffleModeEnabled = false
            c.setMediaItems(list.map { MediaItems.fromSong(it, context) }, index, source.positionMs)
            c.prepare()
            c.play()
            started = true
        }
        if (!started) return
        if (_controlling.value != null) stopControlling()
        writeMarker("", 0L)
        attempt { api.sessionCommand(source.sessionId, GeneralCommandDto("DisplayMessage", mapOf("Header" to HANDOFF_HEADER, "Text" to identity.deviceId, "TimeoutMs" to "1000"))) }
    }

    private suspend fun readMarker(): Pair<String, Long>? {
        val userId = session.activeSession()?.userId ?: return null
        return try {
            val custom = api.displayPreferences(HANDOFF_ID, userId, CLIENT)["CustomPrefs"] as? kotlinx.serialization.json.JsonObject ?: return null
            val device = (custom["device"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { it.isNotBlank() } ?: return null
            val at = (custom["at"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: return null
            device to at
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun writeMarker(device: String, at: Long) {
        val userId = session.activeSession()?.userId ?: return
        attempt {
            val prefs = api.displayPreferences(HANDOFF_ID, userId, CLIENT)
            val custom = kotlinx.serialization.json.JsonObject(
                mapOf("device" to kotlinx.serialization.json.JsonPrimitive(device), "at" to kotlinx.serialization.json.JsonPrimitive(at.toString())),
            )
            api.updateDisplayPreferences(HANDOFF_ID, userId, CLIENT, kotlinx.serialization.json.JsonObject(prefs + ("CustomPrefs" to custom)))
        }
    }

    // ------------------------------------------------------------------------------ Listing

    suspend fun refresh(): List<ConnectDevice> {
        val list = read() ?: return _devices.value
        _devices.value = list
        _controlling.value?.let { c -> list.firstOrNull { it.sameDevice(c) }?.let { _controlling.value = it } }
        return list
    }

    private suspend fun read(): List<ConnectDevice>? {
        val userId = session.activeSession()?.userId ?: return null
        val now = System.currentTimeMillis()
        return try {
            api.sessions(userId)
                .filter { it.deviceId != identity.deviceId && it.supportsRemoteControl && ("Audio" in it.playableMediaTypes || it.client == "Kalena") }
                .map { it.toDevice(now) }
                .distinctBy { it.deviceId ?: it.sessionId }
                .sortedWith(compareByDescending<ConnectDevice> { it.isPlaying }.thenBy { it.name.lowercase() })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun SessionInfoDto.toDevice(now: Long) = ConnectDevice(
        sessionId = id,
        deviceId = deviceId,
        name = deviceName?.takeIf { it.isNotBlank() } ?: client ?: "Dispositivo",
        client = client,
        nowPlayingId = nowPlayingItem?.id,
        nowPlayingTitle = nowPlayingItem?.name,
        nowPlayingArtist = nowPlayingItem?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: nowPlayingItem?.albumArtist,
        durationMs = (nowPlayingItem?.runTimeTicks ?: 0L) / 10_000,
        positionMs = (playState?.positionTicks ?: 0L) / 10_000,
        isPaused = playState?.isPaused ?: true,
        queueIds = nowPlayingQueue.map { it.id },
        volume = playState?.volumeLevel,
        readAtMs = now,
    )

    private fun ConnectDevice.sameDevice(other: ConnectDevice) =
        if (deviceId != null && other.deviceId != null) deviceId == other.deviceId else sessionId == other.sessionId

    // ---------------------------------------------------------------------------- Controlling

    /** Controls [device] from here: the player shows what plays there. */
    fun control(device: ConnectDevice) {
        _controlling.value = device
        publish(device)
        pollJob?.cancel()
        pollJob = scope.launch {
            var missing = 0
            while (isActive) {
                delay(1_500)
                val list = read() ?: continue
                _devices.value = list
                val target = _controlling.value ?: break
                val fresh = list.firstOrNull { it.sameDevice(target) }
                if (fresh == null) {
                    // Gone (closed, without connection): back to this device after a few tries.
                    if (++missing >= 4) {
                        stopControlling()
                        break
                    }
                    continue
                }
                missing = 0
                _controlling.value = fresh
                publish(fresh)
            }
        }
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive && _controlling.value != null) {
                _controlling.value?.let { publishPosition(it) }
                delay(250)
            }
        }
    }

    /** Back to showing and controlling this device (what plays elsewhere keeps playing). */
    fun stopControlling() {
        pollJob?.cancel()
        pollJob = null
        positionJob?.cancel()
        positionJob = null
        _controlling.value = null
        player.clearRemote()
    }

    /**
     * The music moves to [device]: this device's queue from a little before the current song,
     * at the same second; then this device pauses and the player controls [device].
     * With nothing playing here, it only starts controlling it.
     */
    suspend fun transferTo(device: ConnectDevice): Boolean {
        val local = player.localState.value
        val current = local.current
        if (current == null || local.queue.isEmpty()) {
            control(device)
            return true
        }
        val order = local.queue.map { it.song.id }
        val at = local.queue.indexOfFirst { it.index == local.currentIndex }.coerceAtLeast(0)
        val from = (at - 10).coerceAtLeast(0)
        val ids = order.subList(from, (from + MAX_TRANSFER).coerceAtMost(order.size))
        val ok = attempt {
            api.playOnSession(device.sessionId, "PlayNow", ids.joinToString(","), at - from, player.localPositionNow().msToTicks())
        }
        if (!ok) return false
        player.pauseLocal()
        control(device.copy(nowPlayingId = current.id, nowPlayingTitle = current.title, isPaused = false, positionMs = player.localPositionNow(), readAtMs = System.currentTimeMillis()))
        return true
    }

    /** The music of the controlled device moves here, at the same second; that one pauses. */
    suspend fun transferHere(): Boolean {
        val device = _controlling.value ?: return false
        val fresh = read()?.firstOrNull { it.sameDevice(device) } ?: device
        val playingId = fresh.nowPlayingId
        stopControlling()
        if (playingId == null) return true
        val ids = fresh.queueIds.ifEmpty { listOf(playingId) }
        val list = try {
            library.songsByIds(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        }
        if (list.isEmpty()) return false
        val index = list.indexOfFirst { it.id == playingId }.coerceAtLeast(0)
        player.play(list, index, PlaybackContext(ContextType.QUEUE, null, fresh.name), startPositionMs = fresh.positionNow())
        attempt { api.sessionPlaystate(fresh.sessionId, "Pause") }
        return true
    }

    /** Volume (0–100) of the controlled device. */
    fun setRemoteVolume(volume: Int) {
        val device = _controlling.value ?: return
        _controlling.value = device.copy(volume = volume)
        scope.launch { attempt { api.sessionCommand(device.sessionId, GeneralCommandDto("SetVolume", mapOf("Volume" to volume.coerceIn(0, 100).toString()))) } }
    }

    private val remoteControl = object : PlayerConnection.RemoteControl {
        override fun playPause() = command { d ->
            _controlling.value = d.copy(isPaused = !d.isPaused, positionMs = d.positionNow(), readAtMs = System.currentTimeMillis())
            _controlling.value?.let { publish(it) }
            api.sessionPlaystate(d.sessionId, if (d.isPaused) "Unpause" else "Pause")
        }

        override fun next() = command { d -> api.sessionPlaystate(d.sessionId, "NextTrack") }
        override fun previous() = command { d -> api.sessionPlaystate(d.sessionId, "PreviousTrack") }

        override fun seekTo(positionMs: Long) = command { d ->
            _controlling.value = d.copy(positionMs = positionMs, readAtMs = System.currentTimeMillis())
            api.sessionPlaystate(d.sessionId, "Seek", positionMs.msToTicks())
        }

        override fun skipTo(queueIndex: Int) = command { d ->
            val ids = d.queueIds
            if (queueIndex in ids.indices) api.playOnSession(d.sessionId, "PlayNow", ids.joinToString(","), queueIndex, 0L)
        }
    }

    private fun command(block: suspend (ConnectDevice) -> Any?) {
        val device = _controlling.value ?: return
        scope.launch { attempt { block(device) } }
    }

    /** The player shows [device]'s song (its details fetched once per song). */
    private fun publish(device: ConnectDevice) {
        val id = device.nowPlayingId
        val known = id?.let { songs[it] }
        player.showRemote(remoteControl, uiState(device, known), device.positionNow())
        if (id != null && known == null || device.queueIds.any { it !in songs }) {
            scope.launch {
                val wanted = (listOfNotNull(id) + device.queueIds).distinct().filter { it !in songs }.take(150)
                val fetched = try {
                    library.songsByIds(wanted)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                fetched.forEach { songs[it.id] = it }
                val now = _controlling.value ?: return@launch
                if (now.sameDevice(device)) player.showRemote(remoteControl, uiState(now, now.nowPlayingId?.let { songs[it] }), now.positionNow())
            }
        }
    }

    private fun publishPosition(device: ConnectDevice) {
        player.showRemote(remoteControl, uiState(device, device.nowPlayingId?.let { songs[it] }), device.positionNow())
    }

    private fun uiState(device: ConnectDevice, song: Song?): PlayerUiState {
        val queue = device.queueIds.mapIndexedNotNull { i, id -> songs[id]?.let { QueueEntry(i, it, null) } }
        val currentIndex = device.queueIds.indexOf(device.nowPlayingId).takeIf { it >= 0 } ?: 0
        return PlayerUiState(
            connected = true,
            current = song,
            currentIndex = currentIndex,
            isPlaying = device.isPlaying,
            playWhenReady = device.isPlaying,
            durationMs = device.durationMs.takeIf { it > 0 } ?: (song?.durationMs ?: 0L),
            queue = queue,
            hasNext = true,
            hasPrevious = true,
        )
    }

    private suspend fun attempt(block: suspend () -> Any?): Boolean = try {
        val result = block()
        result !is retrofit2.Response<*> || result.isSuccessful
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    // ------------------------------------------------------------------- Obeying other devices

    private suspend fun obey(message: SocketMessage) = commandLock.withLock {
        val data = message.data ?: return@withLock
        val json = JellyfinJson.instance
        try {
            when (message.messageType) {
                "Play" -> play(json.decodeFromJsonElement(PlayRequestDto.serializer(), data))
                "Playstate" -> playstate(json.decodeFromJsonElement(PlaystateRequestDto.serializer(), data))
                "GeneralCommand" -> {
                    val command = json.decodeFromJsonElement(GeneralCommandDto.serializer(), data)
                    if (command.name == "DisplayMessage" && command.arguments["Header"] == HANDOFF_HEADER) followedTo(command.arguments["Text"])
                    else general(command)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A command that cannot be understood or carried out is ignored.
        }
    }

    /** The headphones took this device's music to [deviceId]: show it and control it from here. */
    private suspend fun followedTo(deviceId: String?) {
        if (deviceId == null) return
        val target = refresh().firstOrNull { it.deviceId == deviceId } ?: return
        control(target)
    }

    private suspend fun play(request: PlayRequestDto) {
        val list = library.songsByIds(request.itemIds)
        if (list.isEmpty()) return
        val context = PlaybackContext(ContextType.QUEUE, null, "Kalena Connect")
        withService { c ->
            when (request.playCommand) {
                "PlayNext", "PlayLast" -> {
                    if (c.mediaItemCount == 0) {
                        c.setMediaItems(list.map { MediaItems.fromSong(it, context) })
                        c.prepare()
                        c.play()
                    } else {
                        val at = if (request.playCommand == "PlayNext") c.currentMediaItemIndex + 1 else c.mediaItemCount
                        c.addMediaItems(at.coerceIn(0, c.mediaItemCount), list.map { MediaItems.fromSong(it, context) })
                    }
                }
                else -> {
                    val start = (request.startIndex ?: 0).coerceIn(0, list.size - 1)
                    c.shuffleModeEnabled = request.playCommand == "PlayShuffle"
                    c.setMediaItems(list.map { MediaItems.fromSong(it, context) }, start, (request.startPositionTicks ?: 0L) / 10_000)
                    c.prepare()
                    c.play()
                }
            }
        }
    }

    private suspend fun playstate(request: PlaystateRequestDto) = withService { c ->
        when (request.command) {
            "Stop", "Pause" -> c.pause()
            "Unpause" -> {
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                c.play()
            }
            "PlayPause" -> if (c.isPlaying) c.pause() else {
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                c.play()
            }
            "NextTrack" -> c.seekToNext()
            "PreviousTrack" -> c.seekToPrevious()
            "Seek" -> request.seekPositionTicks?.let { c.seekTo(it / 10_000) }
            "Rewind" -> c.seekTo((c.currentPosition - 10_000).coerceAtLeast(0))
            "FastForward" -> c.seekTo(c.currentPosition + 30_000)
        }
    }

    private fun general(command: GeneralCommandDto) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        val stream = AudioManager.STREAM_MUSIC
        when (command.name) {
            "SetVolume" -> {
                val volume = command.arguments["Volume"]?.toIntOrNull() ?: return
                val max = audio.getStreamMaxVolume(stream)
                audio.setStreamVolume(stream, (volume.coerceIn(0, 100) * max + 50) / 100, 0)
            }
            "VolumeUp" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, 0)
            "VolumeDown" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, 0)
            "ToggleMute" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_TOGGLE_MUTE, 0)
            "Mute" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0)
            "Unmute" -> audio.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0)
        }
    }

    /**
     * Runs [block] on this device's player through a controller of its own (the app's screen may
     * be closed while another device sends orders), released a little later.
     */
    private suspend fun withService(block: (MediaController) -> Unit) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val c = MediaController.Builder(context, token).buildAsync().await()
        try {
            block(c)
            delay(1_500)
        } finally {
            c.release()
        }
    }

    private companion object {
        /** Songs sent to another device when the music moves there. */
        const val MAX_TRANSFER = 100

        /** Where a device notes that its headphones just left (user's display preferences). */
        const val HANDOFF_ID = "kalena-handoff"
        const val CLIENT = "kalena"
        const val HANDOFF_HEADER = "kalena-handoff"
        /** How long after the headphones left another device its music may still follow them. */
        const val HANDOFF_WINDOW_MS = 20_000L

        val HEADPHONES = setOf(
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            26, // TYPE_BLE_HEADSET (Android 12+)
        )
    }
}
