package com.rubengb.kalena.player.scrobble

import com.rubengb.kalena.core.AppException
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.time.Instant

/**
 * Listens Jellyfin could not be told about (3.19.15, Rubén 28-dic, «Kalena fuera de casa»): heard
 * without connection, they reached Kalena's own history but never Jellyfin's play counts, which order
 * an artist's songs. Kept on the phone, each with its account and when it was heard, and sent when
 * Jellyfin is back: «played» with a date adds one play and puts that date (Jellyfin's
 * `BaseItem.MarkPlayed`).
 */
class PendingPlays(
    private val file: File,
    private val json: Json,
    private val api: JellyfinApi,
    private val userId: () -> String?,
    /** When the listens were last reset («Reiniciar reproducciones»): the older ones are forgotten. */
    private val resetMark: suspend () -> Long? = { null },
) {
    @Serializable
    data class Play(
        val id: String,
        val t: Long,
        val user: String,
        /** The answer was lost on the way: Jellyfin may have counted it already, so it is asked first. */
        val unsure: Boolean = false,
    )

    private val serializer = ListSerializer(Play.serializer())
    /** The file. */
    private val lock = Mutex()
    /** One sending at a time: two at once would count the same listen twice. */
    private val sending = Mutex()
    private var loaded: List<Play>? = null

    suspend fun all(): List<Play> = lock.withLock { read() }

    suspend fun add(songId: String, at: Long, unsure: Boolean) {
        val user = userId() ?: return
        lock.withLock { write((read() + Play(songId, at, user, unsure)).takeLast(MAX)) }
    }

    /** Sends what is waiting for this account, the oldest first; stops when Jellyfin cannot be reached. */
    suspend fun flush() {
        if (!sending.tryLock()) return
        try {
            val user = userId() ?: return
            val waiting = all().filter { it.user == user }
            if (waiting.isEmpty()) return
            val reset = resetMark()
            var failed = 0
            for (play in waiting) {
                // Trouble of the server, not of one song: enough for now.
                if (failed >= 3) return
                when (if (reset != null && play.t <= reset) Sent.YES else send(play)) {
                    Sent.YES, Sent.REFUSED -> replace(play, null)
                    // Only this song's trouble: it does not hold up the others. Jellyfin may have
                    // counted it before failing (an add-on of its own): asked first the next time.
                    Sent.FAILED -> {
                        failed++
                        replace(play, play.copy(unsure = true))
                    }
                    Sent.NOT_ASKED -> failed++
                    Sent.NO -> return
                    Sent.UNSURE -> {
                        replace(play, play.copy(unsure = true))
                        return
                    }
                }
            }
        } finally {
            sending.unlock()
        }
    }

    private suspend fun send(play: Play): Sent {
        var last: Long? = null
        val asked = attempt {
            last = api.item(play.id, play.user).userData?.lastPlayedDate?.let(::epochMs)
            200
        }
        when (asked) {
            Sent.YES -> Unit
            // Only a question was lost, not the listen.
            Sent.UNSURE -> return Sent.NO
            Sent.FAILED -> return Sent.NOT_ASKED
            else -> return asked
        }
        if (play.unsure && last.let { it != null && it >= play.t - SAME_LISTEN_MS }) return Sent.YES
        // Heard again since, on another device: Jellyfin keeps the date it is given, so the later one.
        val date = Instant.ofEpochMilli(maxOf(play.t, last ?: 0L)).toString()
        return attempt { api.markPlayed(play.id, play.user, date).code() }
    }

    private suspend fun replace(old: Play, new: Play?) = lock.withLock {
        val now = read().toMutableList()
        val at = now.indexOf(old)
        if (at < 0) return@withLock
        if (new == null) now.removeAt(at) else now[at] = new
        write(now)
    }

    private suspend fun read(): List<Play> = loaded ?: withContext(Dispatchers.IO) {
        try {
            if (file.exists()) json.decodeFromString(serializer, file.readText()) else emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }.also { loaded = it }

    private suspend fun write(plays: List<Play>) {
        loaded = plays
        withContext(Dispatchers.IO) {
            try {
                file.parentFile?.mkdirs()
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(json.encodeToString(serializer, plays))
                tmp.renameTo(file)
            } catch (_: IOException) {
                // Still in memory: sent if Kalena stays open.
            }
        }
    }

    enum class Sent { YES, NO, FAILED, NOT_ASKED, UNSURE, REFUSED }

    companion object {
        private const val MAX = 5_000
        /** Jellyfin puts its own clock on a listen, and it is counted a moment after it was heard. */
        private const val SAME_LISTEN_MS = 60_000L

        /** What came of a request that answers with an HTTP code. */
        suspend fun attempt(request: suspend () -> Int): Sent = try {
            answer(request())
        } catch (e: CancellationException) {
            throw e
        } catch (e: retrofit2.HttpException) {
            answer(e.code())
        } catch (e: Exception) {
            if (neverSent(e)) Sent.NO else Sent.UNSURE
        }

        private fun answer(code: Int): Sent = when (code) {
            in 200..299 -> Sent.YES
            // Not now (session expired, too busy, Jellyfin starting): another time.
            401, 408, 429, 503 -> Sent.NO
            // A proxy in front of Jellyfin that got no answer from it.
            502, 504 -> Sent.UNSURE
            // The song is no longer there.
            400, 404, 410 -> Sent.REFUSED
            else -> Sent.FAILED
        }

        private fun neverSent(e: Throwable): Boolean = generateSequence(e) { it.cause }.any {
            it is AppException || it is ConnectException || it is UnknownHostException || it is NoRouteToHostException
        }

        fun epochMs(date: String): Long? = try {
            Instant.parse(if (date.endsWith("Z") || date.contains('+')) date else date + "Z").toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }
}
