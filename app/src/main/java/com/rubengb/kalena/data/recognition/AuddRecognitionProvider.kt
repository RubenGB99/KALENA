package com.rubengb.kalena.data.recognition

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Where AudD requests are sent and how they are authorised. Today [DirectAuddEndpoint]: AudD
 * itself with the test token kept on the device. Later, Kalena's own server (e.g. a Cloudflare
 * Worker that adds the token) only needs another implementation; the provider, the service and
 * the UI stay the same.
 */
interface AuddEndpoint {
    /** Null when it is not set up. */
    suspend fun target(): AuddTarget?

    suspend fun isQuotaExhausted(): Boolean

    /** AudD said there are no requests left. */
    suspend fun onQuotaExhausted()
}

/** URL plus the extra form fields / headers that authorise the request. Never printed. */
class AuddTarget(val url: String, val formFields: Map<String, String> = emptyMap(), val headers: Map<String, String> = emptyMap()) {
    override fun toString() = "AuddTarget(url=$url)"
}

/** AudD called directly with the token stored on the device (test phase). */
class DirectAuddEndpoint(private val tokens: AuddTokenStore) : AuddEndpoint {
    override suspend fun target(): AuddTarget? =
        tokens.token()?.takeIf { it.isNotBlank() }?.let { AuddTarget(AUDD_API_URL, formFields = mapOf("api_token" to it)) }

    override suspend fun isQuotaExhausted() = tokens.isQuotaExhausted()

    override suspend fun onQuotaExhausted() = tokens.markQuotaExhausted()

    companion object {
        const val AUDD_API_URL = "https://api.audd.io/"
    }
}

/**
 * AudD's standard recognition endpoint (short clips): one multipart POST with the clip and
 * `return=apple_music,spotify`, `market=es`. Exactly one request per [identify]: the client
 * never retries on its own (a failure is reported and the user decides whether to try again).
 */
class AuddRecognitionProvider(
    baseClient: OkHttpClient,
    private val json: Json,
    private val endpoint: AuddEndpoint,
    private val market: String = "es",
    /** Only HTTPS is accepted (false only for local tests). */
    private val requireHttps: Boolean = true,
) : RecognitionProvider {

    override val name = "audd"

    override val needsToken = true

    private val client = baseClient.newBuilder()
        .retryOnConnectionFailure(false)
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    override suspend fun availability(): ProviderAvailability = when {
        endpoint.target() == null -> ProviderAvailability.NotConfigured
        endpoint.isQuotaExhausted() -> ProviderAvailability.Unavailable(RecognitionError.QUOTA_EXHAUSTED)
        else -> ProviderAvailability.Ready
    }

    // Network and parsing off the main thread (the answer is read where the call resumes).
    override suspend fun identify(clip: AudioClip): ProviderResult = withContext(Dispatchers.IO) { send(clip) }

    private suspend fun send(clip: AudioClip): ProviderResult {
        val target = endpoint.target() ?: return ProviderResult.Error(RecognitionError.NOT_CONFIGURED)
        val url = target.url.toHttpUrlOrNull()
        if (url == null || (requireHttps && !url.isHttps)) return ProviderResult.Error(RecognitionError.NOT_CONFIGURED)
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .apply { target.formFields.forEach { (key, value) -> addFormDataPart(key, value) } }
            .addFormDataPart("return", "apple_music,spotify")
            .addFormDataPart("market", market)
            .addFormDataPart("file", "clip.wav", clip.wav.toRequestBody("audio/wav".toMediaType()))
            .build()
        val request = Request.Builder()
            .url(url)
            .post(body)
            .apply { target.headers.forEach { (key, value) -> header(key, value) } }
            .build()
        val response = try {
            client.newCall(request).await()
        } catch (e: IOException) {
            return ProviderResult.Error(networkError(e), mapOf("exception" to e.javaClass.simpleName))
        }
        response.use { r ->
            val text = try {
                r.body?.string().orEmpty()
            } catch (e: IOException) {
                return ProviderResult.Error(networkError(e), mapOf("http" to r.code.toString(), "exception" to e.javaClass.simpleName))
            }
            if (!r.isSuccessful) {
                val kind = if (r.code == 429) RecognitionError.RATE_LIMITED else RecognitionError.SERVICE
                return ProviderResult.Error(kind, mapOf("http" to r.code.toString()))
            }
            val result = AuddResponseParser.parse(json, text)
            if (result is ProviderResult.Error && result.kind == RecognitionError.QUOTA_EXHAUSTED) endpoint.onQuotaExhausted()
            return result
        }
    }

    private fun networkError(e: IOException): RecognitionError = when (e) {
        is UnknownHostException, is ConnectException -> RecognitionError.NO_INTERNET
        is InterruptedIOException -> RecognitionError.TIMEOUT
        else -> RecognitionError.SERVICE
    }
}

/** Runs the call on OkHttp's threads; cancelling the coroutine cancels the request. */
private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onResponse(call: Call, response: Response) = cont.resume(response)
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }
    })
}

/**
 * Reads AudD's answer. Only fields of the official response are used (top level: artist,
 * title, album, release_date, label, timecode, song_link; `apple_music` and `spotify` blocks);
 * anything missing stays null. There is no confidence score in this endpoint, so none is made up.
 */
object AuddResponseParser {

    fun parse(json: Json, body: String): ProviderResult {
        val root = try {
            json.parseToJsonElement(body) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return ProviderResult.Error(RecognitionError.INVALID_RESPONSE)
        return when (root.string("status")) {
            "success" -> {
                val result = root["result"]
                if (result == null || result is JsonNull) {
                    ProviderResult.NoMatch(mapOf("result" to "null"))
                } else {
                    val song = (result as? JsonObject)?.let(::song)
                    if (song == null) {
                        ProviderResult.NoMatch(mapOf("result" to "no public metadata"))
                    } else {
                        ProviderResult.Match(song, diagnostics(result))
                    }
                }
            }
            "error" -> {
                val error = root["error"] as? JsonObject
                val code = error?.long("error_code")?.toInt()
                ProviderResult.Error(errorKind(code), mapOf("error_code" to code?.toString(), "error_message" to error?.string("error_message")))
            }
            else -> ProviderResult.Error(RecognitionError.INVALID_RESPONSE)
        }
    }

    /** AudD's documented error codes. */
    fun errorKind(code: Int?): RecognitionError = when (code) {
        900, 903, 904, 905 -> RecognitionError.AUTHENTICATION
        // 901: no token or free quota reached (a token is always sent); 902: limit reached.
        901, 902 -> RecognitionError.QUOTA_EXHAUSTED
        611 -> RecognitionError.RATE_LIMITED
        // 300: could not fingerprint (clip too short), 400: file too large, 500: unsupported format.
        300, 400, 500 -> RecognitionError.AUDIO_REJECTED
        else -> RecognitionError.SERVICE
    }

    private fun song(result: JsonObject): RecognizedSong? {
        val title = result.string("title")?.takeIf { it.isNotBlank() } ?: return null
        val artist = result.string("artist")?.takeIf { it.isNotBlank() } ?: return null
        val apple = result["apple_music"] as? JsonObject
        val spotify = result["spotify"] as? JsonObject
        val spotifyAlbum = spotify?.get("album") as? JsonObject
        val artwork = (apple?.get("artwork") as? JsonObject)?.string("url")
            ?.replace("{w}", "600")?.replace("{h}", "600")
            ?: ((spotifyAlbum?.get("images") as? JsonArray)?.firstOrNull() as? JsonObject)?.string("url")
            ?: result.string("song_link")?.takeIf { it.toHttpUrlOrNull()?.host == "lis.tn" }?.let { "$it?thumb" }
        return RecognizedSong(
            title = title,
            artist = artist,
            album = result.string("album")?.takeIf { it.isNotBlank() },
            releaseDate = result.string("release_date")?.takeIf { it.isNotBlank() },
            label = result.string("label")?.takeIf { it.isNotBlank() },
            artworkUrl = artwork?.takeIf { it.startsWith("https://") },
            isrc = apple?.string("isrc")?.takeIf { it.isNotBlank() },
            durationMs = apple?.long("durationInMillis"),
            appleMusicUrl = apple?.string("url"),
            // Apple Music's preview first (the most reliable), else Spotify's when it has one.
            previewUrl = ((apple?.get("previews") as? JsonArray)?.firstOrNull() as? JsonObject)?.string("url")?.takeIf { it.startsWith("https://") }
                ?: spotify?.string("preview_url")?.takeIf { it.startsWith("https://") },
            spotify = spotify?.let { s ->
                SpotifyTrack(
                    id = s.string("id"),
                    url = (s["external_urls"] as? JsonObject)?.string("spotify"),
                    name = s.string("name"),
                    artists = (s["artists"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.string("name") },
                    album = spotifyAlbum?.string("name"),
                    isrc = (s["external_ids"] as? JsonObject)?.string("isrc"),
                    durationMs = s.long("duration_ms"),
                )
            },
        )
    }

    /** Extra fields kept with the test record (to judge versions); never shown as confidence. */
    private fun diagnostics(result: JsonObject): Map<String, String?> {
        val apple = result["apple_music"] as? JsonObject
        return mapOf(
            "timecode" to result.string("timecode"),
            "song_link" to result.string("song_link"),
            "apple_music_name" to apple?.string("name"),
            "apple_music_artist" to apple?.string("artistName"),
            "apple_music_album" to apple?.string("albumName"),
        )
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.let { it.longOrNull ?: it.contentOrNull?.toLongOrNull() }

    private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()
}
