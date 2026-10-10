package com.rubengb.kalena.lyricsai

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.MainActivity
import com.rubengb.kalena.R
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.data.edit.LyricsSaveResult
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/**
 * The work of [LibraryLyrics]: [MODE_FIND] adds lyrics with times to the songs that have none (and
 * then hands over to the AI); [MODE_AI] prepares word times for those songs, one after another,
 * while charging, and leaves them for review in each song's editor (never saved here).
 */
class LibraryLyricsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app get() = applicationContext as KalenaApp
    private val lib get() = app.container.libraryLyrics

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground("Preparando letras…", null, 0f)

    override suspend fun doWork(): Result {
        if (!lib.enabled) return Result.success()
        return when (inputData.getString(KEY_MODE)) {
            MODE_AI -> syncWithAi()
            else -> find()
        }
    }

    // ------------------------------------------------------------------ 1. Lyrics with times

    private suspend fun find(): Result {
        val c = app.container
        runCatching { setForeground(foreground("Mirando qué canciones no tienen letra…", null, 0f)) }
        // The songs first: if Jellyfin cannot be reached, it is tried again later (not «no permission»).
        val songs = try {
            allSongs()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.retry()
        }
        if (!c.songEditor.permissions().lyrics) {
            lib.update { it.copy(problem = NO_PERMISSION) }
            return Result.failure()
        }
        lib.update { it.copy(order = songs.map { s -> s.id }, problem = null) }
        songs.forEachIndexed { i, song ->
            coroutineContext.ensureActive()
            val entry = lib.data.value.songs[song.id]
            if (entry?.state == SongLyricsState.AI_PENDING && c.lyricsAi.result(song.id) == null) reviewed(song)
            else if (lib.data.value.needsCheck(song.id, System.currentTimeMillis())) check(song)
            if (i % 10 == 0 || i == songs.lastIndex) {
                setProgress(workDataOf(KEY_DONE to i + 1, KEY_TOTAL to songs.size))
                runCatching { setForeground(foreground("Mirando qué canciones no tienen letra…", "${i + 1} de ${songs.size} canciones", (i + 1f) / songs.size)) }
            }
        }
        lib.update { it.copy(lastRun = System.currentTimeMillis()) }
        lib.startAi()
        return Result.success()
    }

    private suspend fun allSongs(): List<Song> {
        val out = ArrayList<Song>()
        var start = 0
        while (true) {
            val page = app.container.library.songsByPlays(start, PAGE)
            out += page
            if (page.size < PAGE) return out
            start += PAGE
        }
    }

    /**
     * What [song] has. Only when it has **no lyrics at all** are LRCLIB's added, and only if they
     * are valid ([LibraryLyricsRules]); lyrics already there are never overwritten. Failures (no
     * connection…) never count as «no lyrics»: the song is tried again next time.
     */
    private suspend fun check(song: Song) {
        val c = app.container
        val now = System.currentTimeMillis()
        val current = try {
            c.lyrics.fromServer(song)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        val found = if (current != null) null else try {
            c.lyrics.findSynced(song)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        } finally {
            // LRCLIB is free and run by volunteers: one song at a time, with a pause.
            delay(LRCLIB_PAUSE_MS)
        }
        when (LibraryLyricsRules.decide(current, found, song.durationMs)) {
            FillDecision.EXACT -> lib.mark(song.id, SongLyricsEntry(SongLyricsState.EXACT, now))
            FillDecision.KEEP -> lib.mark(song.id, SongLyricsEntry(SongLyricsState.HAS_LYRICS, now))
            FillDecision.NOTHING -> lib.mark(song.id, SongLyricsEntry(SongLyricsState.NONE, now))
            FillDecision.FILL -> {
                val lyrics = found!!.copy(source = "Jellyfin")
                when (c.songEditor.saveLyrics(song, lyrics, original = null, keepCopy = false)) {
                    LyricsSaveResult.Saved -> lib.mark(
                        song.id,
                        SongLyricsEntry(if (lyrics.sync == LyricsSync.WORD) SongLyricsState.EXACT else SongLyricsState.FILLED, now, title = song.title, added = true),
                    )
                    // A lyrics file next to the song wins over what is saved in Jellyfin: it has lyrics.
                    LyricsSaveResult.Shadowed -> lib.mark(song.id, SongLyricsEntry(SongLyricsState.HAS_LYRICS, now))
                    is LyricsSaveResult.Failed -> Unit
                }
            }
        }
    }

    /** The AI result of [song] was applied or discarded in its editor: what it has now. */
    private suspend fun reviewed(song: Song) {
        val current = try {
            app.container.lyrics.fromServer(song)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        val state = if (current?.sync == LyricsSync.WORD) SongLyricsState.EXACT else SongLyricsState.AI_DONE
        lib.mark(song.id, SongLyricsEntry(state, System.currentTimeMillis(), title = song.title, added = true))
    }

    // ------------------------------------------------------------------ 2. Word by word (AI)

    private suspend fun syncWithAi(): Result {
        if (!lib.useAi) return Result.success()
        val c = app.container
        val started = System.currentTimeMillis()
        val left = lib.aiTimeLeft(started)
        if (left <= 0) {
            lib.startAi(lib.aiWindowReopensIn(started))
            return Result.success()
        }
        val deadline = started + left
        val status = MutableStateFlow<Pair<String?, Float>>(null to 0f)
        var title = ""
        runCatching { setForeground(foreground("Karaoke palabra a palabra", null, 0f)) }
        return coroutineScope {
            // The notification and Settings follow the song being done (at most once a second).
            val reporter = launch {
                var last: Triple<String, String?, Float>? = null
                while (isActive) {
                    val now = Triple(title, status.value.first, status.value.second)
                    if (now != last && title.isNotEmpty()) {
                        last = now
                        setProgress(workDataOf(KEY_TITLE to now.first, KEY_STAGE to now.second, KEY_PROGRESS to now.third))
                        runCatching { setForeground(foreground("Karaoke palabra a palabra: «${now.first}»", LyricsAi.stageText(now.second), now.third)) }
                    }
                    delay(1_000)
                }
            }
            for (id in lib.data.value.forAi()) {
                if (System.currentTimeMillis() >= deadline) {
                    // Android's daily limit for background work: it goes on tomorrow.
                    lib.startAi(lib.aiWindowReopensIn(System.currentTimeMillis()))
                    break
                }
                waitForSongEditorAi()
                // A result or a sync started from the song's editor is never replaced.
                if (c.lyricsAi.result(id) != null || c.lyricsAi.request(id) != null) continue
                val song = runCatching { c.library.songsByIds(listOf(id)).firstOrNull() }.getOrNull() ?: continue
                val now = System.currentTimeMillis()
                val current = try {
                    c.lyrics.fromServer(song)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    continue
                }
                // Changed since Kalena filled it (edited by hand, removed with «Recuperar original»…):
                // left as the user wants it.
                if (current == null || current.sync != LyricsSync.LINE) {
                    val state = if (current?.sync == LyricsSync.WORD) SongLyricsState.EXACT else SongLyricsState.HAS_LYRICS
                    lib.mark(id, SongLyricsEntry(state, now, title = song.title, added = true))
                    continue
                }
                title = song.title
                status.value = null to 0f
                val songStart = System.currentTimeMillis()
                val result = try {
                    AiSongSync(app).run(id, current.lines, status)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Not this one (no memory, an odd file…): marked so it is not tried every night.
                    lib.mark(id, SongLyricsEntry(SongLyricsState.AI_DONE, now, title = song.title, added = true))
                    null
                } finally {
                    lib.aiUsed(System.currentTimeMillis(), System.currentTimeMillis() - songStart)
                }
                if (result == null) continue
                if (result.timedLines > 0) {
                    // Not saved: it waits in the song's editor, marked as prepared here and with the
                    // lyrics it was made from, to be reviewed and applied (or discarded).
                    c.lyricsAi.saveResult(result.copy(fromLibrary = true, base = LrcWriter.write(current)))
                    lib.mark(id, SongLyricsEntry(SongLyricsState.AI_PENDING, System.currentTimeMillis(), result.timedLines, result.totalLines, song.title, added = true))
                } else {
                    lib.mark(id, SongLyricsEntry(SongLyricsState.AI_DONE, System.currentTimeMillis(), 0, result.totalLines, song.title, added = true))
                }
            }
            reporter.cancel()
            Result.success()
        }
    }

    /** The AI of a song's editor goes first (two at a time do not fit in a phone's memory). */
    private suspend fun waitForSongEditorAi() {
        val wm = WorkManager.getInstance(applicationContext)
        while (wm.getWorkInfosByTag(LyricsAi.TAG).get().any { it.state == WorkInfo.State.RUNNING }) delay(30_000)
    }

    // ------------------------------------------------------------------ Notification

    private fun foreground(title: String, text: String?, progress: Float): ForegroundInfo {
        val manager = NotificationManagerCompat.from(applicationContext)
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Karaoke para toda la biblioteca", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Progreso al preparar el karaoke de todas tus canciones."
                },
            )
        }
        val open = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(com.rubengb.kalena.ui.components.KalenaLogoColor.toArgb())
            .setContentTitle(title)
            .apply { text?.let { setContentText(it) } }
            .setProgress(100, (progress * 100).toInt().coerceIn(0, 100), progress <= 0f)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(NOTIFICATION_ID, notification)
    }

    companion object {
        const val KEY_MODE = "modo"
        const val MODE_FIND = "buscar"
        const val MODE_AI = "ia"
        const val KEY_DONE = "hechas"
        const val KEY_TOTAL = "total"
        const val KEY_TITLE = "titulo"
        const val KEY_STAGE = "etapa"
        const val KEY_PROGRESS = "progreso"
        const val NO_PERMISSION = "permiso"
        private const val PAGE = 500
        private const val LRCLIB_PAUSE_MS = 400L
        private const val CHANNEL = "library_lyrics"
        private const val NOTIFICATION_ID = 4311
    }
}
