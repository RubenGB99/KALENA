package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.data.repository.LyricsCandidate
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.TextButton
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/*
 * «Editar letra», more ways to have the lyrics (3.6.80, Jorge, 14-dic: «añade más maneras de editar
 * la letra, por ejemplo añadirla desde el portapapeles»; he chose all of them, in a row of buttons
 * under the title): paste them, write them whole, look for them on the internet, time them by
 * tapping while the song plays, and (as before) a .lrc file. Same in Galaxy and Material, each in
 * its own colours.
 */

/** The row of buttons under the editor's title. */
@Composable
internal fun LyricsToolRow(
    onPaste: () -> Unit,
    onWrite: () -> Unit,
    onSearch: () -> Unit,
    onSync: (() -> Unit)?,
    onFile: () -> Unit,
    enabled: Boolean,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ToolPill(Icons.Rounded.ContentPaste, "Pegar", enabled, "lyrics_tool_paste", onPaste)
        ToolPill(Icons.Rounded.Edit, "Escribir", enabled, "lyrics_tool_write", onWrite)
        ToolPill(Icons.Rounded.Search, "Buscar", enabled, "lyrics_tool_search", onSearch)
        if (onSync != null) ToolPill(Icons.Rounded.Timer, "Sincronizar", enabled, "lyrics_tool_sync", onSync)
        ToolPill(Icons.Rounded.UploadFile, ".lrc", enabled, "lyrics_editor_file", onFile)
    }
}

@Composable
private fun ToolPill(icon: ImageVector, label: String, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val material = Sonora.visual.material
    val bg = if (material) MaterialTheme.colorScheme.secondaryContainer else Sonora.colors.backgroundElevated
    val fg = if (material) MaterialTheme.colorScheme.onSecondaryContainer else Sonora.colors.textPrimary
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 16.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
    }
}

/**
 * «Escribir» and «Pegar»: the whole lyrics as text, to write or paste (an .lrc with its times, or
 * plain lines). «Usar» puts them in the editor; they are saved with its «Guardar».
 */
@Composable
internal fun LyricsTextDialog(initial: String, title: String, onDismiss: () -> Unit, onApply: (Lyrics) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    var problem by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text(title) },
        text = {
            Column {
                Text(
                    "Una línea por cada verso. Si la letra lleva tiempos ([01:23.45]), se mantienen.",
                    style = MaterialTheme.typography.bodyMedium, color = secondaryText(),
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; problem = null },
                    colors = fieldColors(),
                    minLines = 8,
                    maxLines = 14,
                    isError = problem != null,
                    supportingText = if (problem != null) { { Text(problem.orEmpty()) } } else null,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("lyrics_text_field"),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = LrcParser.fromFile(text)
                if (parsed == null) problem = "No hay ninguna línea de letra." else onApply(parsed)
            }, modifier = Modifier.testTag("lyrics_text_use")) { Text("Usar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** «Buscar»: lyrics from lrc.red and LRCLIB for what is written (the song's artist and title), to choose one. */
@Composable
internal fun LyricsSearchDialog(song: Song, onDismiss: () -> Unit, onPick: (Lyrics) -> Unit) {
    val container = LocalAppContainer.current
    val messenger = com.rubengb.kalena.ui.navigation.LocalMessenger.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf(listOfNotNull(song.primaryArtist?.name ?: song.albumArtist, song.title).joinToString(" ")) }
    var results by remember { mutableStateOf<List<LyricsCandidate>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    fun search() {
        busy = true; problem = null
        scope.launch {
            val found = container.lyrics.searchOnline(query)
            busy = false
            results = found.orEmpty()
            problem = when {
                found == null -> "No se ha podido buscar. ¿Hay conexión a internet?"
                found.isEmpty() -> "No se ha encontrado ninguna letra. Prueba con otras palabras."
                else -> null
            }
        }
    }
    LaunchedEffect(Unit) { search() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Buscar la letra") },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, colors = fieldColors(),
                    trailingIcon = { androidx.compose.material3.IconButton(onClick = ::search, enabled = !busy) { Icon(Icons.Rounded.Search, contentDescription = "Buscar") } },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { search() }),
                    modifier = Modifier.fillMaxWidth().testTag("lyrics_search_field"),
                )
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 380.dp).padding(top = 8.dp)) {
                    when {
                        busy -> com.rubengb.kalena.ui.components.Spinner(color = Sonora.colors.accent, modifier = Modifier.align(Alignment.Center))
                        problem != null -> Text(problem!!, style = MaterialTheme.typography.bodyMedium, color = secondaryText(), modifier = Modifier.align(Alignment.Center), textAlign = TextAlign.Center)
                        else -> LazyColumn {
                            items(results.orEmpty(), key = { it.source + it.key }) { c ->
                                Column(
                                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Usar esta letra") {
                                        busy = true
                                        scope.launch {
                                            val lyrics = container.lyrics.fetchOnline(c)
                                            busy = false
                                            if (lyrics == null) messenger.show("No se ha podido traer esa letra. Prueba con otra.") else onPick(lyrics)
                                        }
                                    }.padding(vertical = 10.dp),
                                ) {
                                    Text(c.title, style = MaterialTheme.typography.bodyLarge, color = primaryText(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        listOfNotNull(c.artist.ifBlank { null }, c.durationMs?.let { formatDuration(it) }, if (c.timed) "con tiempos" else "sin tiempos", c.source).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall, color = secondaryText(), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/**
 * «Sincronizar»: the song plays from the start and the person taps «Ahora» as each line begins
 * (as in Musixmatch); «Atrás» undoes the last one. At the last line the times go to the editor.
 */
@Composable
internal fun TapSyncDialog(song: Song, lines: List<LyricLine>, onDismiss: () -> Unit, onDone: (List<LyricLine>) -> Unit) {
    val container = LocalAppContainer.current
    val times = remember { mutableStateListOf<Long>() }
    var position by remember { mutableLongStateOf(0L) }
    var started by remember { mutableStateOf(false) }
    val material = Sonora.visual.material
    val scheme = MaterialTheme.colorScheme
    val accent = if (material) scheme.primary else Sonora.colors.accent
    LaunchedEffect(Unit) {
        // From the start, this song alone if another plays.
        if (container.player.state.value.current?.id == song.id) {
            container.player.seekTo(0L)
            if (!container.player.state.value.isPlaying) container.player.togglePlayPause()
        }
        else container.player.play(listOf(song), 0, PlaybackContext(ContextType.QUEUE))
        started = true
        while (true) withFrameMillis { position = container.player.currentPositionNow() }
    }
    val close = { onDismiss() }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        WholeScreenWindow()
        BackHandler(onBack = close)
        Column(
            Modifier.fillMaxSize().background(editorBackground()).statusBarsPadding().navigationBarsPadding().padding(24.dp).testTag("lyrics_tap_sync"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Sincronizar", style = MaterialTheme.typography.titleLarge, color = primaryText(), modifier = Modifier.weight(1f))
                TextButton(onClick = close) { Text("Cancelar") }
            }
            Text(
                "Toca «Ahora» justo cuando empiece cada línea. ${formatDuration(position)}",
                style = MaterialTheme.typography.bodyMedium, color = secondaryText(), modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            val i = times.size
            Text("${minOf(i + 1, lines.size)} de ${lines.size}", style = MaterialTheme.typography.labelLarge, color = secondaryText())
            Text(
                lines.getOrNull(i)?.text.orEmpty(), style = MaterialTheme.typography.headlineSmall, color = accent, textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 640.dp).padding(vertical = 16.dp),
            )
            lines.getOrNull(i + 1)?.let {
                Text(it.text, style = MaterialTheme.typography.bodyLarge, color = secondaryText(), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 640.dp))
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().height(96.dp).clip(RoundedCornerShape(48.dp)).background(accent)
                    .clickable(enabled = started && i < lines.size, role = Role.Button) {
                        // Never before the one above (a double tap): a tenth after it at least.
                        val t = maxOf(position, (times.lastOrNull() ?: -100L) + 100L)
                        times += t
                        if (times.size == lines.size) onDone(lines.mapIndexed { k, l -> l.retimed(times[k]) })
                    }
                    .testTag("lyrics_tap_now"),
                contentAlignment = Alignment.Center,
            ) {
                Text("Ahora", style = MaterialTheme.typography.headlineSmall, color = if (material) scheme.onPrimary else Color.White)
            }
            TextButton(
                onClick = {
                    if (times.isNotEmpty()) {
                        times.removeAt(times.lastIndex)
                        // Back a little before that line, to tap it again.
                        container.player.seekTo(maxOf(0L, (times.lastOrNull() ?: 0L)))
                    }
                },
                enabled = times.isNotEmpty(),
                modifier = Modifier.padding(top = 8.dp),
            ) { Text("Atrás") }
        }
    }
}

/** [this] line starting at [startMs], its background vocals with it; word times dropped (only lines are timed by tapping). */
internal fun LyricLine.retimed(startMs: Long): LyricLine =
    copy(startMs = startMs, cues = emptyList(), background = background?.copy(startMs = startMs, cues = emptyList()))

/** Lyrics timed line by line from [lines] (as [TapSyncDialog] gives them). */
internal fun tappedLyrics(lines: List<LyricLine>): Lyrics = Lyrics(lines, LyricsSync.LINE, "A mano")

/**
 * A new line below [i] (3.6.80, «añadir líneas que falten»): empty, to be written; timed lyrics
 * give it the time halfway to the next line (or 2 s after this one at the end).
 */
internal fun EditLine.Companion.insertAfter(entries: MutableList<EditLine>, i: Int, timed: Boolean): Int {
    // After this line's background vocals, if it has them.
    var at = i + 1
    while (entries.getOrNull(at)?.coro == true) at++
    val here = entries.getOrNull(i)?.line?.startMs
    val next = entries.drop(at).firstOrNull { !it.coro }?.line?.startMs
    val start = when {
        !timed || here == null -> null
        next != null && next > here -> here + (next - here) / 2
        else -> here + 2_000L
    }
    entries.add(at, EditLine(LyricLine("", start, emptyList())))
    return at
}

@Composable
private fun primaryText(): Color = if (Sonora.visual.material) MaterialTheme.colorScheme.onSurface else Sonora.colors.textPrimary

@Composable
private fun secondaryText(): Color = if (Sonora.visual.material) MaterialTheme.colorScheme.onSurfaceVariant else Sonora.colors.textSecondary
