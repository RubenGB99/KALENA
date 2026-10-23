package com.rubengb.kalena.desktop.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** What Kalena keeps on this computer (never the password, never the token in plain text). */
@Serializable
data class Prefs(
    val deviceId: String = UUID.randomUUID().toString(),
    val server: String? = null,
    val userId: String? = null,
    val userName: String? = null,
    /** «Galaxy» or «Inmersivo», as on the phone. */
    val galaxy: Boolean = true,
    val volume: Int = 100,
    val reduceMotion: Boolean = false,
    /** Where the window was (screen pixels) and whether it was maximised; null the first time. */
    val windowBounds: WindowBounds? = null,
    val maximized: Boolean = true,
    /** When Kalena last asked whether there is a newer version (ms), for «Última comprobación». */
    val lastUpdateCheck: Long = 0,
)

@Serializable
data class WindowBounds(val x: Int, val y: Int, val width: Int, val height: Int)

/**
 * Kalena's folder on this computer (%APPDATA%\Kalena on Windows): the preferences in a JSON file
 * and the session's token encrypted with Windows' own protection for the signed-in Windows user
 * (DPAPI), so no other user, nor a copy of the file on another computer, can read it. Outside
 * Windows (only while developing) the token is not kept at all.
 */
class Store(private val dir: File = defaultDir()) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val prefsFile get() = File(dir, "prefs.json")
    private val tokenFile get() = File(dir, "session.bin")

    fun prefs(): Prefs = runCatching { json.decodeFromString(Prefs.serializer(), prefsFile.readText()) }.getOrNull()
        ?: Prefs().also(::save)

    fun save(p: Prefs) {
        dir.mkdirs()
        val tmp = File(dir, "prefs.json.tmp")
        tmp.writeText(json.encodeToString(Prefs.serializer(), p))
        tmp.renameTo(prefsFile) || run { prefsFile.delete(); tmp.renameTo(prefsFile) }
    }

    fun update(change: (Prefs) -> Prefs): Prefs = change(prefs()).also(::save)

    /** The kept session, if there is one and this Windows user can open it. */
    fun session(): Session? {
        val p = prefs()
        val server = p.server ?: return null
        val userId = p.userId ?: return null
        val token = runCatching { Protect.unprotect(tokenFile.readBytes())?.toString(Charsets.UTF_8) }.getOrNull() ?: return null
        return Session(server, userId, p.userName ?: "", token)
    }

    fun keep(s: Session) {
        update { it.copy(server = s.server, userId = s.userId, userName = s.userName) }
        val sealed = Protect.protect(s.token.toByteArray(Charsets.UTF_8))
        if (sealed != null) tokenFile.writeBytes(sealed) else tokenFile.delete()
    }

    fun forget() {
        tokenFile.delete()
        update { it.copy(userId = null, userName = null) }
    }

    companion object {
        fun defaultDir(): File {
            val appData = System.getenv("APPDATA")
            return if (appData != null) File(appData, "Kalena") else File(System.getProperty("user.home"), ".kalena")
        }
    }
}

/** Windows' DPAPI for the current user; null outside Windows (nothing is then kept). */
internal object Protect {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")

    fun protect(data: ByteArray): ByteArray? =
        if (!windows) null else runCatching { com.sun.jna.platform.win32.Crypt32Util.cryptProtectData(data) }.getOrNull()

    fun unprotect(data: ByteArray): ByteArray? =
        if (!windows) null else runCatching { com.sun.jna.platform.win32.Crypt32Util.cryptUnprotectData(data) }.getOrNull()
}
