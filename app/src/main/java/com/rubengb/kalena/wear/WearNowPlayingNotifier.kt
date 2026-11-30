package com.rubengb.kalena.wear

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.Wearable
import com.rubengb.kalena.wearlink.WearJson
import com.rubengb.kalena.wearlink.WearNowPlaying
import com.rubengb.kalena.wearlink.WearPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Tells Kalena on the watch when music starts or stops on the phone (watch 1.2.0, Jorge's note):
 * the watch then puts Kalena's icon on its face while it plays, and tapping it opens Kalena on
 * the watch. Only when something changes, after a short wait (a song change or a moment of
 * buffering is not a stop), and only to watches with Kalena installed. Only the title and the
 * artist travel. Phones without Google services or without a watch just do nothing.
 */
class WearNowPlayingNotifier(context: Context, private val scope: CoroutineScope) {

    private val appContext = context.applicationContext
    private var pending: Job? = null
    private var sent: WearNowPlaying? = null

    /** [atOnce]: Kalena closing (3.6.10): the process may go before the usual wait. */
    fun update(playing: Boolean, title: String?, artist: String?, atOnce: Boolean = false) {
        val now = WearNowPlaying(playing, title?.take(MAX_TEXT), artist?.take(MAX_TEXT))
        pending?.cancel()
        pending = scope.launch {
            delay(if (atOnce) 0L else if (playing) START_AFTER_MS else STOP_AFTER_MS)
            if (now == sent) return@launch
            if (send(now)) sent = now
        }
    }

    private suspend fun send(now: WearNowPlaying): Boolean = try {
        // With limits (3.6.10): an unanswered Wear OS no longer holds the news back for good.
        val nodes = kotlinx.coroutines.withTimeoutOrNull(WEAR_CALL_MS) {
            Wearable.getCapabilityClient(appContext).getCapability(WearPaths.WATCH_CAPABILITY, CapabilityClient.FILTER_REACHABLE).await()
        }?.nodes ?: error("Wear OS did not answer")
        val bytes = WearJson.encodeToString(WearNowPlaying.serializer(), now).encodeToByteArray()
        val messages = Wearable.getMessageClient(appContext)
        nodes.forEach { kotlinx.coroutines.withTimeoutOrNull(WEAR_CALL_MS) { messages.sendMessage(it.id, WearPaths.NOW_PLAYING, bytes).await() } ?: error("Wear OS did not send") }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private companion object {
        const val START_AFTER_MS = 800L
        const val STOP_AFTER_MS = 4_000L
        const val MAX_TEXT = 120
        const val WEAR_CALL_MS = 5_000L
    }
}
