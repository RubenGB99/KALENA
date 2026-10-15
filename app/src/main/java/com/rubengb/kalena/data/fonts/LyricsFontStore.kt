package com.rubengb.kalena.data.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream

/** The two fonts of the lyrics the user can bring (2.20.0): one for the big lyrics, one for the small. */
enum class LyricsFontSlot(val key: String) { BIG("grande"), SMALL("pequena") }

/** A font file chosen for the lyrics and the name it had on the device. */
data class LyricsFontFile(val file: File, val name: String)

/** The user's lyrics fonts; a slot left empty uses the font that comes with Kalena. */
data class LyricsFonts(val big: LyricsFontFile? = null, val small: LyricsFontFile? = null) {
    operator fun get(slot: LyricsFontSlot): LyricsFontFile? = if (slot == LyricsFontSlot.BIG) big else small
}

/**
 * Keeps the lyrics fonts the user picks from their own device, in the app's private storage.
 * Nothing is bundled, downloaded or sent anywhere: the files never leave this device.
 */
class LyricsFontStore(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "fonts/lyrics")
    private val _fonts = MutableStateFlow(scan())
    val fonts: StateFlow<LyricsFonts> = _fonts.asStateFlow()

    /** Uses the file at [uri] as the font of [slot]; false when it is not a usable .ttf/.otf. */
    suspend fun import(slot: LyricsFontSlot, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val name = displayName(uri) ?: "fuente"
        // By its name, or else by its first bytes (some file apps give the name without extension).
        val ext = name.substringAfterLast('.', "").lowercase().takeIf { it in EXTENSIONS }
            ?: runCatching { appContext.contentResolver.openInputStream(uri)?.use { fontKind(it.readNBytesUpTo(4)) } }.getOrNull()
            ?: return@withContext false
        dir.mkdirs()
        val incoming = File(dir, "${slot.key}.incoming")
        try {
            val copied = appContext.contentResolver.openInputStream(uri)?.use { input ->
                incoming.outputStream().use { copyAtMost(input, it, MAX_BYTES) }
            } ?: false
            if (!copied || Typeface.Builder(incoming).build() == null) {
                incoming.delete()
                return@withContext false
            }
            // The old font goes, never the new one: «big.incoming» is also one of the slot's
            // files, and deleting it here is what made every font fail (Rubén, 15-oct).
            filesOf(slot).filter { it != incoming }.forEach { it.delete() }
            if (!incoming.renameTo(File(dir, "${slot.key}.$ext"))) {
                incoming.delete()
                return@withContext false
            }
            File(dir, "${slot.key}.name").writeText(name.take(120))
            true
        } catch (_: Exception) {
            incoming.delete()
            false
        } finally {
            _fonts.value = scan()
        }
    }

    /** Back to the font that comes with Kalena for [slot]. */
    suspend fun remove(slot: LyricsFontSlot) = withContext(Dispatchers.IO) {
        filesOf(slot).forEach { it.delete() }
        _fonts.value = scan()
    }

    private fun filesOf(slot: LyricsFontSlot): List<File> =
        dir.listFiles()?.filter { it.nameWithoutExtension == slot.key }.orEmpty()

    private fun scan(): LyricsFonts {
        fun read(slot: LyricsFontSlot): LyricsFontFile? {
            val file = filesOf(slot).firstOrNull { it.extension.lowercase() in EXTENSIONS } ?: return null
            val name = runCatching { File(dir, "${slot.key}.name").readText() }.getOrNull()?.takeIf { it.isNotBlank() } ?: file.name
            return LyricsFontFile(file, name)
        }
        return LyricsFonts(read(LyricsFontSlot.BIG), read(LyricsFontSlot.SMALL))
    }

    private fun copyAtMost(input: InputStream, output: OutputStream, limit: Long): Boolean {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return true
            total += n
            if (total > limit) return false
            output.write(buffer, 0, n)
        }
    }

    private fun displayName(uri: Uri): String? = try {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    } ?: uri.lastPathSegment?.substringAfterLast('/')

    private fun InputStream.readNBytesUpTo(n: Int): ByteArray {
        val out = ByteArray(n)
        var read = 0
        while (read < n) {
            val r = read(out, read, n - read)
            if (r < 0) break
            read += r
        }
        return out.copyOf(read)
    }

    internal companion object {
        val EXTENSIONS = setOf("ttf", "otf")

        /** "otf" or "ttf" from a font file's first four bytes, or null if it is not one. */
        fun fontKind(head: ByteArray): String? {
            if (head.size < 4) return null
            val tag = String(head, 0, 4, Charsets.ISO_8859_1)
            return when {
                tag == "OTTO" -> "otf"
                tag == "true" || tag == "ttcf" -> "ttf"
                head[0] == 0.toByte() && head[1] == 1.toByte() && head[2] == 0.toByte() && head[3] == 0.toByte() -> "ttf"
                else -> null
            }
        }
        /** A font file is a few MB at most; anything bigger is not one. */
        const val MAX_BYTES = 30L * 1024 * 1024
    }
}
