package com.rubengb.kalena.data.network

import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.AppException
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Adds the Jellyfin `Authorization` header — only to requests for our server (virtual host),
 * so the token can never leak to third-party services (e.g. optional external lyrics).
 * Detects expired/revoked tokens (HTTP 401) and reports them once.
 */
class AuthInterceptor(
    private val headerProvider: () -> String,
    private val onUnauthorized: () -> Unit,
    /** The server's real address now (LAN or WAN), also ours: see [isOurs]. */
    private val activeEndpoint: () -> okhttp3.HttpUrl? = { null },
) : Interceptor {
    /**
     * The virtual host, or the server's real address. A converted song (HLS) comes back with its
     * parts written relative to the real address the player read the list from, so those requests
     * went out without the header and Jellyfin answered 401 (Rubén's ALAC, 10-dic: «Jellyfin no ha
     * dejado reproducir»). Same scheme, host, port and base path as the active endpoint: the same server.
     */
    private fun isOurs(url: okhttp3.HttpUrl): Boolean {
        if (VirtualHost.isVirtual(url)) return true
        val e = activeEndpoint() ?: return false
        return url.scheme == e.scheme && url.host == e.host && url.port == e.port &&
            url.encodedPath.startsWith(e.encodedPath.trimEnd('/'))
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!isOurs(request.url)) return chain.proceed(request)
        val authed = request.newBuilder().header("Authorization", headerProvider()).build()
        val response = chain.proceed(authed)
        if (response.code == 401 && !request.url.encodedPath.endsWith("/AuthenticateByName")) {
            onUnauthorized()
        }
        return response
    }
}

/**
 * Rewrites the virtual host to the active endpoint. If the request fails because the endpoint
 * became unreachable (network change, server restart…), it asks [EndpointManager] to
 * re-resolve and retries idempotent requests once on the new endpoint. Audio streaming requests
 * go through here too, which is what lets playback continue after Wi-Fi ⇄ mobile data changes.
 */
class EndpointInterceptor(
    private val endpoints: EndpointManager,
    private val waitForEndpointMs: Long = 8_000L,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!VirtualHost.isVirtual(request.url)) return chain.proceed(request)

        val endpoint = endpoints.awaitEndpointBlocking(waitForEndpointMs)
            ?: throw AppException(currentError())
        val generation = endpoints.currentGeneration()
        try {
            return chain.proceed(rewrite(request, endpoint))
        } catch (e: IOException) {
            if (chain.call().isCanceled() || !isConnectivityFailure(e)) throw e
            endpoints.reportFailure(endpoint, hard = isHardFailure(e))
            if (!request.isIdempotent()) throw e
            val next = endpoints.awaitNewerEndpointBlocking(generation, waitForEndpointMs) ?: throw e
            return chain.proceed(rewrite(request, next))
        }
    }

    private fun currentError(): AppError = when (val s = endpoints.state.value) {
        is ConnectionState.Offline -> AppError.NoNetwork
        is ConnectionState.Unreachable -> s.error
        else -> AppError.ServerUnreachable
    }

    private fun rewrite(request: Request, endpoint: okhttp3.HttpUrl): Request =
        request.newBuilder().url(VirtualHost.rewrite(request.url, endpoint)).build()

    private fun Request.isIdempotent() = method == "GET" || method == "HEAD"

    /** The address is certainly not usable from this network (vs. a slow or reset connection). */
    private fun isHardFailure(e: IOException): Boolean =
        e is ConnectException || e is NoRouteToHostException || e is UnknownHostException

    private fun isConnectivityFailure(e: IOException): Boolean = when (e) {
        is ConnectException, is NoRouteToHostException, is UnknownHostException,
        is SocketTimeoutException, is SocketException -> true
        is InterruptedIOException -> e.message?.contains("timeout", ignoreCase = true) == true
        else -> e.message?.contains("unexpected end of stream", ignoreCase = true) == true
    }
}
