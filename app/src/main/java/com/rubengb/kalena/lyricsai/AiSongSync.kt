package com.rubengb.kalena.lyricsai

import com.rubengb.kalena.KalenaApp
import com.rubengb.kalena.data.jellyfin.JellyfinUrls
import com.rubengb.kalena.domain.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * One song through the AI: downloads the AI the first time, reads the song from Jellyfin (the
 * original file), separates the voices and places every word ([alignAudio]). [status] follows
 * where it is (stage, progress), for a notification or the song's editor.
 */
internal class AiSongSync(private val app: KalenaApp) {

    /**
     * [disputes]: only those words, where two sources disagree (the AI judges which one is right).
     * Lyrics with line times go the fast way ([alignLines]: only the sung pieces); without them,
     * the whole song ([alignAudio]).
     */
    suspend fun run(
        songId: String, original: List<LyricLine>, status: MutableStateFlow<Pair<String?, Float>>, disputes: List<Dispute> = emptyList(),
    ): AiSyncResult = coroutineScope {
        val ai = app.container.lyricsAi
        val memory = PeakMemory()

        // 1. The AI (only the first time; measured apart from the song).
        val store = ai.models
        var modelsDownloadMs = 0L
        if (store.manifest() == null) {
            val downloadStart = System.currentTimeMillis()
            status.value = "descarga" to 0f
            val watcher = launch {
                store.state.collect { s -> if (s is AiModelsState.Downloading && s.total > 0) status.value = "descarga" to s.done.toFloat() / s.total }
            }
            store.download()
            watcher.cancel()
            modelsDownloadMs = System.currentTimeMillis() - downloadStart
        }
        val start = System.currentTimeMillis()
        val manifest = store.manifest() ?: throw IOException("No se ha podido preparar la IA")

        // 2. The song, as it is on the server.
        status.value = "audio" to 0f
        val audioFile = ai.workFile(songId)
        var audioBytes = 0L
        val mix = try {
            download(songId, audioFile) { status.value = "audio" to it * 0.5f }
            audioBytes = audioFile.length()
            withContext(Dispatchers.Default) { AudioLoader.decodeStereo(audioFile) { status.value = "audio" to 0.5f + it * 0.5f } }
        } finally {
            audioFile.delete()
        }

        val audioMs = System.currentTimeMillis() - start
        memory.sample()

        // 3. Separation and alignment.
        val watch = AiStopwatch()
        val lines = AiLyricLines.toAiLines(original)
        val synced = original.any { it.startMs != null }
        val job = coroutineContext.job
        // While the phone rests to cool down, the notification and the editor say so.
        var working: String? = null
        val cooling = Cooling(app) { resting ->
            watch.resting(resting)
            status.value = (resting ?: working) to status.value.second
        }
        var loadMs = 0L
        // The separation of this very file, if it was synced before (the slow part).
        val cache = FileSeparationCache(File(app.cacheDir, "ia/voces"), "$songId-$audioBytes-${AiModelStore.VARIANT}")
        val result = withContext(Dispatchers.Default) {
            OnnxAiModels(store, manifest, cooling, checkCancelled = { job.ensureActive() }).use { models ->
                watch.startAlignment()
                val progress: (AiStage, Float) -> Unit = { stage, p ->
                    job.ensureActive()
                    watch.stage(stage)
                    memory.sample()
                    working = stage.name
                    status.value = stage.name to p
                }
                // The fast way (alignLines) is still being measured (2.14.0: 0 of 53 and 5 of 56 lines
                // with the usual minimum, against 6 of 53 the whole way): only for judged words.
                when {
                    disputes.isNotEmpty() -> alignLines(models, mix, lines, disputes.map { it.line }.toSet(), progress)
                    else -> alignAudio(models, mix, lines, synced, cache, progress)
                }.also { loadMs = models.loadMs }
            }
        }
        memory.sample()
        val end = System.currentTimeMillis()
        val (separationMs, alignMs, vocalsMs, finishMs) = watch.parts(end)
        val timings = AiTimings(
            device = deviceName(),
            songSeconds = mix[0].size / AudioLoader.RATE,
            modelsDownloadMs = modelsDownloadMs,
            audioMs = audioMs,
            separationMs = separationMs,
            alignMs = alignMs,
            vocalsMs = vocalsMs,
            finishMs = finishMs,
            loadMs = loadMs,
            restingMs = watch.restingMs,
            totalMs = end - start,
            cached = watch.cached,
            peakMemoryMb = memory.peakMb,
        )
        android.util.Log.i("KalenaIA", "tiempos: $timings")
        if (disputes.isNotEmpty()) {
            // Judged words only: every time still comes from a source.
            val judged = AiRefine.decide(original, lines, disputes)
            AiSyncResult(
                songId = songId,
                lines = judged.lines,
                timedLines = original.count { it.cues.isNotEmpty() },
                totalLines = original.count { it.text.isNotBlank() },
                seconds = ((end - start) / 1000).toInt(),
                doubtful = judged.doubtful.sorted(),
                timings = timings,
                disputed = disputes.size,
                changed = judged.changed,
                confirmed = judged.confirmed,
            )
        } else {
            AiSyncResult(
                songId = songId,
                lines = AiLyricLines.toLyricLines(original, lines),
                timedLines = result.report.timed,
                totalLines = result.report.total,
                seconds = ((end - start) / 1000).toInt(),
                doubtful = lines.indices.filter { lines[it].leadWords.isNotEmpty() && !lines[it].timed },
                timings = timings,
            )
        }
    }

    private fun deviceName(): String =
        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}, " +
            "${Runtime.getRuntime().availableProcessors()} núcleos"

    /** The most memory used (native, where the models live, plus Java), sampled at most once a second. */
    private class PeakMemory {
        private var last = 0L
        var peakMb = 0
            private set

        fun sample() {
            val t = System.currentTimeMillis()
            if (t - last < 1_000) return
            last = t
            val runtime = Runtime.getRuntime()
            val bytes = android.os.Debug.getNativeHeapAllocatedSize() + runtime.totalMemory() - runtime.freeMemory()
            peakMb = maxOf(peakMb, (bytes / (1024 * 1024)).toInt())
        }
    }

    /** The original file (byte-exact) from Jellyfin, to [target]. */
    private suspend fun download(songId: String, target: File, progress: (Float) -> Unit) = withContext(Dispatchers.IO) {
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
}
