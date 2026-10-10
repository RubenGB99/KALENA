package com.rubengb.kalena.lyricsai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.nio.FloatBuffer

/**
 * The downloaded models run with ONNX Runtime on this device's processor. Only one separation
 * model is loaded at a time (each one takes hundreds of MB), plus the alignment one.
 */
class OnnxAiModels(
    private val store: AiModelStore,
    private val manifest: AiManifest,
    /** Rests between pieces of work while the phone is hot (null = never). */
    private val cooling: Cooling? = null,
    private val checkCancelled: () -> Unit = {},
) : AiModels, Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private var separation: Pair<String, OrtSession>? = null
    private var alignment: OrtSession? = null

    /** Time spent loading models so far (measured only; see [AiTimings]). */
    @Volatile
    var loadMs: Long = 0L
        private set

    private fun load(file: String): OrtSession {
        val t = System.nanoTime()
        return env.createSession(store.file(file).absolutePath, options()).also { loadMs += (System.nanoTime() - t) / 1_000_000 }
    }

    override val karaoke: SeparationSpec get() = manifest.karaoke
    override val vocals: SeparationSpec get() = manifest.vocals
    override val classes: Int get() = manifest.classes

    override fun tokenIds(tokens: String): IntArray = tokens.mapNotNull { manifest.letters[it] }.toIntArray()

    private fun options() = OrtSession.SessionOptions().apply {
        // Half of the cores (at most 4): the same result, a bit slower and much cooler. Its
        // threads sleep while they wait instead of spinning (spinning only heats the phone).
        setIntraOpNumThreads((Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4))
        setInterOpNumThreads(1)
        addConfigEntry("session.intra_op.allow_spinning", "0")
        addConfigEntry("session.inter_op.allow_spinning", "0")
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        // Without ONNX Runtime's memory arena: with models this big it keeps GBs it never gives back.
        setCPUArenaAllocator(false)
        setMemoryPatternOptimization(false)
    }

    private fun separationSession(file: String): OrtSession {
        separation?.let { (name, s) -> if (name == file) return s else s.close() }
        separation = null
        val s = load(file)
        separation = file to s
        return s
    }

    private fun maskNetwork(file: String, spec: SeparationSpec): MaskNetwork {
        val session = separationSession(file)
        val bins = spec.nFft / 2 + 1
        val shape = longArrayOf(1, (bins * spec.channels).toLong(), spec.frames.toLong(), 2)
        return MaskNetwork { stft ->
            cooling?.waitIfHot(checkCancelled)
            OnnxTensor.createTensor(env, FloatBuffer.wrap(stft), shape).use { input ->
                session.run(mapOf("stft" to input)).use { out ->
                    val tensor = out[0] as OnnxTensor
                    val buffer = tensor.floatBuffer
                    FloatArray(buffer.remaining()).also { buffer.get(it) }
                }
            }
        }
    }

    override fun karaokeNetwork(): MaskNetwork = maskNetwork(manifest.karaokeFile, manifest.karaoke)

    override fun vocalsNetwork(): MaskNetwork = maskNetwork(manifest.vocalsFile, manifest.vocals)

    override fun alignmentNetwork(): AlignmentNetwork {
        val session = alignment ?: load(manifest.alignmentFile).also { alignment = it }
        return AlignmentNetwork { audio ->
            cooling?.waitIfHot(checkCancelled)
            OnnxTensor.createTensor(env, FloatBuffer.wrap(audio), longArrayOf(1, audio.size.toLong())).use { input ->
                session.run(mapOf("audio" to input)).use { out ->
                    val tensor = out[0] as OnnxTensor
                    val buffer = tensor.floatBuffer
                    FloatArray(buffer.remaining()).also { buffer.get(it) }
                }
            }
        }
    }

    override fun close() {
        separation?.second?.close()
        separation = null
        alignment?.close()
        alignment = null
    }
}
