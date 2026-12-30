package com.rubengb.kalena.data.lyrics

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.MainActivity
import com.rubengb.kalena.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * The work of [LyricsUpgrade], on Wi-Fi.
 *
 * 3.1.3 ran it in turns of 8 minutes, each handing over to the next. But Android lets an app's
 * background work run some 10 minutes per window (from 10 minutes to a day, depending on how much
 * the app is used): Rubén's stopped after the first turn, at 138 of 153, waiting for its next
 * window (21:02, «lleva más de 5 minutos ahí parado»). Now it runs as Android asks for a long work
 * that the user started: in the foreground, with a silent notification showing the progress,
 * until it ends. Only if Android does not allow that (it was started from the background) it
 * falls back to turns. Once a day, the songs added since (a short work).
 */
class LyricsUpgradeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as KalenaApp).container
        val upgrade = container.lyricsUpgrade
        upgrade.load()
        val s = upgrade.status.value
        if (!s.started || s.paused) return Result.success()
        if (container.sessionManager.activeSession() == null) return Result.success()
        // As saved: Android may have just started Kalena for this, with the defaults still in place.
        val settings = container.settings.load()
        if (!settings.lyricsFromInternet || !settings.saveOnlineLyrics) return Result.success()
        if (container.lyrics.maySaveInJellyfin() != true) return Result.success()
        kotlinx.coroutines.withTimeoutOrNull(10_000) { container.settings.settings.first { it.lyricsFromInternet && it.saveOnlineLyrics } }

        // Long work in the foreground; if not allowed, a turn under Android's 10 minutes.
        val foreground = !s.finished && inForeground(s)
        val outcome = coroutineScopeWithProgress(foreground) { upgrade.run(if (foreground) LONG_MS else TURN_MS) }
        when (outcome) {
            LyricsUpgrade.Outcome.MORE -> next(applicationContext, delayMs = 0)
            // No connection or Jellyfin down: again in a while.
            LyricsUpgrade.Outcome.STALLED -> next(applicationContext, delayMs = STALLED_RETRY_MS)
            else -> Unit
        }
        return Result.success()
    }

    /** [block], with the notification following the progress while in the foreground. */
    private suspend fun coroutineScopeWithProgress(foreground: Boolean, block: suspend () -> LyricsUpgrade.Outcome): LyricsUpgrade.Outcome {
        if (!foreground) return block()
        val upgrade = (applicationContext as KalenaApp).container.lyricsUpgrade
        return kotlinx.coroutines.coroutineScope {
            val follow = launch {
                // At most once a second: Android drops a notification updated faster (when the songs go
                // by from what is kept, 150 in a few hundredths of a second).
                upgrade.status.collect { st ->
                    runCatching { setForeground(info(st)) }
                    kotlinx.coroutines.delay(1_000)
                }
            }
            try { block() } finally { follow.cancel() }
        }
    }

    private suspend fun inForeground(s: LyricsUpgrade.Status): Boolean = try {
        setForeground(info(s))
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // ForegroundServiceStartNotAllowedException and the like: started from the background.
        false
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val upgrade = (applicationContext as KalenaApp).container.lyricsUpgrade
        return info(upgrade.status.value)
    }

    private fun info(s: LyricsUpgrade.Status): ForegroundInfo {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 26) {
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Mejorar las letras", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "El progreso de «Mejorar todas las letras»."
                    setShowBadge(false)
                },
            )
        }
        val open = PendingIntent.getActivity(
            context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = if (s.total > 0) "${number(s.done)} de ${number(s.total)} canciones · ${number(s.saved)} mejoradas" else "Contando las canciones…"
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(com.rubengb.kalena.ui.components.KalenaLogoColor.toArgb())
            .setContentTitle("Mejorando las letras")
            .setContentText(text)
            .setProgress(s.total.coerceAtLeast(1), s.done, s.total == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val WORK = "kalena-lyrics-upgrade"
        private const val DAILY = "kalena-lyrics-upgrade-daily"
        private const val CHANNEL = "lyrics-upgrade"
        private const val NOTIFICATION_ID = 4202
        /** A turn when it cannot run in the foreground: under Android's 10 minutes. */
        private const val TURN_MS = 8 * 60_000L
        /** In the foreground: until it ends (Android 15 allows 6 h a day for this kind of work). */
        private const val LONG_MS = 5 * 60 * 60_000L
        private const val STALLED_RETRY_MS = 15 * 60_000L

        private fun number(n: Int): String = "%,d".format(n).replace(',', '.')

        private fun constraints() = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .build()

        /**
         * «Empezar», «Continuar», or Kalena opened while it is going on: a work now (expedited:
         * Android starts it at once), replacing one waiting for its window. One already running
         * is left alone.
         */
        fun start(context: Context) {
            runCatching {
                val wm = WorkManager.getInstance(context)
                val running = runCatching { wm.getWorkInfosForUniqueWork(WORK).get() }.getOrNull()
                    ?.any { it.state == WorkInfo.State.RUNNING } == true
                if (!running) wm.enqueueUniqueWork(
                    WORK, ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<LyricsUpgradeWorker>().setConstraints(constraints())
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build(),
                )
            }
            daily(context)
        }

        /** Kalena opened: if it is going on and not running, now. */
        suspend fun resume(context: Context, upgrade: LyricsUpgrade) {
            upgrade.load()
            val s = upgrade.status.value
            if (s.started && !s.paused && !s.finished) withContext(Dispatchers.IO) { start(context) }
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

        /** Once a day (the first, a day from now: not at the same time as the work just started). */
        fun daily(context: Context) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    DAILY, ExistingPeriodicWorkPolicy.KEEP,
                    PeriodicWorkRequestBuilder<LyricsUpgradeWorker>(1, TimeUnit.DAYS).setConstraints(constraints())
                        .setInitialDelay(1, TimeUnit.DAYS).build(),
                )
            }
        }
    }
}
