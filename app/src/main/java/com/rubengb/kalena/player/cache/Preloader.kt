package com.rubengb.kalena.player.cache

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheWriter
import com.rubengb.kalena.data.network.NetworkStatusSource
import com.rubengb.kalena.data.network.NetworkType
import com.rubengb.kalena.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Downloads the next song of the queue into the automatic cache while the current one plays,
 * so "next" starts instantly on mobile data. Only untouched originals are preloaded (stable
 * cache key); it respects "precarga" and "precarga con datos móviles" and stops as soon as the
 * queue changes.
 */
class Preloader(
    private val player: Player,
    private val caches: MediaCaches,
    private val sources: CachingDataSources,
    private val settings: SettingsRepository,
    private val network: NetworkStatusSource,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null
    private var writer: CacheWriter? = null
    private var preloadingKey: String? = null

    /** Call on track changes, queue changes and when playback starts. Main thread. */
    fun update() {
        val s = settings.current
        val next = nextItem()
        val key = next?.localConfiguration?.customCacheKey
        val uri = next?.localConfiguration?.uri
        val allowed = s.preloadNext && s.autoCacheEnabled &&
            (network.status.value.type != NetworkType.CELLULAR || s.preloadOnMobile)
        if (!allowed || key == null || uri == null || !key.startsWith("orig:") || caches.isAvailableLocally(key)) {
            cancel()
            return
        }
        if (key == preloadingKey && job?.isActive == true) return
        cancel()
        preloadingKey = key
        val spec = DataSpec.Builder().setUri(uri).setKey(key).build()
        job = scope.launch(Dispatchers.IO) {
            // Let the current song fill its own buffer first.
            delay(5_000)
            val w = CacheWriter(sources.preloadSource(), spec, null, null)
            writer = w
            try {
                w.cache()
            } catch (_: Exception) {
                // Cancelled, network change, etc.: the player will stream normally.
            } finally {
                if (writer === w) writer = null
            }
        }
    }

    fun cancel() {
        writer?.cancel()
        writer = null
        job?.cancel()
        job = null
        preloadingKey = null
    }

    private fun nextItem(): MediaItem? {
        val index = player.nextMediaItemIndex
        if (index == C.INDEX_UNSET) return null
        return player.getMediaItemAt(index)
    }
}
