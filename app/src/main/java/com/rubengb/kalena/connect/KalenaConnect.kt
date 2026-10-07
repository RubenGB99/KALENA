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
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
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
    /** When [positionMs] was true, to move the position on while it plays. */
    val readAtMs: Long,
    val shuffle: Boolean = false,
    /** Jellyfin's RepeatNone / RepeatAll / RepeatOne. */
    val repeatMode: String = "RepeatNone",
    /** The position exactly as the device last reported it (tells a new report from an old one). */
    val reportedPositionMs: Long = positionMs,
    /** How long ago the device last reported its playback (null: unknown). */
    val checkInAgeMs: Long? = null,
) {
    val isKalena: Boolean get() = client.equals("Kalena", ignoreCase = true)
    val isPlaying: Boolean get() = nowPlayingId != null && !isPaused

    /** «Playing» but silent for too long: the app was closed without saying so. */
    val isStale: Boolean get() = isPlaying && (checkInAgeMs ?: 0L) > STALE_MS

    fun positionNow(now: Long = System.currentTimeMillis()): Long =
        if (isPlaying) (positionMs + (now - readAtMs)).coerceAtMost(durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE) else positionMs

    private companion object {
        /** Kalena reports its position every 10 s while it plays. */
        const val STALE_MS = 90_000L
    }
}

/**
 * Kalena Connect between devices, through the user's own Jellyfin (no other server), working
 * like Spotify Connect:
 *
 * - This device tells Jellyfin it can be controlled (capabilities) and obeys the «Play»,
 *   «Playstate» and «GeneralCommand» messages that arrive through the socket ([SyncManager]).
 * - While Kalena is open and nothing plays here, it looks at the user's other devices: when
 *   another Kalena is playing, the player follows it on its own — same song, second, lyrics and
 *   pause — and every button acts there (also choosing songs, shuffle and repeat).
 * - The music can move: to another device (its queue from the current song, at the same
 *   second; this one pauses) or back here (the other one pauses). Starting music here while
 *   following another device pauses that one.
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
) {
    private val _devices = MutableStateFlow<List<ConnectDevice>>(emptyList())
    /** Other devices that can be controlled, refreshed while Kalena is open. */
    val devices: StateFlow<List<ConnectDevice>> = _devices.asStateFlow()

    private val _controlling = MutableStateFlow<ConnectDevice?>(null)
    /** The device whose playback the player shows and controls (null: this one). */
    val controlling: StateFlow<ConnectDevice?> = _controlling.asStateFlow()

    /** «Este teléfono» or «Esta tablet», as this device is called in the device list. */
    val thisDeviceLabel: String
        get() = if (context.resources.configuration.smallestScreenWidthDp >= 600) "Esta tablet" else "Este teléfono"

    /** Whether this device is a tablet (for its icon). */
    val isTablet: Boolean get() = context.resources.configuration.smallestScreenWidthDp >= 600

    private val songs = HashMap<String, Song>()
    private val commandLock = Mutex()
    private val foreground = MutableStateFlow(false)
    /** Last raw reading of each device, to know when a report is new. */
    private val lastSeen = HashMap<String, ConnectDevice>()
    private var lastReadAt = 0L
    /** After a command, the device needs a moment to report it: until then polls do not undo it. */
    private var holdUntil = 0L
    private var missing = 0
    /** A device the user stopped following, and the song it had then (not followed again until it changes). */
    private var dismissed: Pair<String, String?>? = null

    init {
        scope.launch { sync.remoteCommands.collect { obey(it) } }
        scope.launch {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) { foreground.value = true }
                override fun onStop(owner: LifecycleOwner) { foreground.value = false }
            })
        }
        scope.launch { watch() }
        // Music starting here while another device was followed: that one stops (one device plays).
        scope.launch {
            player.localState.map { it.isPlaying }.distinctUntilChanged().drop(1).collect { playing ->
                if (playing) onLocalStarted()
            }
        }
    }

    // ------------------------------------------------------------------------------ Listing

    suspend fun refresh(): List<ConnectDevice> {
        val list = read() ?: return _devices.value
        _devices.value = list
        return list
    }

    private suspend fun read(): List<ConnectDevice>? {
        val userId = session.activeSession()?.userId ?: return null
        val now = System.currentTimeMillis()
        val list = try {
            api.sessions(userId)
                .filter { it.deviceId != identity.deviceId && it.supportsRemoteControl && ("Audio" in it.playableMediaTypes || it.client == "Kalena") }
                .map { it.toDevice(now) }
                .distinctBy { it.key }
                .sortedWith(compareByDescending<ConnectDevice> { it.isPlaying && !it.isStale }.thenBy { it.name.lowercase() })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        val sincePrevious = if (lastReadAt == 0L) Long.MAX_VALUE else now - lastReadAt
        lastReadAt = now
        val merged = list.map { fresh -> settle(fresh, lastSeen[fresh.key], now, sincePrevious) }
        lastSeen.clear()
        merged.forEach { lastSeen[it.key] = it }
        return merged
    }

    /**
     * When the position read now was true. The same report as last time keeps its moment; a new
     * one is at most as old as the time since the previous read (whatever the clocks say), and a
     * first one uses the server's check-in time (up to 12 s).
     */
    private fun settle(fresh: ConnectDevice, previous: ConnectDevice?, now: Long, sincePrevious: Long): ConnectDevice {
        if (previous != null && previous.nowPlayingId == fresh.nowPlayingId && previous.isPaused == fresh.isPaused &&
            previous.reportedPositionMs == fresh.reportedPositionMs
        ) {
            return fresh.copy(readAtMs = previous.readAtMs)
        }
        val age = (fresh.checkInAgeMs ?: 0L).coerceIn(0L, minOf(12_000L, sincePrevious))
        return fresh.copy(readAtMs = now - age)
    }

    private fun SessionInfoDto.toDevice(now: Long): ConnectDevice {
        val position = (playState?.positionTicks ?: 0L) / 10_000
        return ConnectDevice(
            sessionId = id,
            deviceId = deviceId,
            name = deviceName?.takeIf { it.isNotBlank() } ?: client ?: "Dispositivo",
            client = client,
            nowPlayingId = nowPlayingItem?.id,
            nowPlayingTitle = nowPlayingItem?.name,
            nowPlayingArtist = nowPlayingItem?.artists?.joinToString(", ")?.takeIf { it.isNotBlank() } ?: nowPlayingItem?.albumArtist,
            durationMs = (nowPlayingItem?.runTimeTicks ?: 0L) / 10_000,
            positionMs = position,
            isPaused = playState?.isPaused ?: true,
            queueIds = nowPlayingQueue.map { it.id },
            volume = playState?.volumeLevel,
            readAtMs = now,
            shuffle = playState?.playbackOrder.equals("Shuffle", ignoreCase = true),
            repeatMode = playState?.repeatMode ?: "RepeatNone",
            reportedPositionMs = position,
            checkInAgeMs = lastPlaybackCheckIn?.let { ageOf(it, now) },
        )
    }

    private fun ageOf(date: String, now: Long): Long? = try {
        now - Instant.parse(date).toEpochMilli()
    } catch (_: Exception) {
        null
    }

    private val ConnectDevice.key: String get() = deviceId ?: sessionId

    private fun ConnectDevice.sameDevice(other: ConnectDevice) =
        if (deviceId != null && other.deviceId != null) deviceId == other.deviceId else sessionId == other.sessionId

    // ------------------------------------------------------------------------------ Watching

    /**
     * While Kalena is on screen: follows the controlled device (every 1.5 s, the position moving
     * on in between) or, with nothing playing here, looks for another Kalena that plays (every
     * 3 s) and follows it. Nothing is polled in the background.
     */
    private suspend fun watch() {
        foreground.collectLatest { visible ->
            if (!visible) return@collectLatest
            coroutineScope {
                launch {
                    while (isActive) {
                        _controlling.value?.let { publishPosition(it) }
                        delay(250)
                    }
                }
                while (isActive) {
                    val target = _controlling.value
                    if (target != null) {
                        follow(target)
                        delay(FOLLOW_POLL_MS)
                    } else {
                        if (!localBusy()) read()?.let { list ->
                            _devices.value = list
                            autoFollow(list)
                        }
                        delay(IDLE_POLL_MS)
                    }
                }
            }
        }
    }

    private suspend fun follow(target: ConnectDevice) {
        val list = read() ?: return
        _devices.value = list
        val current = _controlling.value ?: return
        if (!current.sameDevice(target)) return
        // Right after a command the device has not reported it yet: what is shown stays.
        if (System.currentTimeMillis() < holdUntil) return
        val fresh = list.firstOrNull { it.sameDevice(current) }
        if (fresh == null || fresh.isStale || fresh.nowPlayingId == null) {
            // Closed, without connection or without music: back to this device after a few tries.
            if (++missing >= 4) stopControlling()
            return
        }
        missing = 0
        _controlling.value = fresh
        publish(fresh)
    }

    private fun localBusy(): Boolean {
        val local = player.localState.value
        return local.isPlaying || (local.playWhenReady && local.isBuffering)
    }

    private fun autoFollow(list: List<ConnectDevice>) {
        if (_controlling.value != null || localBusy()) return
        dismissed?.let { (key, song) ->
            val device = list.firstOrNull { it.key == key }
            if (device == null || device.nowPlayingId != song) dismissed = null
        }
        val playing = list.firstOrNull { d ->
            d.isKalena && d.isPlaying && !d.isStale && dismissed?.first != d.key
        } ?: return
        control(playing)
    }

    private fun onLocalStarted() {
        dismissed = null
        val followed = _controlling.value ?: return
        stopControlling()
        if (followed.isPlaying) scope.launch { attempt { api.sessionPlaystate(followed.sessionId, "Pause") } }
    }

    // ---------------------------------------------------------------------------- Controlling

    /** Controls [device] from here: the player shows what plays there. */
    fun control(device: ConnectDevice) {
        missing = 0
        _controlling.value = device
        publish(device)
    }

    /** Back to showing and controlling this device (what plays elsewhere keeps playing). */
    fun stopControlling() {
        missing = 0
        holdUntil = 0L
        _controlling.value = null
        player.clearRemote()
    }

    /**
     * «Desconectar»: stops following the device without moving the music, and does not follow it
     * again on its own until it plays something else.
     */
    fun disconnect() {
        _controlling.value?.let { dismissed = it.key to it.nowPlayingId }
        stopControlling()
    }

    /**
     * The music moves to [device]: this device's queue from a little before the current song,
     * at the same second; then this device pauses and the player controls [device].
     * With nothing playing here, it only starts controlling it.
     */
    suspend fun transferTo(device: ConnectDevice): Boolean {
        dismissed = null
        _controlling.value?.let { source -> if (!source.sameDevice(device)) return moveBetween(source, device) }
        val local = player.localState.value
        val current = local.current
        if (current == null || local.queue.isEmpty()) {
            control(device)
            return true
        }
        val order = local.queue.map { it.song.id }
        local.queue.forEach { songs[it.song.id] = it.song }
        val at = local.queue.indexOfFirst { it.index == local.currentIndex }.coerceAtLeast(0)
        val from = (at - 10).coerceAtLeast(0)
        val ids = order.subList(from, (from + MAX_TRANSFER).coerceAtMost(order.size))
        val position = player.localPositionNow()
        val ok = attempt {
            api.playOnSession(device.sessionId, "PlayNow", ids.joinToString(","), at - from, position.msToTicks())
        }
        if (!ok) return false
        player.pauseLocal()
        holdUntil = System.currentTimeMillis() + HOLD_MS
        control(
            device.copy(
                nowPlayingId = current.id,
                nowPlayingTitle = current.title,
                isPaused = false,
                positionMs = position,
                readAtMs = System.currentTimeMillis(),
                queueIds = ids,
                durationMs = local.durationMs,
                shuffle = false,
            )
        )
        return true
    }

    /** The music of the followed device moves to another one, at the same second; the first one pauses. */
    private suspend fun moveBetween(source: ConnectDevice, target: ConnectDevice): Boolean {
        val playingId = source.nowPlayingId
        if (playingId == null) {
            control(target)
            return true
        }
        val ids = source.queueIds.ifEmpty { listOf(playingId) }.take(MAX_TRANSFER)
        val at = ids.indexOf(playingId).coerceAtLeast(0)
        val position = source.positionNow()
        val ok = attempt { api.playOnSession(target.sessionId, "PlayNow", ids.joinToString(","), at, position.msToTicks()) }
        if (!ok) return false
        attempt { api.sessionPlaystate(source.sessionId, "Pause") }
        holdUntil = System.currentTimeMillis() + HOLD_MS
        control(
            target.copy(
                nowPlayingId = playingId,
                nowPlayingTitle = source.nowPlayingTitle,
                nowPlayingArtist = source.nowPlayingArtist,
                durationMs = source.durationMs,
                isPaused = false,
                positionMs = position,
                readAtMs = System.currentTimeMillis(),
                queueIds = ids,
            )
        )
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
        val list = ids.mapNotNull { songs[it] }.takeIf { it.size == ids.size } ?: try {
            library.songsByIds(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        }
        if (list.isEmpty()) return false
        val index = list.indexOfFirst { it.id == playingId }.coerceAtLeast(0)
        // Paused first, so both devices never sound at once.
        attempt { api.sessionPlaystate(fresh.sessionId, "Pause") }
        player.play(list, index, PlaybackContext(ContextType.QUEUE, null, fresh.name), startPositionMs = fresh.positionNow())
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
            update(d.copy(isPaused = !d.isPaused, positionMs = d.positionNow(), readAtMs = System.currentTimeMillis()))
            api.sessionPlaystate(d.sessionId, if (d.isPaused) "Unpause" else "Pause")
        }

        override fun next() = command { d -> api.sessionPlaystate(d.sessionId, "NextTrack") }
        override fun previous() = command { d -> api.sessionPlaystate(d.sessionId, "PreviousTrack") }

        override fun seekTo(positionMs: Long) = command { d ->
            update(d.copy(positionMs = positionMs, readAtMs = System.currentTimeMillis()))
            api.sessionPlaystate(d.sessionId, "Seek", positionMs.msToTicks())
        }

        override fun skipTo(queueIndex: Int) = command { d ->
            val ids = d.queueIds
            if (queueIndex in ids.indices) {
                update(d.copy(nowPlayingId = ids[queueIndex], positionMs = 0L, isPaused = false, readAtMs = System.currentTimeMillis()))
                api.playOnSession(d.sessionId, "PlayNow", ids.joinToString(","), queueIndex, 0L)
            }
        }

        override fun play(songs: List<Song>, startIndex: Int, shuffle: Boolean, startPositionMs: Long) = command { d ->
            songs.forEach { this@KalenaConnect.songs[it.id] = it }
            val start = if (shuffle) songs.indices.random() else startIndex.coerceIn(0, songs.size - 1)
            val from = if (songs.size <= MAX_TRANSFER) 0 else (start - 10).coerceIn(0, songs.size - MAX_TRANSFER)
            val ids = songs.subList(from, (from + MAX_TRANSFER).coerceAtMost(songs.size)).map { it.id }
            val song = songs[start]
            update(
                d.copy(
                    nowPlayingId = song.id,
                    nowPlayingTitle = song.title,
                    durationMs = song.durationMs,
                    positionMs = startPositionMs,
                    isPaused = false,
                    queueIds = ids,
                    shuffle = shuffle,
                    readAtMs = System.currentTimeMillis(),
                )
            )
            api.playOnSession(d.sessionId, if (shuffle) "PlayShuffle" else "PlayNow", ids.joinToString(","), start - from, startPositionMs.coerceAtLeast(0).msToTicks())
        }

        override fun enqueue(songs: List<Song>, next: Boolean) = command { d ->
            songs.forEach { this@KalenaConnect.songs[it.id] = it }
            api.playOnSession(d.sessionId, if (next) "PlayNext" else "PlayLast", songs.take(MAX_TRANSFER).joinToString(",") { it.id }, 0, 0L)
        }

        override fun setShuffle(enabled: Boolean) = command { d ->
            update(d.copy(shuffle = enabled))
            api.sessionCommand(d.sessionId, GeneralCommandDto("SetShuffleQueue", mapOf("ShuffleMode" to if (enabled) "Shuffle" else "Sorted")))
        }

        override fun cycleRepeat() = command { d ->
            val mode = when (d.repeatMode) {
                "RepeatNone" -> "RepeatAll"
                "RepeatAll" -> "RepeatOne"
                else -> "RepeatNone"
            }
            update(d.copy(repeatMode = mode))
            api.sessionCommand(d.sessionId, GeneralCommandDto("SetRepeatMode", mapOf("RepeatMode" to mode)))
        }
    }

    /** Shows a change at once (the device confirms it in its next report). */
    private fun update(device: ConnectDevice) {
        holdUntil = System.currentTimeMillis() + HOLD_MS
        _controlling.value = device
        publish(device)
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
                if (wanted.isEmpty()) return@launch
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
            shuffle = device.shuffle,
            repeatMode = when (device.repeatMode) {
                "RepeatAll" -> Player.REPEAT_MODE_ALL
                "RepeatOne" -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            },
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
                "GeneralCommand" -> general(json.decodeFromJsonElement(GeneralCommandDto.serializer(), data))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A command that cannot be understood or carried out is ignored.
        }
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
                    // As when playing here: shuffle goes on after the queue, so the chosen song starts.
                    c.shuffleModeEnabled = false
                    c.setMediaItems(list.map { MediaItems.fromSong(it, context) }, start, (request.startPositionTicks ?: 0L) / 10_000)
                    if (request.playCommand == "PlayShuffle") c.shuffleModeEnabled = true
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

    private suspend fun general(command: GeneralCommandDto) {
        when (command.name) {
            "SetShuffleQueue" -> {
                val shuffle = command.arguments["ShuffleMode"].equals("Shuffle", ignoreCase = true)
                withService { it.shuffleModeEnabled = shuffle }
                return
            }
            "SetRepeatMode" -> {
                val mode = when (command.arguments["RepeatMode"]) {
                    "RepeatAll" -> Player.REPEAT_MODE_ALL
                    "RepeatOne" -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                withService { it.repeatMode = mode }
                return
            }
        }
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
        /** How often the followed device is read. */
        const val FOLLOW_POLL_MS = 1_500L
        /** How often the other devices are looked at while nothing plays here. */
        const val IDLE_POLL_MS = 3_000L
        /** Time a device gets to report a command before polls may change what is shown. */
        const val HOLD_MS = 3_500L
    }
}
