package com.rubengb.sonora.player.cache

import android.content.Context
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.rubengb.sonora.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.TreeSet

/**
 * The two audio stores on the device, kept strictly apart:
 *
 * - [autoCache]: songs played recently (and the preloaded next song). Size-limited; when full,
 *   the least recently used audio is deleted automatically.
 * - [offlineCache]: songs the user downloaded on purpose. No evictor at all — only an explicit
 *   "Eliminar descarga" removes them, so the automatic clean-up can never touch them.
 *
 * Both are keyed by the MediaItem cache key ("orig:{id}" for untouched files, "dl{bitrate}:{id}"
 * for downloads converted by Jellyfin).
 */
class MediaCaches(context: Context, private val settings: SettingsRepository, scope: CoroutineScope) {

    val database = StandaloneDatabaseProvider(context)
    private val evictor = AdjustableLruEvictor(limitBytes(settings.current.autoCacheLimitMb))
    val autoCache: SimpleCache = SimpleCache(File(context.cacheDir, "media-auto"), evictor, database)
    val offlineCache: SimpleCache = SimpleCache(File(context.filesDir, "media-offline"), NoOpCacheEvictor(), database)

    init {
        scope.launch(Dispatchers.IO) {
            settings.settings.map { it.autoCacheEnabled to it.autoCacheLimitMb }.distinctUntilChanged().collect { (enabled, mb) ->
                evictor.maxBytes = limitBytes(mb)
                if (enabled) evictor.trim(autoCache) else clearAuto()
            }
        }
    }

    /** True when the whole content for [key] is on the device (download or automatic cache). */
    fun isAvailableLocally(key: String?): Boolean {
        if (key == null) return false
        return isComplete(offlineCache, key) || isComplete(autoCache, key)
    }

    fun isDownloaded(key: String?): Boolean = key != null && isComplete(offlineCache, key)

    private fun isComplete(cache: Cache, key: String): Boolean = try {
        val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        length > 0 && cache.isCached(key, 0, length)
    } catch (_: Exception) {
        false
    }

    fun autoUsageBytes(): Long = autoCache.cacheSpace
    fun offlineUsageBytes(): Long = offlineCache.cacheSpace

    suspend fun clearAuto() = withContext(Dispatchers.IO) {
        for (key in autoCache.keys.toList()) {
            try {
                autoCache.removeResource(key)
            } catch (_: Exception) {
                // A key being played right now is skipped; it will be evicted later.
            }
        }
    }

    private fun limitBytes(mb: Int): Long = mb.coerceAtLeast(128).toLong() * 1024 * 1024
}

/**
 * Least-recently-used evictor whose limit can change at runtime (the limit is a user setting).
 * Same policy as Media3's LeastRecentlyUsedCacheEvictor.
 */
class AdjustableLruEvictor(@Volatile var maxBytes: Long) : CacheEvictor {
    private val spans = TreeSet<CacheSpan> { a, b ->
        when {
            a.lastTouchTimestamp != b.lastTouchTimestamp -> a.lastTouchTimestamp.compareTo(b.lastTouchTimestamp)
            else -> a.compareTo(b)
        }
    }
    private var currentSize = 0L

    override fun requiresCacheSpanTouches(): Boolean = true
    override fun onCacheInitialized() = Unit

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != androidx.media3.common.C.LENGTH_UNSET.toLong()) evict(cache, length)
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        spans.add(span)
        currentSize += span.length
        evict(cache, 0)
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        spans.remove(span)
        currentSize -= span.length
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    /** Applies a lowered limit immediately. */
    fun trim(cache: Cache) {
        synchronized(cache) { evict(cache, 0) }
    }

    private fun evict(cache: Cache, required: Long) {
        while (currentSize + required > maxBytes && spans.isNotEmpty()) {
            val oldest = spans.first()
            try {
                cache.removeSpan(oldest)
            } catch (_: Exception) {
                // fall through: forget the span so the loop always makes progress
            }
            if (spans.remove(oldest)) currentSize -= oldest.length
        }
    }
}
