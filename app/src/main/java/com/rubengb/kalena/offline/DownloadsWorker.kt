package com.rubengb.kalena.offline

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
import com.rubengb.kalena.data.session.SessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/**
 * Downloads left halfway go on by themselves with Kalena closed (3.19.15, Rubén 28-dic, «Kalena fuera
 * de casa»): until then they waited for Kalena to be opened. Android 12 and later do not let a closed
 * app start the downloads' own service, so they go on inside this work, in turns under its ten
 * minutes, when there is the network asked for («solo mediante Wi-Fi» or any).
 */
class DownloadsWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as KalenaApp).container
        // The account, for the requests to Jellyfin; without one, nothing to do.
        withTimeoutOrNull(SESSION_MS) { container.sessionManager.state.first { it !is SessionState.Loading } }
        if (container.sessionManager.activeSession() == null) return Result.success()
        return if (container.offline.goOn(TURN_MS) || runAttemptCount >= MAX_TURNS) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK = "kalena-downloads"
        private const val TURN_MS = 8 * 60_000L
        /** Jellyfin off for days: enough; Kalena opened goes on with it. */
        private const val MAX_TURNS = 30
        private const val SESSION_MS = 10_000L

        /** One waiting for the network; [again]: the network asked for has changed. */
        fun schedule(context: Context, wifiOnly: Boolean, again: Boolean = false) {
            runCatching {
                WorkManager.getInstance(context).enqueueUniqueWork(
                    WORK, if (again) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                    OneTimeWorkRequestBuilder<DownloadsWorker>()
                        .setConstraints(Constraints.Builder().setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED).build())
                        .setBackoffCriteria(BackoffPolicy.LINEAR, 5, TimeUnit.MINUTES)
                        .build(),
                )
            }
        }
    }
}
