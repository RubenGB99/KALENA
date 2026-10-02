package com.rubengb.kalena.data.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

/** A font file imported by the user, with the weight/style inferred when it was imported. */
data class ImportedFont(val file: File, val weight: Int, val italic: Boolean, val variable: Boolean) {
    val displayName: String get() = file.name
}

/**
 * Stores font files the user imports (for example a licensed copy of TT Norms Pro) in the app's
 * private storage. Nothing is bundled or downloaded: the files come from the user's device.
 */
class FontStore(context: Context) {
    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, "fonts/custom")
    private val _fonts = MutableStateFlow(scan())
    val fonts: StateFlow<List<ImportedFont>> = _fonts.asStateFlow()

    data class ImportResult(val imported: Int, val rejected: List<String>)

    suspend fun import(uris: List<Uri>): ImportResult = withContext(Dispatchers.IO) {
        dir.mkdirs()
        var ok = 0
        val rejected = mutableListOf<String>()
        for (uri in uris) {
            val name = displayName(uri) ?: "fuente-${System.currentTimeMillis()}.ttf"
            val safeName = name.replace(Regex("""[^\w.\- ]"""), "_").take(120)
            val ext = safeName.substringAfterLast('.', "").lowercase()
            if (ext !in setOf("ttf", "otf")) {
                rejected += name
                continue
            }
            val target = File(dir, safeName)
            try {
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { input.copyTo(it) }
                } ?: throw IllegalStateException("unreadable")
                if (!isValidFont(target)) throw IllegalStateException("invalid")
                ok++
            } catch (e: Exception) {
                target.delete()
                rejected += name
            }
        }
        _fonts.value = scan()
        ImportResult(ok, rejected)
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        dir.listFiles()?.forEach { it.delete() }
        _fonts.value = emptyList()
    }

    private fun scan(): List<ImportedFont> = dir.listFiles()
        ?.filter { it.isFile && it.extension.lowercase() in setOf("ttf", "otf") }
        ?.sortedBy { it.name }
        ?.map { file ->
            val info = FontNameHeuristics.infer(file.nameWithoutExtension)
            ImportedFont(file, info.weight, info.italic, info.variable)
        }
        .orEmpty()

    private fun isValidFont(file: File): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Typeface.Builder(file).build() != null
        } else {
            true
        }
    } catch (_: Exception) {
        false
    }

    private fun displayName(uri: Uri): String? = try {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    } catch (_: Exception) {
        null
    } ?: uri.lastPathSegment?.substringAfterLast('/')
}

/** Infers weight / style from typical font file names ("TT Norms Pro DemiBold Italic.otf"). */
object FontNameHeuristics {
    data class Info(val weight: Int, val italic: Boolean, val variable: Boolean)

    // Longest names first so "ExtraBold" is not read as "Bold".
    private val weights = listOf(
        "extrablack" to 950, "ultrablack" to 950,
        "extralight" to 200, "ultralight" to 200,
        "extrabold" to 800, "ultrabold" to 800,
        "semibold" to 600, "demibold" to 600,
        "hairline" to 100, "thin" to 100,
        "light" to 300, "book" to 400, "regular" to 400, "normal" to 400,
        "medium" to 500, "bold" to 700, "heavy" to 900, "black" to 900,
    )

    fun infer(fileName: String): Info {
        val n = fileName.lowercase().replace(Regex("""[\s_\-]"""), "")
        val variable = n.contains("variable") || n.contains("[wght") || n.endsWith("vf") || n.contains("wght]")
        val italic = n.contains("italic") || n.contains("oblique")
        val weight = weights.firstOrNull { (key, _) -> n.contains(key) }?.second ?: 400
        return Info(weight, italic, variable)
    }
}
