package com.rubengb.sonora.data.jellyfin

import android.content.Context
import android.os.Build
import com.rubengb.sonora.BuildConfig
import java.net.URLEncoder
import java.util.UUID

/**
 * Stable identity of this installation towards Jellyfin (shown in Dashboard → Devices).
 * The device id is random and not secret.
 */
class DeviceIdentity(context: Context) {
    private val prefs = context.getSharedPreferences("device_identity", Context.MODE_PRIVATE)

    val deviceId: String = prefs.getString(KEY_ID, null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString(KEY_ID, it).apply()
    }

    val deviceName: String = listOf(Build.MANUFACTURER, Build.MODEL)
        .filter { !it.isNullOrBlank() }
        .joinToString(" ")
        .ifBlank { "Android" }

    val clientName = "Sonora"
    val clientVersion: String = BuildConfig.VERSION_NAME

    /**
     * `Authorization: MediaBrowser Client="…", Device="…", DeviceId="…", Version="…", Token="…"`.
     * Values are URL-encoded; the server URL-decodes them.
     */
    fun authorizationHeader(token: String?): String = buildString {
        append("MediaBrowser ")
        append("Client=\"").append(enc(clientName)).append("\", ")
        append("Device=\"").append(enc(deviceName)).append("\", ")
        append("DeviceId=\"").append(enc(deviceId)).append("\", ")
        append("Version=\"").append(enc(clientVersion)).append("\"")
        if (!token.isNullOrBlank()) append(", Token=\"").append(enc(token)).append("\"")
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val KEY_ID = "device_id"
    }
}
