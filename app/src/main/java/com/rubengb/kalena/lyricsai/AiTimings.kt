package com.rubengb.kalena.lyricsai

import kotlinx.serialization.Serializable

/**
 * How long each part of one AI sync took on this device, to compare versions on the same phone
 * with the same song. Measured only: nothing here changes what the AI does.
 *
 * The parts follow [AiStage]: [separationMs] is the separation of the lead voice of the whole
 * song (0 when it came from the cache, [cached]); [alignMs] what the alignment model hears and the
 * first pass; [vocalsMs] the second separation and pass (lines with backing vocals or not clear);
 * [finishMs] the rest. [loadMs] (model loading) and [restingMs] (waiting for the phone to cool down
 * or for the charger) are inside those parts and are also given apart. [modelsDownloadMs] is the
 * first download of the AI, not counted in [totalMs].
 */
@Serializable
data class AiTimings(
    val device: String,
    val songSeconds: Int,
    val modelsDownloadMs: Long = 0L,
    val audioMs: Long,
    val separationMs: Long,
    val alignMs: Long,
    val vocalsMs: Long,
    val finishMs: Long,
    val loadMs: Long,
    val restingMs: Long,
    val totalMs: Long,
    val cached: Boolean,
    val peakMemoryMb: Int,
) {
    /** The parts, in order, as shown in the editor's «Detalles» (name to milliseconds). */
    fun parts(): List<Pair<String, Long>> = listOf(
        "Leer la canción" to audioMs,
        (if (cached) "Separar la voz (reutilizada)" else "Separar la voz") to separationMs,
        "Colocar las palabras" to alignMs,
        "Repasar coros y líneas dudosas" to vocalsMs,
        "Terminar" to finishMs,
    )

    companion object {
        /** «m:ss» (or «h:mm:ss»). */
        fun clock(ms: Long): String {
            val s = ms / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
    }
}

/**
 * Collects [AiTimings] from the stages [alignAudio] reports, without changing them: each part runs
 * from the first time its stage is seen to the first time the next one is.
 */
internal class AiStopwatch(private val now: () -> Long = { System.currentTimeMillis() }) {
    private val firstSeen = LinkedHashMap<AiStage, Long>()
    private var alignStart = 0L
    private var restingSince: Long? = null
    var restingMs = 0L
        private set

    fun startAlignment() {
        alignStart = now()
    }

    fun stage(stage: AiStage) {
        if (stage !in firstSeen) firstSeen[stage] = now()
    }

    /** The phone starts ([reason] not null) or stops resting. */
    fun resting(reason: String?) {
        val t = now()
        if (reason != null) {
            if (restingSince == null) restingSince = t
        } else {
            restingSince?.let { restingMs += t - it }
            restingSince = null
        }
    }

    /** Separation, alignment, second pass and finishing (ms), with the alignment ended at [end]. */
    fun parts(end: Long = now()): LongArray {
        val aligning = firstSeen[AiStage.ALIGNING] ?: firstSeen[AiStage.FINISHING] ?: end
        val vocals = firstSeen[AiStage.SEPARATING_VOCALS]
        val finishing = firstSeen[AiStage.FINISHING] ?: end
        val separation = if (AiStage.SEPARATING_LEAD in firstSeen) aligning - alignStart else 0L
        // With the separation from the cache there is no ALIGNING stage before the first pass.
        val alignFrom = if (AiStage.SEPARATING_LEAD in firstSeen) aligning else alignStart
        val align = (vocals ?: finishing) - alignFrom
        val second = if (vocals != null) finishing - vocals else 0L
        return longArrayOf(separation, align, second, end - finishing)
    }

    val cached: Boolean get() = AiStage.SEPARATING_LEAD !in firstSeen
}
