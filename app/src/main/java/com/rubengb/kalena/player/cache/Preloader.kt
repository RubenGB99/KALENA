package com.rubengb.kalena.player.cache

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import com.rubengb.kalena.data.network.NetworkStatusSource
import com.rubengb.kalena.data.network.NetworkType
import com.rubengb.kalena.data.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Downloads the next songs of the queue ([AHEAD], one after another) into the automatic cache while
 * the current one plays, so "next" starts instantly on mobile data and a stretch without coverage
 * does not leave the queue without music (3.19.15, Rubén 28-dic, «Kalena fuera de casa»; until then
 * only the next one). It respects "precarga" and "precarga con datos móviles", and never competes
 * with the song playing: it waits until that one has enough of itself.
 *
 * With a limited quality the player reads a conversion with a new address every time (HLS), which
 * cannot be kept: the whole song converted, as in downloads, is asked for instead ([converted]), and
 * takes the place of the other in the queue once it is here ([onConverted]).
 *
 * Everything but the writing itself runs on the main thread.
 */
class Preloader(
    private val player: Player,
    private val caches: MediaCaches,
    private val sources: CachingDataSources,
    private val settings: SettingsRepository,
    private val network: NetworkStatusSource,
    private val scope: CoroutineScope,
    /** The same song, to be read from the cache once it is there whole; null: not converted. */
    private val converted: (MediaItem) -> MediaItem?,
    private val onConverted: (from: MediaItem, to: MediaItem) -> Unit,
) {
    private class Target(val from: MediaItem, val item: MediaItem) {
        val key: String = item.localConfiguration?.customCacheKey.orEmpty()
    }

    private var job: Job? = null
    @Volatile private var writer: CacheWriter? = null
    private var writing: String? = null
    private var targets: List<Target> = emptyList()
    /** Read whole but not kept (the player is already reading it, or it is larger than the cache): not again. */
    private val notKept = HashSet<String>()

    private enum class Written { KEPT, NOT_KEPT, CUT }

    /** Call on track changes, queue changes and when playback starts. Main thread. */
    fun update() {
        targets = if (allowed()) wanted() else emptyList()
        notKept.retainAll(targets.mapTo(HashSet()) { it.key })
        settle()
        // The one being written is no longer coming up: its place is for one that is.
        if (writing != null && targets.none { it.key == writing }) cancel(keepTargets = true)
        if (job?.isActive != true && missing() != null) job = scope.launch { run() }
    }

    fun cancel() = cancel(keepTargets = false)

    private fun cancel(keepTargets: Boolean) {
        if (!keepTargets) targets = emptyList()
        writer?.cancel()
        writer = null
        job?.cancel()
        job = null
        writing = null
    }

    private fun allowed(): Boolean {
        val s = settings.current
        return s.preloadNext && s.autoCacheEnabled && (network.status.value.type != NetworkType.CELLULAR || s.preloadOnMobile)
    }

    private fun wanted(): List<Target> = upcoming(player, AHEAD).mapNotNull { item ->
        val key = item.localConfiguration?.customCacheKey ?: return@mapNotNull null
        if (CachingDataSources.isCacheable(key)) Target(item, item)
        else converted(item)?.let { Target(item, it) }
    }.distinctBy { it.key }

    private fun missing(): Target? {
        val sizes = mutableListOf<Long>()
        for (t in targets) {
            if (caches.isAvailableLocally(t.key)) {
                sizes += caches.autoLength(t.key)
                continue
            }
            if (t.key in notKept) continue
            return t.takeIf { fits(sizes, caches.autoLimitBytes()) }
        }
        return null
    }

    /** What was converted and is already here takes its place in the queue. */
    private fun settle() {
        targets.filter { it.from !== it.item && caches.isAvailableLocally(it.key) }.forEach { onConverted(it.from, it.item) }
    }

    private suspend fun run() {
        // Let the current song fill its own buffer first.
        delay(5_000)
        var failures = 0
        while (true) {
            while (!playerHasEnough()) {
                // Stopped (the queue ended, a cut): it starts again when it sounds.
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) return
                delay(2_000)
            }
            if (!allowed()) return
            val target = missing() ?: return
            writing = target.key
            val result = write(target)
            writing = null
            if (result != Written.CUT) {
                failures = 0
                if (result == Written.NOT_KEPT) notKept += target.key
                settle()
            } else {
                // Lost coverage: what was written stays, and it goes on from there in a while.
                if (++failures > RETRIES) return
                delay(RETRY_MS * failures)
            }
        }
    }

    private suspend fun write(target: Target): Written = withContext(Dispatchers.IO) {
        val uri = target.item.localConfiguration?.uri ?: return@withContext Written.NOT_KEPT
        val w = CacheWriter(sources.preloadSource(), DataSpec.Builder().setUri(uri).setKey(target.key).build(), null, null)
        writer = w
        try {
            w.cache()
            if (caches.isAvailableLocally(target.key)) Written.KEPT else Written.NOT_KEPT
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Written.CUT
        } finally {
            if (writer === w) writer = null
        }
    }

    private fun playerHasEnough(): Boolean {
        if (player.playbackState == Player.STATE_BUFFERING) return false
        val duration = player.duration
        val ahead = player.bufferedPosition - player.currentPosition
        return ahead >= ENOUGH_MS || (duration != C.TIME_UNSET && player.bufferedPosition >= duration - 1_000)
    }

    companion object {
        /** Songs kept ready: about ten minutes of music. */
        const val AHEAD = 3
        private const val ENOUGH_MS = 20_000L
        private const val RETRIES = 6
        private const val RETRY_MS = 10_000L

        /** The [count] songs after the one playing, in the order they will play (none twice). */
        fun upcoming(player: Player, count: Int): List<MediaItem> {
            val timeline = player.currentTimeline
            val current = player.currentMediaItemIndex
            if (timeline.isEmpty || current == C.INDEX_UNSET) return emptyList()
            // «Repetir la canción»: the next is still the one the «Siguiente» button goes to.
            val repeat = if (player.repeatMode == Player.REPEAT_MODE_ONE) Player.REPEAT_MODE_OFF else player.repeatMode
            val out = mutableListOf<MediaItem>()
            var i = current
            while (out.size < count) {
                i = timeline.getNextWindowIndex(i, repeat, player.shuffleModeEnabled)
                if (i == C.INDEX_UNSET || i == current) break
                val item = player.getMediaItemAt(i)
                if (out.any { it === item }) break
                out += item
            }
            return out
        }

        /**
         * Whether one more fits: the songs ready and the next (as long as the longest of them) in half
         * of the cache, so with big files and a small limit they never push each other out.
         */
        fun fits(ready: List<Long>, limit: Long): Boolean = ready.isEmpty() || ready.sum() + ready.max() <= limit / 2
    }
}
