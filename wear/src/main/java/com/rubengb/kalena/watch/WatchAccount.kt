package com.rubengb.kalena.watch

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Small values kept encrypted on the watch (watch 1.8.0): with a key of Android's own keystore,
 * which never leaves the watch's secure hardware. Only the access token of the watch's session
 * is kept here; never a password, never in any log.
 */
internal object SecureStore {
    private const val KEY = "kalena_watch_session"
    private const val PREFS = "kalena_secure"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getEntry(KEY, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(KEY, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    fun put(context: Context, name: String, value: String?) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (value == null) {
            prefs.edit().remove(name).apply()
            return
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(value.toByteArray())
        prefs.edit().putString(name, Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    fun get(context: Context, name: String): String? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(name, null) ?: return null
        return runCatching {
            val sealed = Base64.decode(raw, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed, 0, 12))
            String(cipher.doFinal(sealed, 12, sealed.size - 12))
        }.getOrNull()
    }
}

/** The watch's own session in Jellyfin: where, who, and its access (kept encrypted). */
@Serializable
data class WatchSession(val server: String, val userId: String, val userName: String, val token: String)

/**
 * The watch's own session in Jellyfin (watch 1.8.0, Jorge's note of 21-oct, 2A): with it the watch
 * plays and downloads music by itself, over its Wi-Fi, without the phone. It is made with Jellyfin's
 * «Quick Connect»: the watch asks for a code, the phone approves it with its own session (through
 * Wear OS's encrypted channel) and the watch gets its own access. No password is ever on the watch;
 * the access is kept encrypted ([SecureStore]) and can be closed from the watch's settings.
 */
object WatchAccount {
    private val json = Json { ignoreUnknownKeys = true }

    private val _session = MutableStateFlow<WatchSession?>(null)
    val session: StateFlow<WatchSession?> = _session.asStateFlow()
    @Volatile private var loaded = false

    /** The session kept on the watch, read once. */
    fun load(context: Context): WatchSession? {
        if (!loaded) synchronized(this) {
            if (!loaded) {
                _session.value = SecureStore.get(context, "session")?.let { runCatching { json.decodeFromString(WatchSession.serializer(), it) }.getOrNull() }
                loaded = true
            }
        }
        return _session.value
    }

    /** This watch's id for Jellyfin (made once, random; nothing about the person). */
    fun deviceId(context: Context): String {
        val prefs = context.getSharedPreferences("kalena", Context.MODE_PRIVATE)
        prefs.getString("deviceId", null)?.let { return it }
        val id = "kalena-watch-" + UUID.randomUUID().toString().replace("-", "")
        prefs.edit().putString("deviceId", id).apply()
        return id
    }

    /** The header Jellyfin expects from the watch ([token] null: before having a session). */
    fun header(context: Context, token: String?): String =
        "MediaBrowser Client=\"Kalena Reloj\", Device=\"${Build.MODEL.replace("\"", "")}\", DeviceId=\"${deviceId(context)}\", Version=\"$VERSION\"" +
            (token?.let { ", Token=\"$it\"" } ?: "")

    /** The header with the watch's own session, or null without one. */
    fun authorization(context: Context): String? = load(context)?.let { header(context, it.token) }

    /** Steps of connecting, for the settings screen. */
    sealed interface Step {
        data object Asking : Step
        data class Code(val code: String) : Step
        data class Done(val userName: String) : Step
        data class Failed(val message: String) : Step
    }

    /**
     * Connects the watch: the first of [servers] that answers gives a «Quick Connect» code,
     * [approve] has the phone approve it, and the watch waits (a minute at most) for its access.
     * [onStep] says how it goes.
     */
    suspend fun connect(
        context: Context,
        servers: List<String>,
        approve: suspend (code: String) -> String?,
        onStep: (Step) -> Unit,
    ) = withContext(Dispatchers.IO) {
        onStep(Step.Asking)
        val server = servers.firstOrNull { reachable(it) } ?: return@withContext onStep(Step.Failed("El reloj no llega al servidor. Conéctalo a la wifi de casa."))
        val start = runCatching { post(context, server + "QuickConnect/Initiate", null, null) }.getOrElse {
            return@withContext onStep(Step.Failed("Activa «Conexión rápida» en Jellyfin (Panel → General)."))
        }
        val secret = start["Secret"]?.jsonPrimitive?.content ?: return@withContext onStep(Step.Failed("Jellyfin no ha dado un código."))
        val code = start["Code"]?.jsonPrimitive?.content ?: return@withContext onStep(Step.Failed("Jellyfin no ha dado un código."))
        onStep(Step.Code(code))
        approve(code)?.let { return@withContext onStep(Step.Failed(it)) }
        var done = false
        repeat(QUICK_CONNECT_TRIES) {
            if (done) return@repeat
            val state = runCatching { get(context, server + "QuickConnect/Connect?secret=$secret", null) }.getOrNull()
            if (state?.get("Authenticated")?.jsonPrimitive?.content == "true") done = true else delay(QUICK_CONNECT_WAIT_MS)
        }
        if (!done) return@withContext onStep(Step.Failed("No se ha podido conectar. Inténtalo otra vez."))
        val auth = runCatching {
            post(context, server + "Users/AuthenticateWithQuickConnect", null, JsonObject(mapOf("Secret" to JsonPrimitive(secret))))
        }.getOrElse { return@withContext onStep(Step.Failed("Jellyfin no ha dado acceso al reloj.")) }
        val token = auth["AccessToken"]?.jsonPrimitive?.content
        val user = auth["User"]?.jsonObject
        val userId = user?.get("Id")?.jsonPrimitive?.content
        if (token == null || userId == null) return@withContext onStep(Step.Failed("Jellyfin no ha dado acceso al reloj."))
        val session = WatchSession(server, userId, user["Name"]?.jsonPrimitive?.content.orEmpty(), token)
        SecureStore.put(context, "session", json.encodeToString(WatchSession.serializer(), session))
        _session.value = session
        onStep(Step.Done(session.userName))
    }

    /** Closes the watch's session in Jellyfin and forgets it here (downloads stay until removed). */
    suspend fun disconnect(context: Context) = withContext(Dispatchers.IO) {
        val s = load(context)
        if (s != null) runCatching { post(context, s.server + "Sessions/Logout", s.token, null) }
        SecureStore.put(context, "session", null)
        _session.value = null
    }

    private fun reachable(server: String): Boolean = runCatching {
        val c = URL(server + "System/Info/Public").openConnection() as HttpURLConnection
        c.connectTimeout = 4_000
        c.readTimeout = 4_000
        try { c.responseCode in 200..299 } finally { c.disconnect() }
    }.getOrDefault(false)

    private fun get(context: Context, url: String, token: String?): JsonObject = call(context, "GET", url, token, null)

    private fun post(context: Context, url: String, token: String?, body: JsonObject?): JsonObject = call(context, "POST", url, token, body)

    private fun call(context: Context, method: String, url: String, token: String?, body: JsonObject?): JsonObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 10_000
        c.readTimeout = 15_000
        c.setRequestProperty("Authorization", header(context, token))
        c.setRequestProperty("Accept", "application/json")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
        } else if (method == "POST") {
            c.doOutput = true
            c.setFixedLengthStreamingMode(0)
        }
        try {
            if (c.responseCode !in 200..299) throw java.io.IOException("HTTP ${c.responseCode}")
            val text = c.inputStream.use { it.readBytes().decodeToString() }
            return if (text.isBlank()) JsonObject(emptyMap()) else json.parseToJsonElement(text).jsonObject
        } finally {
            c.disconnect()
        }
    }

    /** Kalena's watch version, as Jellyfin shows it among the devices. */
    private const val VERSION = "1.8.0"
    private const val QUICK_CONNECT_TRIES = 30
    private const val QUICK_CONNECT_WAIT_MS = 2_000L
}
