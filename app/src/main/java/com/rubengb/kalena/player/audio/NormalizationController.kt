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

    /** Galaxy's carousel (Jorge's review of 2.46.0, point 10): lower while a cover is dragged. */
    var dip: Float = 1f
        set(value) {
            field = value.coerceIn(CarouselDip.FLOOR, 1f)
            apply()
        }

    private fun apply() {
        player.volume = (normalization * fade * dip).coerceIn(0f, 1f)
    }
}

/**
 * Galaxy's carousel (Jorge's review of 2.46.0, point 10): while the cover is dragged towards the
 * next or previous song, the one playing goes down with the finger, to [FLOOR] with the cover
 * dragged a whole width; let go, it comes back. Only the volume of Kalena's own player, never the
 * phone's nor another device's.
 */
object CarouselDip {
    /** The lowest it goes (20 %). */
    const val FLOOR = 0.2f
    /** How often the screen sends it while dragging (about 20 a second). */
    const val SEND_EVERY_MS = 50L
    /** Back up when let go, in this long. */
    const val RISE_MS = 350L
    /** With no word from the screen for this long (Kalena closed mid-drag), it comes back by itself. */
    const val WATCHDOG_MS = 2_000L

    /** The level for a cover dragged [offset] pixels of [width]. */
    fun level(offset: Float, width: Float): Float {
        if (width <= 0f) return 1f
        val share = (kotlin.math.abs(offset) / width).coerceIn(0f, 1f)
        return 1f - (1f - FLOOR) * share
    }
}
