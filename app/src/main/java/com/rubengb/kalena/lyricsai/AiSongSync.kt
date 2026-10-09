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

    suspend fun run(songId: String, original: List<LyricLine>, status: MutableStateFlow<Pair<String?, Float>>): AiSyncResult = coroutineScope {
        val ai = app.container.lyricsAi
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
            download(songId, audioFile) { status.value = "audio" to it * 0.5f }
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
        AiSyncResult(
            songId = songId,
            lines = AiLyricLines.toLyricLines(original, lines),
            timedLines = result.report.timed,
            totalLines = result.report.total,
            seconds = ((System.currentTimeMillis() - start) / 1000).toInt(),
            doubtful = lines.indices.filter { lines[it].leadWords.isNotEmpty() && !lines[it].timed },
        )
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
