package com.rubengb.kalena.lyricsai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/** The AI models on this device: not downloaded, downloading, ready. */
sealed interface AiModelsState {
    /** Not on the device; [bytes] to download (null until the list has been read). */
    data class Missing(val bytes: Long?) : AiModelsState
    data class Downloading(val done: Long, val total: Long) : AiModelsState
    data object Ready : AiModelsState
}

/** What the models' manifest says (published with them in Kalena's add-ons repository). */
class AiManifest(
    val karaoke: SeparationSpec,
    val vocals: SeparationSpec,
    val karaokeFile: String,
    val vocalsFile: String,
    val alignmentFile: String,
    /** Letter -> output index of the alignment model (0 = blank). */
    val letters: Map<Char, Int>,
    val classes: Int,
    /** File -> (bytes, sha256). */
    val files: Map<String, Pair<Long, String>>,
)

/**
 * The models of «Sincronizar palabras con IA» (separation of voices and alignment, ~1-2 GB):
 * downloaded once, only when the user asks for it, from Kalena's public add-ons repository on
 * GitHub, checked (SHA-256) and kept in the app's private files. They can be deleted in Settings.
 * Nothing about the user or their music is sent: these are plain file downloads.
 */
class AiModelStore(filesDir: File, private val client: OkHttpClient, private val json: Json) {
    private val dir = File(filesDir, "ia/modelos")
    private val mutex = Mutex()
    private val _state = MutableStateFlow<AiModelsState>(if (isReady()) AiModelsState.Ready else AiModelsState.Missing(null))
    val state: StateFlow<AiModelsState> = _state.asStateFlow()

    private val manifestFile get() = File(dir, "manifiesto.json")

    private fun isReady(): Boolean {
        val m = runCatching { parse(manifestFile.readText()) }.getOrNull() ?: return false
        return m.files.all { (name, info) -> File(dir, name).length() == info.first }
    }

    /** The manifest of the models on the device (null if they are not downloaded). */
    fun manifest(): AiManifest? = if (isReady()) parse(manifestFile.readText()) else null

    fun file(name: String): File = File(dir, name)

    /** Reads the size of the download (shown before asking). */
    suspend fun checkSize(): Long? = withContext(Dispatchers.IO) {
        if (isReady()) return@withContext 0L
        runCatching {
            val m = parse(fetch(BASE_URL + "manifiesto.json"))
            m.files.values.sumOf { it.first }
        }.getOrNull().also { bytes -> if (_state.value is AiModelsState.Missing) _state.value = AiModelsState.Missing(bytes) }
    }

    /** Downloads (or finishes downloading) the models. Throws if it cannot. */
    suspend fun download() = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (isReady()) {
                _state.value = AiModelsState.Ready
                return@withContext
            }
            dir.mkdirs()
            val text = fetch(BASE_URL + "manifiesto.json")
            val m = parse(text)
            val total = m.files.values.sumOf { it.first }
            var done = m.files.entries.sumOf { (name, info) -> if (File(dir, name).length() == info.first) info.first else 0L }
            _state.value = AiModelsState.Downloading(done, total)
            try {
                for ((name, info) in m.files) {
                    val target = File(dir, name)
                    if (target.length() == info.first) continue
                    val part = File(dir, "$name.part")
                    part.delete()
                    val digest = MessageDigest.getInstance("SHA-256")
                    val response = client.newCall(Request.Builder().url(BASE_URL + name).build()).execute()
                    response.use { r ->
                        if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                        val body = r.body ?: throw IOException("Sin contenido")
                        body.byteStream().use { input ->
                            part.outputStream().use { output ->
                                val buffer = ByteArray(1 shl 16)
                                var lastShown = 0L
                                while (true) {
                                    if (!coroutineContext.isActive) throw IOException("Cancelado")
                                    val n = input.read(buffer)
                                    if (n < 0) break
                                    output.write(buffer, 0, n)
                                    digest.update(buffer, 0, n)
                                    done += n
                                    if (done - lastShown > 4_000_000) {
                                        lastShown = done
                                        _state.value = AiModelsState.Downloading(done, total)
                                    }
                                }
                            }
                        }
                    }
                    val hash = digest.digest().joinToString("") { "%02x".format(it) }
                    if (hash != info.second) {
                        part.delete()
                        throw IOException("El archivo $name ha llegado dañado")
                    }
                    if (!part.renameTo(target)) throw IOException("No se ha podido guardar $name")
                }
                manifestFile.writeText(text)
                _state.value = AiModelsState.Ready
            } catch (e: Exception) {
                _state.value = AiModelsState.Missing(total)
                throw e
            }
        }
    }

    /** Frees the space (the models are downloaded again if the AI is used). */
    suspend fun delete() = mutex.withLock {
        withContext(Dispatchers.IO) { dir.deleteRecursively() }
        _state.value = AiModelsState.Missing(null)
    }

    /** Space taken on the device. */
    fun bytesOnDevice(): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun fetch(url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body?.string() ?: throw IOException("Sin contenido")
        }

    private fun parse(text: String): AiManifest {
        val root = json.parseToJsonElement(text).jsonObject
        val variant = root["variante"]?.jsonPrimitive?.contentOrNull ?: VARIANT
        val sep = root.getValue("separacion").jsonObject
        fun spec(o: JsonObject) = SeparationSpec(
            sampleRate = o.getValue("frecuencia_muestreo").jsonPrimitive.int,
            channels = o.getValue("canales").jsonPrimitive.int,
            nFft = o.getValue("n_fft").jsonPrimitive.int,
            hop = o.getValue("salto").jsonPrimitive.int,
            window = o.getValue("ventana").jsonPrimitive.int,
            chunk = o.getValue("trozo_muestras").jsonPrimitive.int,
            frames = o.getValue("fotogramas").jsonPrimitive.int,
            stepSeconds = o.getValue("paso_segundos").jsonPrimitive.double,
            voices = o.getValue("voces").jsonArray.map { it.jsonPrimitive.content },
            secondaryIsRest = o.getValue("secundaria_es_resto").jsonPrimitive.content.toBoolean(),
        )
        fun fileOf(o: JsonObject) = o.getValue("archivos").jsonObject.getValue(variant).jsonPrimitive.content
        val karaoke = sep.getValue("karaoke").jsonObject
        val vocals = sep.getValue("voces").jsonObject
        val alignment = root.getValue("alineacion").jsonObject
        val letters = alignment.getValue("letras").jsonObject.entries
            .filter { it.key.length == 1 }
            .associate { it.key[0] to it.value.jsonPrimitive.int }
        val wanted = listOf(fileOf(karaoke), fileOf(vocals), fileOf(alignment))
        val sizes = root.getValue("tamanos").jsonObject
        val files = wanted.associateWith { name ->
            val s = sizes.getValue(name).jsonObject
            s.getValue("bytes").jsonPrimitive.long to s.getValue("sha256").jsonPrimitive.content
        }
        return AiManifest(
            karaoke = spec(karaoke),
            vocals = spec(vocals),
            karaokeFile = fileOf(karaoke),
            vocalsFile = fileOf(vocals),
            alignmentFile = fileOf(alignment),
            letters = letters,
            classes = (alignment.getValue("letras").jsonObject.values.maxOf { it.jsonPrimitive.int }) + 1,
            files = files,
        )
    }

    companion object {
        /** int8: measured, the same word times as fp32 with a quarter of the size (~0,86 GB). */
        const val VARIANT = "int8"
        const val BASE_URL = "https://github.com/RubenGB99/kalena-addons/releases/download/modelos-movil-v1-$VARIANT/"
    }
}
