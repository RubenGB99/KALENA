package com.rubengb.kalena.lyricsai

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.MainActivity
import com.rubengb.kalena.R
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.domain.model.Lyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Syncs the words of one song in the background ([AiSongSync]), with a notification showing how
 * it goes. The result is kept for the song's editor.
 */
class LyricsAiWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val songId get() = inputData.getString(KEY_SONG).orEmpty()
    private val title get() = inputData.getString(KEY_TITLE).orEmpty()

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(null, 0f)

    override suspend fun doWork(): Result {
        val app = applicationContext as KalenaApp
        val ai = app.container.lyricsAi
        val request = ai.request(songId) ?: return Result.failure(workDataOf(KEY_ERROR to "No hay nada que sincronizar"))
        val (_, _, original) = request
        val disputes = ai.disputes(songId)
        val status = MutableStateFlow<Pair<String?, Float>>(null to 0f)
        return try {
            coroutineScope {
                // The notification and the editor follow the progress (at most once a second).
                val reporter = launch {
                    var last: Pair<String?, Float>? = null
                    while (isActive) {
                        val now = status.value
                        if (now != last) {
                            last = now
                            setProgress(workDataOf(KEY_STAGE to now.first, KEY_PROGRESS to now.second))
                            runCatching { setForeground(foreground(now.first, now.second)) }
                        }
                        delay(1_000)
                    }
                }
                runCatching { setForeground(foreground(null, 0f)) }
                val out = AiSongSync(app).run(songId, original, status, disputes)
                    .copy(base = LrcWriter.write(Lyrics(original, LrcWriter.syncOf(original), "Jellyfin")))
                ai.saveResult(out)
                reporter.cancel()
                notifyFinished(
                    if (out.disputed > 0) "IA terminada: ${out.disputed} palabras repasadas. Ábrela en «Editar letra» para revisarla y guardarla."
                    else "Letra sincronizada: ${out.timedLines} de ${out.totalLines} líneas. Ábrela en «Editar letra» para revisarla y guardarla.",
                )
                Result.success()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val message = when (e) {
                is OutOfMemoryError -> "El móvil se ha quedado sin memoria. Cierra otras apps y vuelve a intentarlo."
                is IOException -> e.message ?: "Problema de conexión"
                else -> e.message ?: e.javaClass.simpleName
            }
            notifyFinished("No se ha podido sincronizar: $message")
            Result.failure(workDataOf(KEY_ERROR to message))
        }
    }

    private fun channel(manager: NotificationManagerCompat) {
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Sincronizar letras con IA", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Progreso de la sincronización de palabras con IA."
                },
            )
        }
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        applicationContext,
        songId.hashCode(),
        Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun foreground(stage: String?, progress: Float): ForegroundInfo {
        val manager = NotificationManagerCompat.from(applicationContext)
        channel(manager)
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(com.rubengb.kalena.ui.components.KalenaLogoColor.toArgb())
            .setContentTitle("Sincronizando «$title»")
            .setContentText(LyricsAi.stageText(stage))
            .setProgress(100, (progress * 100).toInt().coerceIn(0, 100), stage == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp())
            .build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(NOTIFICATION_ID, notification)
    }

    private fun notifyFinished(text: String) {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(context)
        channel(manager)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(com.rubengb.kalena.ui.components.KalenaLogoColor.toArgb())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp())
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(songId.hashCode(), notification) }
    }

    companion object {
        const val KEY_SONG = "song"
        const val KEY_TITLE = "title"
        const val KEY_STAGE = "stage"
        const val KEY_PROGRESS = "progress"
        const val KEY_ERROR = "error"
        private const val CHANNEL = "lyrics_ai"
        private const val NOTIFICATION_ID = 4310
    }
}
