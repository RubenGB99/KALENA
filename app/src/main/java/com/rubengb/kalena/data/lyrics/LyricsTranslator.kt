package com.rubengb.kalena.data.lyrics

import kotlinx.coroutines.awaitAll
import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.Lyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest

/**
 * «Traducir letras» (Rubén, 16-oct): the lyrics in Spanish from Spain, line by line, under the
 * original. Translated by Google Translate, the whole lyrics in one request (3.0.1). Gemini, with
 * the person's own key, went in 3.8.0 (Rubén, 17-dic: «lo de Gemini quítalo del todo porque ni lo
 * uso ya»).
 * Each song is translated once: the translation is kept on the device and in the person's Jellyfin
 * account (its per-user storage), so other devices and later plays spend nothing. Lyrics already in
 * Spanish are not translated.
 */
class LyricsTranslator(
    client: OkHttpClient,
    private val json: Json,
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val dir: File,
    /** Where translations run: they go on when the lyrics close or change (Rubén, 23-oct). */
    private val scope: kotlinx.coroutines.CoroutineScope,
    /** Google Translate's address (tests point it at a local server). */
    private val translateUrl: String = "https://translate.googleapis.com/",
) {
    /** Google Translate answers in well under a second: the app's own short waits. */
    private val quick = client.newBuilder()
        .readTimeout(QUICK_READ_S, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(QUICK_CALL_S, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    /** Translation shown or not (the button over the lyrics); remembered while Kalena is open. */
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()
    fun toggle() { _enabled.value = !_enabled.value }

    @Serializable
    data class Translation(
        /** One per line of the lyrics (null for lines with nothing to translate). */
        val lines: List<String?>,
        /** The lyrics were already in Spanish: nothing shown. */
        val alreadySpanish: Boolean = false,
    )

    sealed interface Result {
        data class Done(val translation: Translation) : Result
        data class Failed(val message: String) : Result
    }

    private val memory = java.util.concurrent.ConcurrentHashMap<String, Translation>()
    private val mutex = Mutex()
    /** The translations on their way, by [cacheKey]: asked twice, they are made once. */
    private val running = HashMap<String, kotlinx.coroutines.Deferred<Result>>()
    /** Songs whose translation is being made now (the button over the lyrics shows it). */
    private val _working = MutableStateFlow<Set<String>>(emptySet())
    val working: StateFlow<Set<String>> = _working.asStateFlow()

    /**
     * The translation of [lyrics]. It is made apart from whoever asks (Rubén, 23-oct: a song
     * played to its end without the translation showing): closing the lyrics, or their better
     * version arriving, no longer stops it and starts it again from nothing.
     */
    suspend fun translate(songId: String, lyrics: Lyrics): Result = start(songId, lyrics).await()

    /** Starts translating [lyrics] ahead (the song playing, the next ones) without waiting. */
    fun prefetch(songId: String, lyrics: Lyrics) {
        start(songId, lyrics)
    }

    /** The translation of [lyrics] if it is already made (memory or this device), else null. */
    suspend fun ready(songId: String, lyrics: Lyrics): Translation? = withContext(Dispatchers.IO) {
        val texts = lyrics.lines.map { it.text.trim() }
        val key = cacheKey(songId, texts.map(::normalized))
        memory[key] ?: readLocal(key)?.also { memory[key] = it }
    }

    private fun start(songId: String, lyrics: Lyrics): kotlinx.coroutines.Deferred<Result> {
        val texts = lyrics.lines.map { it.text.trim() }
        val key = cacheKey(songId, texts.map(::normalized))
        memory[key]?.let { return kotlinx.coroutines.CompletableDeferred(Result.Done(it)) }
        synchronized(running) {
            running[key]?.let { return it }
            val job = scope.async(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
                _working.update { it + songId }
                try {
                    make(songId, texts, key)
                } finally {
                    _working.update { it - songId }
                    synchronized(running) { running.remove(key) }
                }
            }
            running[key] = job
            job.start()
            return job
        }
    }

    private suspend fun make(songId: String, texts: List<String>, key: String): Result {
        // Kept before 2.33.0 by the exact text.
        val oldKey = cacheKey(songId, texts)
        memory[key]?.let { return Result.Done(it) }
        (readLocal(key) ?: readLocal(oldKey))?.let { memory[key] = it; saveLocal(key, it); return Result.Done(it) }
        readJellyfin(songId, setOf(key, oldKey))?.let { saveLocal(key, it); memory[key] = it; return Result.Done(it) }
        // 3.0.1 (Rubén, 3-nov): Google Translate, the whole lyrics in one request (well under a second, no key).
        google(texts)?.let { t ->
            memory[key] = t
            mutex.withLock { saveLocal(key, t) }
            saveJellyfin(songId, key, t)
            return Result.Done(t)
        }
        return Result.Failed("No se ha podido traducir la letra. Comprueba la conexión e inténtalo más tarde.")
    }

    /**
     * Google Translate's translation of the sung lines into Spanish: all of them in one request,
     * one per text line, put back by line. If the answer has a different number of lines (a line
     * split or joined), each line is asked on its own, a few at a time. Null if it could not be made.
     */
    private suspend fun google(texts: List<String>): Translation? = withContext(Dispatchers.IO) {
        val sung = sungLines(texts)
        if (sung.isEmpty()) return@withContext Translation(texts.map { null })
        try {
            val whole = googleAsk(sung.joinToString("\n") { it.value }) ?: return@withContext null
            var lines = whole.first.split("\n").map { it.trim() }
            if (lines.size != sung.size) {
                val gate = kotlinx.coroutines.sync.Semaphore(6)
                lines = kotlinx.coroutines.coroutineScope {
                    sung.map { line -> async { gate.withPermit { googleAsk(line.value)?.first?.trim() ?: "" } } }.awaitAll()
                }
                if (lines.all { it.isEmpty() }) return@withContext null
            }
            align(texts, lines, whole.second)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /** One request to Google Translate: the translation and the language it found. */
    private fun googleAsk(text: String): Pair<String, String?>? {
        val body = okhttp3.FormBody.Builder()
            .add("client", "gtx").add("sl", "auto").add("tl", "es").add("dt", "t").add("q", text)
            .build()
        val request = Request.Builder().url("${translateUrl}translate_a/single").post(body).build()
        val raw = quick.newCall(request).execute().use { r -> if (r.isSuccessful) r.body?.string() else null } ?: return null
        val root = json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonArray ?: return null
        val segments = root.getOrNull(0) as? kotlinx.serialization.json.JsonArray ?: return null
        val out = buildString {
            segments.forEach { seg -> ((seg as? kotlinx.serialization.json.JsonArray)?.getOrNull(0) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.let { append(it.content) } }
        }
        val source = (root.getOrNull(2) as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
        return out to source
    }

    internal companion object Align {
        /** Google Translate's waits (seconds): it answers in well under one. */
        const val QUICK_READ_S = 8L
        const val QUICK_CALL_S = 12L

        /** Changes with the prompt, so translations kept from an older one are asked again. */
        const val CACHE_VERSION = "v2\n"

        /**
         * A line as the translation is kept by: only its letters and digits, in small letters, so the
         * same lyrics with other capitals, commas or spaces (another version of them) keep their
         * translation instead of asking again (Rubén's note of 19-oct, point 5).
         */
        fun normalized(line: String): String = line.lowercase().filter { it.isLetterOrDigit() }

        /** The lines with words to translate (not empty ones nor «♪»), with their index. */
        fun sungLines(texts: List<String>) = texts.withIndex().filter { (_, t) -> t.isNotBlank() && t.any { it.isLetter() } }

        /** [translated] (one per sung line) put back by line; a line left as it was shows nothing. */
        fun align(texts: List<String>, translated: List<String>, source: String?): Translation {
            if (source?.lowercase()?.startsWith("es") == true) return Translation(texts.map { null }, alreadySpanish = true)
            val out = MutableList<String?>(texts.size) { null }
            sungLines(texts).forEachIndexed { i, (index, original) ->
                out[index] = translated.getOrNull(i)?.trim()?.removePrefix("${i + 1}. ")
                    ?.takeIf { it.isNotBlank() && !it.equals(original, ignoreCase = true) }
            }
            return Translation(out)
        }
    }

    // ------------------------------------------------------------------ Kept translations

    private fun cacheKey(songId: String, texts: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256").digest((CACHE_VERSION + texts.joinToString("\n")).toByteArray())
        return songId.replace("-", "") + "-" + digest.take(6).joinToString("") { "%02x".format(it) }
    }

    private fun readLocal(key: String): Translation? = runCatching {
        File(dir, "$key.json").takeIf { it.exists() }?.readText()?.let { json.decodeFromString(Translation.serializer(), it) }
    }.getOrNull()

    private fun saveLocal(key: String, t: Translation) {
        runCatching {
            dir.mkdirs()
            File(dir, "$key.json").writeText(json.encodeToString(Translation.serializer(), t))
        }
    }

    private suspend fun readJellyfin(songId: String, keys: Set<String>): Translation? = withContext(Dispatchers.IO) {
        try {
            val userId = session.activeSession()?.userId ?: return@withContext null
            val custom = api.displayPreferences(prefsId(songId), userId, CLIENT)["CustomPrefs"] as? JsonObject ?: return@withContext null
            if ((custom["key"] as? JsonPrimitive)?.contentOrNull !in keys) return@withContext null
            val count = (custom["count"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: return@withContext null
            val text = (0 until count).joinToString("") { (custom["p$it"] as JsonPrimitive).content }
            json.decodeFromString(Translation.serializer(), text)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun saveJellyfin(songId: String, key: String, t: Translation) {
        withContext(Dispatchers.IO) {
            try {
                val userId = session.activeSession()?.userId ?: return@withContext
                val prefs = api.displayPreferences(prefsId(songId), userId, CLIENT)
                val parts = json.encodeToString(Translation.serializer(), t).chunked(PART_SIZE)
                val custom = mapOf("key" to JsonPrimitive(key), "count" to JsonPrimitive(parts.size.toString())) +
                    parts.mapIndexed { i, p -> "p$i" to JsonPrimitive(p) }
                api.updateDisplayPreferences(prefsId(songId), userId, CLIENT, JsonObject(prefs + ("CustomPrefs" to JsonObject(custom))))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Kept on the device anyway.
            }
        }
    }

    private fun prefsId(songId: String) = "kalena-tr-" + songId.replace("-", "")

    private val CLIENT = "kalena"
    private val PART_SIZE = 4_000
}
