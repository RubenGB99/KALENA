package com.rubengb.kalena.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.rubengb.kalena.BuildConfig
import com.rubengb.kalena.data.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Where the update flow is. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val bytes: Long, val total: Long) : UpdateState
    /** Android has to allow Kalena to install apps first (asked once, in system settings). */
    data class NeedsPermission(val update: AppUpdate) : UpdateState
    /** Handed to Android's installer, which asks the user to confirm. */
    data class Installing(val update: AppUpdate) : UpdateState
    data class Failed(val update: AppUpdate?, val message: String) : UpdateState
}

/**
 * In-app updates from the GitHub releases of Kalena. The newest release is read from the public
 * GitHub API (no account or token involved); its APK is downloaded over HTTPS into the app's
 * private cache, checked (same app, newer, signed with the same key as the installed one) and
 * handed to Android's [PackageInstaller]. Android always asks the user to confirm: nothing is
 * ever installed silently. Uses a plain HTTP client, so no Jellyfin credential is ever sent.
 */
class UpdateManager(
    private val context: Context,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    private val json: Json,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** True while the update window should be shown. */
    private val _visible = MutableStateFlow(false)
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    /** The newest version found by the last check (also one skipped with «No recordar»). */
    private val _latest = MutableStateFlow<AppUpdate?>(null)
    val latest: StateFlow<AppUpdate?> = _latest.asStateFlow()

    private var checkedThisSession = false
    private var downloadJob: Job? = null
    private val dir get() = File(context.cacheDir, "updates")

    val currentVersion: String get() = BuildConfig.VERSION_NAME.substringBefore('-')

    /** Automatic check, once per app start (not in test builds, which are a different app). */
    fun checkOnStart() {
        if (checkedThisSession || BuildConfig.DEBUG) return
        checkedThisSession = true
        cleanUp()
        scope.launch {
            val update = fetch() ?: return@launch
            _latest.value = update
            if (settings.current.skippedUpdate == update.version) return@launch
            _state.value = UpdateState.Available(update)
            _visible.value = true
        }
    }

    /**
     * Background check ([UpdateCheckWorker]): the newest release if it is newer than this app and
     * the user did not choose "No recordar" for it. Never in test builds.
     */
    suspend fun findInBackground(): AppUpdate? {
        if (BuildConfig.DEBUG) return null
        val update = fetch() ?: return null
        if (settings.stored.first().skippedUpdate == update.version) return null
        return update
    }

    /** "Buscar actualizaciones" in Settings: always shows the result, even a skipped version. */
    fun checkNow() {
        if (_state.value is UpdateState.Downloading || _state.value is UpdateState.Installing) {
            _visible.value = true
            return
        }
        scope.launch {
            _state.value = UpdateState.Checking
            val result = runCatching { fetchOrThrow() }
            result.onSuccess { _latest.value = it }
            _state.value = result.fold(
                onSuccess = { it?.let(UpdateState::Available) ?: UpdateState.UpToDate },
                onFailure = { UpdateState.Failed(null, "No se pudo comprobar si hay una versión nueva. Revisa la conexión e inténtalo más tarde.") },
            )
            if (_state.value is UpdateState.Available) _visible.value = true
        }
    }

    private val changelogCache = mutableMapOf<String, Changelog>()

    /**
     * History of versions of [update] (downloaded once per version, over HTTPS with the plain
     * client). Null if the release has none or it cannot be read: the screen then shows the
     * notes of the new version only.
     */
    suspend fun changelog(update: AppUpdate): Changelog? {
        val url = update.changelogUrl ?: return null
        changelogCache[url]?.let { return it }
        return runCatching {
            withContext(Dispatchers.IO) {
                val request = Request.Builder().url(url).header("User-Agent", "Kalena/$currentVersion").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    json.decodeFromString(Changelog.serializer(), response.body!!.string())
                }
            }
        }.getOrNull()?.also { changelogCache[url] = it }
    }

    /**
     * The history of versions that came inside this app (works without connection). Empty if it
     * cannot be read.
     */
    suspend fun bundledChangelog(): Changelog = withContext(Dispatchers.IO) {
        runCatching {
            context.assets.open(UpdateRules.CHANGELOG_ASSET).bufferedReader().use { json.decodeFromString(Changelog.serializer(), it.readText()) }
        }.getOrDefault(Changelog())
    }

    /** Shows the window for [update] (also used by the automated tests). */
    fun present(update: AppUpdate) {
        _state.value = UpdateState.Available(update)
        _visible.value = true
    }

    /** "Más tarde": hides the window until the next start. */
    fun later() {
        cancel()
        _visible.value = false
    }

    /** "No recordar": this version is not offered again automatically. */
    fun skip(update: AppUpdate) {
        cancel()
        _visible.value = false
        scope.launch { settings.update { it.copy(skippedUpdate = update.version) } }
    }

    fun download(update: AppUpdate) {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            var wanted = update
            try {
                val file = try {
                    downloadApk(wanted)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // The version offered may have been replaced by a newer one meanwhile (only the
                    // latest is kept, so its file is gone): the latest one, once.
                    val latest = fetch()?.takeIf { it.apkUrl != wanted.apkUrl } ?: throw e
                    wanted = latest
                    downloadApk(latest)
                }
                verify(file)?.let { problem ->
                    file.delete()
                    _state.value = UpdateState.Failed(wanted, problem)
                    return@launch
                }
                downloadProfile(wanted)
                install(wanted, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = UpdateState.Failed(wanted, "La descarga no se pudo completar. Comprueba la conexión e inténtalo de nuevo.")
            }
        }
    }

    /** Stops a download in progress (the partial file is removed). */
    fun cancel() {
        val current = _state.value
        downloadJob?.cancel()
        downloadJob = null
        File(dir, PARTIAL).delete()
        if (current is UpdateState.Downloading) _state.value = UpdateState.Available(current.update)
    }

    /** Opens the system screen where Kalena can be allowed to install updates. */
    fun permissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Back from system settings: continue if the permission was granted. */
    fun onResumed() {
        val current = _state.value
        if (current is UpdateState.NeedsPermission && canInstall()) {
            val file = File(dir, apkName(current.update))
            if (file.exists()) scope.launch { install(current.update, file) } else download(current.update)
        }
    }

    /** Result from Android's installer (see [UpdateInstallReceiver]). */
    internal fun onInstallResult(status: Int, message: String?) {
        val update = (_state.value as? UpdateState.Installing)?.update
        // Not taken with its profile (the system's say on that file): once more, as always, without it.
        if (update != null && NOT_TAKEN.contains(status) && File(dir, profileName(update)).delete()) {
            val file = File(dir, apkName(update))
            if (file.exists()) {
                scope.launch { install(update, file) }
                return
            }
        }
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> Unit // Android replaces and restarts the app.
            PackageInstaller.STATUS_FAILURE_ABORTED -> update?.let { _state.value = UpdateState.Available(it) }
            else -> _state.value = UpdateState.Failed(
                update,
                when (status) {
                    PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
                        "Android no ha podido instalar esta versión encima de la actual."
                    PackageInstaller.STATUS_FAILURE_STORAGE -> "No hay espacio suficiente para instalar la actualización."
                    else -> "No se pudo instalar la actualización."
                },
            )
        }
    }

    // ---------------------------------------------------------------------------------------

    private suspend fun fetch(): AppUpdate? = runCatching { fetchOrThrow() }.getOrNull()

    private suspend fun fetchOrThrow(): AppUpdate? = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "Kalena/$currentVersion")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val release = json.decodeFromString(GithubRelease.serializer(), response.body!!.string())
            UpdateRules.updateFrom(release, currentVersion, BuildConfig.VERSION_CODE.toLong())
        }
    }

    private suspend fun downloadApk(update: AppUpdate): File = withContext(Dispatchers.IO) {
        dir.mkdirs()
        val target = File(dir, apkName(update))
        val partial = File(dir, PARTIAL)
        _state.value = UpdateState.Downloading(update, 0, update.sizeBytes)
        val request = Request.Builder().url(update.apkUrl).header("User-Agent", "Kalena/$currentVersion").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            val body = response.body!!
            val total = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes
            body.byteStream().use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var read = 0L
                    var lastShown = 0L
                    while (isActive) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        read += n
                        if (read - lastShown >= 128 * 1024 || read == total) {
                            lastShown = read
                            _state.value = UpdateState.Downloading(update, read, total)
                        }
                    }
                }
            }
        }
        if (!isActive) throw CancellationException()
        target.delete()
        if (!partial.renameTo(target)) error("rename")
        target
    }

    /**
     * The new version's profile of what to compile (a few KB), next to its APK. Without it Android
     * installs an update without compiling anything and leaves that for a night charging: until
     * then every animation ran on code half translated (Rubén, 28-dic). Never stops an update.
     */
    private suspend fun downloadProfile(update: AppUpdate) = withContext(Dispatchers.IO) {
        val target = File(dir, profileName(update))
        target.delete()
        val url = update.profileUrl?.takeIf { Build.VERSION.SDK_INT >= 31 } ?: return@withContext
        try {
            val request = Request.Builder().url(url).header("User-Agent", "Kalena/$currentVersion").build()
            // It never keeps the installation waiting.
            client.newBuilder().callTimeout(6, TimeUnit.SECONDS).build().newCall(request).execute().use { response ->
                val bytes = if (response.isSuccessful) response.body!!.source().let { s -> if (s.request(MAX_PROFILE + 1L)) null else s.readByteArray() } else null
                // A zip, as Android expects it.
                if (bytes != null && bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) target.writeBytes(bytes)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            target.delete()
        }
    }

    /** Null when [file] is a newer Kalena signed like this one; otherwise what is wrong. */
    @Suppress("DEPRECATION")
    private fun verify(file: File): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = pm.getPackageArchiveInfo(file.path, flags) ?: return "El archivo descargado no es una versión válida de Kalena."
        if (archive.packageName != context.packageName) return "El archivo descargado no es una versión de Kalena."
        val installed = pm.getPackageInfo(context.packageName, flags)
        if (versionCode(archive) <= versionCode(installed)) return "La versión descargada no es más reciente que la instalada."
        // The update must be signed by the installed key or by a key that took over from it
        // (signing key rotation). Android checks it again when installing; this only gives a
        // clearer message.
        val newHistory = certificateHistory(archive)
        val current = certificates(installed)
        if (newHistory.isNotEmpty() && current.isNotEmpty() && current.none { it in newHistory }) {
            return "La actualización no está firmada como la app instalada, así que Android no la aceptaría."
        }
        return null
    }

    /** Current signing certificates plus, after a key rotation, the keys it replaced. */
    private fun certificateHistory(info: PackageInfo): Set<String> {
        if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo
            if (signing != null && !signing.hasMultipleSigners()) {
                return digests(signing.signingCertificateHistory) + certificates(info)
            }
        }
        return certificates(info)
    }

    @Suppress("DEPRECATION")
    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun certificates(info: PackageInfo): Set<String> =
        digests(if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures)

    private fun digests(signatures: Array<android.content.pm.Signature>?): Set<String> {
        val sha = MessageDigest.getInstance("SHA-256")
        return signatures.orEmpty().map { sig -> sha.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    private fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    private suspend fun install(update: AppUpdate, file: File) {
        if (!canInstall()) {
            _state.value = UpdateState.NeedsPermission(update)
            return
        }
        _state.value = UpdateState.Installing(update)
        try {
            withContext(Dispatchers.IO) {
                val installer = context.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    setSize(file.length())
                }
                val sessionId = installer.createSession(params)
                installer.openSession(sessionId).use { session ->
                    session.openWrite("kalena.apk", 0, file.length()).use { out ->
                        file.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    // Same name as the APK's: that is how Android pairs them.
                    val profile = File(dir, profileName(update))
                    if (profile.exists()) session.openWrite("kalena.dm", 0, profile.length()).use { out ->
                        profile.inputStream().use { it.copyTo(out) }
                        session.fsync(out)
                    }
                    val intent = Intent(context, UpdateInstallReceiver::class.java).setPackage(context.packageName)
                    val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                    val pending = PendingIntent.getBroadcast(context, sessionId, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
                    session.commit(pending.intentSender)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = UpdateState.Failed(update, "No se pudo iniciar la instalación.")
        }
    }

    /** Removes downloaded files of versions already installed. */
    private fun cleanUp() {
        dir.listFiles()?.forEach { f ->
            // Nothing is being downloaded at start: leftovers (already installed or abandoned) go.
            f.delete()
        }
    }

    private fun apkName(update: AppUpdate) = "Kalena-${update.version}.apk"

    private fun profileName(update: AppUpdate) = "Kalena-${update.version}.dm"

    private companion object {
        /** What the installer may say of a profile it does not like (not of space, signature or a «no»). */
        val NOT_TAKEN = setOf(PackageInstaller.STATUS_FAILURE, PackageInstaller.STATUS_FAILURE_INVALID, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
        const val MAX_PROFILE = 2 * 1024 * 1024
        const val PARTIAL = "download.part"
    }
}

/** Receives the installer's progress: opens Android's confirmation and reports the result. */
class UpdateInstallReceiver : android.content.BroadcastReceiver() {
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
        val app = context.applicationContext as? com.rubengb.kalena.KalenaApp ?: return
        app.container.updates.onInstallResult(status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }
}
