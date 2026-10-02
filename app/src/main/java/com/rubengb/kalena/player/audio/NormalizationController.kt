package com.rubengb.kalena.player.audio

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.rubengb.kalena.data.settings.NormalizationMode
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.MediaItems
import kotlin.math.pow

/**
 * Loudness normalisation using the gain Jellyfin reports for each track
 * (`NormalizationGain`: from REPLAYGAIN_TRACK_GAIN tags or Jellyfin's own LUFS scan, referenced
 * to −18 LUFS) and album (`AlbumNormalizationGain`, Jellyfin 12+).
 *
 * The gain is applied through the player volume, which is exact and aligned with the actual
 * track change. Jellyfin does not provide peak values, so positive gains are NOT applied (that
 * could clip); quieter tracks are left as they are. Files are never modified.
 */
object Normalization {

    fun gainDb(mode: NormalizationMode, song: Song?, albumContinuous: Boolean): Float? {
        song ?: return null
        return when (mode) {
            NormalizationMode.OFF -> null
            NormalizationMode.TRACK -> song.trackGainDb
            NormalizationMode.ALBUM -> song.albumGainDb ?: song.trackGainDb
            NormalizationMode.SMART -> if (albumContinuous) song.albumGainDb ?: song.trackGainDb else song.trackGainDb
        }
    }

    /** Linear volume factor; never above 1 (no boost without peak information). */
    fun linear(gainDb: Float?): Float {
        if (gainDb == null || gainDb >= 0f) return 1f
        return 10.0.pow(gainDb / 20.0).toFloat().coerceIn(0.05f, 1f)
    }

    /** True when the current item is played as part of its album, in order. */
    fun isAlbumContinuous(player: Player, item: MediaItem?): Boolean {
        val context = MediaItems.context(item)
        if (context?.type != ContextType.ALBUM || player.shuffleModeEnabled) return false
        val song = MediaItems.song(item) ?: return false
        val prev = player.previousMediaItemIndex.takeIf { it >= 0 }?.let { MediaItems.song(player.getMediaItemAt(it)) }
        val next = player.nextMediaItemIndex.takeIf { it >= 0 }?.let { MediaItems.song(player.getMediaItemAt(it)) }
        return (prev?.albumId == song.albumId && song.albumId != null) || (next?.albumId == song.albumId && song.albumId != null)
    }
}

/**
 * Combines the normalisation factor and the crossfade envelope into the final player volume,
 * so both features can coexist without overwriting each other.
 */
class VolumeMixer(private val player: Player) {
    var normalization: Float = 1f
        set(value) {
            field = value
            apply()
        }
    var fade: Float = 1f
        set(value) {
            field = value
            apply()
        }

    private fun apply() {
        player.volume = (normalization * fade).coerceIn(0f, 1f)
    }
}
