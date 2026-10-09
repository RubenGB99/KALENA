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
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * Syncs the words of one song in the background, with a notification showing how it goes:
 * downloads the AI the first time, reads the song from Jellyfin (the original file), separates
 * the voices and places every word ([alignAudio]). The result is kept for the song's editor.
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
                val start = System.currentTimeMillis()

                // 1. The AI (only the first time).
                val store = ai.models
                if (store.manifest() == null) {
                    status.value = "descarga" to 0f
                    val watcher = launch {
                        store.state.collect { s -> if (s is AiModelsState.Downloading && s.total > 0) status.value = "descarga" to s.done.toFloat() / s.total }
                    }
                    store.download()
                    watcher.cancel()
                }
                val manifest = store.manifest() ?: throw IOException("No se ha podido preparar la IA")

                // 2. The song, as it is on the server.
                status.value = "audio" to 0f
                val audioFile = ai.workFile(songId)
                var audioBytes = 0L
                val mix = try {
                    download(app, audioFile) { status.value = "audio" to it * 0.5f }
                    audioBytes = audioFile.length()
                    withContext(Dispatchers.Default) { AudioLoader.decodeStereo(audioFile) { status.value = "audio" to 0.5f + it * 0.5f } }
                } finally {
                    audioFile.delete()
                }

                // 3. Separation and alignment.
                val lines = AiLyricLines.toAiLines(original)
                val synced = original.any { it.startMs != null }
                val job = coroutineContext.job
                // While the phone rests to cool down, the notification and the editor say so.
                var working: String? = null
                val cooling = Cooling(app) { resting -> status.value = (resting ?: working) to status.value.second }
                // The separation of this very file, if it was synced before (the slow part).
                val cache = FileSeparationCache(File(app.cacheDir, "ia/voces"), "$songId-$audioBytes-${AiModelStore.VARIANT}")
                val result = withContext(Dispatchers.Default) {
                    OnnxAiModels(store, manifest, cooling, checkCancelled = { job.ensureActive() }).use { models ->
                        alignAudio(models, mix, lines, synced, cache) { stage, p ->
                            job.ensureActive()
                            working = stage.name
                            status.value = stage.name to p
                        }
                    }
                }
                val out = AiSyncResult(
                    songId = songId,
                    lines = AiLyricLines.toLyricLines(original, lines),
                    timedLines = result.report.timed,
                    totalLines = result.report.total,
                    seconds = ((System.currentTimeMillis() - start) / 1000).toInt(),
                    doubtful = lines.indices.filter { lines[it].leadWords.isNotEmpty() && !lines[it].timed },
                )
                ai.saveResult(out)
                reporter.cancel()
                notifyFinished("Letra sincronizada: ${out.timedLines} de ${out.totalLines} líneas. Ábrela en «Editar letra» para revisarla y guardarla.")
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

    /** The original file (byte-exact) from Jellyfin, to [target]. */
    private suspend fun download(app: KalenaApp, target: File, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val request = Request.Builder().url(JellyfinUrls.staticStream(songId)).build()
        app.container.httpClient.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("No se ha podido leer la canción (HTTP ${r.code})")
            val body = r.body ?: throw IOException("La canción ha llegado vacía")
            val total = body.contentLength()
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 16)
                    var done = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        if (total > 0) progress(done.toFloat() / total)
                    }
                }
            }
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
