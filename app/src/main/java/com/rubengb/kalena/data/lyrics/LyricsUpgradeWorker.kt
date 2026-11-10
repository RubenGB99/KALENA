package com.rubengb.kalena.data.lyrics

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rubengb.kalena.KalenaApp
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * The work of [LyricsUpgrade]: on Wi-Fi with battery not low, a few minutes at a time (Android
 * stops a background work at 10), each turn handing over to the next until every song is done.
 * Then once a day, for the songs added to the library since.
 */
class LyricsUpgradeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as KalenaApp).container
        val upgrade = container.lyricsUpgrade
        upgrade.load()
        val s = upgrade.status.value
        if (!s.started || s.paused) return Result.success()
        if (container.sessionManager.activeSession() == null) return Result.success()
        val settings = container.settings.settings.first()
        if (!settings.onlineLyrics || !settings.saveOnlineLyrics) return Result.success()
        if (container.lyrics.maySaveInJellyfin() != true) return Result.success()
        val all = upgrade.run(TURN_MS)
        // Not all done (time's up, or no connection): another turn, when Android allows it.
        if (!all && !upgrade.status.value.paused && !isStopped) next(applicationContext, delayMs = 0)
        return Result.success()
    }

    companion object {
        private const val WORK = "kalena-lyrics-upgrade"
        private const val DAILY = "kalena-lyrics-upgrade-daily"
        /** Under Android's 10 minutes for a work, with room for the song in hand. */
        private const val TURN_MS = 8 * 60_000L

        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()

        /** «Mejorar todas las letras», or «Continuar»: now (as soon as there is Wi-Fi). */
        fun start(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK, ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<LyricsUpgradeWorker>().setConstraints(constraints()).build(),
                )
            }
            daily(context)
        }

        /** The next turn, after the one running ends. */
        private fun next(context: Context, delayMs: Long) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK, ExistingWorkPolicy.APPEND_OR_REPLACE,
                    OneTimeWorkRequestBuilder<LyricsUpgradeWorker>().setConstraints(constraints())
                        .setInitialDelay(delayMs, TimeUnit.MILLISECONDS).build(),
                )
            }
        }

        fun stop(context: Context) {
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(WORK) }
        }

        /** Once a day: the songs added since (and what was left, if a turn did not finish). */
        fun daily(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    DAILY, ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<LyricsUpgradeWorker>(1, TimeUnit.DAYS).setConstraints(constraints()).build(),
                )
            }
        }
    }
}
