package com.rubengb.kalena.data.recap

import com.rubengb.kalena.domain.model.ArtworkRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * Kalena's own listening history, the source of Kalena Recap: one entry per song listened to,
 * with when it started and for how long it was heard. Kept per month on this device
 * (`files/listening/yyyy-MM.json`) and shared with the user's other devices through their
 * Jellyfin account ([ListeningLogSync]). Only what is needed for the yearly summary is stored.
 */
class ListeningLog(
    private val dir: File,
    private val json: Json,
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {

    /** One listen. Short field names: a year of listening has to stay small. */
    @Serializable
    data class Play(
        /** Start, epoch milliseconds. */
        val t: Long,
        /** Song id. */
        val id: String,
        val title: String,
        val artists: List<String>,
        /** Id of the main artist (for its picture). */
        val artistId: String? = null,
        val album: String? = null,
        val albumId: String? = null,
        val year: Int? = null,
        val art: ArtworkRef? = null,
        /** Milliseconds actually heard. */
        val ms: Long,
        /** Song length. */
        val dur: Long,
    )

    private val mutex = Mutex()
    private val serializer = ListSerializer(Play.serializer())

    fun monthOf(play: Play): YearMonth = YearMonth.from(Instant.ofEpochMilli(play.t).atZone(zone()))

    /** Adds a listen (ignored when too short to count as one). Returns its month. */
    suspend fun record(play: Play): YearMonth? = withContext(Dispatchers.IO) {
        if (play.ms < MIN_HEARD_MS) return@withContext null
        val month = monthOf(play)
        mutex.withLock { write(month, read(month) + play) }
        month
    }

    /** This device's listens of [month]. */
    suspend fun month(month: YearMonth): List<Play> = withContext(Dispatchers.IO) { mutex.withLock { read(month) } }

    /** This device's listens of [year]. */
    suspend fun year(year: Int): List<Play> = withContext(Dispatchers.IO) {
        mutex.withLock { (1..12).flatMap { read(YearMonth.of(year, it)) } }
    }

    /**
     * Forgets every listen of this device that started before [t] (epoch ms): «Reiniciar
     * reproducciones». Months left empty are deleted; the rest written again only if they change.
     */
    suspend fun clearBefore(t: Long) = withContext(Dispatchers.IO) {
        mutex.withLock {
            dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().forEach { f ->
                val month = runCatching { YearMonth.parse(f.name.removeSuffix(".json")) }.getOrNull() ?: return@forEach
                val plays = read(month)
                val kept = plays.filter { it.t >= t }
                when {
                    kept.isEmpty() -> f.delete()
                    kept.size != plays.size -> write(month, kept)
                }
            }
        }
    }

    private fun file(month: YearMonth) = File(dir, "$month.json")

    private fun read(month: YearMonth): List<Play> = try {
        val f = file(month)
        if (f.exists()) json.decodeFromString(serializer, f.readText()) else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    private fun write(month: YearMonth, plays: List<Play>) {
        dir.mkdirs()
        // Written to a temporary file first so a crash never leaves half a month.
        val tmp = File(dir, "$month.json.tmp")
        tmp.writeText(json.encodeToString(serializer, plays))
        tmp.renameTo(file(month))
    }

    companion object {
        /** Shorter than this is a skip, not a listen. */
        const val MIN_HEARD_MS = 10_000L

        /** Share of the song that makes it a listen (Jorge, 8-dic: 90 %). */
        const val LISTEN_SHARE = 0.9

        /**
         * Whether [heardMs] of a song [durationMs] long is a listen: 90 % of it, or [MIN_HEARD_MS]
         * when the length is unknown.
         */
        fun counts(heardMs: Long, durationMs: Long): Boolean =
            if (durationMs > 0) heardMs >= (durationMs * LISTEN_SHARE).toLong() else heardMs >= MIN_HEARD_MS
    }
}
