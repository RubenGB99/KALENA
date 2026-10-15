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
 * original. Translated by DeepL with the person's own key (Ajustes → Letras), the whole lyrics in
 * one request so each line is translated knowing the rest (more exact than line by line), with
 * «tú» (informal, as songs speak). Each song is translated once: the translation is kept on the
 * device and in the person's Jellyfin account (its per-user storage), so other devices and later
 * plays spend nothing. Lyrics already in Spanish are not translated.
 */
class LyricsTranslator(
    private val client: OkHttpClient,
    private val json: Json,
    private val keys: DeeplKeyStore,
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
        data object MonthUsedUp : Result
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
        if (keys.exhaustedMonth.first() == month()) return@withLock Result.MonthUsedUp
        val result = deepl(apiKey, texts)
        if (result is Result.Done) {
            memory[key] = result.translation
            saveLocal(key, result.translation)
            saveJellyfin(songId, key, result.translation)
        }
        result
    }

    private suspend fun deepl(apiKey: String, texts: List<String>): Result = withContext(Dispatchers.IO) {
        val sung = sungLines(texts)
        if (sung.isEmpty()) return@withContext Result.Done(Translation(texts.map { null }))
        val host = if (apiKey.endsWith(":fx")) "https://api-free.deepl.com" else "https://api.deepl.com"
        try {
            // The whole lyrics as one text, a line each, so DeepL sees the context; if it does not
            // come back with as many lines, line by line (still in one request).
            val whole = request(host, apiKey, listOf(sung.joinToString("\n") { it.value }))
            val joined = whole.first.firstOrNull()?.split("\n")?.map { it.trim() }
            val (lines, source) = if (joined != null && joined.size == sung.size) joined to whole.second
            else request(host, apiKey, sung.map { it.value }).let { it.first.map(String::trim) to it.second }
            Result.Done(align(texts, lines, source))
        } catch (e: DeeplError) {
            when (e.code) {
                403 -> { keys.markInvalid(); Result.KeyRefused }
                456 -> { keys.markExhausted(month()); Result.MonthUsedUp }
                else -> Result.Failed("DeepL no ha podido traducir la letra (${e.code}). Inténtalo más tarde.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.Failed("No se ha podido conectar con DeepL. Comprueba la conexión.")
        }
    }

    private class DeeplError(val code: Int) : Exception()

    internal companion object Align {
        /** The lines with words to translate (not empty ones nor «♪»), with their index. */
        fun sungLines(texts: List<String>) = texts.withIndex().filter { (_, t) -> t.isNotBlank() && t.any { it.isLetter() } }

        /** [translated] (one per sung line) put back by line; a line DeepL left as it was shows nothing. */
        fun align(texts: List<String>, translated: List<String>, source: String?): Translation {
            if (source?.uppercase()?.startsWith("ES") == true) return Translation(texts.map { null }, alreadySpanish = true)
            val out = MutableList<String?>(texts.size) { null }
            sungLines(texts).forEachIndexed { i, (index, original) ->
                out[index] = translated.getOrNull(i)?.trim()?.takeIf { it.isNotBlank() && !it.equals(original, ignoreCase = true) }
            }
            return Translation(out)
        }
    }

    /** DeepL's translations of [texts] and the language it detected. */
    private fun request(host: String, apiKey: String, texts: List<String>): Pair<List<String>, String?> {
        val body = buildJsonObject {
            putJsonArray("text") { texts.forEach { add(JsonPrimitive(it)) } }
            put("target_lang", "ES")
            // Songs speak with «tú».
            put("formality", "prefer_less")
            put("preserve_formatting", true)
        }
        val request = Request.Builder()
            .url("$host/v2/translate")
            .header("Authorization", "DeepL-Auth-Key $apiKey")
            .post(json.encodeToString(JsonObject.serializer(), body).toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw DeeplError(response.code)
            val obj = json.parseToJsonElement(response.body!!.string()).jsonObject
            val items = (obj["translations"] as? JsonArray).orEmpty().map { it.jsonObject }
            return items.map { it["text"]?.jsonPrimitive?.contentOrNull.orEmpty() } to
                items.firstOrNull()?.get("detected_source_language")?.jsonPrimitive?.contentOrNull
        }
    }

    // ------------------------------------------------------------------ Kept translations

    private fun cacheKey(songId: String, texts: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(texts.joinToString("\n").toByteArray())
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

    private fun month(): String = java.text.SimpleDateFormat("yyyy-MM", java.util.Locale.ROOT).format(java.util.Date())

    private val CLIENT = "kalena"
    private val PART_SIZE = 4_000
}
