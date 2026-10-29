package com.rubengb.kalena.data.radio

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import com.rubengb.kalena.player.MediaItems

/**
 * «Now playing» of a radio station: what the station itself says is on (ICY «StreamTitle» in
 * MP3/AAC streams, ID3 in HLS ones). Not every station sends it; then only its name is shown.
 */
object RadioLive {
    /** In the item's extras: what is on now, as the station writes it («Artista - Canción»). */
    const val EXTRA_LIVE_TITLE = "sonora.live_title"

    /** The text the station sends, or "" when it sends an empty one (ads, news), null if none. */
    fun titleOf(metadata: Metadata): String? {
        var title: String? = null
        var artist: String? = null
        for (i in 0 until metadata.length()) {
            when (val entry = metadata.get(i)) {
                is IcyInfo -> entry.title?.let { title = it.trim() }
                is TextInformationFrame -> when (entry.id) {
                    "TIT2" -> title = entry.values.firstOrNull()?.trim()
                    "TPE1" -> artist = entry.values.firstOrNull()?.trim()
                }
            }
        }
        val t = title ?: return null
        return if (!artist.isNullOrBlank() && t.isNotBlank()) "$artist - $t" else clean(t)
    }

    /** Some stations send their own name, a web address or «-» instead of a song: shown as nothing. */
    private fun clean(text: String): String {
        val t = text.trim().trim('-', ' ', '|')
        return if (t.length < 2 || t.startsWith("http", ignoreCase = true)) "" else t
    }

    /** What is on now, in the item's extras (null: nothing said). */
    fun liveTitle(item: MediaItem?): String? =
        item?.mediaMetadata?.extras?.getString(EXTRA_LIVE_TITLE)?.takeIf { it.isNotBlank() }

    /**
     * The same item with [live] shown: in Kalena's player, the notification, the lock screen and
     * Android Auto. The address is kept, so the sound is not touched. Null if nothing changes.
     */
    fun withLiveTitle(item: MediaItem, live: String): MediaItem? {
        if ((liveTitle(item) ?: "") == live) return null
        val station = MediaItems.song(item)?.title ?: return null
        val extras = Bundle(item.mediaMetadata.extras ?: Bundle()).apply {
            if (live.isBlank()) remove(EXTRA_LIVE_TITLE) else putString(EXTRA_LIVE_TITLE, live)
        }
        val (artist, song) = split(live)
        val meta = item.mediaMetadata.buildUpon()
            .setTitle(if (live.isBlank()) station else song)
            .setDisplayTitle(if (live.isBlank()) station else song)
            .setArtist(if (live.isBlank()) Radio.LIVE else listOfNotNull(artist, station).joinToString(" · "))
            .setSubtitle(if (live.isBlank()) Radio.LIVE else listOfNotNull(artist, station).joinToString(" · "))
            .setExtras(extras)
            .build()
        return item.buildUpon().setMediaMetadata(meta).build()
    }

    /** «Artista - Canción» in its two parts (artist null when it does not come that way). */
    fun split(live: String): Pair<String?, String> {
        val i = live.indexOf(" - ")
        return if (i <= 0) null to tidy(live) else tidy(live.substring(0, i).trim()) to tidy(live.substring(i + 3).trim())
    }

    /**
     * A comma stuck between two words gets its space («Quevedo,Elvis Crespo» → «Quevedo, Elvis
     * Crespo»: Jorge's review of 2.46.0, point 8). Between digits («1,2,3», «2,5») it stays.
     */
    fun tidy(text: String): String = STUCK_COMMA.replace(text, ", ")

    private val STUCK_COMMA = Regex("""(?<=\p{L}),(?=\p{L})""")
}
