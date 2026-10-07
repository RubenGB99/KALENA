package com.rubengb.kalena.data.jellyfin

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.rubengb.kalena.BuildConfig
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

    /** The device's own name (Ajustes → Acerca del teléfono), e.g. «Galaxy Tab S10 FE». */
    private val model: String = (
        try {
            Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
        } catch (_: Exception) {
            null
        }
        )?.takeIf { it.isNotBlank() }
        ?: listOf(Build.MANUFACTURER, Build.MODEL).filter { !it.isNullOrBlank() }.joinToString(" ").ifBlank { "Android" }

    /** First name of the person using Kalena here (set once known), for «Tab S10 FE de Rubén». */
    @Volatile
    var ownerName: String? = null

    /** How this device is called in Kalena Connect and in Jellyfin: «S26 Ultra de Rubén». */
    val deviceName: String get() = DeviceNames.withOwner(model, ownerName)

    val clientName = "Kalena"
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

/** Names of devices as Kalena shows them: short, and with whose they are. */
object DeviceNames {
    /**
     * «Galaxy Tab S10 FE» + «Rubén» → «Tab S10 FE de Rubén». A name that already says whose it is
     * («S26 Ultra de Jorge») is kept just as it is in Android, never «S26 Ultra de Jorge de JorgeLion».
     */
    fun withOwner(name: String, owner: String?): String {
        val trimmed = name.trim()
        if (OWNED.containsMatchIn(trimmed)) return trimmed
        val short = trimmed.replace(Regex("^(?i)(samsung\\s+)?galaxy\\s+"), "").ifBlank { trimmed }
        val first = owner?.trim()?.split(' ')?.firstOrNull()?.takeIf { it.isNotBlank() } ?: return short
        if (short.contains(first, ignoreCase = true)) return short
        return "$short de $first"
    }

    /** «… de Jorge», «… del Rubén», «…'s Phone»: the name already carries its owner. */
    private val OWNED = Regex("(?i)(\\s(de|del)\\s+\\S.*$)|('s\\s)")
}
