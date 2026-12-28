package com.rubengb.kalena.watch

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** A newer Kalena for the watch in the latest release of kalena-releases. */
data class WatchUpdate(val version: String, val url: String, val sizeBytes: Long, val profileUrl: String? = null)

sealed interface WatchUpdateState {
    data object Idle : WatchUpdateState
    data object Checking : WatchUpdateState
    data object UpToDate : WatchUpdateState
    data class Available(val update: WatchUpdate) : WatchUpdateState
    /** [viaWifi] false: through the phone's Bluetooth (slower), when the watch's Wi-Fi did not come. */
    data class Downloading(val update: WatchUpdate, val fraction: Float, val viaWifi: Boolean) : WatchUpdateState
    data class Installing(val update: WatchUpdate) : WatchUpdateState
    data class Failed(val message: String, val update: WatchUpdate?) : WatchUpdateState
}

/**
 * Kalena's own updater on the watch (Rubén, 23-oct): the watch looks by itself, at most twice a
 * day and only while Kalena is open (no work in the background, for the battery), whether the
 * latest release has a newer «Kalena-Reloj-X.apk»; it downloads it through the watch's Wi-Fi
 * (asked for while it downloads, as the music; through the phone if there is none), checks it is
 * a newer Kalena signed with the same key, and hands it to Android, which asks to confirm on the
 * watch. Nothing is installed without that confirmation; no Jellyfin credential is ever sent.
 */
object WatchUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow<WatchUpdateState>(WatchUpdateState.Idle)
    val state: StateFlow<WatchUpdateState> = _state.asStateFlow()
    private var job: Job? = null
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Release(val assets: List<Asset> = emptyList())

    @Serializable
    private data class Asset(val name: String, val browser_download_url: String, val size: Long = 0)

    /** On opening Kalena: looks only if the last look was long enough ago. */
    fun checkIfDue(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - prefs.getLong(LAST_CHECK, 0) < CHECK_EVERY_MS) return
        check(context, quiet = true)
    }

    /** «Buscar actualizaciones» ([quiet]: no failure shown, as when Kalena looks by itself). */
    fun check(context: Context, quiet: Boolean = false) {
        val s = _state.value
        if (s is WatchUpdateState.Checking || s is WatchUpdateState.Downloading || s is WatchUpdateState.Installing) return
        val app = context.applicationContext
        _state.value = WatchUpdateState.Checking
        job = scope.launch {
            _state.value = try {
                val found = withContext(Dispatchers.IO) { latest(app) }
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(LAST_CHECK, System.currentTimeMillis()).apply()
                if (found == null) WatchUpdateState.UpToDate else WatchUpdateState.Available(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (quiet) WatchUpdateState.Idle else WatchUpdateState.Failed("No se ha podido comprobar. Revisa la conexión.", null)
            }
        }
    }

    fun download(context: Context) {
        val update = when (val s = _state.value) {
            is WatchUpdateState.Available -> s.update
            is WatchUpdateState.Failed -> s.update ?: return
            else -> return
        }
        val app = context.applicationContext
        _state.value = WatchUpdateState.Downloading(update, 0f, viaWifi = true)
        job = scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { fetch(app, update).also { fetchProfile(app, update) } }
                verify(app, file)?.let { problem ->
                    file.delete()
                    _state.value = WatchUpdateState.Failed(problem, update)
                    return@launch
                }
                _state.value = WatchUpdateState.Installing(update)
                withContext(Dispatchers.IO) { install(app, file, profileFile(app, update).takeIf { it.exists() }) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = WatchUpdateState.Failed("No se ha podido descargar. Inténtalo de nuevo.", update)
            }
        }
    }

    fun cancel() {
        val s = _state.value as? WatchUpdateState.Downloading ?: return
        job?.cancel()
        _state.value = WatchUpdateState.Available(s.update)
    }

    /** What Android's installer said (see [WatchInstallReceiver]). */
    internal fun onInstallResult(context: Context, status: Int) {
        val update = (_state.value as? WatchUpdateState.Installing)?.update ?: return
        val app = context.applicationContext
        // Not taken with its profile: once more without it, as always.
        if (NOT_TAKEN.contains(status) && profileFile(app, update).delete()) {
            val file = File(File(app.cacheDir, "update"), "Kalena-Reloj-${update.version}.apk")
            if (file.exists()) {
                job = scope.launch {
                    try { withContext(Dispatchers.IO) { install(app, file, null) } }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { _state.value = WatchUpdateState.Failed("Android no ha podido instalar la actualización.", update) }
                }
                return
            }
        }
        _state.value = when (status) {
            PackageInstaller.STATUS_SUCCESS -> WatchUpdateState.Idle // Android replaces and closes Kalena.
            PackageInstaller.STATUS_FAILURE_ABORTED -> WatchUpdateState.Available(update)
            PackageInstaller.STATUS_FAILURE_STORAGE -> WatchUpdateState.Failed("No hay espacio en el reloj para instalarla.", update)
            else -> WatchUpdateState.Failed("Android no ha podido instalar la actualización.", update)
        }
    }

    // ---------------------------------------------------------------------------------------

    private fun installedVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    private fun latest(context: Context): WatchUpdate? {
        val c = URL(LATEST).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 20_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "Kalena-Reloj")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val release = json.decodeFromString(Release.serializer(), c.inputStream.bufferedReader().use { it.readText() })
            return newerIn(release.assets.map { Triple(it.name, it.browser_download_url, it.size) }, installedVersion(context))
        } finally {
            c.disconnect()
        }
    }

    /** The watch's APK among [assets] (name, address, size) if newer than [current]; only from GitHub, over HTTPS. */
    internal fun newerIn(assets: List<Triple<String, String, Long>>, current: String): WatchUpdate? {
        val (name, url, size) = assets.firstOrNull { APK.matches(it.first) } ?: return null
        if (!url.startsWith("https://github.com/")) return null
        val version = APK.find(name)!!.groupValues[1]
        val profile = assets.firstOrNull { it.first == "Kalena-Reloj-$version.dm" }?.second?.takeIf { it.startsWith("https://github.com/") }
        return WatchUpdate(version, url, size, profile).takeIf { newer(version, current) }
    }

    /** «1.10.0» is newer than «1.9.2» (a «-debug» end is ignored). */
    internal fun newer(offered: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(offered)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    private suspend fun fetch(context: Context, update: WatchUpdate): File {
        val dir = File(context.cacheDir, "update").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val part = File(dir, "download.part")
        val out = File(dir, "Kalena-Reloj-${update.version}.apk")
        // The watch's Wi-Fi while it downloads: much faster than the phone's Bluetooth.
        val wifi = WifiOnly.acquire(context)
        _state.value = WatchUpdateState.Downloading(update, 0f, viaWifi = wifi != null)
        try {
            val c = URL(update.url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 20_000
                c.readTimeout = 30_000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "Kalena-Reloj")
                if (c.responseCode != 200 || c.url.protocol != "https") throw IOException("HTTP ${c.responseCode}")
                val total = c.contentLengthLong.takeIf { it > 0 } ?: update.sizeBytes
                var done = 0L
                var shown = -1
                c.inputStream.use { input ->
                    part.outputStream().use { file ->
                        val buf = ByteArray(32 * 1024)
                        while (true) {
                            kotlin.coroutines.coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            file.write(buf, 0, n)
                            done += n
                            // Only each whole percent: the watch's screen is redrawn as little as possible.
                            val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else 0
                            if (percent != shown) {
                                shown = percent
                                _state.value = WatchUpdateState.Downloading(update, percent / 100f, viaWifi = wifi != null)
                            }
                        }
                    }
                }
            } finally {
                c.disconnect()
            }
            if (!part.renameTo(out)) throw IOException("rename")
            return out
        } catch (e: Exception) {
            part.delete()
            throw e
        } finally {
            wifi?.let { WifiOnly.release(context, it) }
        }
    }

    /** Null when [file] is a newer Kalena for the watch signed like this one; otherwise what is wrong. */
    @Suppress("DEPRECATION")
    private fun verify(context: Context, file: File): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.path, flags) ?: return "Lo descargado no es una versión válida de Kalena."
        if (archive.packageName != context.packageName) return "Lo descargado no es Kalena para el reloj."
        val installed = pm.getPackageInfo(context.packageName, flags)
        if (archive.longVersionCode <= installed.longVersionCode) return "La versión descargada no es más reciente."
        val history = certificateHistory(archive)
        val current = certificates(installed)
        if (history.isNotEmpty() && current.isNotEmpty() && current.none { it in history }) {
            return "La actualización no está firmada como la app instalada."
        }
        return null
    }

    private fun certificateHistory(info: PackageInfo): Set<String> {
        val signing = info.signingInfo
        if (signing != null && !signing.hasMultipleSigners()) return digests(signing.signingCertificateHistory) + certificates(info)
        return certificates(info)
    }

    private fun certificates(info: PackageInfo): Set<String> = digests(info.signingInfo?.apkContentsSigners)

    private fun digests(signatures: Array<android.content.pm.Signature>?): Set<String> {
        val sha = MessageDigest.getInstance("SHA-256")
        return signatures.orEmpty().map { sig -> sha.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    private fun profileFile(context: Context, update: WatchUpdate) = File(File(context.cacheDir, "update"), "Kalena-Reloj-${update.version}.dm")

    /** What Android compiles on installing (see the phone's UpdateManager): a few KB, never in the way. */
    private fun fetchProfile(context: Context, update: WatchUpdate) {
        val url = update.profileUrl?.takeIf { Build.VERSION.SDK_INT >= 31 } ?: return
        val out = profileFile(context, update)
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 10_000
                c.setRequestProperty("User-Agent", "Kalena-Reloj")
                if (c.responseCode != 200 || c.url.protocol != "https" || c.contentLengthLong > MAX_PROFILE) return
                val bytes = c.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16 * 1024)
                    while (out.size() <= MAX_PROFILE) { val n = input.read(buf); if (n < 0) break; out.write(buf, 0, n) }
                    out.toByteArray()
                }
                if (bytes.size in 5..MAX_PROFILE && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) out.writeBytes(bytes)
            } finally {
                c.disconnect()
            }
        }.onFailure { out.delete() }
    }

    private fun install(context: Context, file: File, profile: File?) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("kalena-reloj.apk", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // Same name as the APK's: that is how Android pairs them.
            profile?.let { p ->
                session.openWrite("kalena-reloj.dm", 0, p.length()).use { out ->
                    p.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
            }
            val intent = Intent(context, WatchInstallReceiver::class.java).setPackage(context.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
    }

    private const val LATEST = "https://api.github.com/repos/RubenGB99/kalena-releases/releases/latest"
    private val APK = Regex("^Kalena-Reloj-(\\d+\\.\\d+\\.\\d+)\\.apk$")
    private val NOT_TAKEN = setOf(PackageInstaller.STATUS_FAILURE, PackageInstaller.STATUS_FAILURE_INVALID, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
    private const val MAX_PROFILE = 2 * 1024 * 1024
    private const val PREFS = "watch_update"
    private const val LAST_CHECK = "last_check"
    private const val CHECK_EVERY_MS = 12 * 60 * 60 * 1000L
}

/**
 * Android's installer on the watch: its confirmation (and, the first time, «permitir instalar
 * desde Kalena») opens on the watch's screen; the result goes back to [WatchUpdater].
 */
class WatchInstallReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_INTENT)
            }
            confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)?.let { runCatching { context.startActivity(it) } }
            return
        }
        WatchUpdater.onInstallResult(context, status)
    }
}
