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
data class UpdateInfo(val version: String, val file: String, val sha256: String, val size: Long = 0, /** What is new, a line each (desktop/novedades.txt). */ val notes: List<String> = emptyList())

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
        dir.listFiles()?.filter { it.name != info.file && it.name != LOG && it.name != RESULT }?.forEach { it.delete() }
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
     *
     * Jorge, 27-oct: 1.2.0 and 1.3.0 never got applied on his computer (1.1.0's updater waited a
     * fixed 2 s, Kalena was still closing, and Windows Installer left the files for a restart
     * without saying anything). Now it waits for Kalena and for its player (mpv, a process of its
     * own) to be really gone, keeps Windows Installer's log and leaves how it ended in
     * [RESULT], so the Kalena that opens afterwards can say it ([lastResult]).
     */
    fun install(msi: File, version: String) {
        if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) throw UpdateException("Solo se puede instalar en Windows.")
        val exe = System.getProperty("jpackage.app-path")
        val log = File(dir, LOG).absolutePath
        val result = File(dir, RESULT).absolutePath
        File(result).delete()
        val script = installScript(ProcessHandle.current().pid(), exe, msi.absolutePath, log, result, version)
        val encoded = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded)
            .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
    }

    /**
     * How the last installation ended, once (the note is removed): null if it went well or there
     * was none; otherwise a sentence for Ajustes → Actualizaciones. [current] is this Kalena's version.
     */
    fun lastResult(current: String): String? {
        val file = File(dir, RESULT)
        val text = runCatching { file.readText().trim() }.getOrNull() ?: return null
        file.delete()
        return installMessage(text, current)
    }

    companion object {
        const val RELEASE = "https://github.com/RubenGB99/kalena-releases/releases/download/windows"
        const val MANIFEST = "kalena-windows.json"
        private val FILE = Regex("^Kalena-Windows-\\d+\\.\\d+\\.\\d+\\.msi$")
        private val SHA = Regex("^[0-9a-fA-F]{64}$")
        /** Windows Installer's log of the last installation, and how it ended («código versión»). */
        const val LOG = "install.log"
        const val RESULT = "install-result.txt"

        /** A PowerShell string literal: between single quotes, a quote inside doubled. */
        private fun q(s: String) = "'" + s.replace("'", "''") + "'"

        /**
         * The script the hidden PowerShell runs (see [install]): wait for Kalena [pid] (and its mpv)
         * to close, run Windows Installer on [msi] with its log in [log], note how it ended in
         * [result] and open Kalena ([exe]) again.
         *
         * Jorge, 30-oct (1.4.0 → 1.5.0, «error 1622 de Windows»): msiexec's arguments went as
         * `'"' + 'C:\…\install.log' + '"'` inside `@(…, …)`. In PowerShell the comma binds before
         * the `+`, so that made a longer array, not one argument: msiexec got `/l*v " C:\…\install.log "`,
         * a log path with spaces around it that it could not open (1622), and installed nothing. Each
         * quoted path is now one literal, `'"C:\…\install.log"'`.
         */
        fun installScript(pid: Long, exe: String?, msi: String, log: String, result: String, version: String): String = buildString {
            val installDir = exe?.let { File(it).parentFile?.absolutePath }
            // Until this Kalena (and its files) is really closed: a file in use would be left for a restart.
            append("Wait-Process -Id $pid -Timeout 60 -ErrorAction SilentlyContinue; ")
            // Its player too, if it is still there: only the mpv inside Kalena's own folder, never another one.
            if (installDir != null) {
                append("\$mpv = Get-Process -Name mpv -ErrorAction SilentlyContinue | Where-Object { \$_.Path -and \$_.Path.StartsWith(${q(installDir + "\\")}, [StringComparison]::OrdinalIgnoreCase) }; ")
                append("if (\$mpv) { \$mpv | Wait-Process -Timeout 5 -ErrorAction SilentlyContinue; \$mpv | Stop-Process -Force -ErrorAction SilentlyContinue }; ")
            }
            append("Start-Sleep -Seconds 1; ")
            append("\$p = Start-Process -FilePath 'msiexec.exe' -ArgumentList @('/i', ${q("\"" + msi + "\"")}, '/passive', '/norestart', '/l*v', ${q("\"" + log + "\"")}) -Wait -PassThru; ")
            append("Set-Content -LiteralPath ${q(result)} -Value (\"\$(\$p.ExitCode) \" + ${q(version)}) -Encoding ASCII; ")
            if (exe != null) append("Start-Process -FilePath ${q(exe)}")
        }

        /**
         * The sentence for how an installation ended ([note]: «código versión», as [install]
         * leaves it): null when this Kalena ([current]) is the version installed.
         */
        fun installMessage(note: String, current: String): String? {
            val parts = note.split(' ')
            val code = parts.getOrNull(0)?.toIntOrNull() ?: return null
            val version = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            if (!newer(version, current)) return null // it is installed (or something newer)
            return when (code) {
                3010, 1641 -> "La versión $version se instalará al reiniciar el ordenador."
                1602 -> "Se canceló la instalación de la versión $version."
                1618 -> "Windows estaba instalando otra cosa y no ha podido instalar la versión $version. Inténtalo de nuevo."
                else -> "No se ha podido instalar la versión $version (error $code de Windows). Inténtalo de nuevo; si vuelve a pasar, el registro está en %TEMP%\\Kalena-update\\$LOG."
            }
        }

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
