package com.rubengb.kalena.lyricsai

import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import kotlinx.serialization.Serializable

/** What a song of the library has, for «Karaoke para toda la biblioteca». */
@Serializable
enum class SongLyricsState {
    /** Word by word already in Jellyfin (from anywhere: the editor, another app…). */
    EXACT,
    /** It already had lyrics (with or without times): never touched. */
    HAS_LYRICS,
    /** It had none: Kalena added the lyrics with line times from LRCLIB. Waiting for the AI. */
    FILLED,
    /** The AI prepared word times for it: waiting in the song's editor to be reviewed (not saved). */
    AI_PENDING,
    /** The AI went through it: the result was reviewed or discarded, or it found nothing sure. */
    AI_DONE,
    /** No lyrics anywhere (LRCLIB is asked again after a while). */
    NONE,
}

/** [added]: Kalena added its lyrics (it had none). */
@Serializable
data class SongLyricsEntry(
    val state: SongLyricsState,
    val at: Long,
    val timed: Int = 0,
    val total: Int = 0,
    val title: String? = null,
    val added: Boolean = false,
)

/** What is known of the library (kept on the device). [order]: song ids, the most played first. */
@Serializable
data class LibraryLyricsData(
    val songs: Map<String, SongLyricsEntry> = emptyMap(),
    val order: List<String> = emptyList(),
    val lastRun: Long = 0L,
    /** Why it cannot go on ([LibraryLyricsWorker.NO_PERMISSION]), shown in Settings. */
    val problem: String? = null,
) {
    /**
     * [added]: songs Kalena added lyrics to (whatever happened next). [pending]: AI results waiting
     * for review. [untouched]: they already had lyrics. [without]: no lyrics found.
     */
    data class Summary(val total: Int, val added: Int, val pending: Int, val untouched: Int, val without: Int, val checked: Int)

    fun summary(): Summary {
        val known = order.mapNotNull { songs[it] }
        return Summary(
            total = order.size,
            added = known.count { it.added },
            pending = known.count { it.state == SongLyricsState.AI_PENDING },
            untouched = known.count { !it.added && (it.state == SongLyricsState.EXACT || it.state == SongLyricsState.HAS_LYRICS) },
            without = known.count { it.state == SongLyricsState.NONE },
            checked = known.size,
        )
    }

    /** The next songs for the AI: only those Kalena filled itself, the most played first. */
    fun forAi(): List<String> = order.filter { songs[it]?.state == SongLyricsState.FILLED }

    /** Songs with an AI result waiting for review, the most played first. */
    fun pending(): List<String> = order.filter { songs[it]?.state == SongLyricsState.AI_PENDING }

    /** Whether [id] has to be looked at again (new, or nothing found a while ago). */
    fun needsCheck(id: String, now: Long): Boolean {
        val e = songs[id] ?: return true
        return e.state == SongLyricsState.NONE && now - e.at > RECHECK_MS
    }

    companion object {
        /** LRCLIB grows every day: songs without lyrics are looked for again after this. */
        const val RECHECK_MS = 30L * 24 * 60 * 60 * 1000
    }
}

/** What to do with a song, from the lyrics it has now and what LRCLIB offers. */
enum class FillDecision {
    /** Word by word already: nothing to do. */
    EXACT,
    /** It has lyrics: never overwritten. */
    KEEP,
    /** No lyrics, and LRCLIB has valid lyrics with times: add them. */
    FILL,
    /** No lyrics, and nothing valid in LRCLIB. */
    NOTHING,
}

object LibraryLyricsRules {
    /** Fewer lines with times than this is not a usable sync. */
    const val MIN_TIMED_LINES = 3
    /** A time this far past the end of the song means another version of it. */
    const val END_SLACK_MS = 2_000L

    /** [current]: what the song has in Jellyfin now (null: no lyrics). [found]: LRCLIB's candidate. */
    fun decide(current: Lyrics?, found: Lyrics?, durationMs: Long): FillDecision = when {
        current?.sync == LyricsSync.WORD -> FillDecision.EXACT
        current != null -> FillDecision.KEEP
        found != null && usable(found, durationMs) -> FillDecision.FILL
        else -> FillDecision.NOTHING
    }

    /**
     * Whether lyrics from LRCLIB can be saved as a sync: with times on enough lines with text, none
     * negative or past the end of the song, not all at the same instant, and word times (if any)
     * inside the song and not ending before they start.
     */
    fun usable(lyrics: Lyrics, durationMs: Long): Boolean {
        if (lyrics.sync == LyricsSync.NONE) return false
        val starts = lyrics.lines.filter { it.text.isNotBlank() }.mapNotNull { it.startMs }
        if (starts.size < MIN_TIMED_LINES || starts.distinct().size < 2) return false
        val limit = if (durationMs > 0) durationMs + END_SLACK_MS else Long.MAX_VALUE
        if (starts.any { it < 0 || it > limit }) return false
        return lyrics.lines.flatMap { it.cues }.all { c -> c.startMs in 0..limit && (c.endMs == null || c.endMs >= c.startMs) }
    }
}
