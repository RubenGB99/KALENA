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
 * With «Mantener al día con Apple Music» (3.6.0): the moving covers of the albums added since
 * «Portadas animadas de Apple Music» went through the whole library ([MotionCovers.runNew]).
 * Each album takes a while, so on its own: every day, on Wi-Fi and charging. If the system stops
 * it, the next day goes on from there (what was done is remembered).
 */
class MotionCoversWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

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
        container.motionCovers.runNew()
        return Result.success()
    }

    companion object {
        private const val WORK = "kalena-apple-motion-covers"

        /** Daily, on an unmetered network and charging (an older schedule is kept). Not in test builds. */
        fun schedule(context: Context) {
            if (BuildConfig.DEBUG) return
            val request = PeriodicWorkRequestBuilder<MotionCoversWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .setRequiresCharging(true)
                        .build()
                )
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
            }
        }
    }
}
