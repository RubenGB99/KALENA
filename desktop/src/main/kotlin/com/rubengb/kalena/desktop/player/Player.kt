package com.rubengb.kalena.desktop.player

import com.rubengb.kalena.desktop.data.PlayContext
import com.rubengb.kalena.desktop.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Repeat { OFF, ALL, ONE }

data class PlayerState(
    /** The songs in the order they will play (shuffled when [shuffle]). */
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val context: PlayContext? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.OFF,
    val volume: Int = 100,
    val error: String? = null,
    /** A radio station playing: what it says is on now («Artista - Canción»), when it says it. */
    val liveTitle: String? = null,
) {
    val current: Song? get() = queue.getOrNull(index)
    val upcoming: List<Song> get() = if (index < 0) queue else queue.drop(index + 1)
}

/**
 * The queue and what plays: the songs go to the engine one at a time, with the next one already
 * waiting behind it so albums flow without a gap. Shuffle keeps the song playing and mixes the
 * rest; turning it off goes back to the original order from the same song.
 */
class Player(
    private val engine: Engine,
    private val scope: CoroutineScope,
    private val urlOf: (Song) -> String,
    private val report: Reporter = Reporter.None,
    /** The address of a song's cover, for Windows' media panel (none: the panel shows no picture). */
    private val coverOf: (Song) -> String? = { null },
    volume: Int = 100,
) {
    interface Reporter {
        fun playing(song: Song) {}
        fun progress(song: Song, positionMs: Long, paused: Boolean) {}
        fun stopped(song: Song, positionMs: Long) {}
        /** Left by the user for one further on (not closed, nor ended). */
        fun skipped(song: Song, positionMs: Long) {}
        /** It could not go on sounding: true if what was wrong has been put right, to try it again. */
        fun mended(song: Song): Boolean = false
        /** The computer's outputs changed. */
        fun outputs(list: List<Engine.Output>) {}
        object None : Reporter
    }

    private val _state = MutableStateFlow(PlayerState(volume = volume))
    /** What plays on this computer. */
    val local: StateFlow<PlayerState> = _state.asStateFlow()

    /**
     * Kalena Connect: another device controlled from here. While it is set, [state] shows what
     * plays there and the controls (and «play this») go there; this computer's music stays as it is.
     */
    interface Remote {
        fun togglePause()
        fun next()
        fun previous()
        fun skipTo(index: Int)
        fun seek(ms: Long)
        fun setVolume(percent: Int)
        fun toggleShuffle()
        fun cycleRepeat()
        fun play(songs: List<Song>, start: Int, shuffle: Boolean)
        fun playNext(songs: List<Song>)
        fun addToQueue(songs: List<Song>)
    }

    private val remoteState = MutableStateFlow<PlayerState?>(null)
    @Volatile
    private var remote: Remote? = null

    /** What the screen shows: the controlled device's music, else this computer's. */
    val state: StateFlow<PlayerState> = kotlinx.coroutines.flow.combine(_state, remoteState) { l, r -> r ?: l }
        .stateIn(scope, kotlinx.coroutines.flow.SharingStarted.Eagerly, _state.value)

    /** Starts controlling another device ([shown] is what plays there), or stops (null). */
    fun control(remote: Remote?, shown: PlayerState? = null) {
        this.remote = remote
        remoteState.value = if (remote == null) null else shown ?: PlayerState()
    }

    /** What plays on the controlled device, as read now. */
    fun showRemote(shown: PlayerState) {
        if (remote != null) remoteState.value = shown
    }

    val controlling: Boolean get() = remote != null

    /** The order before shuffling, to go back to it. */
    private var original: List<Song> = emptyList()
    /** Index (in the queue) of the song waiting behind the current one in the engine, if any. */
    @Volatile private var preparedNext: Int? = null
    /** Songs started from here so far: what the engine says of before the last one is not of this one. */
    @Volatile private var turns = 0
    private val turning = Any()
    /** The song has been opened (its length is known): before, the engine does not go to a second of it. */
    @Volatile private var opened = false
    @Volatile private var seekAsked: Long? = null
    private var progressJob: Job? = null
    /** A station that dropped: tries so far and the wait before the next (Windows list 3, point 9). */
    private var radioRetries = 0
    private var radioJob: Job? = null

    /** «Reproducción automática»: songs to go on with after [Song] when the queue ends (null: off). */
    @Volatile
    var autoplay: (suspend (Song) -> List<Song>)? = null

    private val Song.isRadio: Boolean get() = com.rubengb.kalena.desktop.data.Radio.isRadio(id)

    init {
        engine.listener = ::onEvent
        progressJob = scope.launch {
            while (true) {
                delay(10_000)
                val s = _state.value
                s.current?.let { if (s.playing) report.progress(it, s.positionMs, false) }
            }
        }
    }

    fun play(songs: List<Song>, start: Int = 0, context: PlayContext? = null, shuffle: Boolean = false, startMs: Long = 0) {
        remote?.let { it.play(songs, start, shuffle); return }
        if (songs.isEmpty()) return
        stopReport()
        original = songs
        val (queue, index) = if (shuffle) {
            val first = if (start in songs.indices) songs[start] else songs.random()
            (listOf(first) + (songs - first).shuffled()) to 0
        } else songs to start.coerceIn(0, songs.lastIndex)
        _state.update { it.copy(queue = queue, index = index, context = context, shuffle = shuffle, positionMs = startMs.coerceAtLeast(0), durationMs = queue[index].durationMs, error = null) }
        startCurrent(startMs)
    }

    /**
     * Kalena Connect (Windows 1.10.0, Jorge, 24-nov): the last song that sounded on another device,
     * ready here and paused at [startMs]; it only sounds (from that second) on play.
     */
    @Volatile private var cold = false

    fun load(songs: List<Song>, start: Int, context: PlayContext?, startMs: Long) {
        if (remote != null || songs.isEmpty() || _state.value.playing) return
        stopReport()
        radioJob?.cancel()
        original = songs
        val index = start.coerceIn(0, songs.lastIndex)
        _state.update { it.copy(queue = songs, index = index, context = context, shuffle = false, playing = false, positionMs = startMs.coerceAtLeast(0), durationMs = songs[index].durationMs, liveTitle = null, error = null) }
        engine.stop()
        preparedNext = null
        cold = true
    }

    fun togglePause() {
        remote?.let { it.togglePause(); return }
        val s = _state.value
        if (s.current == null) return
        // Brought from another device and not started yet: it starts at its second.
        if (cold) {
            startCurrent(s.positionMs)
            return
        }
        // A station's button is Stop (review of Windows 1.4.0): it closes, using no data while
        // stopped (marked stopped first, so the closing is not taken for a cut to reconnect).
        if (s.current?.isRadio == true && s.playing) {
            radioJob?.cancel()
            _state.update { it.copy(playing = false, liveTitle = null, error = null) }
            engine.stop()
            return
        }
        // A station is live: playing again picks it up as it is now (and after it was given up).
        if (s.current?.isRadio == true && !s.playing) {
            _state.update { it.copy(error = null, liveTitle = null) }
            startCurrent()
            return
        }
        // (Said first: the button changes with the click, whatever the engine takes.)
        _state.update { it.copy(playing = !s.playing) }
        engine.setPause(s.playing)
    }

    fun next() {
        remote?.let { it.next(); return }
        val s = _state.value
        val n = nextIndex(s, manual = true) ?: return
        skipTo(n)
    }

    /** Back to the start of the song, or to the one before if it has just started (as Android). */
    fun previous() {
        remote?.let { it.previous(); return }
        val s = _state.value
        // A radio station has no start to go back to: the station before, if there is one.
        if (s.current?.isRadio == true) {
            if (s.index > 0) skipTo(s.index - 1)
            return
        }
        if (s.positionMs > 3_000 || s.index <= 0) {
            seek(0)
            return
        }
        skipTo(s.index - 1)
    }

    fun skipTo(index: Int) {
        remote?.let { it.skipTo(index); return }
        val s = _state.value
        if (index !in s.queue.indices) return
        if (index > s.index && !cold) s.current?.let { report.skipped(it, s.positionMs) }
        stopReport()
        _state.update { it.copy(index = index, positionMs = 0, durationMs = s.queue[index].durationMs, liveTitle = null, error = null) }
        startCurrent()
    }

    fun seek(ms: Long) {
        remote?.let { it.seek(ms); return }
        if (_state.value.current?.isRadio != false) return
        if (cold) {
            _state.update { it.copy(positionMs = ms.coerceAtLeast(0)) }
            return
        }
        _state.update { it.copy(positionMs = ms) }
        // (Still opening: asked again once it is open.)
        if (!opened) seekAsked = ms
        engine.seek(ms / 1000.0)
    }

    fun setVolume(percent: Int) {
        remote?.let { it.setVolume(percent); return }
        _state.update { it.copy(volume = percent.coerceIn(0, 100)) }
        engine.setVolume(percent)
    }

    fun toggleShuffle() {
        remote?.let { it.toggleShuffle(); return }
        val s = _state.value
        val current = s.current
        if (!s.shuffle) {
            val rest = s.queue.filterIndexed { i, _ -> i != s.index }.shuffled()
            val queue = listOfNotNull(current) + rest
            _state.update { it.copy(queue = queue, index = if (current != null) 0 else -1, shuffle = true) }
        } else {
            val index = current?.let { c -> original.indexOfFirst { it.id == c.id } } ?: -1
            _state.update { it.copy(queue = original, index = if (index >= 0) index else 0, shuffle = false) }
        }
        refreshNext()
    }

    fun cycleRepeat() {
        remote?.let { it.cycleRepeat(); return }
        _state.update { it.copy(repeat = Repeat.entries[(it.repeat.ordinal + 1) % Repeat.entries.size]) }
        refreshNext()
    }

    fun playNext(songs: List<Song>) {
        remote?.let { it.playNext(songs); return }
        val s = _state.value
        if (s.current == null) return play(songs)
        val at = s.index + 1
        _state.update { it.copy(queue = it.queue.take(at) + songs + it.queue.drop(at)) }
        original = original + songs
        refreshNext()
    }

    fun addToQueue(songs: List<Song>) {
        remote?.let { it.addToQueue(songs); return }
        if (_state.value.current == null) return play(songs)
        _state.update { it.copy(queue = it.queue + songs) }
        original = original + songs
        refreshNext()
    }

    /** Moves a song of the queue (positions in the whole queue); the one playing stays playing. */
    fun move(from: Int, to: Int) {
        if (remote != null) return
        val s = _state.value
        if (from !in s.queue.indices || to !in s.queue.indices || from == s.index || to == s.index) return
        val q = s.queue.toMutableList()
        q.add(to, q.removeAt(from))
        _state.update { it.copy(queue = q) }
        refreshNext()
    }

    /** Takes songs out of the queue (positions in the whole queue); the one playing stays. */
    fun remove(positions: Set<Int>) {
        if (remote != null) return
        val s = _state.value
        val out = positions.filter { it in s.queue.indices && it != s.index }.toSet()
        if (out.isEmpty()) return
        // Of a song that is more than once, its same time in the order without shuffling.
        val gone = out.map { i -> s.queue[i].id to s.queue.take(i).count { it.id == s.queue[i].id } }.toSet()
        val times = HashMap<String, Int>()
        _state.update { it.copy(queue = it.queue.filterIndexed { i, _ -> i !in out }, index = it.index - out.count { i -> i < it.index }) }
        original = original.filterNot { o -> (o.id to (times.merge(o.id, 1, Int::plus)!! - 1)) in gone }
        refreshNext()
    }

    /** Stops and empties the queue (signing out). */
    fun stop() {
        cold = false
        turns++
        stopReport()
        engine.stop()
        preparedNext = null
        original = emptyList()
        _state.update { PlayerState(volume = it.volume) }
    }

    fun close() {
        stopReport()
        progressJob?.cancel()
        engine.close()
    }

    // ------------------------------------------------------------------ Engine

    private fun startCurrent(startMs: Long = 0): Unit = synchronized(turning) {
        val s = _state.value
        val song = s.current ?: return@synchronized
        cold = false
        turns++
        opened = false
        seekAsked = null
        radioJob?.cancel()
        if (song.isRadio) radioRetries = 0
        when {
            song.isRadio -> engine.loadOutside(urlOf(song))
            startMs > 0 -> engine.loadAt(urlOf(song), startMs / 1000.0, coverOf(song))
            else -> engine.load(urlOf(song), replace = true, cover = coverOf(song))
        }
        engine.setPause(false)
        _state.update { it.copy(playing = true) }
        report.playing(song)
        prepareNext()
    }

    /** The song after the current one goes behind it in the engine, so it follows without a gap. */
    private fun prepareNext() {
        val s = _state.value
        // A live station never ends: nothing waits behind it (nor is a station opened before its turn).
        val n = if (s.current?.isRadio == true) null else nextIndex(s, manual = false)?.takeIf { !s.queue[it].isRadio }
        preparedNext = n
        engine.follow(n?.let { urlOf(s.queue[it]) }, n?.let { coverOf(s.queue[it]) })
    }

    /** The queue changed: the song waiting behind the current one is replaced. */
    private fun refreshNext() {
        // Brought from another device and not started: nothing is in the engine yet.
        if (_state.value.current == null || cold) return
        prepareNext()
    }

    private fun nextIndex(s: PlayerState, manual: Boolean): Int? = when {
        s.queue.isEmpty() -> null
        s.repeat == Repeat.ONE && !manual -> s.index
        s.index + 1 < s.queue.size -> s.index + 1
        s.repeat != Repeat.OFF -> 0
        else -> null
    }

    private fun onEvent(e: Engine.Event) {
        when (e) {
            // (mpv says it dozens of times a second: four are enough, and the window does not draw itself again with each.)
            is Engine.Event.Time -> (e.seconds * 1000).toLong().let { ms ->
                // (It counts: it is open, even if its length was not said for being the same as the one before.)
                if (!opened && ms > 0) { opened = true; seekAsked?.let { seekAsked = null; engine.seek(it / 1000.0); return } }
                if (ms < _state.value.positionMs || ms - _state.value.positionMs >= 250) _state.update { it.copy(positionMs = ms) }
            }
            is Engine.Event.Length -> if (e.seconds > 0) {
                _state.update { it.copy(durationMs = (e.seconds * 1000).toLong()) }
                opened = true
                seekAsked?.let { seekAsked = null; engine.seek(it / 1000.0) }
            }
            is Engine.Event.Paused -> _state.update { it.copy(playing = !e.paused && it.current != null) }
            is Engine.Event.PlaylistPos -> if (e.pos == 1) {
                // (Said before the song was put again, as when its output went: mpv is no longer there.)
                val turn = turns
                if (engine.playlistPos() == 0) return
                // What sounds is said by the engine: the queue may have been changed at that very moment.
                val path = engine.path()
                synchronized(turning) {
                    if (turn != turns) return
                    // The waiting song has started: it is now the current one.
                    val s = _state.value
                    val n = preparedNext?.takeIf { path == null || s.queue.getOrNull(it)?.let(urlOf) == path }
                        ?: path?.let { p -> (s.index + 1 until s.queue.size).firstOrNull { urlOf(s.queue[it]) == p } ?: s.queue.indexOfFirst { urlOf(it) == p }.takeIf { it >= 0 } }
                        ?: preparedNext ?: return
                    stopReport()
                    engine.removeFromPlaylist(0)
                    preparedNext = null
                    // (What was asked of the song before is not for this one.)
                    opened = false
                    seekAsked = null
                    _state.update { it.copy(index = n, positionMs = 0, durationMs = it.queue[n].durationMs) }
                    _state.value.current?.let(report::playing)
                    prepareNext()
                }
            }
            is Engine.Event.LiveTitle -> if (_state.value.current?.isRadio == true) {
                _state.update { it.copy(liveTitle = com.rubengb.kalena.desktop.data.Radio.liveText(e.text)) }
                radioRetries = 0
            }
            is Engine.Event.Idle -> if (e.idle && _state.value.playing && _state.value.current?.isRadio == true) {
                radioDropped(failed = false)
            } else if (e.idle && _state.value.playing && preparedNext != null) {
                // Neither this one nor the next could be opened: it says so, and play tries again.
                val turn = turns
                if (engine.idle() != true) return
                synchronized(turning) {
                    if (turn != turns) return
                    cold = true
                    preparedNext = null
                    _state.update { it.copy(playing = false, error = it.error ?: "No se ha podido reproducir la canción.") }
                }
            } else if (e.idle && _state.value.playing && preparedNext == null) {
                // The last song ended. (Unless another one was put meanwhile: this was said of the one before.)
                val turn = turns
                if (engine.idle() == false) return
                val last = _state.value.current
                synchronized(turning) {
                    if (turn != turns) return
                    // Nothing is open any more: play starts it again, instead of taking the pause off nothing.
                    cold = true
                    stopReport()
                    _state.update { it.copy(playing = false, positionMs = 0) }
                }
                // «Reproducción automática»: similar songs go on after it.
                val more = autoplay
                if (last != null && more != null) scope.launch {
                    val known = _state.value.queue.map { it.id }.toSet()
                    val songs = runCatching { more(last) }.getOrDefault(emptyList()).filter { it.id !in known }
                    // Controlling another device (Kalena Connect), the controls are not this computer's.
                    if (songs.isEmpty() || remote != null || _state.value.playing || _state.value.current?.id != last.id) return@launch
                    _state.update { it.copy(queue = it.queue + songs) }
                    original = original + songs
                    skipTo(_state.value.index + 1)
                }
            }
            is Engine.Event.Failed -> if (_state.value.current?.isRadio == true) radioDropped(failed = true) else {
                val song = _state.value.current
                if (song != null && e.output && report.mended(song)) startCurrent(_state.value.positionMs) else _state.update { it.copy(error = e.message) }
            }
            is Engine.Event.Outputs -> report.outputs(e.list)
            Engine.Event.Next -> scope.launch { next() }
            Engine.Event.Previous -> scope.launch { previous() }
        }
    }

    /**
     * A radio station stopped or did not open (Windows list 3, point 9, as on the phone): it is never
     * skipped. A few tries by itself, more slowly each time (2, 4, 8, 16, 32 s), without asking
     * Jellyfin anything; then it says so clearly and stays on it.
     */
    private fun radioDropped(failed: Boolean) {
        val song = _state.value.current ?: return
        if (radioJob?.isActive == true) return
        if (radioRetries >= RADIO_RETRIES) {
            radioRetries = 0
            _state.update {
                it.copy(
                    playing = false,
                    error = if (failed) "No se puede cargar «${song.title}»: la emisora no responde o ha cambiado de dirección. Prueba más tarde o búscala de nuevo en Ajustes → Radio."
                    else "Se ha cortado «${song.title}». Comprueba la conexión y vuelve a darle a reproducir.",
                )
            }
            return
        }
        radioRetries++
        if (radioRetries == 1) _state.update { it.copy(error = "Se ha cortado «${song.title}». Reconectando…") }
        radioJob = scope.launch {
            delay(2_000L shl (radioRetries - 1))
            val now = _state.value
            if (now.current?.id != song.id || !now.playing) return@launch
            engine.loadOutside(urlOf(song))
            engine.setPause(false)
        }
    }

    private fun stopReport() {
        val s = _state.value
        s.current?.let { report.stopped(it, s.positionMs) }
    }
}

/** Tries before a dropped station is given up (Windows list 3, point 9). */
private const val RADIO_RETRIES = 5
