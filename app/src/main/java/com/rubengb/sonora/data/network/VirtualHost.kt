package com.rubengb.sonora.data.network

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Every request built by the app targets this non-resolvable host (".invalid" is reserved by
 * RFC 2606). [EndpointInterceptor] rewrites it to the endpoint currently selected (LAN or WAN),
 * which lets the app change endpoint in the middle of a song without rebuilding anything.
 */
object VirtualHost {
    const val HOST = "sonora-server.invalid"
    const val BASE_URL = "http://$HOST/"

    fun isVirtual(url: HttpUrl): Boolean = url.host == HOST

    /**
     * Maps a virtual URL onto a real endpoint. The endpoint may contain a path prefix
     * (e.g. https://example.com/jellyfin), which is prepended to the request path.
     */
    fun rewrite(url: HttpUrl, endpoint: HttpUrl): HttpUrl {
        val prefix = endpoint.encodedPath.trimEnd('/')
        val path = prefix + url.encodedPath
        val builder = url.newBuilder()
            .scheme(endpoint.scheme)
            .host(endpoint.host)
            .port(endpoint.port)
            .encodedPath(if (path.isEmpty()) "/" else path)
        return builder.build()
    }

    /**
     * Normalises what the user typed: adds http:// when no scheme is given, drops trailing
     * slashes and any query/fragment. Returns null when it cannot be a valid URL.
     */
    fun normalizeUserUrl(input: String): HttpUrl? {
        val trimmed = input.trim().trimEnd('/')
        if (trimmed.isEmpty()) return null
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed else "http://$trimmed"
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        if (parsed.host.isBlank()) return null
        return parsed.newBuilder().query(null).fragment(null).build()
    }

    fun display(url: HttpUrl): String = url.toString().trimEnd('/')
}
