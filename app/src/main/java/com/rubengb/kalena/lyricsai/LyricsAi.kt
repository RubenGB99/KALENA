package com.rubengb.kalena.lyricsai

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.rubengb.kalena.domain.model.LyricLine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File

/** Where a sync of a song is. */
sealed interface AiSyncState {
    data object Idle : AiSyncState
    /** [stage] null while waiting to start. */
    data class Running(val stage: String?, val progress: Float) : AiSyncState
    data class Done(val result: AiSyncResult) : AiSyncState
    data class Failed(val message: String) : AiSyncState
}

/** What the AI found for a song: the lines (word times where it is sure) and how many it did. */
@Serializable
data class AiSyncResult(
    val songId: String,
    val lines: List<LyricLine>,
    val timedLines: Int,
    val totalLines: Int,
    val seconds: Int,
    /** Lines with lyrics that the AI was not sure of (left as they were), for «Revisar». */
    val doubtful: List<Int> = emptyList(),
    /** Prepared by «Karaoke para toda la biblioteca» (not asked for in the editor). */
    val fromLibrary: Boolean = false,
    /** The lyrics it was made from (LRC), to tell when they changed afterwards (null: not known). */
    val base: String? = null,
    /** How long each part took on this device (null: made by an earlier version). */
    val timings: AiTimings? = null,
    /** Words two sources disagreed on, given to the AI to judge (0: a normal sync). */
    val disputed: Int = 0,
    /** Of those, words that took the other source's time (the AI agreed with it). */
    val changed: Int = 0,
    /** Of those, words whose time the AI confirmed. */
    val confirmed: Int = 0,
)

@Serializable
private data class AiRequest(
    val songId: String,
    val title: String,
    val lines: List<LyricLine>,
    val onlyWhileCharging: Boolean = false,
    /** Only these words, where two sources disagree (empty: the words of every line). */
    val disputes: List<Dispute> = emptyList(),
)

/**
 * «Sincronizar palabras con IA»: the lyrics written in Kalena get the time of every word, worked
 * out on this device (no server, no limits). The work runs in the background
 * ([LyricsAiWorker], with a notification) and the result waits in the song's editor until the
 * user applies it and saves it, or discards it.
 */
class LyricsAi(private val context: Context, client: OkHttpClient, private val json: Json) {
    val models = AiModelStore(context.filesDir, client, json)
    private val dir = File(context.filesDir, "ia")
    private val requests = File(dir, "peticiones")
    private val results = File(dir, "resultados")

    private val prefs = context.getSharedPreferences("lyrics_ai", Context.MODE_PRIVATE)

    /** «Solo mientras se carga»: the AI waits until the phone is charging (no battery spent). */
    var onlyWhileCharging: Boolean
        get() = prefs.getBoolean(KEY_ONLY_CHARGING, false)
        set(value) = prefs.edit().putBoolean(KEY_ONLY_CHARGING, value).apply()

    /** Starts (or restarts) the sync of [lines] of the song ([disputes]: only those words, judged). */
    fun start(songId: String, title: String, lines: List<LyricLine>, disputes: List<Dispute> = emptyList()) {
        requests.mkdirs()
        File(results, "$songId.json").delete()
        val charging = onlyWhileCharging
        File(requests, "$songId.json").writeText(json.encodeToString(AiRequest.serializer(), AiRequest(songId, title, lines, charging, disputes)))
        val builder = OneTimeWorkRequestBuilder<LyricsAiWorker>()
            .setInputData(workDataOf(LyricsAiWorker.KEY_SONG to songId, LyricsAiWorker.KEY_TITLE to title))
            .addTag(TAG)
        // Waiting for the charger is a constraint, which urgent (expedited) work cannot have.
        if (charging) builder.setConstraints(Constraints.Builder().setRequiresCharging(true).build())
        else builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        val request = builder.build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName(songId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(songId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(songId))
        File(requests, "$songId.json").delete()
    }

    /** The sync of [songId], as it goes. */
    fun state(songId: String): Flow<AiSyncState> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(workName(songId)).map { infos ->
            val info = infos.lastOrNull()
            val stored = result(songId)
            when {
                stored != null -> AiSyncState.Done(stored)
                info == null -> AiSyncState.Idle
                info.state == WorkInfo.State.ENQUEUED && waitsForCharger(songId) -> AiSyncState.Running("carga", 0f)
                info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED ->
                    AiSyncState.Running(info.progress.getString(LyricsAiWorker.KEY_STAGE), info.progress.getFloat(LyricsAiWorker.KEY_PROGRESS, 0f))
                info.state == WorkInfo.State.FAILED -> AiSyncState.Failed(info.outputData.getString(LyricsAiWorker.KEY_ERROR) ?: "No se ha podido sincronizar")
                else -> AiSyncState.Idle
            }
        }

    /** When the sync of [songId] was asked for (null: none waiting or running). */
    fun startedAt(songId: String): Long? = File(requests, "$songId.json").takeIf { it.exists() }?.lastModified()

    fun result(songId: String): AiSyncResult? =
        runCatching { json.decodeFromString(AiSyncResult.serializer(), File(results, "$songId.json").readText()) }.getOrNull()

    /** The user applied or discarded the result: it is no longer offered. */
    fun forget(songId: String) {
        File(results, "$songId.json").delete()
        File(requests, "$songId.json").delete()
        WorkManager.getInstance(context).pruneWork()
    }

    private fun waitsForCharger(songId: String): Boolean =
        runCatching { json.decodeFromString(AiRequest.serializer(), File(requests, "$songId.json").readText()).onlyWhileCharging }.getOrDefault(false)

    internal fun request(songId: String): Triple<String, String, List<LyricLine>>? =
        runCatching { json.decodeFromString(AiRequest.serializer(), File(requests, "$songId.json").readText()) }
            .getOrNull()?.let { Triple(it.songId, it.title, it.lines) }

    /** The words the sync of [songId] judges (empty: a normal sync). */
    internal fun disputes(songId: String): List<Dispute> =
        runCatching { json.decodeFromString(AiRequest.serializer(), File(requests, "$songId.json").readText()).disputes }.getOrDefault(emptyList())

    internal fun saveResult(result: AiSyncResult) {
        results.mkdirs()
        File(results, "${result.songId}.json").writeText(json.encodeToString(AiSyncResult.serializer(), result))
        File(requests, "${result.songId}.json").delete()
    }

    internal fun workFile(songId: String): File = File(context.cacheDir, "ia/$songId.audio")

    companion object {
        const val TAG = "lyrics-ai"
        private const val KEY_ONLY_CHARGING = "solo_mientras_carga"
        fun workName(songId: String) = "lyrics-ai-$songId"

        fun stageText(stage: String?): String = when (stage) {
            null -> "En cola…"
            "descarga" -> "Descargando la IA (solo la primera vez)…"
            "audio" -> "Leyendo la canción…"
            "enfriando" -> "El móvil se ha calentado: descansando un poco antes de seguir…"
            "bateria" -> "Batería baja: sigue cuando pongas el móvil a cargar…"
            "carga" -> "Esperando a que pongas el móvil a cargar…"
            AiStage.SEPARATING_LEAD.name -> "Separando la voz de la música…"
            AiStage.ALIGNING.name -> "Colocando las palabras…"
            AiStage.SEPARATING_VOCALS.name -> "Repasando coros y líneas dudosas…"
            AiStage.FINISHING.name -> "Terminando…"
            else -> "Sincronizando…"
        }
    }
}
