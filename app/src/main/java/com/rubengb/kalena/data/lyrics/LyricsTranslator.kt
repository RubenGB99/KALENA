package com.rubengb.kalena.data.lyrics

import com.rubengb.kalena.data.jellyfin.JellyfinApi
import com.rubengb.kalena.data.session.SessionManager
import com.rubengb.kalena.domain.model.Lyrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    private val client: OkHttpClient,
    private val json: Json,
    private val keys: GeminiKeyStore,
    private val api: JellyfinApi,
    private val session: SessionManager,
    private val dir: File,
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

    private val memory = HashMap<String, Translation>()
    private val mutex = Mutex()

    suspend fun translate(songId: String, lyrics: Lyrics): Result = mutex.withLock {
        val texts = lyrics.lines.map { it.text.trim() }
        val key = cacheKey(songId, texts)
        memory[key]?.let { return@withLock Result.Done(it) }
        readLocal(key)?.let { memory[key] = it; return@withLock Result.Done(it) }
        readJellyfin(songId, key)?.let { saveLocal(key, it); memory[key] = it; return@withLock Result.Done(it) }
        val apiKey = keys.key() ?: return@withLock Result.NoKey
        if (keys.invalid.first()) return@withLock Result.KeyRefused
        if (keys.exhaustedDay.first() == today()) return@withLock Result.DayUsedUp
        val result = gemini(apiKey, texts)
        if (result is Result.Done) {
            memory[key] = result.translation
            saveLocal(key, result.translation)
            saveJellyfin(songId, key, result.translation)
        }
        result
    }

    private suspend fun gemini(apiKey: String, texts: List<String>): Result = withContext(Dispatchers.IO) {
        val sung = sungLines(texts)
        if (sung.isEmpty()) return@withContext Result.Done(Translation(texts.map { null }))
        var lastError: Int? = null
        // The newest Flash model; its lighter sibling if that one is not available to the key.
        for (model in MODELS) {
            try {
                val answer = request(model, apiKey, sung.map { it.value }) ?: continue
                if (answer.lines.size != sung.size) continue
                return@withContext Result.Done(align(texts, answer.lines, answer.language))
            } catch (e: ApiError) {
                lastError = e.code
                when (e.code) {
                    400, 401, 403 -> if (e.badKey) { keys.markInvalid(); return@withContext Result.KeyRefused }
                    429 -> continue
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@withContext Result.Failed("No se ha podido conectar con Gemini. Comprueba la conexión.")
            }
        }
        if (lastError == 429) { keys.markExhausted(today()); Result.DayUsedUp }
        else Result.Failed("Gemini no ha podido traducir la letra. Inténtalo más tarde.")
    }

    private class ApiError(val code: Int, val badKey: Boolean) : Exception()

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
                throw ApiError(response.code, badKey = response.code in 401..403 || "API_KEY_INVALID" in text || "API key not valid" in text)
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

        /** Changes with the prompt, so translations kept from an older one are asked again. */
        const val CACHE_VERSION = "v2\n"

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

    private suspend fun readJellyfin(songId: String, key: String): Translation? = withContext(Dispatchers.IO) {
        try {
            val userId = session.activeSession()?.userId ?: return@withContext null
            val custom = api.displayPreferences(prefsId(songId), userId, CLIENT)["CustomPrefs"] as? JsonObject ?: return@withContext null
            if ((custom["key"] as? JsonPrimitive)?.contentOrNull != key) return@withContext null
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
