package com.rubengb.kalena.player.cache

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import com.rubengb.kalena.data.settings.SettingsRepository

/**
 * Data sources used by the player:
 *
 *   downloads (read-only) → automatic cache (writes while playing, if enabled) → Jellyfin
 *
 * Only items with a stable cache key (untouched files "orig:…" and downloads "dl…") go through
 * the caches. On-the-fly HLS transcodes get a new session every time, so caching them would only
 * waste space: those go straight to the network, exactly as before.
 *
 * If a cache fails to read, CacheDataSource falls back to the network (FLAG_IGNORE_CACHE_ON_ERROR),
 * so the cache can never make a song unplayable.
 */
class CachingDataSources(
    private val caches: MediaCaches,
    private val settings: SettingsRepository,
    private val network: DataSource.Factory,
) {
    private val autoWriting = CacheDataSource.Factory()
        .setCache(caches.autoCache)
        .setUpstreamDataSourceFactory(network)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val autoReadOnly = CacheDataSource.Factory()
        .setCache(caches.autoCache)
        .setUpstreamDataSourceFactory(network)
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    private val auto = DataSource.Factory {
        if (settings.current.autoCacheEnabled) autoWriting.createDataSource() else autoReadOnly.createDataSource()
    }

    private val downloadsFirst = CacheDataSource.Factory()
        .setCache(caches.offlineCache)
        .setUpstreamDataSourceFactory(auto)
        .setCacheWriteDataSinkFactory(null)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    /** Factory for ExoPlayer. */
    val playback: DataSource.Factory = DataSource.Factory {
        RoutingDataSource(downloadsFirst.createDataSource(), network.createDataSource()) { spec -> isCacheable(spec.key) }
    }

    /** Writer used to preload the next song into the automatic cache. */
    fun preloadSource(): CacheDataSource = autoWriting.createDataSource()

    companion object {
        fun isCacheable(key: String?): Boolean = key != null && (key.startsWith("orig:") || key.startsWith("dl"))
    }
}

/** Opens either the cached chain or the plain network source depending on the request. */
private class RoutingDataSource(
    private val cached: DataSource,
    private val direct: DataSource,
    private val useCache: (DataSpec) -> Boolean,
) : DataSource {
    private var current: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        cached.addTransferListener(transferListener)
        direct.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source = if (useCache(dataSpec)) cached else direct
        current = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        current?.read(buffer, offset, length) ?: throw IllegalStateException("not opened")

    override fun getUri(): Uri? = current?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            current?.close()
        } finally {
            current = null
        }
    }
}
