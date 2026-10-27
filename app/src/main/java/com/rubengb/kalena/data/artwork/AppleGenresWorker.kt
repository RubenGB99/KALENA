package com.rubengb.kalena.data.artwork

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.rubengb.kalena.KalenaApp
import java.util.concurrent.TimeUnit

/**
 * Finds the albums' genres in Apple Music in the background ([AppleGenres.refresh]): the first time
 * it takes a while (about 6 s per artist), later only new albums and artists looked up a month ago.
 * Started each time Kalena opens; if it is stopped half way it carries on from where it was.
 */
class AppleGenresWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as KalenaApp).container
        if (container.sessionManager.activeSession() == null) return Result.success()
        return if (container.appleGenres.refresh()) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK = "kalena-apple-genres"

        /** With any connection; one at a time (one already going goes on). */
        fun start(context: Context) {
            val request = OneTimeWorkRequestBuilder<AppleGenresWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 2, TimeUnit.MINUTES)
                .build()
            runCatching { WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, request) }
        }
    }
}
