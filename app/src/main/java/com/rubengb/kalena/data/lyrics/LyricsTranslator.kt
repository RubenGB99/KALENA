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
    /** Gemini's address (tests point it at a local server). */
    private val baseUrl: String = "https://generativelanguage.googleapis.com/",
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

    /**
     * 3.0.0 (prototype, 2-nov): the lines already translated while Gemini is still answering, by
     * song and lyrics ([cacheKey]), one entry per line of the lyrics (null: not yet, or nothing to
     * translate). Gemini is asked to start at the line being sung, so those come first.
     */
    private val _partial = MutableStateFlow<Map<String, List<String?>>>(emptyMap())

    /** The lines of [lyrics]' translation already here while it is being made (null: none yet). */
    fun partial(songId: String, lyrics: Lyrics): kotlinx.coroutines.flow.Flow<List<String?>?> {
        val key = cacheKey(songId, lyrics.lines.map { normalized(it.text.trim()) })
        return kotlinx.coroutines.flow.flow { _partial.collect { emit(it[key]) } }
    }

    /** Songs whose translation is being made now (the button over the lyrics shows it). */
    private val _working = MutableStateFlow<Set<String>>(emptySet())
    val working: StateFlow<Set<String>> = _working.asStateFlow()

    /**
     * The translation of [lyrics]. It is made apart from whoever asks (Rubén, 23-oct: a song
     * played to its end without the translation showing): closing the lyrics, or their better
     * version arriving, no longer stops it and starts it again from nothing.
     */
    suspend fun translate(songId: String, lyrics: Lyrics, fromLine: Int = 0): Result = start(songId, lyrics, fromLine).await()

    /** Starts translating [lyrics] ahead (the song playing, the next ones) without waiting. */
    fun prefetch(songId: String, lyrics: Lyrics) {
        start(songId, lyrics, 0)
    }

    /** The translation of [lyrics] if it is already made (memory or this device), else null. */
    suspend fun ready(songId: String, lyrics: Lyrics): Translation? = withContext(Dispatchers.IO) {
        val texts = lyrics.lines.map { it.text.trim() }
        val key = cacheKey(songId, texts.map(::normalized))
        memory[key] ?: readLocal(key)?.also { memory[key] = it }
    }

    private fun start(songId: String, lyrics: Lyrics, fromLine: Int): kotlinx.coroutines.Deferred<Result> {
        val texts = lyrics.lines.map { it.text.trim() }
        val key = cacheKey(songId, texts.map(::normalized))
        memory[key]?.let { return kotlinx.coroutines.CompletableDeferred(Result.Done(it)) }
        synchronized(running) {
            running[key]?.let { return it }
            val job = scope.async(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
                _working.update { it + songId }
                try {
                    make(songId, texts, key, fromLine)
                } finally {
                    _partial.update { it - key }
                    _working.update { it - songId }
                    synchronized(running) { running.remove(key) }
                }
            }
            running[key] = job
            job.start()
            return job
        }
    }

    private suspend fun make(songId: String, texts: List<String>, key: String, fromLine: Int = 0): Result {
        // Kept before 2.33.0 by the exact text.
        val oldKey = cacheKey(songId, texts)
        memory[key]?.let { return Result.Done(it) }
        (readLocal(key) ?: readLocal(oldKey))?.let { memory[key] = it; saveLocal(key, it); return Result.Done(it) }
        readJellyfin(songId, setOf(key, oldKey))?.let { saveLocal(key, it); memory[key] = it; return Result.Done(it) }
        // 3.0.1 (Rubén, 3-nov: «Gemini tarda demasiado, 3 o 4 minutos»): Google Translate first,
        // the whole lyrics in one request (well under a second, no key); Gemini only if it fails.
        google(texts)?.let { t ->
            memory[key] = t
            mutex.withLock { saveLocal(key, t) }
            saveJellyfin(songId, key, t)
            return Result.Done(t)
        }
        val apiKey = keys.key() ?: return Result.NoKey
        if (keys.invalid.first()) return Result.KeyRefused
        if (keys.exhaustedDay.first() == today()) return Result.DayUsedUp
        val result = geminiSlots.withPermit { gemini(apiKey, texts, fromLine, key) }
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
    private suspend fun gemini(apiKey: String, texts: List<String>, fromLine: Int = 0, key: String? = null): Result = withContext(Dispatchers.IO) {
        val sung = sungLines(texts)
        if (sung.isEmpty()) return@withContext Result.Done(Translation(texts.map { null }))
        var lastError: Int? = null
        var offline = false
        // The newest Flash model; its lighter sibling if that one is not available to the key.
        for (model in MODELS) {
            for (attempt in 0 until ATTEMPTS) {
                if (attempt > 0) kotlinx.coroutines.delay(RETRY_WAIT_MS * attempt)
                try {
                    // The sung line to start at: the first one from where the song is.
                    val start = sung.indexOfFirst { it.index >= fromLine }.coerceAtLeast(0)
                    val answer = stream(model, apiKey, sung.map { it.value }, start) { got ->
                        if (key != null) _partial.update { it + (key to partialLines(texts, got)) }
                    } ?: break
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

    /** Asked without thinking until a model says it cannot be (then never again while open). */
    @Volatile private var thinkingOff = true

    private class ApiError(val code: Int, val badKey: Boolean, val perDay: Boolean = false, val retryAfterMs: Long? = null) : Exception()

    private data class Answer(val language: String?, val lines: List<String>)

    /**
     * Gemini's translation of [lines] streamed (3.0.0): asked as plain text, one line per line
     * («n<TAB>translation»), starting at line [start] + 1 and going on to the end, then from the
     * first; each finished line is handed to [onLines] (by its position among [lines]) as it
     * arrives, so the ones being sung show within a second instead of after the whole lyrics.
     */
    private fun stream(model: String, apiKey: String, lines: List<String>, start: Int, onLines: (Map<Int, String>) -> Unit): Answer? {
        val order = (start until lines.size) + (0 until start)
        val prompt = buildString {
            appendLine("Traduce al español de España la letra de esta canción, línea por línea.")
            appendLine("- Una traducción natural que respete el sentido, el tono y las expresiones de cada línea, no palabra por palabra.")
            appendLine("- Tutea, como hablan las canciones. Deja igual los nombres propios y las palabras que no se traducen (oh, yeah…).")
            appendLine("- Una línea que mezcla español con otro idioma (\"Oye, don't go yet\") se traduce entera: \"Oye, no te vayas aún\". Solo se deja tal cual una línea que ya está toda en español.")
            appendLine("- Si toda la letra ya está en español, devuelve las líneas tal cual.")
            appendLine("Responde solo en texto plano, sin nada más:")
            appendLine("- Primera línea: IDIOMA<TAB>código ISO 639-1 del idioma original.")
            appendLine("- Después, una línea por cada línea de la letra: su número, un tabulador y su traducción.")
            appendLine("- Empieza por la línea ${order.first() + 1} y sigue en este orden: ${order.joinToString(", ") { (it + 1).toString() }}. Exactamente ${lines.size} líneas, sin juntar ni partir ninguna.")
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
                if (thinkingOff) put("thinkingConfig", buildJsonObject { put("thinkingBudget", 0) })
            })
            putJsonArray("safetySettings") {
                listOf("HARM_CATEGORY_HARASSMENT", "HARM_CATEGORY_HATE_SPEECH", "HARM_CATEGORY_SEXUALLY_EXPLICIT", "HARM_CATEGORY_DANGEROUS_CONTENT").forEach { c ->
                    add(buildJsonObject { put("category", c); put("threshold", "BLOCK_NONE") })
                }
            }
        }
        val request = Request.Builder()
            .url("${baseUrl}v1beta/models/$model:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .post(json.encodeToString(JsonObject.serializer(), body).toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val text = response.body?.string().orEmpty()
                if (response.code == 404) return null
                if (response.code == 400 && thinkingOff && "thinking" in text.lowercase()) {
                    thinkingOff = false
                    return stream(model, apiKey, lines, start, onLines)
                }
                throw ApiError(
                    response.code,
                    badKey = response.code in 401..403 || "API_KEY_INVALID" in text || "API key not valid" in text,
                    perDay = response.code == 429 && "PerDay" in text,
                    retryAfterMs = retryAfterMs(text),
                )
            }
            val source = response.body?.source() ?: return null
            val reader = StreamedLines(lines.size)
            while (true) {
                val event = source.readUtf8Line() ?: break
                if (!event.startsWith("data:")) continue
                val chunk = runCatching { json.parseToJsonElement(event.removePrefix("data:").trim()).jsonObject }.getOrNull() ?: continue
                val piece = chunk["candidates"]?.let { it as? JsonArray }?.firstOrNull()?.jsonObject
                    ?.get("content")?.jsonObject?.get("parts")?.let { it as? JsonArray }
                    ?.joinToString("") { (it.jsonObject["text"] as? JsonPrimitive)?.contentOrNull.orEmpty() }
                    ?: continue
                if (reader.add(piece)) onLines(reader.lines.toMap())
            }
            if (reader.finish()) onLines(reader.lines.toMap())
            if (reader.lines.size != lines.size) return Answer(reader.language, emptyList())
            return Answer(reader.language, (0 until lines.size).map { reader.lines.getValue(it) })
        }
    }

    /**
     * The streamed answer read as it comes: «IDIOMA<TAB>xx» and «n<TAB>translation» lines, a
     * line counted only once its end has arrived (or the answer has ended). Numbers outside the
     * lyrics, or repeated, are ignored.
     */
    internal class StreamedLines(private val count: Int) {
        val lines = LinkedHashMap<Int, String>()
        var language: String? = null
        private val pending = StringBuilder()

        /** Adds [piece]; true when a new line was completed. */
        fun add(piece: String): Boolean {
            pending.append(piece)
            var added = false
            while (true) {
                val end = pending.indexOf("\n")
                if (end < 0) break
                added = take(pending.substring(0, end)) || added
                pending.delete(0, end + 1)
            }
            return added
        }

        /** The last line, if the answer ended without its line break. */
        fun finish(): Boolean = take(pending.toString()).also { pending.setLength(0) }

        private fun take(raw: String): Boolean {
            val line = raw.trim().removePrefix("```").trim()
            if (line.isEmpty()) return false
            val tab = line.indexOf('\t').takeIf { it > 0 } ?: line.indexOf(' ').takeIf { it > 0 } ?: return false
            val head = line.substring(0, tab).trim().trimEnd('.', ':')
            val body = line.substring(tab + 1).trim()
            if (head.equals("IDIOMA", ignoreCase = true)) { language = body.take(5); return false }
            val n = head.toIntOrNull() ?: return false
            if (n !in 1..count || (n - 1) in lines) return false
            lines[n - 1] = body
            return true
        }
    }

    /** [got] (by sung line) put back by line of the lyrics, «…» where it has not come yet. */
    private fun partialLines(texts: List<String>, got: Map<Int, String>): List<String?> {
        val out = MutableList<String?>(texts.size) { null }
        sungLines(texts).forEachIndexed { i, (index, _) -> out[index] = got[i]?.trim() ?: PENDING }
        return out
    }

    internal companion object Align {
        /** Shown under a line whose translation is still on its way. */
        const val PENDING = "…"

        /** Google Translate's waits (seconds): it answers in well under one. */
        const val QUICK_READ_S = 8L
        const val QUICK_CALL_S = 12L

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
