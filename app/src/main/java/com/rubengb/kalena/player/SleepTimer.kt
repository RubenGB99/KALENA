package com.rubengb.kalena.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * «Temporizador de apagado» (2.18.0, Jorge's watch note; on the phone too, Rubén): the music
 * stops after some minutes, or when the song playing ends. Phone and tablet set it from the
 * player's menu, the watch from «Cola y opciones»; it is one timer for both.
 */
class SleepTimer(private val player: PlayerConnection, private val scope: CoroutineScope) {

    /** Set: when it stops ([endsAt], epoch ms) or that it stops at the end of the song. */
    data class State(val endsAt: Long? = null, val endOfSong: Boolean = false) {
        fun minutesLeft(now: Long = System.currentTimeMillis()): Int? =
            endsAt?.let { ((it - now + 59_999) / 60_000).toInt().coerceAtLeast(0) }
    }

    private val _state = MutableStateFlow<State?>(null)
    val state: StateFlow<State?> = _state.asStateFlow()
    private var job: Job? = null

    fun start(minutes: Int) = run(State(endsAt = System.currentTimeMillis() + minutes * 60_000L))

    fun startEndOfSong() = run(State(endOfSong = true))

    fun cancel() {
        job?.cancel()
        job = null
        _state.value = null
    }

    private fun run(timer: State) {
        job?.cancel()
        _state.value = timer
        val songAtStart = player.localState.value.current?.id
        job = scope.launch {
            while (isActive) {
                delay(if (timer.endOfSong) 400 else 1_000)
                val now = System.currentTimeMillis()
                val due = if (timer.endOfSong) {
                    val s = player.localState.value
                    val position = player.localPositionNow()
                    // The song ended (the next one began) or is about to.
                    s.current?.id != songAtStart || (s.durationMs > 0 && position >= s.durationMs - 700)
                } else {
                    now >= (timer.endsAt ?: now)
                }
                if (due) {
                    player.pauseLocal()
                    _state.value = null
                    job = null
                    return@launch
                }
            }
        }
    }

    companion object {
        /** The choices offered, in minutes. */
        val MINUTES = listOf(15, 30, 45, 60, 90)
    }
}
