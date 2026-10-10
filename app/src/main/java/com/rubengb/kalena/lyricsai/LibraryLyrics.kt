package com.rubengb.kalena.lyricsai

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.TimeUnit

/** Where «Karaoke para toda la biblioteca» is now. */
sealed interface LibraryLyricsRun {
    data object Idle : LibraryLyricsRun
    /** Looking for lyrics with times ([done] of [total] songs). */
    data class Finding(val done: Int, val total: Int) : LibraryLyricsRun
    /** Waiting for the charger (and Wi-Fi) to go on with the AI. */
    data object WaitingCharger : LibraryLyricsRun
    /** The AI on [title] ([stage] as in [LyricsAi.stageText]). */
    data class Syncing(val title: String, val stage: String?, val progress: Float) : LibraryLyricsRun
}

/**
 * «Karaoke para toda la biblioteca»: lyrics for the songs that have none, without going one by one.
 *
 * 1. **Songs without lyrics** (minutes): each one gets LRCLIB's lyrics with times, if they are
 *    valid ([LibraryLyricsRules]), saved in Jellyfin so every device and app has them. «Recuperar
 *    original» leaves it without lyrics again. Songs that already have lyrics are never touched.
 * 2. **Word by word with the AI** (optional, slow): only on the songs filled in step 1, only with
 *    the phone charging and on Wi-Fi, the most played first. The result is **not saved**: it waits
 *    in the song's editor (Editar → Letra) to be reviewed, applied and saved, or discarded.
 *
 * New songs are looked at once a day while charging.
 */
class LibraryLyrics(private val context: Context, private val json: Json) {
    private val dir = File(context.filesDir, "letras-biblioteca")
    private val file = File(dir, "estado.json")
    private val prefs = context.getSharedPreferences("library_lyrics", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _data = MutableStateFlow(load())
    val data: StateFlow<LibraryLyricsData> = _data.asStateFlow()

    /** Turned on from Settings: the daily look at new songs keeps going. */
    val enabled: Boolean get() = prefs.getBoolean(KEY_ENABLED, false)

    /** «Palabra a palabra con IA» (while charging and on Wi-Fi). */
    var useAi: Boolean
        get() = prefs.getBoolean(KEY_AI, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AI, value).apply()
            if (enabled) {
                if (value) startAi() else WorkManager.getInstance(context).cancelUniqueWork(WORK_AI)
            }
        }

    private fun load(): LibraryLyricsData =
        runCatching { json.decodeFromString(LibraryLyricsData.serializer(), file.readText()) }.getOrDefault(LibraryLyricsData())

    internal fun update(change: (LibraryLyricsData) -> LibraryLyricsData) = synchronized(lock) {
        val next = change(_data.value)
        _data.value = next
        dir.mkdirs()
        val tmp = File(dir, "estado.json.tmp")
        tmp.writeText(json.encodeToString(LibraryLyricsData.serializer(), next))
        tmp.renameTo(file)
    }

    internal fun mark(songId: String, entry: SongLyricsEntry) = update { it.copy(songs = it.songs + (songId to entry)) }

    /** Starts now (looking for lyrics with times), and every day while charging from then on. */
    fun start() {
        prefs.edit().putBoolean(KEY_ENABLED, true).apply()
        val wm = WorkManager.getInstance(context)
        val now = OneTimeWorkRequestBuilder<LibraryLyricsWorker>()
            .setInputData(workDataOf(LibraryLyricsWorker.KEY_MODE to LibraryLyricsWorker.MODE_FIND))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(TAG)
            .build()
        wm.enqueueUniqueWork(WORK_FIND, ExistingWorkPolicy.KEEP, now)
        val daily = PeriodicWorkRequestBuilder<LibraryLyricsWorker>(1, TimeUnit.DAYS)
            .setInputData(workDataOf(LibraryLyricsWorker.KEY_MODE to LibraryLyricsWorker.MODE_FIND))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresCharging(true).build())
            .addTag(TAG)
            .build()
        wm.enqueueUniquePeriodicWork(WORK_DAILY, ExistingPeriodicWorkPolicy.KEEP, daily)
    }

    /** The AI on the songs with lines, only while charging and on Wi-Fi (it waits for both). */
    internal fun startAi(delayMs: Long = 0L) {
        if (!enabled || !useAi) return
        val request = OneTimeWorkRequestBuilder<LibraryLyricsWorker>()
            .setInputData(workDataOf(LibraryLyricsWorker.KEY_MODE to LibraryLyricsWorker.MODE_AI))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresCharging(true).build())
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .addTag(TAG)
            .addTag(TAG_AI)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_AI, if (delayMs > 0) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    /** Stops everything (what was saved in Jellyfin stays). */
    fun stop() {
        prefs.edit().putBoolean(KEY_ENABLED, false).apply()
        val wm = WorkManager.getInstance(context)
        listOf(WORK_FIND, WORK_DAILY, WORK_AI).forEach { wm.cancelUniqueWork(it) }
    }

    /** What it is doing now. */
    fun run(): Flow<LibraryLyricsRun> =
        WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG).map { infos ->
            val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
            val aiWaiting = infos.any { it.tags.contains(TAG_AI) && it.state == WorkInfo.State.ENQUEUED }
            when {
                running != null -> {
                    val p = running.progress
                    val title = p.getString(LibraryLyricsWorker.KEY_TITLE)
                    if (title != null) LibraryLyricsRun.Syncing(title, p.getString(LibraryLyricsWorker.KEY_STAGE), p.getFloat(LibraryLyricsWorker.KEY_PROGRESS, 0f))
                    else LibraryLyricsRun.Finding(p.getInt(LibraryLyricsWorker.KEY_DONE, 0), p.getInt(LibraryLyricsWorker.KEY_TOTAL, 0))
                }
                aiWaiting && enabled && useAi -> LibraryLyricsRun.WaitingCharger
                else -> LibraryLyricsRun.Idle
            }
        }

    // ---- Time the AI runs (Android 15 gives an app's background work at most 6 h a day).

    /** Milliseconds the AI may still run in this 24 h window. */
    internal fun aiTimeLeft(now: Long): Long {
        val start = prefs.getLong(KEY_WINDOW_START, 0L)
        if (now - start >= DAY_MS) return AI_DAILY_MS
        return AI_DAILY_MS - prefs.getLong(KEY_WINDOW_USED, 0L)
    }

    /** When the window opens again. */
    internal fun aiWindowReopensIn(now: Long): Long = (prefs.getLong(KEY_WINDOW_START, 0L) + DAY_MS - now).coerceAtLeast(60_000L)

    internal fun aiUsed(now: Long, ms: Long) {
        var start = prefs.getLong(KEY_WINDOW_START, 0L)
        var used = prefs.getLong(KEY_WINDOW_USED, 0L)
        if (now - start >= DAY_MS) {
            start = now - ms
            used = 0L
        }
        prefs.edit().putLong(KEY_WINDOW_START, start).putLong(KEY_WINDOW_USED, used + ms).apply()
    }

    companion object {
        const val TAG = "library-lyrics"
        const val TAG_AI = "library-lyrics-ai"
        private const val WORK_FIND = "letras-biblioteca"
        private const val WORK_DAILY = "letras-biblioteca-diario"
        private const val WORK_AI = "letras-biblioteca-ia"
        private const val KEY_ENABLED = "activado"
        private const val KEY_AI = "ia"
        private const val KEY_WINDOW_START = "ia_ventana"
        private const val KEY_WINDOW_USED = "ia_usado"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        /** Below Android's 6 h, with room for the song that is half done. */
        const val AI_DAILY_MS = 5L * 60 * 60 * 1000
    }
}
