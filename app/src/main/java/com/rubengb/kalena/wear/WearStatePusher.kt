package com.rubengb.kalena.wear

import android.content.Context
import android.media.AudioManager
import com.google.android.gms.wearable.Wearable
import com.rubengb.kalena.di.AppContainer
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearPaths
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Tells Kalena on the watch what plays the moment it changes (watch 1.3.0, Jorge's note: «el
 * reloj tarda en enterarse»): song, play/pause, shuffle, repeat, the heart, the timer and the
 * volume. Before, the watch only learnt it when it next asked, every few seconds. A direct
 * message (Wear OS delivers those at once; synced data can be held back), only to watches with
 * Kalena, and only when something the watch shows changed. Nothing but names and ids travel.
 */
class WearStatePusher(context: Context, private val container: AppContainer, private val scope: CoroutineScope) {

    private val appContext = context.applicationContext
    private var watcher: Job? = null
    private var pending: Job? = null
    private var sent: WearState? = null
    private var nodes: Pair<Long, List<String>>? = null

    /** While music can play (the player service runs): follows the player and pushes changes. */
    fun start() {
        if (watcher != null) return
        watcher = scope.launch {
            combine(
                container.player.state,
                container.favorites.overrides,
                container.sleepTimer.state,
                container.settings.settings.map { it.playerStyle },
            ) { s, favourites, timer, style ->
                val song = s.current
                listOf(
                    song?.id, song?.title, song?.artistLine, s.isPlaying || (s.playWhenReady && s.isBuffering),
                    s.shuffle, s.repeatMode, song?.let { favourites[it.id] ?: it.isFavorite },
                    s.currentContext?.id, s.durationMs, timer?.endOfSong, timer != null, style,
                )
            }.distinctUntilChanged().collect { push() }
        }
        // The time (Jorge's note of 16-oct, point 13): the watch counts on by itself from where and
        // when the phone read it; it is sent again when it jumps (moved forward or back) and, while
        // it plays, every [RESEND_MS] to put right small drifts.
        clock = scope.launch {
            var lastPos = -1L
            var lastAt = 0L
            var sentAt = 0L
            while (true) {
                delay(CHECK_MS)
                // Nothing here may close Kalena: a failed check waits for the next one.
                try {
                // No watch with Kalena connected: nothing to keep in step (asked twice a minute).
                if (!hasWatch()) continue
                val s = container.player.state.value
                val now = System.currentTimeMillis()
                val pos = if (s.current != null) container.player.positionOnMain() else -1L
                val expected = if (lastPos >= 0 && s.isPlaying) lastPos + (now - lastAt) else lastPos
                val jumped = lastPos >= 0 && pos >= 0 && kotlin.math.abs(pos - expected) > JUMP_MS
                if (jumped || (s.isPlaying && now - sentAt >= RESEND_MS)) {
                    push(0, force = true)
                    sentAt = now
                }
                lastPos = pos
                lastAt = now
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
    }

    private var clock: Job? = null

    fun stop() {
        watcher?.cancel()
        watcher = null
        clock?.cancel()
        clock = null
        // At once and whatever was sent (3.6.10, Jorge, 30-nov: Kalena closed after pausing and the
        // watch went on as playing): the process may go soon after.
        push(0, force = true)
    }

    /** Pushes the state after a breath (several changes at once go as one), if it changed. */
    fun push(delayMs: Long = SETTLE_MS, force: Boolean = false) {
        pending?.cancel()
        pending = scope.launch {
            delay(delayMs)
            val now = try {
                WearStates.build(appContext, container)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch
            }
            // Only what the watch shows; the position moves by itself there.
            if (!force && sent?.copy(positionMs = 0, positionAt = 0) == now.copy(positionMs = 0, positionAt = 0)) return@launch
            val newSong = sent?.artKey != now.artKey
            var result = send(now)
            if (result == true) sent = now
            // Not delivered (the watch reconnecting, Wear OS not answering): tried again a few
            // times, with what plays then (3.6.10, Jorge, 29-nov: before, a failed news waited for
            // the next change, or for the resend every 20 s while playing). With no watch at all,
            // nothing to try again.
            var tries = 0
            while (result == false && tries++ < RETRIES) {
                delay(RETRY_MS)
                val again = try {
                    WearStates.build(appContext, container)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    continue
                }
                result = send(again)
                if (result == true) sent = again
            }
            // The watch will ask for the new cover at once: have it ready (a moving one takes a moment).
            if (newSong && now.artKey != null && nodes?.second?.isNotEmpty() == true) warmArt()
        }
    }

    private fun warmArt() {
        scope.launch {
            try {
                val ref = WearStates.currentArt(container) ?: return@launch
                WearStates.stillJpeg(appContext, container, ref, null, WearStates.ART_SIZE)
                // Its colour is known now: the watch gets it for while the cover arrives.
                push()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    /** The volume changed on the phone (buttons, or the watch's − and +). */
    fun volumeChanged() = push(SETTLE_MS)

    /**
     * Sends [state] to the watches; once more with the watches looked up again if that failed.
     * Whether it was delivered; null when there is no watch connected.
     */
    private suspend fun send(state: WearState): Boolean? {
        val bytes = WearJson.encodeToString(WearState.serializer(), state).encodeToByteArray()
        repeat(2) {
            try {
                val messages = Wearable.getMessageClient(appContext)
                val targets = watches()
                // No watch to send it to is not «sent» (before, it counted as sent and was not sent
                // again when the watch came back).
                if (targets.isEmpty()) return null
                targets.forEach { kotlinx.coroutines.withTimeoutOrNull(WEAR_CALL_MS) { messages.sendMessage(it, WearPaths.STATE_NOW, bytes).await() } ?: error("Wear OS did not send") }
                return true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                nodes = null
            }
        }
        return false
    }

    /**
     * The watches connected to the phone, looked up again now and then (not for every message).
     * Every connected one gets the message (only Kalena on it receives it). An empty answer is
     * never kept: before, a moment without the watch kept it out for a whole minute and it only
     * learnt of the changes when it next asked, seconds later (Jorge's note of 13-oct, night).
     */
    /** When the watches were last looked for, and whether there was one. */
    private var watchCheck: Pair<Long, Boolean>? = null

    private suspend fun hasWatch(): Boolean {
        val now = System.currentTimeMillis()
        watchCheck?.takeIf { now - it.first < WATCH_CHECK_MS }?.let { return it.second }
        val found = runCatching { watches().isNotEmpty() }.getOrDefault(false)
        watchCheck = now to found
        return found
    }

    private suspend fun watches(): List<String> {
        val now = System.currentTimeMillis()
        nodes?.takeIf { now - it.first < NODES_FOR_MS }?.let { return it.second }
        val found = (kotlinx.coroutines.withTimeoutOrNull(WEAR_CALL_MS) { Wearable.getNodeClient(appContext).connectedNodes.await() } ?: error("Wear OS did not answer")).map { it.id }
        if (found.isNotEmpty()) nodes = now to found
        return found
    }

    private companion object {
        /** Several changes at once (a new song: title, cover, duration…) go as one message. */
        const val SETTLE_MS = 120L
        /** How often the time is looked at, how far off counts as a jump, and the resend while playing. */
        const val CHECK_MS = 1_000L
        const val JUMP_MS = 1_500L
        const val RESEND_MS = 20_000L
        const val NODES_FOR_MS = 60_000L
        const val WATCH_CHECK_MS = 30_000L
        /**
         * At most this long for Wear OS to send or to list the watches (3.6.10, Jorge, 29-nov: the
         * watch showed a song from two before until its play/pause asked the phone). Unanswered,
         * the once-a-second check stood still on it for good and the watch heard nothing more.
         */
        const val WEAR_CALL_MS = 5_000L
        /** A news not delivered: tried again this many times, this far apart. */
        const val RETRIES = 5
        const val RETRY_MS = 3_000L
    }
}

/** Listens to the phone's music volume (its buttons, or the watch's) for [WearStatePusher]. */
class WearVolumeWatcher(private val context: Context, private val onChange: () -> Unit) {
    private val receiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: android.content.Intent?) {
            if (intent?.getIntExtra(EXTRA_STREAM, -1) == AudioManager.STREAM_MUSIC) onChange()
        }
    }
    private var on = false

    fun start() {
        if (on) return
        on = true
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            android.content.IntentFilter(VOLUME_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun stop() {
        if (!on) return
        on = false
        runCatching { context.unregisterReceiver(receiver) }
    }

    private companion object {
        // The system's own (not in the public API, but sent on every volume change for years).
        const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
