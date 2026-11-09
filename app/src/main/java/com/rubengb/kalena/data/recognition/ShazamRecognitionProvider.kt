package com.rubengb.kalena.data.recognition

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * «Identificar canción» with Shazam, as SongRec does it (Jorge's list of 8-nov: AudD is not viable,
 * «como hace SongRec»): the clip's signature is computed on the phone ([ShazamSignatureGenerator])
 * and only that goes to Shazam's public recognition address, the one its Android app uses. Free and
 * without any key; being Shazam's own and not an offered API, it could change one day (then this is
 * what to look at). One request per [identify], never retried on its own.
 */
class ShazamRecognitionProvider(
    baseClient: OkHttpClient,
    private val json: Json,
) : RecognitionProvider {

    override val name = "shazam"

    private val client = baseClient.newBuilder()
        .retryOnConnectionFailure(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    override suspend fun availability(): ProviderAvailability = ProviderAvailability.Ready

    override suspend fun identify(clip: AudioClip): ProviderResult = withContext(Dispatchers.Default) {
        val signature = signatureOf(clip) ?: return@withContext ProviderResult.Error(RecognitionError.AUDIO_REJECTED, mapOf("reason" to "no peaks"))
        withContext(Dispatchers.IO) { send(signature.first, signature.second) }
    }

    /** The signature (Shazam's «uri» and its length in ms) of a WAV clip, or null if it says nothing. */
    internal fun signatureOf(clip: AudioClip): Pair<String, Long>? {
        val wav = clip.wav
        if (wav.size <= AudioClip.WAV_HEADER_BYTES) return null
        val rate = (wav[24].toInt() and 0xff) or ((wav[25].toInt() and 0xff) shl 8) or ((wav[26].toInt() and 0xff) shl 16) or ((wav[27].toInt() and 0xff) shl 24)
        val count = (wav.size - AudioClip.WAV_HEADER_BYTES) / 2
        val pcm = ShortArray(count) { i ->
            val at = AudioClip.WAV_HEADER_BYTES + i * 2
            ((wav[at].toInt() and 0xff) or (wav[at + 1].toInt() shl 8)).toShort()
        }
        val s16k = resampleTo16k(pcm, rate).let { if (it.size > MAX_SAMPLES) it.copyOf(MAX_SAMPLES) else it }
        val gen = ShazamSignatureGenerator().apply { feed(s16k) }
        if (gen.peakCount == 0) return null
        val uri = "data:audio/vnd.shazam.sig;base64," + java.util.Base64.getEncoder().encodeToString(gen.encode())
        return uri to gen.sampleMs
    }

    private suspend fun send(uri: String, sampleMs: Long): ProviderResult {
        val now = System.currentTimeMillis()
        val body = buildJsonObject {
            putJsonObject("geolocation") { put("altitude", 300); put("latitude", 40.4); put("longitude", -3.7) }
            putJsonObject("signature") { put("samplems", sampleMs); put("timestamp", now); put("uri", uri) }
            put("timestamp", now)
            put("timezone", "Europe/Madrid")
        }.toString()
        val a = UUID.randomUUID().toString().uppercase()
        val b = UUID.randomUUID().toString().uppercase()
        val request = Request.Builder()
            .url("https://amp.shazam.com/discovery/v5/es/ES/android/-/tag/$a/$b?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3")
            .header("User-Agent", USER_AGENT)
            .header("Content-Language", "es_ES")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        val response = try {
            client.newCall(request).await()
        } catch (e: IOException) {
            return ProviderResult.Error(networkError(e), mapOf("exception" to e.javaClass.simpleName))
        }
        response.use { r ->
            val text = try { r.body?.string().orEmpty() } catch (e: IOException) {
                return ProviderResult.Error(networkError(e), mapOf("http" to r.code.toString()))
            }
            if (!r.isSuccessful) {
                return ProviderResult.Error(if (r.code == 429) RecognitionError.RATE_LIMITED else RecognitionError.SERVICE, mapOf("http" to r.code.toString()))
            }
            return ShazamResponseParser.parse(json, text)
        }
    }

    private fun networkError(e: IOException): RecognitionError = when (e) {
        is UnknownHostException, is ConnectException -> RecognitionError.NO_INTERNET
        is InterruptedIOException -> RecognitionError.TIMEOUT
        else -> RecognitionError.SERVICE
    }

    private companion object {
        /** Shazam reads at most about 12 s. */
        const val MAX_SAMPLES = 16000 * 12
        const val USER_AGENT = "Dalvik/2.1.0 (Linux; U; Android 14; SM-S918B Build/UP1A.231005.007)"
    }
}

/** Reads Shazam's answer: `track` (title, subtitle = artist, images, isrc, the SONG section's metadata, hub links). */
object ShazamResponseParser {
    fun parse(json: Json, body: String): ProviderResult {
        val root = try { json.parseToJsonElement(body) as? JsonObject } catch (e: Exception) { null }
            ?: return ProviderResult.Error(RecognitionError.INVALID_RESPONSE)
        val track = root["track"] as? JsonObject
            ?: return ProviderResult.NoMatch(mapOf("matches" to ((root["matches"] as? JsonArray)?.size ?: 0).toString()))
        val title = track.str("title")?.takeIf { it.isNotBlank() } ?: return ProviderResult.NoMatch(mapOf("track" to "no title"))
        val artist = track.str("subtitle")?.takeIf { it.isNotBlank() } ?: return ProviderResult.NoMatch(mapOf("track" to "no artist"))
        val images = track["images"] as? JsonObject
        val meta = (track["sections"] as? JsonArray).orEmpty()
            .mapNotNull { it as? JsonObject }
            .firstOrNull { it.str("type") == "SONG" }
            ?.let { (it["metadata"] as? JsonArray).orEmpty().mapNotNull { m -> m as? JsonObject } }
            .orEmpty()
        fun metaOf(vararg names: String) = meta.firstOrNull { m -> names.any { n -> m.str("title").equals(n, ignoreCase = true) } }?.str("text")?.takeIf { it.isNotBlank() }
        // Every «uri» in the hub (Apple Music's page and its preview among them).
        val uris = ArrayList<String>()
        fun collect(e: kotlinx.serialization.json.JsonElement?) {
            when (e) {
                is JsonObject -> { e.str("uri")?.let(uris::add); e.values.forEach(::collect) }
                is JsonArray -> e.forEach(::collect)
                else -> Unit
            }
        }
        collect(track["hub"])
        val preview = uris.firstOrNull { it.startsWith("https://") && (it.contains(".m4a") || it.contains("audio-ssl")) }
        val apple = uris.firstOrNull { it.startsWith("https://music.apple.com") }
        val cover = (images?.str("coverarthq") ?: images?.str("coverart"))?.takeIf { it.startsWith("https://") }
        return ProviderResult.Match(
            RecognizedSong(
                title = title,
                artist = artist,
                album = metaOf("Album", "Álbum"),
                releaseDate = metaOf("Released", "Publicado", "Lanzamiento"),
                label = metaOf("Label", "Sello", "Discográfica"),
                artworkUrl = cover,
                isrc = track.str("isrc"),
                appleMusicUrl = apple,
                previewUrl = preview,
            ),
            mapOf("shazam_key" to track.str("key"), "matches" to ((root["matches"] as? JsonArray)?.size ?: 0).toString()),
        )
    }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
    private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response)
        override fun onFailure(call: Call, e: IOException) { if (!cont.isCancelled) cont.resumeWithException(e) }
    })
}
