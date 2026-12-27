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
import com.rubengb.kalena.data.repository.UserRepository
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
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
    /** Jellyfin's time of the device's last report (its own steps in between leave it). */
    val checkIn: String? = null,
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
 *   «Playstate» and «GeneralCommand» messages that arrive through the socket ([SyncManager]),
 *   through one media controller kept for a minute (orders are carried out at once, in order).
 * - While Kalena is open and nothing plays here, it looks at the user's other devices: when
 *   another Kalena is playing, the player follows it on its own — same song, second, lyrics and
 *   pause — and every button acts there (also choosing songs, shuffle and repeat).
 *   Jellyfin pushes every change of the sessions through the socket (administrators), so the
 *   player follows at once; otherwise, and as a safety net, they are read every second.
 * - The position shown runs on its own clock and is corrected smoothly (never jumping back
 *   for small differences); the lyrics read it on every frame.
 * - The music can move: to another device (its queue from the current song, at the same
 *   second; this one pauses) or back here (the other one pauses). Moves run in this object's
 *   scope (closing the device list never cuts them) and are confirmed: if the other device does
 *   not start, the music goes on here. Starting music here while following another device
 *   pauses that one.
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
    private val sync: SyncManager,
    private val users: UserRepository,
    private val settings: com.rubengb.kalena.data.settings.SettingsRepository,
) {
    private val _devices = MutableStateFlow<List<ConnectDevice>>(emptyList())
    /** Other devices that can be controlled, refreshed while Kalena is open. */
    val devices: StateFlow<List<ConnectDevice>> = _devices.asStateFlow()

    private val _controlling = MutableStateFlow<ConnectDevice?>(null)
    /** The device whose playback the player shows and controls (null: this one). */
    val controlling: StateFlow<ConnectDevice?> = _controlling.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Short messages for the user when something fails («… no respondió»), shown by the app. */
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    /** «Este teléfono» or «Esta tablet», as this device is called in the device list. */
    val thisDeviceLabel: String
        get() = if (isTablet) "Esta tablet" else "Este teléfono"

    /** Whether this device is a tablet (for its icon). */
    val isTablet: Boolean get() = context.resources.configuration.smallestScreenWidthDp >= 600

    private val _off = MutableStateFlow(false)
    /**
     * Kalena Connect switched off in the car (Jorge, 4-dic; Ajustes and the car's side bar): this
     * device is out of Connect altogether — nothing brought from the others, the headphones not
     * followed, not listed on the others (Jellyfin is told it cannot be controlled) nor obeying
     * them, and its music not noted for them. Only while in Coche: out of it, back as always.
     */
    val off: StateFlow<Boolean> = _off.asStateFlow()
    private val isOff: Boolean get() = _off.value
    /** The saved settings were read (until then [off] is not known: the phone just started). */
    private val settingsKnown = MutableStateFlow(false)

    /** Whether Connect is off, once the saved settings are read (for what Jellyfin is told on connecting). */
    suspend fun offOnceKnown(): Boolean {
        settingsKnown.first { it }
        return _off.value
    }

    private val songs = HashMap<String, Song>()
    private val commandLock = Mutex()
    private val moveLock = Mutex()
    private val foreground = MutableStateFlow(false)
    /**
     * The watch is using Kalena (it asked something lately): the other devices are watched as
     * if Kalena were on screen, so the watch shows the music of the tablet too (Jorge, 11-nov).
     */
    private val watchActive = MutableStateFlow(false)
    private var watchUntil = 0L
    private var watchTimer: kotlinx.coroutines.Job? = null
    /** Kalena on screen or the watch using it. */
    private val awake = combine(foreground, watchActive) { a, b -> a || b }.distinctUntilChanged()
    /**
     * The device followed was taken on its own: for the watch (Kalena closed) and, since 3.6.5, on
     * screen while nothing sounds here (Jorge, 25-nov: «que en el que no está sonando se viera que se
     * está reproduciendo»). Its play button works the device where it sounds (3.6.8).
     */
    private var autoFollowed = false
    /** Not followed on its own again until then: the music was just brought here (3.6.5). */
    private var followAgainAt = 0L

    /**
     * A ping from another Kalena (3.4.0): its music changed, so the devices are read at once
     * instead of at the next turn of [watch] — the one way that is immediate also for users who
     * are not administrators (Jellyfin pushes the sessions only to them) and with the screen off.
     */
    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)

    /** Last raw reading of each device, to know when a report is new. */
    private val lastSeen = HashMap<String, ConnectDevice>()
    /** When each device last appeared in a reading (it stays listed for a moment after). */
    private val seenAt = HashMap<String, Long>()
    /** When Jellyfin last pushed the sessions (no need to ask while it keeps doing so). */
    private var lastPushAt = 0L
    private var missing = 0
    /** A device the user stopped following, and the song it had then (not followed again until it changes). */
    private var dismissed: Pair<String, String?>? = null

    /**
     * A command sent to the followed device: until it reports the result (or [until] passes),
     * readings do not undo what the player already shows.
     */
    private class Pending(val until: Long, val done: (ConnectDevice) -> Boolean, val onTimeout: (() -> Unit)? = null)
    private var pending: Pending? = null

    /** The position shown for the followed device (see [shownPosition]). */
    private var clockPos = 0L
    private var clockAt = 0L
    private var clockRate = 1.0
    private var clockUntil = 0L

    init {
        scope.launch {
            // The saved settings only (not the defaults while they are read): never «on» by mistake.
            settings.stored
                .map { it.effectiveScreenMode(isTablet) == com.rubengb.kalena.data.settings.ScreenMode.CAR && !it.carConnect }
                .distinctUntilChanged()
                .collect { nowOff ->
                    val first = !settingsKnown.value
                    _off.value = nowOff
                    settingsKnown.value = true
                    if (nowOff) {
                        // Out at once: nothing followed nor listed any more.
                        if (_controlling.value != null) stopControlling()
                        _devices.value = emptyList()
                        lastSeen.clear()
                        seenAt.clear()
                        resumedFrom = null
                    }
                    // A change (not the first reading: that goes with connecting, in AppContainer).
                    if (!first && session.state.value is com.rubengb.kalena.data.session.SessionState.Active) users.reportCapabilities(controllable = !nowOff)
                    if (!nowOff) wake.trySend(Unit)
                }
        }
        scope.launch { sync.remoteCommands.collect { obey(it) } }
        scope.launch {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) { foreground.value = true }
                override fun onStop(owner: LifecycleOwner) {
                    foreground.value = false
                    // Shown here on its own only while on screen (3.6.5): off screen, unless the watch
                    // wants it, the player goes back to this device's, with what sounded last paused.
                    if (autoFollowed && _controlling.value != null && !watchActive.value) {
                        stopControlling()
                        scope.launch { resumeLast(notice = false) }
                    }
                }
            })
        }
        // Back on screen (or the watch asking): a socket waiting to reconnect does so now (orders and pushes go through it).
        scope.launch { awake.collect { if (it) sync.reconnectNow() } }
        // Jellyfin pushes the sessions while Kalena is open (only for administrators).
        scope.launch {
            combine(awake, users.profile.map { it?.isAdministrator == true }, _off) { visible, admin, off -> visible && admin && !off }
                .distinctUntilChanged()
                .collect { sync.watchSessions(it) }
        }
        scope.launch {
            sync.sessionsPush.conflate().collect { data ->
                onPush(data)
                delay(200)
            }
        }
        scope.launch { watch() }
        // 3.5.0: nothing of Kalena Connect stays awake with Kalena closed (Jorge, 24-nov): the
        // channels of 3.4.0's notification go, so they do not linger in Android's settings.
        context.getSystemService(android.app.NotificationManager::class.java)?.let { nm ->
            OLD_CHANNELS.forEach { runCatching { nm.deleteNotificationChannel(it) } }
        }
        // Opening Kalena: what sounded last, on whichever device, is here paused at its second (3.5.0).
        scope.launch {
            combine(foreground, session.state.map { it is com.rubengb.kalena.data.session.SessionState.Active }) { visible, signed -> visible && signed }
                .distinctUntilChanged()
                .collect { open ->
                    if (!open) return@collect
                    // Not before knowing whether Connect is off in the car.
                    settingsKnown.first { it }
                    // (A device followed for the watch stays followed on screen: 3.6.2, Jorge: «que en
                    // el que no está sonando se viera que se está reproduciendo».)
                    resumeLast(notice = true)
                }
        }
        // Music starting here while another device was followed: that one stops (one device plays).
        scope.launch {
            player.localState.map { it.isPlaying }.distinctUntilChanged().drop(1).collect { playing ->
                if (playing) onLocalStarted()
            }
        }
        watchHeadphones()
        publishQueue()
        publishLast()
    }

    // ------------------------------------------------------------------- The queue, for the others

    /**
     * Jorge's videos of 15-nov (phone, tablet and Windows at once): the music moved between
     * devices lost its queue — «Siguiente» on the tablet started the same song again — because
     * Jellyfin keeps a session's queue only when it stops playing (`OnPlaybackStopped`), never
     * while it plays: the queue read from the sessions was old or empty. So each device notes its
     * own queue (the songs around the one playing, as reported) in the user's display preferences,
     * one note per device, and the others read it there when they take or show its music.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun publishQueue() {
        scope.launch {
            player.localState
                .map { s -> s.current?.id to s.queue.let { q -> windowAround(q.map { it.song.id }, q.indexOfFirst { it.index == s.currentIndex }) } }
                .distinctUntilChanged()
                .debounce(QUEUE_NOTE_DELAY_MS)
                .collect { (current, ids) -> if (current != null && ids.isNotEmpty()) writeQueue(current, ids) }
        }
    }

    private fun windowAround(order: List<String>, at: Int): List<String> {
        if (order.isEmpty()) return emptyList()
        val from = (at.coerceAtLeast(0) - 10).coerceAtLeast(0)
        return order.subList(from, (from + MAX_TRANSFER).coerceAtMost(order.size))
    }

    private suspend fun writeQueue(current: String, ids: List<String>) {
        if (isOff) return
        val userId = session.activeSession()?.userId ?: return
        val id = QUEUE_ID_PREFIX + identity.deviceId
        attempt {
            val prefs = api.displayPreferences(id, userId, CLIENT)
            val custom = kotlinx.serialization.json.JsonObject(
                mapOf(
                    "current" to kotlinx.serialization.json.JsonPrimitive(current),
                    "ids" to kotlinx.serialization.json.JsonPrimitive(ids.joinToString(",")),
                    "at" to kotlinx.serialization.json.JsonPrimitive(System.currentTimeMillis().toString()),
                ),
            )
            api.updateDisplayPreferences(id, userId, CLIENT, kotlinx.serialization.json.JsonObject(prefs + ("CustomPrefs" to custom)))
        }
    }

    /**
     * [device]'s queue: its own note if it holds the song playing there, else Jellyfin's (if it
     * does), else that song alone.
     */
    private suspend fun queueOf(device: ConnectDevice): List<String> {
        val playing = device.nowPlayingId ?: return device.queueIds
        val noted = device.deviceId?.let { readQueue(it) }
        return when {
            noted != null && noted.any { sameId(it, playing) } -> noted
            device.queueIds.any { sameId(it, playing) } -> device.queueIds
            else -> listOf(playing)
        }
    }

    private suspend fun readQueue(deviceId: String): List<String>? {
        val userId = session.activeSession()?.userId ?: return null
        return try {
            val custom = api.displayPreferences(QUEUE_ID_PREFIX + deviceId, userId, CLIENT)["CustomPrefs"] as? kotlinx.serialization.json.JsonObject ?: return null
            (custom["ids"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.split(",")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** The followed device's queue, read from its note when the song there is not in the one shown. */
    private var queueReading: Job? = null
    private fun refreshQueue(device: ConnectDevice) {
        val playing = device.nowPlayingId ?: return
        if (device.queueIds.size > 1 && device.queueIds.any { sameId(it, playing) }) return
        if (queueReading?.isActive == true) return
        queueReading = scope.launch {
            val ids = queueOf(device)
            val now = _controlling.value ?: return@launch
            if (!now.sameDevice(device) || now.nowPlayingId != playing || ids == now.queueIds) return@launch
            val updated = now.copy(queueIds = ids)
            _controlling.value = updated
            publish(updated)
        }
    }

    // ------------------------------------------------------------ The last song, everywhere

    /**
     * 3.5.0 (Jorge, 24-nov: «si estoy escuchando en la tablet o en el PC Morenito de Inna y tengo
     * que apagarlo… que cuando abra Kalena en el móvil salga en el reproductor la canción que estaba
     * escuchando en otro dispositivo y en el mismo progreso» and «que en todos los dispositivos
     * salga siempre la última canción independiente del dispositivo»). Whichever Kalena plays notes
     * in the user's Jellyfin what plays, its queue and its second: on a new song, a play or a
     * pause, and every [LAST_NOTE_EVERY_MS] while it plays (so a computer switched off or a tablet
     * out of battery leaves it almost exact). Any other Kalena opened shows it, paused, at that
     * second ([resumeLast]); playing it there stops it on the device it came from.
     */
    private class LastPlayed(
        val device: String,
        val name: String,
        val current: String,
        val ids: List<String>,
        val positionMs: Long,
        val at: Long,
        val from: String?,
    )

    private val notes by lazy { context.getSharedPreferences("kalena_connect", Context.MODE_PRIVATE) }
    /** The device whose music was brought here last: it stops when it plays here ([onLocalStarted]). */
    @Volatile private var resumedFrom: Pair<String, String>? = null
    private val resumeLock = Mutex()
    /** When a «Pause» (or «Stop») order from another device last arrived here. */
    @Volatile private var pausedByOrderAt = 0L

    private fun publishLast() {
        scope.launch {
            var wasPlaying = false
            player.localState
                // Playing or about to (a stall to buffer is not a pause: no note nor ping for it).
                .map { s -> s.current?.id to (s.isPlaying || (s.playWhenReady && s.isBuffering)) }
                .distinctUntilChanged()
                .collectLatest { (id, playing) ->
                    val was = wasPlaying
                    wasPlaying = playing
                    // Connect off in the car: this device's music is not noted for the others.
                    if (id == null || isOff) return@collectLatest
                    // A radio station is not noted (it has no second to go on from), only told.
                    if (com.rubengb.kalena.data.radio.Radio.isRadio(id)) {
                        delay(PING_SETTLE_MS)
                        announce()
                        return@collectLatest
                    }
                    when {
                        playing -> {
                            pausedByOrderAt = 0L
                            delay(LAST_NOTE_SETTLE_MS)
                            writeLast()
                            announce()
                            // Until the song changes or it pauses (collectLatest cancels this then).
                            while (true) {
                                delay(LAST_NOTE_EVERY_MS)
                                writeLast()
                            }
                        }
                        // Paused here (not a queue restored on starting, never played): noted where it
                        // stopped, only if the note is still this device's. Paused because the music
                        // went on elsewhere (an order from there), that device's note must stay.
                        was -> {
                            delay(LAST_NOTE_SETTLE_MS)
                            // Paused by the device where it now goes on (its «Pause» order): its note
                            // stays, and it is brought here, paused at its second, so playing here again
                            // goes on from there (Jorge's videos of 25-nov, phone and tablet: the order
                            // came after that device's ping, ignored while this one still played, and
                            // the phone went on from its own old second, 0:27 instead of 0:54).
                            val byOrder = System.currentTimeMillis() - pausedByOrderAt < BY_ORDER_MS
                            pausedByOrderAt = 0L
                            if (byOrder) {
                                // Outside this collector: bringing the other song changes [id] and
                                // would cancel it halfway.
                                scope.launch { bringWhatGoesOnElsewhere() }
                            } else if (readLast()?.device?.let { it == identity.deviceId } != false) {
                                // Paused by hand: as before (a note of another device that is not
                                // playing is left alone, and nothing is brought over what is here).
                                writeLast()
                                announce()
                            }
                        }
                    }
                }
        }
    }

    /**
     * This device was paused because the music went on in another one: that one's note, once it is
     * written (it may take a moment), is brought here ([resumeLast]), only while nothing plays here.
     */
    private suspend fun bringWhatGoesOnElsewhere() {
        repeat(BRING_TRIES) { i ->
            if (i > 0) delay(BRING_EVERY_MS)
            if (localBusy() || _controlling.value != null) return
            // On screen only, as the rest of [resumeLast]'s triggers: opening Kalena brings it anyway.
            if (!foreground.value) return@repeat
            val note = readLast() ?: return@repeat
            if (note.device != identity.deviceId) {
                resumeLast(notice = false)
                return
            }
        }
        // Still this device's: the pause came from someone handling this device (the speaker
        // button elsewhere, Jellyfin's web), not from music going on elsewhere. Noted as a pause by
        // hand would be, so its second and the others are right.
        if (localBusy() || _controlling.value != null) return
        if (readLast()?.device?.let { it == identity.deviceId } != false) {
            writeLast()
            announce()
        }
    }

    private suspend fun writeLast() {
        // Connect off in the car (also switched off while a song plays: the loop goes on).
        if (isOff) return
        val state = player.localState.value
        val current = state.current ?: return
        if (com.rubengb.kalena.data.radio.Radio.isRadio(current.id) || _controlling.value != null) return
        val userId = session.activeSession()?.userId ?: return
        val position = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { player.localPositionNow() }
        val ids = windowAround(state.queue.map { it.song.id }, state.queue.indexOfFirst { it.index == state.currentIndex })
            .filterNot { com.rubengb.kalena.data.radio.Radio.isRadio(it) }
            .ifEmpty { listOf(current.id) }
        val at = System.currentTimeMillis()
        val name = identity.deviceName.ifBlank { if (isTablet) "tu tablet" else "tu móvil" }
        // The queue ended at the end of its last song: going on from there would end at once.
        val noted = if (current.durationMs > 0 && position >= current.durationMs - 1_500) 0L else position
        val fields = buildMap {
            put("device", identity.deviceId)
            put("name", name)
            put("current", current.id)
            put("ids", ids.joinToString(","))
            put("pos", noted.coerceAtLeast(0).toString())
            put("at", at.toString())
            state.currentContext?.title?.takeIf { it.isNotBlank() && !(state.currentContext?.isAutoplay ?: false) }?.let { put("from", it) }
        }
        attempt {
            val prefs = api.displayPreferences(LAST_ID, userId, CLIENT)
            val custom = kotlinx.serialization.json.JsonObject(fields.mapValues { kotlinx.serialization.json.JsonPrimitive(it.value) })
            api.updateDisplayPreferences(LAST_ID, userId, CLIENT, kotlinx.serialization.json.JsonObject(prefs + ("CustomPrefs" to custom)))
        }
    }

    private suspend fun readLast(): LastPlayed? {
        val userId = session.activeSession()?.userId ?: return null
        return try {
            val custom = api.displayPreferences(LAST_ID, userId, CLIENT)["CustomPrefs"] as? kotlinx.serialization.json.JsonObject ?: return null
            fun text(key: String) = (custom[key] as? kotlinx.serialization.json.JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
            LastPlayed(
                device = text("device") ?: return null,
                name = text("name") ?: "otro dispositivo",
                current = text("current") ?: return null,
                ids = text("ids")?.split(",")?.filter { it.isNotBlank() }.orEmpty(),
                positionMs = text("pos")?.toLongOrNull() ?: 0L,
                at = text("at")?.toLongOrNull() ?: return null,
                from = text("from"),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Brings here, paused at its second, the last song that sounded on another device, if it is
     * newer than what last played here and was not brought already. Nothing happens while this
     * device plays or controls another one. [notice]: on opening Kalena (it said where the song came
     * from until 3.6.13; it no longer says anything).
     */
    @Suppress("UNUSED_PARAMETER")
    private suspend fun resumeLast(notice: Boolean) = resumeLock.withLock {
        if (isOff || _controlling.value != null || localBusy() || moveLock.isLocked) return@withLock
        val note = readLast() ?: return@withLock
        // The note is one for all devices: someone else's is always newer than this device's last
        // one (no clocks compared). Brought already: not again (what was done here since stays).
        if (note.device == identity.deviceId || note.at == notes.getLong(TAKEN_AT, 0L)) return@withLock
        val ids = note.ids.ifEmpty { listOf(note.current) }
        val list = try {
            library.songsByIds(ids).also { fetched -> fetched.forEach { songs[it.id] = it } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withLock
        }
        val index = list.indexOfFirst { sameId(it.id, note.current) }
        if (index < 0) return@withLock
        // Still playing there: its second now; else where it was noted (never guessed further:
        // a device switched off stopped somewhere in the last few seconds noted).
        val live = read()?.firstOrNull { it.deviceId == note.device && it.isPlaying && !it.isStale && it.nowPlayingId?.let { p -> sameId(p, note.current) } == true }
        val duration = list[index].durationMs
        val position = (live?.positionNow() ?: note.positionMs).let { if (duration > 0) it.coerceAtMost(duration - 1_000) else it }.coerceAtLeast(0L)
        if (isOff || localBusy() || _controlling.value != null) return@withLock
        var loaded = false
        withService { c ->
            // Free also when the queue ended or failed (Media3 leaves playWhenReady on then).
            if (c.isPlaying || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)) return@withService
            val context = PlaybackContext(ContextType.QUEUE, null, note.from ?: note.name)
            c.shuffleModeEnabled = false
            c.playWhenReady = false
            c.setMediaItems(list.map { MediaItems.fromSong(it, context) }, index, position)
            c.prepare()
            loaded = true
        }
        if (!loaded) return@withLock
        notes.edit().putLong(TAKEN_AT, note.at).apply()
        resumedFrom = note.device to note.current
        // No «Sigue donde lo dejaste en «…»» any more (Jorge, 5-dic: «el mensaje ese quítalo»):
        // the song is just there, paused at its second.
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
    /** The watch asked something: keep following the other devices for [WATCH_AWAKE_MS] more. */
    fun watchAsked() {
        watchUntil = System.currentTimeMillis() + WATCH_AWAKE_MS
        watchActive.value = true
        if (watchTimer?.isActive == true) return
        watchTimer = scope.launch {
            while (System.currentTimeMillis() < watchUntil) delay(watchUntil - System.currentTimeMillis() + 50)
            watchActive.value = false
        }
    }

    fun markHeadphonesLeft() {
        if (isOff) return
        scope.launch { writeMarker(identity.deviceId, System.currentTimeMillis()) }
    }

    /**
     * Headphones just arrived: if another device paused for them a moment ago, its queue goes on
     * here at the same second, and that device is told to show and control this one.
     */
    private suspend fun handoff() {
        if (isOff) return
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
            library.songsByIds(queueOf(source))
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
        if (isOff) return emptyList()
        read()
        return _devices.value
    }

    private suspend fun read(): List<ConnectDevice>? {
        val userId = session.activeSession()?.userId ?: return null
        val sessions = try {
            api.sessions(userId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        return ingest(sessions, pushed = false)
    }

    /**
     * The user's other devices from Jellyfin's sessions, each position anchored in time. The list
     * shown ([devices]) keeps for [DEVICE_GRACE_MS] a device that a reading left out: the sessions
     * pushed by Jellyfin and the ones read do not always agree for a moment, and the list must not
     * flicker. The list returned has only what this reading saw.
     */
    private fun ingest(sessions: List<SessionInfoDto>, pushed: Boolean): List<ConnectDevice> {
        val now = System.currentTimeMillis()
        val list = sessions
            .filter { it.deviceId != identity.deviceId && it.supportsRemoteControl && ("Audio" in it.playableMediaTypes || it.client == "Kalena") }
            // Inactive devices are listed too (Rubén's choice); of several sessions of one device, the latest.
            .sortedBy { s -> s.lastActivityDate?.let { ageOf(it, now) } ?: Long.MAX_VALUE }
            .map { it.toDevice(now) }
            .distinctBy { it.key }
        val merged = list.map { fresh -> settle(fresh, lastSeen[fresh.key], now, pushed) }
        merged.forEach {
            lastSeen[it.key] = it
            seenAt[it.key] = now
        }
        seenAt.entries.removeAll { (key, at) -> (now - at > DEVICE_GRACE_MS).also { gone -> if (gone) lastSeen.remove(key) } }
        val shown = lastSeen.values.filter { seenAt.containsKey(it.key) }
        _devices.value = shown.sortedWith(order)
        return merged.sortedWith(order)
    }

    /** Sessions pushed by Jellyfin (all of the server's for an administrator: only the user's own count). */
    private fun onPush(data: JsonElement) {
        if (isOff) return
        val userId = session.activeSession()?.userId ?: return
        val sessions = try {
            JellyfinJson.instance.decodeFromJsonElement(ListSerializer(SessionInfoDto.serializer()), data)
        } catch (_: Exception) {
            return
        }.filter { s -> s.userId?.let { sameId(it, userId) } == true }
        lastPushAt = System.currentTimeMillis()
        val list = ingest(sessions, pushed = true)
        if (_controlling.value != null) {
            applyReading(list)
            autoFollow(list)
        } else if (!localBusy() && forWatchOnly()) autoFollow(list)
    }

    private fun sameId(a: String, b: String) = a.replace("-", "").equals(b.replace("-", ""), ignoreCase = true)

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
            checkIn = lastPlaybackCheckIn,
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
     * While Kalena is on screen: the position of the followed device moves on every 250 ms; the
     * sessions are read (every second while following, every 3 s otherwise) only when Jellyfin
     * has not pushed them lately. Nothing is read in the background.
     */
    private suspend fun watch() {
        combine(awake, _off) { visible, off -> visible && !off }.distinctUntilChanged().collectLatest { visible ->
            if (!visible) return@collectLatest
            coroutineScope {
                launch {
                    while (isActive) {
                        _controlling.value?.let { publishPosition(it) }
                        delay(250)
                    }
                }
                while (isActive) {
                    val pushed = System.currentTimeMillis() - lastPushAt < PUSH_FRESH_MS
                    if (_controlling.value != null) {
                        if (!pushed) read()?.let { list -> applyReading(list); autoFollow(list) }
                        nap(FOLLOW_POLL_MS)
                    } else {
                        if (!pushed && !localBusy() && forWatchOnly()) read()?.let { list -> autoFollow(list) }
                        nap(IDLE_POLL_MS)
                    }
                }
            }
        }
    }

    /** Waits [ms], or less if another Kalena pings ([wake]); a ping is read after a moment (its report reaching Jellyfin). */
    private suspend fun nap(ms: Long) {
        if (kotlinx.coroutines.withTimeoutOrNull(ms) { wake.receive() } != null) delay(PING_SETTLE_MS)
    }

    /**
     * This device's music changed (a song, play or pause): the user's other Kalena are told at
     * once (3.4.0), so they show it without waiting for their next reading.
     */
    private fun announce() {
        if (isOff) return
        scope.launch {
            val userId = session.activeSession()?.userId ?: return@launch
            val others = try {
                api.sessions(userId)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }.filter { it.client.equals("Kalena", ignoreCase = true) && it.deviceId != identity.deviceId }
            others.forEach { s ->
                attempt { api.sessionCommand(s.id, GeneralCommandDto("DisplayMessage", mapOf("Header" to PING_HEADER, "Text" to identity.deviceId, "TimeoutMs" to "1000"))) }
            }
        }
    }

    /** A fresh reading of the followed device reaches the player (unless a command is still on its way). */
    private fun applyReading(list: List<ConnectDevice>) {
        val current = _controlling.value ?: return
        val fresh = list.firstOrNull { it.sameDevice(current) }
        val now = System.currentTimeMillis()
        val waiting = pending
        if (waiting != null) {
            when {
                fresh != null && waiting.done(fresh) -> pending = null
                now < waiting.until -> return
                else -> {
                    pending = null
                    waiting.onTimeout?.invoke()
                    if (_controlling.value?.sameDevice(current) != true) return
                }
            }
        }
        if (fresh == null && _devices.value.any { it.sameDevice(current) }) {
            // Left out of this reading only (still listed): wait for the next one.
            return
        }
        if (fresh == null || fresh.isStale || fresh.nowPlayingId == null) {
            // Closed, without connection or without music: back to this device after a few tries.
            if (++missing >= 4) {
                val auto = autoFollowed
                stopControlling()
                // Followed on its own: what sounded last comes here paused, as with nothing followed.
                if (auto) scope.launch { resumeLast(notice = false) }
            }
            return
        }
        missing = 0
        val jump = fresh.nowPlayingId != current.nowPlayingId || fresh.isPaused != current.isPaused
        // Jellyfin's queue is old while a device plays: the one known here stays while it holds the song.
        val playing = fresh.nowPlayingId
        val shown = if (playing != null && current.queueIds.any { sameId(it, playing) } && fresh.queueIds.none { sameId(it, playing) }) fresh.copy(queueIds = current.queueIds) else fresh
        _controlling.value = shown
        retime(shown, jump)
        publish(shown)
        refreshQueue(shown)
    }

    private fun localBusy(): Boolean {
        val local = player.localState.value
        return local.isPlaying || (local.playWhenReady && local.isBuffering)
    }

    /**
     * Following another device on its own: for the watch, with Kalena closed (it shows the tablet's
     * music, Jorge, 11-nov), and on screen (3.6.5, Jorge, 25-nov; 3.5.0 had taken it away, and
     * he confirmed he wants it back). What sounded last elsewhere is also brought here paused
     * ([resumeLast]), for when it no longer sounds.
     */
    private fun forWatchOnly(): Boolean = watchActive.value || foreground.value

    private fun autoFollow(list: List<ConnectDevice>) {
        // A device followed on its own that paused gives way to another one that plays (3.6.5).
        val followed = _controlling.value
        val switching = followed != null && autoFollowed && followed.isPaused
        if ((followed != null && !switching) || localBusy() || moveLock.isLocked || !forWatchOnly()) return
        if (System.currentTimeMillis() < followAgainAt) return
        // «Desconectar» holds while that device keeps playing (not only that song: 3.6.5, on screen
        // it came back with the next song).
        dismissed?.let { (key, _) ->
            val device = list.firstOrNull { it.key == key }
            if (device == null || !device.isPlaying) dismissed = null
        }
        val playing = list.firstOrNull { d ->
            d.isKalena && d.isPlaying && !d.isStale && dismissed?.first != d.key && (followed == null || !d.sameDevice(followed))
        } ?: return
        control(playing)
        autoFollowed = true
    }

    private fun onLocalStarted() {
        dismissed = null
        // The music brought here from another device goes on here: there it stops (Jorge, 24-nov).
        // Only while the song brought is the one starting (not some other music played later), and
        // only if it still plays that song there: then also from its second there, not the old one.
        resumedFrom?.let { (from, song) ->
            resumedFrom = null
            val here = player.localState.value.current?.id ?: return@let
            if (!sameId(here, song)) return@let
            scope.launch {
                val there = read()?.firstOrNull { it.deviceId == from && it.isPlaying && it.nowPlayingId?.let { p -> sameId(p, song) } == true } ?: return@launch
                if (_controlling.value == null && player.localState.value.current?.id?.let { sameId(it, song) } == true) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { player.seekTo(there.positionNow()) }
                }
                attempt { api.sessionPlaystate(there.sessionId, "Pause") }
            }
        }
        val followed = _controlling.value ?: return
        stopControlling()
        if (followed.isPlaying) scope.launch { attempt { api.sessionPlaystate(followed.sessionId, "Pause") } }
    }

    // ------------------------------------------------------------------------- Position clock

    /**
     * Moves the shown position to [device]'s. A new song, a pause or a command jumps; a small
     * difference (a report that arrived a little late) is absorbed by running the clock slightly
     * faster or slower for a moment, so the bar and the lyrics never stutter or go back.
     */
    private fun retime(device: ConnectDevice, jump: Boolean) {
        val now = System.currentTimeMillis()
        val target = device.positionNow(now)
        val shown = if (jump) target else clockPosition(device, now)
        val error = target - shown
        if (jump || !device.isPlaying || abs(error) > SLEW_LIMIT_MS || abs(error) < 120) {
            clockPos = target
            clockAt = now
            clockRate = 1.0
            clockUntil = now
            return
        }
        val duration = maxOf(1_000L, abs(error) * 5 / 2)
        clockPos = shown
        clockAt = now
        clockRate = 1.0 + error.toDouble() / duration
        clockUntil = now + duration
    }

    /** Where the clock is for [device] at [now] (the previous line while it is being corrected). */
    private fun clockPosition(device: ConnectDevice, now: Long): Long {
        if (!device.isPlaying) return device.positionMs
        val max = device.durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        if (now >= clockUntil) return (clockPos + (now - clockAt)).coerceIn(0L, max)
        return (clockPos + ((now - clockAt) * clockRate).toLong()).coerceIn(0L, max)
    }

    private fun shownPosition(now: Long = System.currentTimeMillis()): Long {
        val device = _controlling.value ?: return 0L
        return clockPosition(device, now)
    }

    // ---------------------------------------------------------------------------- Controlling

    /** Controls [device] from here: the player shows what plays there. */
    fun control(device: ConnectDevice) {
        if (isOff) return
        missing = 0
        // (An order still waiting for the device followed before is not this one's.)
        pending = null
        autoFollowed = false
        _controlling.value = device
        retime(device, jump = true)
        publish(device)
        refreshQueue(device)
    }

    /** Back to showing and controlling this device (what plays elsewhere keeps playing). */
    fun stopControlling() = stopControlling { player.clearRemote() }

    private inline fun stopControlling(show: () -> Unit) {
        missing = 0
        autoFollowed = false
        pending = null
        _controlling.value = null
        show()
    }

    /**
     * «Desconectar»: stops following the device without moving the music, and does not follow it
     * again on its own until it plays something else.
     */
    fun disconnect() {
        _controlling.value?.let { dismissed = it.key to it.nowPlayingId }
        stopControlling()
        // Back to this device's player: the last song of any device, if newer than what it had (3.5.0).
        scope.launch { resumeLast(notice = false) }
    }

    private val _moving = MutableStateFlow(0)
    /** How many moves of the music, between devices, are still on their way (3.16.15). */
    val moving: StateFlow<Int> = _moving.asStateFlow()

    /** The music goes to [device] (from here or from the followed device), in Kalena Connect's own scope. */
    fun moveTo(device: ConnectDevice) {
        if (isOff) return
        _moving.value++
        scope.launch {
            val ok = try { moveLock.withLock { transferTo(device) } } finally { _moving.value-- }
            if (!ok) _notices.tryEmit("No se pudo pasar la música a «${device.name}»")
        }
    }

    /** The music of the followed device comes here ([outputId]: through that output), in Kalena Connect's own scope. */
    fun bringHere(outputId: Int?) {
        val from = _controlling.value?.name
        _moving.value++
        scope.launch {
            // (Asked while it was still leaving, and it never left: it is here already.)
            val ok = try { moveLock.withLock { _controlling.value == null || transferHere() } } finally { _moving.value-- }
            if (outputId != null) player.setOutputDevice(outputId)
            if (!ok) _notices.tryEmit("No se pudo traer la música de «${from ?: "el otro dispositivo"}»")
        }
    }

    /**
     * The music moves to [device]: this device's queue from a little before the current song,
     * at the same second; then this device pauses and the player controls [device]. If [device]
     * does not start within a few seconds, the music goes on here.
     * With nothing playing here, it only starts controlling it.
     */
    /** What was sent from here to another device, and where it was from: brought back, it is still from there. */
    private var sent: Pair<List<String>, PlaybackContext>? = null

    private suspend fun transferTo(device: ConnectDevice): Boolean {
        dismissed = null
        // (Already there: nothing to move.)
        _controlling.value?.let { source -> return if (source.sameDevice(device)) true else moveBetween(source, device) }
        val local = player.localState.value
        val current = local.current
        if (current == null || local.queue.isEmpty()) {
            control(device)
            return true
        }
        val wasPlaying = local.isPlaying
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
        sent = local.currentContext?.takeUnless { it.isAutoplay }?.let { ids to it }
        player.pauseLocal()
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
        expect(START_TIMEOUT_MS, { it.nowPlayingId == current.id && !it.isPaused }) {
            // It never started there (closed, asleep, without connection): the music goes on here.
            stopControlling()
            if (wasPlaying) player.togglePlayPause()
            _notices.tryEmit("«${device.name}» no respondió: la música sigue aquí")
        }
        return true
    }

    /** The music of the followed device moves to another one, at the same second; the first one pauses. */
    private suspend fun moveBetween(source: ConnectDevice, target: ConnectDevice): Boolean {
        val playingId = source.nowPlayingId
        if (playingId == null) {
            control(target)
            return true
        }
        val ids = queueOf(source).take(MAX_TRANSFER)
        val at = ids.indexOfFirst { sameId(it, playingId) }.coerceAtLeast(0)
        val position = shownPosition()
        val ok = attempt { api.playOnSession(target.sessionId, "PlayNow", ids.joinToString(","), at, position.msToTicks()) }
        if (!ok) return false
        attempt { api.sessionPlaystate(source.sessionId, "Pause") }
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
        expect(START_TIMEOUT_MS, { it.nowPlayingId == playingId && !it.isPaused }) {
            _notices.tryEmit("«${target.name}» no respondió")
        }
        return true
    }

    /**
     * The music of the followed device moves here, at the same second; that one pauses first
     * (so both never sound at once) and the player keeps showing it until the music is here.
     */
    private suspend fun transferHere(): Boolean {
        val device = _controlling.value ?: return false
        // While it has still to do what it was last asked (3.16.15: the music just sent to it), what it
        // says is from before: nothing, or an old song, and that is what came instead of the music.
        val asked = pending != null
        val fresh = if (asked) device else read()?.firstOrNull { it.sameDevice(device) } ?: device
        val playingId = fresh.nowPlayingId
        if (playingId == null) {
            stopControlling()
            return true
        }
        val ids = if (asked && fresh.queueIds.any { sameId(it, playingId) }) fresh.queueIds else queueOf(fresh)
        val known = ids.mapNotNull { songs[it] }
        val list = if (known.size == ids.size) known else try {
            library.songsByIds(ids).also { fetched -> fetched.forEach { songs[it.id] = it } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        }
        if (list.isEmpty()) return false
        val index = list.indexOfFirst { it.id == playingId }.coerceAtLeast(0)
        attempt { api.sessionPlaystate(fresh.sessionId, "Pause") }
        // Not followed on its own again while its pause reaches Jellyfin (a reading still saying it
        // plays followed it again for a moment: remote, here, remote, here), and the second is the
        // one shown, not a guess of [onLocalStarted] from what was brought earlier.
        followAgainAt = System.currentTimeMillis() + FOLLOW_AGAIN_MS
        resumedFrom = null
        // The second where it stopped there.
        val position = if (_controlling.value?.sameDevice(fresh) == true) shownPosition() else fresh.positionNow()
        stopControlling { player.clearRemoteOnceHere(list[index].id) }
        val origin = sent?.takeIf { (ids, _) -> list.map { it.id } == ids }?.second
        player.play(list, index, origin ?: PlaybackContext(ContextType.QUEUE, null, fresh.name), startPositionMs = position)
        // No «Sonando en …» when it worked (3.6.8, Jorge, 26-nov: «el mensaje blanco que sale quítalo»): the player already says where it sounds. Only failures are told.
        return true
    }

    /** Volume (0–100) of the controlled device. */
    fun setRemoteVolume(volume: Int) {
        val device = _controlling.value ?: return
        _controlling.value = device.copy(volume = volume)
        scope.launch { attempt { api.sessionCommand(device.sessionId, GeneralCommandDto("SetVolume", mapOf("Volume" to volume.coerceIn(0, 100).toString()))) } }
    }

    private val remoteControl = object : PlayerConnection.RemoteControl {
        override fun positionNow(): Long = shownPosition()

        override val mirror: Boolean get() = autoFollowed && foreground.value

        // Play/pause always works the device where it sounds, also shown here on its own (3.6.8,
        // Jorge, 26-nov: «para elegir donde se reproduce solo desde aquí [the devices sheet] y el
        // play/pause solo cumpla su función»; 3.6.5 had it bring the music here).
        override fun playPause() = remotePlayPause()


        private fun remotePlayPause() = command { d ->
            val pause = !d.isPaused
            update(d.copy(isPaused = pause, positionMs = shownPosition(), readAtMs = System.currentTimeMillis()))
            expect(COMMAND_TIMEOUT_MS, { it.isPaused == pause })
            api.sessionPlaystate(d.sessionId, if (pause) "Pause" else "Unpause")
        }

        override fun next() = command { d -> api.sessionPlaystate(d.sessionId, "NextTrack") }
        override fun previous() = command { d -> api.sessionPlaystate(d.sessionId, "PreviousTrack") }

        override fun seekTo(positionMs: Long) = command { d ->
            update(d.copy(positionMs = positionMs, readAtMs = System.currentTimeMillis()))
            val reported = d.reportedPositionMs
            // Done when the device reports again (3.6.10): Jellyfin's own one-second steps change
            // the position too, and taken for the seek they brought the place back for a moment.
            val checkIn = d.checkIn
            expect(COMMAND_TIMEOUT_MS, { (if (checkIn != null) it.checkIn != checkIn else it.reportedPositionMs != reported) || it.nowPlayingId != d.nowPlayingId })
            api.sessionPlaystate(d.sessionId, "Seek", positionMs.msToTicks())
        }

        override fun skipTo(queueIndex: Int) = command { d ->
            val ids = d.queueIds
            if (queueIndex in ids.indices) {
                val id = ids[queueIndex]
                update(d.copy(nowPlayingId = id, nowPlayingTitle = songs[id]?.title, durationMs = songs[id]?.durationMs ?: 0L, positionMs = 0L, isPaused = false, readAtMs = System.currentTimeMillis()))
                expect(START_TIMEOUT_MS, { it.nowPlayingId == id })
                api.playOnSession(d.sessionId, "PlayNow", ids.joinToString(","), queueIndex, 0L)
            }
        }

        override fun play(songs: List<Song>, startIndex: Int, shuffle: Boolean, startPositionMs: Long) = command { d ->
            sent = null
            songs.forEach { this@KalenaConnect.songs[it.id] = it }
            // Shuffled here, sent in that order (Jorge, 11-nov): with «PlayShuffle» the other device
            // shuffled again and started another song, while this one showed its own pick for seconds.
            val list = if (shuffle) songs.shuffled() else songs
            val start = if (shuffle) 0 else startIndex.coerceIn(0, list.size - 1)
            val from = if (list.size <= MAX_TRANSFER) 0 else (start - 10).coerceIn(0, list.size - MAX_TRANSFER)
            val ids = list.subList(from, (from + MAX_TRANSFER).coerceAtMost(list.size)).map { it.id }
            val song = list[start]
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
            // Whatever new it starts counts (not only the song expected), so a different start never
            // leaves this screen showing the wrong song.
            val before = d.nowPlayingId
            expect(START_TIMEOUT_MS, { !it.isPaused && (it.nowPlayingId == song.id || (it.nowPlayingId != null && it.nowPlayingId != before)) })
            api.playOnSession(d.sessionId, "PlayNow", ids.joinToString(","), start - from, startPositionMs.coerceAtLeast(0).msToTicks())
        }

        override fun enqueue(songs: List<Song>, next: Boolean) = command { d ->
            songs.forEach { this@KalenaConnect.songs[it.id] = it }
            api.playOnSession(d.sessionId, if (next) "PlayNext" else "PlayLast", songs.take(MAX_TRANSFER).joinToString(",") { it.id }, 0, 0L)
        }

        override fun setShuffle(enabled: Boolean) = command { d ->
            update(d.copy(shuffle = enabled))
            expect(COMMAND_TIMEOUT_MS, { it.shuffle == enabled })
            api.sessionCommand(d.sessionId, GeneralCommandDto("SetShuffleQueue", mapOf("ShuffleMode" to if (enabled) "Shuffle" else "Sorted")))
        }

        override fun cycleRepeat() = command { d ->
            val mode = when (d.repeatMode) {
                "RepeatNone" -> "RepeatAll"
                "RepeatAll" -> "RepeatOne"
                else -> "RepeatNone"
            }
            update(d.copy(repeatMode = mode))
            expect(COMMAND_TIMEOUT_MS, { it.repeatMode == mode })
            api.sessionCommand(d.sessionId, GeneralCommandDto("SetRepeatMode", mapOf("RepeatMode" to mode)))
        }
    }

    /** Readings that do not show [done] yet are ignored for [timeoutMs]; then [onTimeout]. */
    private fun expect(timeoutMs: Long, done: (ConnectDevice) -> Boolean, onTimeout: (() -> Unit)? = null) {
        pending = Pending(System.currentTimeMillis() + timeoutMs, done, onTimeout)
    }

    /** Shows a change at once (the device confirms it in its next report). */
    private fun update(device: ConnectDevice) {
        _controlling.value = device
        retime(device, jump = true)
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
        player.showRemote(remoteControl, uiState(device, known), shownPosition())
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
                if (now.sameDevice(device)) player.showRemote(remoteControl, uiState(now, now.nowPlayingId?.let { songs[it] }), shownPosition())
            }
        }
    }

    private fun publishPosition(device: ConnectDevice) {
        player.showRemote(remoteControl, uiState(device, device.nowPlayingId?.let { songs[it] }), shownPosition())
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
        // Connect off in the car: the others' orders and pings are not obeyed.
        if (isOff) return@withLock
        val data = message.data ?: return@withLock
        val json = JellyfinJson.instance
        try {
            when (message.messageType) {
                "Play" -> play(json.decodeFromJsonElement(PlayRequestDto.serializer(), data))
                "Playstate" -> playstate(json.decodeFromJsonElement(PlaystateRequestDto.serializer(), data))
                "GeneralCommand" -> {
                    val command = json.decodeFromJsonElement(GeneralCommandDto.serializer(), data)
                    if (command.name == "DisplayMessage" && command.arguments["Header"] == HANDOFF_HEADER) followedTo(command.arguments["Text"])
                    // Another Kalena started, paused or changed its music (3.4.0): read the devices now.
                    else if (command.name == "DisplayMessage" && command.arguments["Header"] == PING_HEADER) {
                        wake.trySend(Unit)
                        // Kalena open and quiet here: what now sounded last elsewhere is shown, paused (3.5.0).
                        if (foreground.value) scope.launch { resumeLast(notice = false) }
                    }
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
        // «Cola de reproducción», as the device that sent it shows it (Jorge's captures of 24-nov:
        // the phone said «Cola de reproducción» and the tablet «Kalena Connect» for the same music).
        val context = PlaybackContext(ContextType.QUEUE, null, null)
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
                    // The song asked for by its id (one Jellyfin no longer has would shift the index).
                    val wanted = request.itemIds.getOrNull(request.startIndex ?: 0)
                    val start = list.indexOfFirst { wanted != null && sameId(it.id, wanted) }.takeIf { it >= 0 }
                        ?: (request.startIndex ?: 0).coerceIn(0, list.size - 1)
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
            "Stop", "Pause" -> {
                if (c.isPlaying || c.playWhenReady) pausedByOrderAt = System.currentTimeMillis()
                c.pause()
            }
            "Unpause" -> {
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                c.play()
            }
            "PlayPause" -> if (c.isPlaying) { pausedByOrderAt = System.currentTimeMillis(); c.pause() } else {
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

    private var serviceController: MediaController? = null
    private var releaseJob: Job? = null

    /**
     * Runs [block] on this device's player through a controller of its own (the app's screen may
     * be closed while another device sends orders). It is kept for a minute after the last order,
     * so orders that follow each other are carried out at once.
     */
    /** Kalena closed (3.11.1): this controller lets go of the service at once, so it can end. */
    fun releaseServiceController() {
        releaseJob?.cancel()
        serviceController?.release()
        serviceController = null
    }

    private suspend fun withService(block: (MediaController) -> Unit) {
        releaseJob?.cancel()
        val c = serviceController?.takeIf { it.isConnected } ?: run {
            serviceController?.release()
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            MediaController.Builder(context, token).buildAsync().await().also { serviceController = it }
        }
        try {
            block(c)
        } finally {
            releaseJob = scope.launch {
                delay(CONTROLLER_KEEP_MS)
                serviceController?.release()
                serviceController = null
            }
        }
    }

    private companion object {
        /** How long a request of the watch keeps the other devices watched in the background. */
        const val WATCH_AWAKE_MS = 3 * 60_000L

        /** Songs sent to another device when the music moves there. */
        const val MAX_TRANSFER = 100
        /** How often the followed device is read when Jellyfin is not pushing the sessions. */
        const val FOLLOW_POLL_MS = 1_000L
        /** How often the other devices are looked at while nothing plays here. */
        const val IDLE_POLL_MS = 3_000L
        /** Pushes newer than this make reading unnecessary. */
        const val PUSH_FRESH_MS = 4_000L
        /** Playing devices first, then by name (the same order on every reading). */
        val order = compareByDescending<ConnectDevice> { it.isPlaying && !it.isStale }
            .thenBy { it.name.lowercase() }
            .thenBy { it.deviceId ?: it.sessionId }
        /** A device left out of the readings stays listed this long (the list does not flicker). */
        const val DEVICE_GRACE_MS = 12_000L
        /** Time a device gets to carry out a command before readings may change what is shown. */
        const val COMMAND_TIMEOUT_MS = 4_000L
        /** Time a device gets to start a song (fetch it, prepare it, buffer). */
        const val START_TIMEOUT_MS = 10_000L
        /** Larger differences jump instead of being absorbed smoothly. */
        const val SLEW_LIMIT_MS = 3_000L
        /** The controller that carries out other devices' orders is kept this long. */
        const val CONTROLLER_KEEP_MS = 60_000L

        /** Where a device notes that its headphones just left (user's display preferences). */
        const val HANDOFF_ID = "kalena-handoff"
        /** Where each device notes its queue (one note per device: this prefix and its id). */
        const val QUEUE_ID_PREFIX = "kalena-queue-"
        /** The queue is noted once it has stayed the same this long (a song changing, a few songs added). */
        const val QUEUE_NOTE_DELAY_MS = 1_500L
        const val CLIENT = "kalena"
        const val HANDOFF_HEADER = "kalena-handoff"
        /** Another Kalena's music changed (3.4.0): read the devices now. */
        const val PING_HEADER = "kalena-ping"
        /** How long after a change its report is in Jellyfin (the ping and its reading wait so much). */
        const val PING_SETTLE_MS = 600L
        /** How long after the headphones left another device its music may still follow them. */
        const val HANDOFF_WINDOW_MS = 20_000L

        /** Where the last song that sounded, on any of the user's devices, is noted (3.5.0). */
        const val LAST_ID = "kalena-last"
        /** Local note: the last note brought here (its time). */
        const val TAKEN_AT = "taken_at"
        /** While a song plays here, its second is noted this often (a device switched off loses at most this). */
        const val LAST_NOTE_EVERY_MS = 10_000L
        /** A play, a pause or a new song is noted this long after (the player settles first). */
        const val LAST_NOTE_SETTLE_MS = 700L
        /** After bringing the music here, not following the other device on its own for this long. */
        const val FOLLOW_AGAIN_MS = 6_000L
        /** A pause this soon after a «Pause» order is that order's. */
        const val BY_ORDER_MS = 5_000L
        /** Looking for the note of the device the music went on in: tries, and the wait between them. */
        const val BRING_TRIES = 4
        const val BRING_EVERY_MS = 1_500L
        /** 3.4.0's notification channels, removed (3.5.0). */
        val OLD_CHANNELS = listOf("kalena_connect", "kalena_connect_idle")

        val HEADPHONES = setOf(
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET,
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET,
            26, // TYPE_BLE_HEADSET (Android 12+)
        )
    }
}

/**
 * How old a playing device's position is when read and its report was not seen arrive
 * ([KalenaConnect]'s settle): the part of the second gone since Jellyfin's last one-second step,
 * from the time since the device's last report (by two clocks: the server's and this one).
 */
internal fun staleness(checkInAgeMs: Long?): Long =
    if (checkInAgeMs == null || checkInAgeMs < 0) 0L else checkInAgeMs % 1_000L

/**
 * Where a reading puts the device: its position and when it was true. Jellyfin moves a playing
 * device's position on by itself, a whole second every second from its last report
 * (SessionInfo.StartAutomaticProgress), without changing the check-in time; before 3.6.10 the
 * time since the check-in was added on top of a position already moved on, and the device
 * followed ran about a second ahead (Jorge, 30-nov, measured on his videos: 1.2 s on the phone
 * and on the tablet). So the position is anchored to the device's own reports only: Jellyfin
 * pushes each one at once (a forced send), and its moment is then now, with no clocks
 * involved; the steps Jellyfin adds in between are left out (the anchor runs on by itself). A
 * report not seen arrive (the first reading, or one read and not pushed) is behind by the part
 * of the second gone since Jellyfin's last step ([staleness]).
 */
internal fun settle(fresh: ConnectDevice, previous: ConnectDevice?, now: Long, pushed: Boolean): ConnectDevice {
    if (previous != null && previous.nowPlayingId == fresh.nowPlayingId && previous.isPaused == fresh.isPaused &&
        (previous.reportedPositionMs == fresh.reportedPositionMs || (fresh.isPlaying && fresh.checkIn != null && fresh.checkIn == previous.checkIn))
    ) {
        return fresh.copy(positionMs = previous.positionMs, readAtMs = previous.readAtMs)
    }
    val arrived = pushed && previous != null && fresh.checkIn != null && fresh.checkIn != previous.checkIn
    return fresh.copy(readAtMs = now - if (arrived) 0L else staleness(fresh.checkInAgeMs))
}
