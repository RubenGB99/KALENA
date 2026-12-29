package com.rubengb.kalena.player

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.domain.model.StreamDelivery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

data class QueueEntry(
    /** Index in the underlying playlist (used for remove/move/skip). */
    val index: Int,
    val song: Song,
    val context: PlaybackContext?,
)

data class PlayerUiState(
    val connected: Boolean = false,
    val current: Song? = null,
    val currentIndex: Int = C.INDEX_UNSET,
    val currentContext: PlaybackContext? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val playWhenReady: Boolean = false,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Queue in *playback order* (respects shuffle). */
    val queue: List<QueueEntry> = emptyList(),
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val delivery: StreamDelivery? = null,
    /** A radio station playing: what it says is on now («Artista - Canción»), when it says it. */
    val liveTitle: String? = null,
    /**
     * The sound actually playing (the chosen audio track's type, e.g. «audio/eac3-joc»): a file can
     * bring several (Jorge's Housewife: 360 Reality Audio and Dolby Atmos) and the tag says the one
     * heard (3.6.51).
     */
    val playingAudioMime: String? = null,
) {
    val hasMedia: Boolean get() = current != null

    /** Where the song playing is in [queue] (the order it plays; [currentIndex] is its place in the list). */
    val playPlace: Int get() = queue.indexOfFirst { it.index == currentIndex }.let { if (it >= 0) it else currentIndex }
    val upcoming: List<QueueEntry>
        get() {
            val pos = queue.indexOfFirst { it.index == currentIndex }
            return if (pos < 0) queue else queue.drop(pos + 1)
        }
}

/**
 * UI-side access to playback through a Media3 [MediaController] bound to [PlaybackService].
 * Exposes an immutable [PlayerUiState]; the UI never touches ExoPlayer directly, so the app,
 * the notification, Bluetooth and Android Auto always control the very same player.
 */
class PlayerConnection(
    private val context: Context,
    private val scope: CoroutineScope,
    private val library: LibraryRepository,
    private val settings: SettingsRepository,
) {
    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionJob: Job? = null

    private val _state = MutableStateFlow(PlayerUiState())
    /** What this device is called for the others. */
    var ownName: () -> String? = { null }
    /** (Before whose it is has been read, it is called «S26 Ultra» only.) */
    private fun isMe(title: String?): Boolean { val me = ownName()?.takeIf { it.isNotBlank() } ?: return false; return title != null && (title == me || title.startsWith("$me de ")) }

    /**
     * Kalena Connect: while another device is being controlled, the player shows what plays
     * there and its buttons act on it.
     */
    interface RemoteControl {
        /** The other device's position right now (read on every frame by the lyrics). */
        fun positionNow(): Long
        fun playPause()
        fun next()
        fun previous()
        fun seekTo(positionMs: Long)
        fun skipTo(queueIndex: Int)
        /** Songs chosen while the music plays on the other device go there (as in Spotify Connect). */
        fun play(songs: List<Song>, startIndex: Int, shuffle: Boolean, startPositionMs: Long)
        fun enqueue(songs: List<Song>, next: Boolean)
        fun setShuffle(enabled: Boolean)
        fun cycleRepeat()
        /**
         * Only shown here while it sounds elsewhere (3.6.5, Kalena on screen on two devices): music
         * chosen here plays here, not there.
         */
        val mirror: Boolean get() = false
        /** Play/pause where it sounds (the watch's button; [playPause] does the same since 3.6.8). */
        fun playPauseThere() = playPause()
    }

    private var remote: RemoteControl? = null
    private val remoteState = MutableStateFlow<PlayerUiState?>(null)
    private val remotePosition = MutableStateFlow(0L)

    /** What the UI shows: this device, or the device being controlled through Kalena Connect. */
    val state: StateFlow<PlayerUiState> = combine(_state, remoteState) { local, other -> other ?: local }
        .stateIn(scope, SharingStarted.Eagerly, PlayerUiState())

    /** What plays on this device, whatever is being controlled. */
    val localState: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _position = MutableStateFlow(0L)
    /** Playback position, refreshed 4× per second while playing. */
    val position: StateFlow<Long> = combine(_position, remoteState, remotePosition) { local, other, otherPosition -> if (other != null) otherPosition else local }
        .stateIn(scope, SharingStarted.Eagerly, 0L)

    /** Shows [state] of another device and sends it the player's commands (Kalena Connect). */
    fun showRemote(control: RemoteControl, state: PlayerUiState, positionMs: Long) {
        remote = control
        remoteState.value = state
        remotePosition.value = positionMs
    }

    /** Back to this device's own playback. */
    fun clearRemote() {
        remote = null
        remoteState.value = null
    }

    /**
     * The other device's music is coming here (3.16.15): it is controlled no more, but it stays shown
     * until [songId] is on this device (or 3 s), instead of the player with nothing, or with what it had.
     */
    fun clearRemoteOnceHere(songId: String) {
        remote = null
        scope.launch {
            kotlinx.coroutines.withTimeoutOrNull(3_000) { _state.first { it.current?.id == songId } }
            if (remote == null) remoteState.value = null
        }
    }

    private fun remoteOrNull(): RemoteControl? = remote?.takeIf { remoteState.value != null }

    private val songCache = HashMap<String, Pair<String, Song>>()

    private val listener = object : Player.Listener {
        // 3.8.15: a seek from anywhere (notification, watch, the lock screen): the lyrics follow it at
        // once, also a little back. Not the player's own small corrections (SEEK_ADJUSTMENT, INTERNAL);
        // a new song is followed anyway (a way back of more than 1,5 s).
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) voiceClock.jump()
        }

        // Started by someone while the microphone listened: what happens then is theirs, not to be undone.
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (playWhenReady) hushedOn = null }

        override fun onEvents(player: Player, events: Player.Events) {
            val queueChanged = events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
            )
            publish(player, rebuildQueue = queueChanged)
            if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_REPEAT_MODE_CHANGED)) {
                maybeAutoplay(player)
            }
        }
    }

    // ------------------------------------------------------------------------- Autoplay

    /** Item the last autoplay request was made for (one request per song reaching the end). */
    private var autoplaySeed: String? = null
    /**
     * What goes on after the songs just heard (the latest last), but for those not wanted again
     * ([com.rubengb.kalena.data.repository.KeepGoing], 3.19.20); set by the container.
     */
    var keepGoing: (suspend (last: List<String>, not: Set<String>, count: Int) -> List<Song>)? = null
    /** Songs autoplay already brought, so it does not keep offering the same ones. */
    private val autoplayed = ArrayDeque<String>()

    /**
     * «Reproducción automática»: when the song playing is the last one of the queue (and repeat
     * is off), similar songs from the user's library — Jellyfin's Instant Mix seeded with that
     * song — are added after it, so the music does not stop. Fetched as soon as the last song
     * starts, so they are there before it ends.
     */
    private fun maybeAutoplay(player: Player) {
        if (!settings.current.continueWithInstantMix) return
        if (player.repeatMode != Player.REPEAT_MODE_OFF || player.hasNextMediaItem()) return
        val item = player.currentMediaItem ?: return
        // Instant Mix is Jellyfin's: after a radio station there is nothing to continue with.
        if (com.rubengb.kalena.data.radio.Radio.isRadio(item.mediaId)) return
        val seedKey = "${player.currentMediaItemIndex}:${item.mediaId}"
        if (seedKey == autoplaySeed) return
        autoplaySeed = seedKey
        val seedId = item.mediaId
        val last = heardBefore(player, 4) + seedId
        val notAgain = (0 until player.mediaItemCount).mapTo(HashSet()) { player.getMediaItemAt(it).mediaId } + autoplayed
        scope.launch {
            // Without connection it is asked for again while this song lasts (3.12.5: it was not, and the
            // music ended there though the connection had come back).
            var candidates: List<Song>? = null
            for (wait in sequenceOf(0L, 10_000L, 30_000L) + generateSequence { 60_000L }) {
                kotlinx.coroutines.delay(wait)
                val now = controller ?: break
                if (now.currentMediaItem?.mediaId != seedId || (wait > 0L && now.playbackState == Player.STATE_ENDED)) break
                candidates = try {
                    chosen(last, notAgain).ifEmpty { library.instantMix(seedId) }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    null
                }
                if (candidates != null) break
            }
            if (candidates == null) { if (autoplaySeed == seedKey) autoplaySeed = null; return@launch }
            val c = controller ?: return@launch
            // Still the end of the queue, on the same song?
            if (c.currentMediaItem?.mediaId != seedId || c.hasNextMediaItem() || c.repeatMode != Player.REPEAT_MODE_OFF) return@launch
            val inQueue = (0 until c.mediaItemCount).mapTo(HashSet()) { c.getMediaItemAt(it).mediaId }
            val fresh = candidates.filter { it.id !in inQueue && it.id !in autoplayed }.distinctBy { it.id }
            // A small library may have nothing new left: then allow songs heard a while ago.
            val picked = (fresh.ifEmpty { candidates.filter { it.id !in inQueue }.distinctBy { it.id } }).take(AUTOPLAY_BATCH)
            if (picked.isEmpty()) return@launch
            picked.forEach { autoplayed.addLast(it.id) }
            while (autoplayed.size > AUTOPLAY_MEMORY) autoplayed.removeFirst()
            c.addMediaItems(picked.map { MediaItems.fromSong(it, PlaybackContext.Autoplay) })
        }
    }

    /** What [keepGoing] chooses; nothing if it fails or takes long: then Jellyfin's mix, as always. */
    private suspend fun chosen(last: List<String>, not: Set<String>): List<Song> = try {
        kotlinx.coroutines.withTimeoutOrNull(8_000) { keepGoing?.invoke(last, not, AUTOPLAY_BATCH) }.orEmpty()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    /** The [count] songs before the one playing, in the order they played (radios out). */
    private fun heardBefore(player: Player, count: Int): List<String> {
        val timeline = player.currentTimeline
        val out = ArrayDeque<String>()
        var i = player.currentMediaItemIndex
        while (!timeline.isEmpty && out.size < count) {
            i = timeline.getPreviousWindowIndex(i, Player.REPEAT_MODE_OFF, player.shuffleModeEnabled)
            if (i == androidx.media3.common.C.INDEX_UNSET) break
            player.getMediaItemAt(i).mediaId.takeIf { !com.rubengb.kalena.data.radio.Radio.isRadio(it) }?.let(out::addFirst)
        }
        return out
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        future = f
        scope.launch {
            val c = try {
                f.await()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                future = null
                return@launch
            }
            controller = c
            c.addListener(listener)
            publish(c, rebuildQueue = true)
            startPositionUpdates()
        }
    }

    /**
     * Connects to the player and waits for it (at most a few seconds): for the watch, which may
     * ask for music while Kalena is not open on the phone. False when it could not connect.
     */
    suspend fun ensureConnected(timeoutMs: Long = 6_000): Boolean {
        if (controller != null) return true
        connect()
        return kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { _state.first { it.connected } } != null
    }

    fun release() {
        positionJob?.cancel()
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        _state.value = _state.value.copy(connected = false)
    }

    /** Live position for smooth UI (lyrics); MediaController extrapolates it locally. */
    fun currentPositionNow(): Long =
        remoteOrNull()?.positionNow() ?: localPositionNow()

    /**
     * This device's own position, whatever is being controlled. The player answers only on the
     * main thread (asked from another one it throws, and Kalena closed: 2.33.1, the watch's
     * clock); from elsewhere, the last position read on it.
     */
    fun localPositionNow(): Long =
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) controller?.currentPosition ?: _position.value
        else _position.value

    private val voiceClock = VoiceClock()

    /**
     * The place for lyrics drawn at [frameMs] (withFrameMillis's frame time), on the main thread:
     * [currentPositionNow] without its jumps every 3 s ([VoiceClock], 3.1.3).
     */
    fun voicePosition(frameMs: Long): Long {
        val speed = if (isRemote) 1f else controller?.playbackParameters?.speed ?: 1f
        return voiceClock.at(frameMs, currentPositionNow(), _state.value.isPlaying, speed)
    }

    /** The position read on the main thread, from anywhere (exact, for the watch). */
    suspend fun positionOnMain(): Long =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) { currentPositionNow() }

    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                controller?.let { _position.value = it.currentPosition.coerceAtLeast(0) }
                delay(if (_state.value.isPlaying) 250 else 1_000)
            }
        }
    }

    private fun songOf(item: MediaItem): Song? {
        val raw = item.mediaMetadata.extras?.getString(MediaItems.EXTRA_SONG) ?: return null
        songCache[item.mediaId]?.let { (cachedRaw, song) -> if (cachedRaw == raw) return song }
        val song = MediaItems.song(item) ?: return null
        songCache[item.mediaId] = raw to song
        return song
    }

    private fun publish(player: Player, rebuildQueue: Boolean) {
        com.rubengb.kalena.ui.components.IntroTrace.note(if (rebuildQueue) "cola" else "reproductor")
        val item = player.currentMediaItem
        val queue = if (rebuildQueue) buildQueue(player) else _state.value.queue
        _state.value = PlayerUiState(
            connected = true,
            current = item?.let { songOf(it) },
            currentIndex = player.currentMediaItemIndex,
            // (Never «Reproduciendo desde» this very device: the music had gone to another and come back.)
            currentContext = MediaItems.context(item)?.let { c -> if (isMe(c.title)) c.copy(title = null) else c },
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            playWhenReady = player.playWhenReady,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: (item?.let { songOf(it)?.durationMs } ?: 0L),
            shuffle = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            queue = queue,
            hasNext = player.hasNextMediaItem(),
            // A radio station has no start to go back to: «anterior» only when there is a station before.
            hasPrevious = player.hasPreviousMediaItem() || (player.currentPosition > 3_000 && !com.rubengb.kalena.data.radio.Radio.isRadio(item?.mediaId)),
            delivery = MediaItems.delivery(item),
            liveTitle = com.rubengb.kalena.data.radio.RadioLive.liveTitle(item),
            playingAudioMime = playingAudioMime(player),
        )
        _position.value = player.currentPosition.coerceAtLeast(0)
    }

    /** The chosen audio track's type, when the player has chosen one. */
    private fun playingAudioMime(player: Player): String? =
        if (!player.isCommandAvailable(Player.COMMAND_GET_TRACKS)) null
        else player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }?.let { g ->
            (0 until g.length).firstOrNull { g.isTrackSelected(it) }?.let { g.getTrackFormat(it).sampleMimeType }
        }

    private fun buildQueue(player: Player): List<QueueEntry> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val shuffle = player.shuffleModeEnabled
        val result = ArrayList<QueueEntry>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(shuffle)
        var guard = 0
        while (index != C.INDEX_UNSET && guard < timeline.windowCount) {
            val item = player.getMediaItemAt(index)
            songOf(item)?.let { result += QueueEntry(index, it, MediaItems.context(item)) }
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffle)
            guard++
        }
        return result
    }

    // ------------------------------------------------------------------------------ Commands

    private inline fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c == null) {
            connect()
            return
        }
        block(c)
    }

    /**
     * Plays [songs] starting at [startIndex]. With [shuffle], a random song starts and shuffle
     * mode is enabled (the service puts the starting song first in the shuffle order). With
     * [keepShuffle] (tapping one song of a list, 3.3.5) shuffle stays as it was: if it was on, the
     * tapped song plays and the rest stay shuffled. «Reproducir» buttons don't pass it, so an album
     * still plays in order.
     */
    /** Told when something starts playing from a context (a playlist, an album…). */
    var onPlayContext: ((PlaybackContext) -> Unit)? = null

    fun play(songs: List<Song>, startIndex: Int = 0, context: PlaybackContext, shuffle: Boolean = false, startPositionMs: Long = 0L, keepShuffle: Boolean = false) {
        if (songs.isEmpty()) return
        onPlayContext?.invoke(context)
        remoteOrNull()?.takeIf { !it.mirror }?.let { r ->
            // On another device (Kalena Connect) with shuffle on: the tapped song, then the rest
            // shuffled, sent in that order (Connect sends its queue already ordered).
            if (keepShuffle && !shuffle && remoteState.value?.shuffle == true) {
                val at = startIndex.coerceIn(0, songs.size - 1)
                r.play(listOf(songs[at]) + songs.filterIndexed { i, _ -> i != at }.shuffled(), 0, false, startPositionMs)
            } else r.play(songs, startIndex, shuffle, startPositionMs)
            return
        }
        withController { c ->
            val items = songs.map { MediaItems.fromSong(it, context) }
            val start = if (shuffle) songs.indices.random() else startIndex.coerceIn(0, songs.size - 1)
            // Jorge, 23-nov: with shuffle already on, tapping a song plays that one and the rest
            // stay shuffled (it used to switch shuffle off without a word).
            val shuffleAfter = shuffle || (keepShuffle && c.shuffleModeEnabled)
            // Shuffle is switched on *after* setting the queue so the service places the first
            // song at the start of the shuffle order.
            c.shuffleModeEnabled = false
            c.setMediaItems(items, start, startPositionMs.coerceAtLeast(0))
            if (shuffleAfter) c.shuffleModeEnabled = true
            c.prepare()
            c.play()
        }
    }

    /**
     * Radio (Jorge's list of 26-oct): the stations added, in their order, starting at [startIndex];
     * previous and next change station. Always on this device: a station is not something
     * another device (Kalena Connect) knows about.
     */
    fun playRadio(stations: List<com.rubengb.kalena.data.radio.RadioStation>, startIndex: Int) {
        if (stations.isEmpty()) return
        clearRemote()
        withController { c ->
            c.shuffleModeEnabled = false
            c.setMediaItems(stations.map { MediaItems.fromSong(com.rubengb.kalena.data.radio.Radio.song(it), RADIO_CONTEXT) }, startIndex.coerceIn(0, stations.size - 1), 0L)
            c.prepare()
            c.play()
        }
    }

    fun playNext(songs: List<Song>, context: PlaybackContext = PlaybackContext(ContextType.QUEUE)) =
        enqueue(songs, context, next = true)

    fun addToQueue(songs: List<Song>, context: PlaybackContext = PlaybackContext(ContextType.QUEUE)) =
        enqueue(songs, context, next = false)

    private fun enqueue(songs: List<Song>, context: PlaybackContext, next: Boolean) {
        if (songs.isEmpty()) return
        remoteOrNull()?.let { it.enqueue(songs, next); return }
        withController { c ->
            if (c.mediaItemCount == 0) {
                play(songs, 0, context)
                return@withController
            }
            // Handled by the service so that "play next" also works with shuffle enabled.
            val json = JellyfinJson.instance
            val args = Bundle().apply {
                putString(PlaybackService.ARG_SONGS, json.encodeToString(ListSerializer(Song.serializer()), songs))
                putString(PlaybackService.ARG_CONTEXT, json.encodeToString(PlaybackContext.serializer(), context))
                putBoolean(PlaybackService.ARG_NEXT, next)
            }
            c.sendCustomCommand(SessionCommand(PlaybackService.ACTION_ENQUEUE, Bundle.EMPTY), args)
        }
    }

    /** Pauses this device's own playback (the music went to another device). */
    fun pauseLocal() = withController { it.pause() }

    /** The sound outputs there were when [hushWhileListening] stopped the music; null: it did not. */
    private var hushedOn: Set<Int>? = null

    private fun outputs(): Set<Int> = runCatching {
        context.getSystemService(android.media.AudioManager::class.java).getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).mapTo(HashSet()) { it.id }
    }.getOrDefault(emptySet())

    /** The microphone is going to listen: this device's own music stops, not to hear itself (3.13.5). */
    fun hushWhileListening() = withController {
        if (it.playWhenReady && it.playbackState != Player.STATE_IDLE && it.playbackState != Player.STATE_ENDED) { it.pause(); hushedOn = outputs() }
    }

    /**
     * … and goes on as it was, if it was [hushWhileListening] that stopped it. Not if the headphones
     * were taken off meanwhile (it would sound out loud) or someone touched the player.
     */
    fun endHush() = withController {
        val before = hushedOn ?: return@withController
        hushedOn = null
        if (!it.playWhenReady && outputs().containsAll(before)) it.play()
    }

    /** Play/pause of the device the music sounds on (the watch). */
    fun togglePlayPauseThere() {
        remoteOrNull()?.let { it.playPauseThere(); return }
        togglePlayPause()
    }

    fun togglePlayPause() {
        remoteOrNull()?.let { it.playPause(); return }
        togglePlayPauseLocal()
    }

    /** Stops this device's sound, also while it is still connecting (Radio's page: it plays here, whatever Connect controls). */
    fun pauseHere() = withController { it.pause() }

    private fun togglePlayPauseLocal() = withController { c ->
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekToDefaultPosition()
            c.play()
        }
    }

    /** Plays through a connected output device (AudioDeviceInfo id), or automatic routing with null. */
    fun setOutputDevice(deviceId: Int?) = withController { c ->
        val args = Bundle().apply { putInt(PlaybackService.EXTRA_DEVICE_ID, deviceId ?: -1) }
        c.sendCustomCommand(SessionCommand(PlaybackService.ACTION_SET_OUTPUT, Bundle.EMPTY), args)
    }

    fun next() {
        remoteOrNull()?.let { it.next(); return }
        withController { it.seekToNext() }
    }

    fun previous() {
        remoteOrNull()?.let { it.previous(); return }
        withController { it.seekToPrevious() }
    }

    /**
     * The song before, always (swiping the cover back: never «the start of this one», which
     * [previous] does a few seconds into a song).
     */
    fun previousSong() {
        remoteOrNull()?.let { it.previous(); return }
        withController { it.seekToPreviousMediaItem() }
    }
    /**
     * Seeks within the current song. Uses "seek to item + position" because it is accepted in
     * every state: while paused after the queue was restored (player not prepared yet) the
     * current item does not count as seekable and a plain seek was silently ignored.
     */
    fun seekTo(positionMs: Long) {
        voiceClock.jump()
        remoteOrNull()?.let {
            it.seekTo(positionMs)
            remotePosition.value = positionMs.coerceAtLeast(0)
            return
        }
        seekToLocal(positionMs)
    }

    private fun seekToLocal(positionMs: Long) = withController { c ->
        val target = positionMs.coerceAtLeast(0)
        val index = c.currentMediaItemIndex
        if (index != C.INDEX_UNSET && index < c.mediaItemCount && c.isCommandAvailable(Player.COMMAND_SEEK_TO_MEDIA_ITEM)) {
            c.seekTo(index, target)
        } else {
            c.seekTo(target)
        }
        // The bar shows the new position at once, also while paused (no 1 s wait).
        _position.value = c.currentPosition.coerceAtLeast(0)
    }

    fun skipTo(queueIndex: Int) {
        remoteOrNull()?.let { it.skipTo(queueIndex); return }
        skipToLocal(queueIndex)
    }

    private fun skipToLocal(queueIndex: Int) = withController { c ->
        if (queueIndex in 0 until c.mediaItemCount) {
            c.seekTo(queueIndex, 0L)
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    fun setShuffle(enabled: Boolean) {
        remoteOrNull()?.let { it.setShuffle(enabled); return }
        withController { it.shuffleModeEnabled = enabled }
    }

    fun cycleRepeat() {
        remoteOrNull()?.let { it.cycleRepeat(); return }
        cycleRepeatLocal()
    }

    private fun cycleRepeatLocal() = withController { c ->
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Whether the player is showing another device (Kalena Connect): its queue cannot be edited from here. */
    val isRemote: Boolean get() = remoteOrNull() != null

    /** Playback speed on this device (1 = normal), for marking lyric times slowly; not on a remote one. */
    fun setSpeed(speed: Float) = if (isRemote) Unit else withController { c -> c.setPlaybackSpeed(speed) }

    fun removeAt(index: Int) = if (isRemote) Unit else withController { c ->
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
    }

    /**
     * Moves the song at [from] (its index in the list) to where the song at [to] is, in the order
     * the queue plays: shuffled too, then only the shuffled order changes (Rubén's note of 19-oct).
     */
    fun move(from: Int, to: Int) = if (isRemote) Unit else withController { c ->
        if (from !in 0 until c.mediaItemCount || to !in 0 until c.mediaItemCount || from == to) return@withController
        if (!c.shuffleModeEnabled) {
            c.moveMediaItem(from, to)
            return@withController
        }
        val args = Bundle().apply {
            putInt(PlaybackService.ARG_FROM, from)
            putInt(PlaybackService.ARG_TO, to)
        }
        c.sendCustomCommand(SessionCommand(PlaybackService.ACTION_MOVE, Bundle.EMPTY), args)
    }

    /**
     * Galaxy's carousel (point 10): Kalena's own volume while a cover is dragged (1 = as always).
     * Only on this phone: with another device playing (Kalena Connect) nothing changes.
     */
    fun dipVolume(level: Float) = if (isRemote) Unit else withController { c ->
        val args = Bundle().apply { putFloat(PlaybackService.ARG_LEVEL, level) }
        c.sendCustomCommand(SessionCommand(PlaybackService.ACTION_DIP, Bundle.EMPTY), args)
    }

    /** The song playing and the next one read again from Jellyfin, at once (a cover changed from Kalena). */
    fun refreshNowPlaying() = if (isRemote) Unit else withController { c ->
        c.sendCustomCommand(SessionCommand(PlaybackService.ACTION_REFRESH, Bundle.EMPTY), Bundle.EMPTY)
    }

    /** Removes everything that already played (the queue's «Historial»). */
    fun clearPlayed() = if (isRemote) Unit else withController { c ->
        val current = c.currentMediaItemIndex
        if (current == C.INDEX_UNSET) return@withController
        val played = _state.value.queue.takeWhile { it.index != current }.map { it.index }.sortedDescending()
        played.forEach { if (it < c.mediaItemCount) c.removeMediaItem(it) }
    }

    /** Clears everything except the song that is playing. */
    fun clearUpcoming() = if (isRemote) Unit else withController { c ->
        val current = c.currentMediaItemIndex
        if (current == C.INDEX_UNSET) {
            c.clearMediaItems()
            return@withController
        }
        if (current + 1 < c.mediaItemCount) c.removeMediaItems(current + 1, c.mediaItemCount)
        if (current > 0) c.removeMediaItems(0, current)
    }

    fun toggleCurrentFavorite() = withController { c ->
        c.sendCustomCommand(SessionCommand(PlaybackService.ACTION_TOGGLE_FAVORITE, Bundle.EMPTY), Bundle.EMPTY)
    }
}

/** Songs added each time the queue runs out. */
private const val AUTOPLAY_BATCH = 25

/** How many autoplayed songs are remembered so they are not offered again soon. */
private const val AUTOPLAY_MEMORY = 300

/** Where the radio stations of the queue come from (the player says «Radio»). */
private val RADIO_CONTEXT = PlaybackContext(com.rubengb.kalena.domain.model.ContextType.QUEUE, null, "Radio")
