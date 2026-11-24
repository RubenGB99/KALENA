package com.rubengb.kalena.desktop

import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.Jellyfin.Companion.str
import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Radio
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.player.Player
import com.rubengb.kalena.desktop.player.PlayerState
import com.rubengb.kalena.desktop.player.Repeat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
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
    val durationMs: Long = 0,
    val volume: Int? = null,
    val shuffle: Boolean = false,
    val repeat: String = "RepeatNone",
    /** When [positionMs] was read. */
    val readAtMs: Long = System.currentTimeMillis(),
    /** How long ago it last reported its playback to Jellyfin (null: unknown). */
    val checkInAgeMs: Long? = null,
) {
    val playing: Boolean get() = nowPlayingId != null && !paused
    /** Playing, as Jellyfin says, but silent for too long: gone (as the phone's isStale). */
    val stale: Boolean get() = playing && (checkInAgeMs ?: 0L) > Connect.STALE_MS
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
        followOthers()
    }

    // ------------------------------------------------- The last song, everywhere (1.10.0)

    /** A ping of another Kalena: its note is read at once (see [followOthers]). */
    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private var follower: Job? = null

    private fun isPing(data: kotlinx.serialization.json.JsonElement?): Boolean {
        val d = data as? JsonObject ?: return false
        if (d.str("Name") != "DisplayMessage") return false
        val header = (d["Arguments"] as? JsonObject)?.str("Header")
        return header == PING_HEADER || header == HANDOFF_HEADER
    }

    /**
     * Windows 1.10.0 (Jorge, 24-nov: «que cuando abra Kalena salga en el reproductor la canción que
     * estaba escuchando en otro dispositivo y en el mismo progreso» and «que en todos los
     * dispositivos salga siempre la última canción»), as Android 3.5.0. Kalena no longer follows
     * another device on its own (1.9.0): whichever Kalena plays notes its song, queue and second
     * ([watchPlayer]); opening Kalena here (or bringing it back from the tray) shows the last one,
     * paused at that second, and also when another Kalena pings while nothing plays here.
     */
    private fun followOthers() {
        follower?.cancel()
        follower = scope.launch {
            resumeLast(notice = true)
            while (isActive) {
                wake.receive()
                delay(PING_SETTLE_MS)
                resumeLast(notice = false)
            }
        }
    }

    /** The last note brought here (its time). */
    @Volatile private var takenAt = 0L
    /** The device and song brought here last: that device stops when the song plays here. */
    @Volatile private var resumedFrom: Pair<String, String>? = null
    private val resumeLock = kotlinx.coroutines.sync.Mutex()

    /** Brings here, paused at its second, the last song that sounded on another device (see [followOthers]). */
    suspend fun resumeLast(notice: Boolean) = resumeLock.withLock {
        val player = app.player ?: return@withLock
        if (jellyfin.session == null || controlled != null || player.local.value.playing) return@withLock
        val note = jellyfin.lastPlayed() ?: return@withLock
        // The note is one for all devices: someone else's is always newer than this computer's last
        // one (no clocks compared). This computer's own: only with nothing here (Windows keeps no
        // queue when closed), so what sounded here last is back on opening.
        val own = note.device == jellyfin.deviceId
        if (note.at == takenAt || (own && player.local.value.current != null)) return@withLock
        val list = runCatching { songsFor(note.ids.ifEmpty { listOf(note.current) }) }.getOrNull() ?: return@withLock
        val index = list.indexOfFirst { same(it.id, note.current) }
        if (index < 0) return@withLock
        // Still playing there: its second now; else where it was noted (a device switched off
        // stopped somewhere in the last few seconds noted: never guessed further).
        val live = runCatching { devices() }.getOrNull()?.firstOrNull { it.deviceId == note.device && it.playing && !it.stale && it.nowPlayingId?.let { p -> same(p, note.current) } == true }
        val duration = list[index].durationMs
        val position = (live?.positionNow() ?: note.positionMs).let { if (duration > 0) it.coerceAtMost(duration - 1_000) else it }.coerceAtLeast(0L)
        if (controlled != null || player.local.value.playing) return@withLock
        player.load(list, index, PlayContext(PlayContext.Kind.LIBRARY, note.from ?: note.name), position)
        takenAt = note.at
        if (!own) resumedFrom = note.device to note.current
        if (notice && !own) app.say("Sigue donde lo dejaste en «${note.name}»")
    }

    /** This computer's music, noted for the others ([followOthers]). */
    private suspend fun writeLast() {
        val s = app.player?.local?.value ?: return
        val current = s.current ?: return
        if (Radio.isRadio(current.id) || controlled != null) return
        val from = (s.index - 10).coerceAtLeast(0)
        val ids = s.queue.map { it.id }.let { q -> q.subList(from.coerceAtMost(q.size), (from + MAX_TRANSFER).coerceAtMost(q.size)) }
            .filterNot { Radio.isRadio(it) }
            .ifEmpty { listOf(current.id) }
        val at = System.currentTimeMillis()
        // The queue ended at the end of its last song: going on from there would end at once.
        val position = if (current.durationMs > 0 && s.positionMs >= current.durationMs - 1_500) 0L else s.positionMs
        jellyfin.writeLastPlayed(current.id, ids, position, at, s.context?.title)
    }

    /** Stops showing the device followed, and does not follow it again until it plays something else. */
    fun disconnect() {
        stopControlling()
        // Back to this computer's player: the last song of any device, if newer (1.10.0).
        scope.launch { resumeLast(notice = false) }
    }

    /** This computer's music changed: the user's other Kalena are told at once (they show it without waiting). */
    private suspend fun announce() {
        val mine = jellyfin.deviceId
        val others = runCatching { jellyfin.sessions() }.getOrNull().orEmpty()
            .filter { it.str("Client") == "Kalena" && it.str("DeviceId") != mine }
            .mapNotNull { it.str("Id") }
        others.forEach { id ->
            runCatching { jellyfin.commandOn(id, "DisplayMessage", mapOf("Header" to PING_HEADER, "Text" to mine, "TimeoutMs" to "1000")) }
        }
    }

    fun stop() {
        stopControlling()
        follower?.cancel()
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
            player.local
                .map { s -> listOf(s.current?.id, s.playing, s.shuffle, s.repeat, s.volume, s.queue.size) }
                .distinctUntilChanged()
                // A moment's wait, so dragging the volume sends one report and not fifty.
                .collectLatest { delay(400); report() }
        }
        // Music starting here while another device is followed: stop following it (one device plays).
        // The music brought here from another device goes on here: there it stops (Jorge, 24-nov).
        scope.launch {
            player.local.map { it.playing }.distinctUntilChanged().drop(1).collect { playing ->
                if (!playing) return@collect
                if (controlled != null) stopControlling()
                // Only while the song brought is the one starting, and only if it still plays that
                // song there: then also from its second there, not the one brought.
                resumedFrom?.let { (from, song) ->
                    resumedFrom = null
                    if (player.local.value.current?.id?.let { same(it, song) } != true) return@let
                    val there = runCatching { devices() }.getOrNull()
                        ?.firstOrNull { it.deviceId == from && it.playing && it.nowPlayingId?.let { p -> same(p, song) } == true } ?: return@let
                    if (controlled == null && player.local.value.current?.id?.let { same(it, song) } == true) player.seek(there.positionNow())
                    runCatching { jellyfin.playstateOn(there.sessionId, "Pause") }
                }
            }
        }
        // A new song, a play or a pause: noted for the others (Windows 1.10.0, every few seconds
        // while it plays) and then the other Kalena are pinged; a radio station is only pinged.
        scope.launch {
            var wasPlaying = false
            player.local
                .map { s -> s.current?.id to s.playing }
                .distinctUntilChanged()
                .collectLatest { (id, playing) ->
                    val was = wasPlaying
                    wasPlaying = playing
                    if (id == null) return@collectLatest
                    if (Radio.isRadio(id)) {
                        delay(PING_SETTLE_MS)
                        announce()
                        return@collectLatest
                    }
                    when {
                        playing -> {
                            delay(LAST_SETTLE_MS)
                            writeLast()
                            announce()
                            while (true) {
                                delay(LAST_EVERY_MS)
                                writeLast()
                            }
                        }
                        // Paused here: noted only if the note is still this computer's (paused because
                        // the music went on elsewhere, that device's note must stay).
                        was -> {
                            delay(LAST_SETTLE_MS)
                            if (jellyfin.lastPlayed()?.device?.let { it == jellyfin.deviceId } != false) {
                                writeLast()
                                announce()
                            }
                        }
                    }
                }
        }
        // The queue noted for the others (Jellyfin keeps it only when playing stops): see [queueOf].
        scope.launch {
            player.local
                .map { s -> s.current?.id to s.queue.map { it.id }.let { q -> val from = (s.index - 10).coerceAtLeast(0); if (q.isEmpty()) q else q.subList(from, (from + MAX_TRANSFER).coerceAtMost(q.size)) } }
                .distinctUntilChanged()
                .collectLatest { (current, ids) ->
                    delay(1_500)
                    if (current != null && !Radio.isRadio(current) && ids.isNotEmpty()) jellyfin.writeQueueNote(current, ids)
                }
        }
    }

    /**
     * [device]'s queue (Jorge's videos of 15-nov: moved between devices it was lost, Jellyfin
     * keeps a session's queue only when it stops playing): its own note if it holds the song
     * playing there, else Jellyfin's (if it does), else that song alone.
     */
    private suspend fun queueOf(device: ConnectDevice): List<String> {
        val playing = device.nowPlayingId ?: return device.queueIds
        val noted = device.deviceId?.let { jellyfin.queueNote(it) }
        return when {
            noted != null && noted.any { same(it, playing) } -> noted
            device.queueIds.any { same(it, playing) } -> device.queueIds
            else -> listOf(playing)
        }
    }

    private fun same(a: String, b: String) = a.replace("-", "").equals(b.replace("-", ""), ignoreCase = true)

    /** What plays here, with Kalena Connect's part (the queue around it, the volume, shuffle, repeat). */
    fun extra(): Jellyfin.Extra? {
        val s = app.player?.local?.value ?: return null
        if (s.current == null || Radio.isRadio(s.current?.id)) return null
        val from = (s.index - 10).coerceAtLeast(0)
        val ids = s.queue.subList(from, (from + MAX_TRANSFER).coerceAtMost(s.queue.size)).map { it.id }
        val repeat = when (s.repeat) { Repeat.OFF -> "RepeatNone"; Repeat.ALL -> "RepeatAll"; Repeat.ONE -> "RepeatOne" }
        return Jellyfin.Extra(ids, s.volume, s.shuffle, repeat)
    }

    private suspend fun report() {
        val s = app.player?.local?.value ?: return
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
                // Another Kalena's music changed (Windows 1.9.0): read the devices now, nothing else.
                "GeneralCommand" -> if (isPing(data)) { wake.trySend(Unit); return }
            }
            when (type) {
                // An order for this computer: it stops controlling another one first.
                "Play", "Playstate", "GeneralCommand" -> if (controlled != null) stopControlling()
            }
            when (type) {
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
            "PlayNext" -> if (player.local.value.current == null) player.play(list, 0, CONTEXT) else player.playNext(list)
            "PlayLast" -> if (player.local.value.current == null) player.play(list, 0, CONTEXT) else player.addToQueue(list)
            else -> {
                // The song asked for by its id (one Jellyfin no longer has would shift the index).
                val asked = (data["StartIndex"] as? JsonPrimitive)?.intOrNull ?: 0
                val wanted = ids.getOrNull(asked)
                val start = list.indexOfFirst { wanted != null && same(it.id, wanted) }.takeIf { it >= 0 } ?: asked.coerceIn(0, list.lastIndex)
                val at = ((data["StartPositionTicks"] as? JsonPrimitive)?.longOrNull ?: 0L) / 10_000
                player.play(list, start, CONTEXT, shuffle = data.str("PlayCommand") == "PlayShuffle", startMs = at)
            }
        }
    }

    private fun playstate(data: JsonObject) {
        val player = app.player ?: return
        val s = player.local.value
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
        val volume = player.local.value.volume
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
                if (player.local.value.shuffle != on) player.toggleShuffle()
            }
            "SetRepeatMode" -> {
                val want = when (args?.str("RepeatMode")) { "RepeatAll" -> Repeat.ALL; "RepeatOne" -> Repeat.ONE; else -> Repeat.OFF }
                repeat(Repeat.entries.size) { if (player.local.value.repeat != want) player.cycleRepeat() }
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
            durationMs = ((item?.get("RunTimeTicks") as? JsonPrimitive)?.longOrNull ?: 0L) / 10_000,
            volume = (state?.get("VolumeLevel") as? JsonPrimitive)?.intOrNull,
            shuffle = state?.str("PlaybackOrder").equals("Shuffle", ignoreCase = true),
            repeat = state?.str("RepeatMode") ?: "RepeatNone",
            checkInAgeMs = (s.str("LastPlaybackCheckIn") ?: s.str("LastActivityDate"))?.let { at ->
                runCatching { System.currentTimeMillis() - java.time.Instant.parse(at).toEpochMilli() }.getOrNull()
            },
        )
    }

    /**
     * Chooses [device] in «Reproducir en» (as on the phone): this computer's music goes there at
     * the same second (this one pauses), or the music of the device controlled now moves there;
     * then that device is controlled from here (the bar shows what plays there).
     */
    fun choose(device: ConnectDevice) {
        scope.launch {
            try {
                val from = controlled
                when {
                    from != null && from.sessionId == device.sessionId -> return@launch
                    from != null -> moveBetween(from, device)
                    sends() -> sendTo(device)
                    else -> control(device)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                app.say("«${device.name}» no ha respondido")
            }
        }
    }

    /** True when this computer has music of its own to send (not a station). */
    fun sends(): Boolean {
        val current = app.player?.local?.value?.current ?: return false
        return !Radio.isRadio(current.id)
    }

    private suspend fun sendTo(device: ConnectDevice) {
        val player = app.player ?: return
        val s = player.local.value
        val from = (s.index - 10).coerceAtLeast(0)
        val ids = s.queue.subList(from, (from + MAX_TRANSFER).coerceAtMost(s.queue.size)).map { it.id }
        val position = s.positionMs
        jellyfin.playOn(device.sessionId, ids, s.index - from, position)
        if (player.local.value.playing) player.togglePause()
        control(device.copy(nowPlayingId = s.current?.id, nowPlayingTitle = s.current?.title, paused = false, positionMs = position,
            readAtMs = System.currentTimeMillis(), queueIds = ids, durationMs = s.durationMs), hold = true)
        app.say("Sonando en «${device.name}»")
    }

    private suspend fun moveBetween(source: ConnectDevice, target: ConnectDevice) {
        val fresh = devices().firstOrNull { it.sessionId == source.sessionId } ?: source
        val playingId = fresh.nowPlayingId ?: return control(target)
        val ids = queueOf(fresh).take(MAX_TRANSFER)
        val position = fresh.positionNow()
        jellyfin.playOn(target.sessionId, ids, ids.indexOf(playingId).coerceAtLeast(0), position)
        runCatching { jellyfin.playstateOn(fresh.sessionId, "Pause") }
        control(target.copy(nowPlayingId = playingId, nowPlayingTitle = fresh.nowPlayingTitle, nowPlayingArtist = fresh.nowPlayingArtist,
            paused = false, positionMs = position, readAtMs = System.currentTimeMillis(), queueIds = ids, durationMs = fresh.durationMs), hold = true)
        app.say("Sonando en «${target.name}»")
    }

    /** «Este equipo» while controlling another device: its music comes here at the same second (that one pauses). */
    fun bringHere() {
        val device = controlled ?: return
        scope.launch {
            try {
                val fresh = devices().firstOrNull { it.sessionId == device.sessionId } ?: device
                val playingId = fresh.nowPlayingId
                if (playingId == null) {
                    stopControlling()
                    return@launch
                }
                val ids = queueOf(fresh).take(MAX_TRANSFER)
                val list = songsFor(ids)
                if (list.isEmpty()) return@launch
                val index = list.indexOfFirst { it.id == playingId }.coerceAtLeast(0)
                runCatching { jellyfin.playstateOn(fresh.sessionId, "Pause") }
                val position = if (fresh.paused) fresh.positionMs else shown?.positionMs ?: fresh.positionNow()
                stopControlling()
                app.player?.play(list, index, PlayContext(PlayContext.Kind.SEARCH, fresh.name), startMs = position)
                app.say("Sonando en este equipo")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                app.say("No se ha podido traer la música")
            }
        }
    }

    // ------------------------------------------------------ Controlling another

    /** The device controlled from here (the bar shows its music), or null. */
    var controlled by mutableStateOf<ConnectDevice?>(null)
        private set
    private var following: Job? = null
    private var shown: PlayerState? = null
    /** Until then, a reading does not undo what was just ordered (Jellyfin takes a moment to know). */
    private var holdUntil = 0L
    private val songs = HashMap<String, Song>()

    private fun ConnectDevice.positionNow(now: Long = System.currentTimeMillis()): Long =
        if (paused || nowPlayingId == null) positionMs else (positionMs + now - readAtMs).coerceAtMost(durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)

    private suspend fun songsFor(ids: List<String>): List<Song> {
        val missing = ids.filter { it !in songs }
        if (missing.isNotEmpty()) jellyfin.songsByIds(missing).forEach { songs[it.id] = it }
        return ids.mapNotNull { songs[it] }
    }

    private fun control(device: ConnectDevice, hold: Boolean = false) {
        val player = app.player ?: return
        controlled = device
        if (hold) holdUntil = System.currentTimeMillis() + HOLD_MS
        player.control(remote, null)
        scope.launch { show(device) }
        following?.cancel()
        following = scope.launch {
            var missed = 0
            var lastRead = 0L
            while (isActive && controlled != null) {
                delay(250)
                val now = System.currentTimeMillis()
                if (now - lastRead >= READ_EVERY_MS) {
                    lastRead = now
                    val list = runCatching { devices() }.getOrNull()
                    val fresh = list?.firstOrNull { it.sessionId == controlled?.sessionId }
                    if (list != null && fresh == null) {
                        if (++missed >= 3) {
                            val name = controlled?.name
                            stopControlling()
                            app.say("«$name» ya no está disponible")
                            return@launch
                        }
                    } else if (fresh != null) {
                        missed = 0
                        if (now >= holdUntil) {
                            // Jellyfin's queue is old while it plays: the one known here stays while it holds the song.
                            val known = controlled?.queueIds.orEmpty()
                            val playingThere = fresh.nowPlayingId
                            controlled = if (playingThere != null && known.any { same(it, playingThere) } && fresh.queueIds.none { same(it, playingThere) }) fresh.copy(queueIds = known)
                                else if (playingThere != null && fresh.queueIds.none { same(it, playingThere) }) fresh.copy(queueIds = queueOf(fresh))
                                else fresh
                            show(controlled ?: fresh)
                        }
                    }
                }
                tick()
            }
        }
    }

    fun stopControlling() {
        following?.cancel()
        following = null
        controlled = null
        shown = null
        app.player?.control(null)
    }

    /** What plays on [device], for the bar (its queue as songs of the library). */
    private suspend fun show(device: ConnectDevice) {
        val ids = device.queueIds.ifEmpty { listOfNotNull(device.nowPlayingId) }
        val queue = runCatching { songsFor(ids) }.getOrDefault(emptyList())
        if (controlled?.sessionId != device.sessionId) return
        val index = queue.indexOfFirst { it.id == device.nowPlayingId }
        val repeat = when (device.repeat) { "RepeatAll" -> Repeat.ALL; "RepeatOne" -> Repeat.ONE; else -> Repeat.OFF }
        val state = PlayerState(
            queue = queue, index = index, context = PlayContext(PlayContext.Kind.SEARCH, device.name),
            playing = device.playing, positionMs = device.positionNow(),
            durationMs = device.durationMs.takeIf { it > 0 } ?: queue.getOrNull(index)?.durationMs ?: 0,
            shuffle = device.shuffle, repeat = repeat, volume = device.volume ?: shown?.volume ?: 100,
        )
        shown = state
        app.player?.showRemote(state)
    }

    /** The second moves on between readings. */
    private fun tick() {
        val d = controlled ?: return
        val s = shown ?: return
        if (!s.playing) return
        val next = s.copy(positionMs = d.positionNow())
        shown = next
        app.player?.showRemote(next)
    }

    /** What was just ordered shows at once (the next readings confirm it). */
    private fun expect(change: (ConnectDevice) -> ConnectDevice) {
        val d = controlled ?: return
        val now = System.currentTimeMillis()
        controlled = change(d.copy(positionMs = d.positionNow(now), readAtMs = now))
        holdUntil = now + HOLD_MS
        scope.launch { controlled?.let { show(it) } }
    }

    private fun order(block: suspend (ConnectDevice) -> Unit) {
        val d = controlled ?: return
        scope.launch {
            try {
                block(d)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                app.say("«${d.name}» no ha respondido")
            }
        }
    }

    private val remote = object : Player.Remote {
        override fun togglePause() {
            val d = controlled ?: return
            expect { it.copy(paused = !d.paused) }
            order { jellyfin.playstateOn(it.sessionId, if (d.paused) "Unpause" else "Pause") }
        }
        override fun next() = order { jellyfin.playstateOn(it.sessionId, "NextTrack") }
        override fun previous() = order { jellyfin.playstateOn(it.sessionId, "PreviousTrack") }
        override fun skipTo(index: Int) {
            val d = controlled ?: return
            val ids = d.queueIds.ifEmpty { return }
            // [index] is in the queue shown (the songs found in the library).
            val id = shown?.queue?.getOrNull(index)?.id ?: return
            val at = ids.indexOf(id).takeIf { it >= 0 } ?: return
            expect { it.copy(nowPlayingId = id, positionMs = 0, paused = false, durationMs = songs[id]?.durationMs ?: 0) }
            order { jellyfin.playOn(it.sessionId, ids, at, 0) }
        }
        override fun seek(ms: Long) {
            expect { it.copy(positionMs = ms) }
            order { jellyfin.playstateOn(it.sessionId, "Seek", ms) }
        }
        override fun setVolume(percent: Int) {
            val v = percent.coerceIn(0, 100)
            expect { it.copy(volume = v) }
            volumeJob?.cancel()
            // While dragging, only the last value goes.
            volumeJob = scope.launch {
                delay(150)
                order { jellyfin.commandOn(it.sessionId, "SetVolume", mapOf("Volume" to v.toString())) }
            }
        }
        override fun toggleShuffle() {
            val on = !(controlled?.shuffle ?: return)
            expect { it.copy(shuffle = on) }
            order { jellyfin.commandOn(it.sessionId, "SetShuffleQueue", mapOf("ShuffleMode" to if (on) "Shuffle" else "Sorted")) }
        }
        override fun cycleRepeat() {
            val mode = when (controlled?.repeat ?: return) { "RepeatNone" -> "RepeatAll"; "RepeatAll" -> "RepeatOne"; else -> "RepeatNone" }
            expect { it.copy(repeat = mode) }
            order { jellyfin.commandOn(it.sessionId, "SetRepeatMode", mapOf("RepeatMode" to mode)) }
        }
        override fun play(songs: List<Song>, start: Int, shuffle: Boolean) {
            if (songs.isEmpty()) return
            // A station sounds only here (the others cannot play Kalena's radio from Jellyfin).
            if (Radio.isRadio(songs.first().id)) {
                stopControlling()
                app.player?.play(songs, start, PlayContext(PlayContext.Kind.SEARCH, "Radio"))
                return
            }
            // Shuffled here (as the phone does), so the song chosen is the one that starts.
            val queue = if (shuffle) {
                val first = songs.getOrNull(start) ?: songs.random()
                listOf(first) + (songs - first).shuffled()
            } else songs
            val at = if (shuffle) 0 else start.coerceIn(0, songs.lastIndex)
            val from = (at - 10).coerceAtLeast(0)
            val window = queue.subList(from, (from + MAX_TRANSFER).coerceAtMost(queue.size))
            window.forEach { this@Connect.songs[it.id] = it }
            val ids = window.map { it.id }
            expect { it.copy(nowPlayingId = ids[at - from], nowPlayingTitle = window[at - from].title, queueIds = ids, positionMs = 0, paused = false, durationMs = window[at - from].durationMs) }
            order { jellyfin.playOn(it.sessionId, ids, at - from, 0) }
        }
        override fun playNext(songs: List<Song>) = order { jellyfin.playOn(it.sessionId, songs.map { s -> s.id }, 0, 0, "PlayNext"); app.say("Se reproducirá a continuación en «${it.name}»") }
        override fun addToQueue(songs: List<Song>) = order { jellyfin.playOn(it.sessionId, songs.map { s -> s.id }, 0, 0, "PlayLast"); app.say("Añadida a la cola de «${it.name}»") }
    }
    private var volumeJob: Job? = null

    companion object {
        /** At most these songs go from one device to another (as on the phone). */
        const val MAX_TRANSFER = 100
        /** Another Kalena's music changed (as the phone's, 3.4.0): read the devices now. */
        private const val PING_HEADER = "kalena-ping"
        /** While a song plays here, its second is noted this often (Windows 1.10.0). */
        private const val LAST_EVERY_MS = 10_000L
        /** A play, a pause or a new song is noted this long after (the player settles first). */
        private const val LAST_SETTLE_MS = 700L
        /** The phone's move of the music by its headphones: a ping too, never an order. */
        private const val HANDOFF_HEADER = "kalena-handoff"
        /** How long after a change its report is in Jellyfin (the ping and its reading wait so much). */
        private const val PING_SETTLE_MS = 600L
        /** A device playing that has not reported for this long is gone (closed, without connection): as the phone's. */
        const val STALE_MS = 90_000L
        /** How often the controlled device is read (its second moves on in between). */
        private const val READ_EVERY_MS = 1_500L
        private const val HOLD_MS = 2_500L
        private val CONTEXT = PlayContext(PlayContext.Kind.SEARCH, "Cola de reproducción")
    }
}
