package com.rubengb.kalena.player

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import com.rubengb.kalena.data.jellyfin.DeviceIdentity
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.data.network.NetworkStatusSource
import com.rubengb.kalena.data.network.NetworkType
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.settings.SettingsRepository
import com.rubengb.kalena.data.settings.StreamQuality
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.FileAudioInfo
import java.util.UUID

/**
 * Decides *how* each song is streamed and builds the playable [MediaItem]:
 *
 * - Quality "Original": `/Audio/{id}/stream?static=true` — the untouched file, so what you hear
 *   is exactly what is on the server (and gapless works for FLAC/ALAC/MP3 with LAME header…).
 * - Limited quality (typically for mobile data): lossless or high-bitrate files are transcoded
 *   by Jellyfin to AAC and delivered as HLS (reliable seeking); lossy files already under the
 *   limit are still streamed untouched.
 * - [forceTranscode] is used as a fallback when the device cannot decode the original format.
 */
class StreamResolver(
    private val settings: SettingsRepository,
    private val network: NetworkStatusSource,
    private val library: LibraryRepository,
    private val identity: DeviceIdentity,
    private val offline: () -> com.rubengb.kalena.offline.OfflineManager? = { null },
    private val caches: com.rubengb.kalena.player.cache.MediaCaches? = null,
    /** A radio station added in Ajustes → Radio, by its uuid. */
    private val station: (String) -> com.rubengb.kalena.data.radio.RadioStation? = { null },
) {

    fun currentQuality(): StreamQuality {
        val s = settings.current
        return if (network.status.value.type == NetworkType.CELLULAR) s.mobileQuality else s.wifiQuality
    }

    suspend fun resolve(items: List<MediaItem>, forceTranscode: Boolean = false): List<MediaItem> {
        // Radio stations sound straight from their own address: nothing of Jellyfin's is asked.
        if (items.any { Radio.isRadio(it.mediaId) }) {
            val songs = items.filterNot { Radio.isRadio(it.mediaId) }
            val resolved = if (songs.isEmpty()) emptyList() else resolve(songs, forceTranscode)
            val byId = songs.map { it.mediaId }.zip(resolved).toMap()
            return items.map { item -> if (Radio.isRadio(item.mediaId)) radioItem(item) else byId.getValue(item.mediaId) }
        }
        val quality = currentQuality()
        // Songs on the device are played from there, whatever the streaming quality: no data used.
        val local = if (forceTranscode) emptyMap() else items.mapNotNull { item -> localItem(item)?.let { item.mediaId to it } }.toMap()
        val needsFileInfo = forceTranscode || quality != StreamQuality.ORIGINAL
        val infos: Map<String, FileAudioInfo?> = if (needsFileInfo && !forceTranscode) {
            safeFileInfos(items.map { it.mediaId }.filterNot { it in local })
        } else emptyMap()
        return items.map { item ->
            local[item.mediaId] ?: resolveOne(item, quality, infos[item.mediaId], forceTranscode).let { r ->
                converted(r)?.takeIf { caches?.isAvailableLocally(it.localConfiguration?.customCacheKey) == true } ?: r
            }
        }
    }

    /** Downloaded song, or a song fully kept in the automatic cache (untouched original). */
    private fun localItem(item: MediaItem): MediaItem? {
        val id = item.mediaId
        val download = try {
            offline()?.localSource(id)
        } catch (_: Exception) {
            null
        }
        if (download != null) {
            val bitrate = download.quality.bitrate
            return withDelivery(
                item,
                if (bitrate == null) DeliveryMethod.ORIGINAL else DeliveryMethod.TRANSCODED,
                bitrate,
                if (bitrate == null) "Descargada en el dispositivo (archivo original)" else "Descargada en el dispositivo (convertida por Jellyfin a MP3 ${bitrate / 1000} kbps)",
            ).buildUpon().setUri(download.uri).setMimeType(null).setCustomCacheKey(download.cacheKey).build()
        }
        val key = "orig:$id"
        if (caches?.isAvailableLocally(key) == true) {
            return withDelivery(item, DeliveryMethod.ORIGINAL, null, "En la caché del dispositivo (archivo original)")
                .buildUpon().setUri(JellyfinUrls.staticStream(id)).setMimeType(null).setCustomCacheKey(key).build()
        }
        return null
    }

    /**
     * [item] converted whole by Jellyfin at the limited quality, with an address and a key that do not
     * change: what is kept ahead in the automatic cache (3.19.15; the usual conversion, in parts and with
     * a new address each time, cannot be). Null when [item] is not one of those.
     */
    fun converted(item: MediaItem): MediaItem? {
        val d = MediaItems.delivery(item) ?: return null
        val key = item.localConfiguration?.customCacheKey ?: return null
        val bitrate = d.transcodeBitrate ?: return null
        // «Formato no compatible con este dispositivo» too: MP3 always plays.
        if (d.method != DeliveryMethod.TRANSCODED || !key.startsWith("aac")) return null
        return withDelivery(item, DeliveryMethod.TRANSCODED, bitrate, "En la caché del dispositivo (convertida por Jellyfin a MP3 ${bitrate / 1000} kbps)")
            .buildUpon().setUri(JellyfinUrls.progressiveMp3(item.mediaId, bitrate, identity.deviceId))
            .setMimeType(null).setCustomCacheKey("dl$bitrate:${item.mediaId}").build()
    }

    /**
     * A station: its own address, never kept in the cache (a live broadcast has no end), and HLS
     * when its address is a playlist of that kind. If it was removed meanwhile, an address that
     * fails so the player says it cannot be loaded.
     */
    private fun radioItem(item: MediaItem): MediaItem {
        val url = station(Radio.uuidOf(item.mediaId))?.url ?: "https://radio.invalid/"
        val hls = url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        return withDelivery(item, DeliveryMethod.ORIGINAL, null, "Emisora de radio en directo")
            .buildUpon().setUri(url).setMimeType(if (hls) MimeTypes.APPLICATION_M3U8 else null)
            .setCustomCacheKey(item.mediaId).build()
    }

    private fun withDelivery(item: MediaItem, method: DeliveryMethod, bitrate: Int?, reason: String?): MediaItem {
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
            putString(MediaItems.EXTRA_DELIVERY, method.name)
            if (bitrate != null) putInt(MediaItems.EXTRA_TRANSCODE_BITRATE, bitrate) else remove(MediaItems.EXTRA_TRANSCODE_BITRATE)
            if (reason != null) putString(MediaItems.EXTRA_DELIVERY_REASON, reason) else remove(MediaItems.EXTRA_DELIVERY_REASON)
        }
        return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }

    private suspend fun safeFileInfos(ids: List<String>): Map<String, FileAudioInfo?> = try {
        library.fileInfos(ids)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        emptyMap()
    }

    private fun resolveOne(item: MediaItem, quality: StreamQuality, info: FileAudioInfo?, forceTranscode: Boolean): MediaItem {
        val id = item.mediaId
        val bitrate = quality.bitrate ?: StreamQuality.AAC_320.bitrate!!
        val (method, reason) = StreamDecision.decide(quality, info, forceTranscode)
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
            putString(MediaItems.EXTRA_DELIVERY, method.name)
            if (method == DeliveryMethod.TRANSCODED) putInt(MediaItems.EXTRA_TRANSCODE_BITRATE, bitrate)
            else remove(MediaItems.EXTRA_TRANSCODE_BITRATE)
            if (reason != null) putString(MediaItems.EXTRA_DELIVERY_REASON, reason) else remove(MediaItems.EXTRA_DELIVERY_REASON)
        }
        val metadata = item.mediaMetadata.buildUpon().setExtras(extras).build()
        val builder = item.buildUpon().setMediaMetadata(metadata)
        return if (method == DeliveryMethod.ORIGINAL) {
            builder.setUri(JellyfinUrls.staticStream(id)).setMimeType(null).setCustomCacheKey("orig:$id").build()
        } else {
            val playSession = UUID.randomUUID().toString().replace("-", "")
            builder.setUri(JellyfinUrls.hlsTranscode(id, bitrate, playSession, identity.deviceId))
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .setCustomCacheKey("aac$bitrate:$id")
                .build()
        }
    }

}

/** Pure decision logic (unit tested): original file or server transcode, and why. */
object StreamDecision {
    private val DIRECT_LOSSY_CODECS = setOf("mp3", "aac", "opus", "vorbis")

    fun decide(quality: StreamQuality, info: FileAudioInfo?, forceTranscode: Boolean): Pair<DeliveryMethod, String?> {
        val limit = quality.bitrate ?: StreamQuality.AAC_320.bitrate!!
        val limited = "Calidad limitada (${quality.label})"
        return when {
            forceTranscode -> DeliveryMethod.TRANSCODED to "Formato no compatible con este dispositivo"
            quality == StreamQuality.ORIGINAL -> DeliveryMethod.ORIGINAL to null
            info == null -> DeliveryMethod.TRANSCODED to limited
            AudioQualityFormatter.isLossless(info.codec) != false -> DeliveryMethod.TRANSCODED to limited
            info.bitrate == null || info.bitrate > limit * 1.15 -> DeliveryMethod.TRANSCODED to limited
            info.codec !in DIRECT_LOSSY_CODECS -> DeliveryMethod.TRANSCODED to limited
            else -> DeliveryMethod.ORIGINAL to null
        }
    }
}
