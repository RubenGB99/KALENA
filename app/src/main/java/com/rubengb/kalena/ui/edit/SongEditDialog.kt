package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.lyrics.AiNeed
import com.rubengb.kalena.data.lyrics.LyricsFlow
import com.rubengb.kalena.data.edit.EditPermissions
import com.rubengb.kalena.data.edit.LrcWriter
import com.rubengb.kalena.data.edit.LyricsSaveResult
import com.rubengb.kalena.data.edit.SongInfo
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.Sonora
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
    var lyricStep by remember { mutableStateOf<LyricStep?>(null) }
    var doubtful by remember { mutableStateOf(emptySet<Int>()) }
    var tapSync by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var searchNote by remember { mutableStateOf<String?>(null) }
    // The guided editor: the step open over the editor, the lyric chosen to preview, what is left
    // for the AI and where the times come from (until «Guardar»).
    var guide by remember { mutableStateOf<Guide?>(null) }
    var manual by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf<LyricsChoice?>(null) }
    var aiNeed by remember { mutableStateOf(AiNeed.WORDS_IN_LINES) }
    var linesFrom by remember { mutableStateOf<String?>(null) }
    var disputes by remember { mutableStateOf(emptyList<com.rubengb.kalena.lyricsai.Dispute>()) }
    var provenance by remember { mutableStateOf<LyricsProvenance?>(null) }
    val search = remember { LyricsSearch(container.lyricsSources, scope) }
    val appSettings by container.settings.settings.collectAsStateWithLifecycle()
    val liriqoOn = appSettings.liriqoLyrics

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
            // An AI result waiting for review (asked here or prepared for the whole library): shown first.
            lyricStep = if (container.lyricsAi.result(song.id) != null) LyricStep.SYNC else firstStep(lines)
            // An AI result waiting (or the AI still working on this song): its screen, first.
            if (container.lyricsAi.result(song.id) != null || container.lyricsAi.startedAt(song.id) != null) {
                disputes = container.lyricsAi.disputes(song.id)
                aiNeed = if (disputes.isNotEmpty()) AiNeed.REFINE_WORDS else LyricsFlow.aiNeed(lines)
                guide = Guide.AI
            }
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
    val restore: () -> Unit = {
        scope.launch {
            saving = true
            when (val r = editor.restoreLyrics(song)) {
                LyricsSaveResult.Saved -> { messenger.show("Se ha recuperado la letra original"); onDismiss() }
                LyricsSaveResult.Shadowed -> onDismiss()
                is LyricsSaveResult.Failed -> messenger.show(r.error.message)
            }
            saving = false
        }
    }
    /** After using times found online: the AI only if words are missing (it asks first). */
    fun afterTimes(newLines: List<LyricLine>, from: String, disagreements: List<com.rubengb.kalena.data.lyrics.WordDisagreement> = emptyList()) {
        // Words two sources disagree on are only marked: measured with Apple Music against QQ Music,
        // the first source was already right in 37 of 38, and the AI could not judge them.
        val need = LyricsFlow.aiNeed(newLines)
        disputes = emptyList()
        if (need == AiNeed.WORDS_IN_LINES) {
            aiNeed = need
            linesFrom = from
            guide = Guide.AI
        } else {
            guide = null
        }
    }

    // Edge to edge, with the bars' room kept by the content: as a plain dialog, some phones put
    // the window below the status bar at full height and its bottom (the player) was cut off.
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        WholeScreenWindow()
        BackHandler(onBack = close)
        // Everything inside the part of the window that is on the screen (see [onScreen]).
        Box(Modifier.fillMaxWidth().onScreen()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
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
                                } else if (manual) {
                                    Column(Modifier.fillMaxSize()) {
                                        BackHandler { manual = false }
                                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text("Edición manual", style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary, modifier = Modifier.weight(1f))
                                            TextButton(onClick = { manual = false }, modifier = Modifier.testTag("lyrics_manual_done")) { Text("Volver al karaoke", color = Sonora.colors.accent) }
                                        }
                                        LyricsTab(
                                            song = song,
                                            lines = lines,
                                            source = lyricsSource,
                                            step = lyricStep ?: firstStep(lines),
                                            onStep = { lyricStep = it },
                                            doubtful = doubtful,
                                            onDoubtful = { doubtful = it },
                                            onChange = { lines = it; provenance = null },
                                            onTapSync = { tapSync = true },
                                            onSearch = { searching = true },
                                            searchNote = searchNote,
                                            onAiApplied = { searchNote = null },
                                            canRestore = hasOriginalLyrics,
                                            onRestore = restore,
                                        )
                                    }
                                } else if (lines.none { it.text.isNotBlank() }) {
                                    LyricsEmpty(onFind = { guide = Guide.FIND_LYRICS }, onWrite = { manual = true; lyricStep = LyricStep.WRITE })
                                } else {
                                    KaraokeFinal(
                                        song = song,
                                        lines = lines,
                                        doubtful = doubtful,
                                        provenance = provenance,
                                        source = lyricsSource,
                                        changed = lyricsChanged,
                                        actions = KaraokeActions(
                                            findLyrics = { guide = Guide.FIND_LYRICS },
                                            findSync = { guide = Guide.FIND_SYNC },
                                            ai = { disputes = emptyList(); aiNeed = LyricsFlow.aiNeed(lines); linesFrom = provenance?.source; guide = Guide.AI },
                                            manual = { manual = true; lyricStep = firstStep(lines) },
                                            restore = if (hasOriginalLyrics) restore else null,
                                            save = { confirming = true },
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (tapSync) {
                TapSyncScreen(
                    song = song,
                    lines = lines,
                    onDone = {
                        lines = it
                        doubtful = emptySet()
                        searchNote = null
                        tapSync = false
                        lyricStep = LyricStep.REVIEW
                    },
                    onCancel = { tapSync = false },
                )
            }

            // «Buscar letra y tiempos»: what is chosen only changes the editor; «Guardar» saves it.
            if (searching) {
                LyricsSearchScreen(
                    song = song,
                    lines = lines,
                    sources = container.lyricsSources,
                    liriqoOn = container.settings.current.liriqoLyrics,
                    onApply = { result, source ->
                        lines = result.lines
                        doubtful = emptySet()
                        searchNote = com.rubengb.kalena.data.lyrics.LyricsSearchModel.summary(result.report, source)
                        searching = false
                        lyricStep = if (result.lines.any { it.startMs != null }) LyricStep.REVIEW else LyricStep.SYNC
                    },
                    onClose = { searching = false },
                )
            }

            when (guide) {
                Guide.FIND_LYRICS -> FindLyricsScreen(
                    song = song,
                    current = lines,
                    currentSource = lyricsSource,
                    search = search,
                    liriqoOn = liriqoOn,
                    askLiriqoFirst = !appSettings.liriqoLyrics && !appSettings.liriqoAsked,
                    onLiriqoAnswer = { yes -> scope.launch { container.settings.update { it.copy(liriqoLyrics = it.liriqoLyrics || yes, liriqoAsked = true) } } },
                    onOpen = { choice = it; guide = Guide.PREVIEW },
                    onWrite = { guide = null; manual = true; lyricStep = LyricStep.WRITE },
                    onClose = { guide = null },
                )
                Guide.PREVIEW -> choice?.let { c ->
                    LyricsPreviewScreen(
                        song = song,
                        choice = c,
                        onUse = {
                            // The chosen text is the lyric from now on, exactly as it is (its times come next).
                            if (!c.mine) {
                                lines = c.lines
                                doubtful = emptySet()
                                provenance = null
                            }
                            guide = Guide.FIND_SYNC
                        },
                        onOther = { guide = Guide.FIND_LYRICS },
                    )
                }
                Guide.FIND_SYNC -> FindSyncScreen(
                    song = song,
                    lines = lines,
                    search = search,
                    liriqoOn = liriqoOn,
                    onTurnOnLiriqo = { scope.launch { container.settings.update { it.copy(liriqoLyrics = true, liriqoAsked = true) } } },
                    onUse = { best ->
                        lines = best.transfer.lines
                        doubtful = LyricsFlow.doubtfulLines(best.disagreements)
                        searchNote = null
                        provenanceOf(best).let { p -> provenance = p; afterTimes(best.transfer.lines, p.source, best.disagreements) }
                    },
                    onOthers = { guide = Guide.OTHERS },
                    onAi = { aiNeed = AiNeed.FULL; linesFrom = null; guide = Guide.AI },
                    onManual = { guide = null; manual = true; lyricStep = LyricStep.SYNC },
                    onClose = { guide = null },
                )
                Guide.OTHERS -> LyricsSearchScreen(
                    song = search.query ?: song,
                    lines = lines,
                    sources = container.lyricsSources,
                    liriqoOn = liriqoOn,
                    initial = search.results,
                    onApply = { result, source ->
                        lines = result.lines
                        doubtful = emptySet()
                        provenance = LyricsProvenance(
                            source = source,
                            sync = if (result.report.wordLines > 0) "Palabra a palabra" else if (result.report.lineOnlyLines > 0) "Por línea" else "Sin tiempos",
                            estimated = result.report.estimatedWords,
                        )
                        afterTimes(result.lines, source)
                    },
                    onClose = { guide = Guide.FIND_SYNC },
                )
                Guide.AI -> LyricsAiScreen(
                    song = song,
                    lines = lines,
                    need = aiNeed,
                    linesFrom = linesFrom,
                    disputes = disputes,
                    onApply = { r ->
                        lines = r.lines
                        doubtful = r.doubtful.toSet()
                        searchNote = null
                        provenance = if (r.disputed > 0) {
                            (provenance ?: LyricsProvenance(source = linesFrom ?: "Fuentes", sync = "Palabra a palabra")).copy(
                                ai = "${r.disputed} palabras repasadas: ${r.changed} cambiadas, ${r.confirmed} confirmadas",
                                agreement = null,
                            )
                        } else {
                            LyricsProvenance(
                                source = linesFrom?.let { "$it + IA" } ?: "IA en este móvil",
                                sync = "Palabra a palabra",
                                ai = "${r.timedLines} de ${r.totalLines} líneas",
                            )
                        }
                        container.lyricsAi.forget(song.id)
                        guide = null
                    },
                    onSkip = { guide = null },
                    onClose = { guide = null },
                )
                null -> Unit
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
                            if (lyricsChanged) {
                                val edited = editedLyrics ?: Lyrics(emptyList(), LyricsSync.NONE, "Jellyfin")
                                when (val r = editor.saveLyrics(song, edited, originalLyrics)) {
                                    LyricsSaveResult.Saved -> originalLyrics = edited
                                    LyricsSaveResult.Shadowed -> { ok = false; shadowed = true }
                                    is LyricsSaveResult.Failed -> { ok = false; messenger.show(r.error.message) }
                                }
                            }
                            if (ok && infoChanged) {
                                when (val r = editor.saveInfo(song.id, originalInfo!!, info!!)) {
                                    is Outcome.Success -> { originalInfo = info; container.library.invalidate() }
                                    is Outcome.Failure -> { ok = false; messenger.show(r.error.message) }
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
}

/** The guided editor's steps, each over the editor. */
private enum class Guide { FIND_LYRICS, PREVIEW, FIND_SYNC, OTHERS, AI }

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
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField("Año", info.year, Modifier.weight(1f)) { onChange(info.copy(year = it)) }
            NumberField("Pista", info.track, Modifier.weight(1f)) { onChange(info.copy(track = it)) }
            NumberField("Disco", info.disc, Modifier.weight(1f)) { onChange(info.copy(disc = it)) }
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
internal fun fieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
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
// ---------------------------------------------------------------------------------- Summary

private fun describeChanges(before: SongInfo, after: SongInfo): List<String> = buildList {
    fun item(label: String, a: String, b: String) { if (a.trim() != b.trim()) add("$label: «${a.ifBlank { "—" }}» → «${b.ifBlank { "—" }}»") }
    fun clean(l: List<String>) = l.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("; ")
    item("Título", before.title, after.title)
    item("Artistas", clean(before.artists), clean(after.artists))
    item("Artista del álbum", before.albumArtist, after.albumArtist)
    item("Álbum", before.album, after.album)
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

/**
 * The editor's window over the whole screen, bars included; its content keeps their room with the
 * insets paddings. Some phones (a Galaxy S26) still fitted the dialog window between the system
 * bars: it started below the status bar with the full screen's height, so its bottom was cut off.
 */
@Composable
private fun WholeScreenWindow() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        var parent: android.view.ViewParent? = view.parent
        var window: android.view.Window? = null
        while (parent != null && window == null) {
            window = (parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            parent = parent.parent
        }
        window?.let { w ->
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                w.attributes = w.attributes.apply { fitInsetsTypes = 0 }
            } else {
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
            }
        }
        onDispose { }
    }
}

/**
 * Keeps the editor on the screen. Some phones (a Galaxy S26) put the dialog's window below the
 * status bar but as tall as the whole screen, so its bottom (the buttons, the player of
 * «Revisar») was off the screen whatever the window was asked to be: the content is made as tall
 * as the part of the window that is on the screen. Elsewhere it simply fills the window.
 */
@Composable
private fun Modifier.onScreen(): Modifier {
    val view = androidx.compose.ui.platform.LocalView.current
    var visible by remember { mutableStateOf<Int?>(null) }
    androidx.compose.runtime.DisposableEffect(view) {
        val check = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            val at = IntArray(2)
            view.getLocationOnScreen(at)
            val screen = screenHeight(view)
            val space = screen - at[1]
            // Only when part of the window is off the screen; once fitted, it follows the window's top.
            if ((visible == null && view.height > space && space > 0) || (visible != null && visible != space)) {
                android.util.Log.i("KalenaEditor", "ventana: arriba ${at[1]} px, alto ${view.height} px, pantalla $screen px: se ajusta a $space px")
                visible = space
            }
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(check)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(check) }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    return visible?.let { h -> height(with(density) { h.toDp() }) } ?: fillMaxHeight()
}

/** Height of the whole screen, system bars included. */
private fun screenHeight(view: android.view.View): Int =
    if (android.os.Build.VERSION.SDK_INT >= 30) {
        view.context.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds.height()
    } else {
        val metrics = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        view.display?.getRealMetrics(metrics)
        metrics.heightPixels.takeIf { it > 0 } ?: view.rootView.height
    }
