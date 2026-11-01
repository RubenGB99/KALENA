package com.rubengb.kalena.data.network

import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.data.jellyfin.dto.PublicSystemInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

sealed interface ProbeResult {
    data class Reachable(val info: PublicSystemInfo, val latencyMs: Long) : ProbeResult
    /** [detail]: what failed underneath (the kind of error), for the connection log. */
    data class Failed(val error: AppError, val detail: String? = null) : ProbeResult
}

interface EndpointProber {
    suspend fun probe(endpoint: HttpUrl, timeoutMs: Long): ProbeResult
}

/**
 * Checks *real* reachability of an endpoint with `GET /System/Info/Public` (no authentication
 * needed). Uses its own bare client so it is never affected by the endpoint rewriting.
 */
class HttpEndpointProber(
    baseClient: OkHttpClient,
    private val json: Json,
) : EndpointProber {

    // Every check opens a fresh connection and closes it (Jorge's review of 2.57.0): it shared
    // the app's pool before, and after a while in the background or with the screen locked the
    // kept connections are dead (the Wi-Fi slept, the router forgot them) though they look fine;
    // a check on one of them waited its whole time for an answer that never came, the home
    // address looked down and Kalena said it could not contact the server.
    private val client = baseClient.newBuilder()
        .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
        .retryOnConnectionFailure(false)
        .build()

    override suspend fun probe(endpoint: HttpUrl, timeoutMs: Long): ProbeResult = withContext(Dispatchers.IO) {
        val url = VirtualHost.rewrite("${VirtualHost.BASE_URL}System/Info/Public".toHttpUrl(), endpoint)
        val call = client.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs + 500, TimeUnit.MILLISECONDS)
            .build()
            .newCall(Request.Builder().url(url).header("Accept", "application/json").build())
        val start = System.nanoTime()
        try {
            call.execute().use { response ->
                val latency = (System.nanoTime() - start) / 1_000_000
                if (!response.isSuccessful) return@withContext ProbeResult.Failed(AppError.Server(response.code))
                val body = response.body?.string().orEmpty()
                val info = try {
                    json.decodeFromString(PublicSystemInfo.serializer(), body)
                } catch (_: Exception) {
                    return@withContext ProbeResult.Failed(AppError.NotJellyfin)
                }
                if (info.id.isNullOrBlank()) ProbeResult.Failed(AppError.NotJellyfin)
                else ProbeResult.Reachable(info, latency)
            }
        } catch (e: Exception) {
            ProbeResult.Failed(AppError.from(e), e.javaClass.simpleName)
        }
    }
}
