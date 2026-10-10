package com.rubengb.kalena.medir

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.rubengb.kalena.lyricsai.AiManifest
import com.rubengb.kalena.lyricsai.AiModelStore
import com.rubengb.kalena.lyricsai.AiModels
import com.rubengb.kalena.lyricsai.AlignmentNetwork
import com.rubengb.kalena.lyricsai.MaskNetwork
import com.rubengb.kalena.lyricsai.SeparationSpec
import java.io.Closeable
import java.nio.FloatBuffer

/**
 * Los modelos con ONNX Runtime para Java, configurados como en el móvil (OnnxAiModels): la mitad
 * de los núcleos (como mucho 4), sin espera activa, sin la reserva de memoria de ONNX Runtime.
 */
class JvmModels(private val store: AiModelStore, private val manifest: AiManifest) : AiModels, Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private var separation: Pair<String, OrtSession>? = null
    private var alignment: OrtSession? = null
    val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
    var loadMs = 0L
        private set

    private fun load(file: String): OrtSession {
        val t = System.nanoTime()
        return env.createSession(store.file(file).absolutePath, options()).also { loadMs += (System.nanoTime() - t) / 1_000_000 }
    }

    private fun options() = OrtSession.SessionOptions().apply {
        setIntraOpNumThreads(threads)
        setInterOpNumThreads(1)
        addConfigEntry("session.intra_op.allow_spinning", "0")
        addConfigEntry("session.inter_op.allow_spinning", "0")
        setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        setCPUArenaAllocator(false)
        setMemoryPatternOptimization(false)
    }

    override val karaoke: SeparationSpec get() = manifest.karaoke
    override val vocals: SeparationSpec get() = manifest.vocals
    override val classes: Int get() = manifest.classes
    override fun tokenIds(tokens: String): IntArray = tokens.mapNotNull { manifest.letters[it] }.toIntArray()

    private fun separationSession(file: String): OrtSession {
        separation?.let { (name, s) -> if (name == file) return s else s.close() }
        separation = null
        return load(file).also { separation = file to it }
    }

    private fun maskNetwork(file: String, spec: SeparationSpec): MaskNetwork {
        val session = separationSession(file)
        val bins = spec.nFft / 2 + 1
        val shape = longArrayOf(1, (bins * spec.channels).toLong(), spec.frames.toLong(), 2)
        return MaskNetwork { stft ->
            OnnxTensor.createTensor(env, FloatBuffer.wrap(stft), shape).use { input ->
                session.run(mapOf("stft" to input)).use { out ->
                    val buffer = (out[0] as OnnxTensor).floatBuffer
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
            OnnxTensor.createTensor(env, FloatBuffer.wrap(audio), longArrayOf(1, audio.size.toLong())).use { input ->
                session.run(mapOf("audio" to input)).use { out ->
                    val buffer = (out[0] as OnnxTensor).floatBuffer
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
