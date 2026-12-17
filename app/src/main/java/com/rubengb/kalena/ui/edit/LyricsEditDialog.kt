package com.rubengb.kalena.ui.edit

import androidx.compose.material.icons.rounded.UploadFile
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import com.rubengb.kalena.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.data.repository.LrcWriter
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * «Editar letra» (2.16.2, Rubén): the lyrics as they are shown, line by line, to delete a line
 * (credits a service put in, a repeated line…) or correct its text, and (2.17.1) to mark a line as
 * the background vocals («Coro») of the one above. The times are never touched: no syncing by
 * hand. «Guardar» saves them in Jellyfin, marked as edited, so lyrics from the internet never
 * replace them.
 */
@Composable
fun LyricsEditDialog(song: Song, onDismiss: () -> Unit, /** As if loaded (pictures in the tests). */ shown: Lyrics? = null) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()

    var original by remember { mutableStateOf<Lyrics?>(null) }
    val lines = remember { mutableStateListOf<EditLine>() }
    var loadError by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // 3.6.80: lyrics put in by «Pegar», «Escribir», «Buscar» or «Sincronizar» (saved with «Guardar»).
    var replaced by remember { mutableStateOf<Lyrics?>(null) }
    var textDialog by remember { mutableStateOf<Pair<String, String>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var tapSync by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<Int?>(null) }
    // Material (17-dic): the line whose actions are open under it.
    var selected by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(song.id) {
        if (shown != null) { original = shown; lines.addAll(EditLine.flatten(shown.lines)); return@LaunchedEffect }
        val jellyfin = container.lyrics.lyricsFor(song)
        val shown = container.lyrics.better(song, (jellyfin as? LyricsResult.Found)?.lyrics) ?: (jellyfin as? LyricsResult.Found)?.lyrics
        if (shown == null) {
            loadError = (jellyfin as? LyricsResult.Error)?.error?.message ?: "Esta canción no tiene letra. Puedes pegarla, escribirla, buscarla en internet o subir un archivo .lrc con los botones de arriba."
        } else {
            original = shown
            lines.addAll(EditLine.flatten(shown.lines))
        }
    }

    // «Subir archivo .lrc» (Rubén, 14-oct): a lyrics file from the device, saved in Jellyfin as the
    // song's lyrics; also when the song has none yet.
    val pickFile = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        saving = true
        scope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readUpTo(MAX_LYRICS_FILE_BYTES + 1)
                        if (bytes.size > MAX_LYRICS_FILE_BYTES) null else String(bytes, Charsets.UTF_8)
                    }
                }.getOrNull()
            }
            val problem = if (text == null) "No se ha podido leer el archivo (¿es una letra .lrc?)." else container.lyrics.saveFile(song, text)
            saving = false
            if (problem == null) {
                messenger.show("Letra guardada en Jellyfin")
                onDismiss()
            } else {
                messenger.show(problem)
            }
        }
    }

    val base = replaced ?: original
    val changed = replaced != null || (original != null && EditLine.fold(lines) != original!!.lines)
    val timed = base?.sync?.let { it != com.rubengb.kalena.domain.model.LyricsSync.NONE } == true
    /** New lyrics in the editor (from a tool): shown at once, saved with «Guardar». */
    val use: (Lyrics) -> Unit = { l -> replaced = l; lines.clear(); lines.addAll(EditLine.flatten(l.lines)); loadError = null; selected = null }
    val close = { if (changed && !saving) leaving = true else onDismiss() }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        WholeScreenWindow()
        BackHandler(onBack = close)
        Box(Modifier.fillMaxWidth().onScreen()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .background(editorBackground())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("lyrics_editor"),
            ) {
                val save: () -> Unit = {
                    base?.let { base ->
                        saving = true
                        scope.launch {
                            val problem = container.lyrics.saveEdited(song, base.copy(lines = EditLine.fold(lines)))
                            saving = false
                            if (problem == null) {
                                messenger.show("Letra guardada en Jellyfin")
                                onDismiss()
                            } else {
                                messenger.show(problem)
                            }
                        }
                    }
                }
                val onPaste = {
                    val copied = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    if (copied.isBlank()) messenger.show("No hay ninguna letra copiada") else textDialog = "Pegar la letra" to copied
                }
                val onWrite = { textDialog = "Escribir la letra" to (base?.takeIf { lines.isNotEmpty() }?.let { LrcWriter.write(it.copy(lines = EditLine.fold(lines))) }.orEmpty()) }
                val onSync: (() -> Unit)? = if (lines.any { it.line.text.isNotBlank() }) ({ tapSync = true }) else null
                val toolsEnabled = !saving && (base != null || loadError != null)
                if (Sonora.visual.material) {
                    MaterialLyricsEditorBody(
                        songTitle = listOfNotNull(song.title, song.artists.firstOrNull()?.name?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        lines = lines, timed = timed, loadError = loadError, loading = base == null && loadError == null,
                        selected = selected, onSelect = { selected = it }, onBack = close,
                        changed = changed, saving = saving, saveEnabled = changed && !saving && lines.any { it.line.text.isNotBlank() }, onSave = save,
                        onEdit = { editing = it },
                        onAddBelow = { i -> added = EditLine.insertAfter(lines, i, timed); editing = added; selected = null },
                        canCoro = { EditLine.canBeCoro(lines, it) },
                        onCoro = { EditLine.toggleCoro(lines, it) },
                        onDelete = { i -> lines.removeAt(i); EditLine.normalize(lines); selected = null },
                        toolsEnabled = toolsEnabled, onPaste = onPaste, onWrite = onWrite, onSearch = { searching = true }, onSync = onSync,
                        onFile = { pickFile.launch(arrayOf("*/*")) },
                    )
                } else {
                EditorHeader("Editar letra", song.title, onBack = close, saveEnabled = changed && !saving && lines.any { it.line.text.isNotBlank() }, saving = saving, onSave = save, saveTag = "lyrics_editor_save")
                LyricsToolRow(
                    onPaste = onPaste,
                    onWrite = onWrite,
                    onSearch = { searching = true },
                    onSync = onSync,
                    // Any type: Android rarely knows .lrc files by their type.
                    onFile = { pickFile.launch(arrayOf("*/*")) },
                    // Not while the song's lyrics load: they would land after the new ones.
                    enabled = toolsEnabled,
                )
                when {
                    loadError != null -> Message(loadError!!)
                    base == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.rubengb.kalena.ui.components.Spinner(color = Sonora.colors.accent) }
                    else -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                            item {
                                Text(
                                    if (timed) "Toca una línea para corregirla, o la papelera para borrarla. «Coro» la pone debajo de la de arriba, más pequeña, como en Apple Music. Los tiempos no cambian."
                                    else "Toca una línea para corregirla, o la papelera para borrarla.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Sonora.colors.textSecondary,
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                                )
                            }
                            itemsIndexed(lines) { i, entry ->
                                val line = entry.line
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 52.dp)
                                        .clickable(role = Role.Button, onClickLabel = "Corregir la línea") { editing = i }
                                        .padding(start = if (entry.coro) 48.dp else 24.dp, end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                        Text(
                                            line.text.ifBlank { "♪" },
                                            style = if (entry.coro) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                                            color = if (line.text.isBlank() || entry.coro) Sonora.colors.textSecondary else Sonora.colors.textPrimary,
                                        )
                                        line.startMs?.let {
                                            Text(formatDuration(it), style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textSecondary)
                                        }
                                    }
                                    if (timed && (entry.coro || EditLine.canBeCoro(lines, i))) {
                                        TextButton(onClick = { EditLine.toggleCoro(lines, i) }, modifier = Modifier.testTag("lyrics_editor_coro")) {
                                            Text(
                                                "Coro",
                                                color = if (entry.coro) Sonora.colors.accent else Sonora.colors.textSecondary,
                                                fontWeight = if (entry.coro) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        }
                                    }
                                    // «Añadir una línea debajo» (3.6.80): empty, written at once.
                                    if (!entry.coro) IconButton(onClick = { added = EditLine.insertAfter(lines, i, timed); editing = added }) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Añadir una línea debajo", tint = Sonora.colors.textSecondary)
                                    }
                                    IconButton(onClick = { lines.removeAt(i); EditLine.normalize(lines) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Borrar la línea", tint = Sonora.colors.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }
                }
            }

            editing?.let { index ->
                var text by remember(index) { mutableStateOf(lines.getOrNull(index)?.line?.text.orEmpty()) }
                val dropAdded = { if (added == index && lines.getOrNull(index)?.line?.text.isNullOrBlank()) lines.removeAt(index); added = null; editing = null }
                AlertDialog(
                    onDismissRequest = dropAdded,
                    icon = if (Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon(if (added == index) "add" else "edit") } } else null,
                    title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text(if (added == index) "Nueva línea" else "Corregir la línea") },
                    text = if (Sonora.visual.material) {
                        {
                            // Material 3 Expressive (Rubén, 17-dic): a soft block without a line round it.
                            com.rubengb.kalena.ui.material.MaterialDialogField(text, { text = it.replace('\n', ' ') }, Modifier.testTag("lyrics_editor_line"), singleLine = false)
                        }
                    } else { {
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it.replace('\n', ' ') },
                            colors = fieldColors(),
                            modifier = Modifier.fillMaxWidth().testTag("lyrics_editor_line"),
                        )
                    } },
                    confirmButton = {
                        val accept = {
                            lines.getOrNull(index)?.let { lines[index] = it.copy(line = LrcWriter.retext(it.line, text)) }
                            if (text.isBlank()) dropAdded() else { added = null; editing = null }
                        }
                        if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogButton("Aceptar", accept)
                        else TextButton(onClick = accept) { Text("Aceptar") }
                    },
                    dismissButton = { TextButton(onClick = dropAdded) { Text("Cancelar") } },
                )
            }
            textDialog?.let { (title, initial) ->
                LyricsTextDialog(initial, title, onDismiss = { textDialog = null }, onApply = { use(it); textDialog = null })
            }
            if (searching) LyricsSearchDialog(song, onDismiss = { searching = false }, onPick = { use(it); searching = false })
            if (tapSync) {
                // The lines to time: the sung ones (their background vocals go with them).
                val sung = EditLine.fold(lines).filter { it.text.isNotBlank() }
                TapSyncDialog(song, sung, onDismiss = { tapSync = false }, onDone = { use(tappedLyrics(it)); tapSync = false; messenger.show("Listo: revisa la letra y pulsa Guardar") })
            }
            if (leaving) {
                LeaveWithoutSaving("Los cambios que has hecho en la letra no se guardarán.", onLeave = { leaving = false; onDismiss() }, onStay = { leaving = false })
            }
        }
    }
}

/**
 * A line of the editor: the lyrics' lines one after another, each one's background vocals ([coro])
 * right after it.
 */
internal data class EditLine(val line: LyricLine, val coro: Boolean = false) {
    companion object {
        fun flatten(lines: List<LyricLine>): List<EditLine> = lines.flatMap { l ->
            listOfNotNull(EditLine(l.copy(background = null)), l.background?.let { EditLine(it, coro = true) })
        }

        /** Back to the lyrics' lines: each [coro] goes under the line above it. */
        fun fold(entries: List<EditLine>): List<LyricLine> {
            val out = ArrayList<LyricLine>(entries.size)
            for (e in entries) {
                val previous = out.lastOrNull()
                if (e.coro && previous != null && previous.background == null) out[out.lastIndex] = previous.copy(background = e.line)
                else out += e.line
            }
            return out
        }

        /** Line [i] may become the background vocals of the one above: that one is a sung line without them, and [i] has none of its own. */
        fun canBeCoro(entries: List<EditLine>, i: Int): Boolean {
            val e = entries.getOrNull(i) ?: return false
            val above = entries.getOrNull(i - 1) ?: return false
            return !e.coro && e.line.text.isNotBlank() && !above.coro && above.line.text.isNotBlank() && entries.getOrNull(i + 1)?.coro != true
        }

        /** Marks line [i] as background vocals (in parentheses, as they are written) or back as a line. */
        fun toggleCoro(entries: MutableList<EditLine>, i: Int) {
            val e = entries.getOrNull(i) ?: return
            when {
                e.coro -> entries[i] = EditLine(LrcWriter.outOfParentheses(e.line))
                canBeCoro(entries, i) -> entries[i] = EditLine(LrcWriter.inParentheses(e.line), coro = true)
            }
        }

        /** After deleting a line: background vocals with no line above them become a line. */
        fun normalize(entries: MutableList<EditLine>) {
            entries.indices.forEach { i ->
                val above = entries.getOrNull(i - 1)
                if (entries[i].coro && (above == null || above.coro)) entries[i] = entries[i].copy(coro = false)
            }
        }
    }
}

/** A lyrics file larger than this is not a lyrics file. */
private const val MAX_LYRICS_FILE_BYTES = 512 * 1024

/** Up to [limit] bytes of this stream (InputStream.readNBytes needs Android 13). */
private fun java.io.InputStream.readUpTo(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (out.size() < limit) {
        val n = read(buffer, 0, minOf(buffer.size, limit - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}
