package com.rubengb.kalena.data.artwork

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rubengb.kalena.BuildConfig
import com.rubengb.kalena.KalenaApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * «Mantener al día con Apple Music» (2.17.4): once a week, on Wi-Fi and with battery, the
 * artists' photos, backgrounds and logos that Jellyfin lacks or Apple Music changed are saved in
 * Jellyfin ([ArtistPhotos.runWeekly]), and the moving covers of the albums added since
 * ([MotionCovers.runWeekly]). Only on an administrator's device; nothing when it is off.
 */
class ArtistPhotosWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as KalenaApp).container
        if (!container.settings.settings.first().appleSync) return Result.success()
        if (container.sessionManager.activeSession() == null) return Result.success()
        val admin = try {
            container.api.me().policy?.isAdministrator == true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.retry()
        }
        if (!admin) return Result.success()
        container.artistPhotos.runWeekly()
        // The albums added since, once «Portadas animadas de Apple Music» went through the library (3.6.0).
        container.motionCovers.runWeekly()
        return Result.success()
    }

    companion object {
        private const val WORK = "kalena-apple-artists"

        /** Weekly, on an unmetered network with battery not low (an older schedule is kept). Not in test builds. */
        fun schedule(context: Context) {
            if (BuildConfig.DEBUG) return
            val request = PeriodicWorkRequestBuilder<ArtistPhotosWorker>(7, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresBatteryNotLow(true)
                        .build()
                )
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }
    }
}
