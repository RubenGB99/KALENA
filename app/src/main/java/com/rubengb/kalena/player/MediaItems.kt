package com.rubengb.kalena.player

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.domain.model.StreamDelivery

/**
 * Conversion between domain [Song]s and Media3 [MediaItem]s. The full song is carried as JSON in
 * the metadata extras so that any component (UI, notification, Android Auto, persistence) can
 * recover it without another server round-trip.
 */
object MediaItems {
    const val EXTRA_SONG = "sonora.song"
    const val EXTRA_CONTEXT = "sonora.context"
    const val EXTRA_DELIVERY = "sonora.delivery"
    const val EXTRA_TRANSCODE_BITRATE = "sonora.transcode_bitrate"
    const val EXTRA_DELIVERY_REASON = "sonora.delivery_reason"

    private val json = JellyfinJson.instance

    /** Item without playback URI; the session resolves it ([StreamResolver]). */
    fun fromSong(song: Song, context: PlaybackContext? = null): MediaItem {
        val extras = Bundle().apply {
            putString(EXTRA_SONG, json.encodeToString(Song.serializer(), song))
            context?.let { putString(EXTRA_CONTEXT, json.encodeToString(PlaybackContext.serializer(), it)) }
        }
        return MediaItem.Builder()
            .setMediaId(song.id)
            .setMediaMetadata(metadataFor(song, extras))
            .build()
    }

    fun metadataFor(song: Song, extras: Bundle): MediaMetadata = MediaMetadata.Builder()
        .setTitle(song.title)
        .setDisplayTitle(song.title)
        .setArtist(song.artistLine)
        .setSubtitle(song.artistLine)
        .setAlbumTitle(song.album)
        .setAlbumArtist(song.albumArtist)
        .setTrackNumber(song.trackNumber)
        .setDiscNumber(song.discNumber)
        .setReleaseYear(song.year)
        .setArtworkUri(song.artwork?.let { ArtworkProvider.uriFor(it) })
        .setIsBrowsable(false)
        .setIsPlayable(true)
        .setMediaType(if (com.rubengb.kalena.data.radio.Radio.isRadio(song.id)) MediaMetadata.MEDIA_TYPE_RADIO_STATION else MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(extras)
        .build()

    fun song(item: MediaItem?): Song? {
        val text = item?.mediaMetadata?.extras?.getString(EXTRA_SONG) ?: return null
        return try {
            json.decodeFromString(Song.serializer(), text)
        } catch (_: Exception) {
            null
        }
    }

    fun context(item: MediaItem?): PlaybackContext? {
        val text = item?.mediaMetadata?.extras?.getString(EXTRA_CONTEXT) ?: return null
        return try {
            json.decodeFromString(PlaybackContext.serializer(), text)
        } catch (_: Exception) {
            null
        }
    }

    fun delivery(item: MediaItem?): StreamDelivery? {
        val extras = item?.mediaMetadata?.extras ?: return null
        val method = extras.getString(EXTRA_DELIVERY) ?: return null
        return StreamDelivery(
            method = if (method == DeliveryMethod.TRANSCODED.name) DeliveryMethod.TRANSCODED else DeliveryMethod.ORIGINAL,
            transcodeBitrate = extras.getInt(EXTRA_TRANSCODE_BITRATE, 0).takeIf { it > 0 },
            reason = extras.getString(EXTRA_DELIVERY_REASON),
        )
    }

    /**
     * [item] with [fresh] (the same song as Jellyfin has it now: name, album, artists, cover) in
     * place of the copy it was queued with; its stream stays the same, so it plays on untouched.
     */
    fun withSong(item: MediaItem, fresh: Song): MediaItem {
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
            putString(EXTRA_SONG, json.encodeToString(Song.serializer(), fresh))
        }
        return item.buildUpon().setMediaMetadata(metadataFor(fresh, extras)).build()
    }

    /** Whether Jellyfin's [fresh] copy of [old] shows anything different (what the screens show of it). */
    fun changed(old: Song, fresh: Song): Boolean =
        old.title != fresh.title || old.album != fresh.album || old.albumId != fresh.albumId ||
            old.artists != fresh.artists || old.albumArtist != fresh.albumArtist || old.artwork != fresh.artwork ||
            old.year != fresh.year

    /** Returns a copy of [item]'s metadata with the favourite flag of the embedded song updated. */
    fun withFavorite(item: MediaItem, favorite: Boolean): MediaItem {
        val song = song(item) ?: return item
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
            putString(EXTRA_SONG, json.encodeToString(Song.serializer(), song.copy(isFavorite = favorite)))
        }
        return item.buildUpon().setMediaMetadata(item.mediaMetadata.buildUpon().setExtras(extras).build()).build()
    }
}
