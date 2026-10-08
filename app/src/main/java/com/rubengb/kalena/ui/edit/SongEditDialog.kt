package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.edit.EditPermissions
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.data.edit.LyricsSaveResult
import com.rubengb.kalena.data.edit.SongInfo
import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.launch

/**
 * «Editar» from a song's menu: its details and its lyrics (with their times), shown as they
 * are and saved in Jellyfin so every app sees the change. Only what this user may change is
 * offered ([EditPermissions]); nothing is sent until «Guardar» and a summary of the changes.
 */
@Composable
fun SongEditDialog(song: Song, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val editor = container.songEditor
    val scope = rememberCoroutineScope()

    var permissions by remember { mutableStateOf<EditPermissions?>(null) }
    var originalInfo by remember { mutableStateOf<SongInfo?>(null) }
    var info by remember { mutableStateOf<SongInfo?>(null) }
    var savedOriginalInfo by remember { mutableStateOf<SongInfo?>(null) }
    var originalLyrics by remember { mutableStateOf<Lyrics?>(null) }
    var lines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricsSource by remember { mutableStateOf<String?>(null) }
    var hasOriginalLyrics by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var lyricsLoaded by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(0) }
    var confirming by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var shadowed by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }

    LaunchedEffect(song.id) {
        val p = editor.permissions()
        if (!p.info) tab = 1
        permissions = p
        if (!p.any) {
            loadError = "Tu usuario de Jellyfin no puede editar canciones. Hace falta ser administrador (o tener el permiso «Gestionar letras» para la letra)."
            return@LaunchedEffect
        }
        if (p.info) {
            when (val r = editor.info(song.id)) {
                is Outcome.Success -> { originalInfo = r.value; info = r.value }
                is Outcome.Failure -> loadError = r.error.message
            }
            savedOriginalInfo = runCatching { editor.originalInfo(song.id) }.getOrNull()
        }
        if (p.lyrics) {
            val current = editor.currentLyrics(song)
            originalLyrics = current
            lines = current?.lines.orEmpty()
            lyricsSource = current?.source
            hasOriginalLyrics = runCatching { editor.originalLyrics(song.id) }.getOrNull() != null
        }
        lyricsLoaded = true
    }

    val editedLyrics: Lyrics? = lines.takeIf { l -> l.any { it.text.isNotBlank() } }
        ?.let { Lyrics(it, LrcWriter.syncOf(it), "Jellyfin") }
    val infoChanged = info != null && info != originalInfo
    val lyricsChanged = permissions?.lyrics == true &&
        (editedLyrics?.let { LrcWriter.write(it) } ?: "") != (originalLyrics?.let { LrcWriter.write(it) } ?: "")
    val changed = infoChanged || lyricsChanged

    val close = { if (changed && !saving) leaving = true else onDismiss() }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler(onBack = close)
        Column(
            Modifier
                .fillMaxSize()
                .background(Sonora.colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .testTag("song_editor"),
        ) {
            // Header: back, title and «Guardar».
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SettingsBackButton(onBack = close)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Editar canción", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
                    Text(song.title, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { confirming = true },
                    enabled = changed && !saving,
                    colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("song_editor_save"),
                ) {
                    if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Sonora.colors.background)
                    else Text("Guardar")
                }
            }
            val p = permissions
            when {
                loadError != null -> Message(loadError!!)
                p == null || (p.info && info == null) || (tab == 1 && !lyricsLoaded) -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Sonora.colors.accent) }
                else -> {
                    if (p.info && p.lyrics) {
                        TabRow(
                            selectedTabIndex = tab,
                            containerColor = Sonora.colors.background,
                            contentColor = Sonora.colors.accent,
                            indicator = { positions -> TabRowDefaults.SecondaryIndicator(Modifier.tabIndicatorOffset(positions[tab]), color = Sonora.colors.accent) },
                            divider = {},
                        ) {
                            Tab(tab == 0, onClick = { tab = 0 }, text = { Text("Información") }, selectedContentColor = Sonora.colors.accent, unselectedContentColor = Sonora.colors.textSecondary)
                            Tab(tab == 1, onClick = { tab = 1 }, text = { Text("Letra") }, selectedContentColor = Sonora.colors.accent, unselectedContentColor = Sonora.colors.textSecondary, modifier = Modifier.testTag("edit_tab_lyrics"))
                        }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                            if (tab == 0 && p.info) {
                                InfoTab(
                                    info!!,
                                    onChange = { info = it },
                                    canRestore = savedOriginalInfo != null,
                                    onRestore = {
                                        scope.launch {
                                            saving = true
                                            when (val r = editor.restoreInfo(song.id)) {
                                                is Outcome.Success -> {
                                                    container.library.invalidate()
                                                    messenger.show("Se han recuperado los datos originales")
                                                    onDismiss()
                                                }
                                                is Outcome.Failure -> messenger.show(r.error.message)
                                            }
                                            saving = false
                                        }
                                    },
                                )
                            } else {
                                LyricsTab(
                                    song = song,
                                    lines = lines,
                                    source = lyricsSource,
                                    onChange = { lines = it },
                                    canRestore = hasOriginalLyrics,
                                    onRestore = {
                                        scope.launch {
                                            saving = true
                                            when (val r = editor.restoreLyrics(song)) {
                                                LyricsSaveResult.Saved -> { messenger.show("Se ha recuperado la letra original"); onDismiss() }
                                                LyricsSaveResult.Shadowed -> onDismiss()
                                                is LyricsSaveResult.Failed -> messenger.show(r.error.message)
                                            }
                                            saving = false
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (confirming) {
            ConfirmChanges(
                infoChanges = if (infoChanged) describeChanges(originalInfo!!, info!!) else emptyList(),
                lyricsChanged = lyricsChanged,
                lyricsLines = editedLyrics?.lines?.count { it.text.isNotBlank() } ?: 0,
                onDismiss = { confirming = false },
                onConfirm = {
                    confirming = false
                    saving = true
                    scope.launch {
                        var ok = true
                        if (infoChanged) {
                            when (val r = editor.saveInfo(song.id, originalInfo!!, info!!)) {
                                is Outcome.Success -> { originalInfo = info; container.library.invalidate() }
                                is Outcome.Failure -> { ok = false; messenger.show(r.error.message) }
                            }
                        }
                        if (ok && lyricsChanged) {
                            val edited = editedLyrics ?: Lyrics(emptyList(), LyricsSync.NONE, "Jellyfin")
                            when (val r = editor.saveLyrics(song, edited, originalLyrics)) {
                                LyricsSaveResult.Saved -> originalLyrics = edited
                                LyricsSaveResult.Shadowed -> { ok = false; shadowed = true }
                                is LyricsSaveResult.Failed -> { ok = false; messenger.show(r.error.message) }
                            }
                        }
                        saving = false
                        if (ok) {
                            messenger.show("Cambios guardados en Jellyfin")
                            onDismiss()
                        }
                    }
                },
            )
        }
        if (shadowed) {
            AlertDialog(
                onDismissRequest = { shadowed = false; onDismiss() },
                title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("La letra no se ve todavía") },
                text = {
                    Text(
                        "Jellyfin ha guardado la letra nueva, pero sigue mostrando un archivo de letra (.lrc) que hay junto a la canción en tu carpeta de música.\n\n" +
                            "Para que se vea la nueva: en Jellyfin, Panel de control → Bibliotecas → tu biblioteca de música, activa «Guardar las letras en las carpetas de medios» y vuelve a guardar desde Kalena. " +
                            "También puedes borrar ese .lrc de la carpeta.",
                    )
                },
                confirmButton = { TextButton(onClick = { shadowed = false; onDismiss() }) { Text("Entendido") } },
            )
        }
        if (leaving) {
            AlertDialog(
                onDismissRequest = { leaving = false },
                title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Salir sin guardar?") },
                text = { Text("Los cambios que has hecho no se guardarán.") },
                confirmButton = { TextButton(onClick = { leaving = false; onDismiss() }) { Text("Salir", color = Sonora.colors.danger) } },
                dismissButton = { TextButton(onClick = { leaving = false }) { Text("Seguir editando") } },
            )
        }
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textSecondary)
    }
}

// ---------------------------------------------------------------------------------- Details

@Composable
private fun InfoTab(info: SongInfo, onChange: (SongInfo) -> Unit, canRestore: Boolean, onRestore: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Field("Título", info.title, "edit_title") { onChange(info.copy(title = it)) }
        Field("Artistas", info.artists.joinToString("; "), "edit_artists", hint = "Si son varios, sepáralos con «;»") {
            onChange(info.copy(artists = it.split(';').map(String::trim)))
        }
        Field("Artista del álbum", info.albumArtist, "edit_album_artist") { onChange(info.copy(albumArtist = it)) }
        Field("Álbum", info.album, "edit_album") { onChange(info.copy(album = it)) }
        Field("Género", info.genres.joinToString("; "), "edit_genres", hint = "Si son varios, sepáralos con «;»") {
            onChange(info.copy(genres = it.split(';').map(String::trim)))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField("Año", info.year, Modifier.weight(1f)) { onChange(info.copy(year = it)) }
            NumberField("N.º de pista", info.track, Modifier.weight(1f)) { onChange(info.copy(track = it)) }
            NumberField("N.º de disco", info.disc, Modifier.weight(1f)) { onChange(info.copy(disc = it)) }
        }
        Spacer(Modifier.padding(6.dp))
        Note(
            "Se guarda en tu Jellyfin, así que lo verás igual en todas las apps. La canción queda bloqueada en Jellyfin para que " +
                "los escaneos no deshagan tus cambios. El archivo de audio no se modifica.",
        )
        if (canRestore) {
            TextButton(onClick = onRestore) {
                Icon(Icons.Rounded.Restore, contentDescription = null, tint = Sonora.colors.accent)
                Spacer(Modifier.width(8.dp))
                Text("Recuperar los datos originales", color = Sonora.colors.accent)
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, tag: String, hint: String? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = hint?.let { h -> @Composable { Text(h) } },
        singleLine = true,
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag(tag),
    )
}

@Composable
private fun NumberField(label: String, value: Int?, modifier: Modifier, onChange: (Int?) -> Unit) {
    OutlinedTextField(
        value = value?.toString().orEmpty(),
        onValueChange = { t -> val digits = t.filter(Char::isDigit).take(4); onChange(digits.toIntOrNull()) },
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = fieldColors(),
        modifier = modifier.padding(vertical = 4.dp),
    )
}

/** The text fields of Kalena (as in the login screen). */
@Composable
private fun fieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Sonora.colors.accent,
    unfocusedBorderColor = Sonora.colors.divider,
    focusedLabelColor = Sonora.colors.accent,
    cursorColor = Sonora.colors.accent,
)

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
}

// ---------------------------------------------------------------------------------- Lyrics

/**
 * The lyrics line by line with their times. While this song plays, «Marcar» puts the current
 * moment on a line; −/+ move a line (or the whole lyrics) a tenth of a second. «Texto LRC»
 * shows and edits them exactly as they are saved, word times included.
 */
@Composable
private fun LyricsTab(
    song: Song,
    lines: List<LyricLine>,
    source: String?,
    onChange: (List<LyricLine>) -> Unit,
    canRestore: Boolean,
    onRestore: () -> Unit,
) {
    val container = LocalAppContainer.current
    val player by container.player.state.collectAsStateWithLifecycle()
    val position by container.player.position.collectAsStateWithLifecycle()
    val isThisSong = player.current?.id == song.id
    var raw by remember { mutableStateOf(lines.isEmpty()) }
    var rawText by remember { mutableStateOf("") }
    val sync = LrcWriter.syncOf(lines)

    fun toRaw() {
        rawText = if (lines.isEmpty()) "" else LrcWriter.write(Lyrics(lines, sync, "Jellyfin"))
        raw = true
    }

    fun fromRaw() {
        val parsed = LrcParser.parse(rawText, "Jellyfin") ?: LrcParser.plain(rawText, "Jellyfin")
        onChange(parsed?.lines.orEmpty())
        raw = false
    }

    Column(Modifier.fillMaxSize()) {
        // What there is and how it is synced, and the player for marking times.
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).glass(KalenaShapes.container).padding(14.dp)) {
            Text(
                when {
                    lines.isEmpty() && !raw -> "Sin letra"
                    sync == LyricsSync.WORD -> "Sincronizada palabra por palabra"
                    sync == LyricsSync.LINE -> "Sincronizada por líneas"
                    else -> "Sin tiempos"
                } + (source?.let { " · ahora viene de $it" } ?: ""),
                style = MaterialTheme.typography.labelLarge,
                color = Sonora.colors.textSecondary,
            )
            Spacer(Modifier.padding(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = {
                    if (isThisSong) container.player.togglePlayPause()
                    else container.player.play(listOf(song), 0, PlaybackContext(ContextType.SONG, song.id, song.title))
                }) {
                    Icon(
                        if (isThisSong && player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isThisSong && player.isPlaying) "Pausar" else "Reproducir esta canción",
                        tint = Sonora.colors.accent,
                    )
                }
                Text(
                    if (isThisSong) LrcWriter.stamp(position) else "Reprodúcela para marcar los tiempos mientras suena",
                    style = if (isThisSong) MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace) else MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (isThisSong) {
                    TextButton(onClick = { container.player.seekTo((position - 5_000).coerceAtLeast(0)) }) { Text("−5 s") }
                }
            }
            if (!raw && sync != LyricsSync.NONE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Mover toda la letra", style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onChange(lines.map { LrcWriter.shift(it, -100) }) }) { Text("−0,1 s") }
                    TextButton(onClick = { onChange(lines.map { LrcWriter.shift(it, 100) }) }) { Text("+0,1 s") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { if (raw) fromRaw() else toRaw() }, modifier = Modifier.testTag("edit_lyrics_mode")) {
                    Text(if (raw) "Ver línea a línea" else "Editar como texto (LRC)", color = Sonora.colors.accent)
                }
                if (canRestore) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onRestore) { Text("Recuperar la original", color = Sonora.colors.accent) }
                }
            }
        }

        if (raw) {
            OutlinedTextField(
                value = rawText,
                onValueChange = {
                    rawText = it
                    val parsed = LrcParser.parse(it, "Jellyfin") ?: LrcParser.plain(it, "Jellyfin")
                    onChange(parsed?.lines.orEmpty())
                },
                placeholder = { Text("[00:12.50]Primera línea\n[00:16.20]Segunda línea\n\nO la letra sin tiempos, una línea por verso.") },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                colors = fieldColors(),
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp).testTag("edit_lyrics_raw"),
            )
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp)) {
                itemsIndexed(lines) { index, line ->
                    LyricLineRow(
                        line = line,
                        canMark = isThisSong,
                        onMark = { onChange(lines.toMutableList().also { it[index] = markAt(line, position) }) },
                        onShift = { d -> onChange(lines.toMutableList().also { it[index] = LrcWriter.shift(line, d) }) },
                        onText = { t -> onChange(lines.toMutableList().also { it[index] = LrcWriter.retext(line, t) }) },
                        onDelete = { onChange(lines.toMutableList().also { it.removeAt(index) }) },
                    )
                }
                item {
                    TextButton(onClick = {
                        val start = if (isThisSong) position else lines.lastOrNull()?.startMs?.plus(3_000)
                        onChange(lines + LyricLine("", if (sync == LyricsSync.NONE && !isThisSong) null else start, emptyList()))
                    }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = Sonora.colors.accent)
                        Spacer(Modifier.width(8.dp))
                        Text("Añadir línea", color = Sonora.colors.accent)
                    }
                }
            }
        }
    }
}

/** [line] starting at [positionMs] (its word times move with it). */
private fun markAt(line: LyricLine, positionMs: Long): LyricLine {
    val start = line.startMs ?: return line.copy(startMs = positionMs, cues = emptyList())
    return LrcWriter.shift(line, positionMs - start)
}

@Composable
private fun LyricLineRow(
    line: LyricLine,
    canMark: Boolean,
    onMark: () -> Unit,
    onShift: (Long) -> Unit,
    onText: (String) -> Unit,
    onDelete: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                line.startMs?.let { LrcWriter.stamp(it) } ?: "--:--.--",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                color = if (line.startMs != null) Sonora.colors.accent else Sonora.colors.textTertiary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Sonora.colors.accent.copy(alpha = 0.12f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
            if (line.startMs != null) {
                SmallButton("−0,1") { onShift(-100) }
                SmallButton("+0,1") { onShift(100) }
            }
            if (canMark) SmallButton("Marcar", accent = true, onClick = onMark)
            if (line.cues.size >= 2) {
                Text("palabra a palabra", style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textTertiary, modifier = Modifier.padding(start = 6.dp))
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onDelete, modifier = Modifier.semantics { contentDescription = "Quitar línea" }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Sonora.colors.textTertiary)
            }
        }
        OutlinedTextField(
            value = line.text,
            onValueChange = onText,
            placeholder = { Text("(instrumental)") },
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        )
    }
}

@Composable
private fun SmallButton(label: String, accent: Boolean = false, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (accent) Sonora.colors.background else Sonora.colors.textPrimary,
        modifier = Modifier
            .padding(start = 6.dp)
            .clip(RoundedCornerShape(50))
            .background(if (accent) Sonora.colors.accent else Sonora.colors.textPrimary.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

// ---------------------------------------------------------------------------------- Summary

private fun describeChanges(before: SongInfo, after: SongInfo): List<String> = buildList {
    fun item(label: String, a: String, b: String) { if (a.trim() != b.trim()) add("$label: «${a.ifBlank { "—" }}» → «${b.ifBlank { "—" }}»") }
    fun clean(l: List<String>) = l.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; ")
    item("Título", before.title, after.title)
    item("Artistas", clean(before.artists), clean(after.artists))
    item("Artista del álbum", before.albumArtist, after.albumArtist)
    item("Álbum", before.album, after.album)
    item("Género", clean(before.genres), clean(after.genres))
    item("Año", before.year?.toString().orEmpty(), after.year?.toString().orEmpty())
    item("N.º de pista", before.track?.toString().orEmpty(), after.track?.toString().orEmpty())
    item("N.º de disco", before.disc?.toString().orEmpty(), after.disc?.toString().orEmpty())
}

@Composable
private fun ConfirmChanges(infoChanges: List<String>, lyricsChanged: Boolean, lyricsLines: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Guardar en Jellyfin?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                infoChanges.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                if (lyricsChanged) {
                    Text(
                        if (lyricsLines == 0) "• La letra se quedará vacía" else "• La letra (${com.rubengb.kalena.core.pluralEs(lyricsLines, "línea", "líneas")})",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
                Spacer(Modifier.padding(4.dp))
                Text(
                    "Se cambia en tu servidor y lo verás en todas las apps. Siempre podrás recuperar lo original desde aquí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.testTag("song_editor_confirm")) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Revisar") } },
    )
}
