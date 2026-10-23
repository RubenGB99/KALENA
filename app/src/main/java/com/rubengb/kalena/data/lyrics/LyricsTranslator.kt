package com.rubengb.kalena.data.lyrics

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
 * original. Translated by Gemini (Google's AI) with the person's own free key (Ajustes → Letras):
 * the whole lyrics in one request, asked for a natural translation that keeps the sense of each
 * line (not word by word), with «tú» as songs speak, and exactly one translated line per line.
 * Each song is translated once: the translation is kept on the device and in the person's Jellyfin
 * account (its per-user storage), so other devices and later plays spend nothing. Lyrics already in
 * Spanish are not translated.
 */
class LyricsTranslator(
    client: OkHttpClient,
    private val json: Json,
    private val keys: GeminiKeyStore,
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val dir: File,
    /** Where translations run: they go on when the lyrics close or change (Rubén, 23-oct). */
    private val scope: kotlinx.coroutines.CoroutineScope,
) {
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
        data object NoKey : Result
        data object KeyRefused : Result
        data object DayUsedUp : Result
        data class Failed(val message: String) : Result
    }

    /**
     * Gemini often takes longer than other services answer (half a minute and more for long
     * lyrics): its own, longer wait (with the app's 20 s many translations failed as «no se ha
     * podido conectar», Rubén's note of 19-oct).
     */
    private val client = client.newBuilder()
        .readTimeout(GEMINI_READ_S, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(GEMINI_CALL_S, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val memory = java.util.concurrent.ConcurrentHashMap<String, Translation>()
    private val mutex = Mutex()
    /** The translations on their way, by [cacheKey]: asked twice, they are made once. */
    private val running = HashMap<String, kotlinx.coroutines.Deferred<Result>>()
    /** At most two songs at a time go to Gemini (the one playing and the next). */
    private val geminiSlots = kotlinx.coroutines.sync.Semaphore(2)

    /** Songs whose translation is being made now (the button over the lyrics shows it). */
    private val _working = MutableStateFlow<Set<String>>(emptySet())
    val working: StateFlow<Set<String>> = _working.asStateFlow()

    /**
     * The translation of [lyrics]. It is made apart from whoever asks (Rubén, 23-oct: a song
     * played to its end without the translation showing): closing the lyrics, or their better
     * version arriving, no longer stops it and starts it again from nothing.
     */
    suspend fun translate(songId: String, lyrics: Lyrics): Result = start(songId, lyrics).await()

    /** Starts translating [lyrics] ahead (the song playing, the next one) without waiting. */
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
        val apiKey = keys.key() ?: return Result.NoKey
        if (keys.invalid.first()) return Result.KeyRefused
        if (keys.exhaustedDay.first() == today()) return Result.DayUsedUp
        val result = geminiSlots.withPermit { gemini(apiKey, texts) }
        if (result is Result.Done) {
            memory[key] = result.translation
            mutex.withLock { saveLocal(key, result.translation) }
            saveJellyfin(songId, key, result.translation)
        }
        return result
    }

    /**
     * Gemini's translation, trying again when it fails for a moment (Rubén's note of 19-oct: it
     * translated some times and not others). A dropped or slow connection, a busy model (500, 503)
     * or a per-minute limit (429 without «per day») is tried again after a short wait, a few
     * times, then with the lighter model; only a key Google refuses, or the day's free requests
     * used up, stop at once.
     */
    private suspend fun gemini(apiKey: String, texts: List<String>): Result = withContext(Dispatchers.IO) {
        val sung = sungLines(texts)
        if (sung.isEmpty()) return@withContext Result.Done(Translation(texts.map { null }))
        var lastError: Int? = null
        var offline = false
        // The newest Flash model; its lighter sibling if that one is not available to the key.
        for (model in MODELS) {
            for (attempt in 0 until ATTEMPTS) {
                if (attempt > 0) kotlinx.coroutines.delay(RETRY_WAIT_MS * attempt)
                try {
                    val answer = request(model, apiKey, sung.map { it.value }) ?: break
                    // An answer with lines missing or joined: asked again.
                    if (answer.lines.size != sung.size) continue
                    return@withContext Result.Done(align(texts, answer.lines, answer.language))
                } catch (e: ApiError) {
                    lastError = e.code
                    offline = false
                    when {
                        e.code in 400..403 && e.badKey -> { keys.markInvalid(); return@withContext Result.KeyRefused }
                        e.code == 429 && e.perDay -> { keys.markExhausted(today()); return@withContext Result.DayUsedUp }
                        e.code == 429 || e.code >= 500 -> {
                            e.retryAfterMs?.takeIf { it <= MAX_RETRY_AFTER_MS }?.let { kotlinx.coroutines.delay(it) }
                            continue
                        }
                        else -> break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: java.io.IOException) {
                    offline = true
                    continue
                } catch (_: Exception) {
                    // An answer that could not be read: asked again.
                    continue
                }
            }
        }
        when {
            offline -> Result.Failed("No se ha podido conectar con Gemini. Comprueba la conexión.")
            lastError == 429 || (lastError ?: 0) >= 500 -> Result.Failed("Gemini está saturado ahora mismo. Vuelve a probar en un momento.")
            else -> Result.Failed("Gemini no ha podido traducir la letra. Inténtalo más tarde.")
        }
    }

    /** Asked without thinking until a model says it cannot be (then never again while open). */
    @Volatile private var thinkingOff = true

    private class ApiError(val code: Int, val badKey: Boolean, val perDay: Boolean = false, val retryAfterMs: Long? = null) : Exception()

    private data class Answer(val language: String?, val lines: List<String>)

    /** Gemini's translation of [lines] (one per line) and the language it says they were in. */
    private fun request(model: String, apiKey: String, lines: List<String>): Answer? {
        val prompt = buildString {
            appendLine("Traduce al español de España la letra de esta canción, línea por línea.")
            appendLine("- Una traducción natural que respete el sentido, el tono y las expresiones de cada línea, no palabra por palabra.")
            appendLine("- Tutea, como hablan las canciones. Deja igual los nombres propios y las palabras que no se traducen (oh, yeah…).")
            appendLine("- Devuelve exactamente ${lines.size} líneas, en el mismo orden: la línea n traducida en la posición n, sin juntar ni partir líneas.")
            appendLine("- Una línea que mezcla español con otro idioma (\"Oye, don't go yet\") se traduce entera: \"Oye, no te vayas aún\". Solo se deja tal cual una línea que ya está toda en español.")
            appendLine("- Si toda la letra ya está en español, devuelve las líneas tal cual.")
            appendLine("Responde solo con JSON: {\"language\": código ISO 639-1 del idioma original, \"lines\": [las ${lines.size} líneas traducidas]}.")
            appendLine()
            lines.forEachIndexed { i, l -> appendLine("${i + 1}. $l") }
        }
        val body = buildJsonObject {
            putJsonArray("contents") {
                add(buildJsonObject {
                    put("role", "user")
                    putJsonArray("parts") { add(buildJsonObject { put("text", prompt) }) }
                })
            }
            put("generationConfig", buildJsonObject {
                put("temperature", 0.3)
                put("responseMimeType", "application/json")
                // No «thinking» first (Rubén, 23-oct): a translation does not need it, and it made
                // Gemini take most of a song to answer. A model that refuses it is asked without.
                if (thinkingOff) put("thinkingConfig", buildJsonObject { put("thinkingBudget", 0) })
            })
            // Songs talk about anything: the translation is never blocked for its words.
            putJsonArray("safetySettings") {
                listOf("HARM_CATEGORY_HARASSMENT", "HARM_CATEGORY_HATE_SPEECH", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "HARM_CATEGORY_DANGEROUS_CONTENT").forEach { c ->
                    add(buildJsonObject { put("category", c); put("threshold", "BLOCK_NONE") })
                }
            }
        }
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(json.encodeToString(JsonObject.serializer(), body).toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (response.code == 404) return null
                if (response.code == 400 && thinkingOff && "thinking" in text.lowercase()) {
                    thinkingOff = false
                    return request(model, apiKey, lines)
                }
                throw ApiError(
                    response.code,
                    badKey = response.code in 401..403 || "API_KEY_INVALID" in text || "API key not valid" in text,
                    perDay = response.code == 429 && "PerDay" in text,
                    retryAfterMs = retryAfterMs(text),
                )
            }
            val reply = json.parseToJsonElement(text).jsonObject["candidates"]?.let { it as? JsonArray }?.firstOrNull()?.jsonObject
                ?.get("content")?.jsonObject?.get("parts")?.let { it as? JsonArray }
                ?.joinToString("") { (it.jsonObject["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
                ?: return null
            val obj = runCatching { json.parseToJsonElement(reply.trim().removePrefix("```json").removePrefix("```").removeSuffix("```")).jsonObject }.getOrNull() ?: return null
            val out = (obj["lines"] as? JsonArray)?.map { (it as? JsonPrimitive)?.contentOrNull.orEmpty() } ?: return null
            return Answer((obj["language"] as? JsonPrimitive)?.contentOrNull, out)
        }
    }

    internal companion object Align {
        /** The models tried, newest first (Google keeps these names pointing at its latest Flash). */
        val MODELS = listOf("gemini-flash-latest", "gemini-flash-lite-latest")

        /** Times each model is asked before giving up on it, and the wait between them (growing). */
        const val ATTEMPTS = 3
        const val RETRY_WAIT_MS = 1_500L
        /** Google's «try again in» is waited for only when it is this short. */
        const val MAX_RETRY_AFTER_MS = 20_000L
        const val GEMINI_READ_S = 90L
        const val GEMINI_CALL_S = 120L

        /** Google's «retryDelay» («17s», «1.5s») from an error's body, in milliseconds. */
        fun retryAfterMs(body: String): Long? =
            Regex("\"retryDelay\"\\s*:\\s*\"([0-9.]+)s\"").find(body)?.groupValues?.get(1)?.toDoubleOrNull()?.let { (it * 1000).toLong() }

        /** Changes with the prompt, so translations kept from an older one are asked again. */
        const val CACHE_VERSION = "v2\n"

        /**
         * A line as the translation is kept by: only its letters and digits, in small letters, so the
         * same lyrics with other capitals, commas or spaces (another version of them) keep their
         * translation instead of asking Gemini again (Rubén's note of 19-oct, point 5).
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

    private fun today(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())

    private val CLIENT = "kalena"
    private val PART_SIZE = 4_000
}
