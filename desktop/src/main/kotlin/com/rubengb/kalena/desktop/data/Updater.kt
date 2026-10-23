package com.rubengb.kalena.desktop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/** What the «windows» release of kalena-releases offers (kalena-windows.json, written by the CI). */
@Serializable
data class UpdateInfo(val version: String, val file: String, val sha256: String, val size: Long = 0)

/**
 * Kalena for Windows' own updater: it reads which version the «windows» release has, downloads
 * its installer (checking it is exactly the one the release names, by its SHA-256) and hands it
 * to Windows Installer, which replaces the installed Kalena and opens it again.
 */
class Updater(
    client: OkHttpClient,
    private val base: String = RELEASE,
    private val dir: File = File(System.getProperty("java.io.tmpdir"), "Kalena-update"),
) {
    private val http = client.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    /** The version on offer if it is newer than [current]; null if Kalena is up to date. */
    suspend fun check(current: String): UpdateInfo? = withContext(Dispatchers.IO) {
        val info = try {
            http.newCall(Request.Builder().url("$base/$MANIFEST").header("Cache-Control", "no-cache").build()).execute().use { r ->
                if (!r.isSuccessful) throw UpdateException("No se ha podido comprobar si hay actualizaciones.")
                json.decodeFromString(UpdateInfo.serializer(), r.body?.string().orEmpty())
            }
        } catch (e: UpdateException) {
            throw e
        } catch (e: IOException) {
            throw UpdateException("No hay conexión a Internet. Inténtalo más tarde.")
        } catch (e: kotlinx.serialization.SerializationException) {
            throw UpdateException("No se ha podido comprobar si hay actualizaciones.")
        }
        // Only an installer of Kalena by its usual name, never a path somewhere else.
        if (!FILE.matches(info.file) || !SHA.matches(info.sha256)) throw UpdateException("No se ha podido comprobar si hay actualizaciones.")
        info.takeIf { newer(it.version, current) }
    }

    /** The installer of [info], checked; [progress] gets 0..1 while it comes. */
    suspend fun download(info: UpdateInfo, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        dir.mkdirs()
        dir.listFiles()?.filter { it.name != info.file }?.forEach { it.delete() }
        val out = File(dir, info.file)
        val part = File(dir, info.file + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            http.newCall(Request.Builder().url("$base/${info.file}").build()).execute().use { r ->
                if (!r.isSuccessful || !r.request.url.isHttps && base.toHttpUrl().isHttps) throw UpdateException("No se ha podido descargar la actualización.")
                val body = r.body ?: throw UpdateException("No se ha podido descargar la actualización.")
                val total = body.contentLength().takeIf { it > 0 } ?: info.size
                var done = 0L
                var lastShown = -1
                part.outputStream().use { file ->
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            file.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            done += n
                            // Only when the whole percentage changes, not for every piece.
                            val percent = if (total > 0) (done * 100 / total).toInt().coerceIn(0, 100) else -1
                            if (percent != lastShown) {
                                lastShown = percent
                                progress(percent / 100f)
                            }
                        }
                    }
                }
            }
        } catch (e: UpdateException) {
            part.delete(); throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            // «Cancelar»: nothing half-downloaded is left behind.
            part.delete(); throw e
        } catch (e: IOException) {
            part.delete(); throw UpdateException("Se ha cortado la descarga. Inténtalo de nuevo.")
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        if (!sha.equals(info.sha256, ignoreCase = true)) {
            part.delete()
            throw UpdateException("La actualización descargada no es correcta y se ha descartado. Inténtalo de nuevo.")
        }
        out.delete()
        if (!part.renameTo(out)) throw UpdateException("No se ha podido guardar la actualización.")
        out
    }

    /**
     * Windows Installer, once Kalena has closed: it replaces Kalena with [msi] (its own small
     * progress window, no questions: the installation is the user's own, no administrator) and
     * opens the new Kalena. Run by a hidden PowerShell so it outlives this process.
     */
    fun install(msi: File) {
        if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) throw UpdateException("Solo se puede instalar en Windows.")
        val exe = System.getProperty("jpackage.app-path")
        fun q(s: String) = "'" + s.replace("'", "''") + "'"
        val script = buildString {
            // Until this Kalena (and its files) is really closed: a file in use would be left for a restart.
            append("Wait-Process -Id ${ProcessHandle.current().pid()} -Timeout 60 -ErrorAction SilentlyContinue; Start-Sleep -Seconds 1; ")
            append("\$p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', '\"' + ${q(msi.absolutePath)} + '\"', '/passive', '/norestart') -Wait -PassThru; ")
            if (exe != null) append("Start-Process -FilePath ${q(exe)}")
        }
        val encoded = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    }

    companion object {
        const val RELEASE = "https://github.com/RubenGB99/kalena-releases/releases/download/windows"
        const val MANIFEST = "kalena-windows.json"
        private val FILE = Regex("^Kalena-Windows-\\d+\\.\\d+\\.\\d+\\.msi$")
        private val SHA = Regex("^[0-9a-fA-F]{64}$")

        /** «1.10.0» is newer than «1.9.2». */
        fun newer(offered: String, current: String): Boolean {
            fun parts(v: String) = v.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
            val a = parts(offered)
            val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
                if (d != 0) return d > 0
            }
            return false
        }
    }
}

class UpdateException(message: String) : IOException(message)
