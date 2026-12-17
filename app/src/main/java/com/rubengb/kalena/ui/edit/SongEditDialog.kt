package com.rubengb.kalena.ui.edit

import com.rubengb.kalena.ui.material.riseIn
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import com.rubengb.kalena.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.edit.SongInfo
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * «Editar» from a song's menu: its details, shown as they are and saved in Jellyfin so every app
 * sees the change. Only administrators may change them ([EditPermissions]); nothing is sent until
 * «Guardar» and a summary of the changes.
 */
@Composable
fun SongEditDialog(song: Song, onDismiss: () -> Unit, /** As if loaded (pictures in the tests). */ shown: SongInfo? = null) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val editor = container.songEditor
    val scope = rememberCoroutineScope()

    var originalInfo by remember { mutableStateOf<SongInfo?>(null) }
    var info by remember { mutableStateOf<SongInfo?>(null) }
    var savedOriginalInfo by remember { mutableStateOf<SongInfo?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    // The cover (2.35.0): a picture picked for this song, or back to its album's.
    var pickedCover by remember { mutableStateOf<android.net.Uri?>(null) }
    val ownCover = song.id in com.rubengb.kalena.data.edit.CustomSongCovers.ids
    var backToAlbumCover by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    LaunchedEffect(song.id) {
        if (shown != null) { originalInfo = shown; info = shown; return@LaunchedEffect }
        if (!editor.permissions().info) {
            loadError = "Tu usuario de Jellyfin no puede editar canciones. Hace falta ser administrador."
            return@LaunchedEffect
        }
        when (val r = editor.info(song.id)) {
            is Outcome.Success -> { originalInfo = r.value; info = r.value }
            is Outcome.Failure -> loadError = r.error.message
        }
        savedOriginalInfo = runCatching { editor.originalInfo(song.id) }.getOrNull()
    }

    val infoChanged = info != null && info != originalInfo
    val coverChanged = pickedCover != null || backToAlbumCover
    val changed = infoChanged || coverChanged
    val close = { if (changed && !saving) leaving = true else onDismiss() }

    // Edge to edge, with the bars' room kept by the content: as a plain dialog, some phones put
    // the window below the status bar at full height and its bottom was cut off.
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        WholeScreenWindow()
        BackHandler(onBack = close)
        // Everything inside the part of the window that is on the screen (see [onScreen]).
        Box(Modifier.fillMaxWidth().onScreen()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .background(editorBackground())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .testTag("song_editor"),
            ) {
                // Header: back, title and «Guardar».
                EditorHeader("Editar canción", song.title, onBack = close, saveEnabled = changed && !saving, saving = saving, onSave = { confirming = true }, saveTag = "song_editor_save")
                when {
                    loadError != null -> Message(loadError!!)
                    info == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.rubengb.kalena.ui.components.Spinner(color = Sonora.colors.accent) }
                    else -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                            InfoTab(
                                info!!,
                                cover = {
                                    CoverPicker(
                                        current = song.artwork,
                                        picked = pickedCover,
                                        onPick = { pickedCover = it; backToAlbumCover = false },
                                    ) {
                                        Text(
                                            when {
                                                pickedCover != null -> "Solo para esta canción"
                                                ownCover && !backToAlbumCover -> "Propia de esta canción"
                                                else -> "La del álbum"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Sonora.colors.textSecondary,
                                            modifier = Modifier.padding(start = 12.dp),
                                        )
                                        if ((ownCover && !backToAlbumCover) || pickedCover != null) {
                                            TextButton(onClick = { pickedCover = null; backToAlbumCover = ownCover }) {
                                                Text("Usar la del álbum", color = Sonora.colors.accent)
                                            }
                                        }
                                    }
                                },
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
                        }
                    }
                }
            }
            MaterialSaveButton(visible = changed || saving, enabled = changed && !saving, saving = saving, onClick = { confirming = true }, tag = "song_editor_save")

            if (confirming) {
                ConfirmChanges(
                    infoChanges = describeChanges(originalInfo!!, info!!) + listOfNotNull(
                        "Portada: una nueva, solo para esta canción".takeIf { pickedCover != null },
                        "Portada: la del álbum".takeIf { backToAlbumCover },
                    ),
                    onDismiss = { confirming = false },
                    onConfirm = {
                        confirming = false
                        saving = true
                        scope.launch {
                            val picked = pickedCover
                            val r = when {
                                infoChanged -> editor.saveInfo(song.id, originalInfo!!, info!!)
                                else -> Outcome.Success(Unit)
                            }.let { first ->
                                if (first !is Outcome.Success) first
                                else if (picked != null) {
                                    val image = runCatching {
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            com.rubengb.kalena.data.edit.CoverImages.read(context, picked, 1200)
                                        }
                                    }.getOrNull()
                                    if (image == null) Outcome.Failure(com.rubengb.kalena.core.AppError.Unknown)
                                    else editor.setCover(song.id, image, song = true)
                                } else if (backToAlbumCover) editor.useAlbumCover(song.id)
                                else first
                            }
                            when (r) {
                                is Outcome.Success -> {
                                    originalInfo = info
                                    if (coverChanged) container.saveCustomCovers()
                                    container.library.invalidate()
                                    messenger.show("Cambios guardados en Jellyfin")
                                    onDismiss()
                                }
                                is Outcome.Failure -> messenger.show(r.error.message)
                            }
                            saving = false
                        }
                    },
                )
            }
            if (leaving) {
                LeaveWithoutSaving("Los cambios que has hecho no se guardarán.", onLeave = { leaving = false; onDismiss() }, onStay = { leaving = false })
            }
        }
    }
}

@Composable
internal fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textSecondary)
    }
}

// ---------------------------------------------------------------------------------- Details

@Composable
private fun InfoTab(info: SongInfo, cover: @Composable () -> Unit, onChange: (SongInfo) -> Unit, canRestore: Boolean, onRestore: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = if (Sonora.visual.material) 16.dp else 20.dp, vertical = 12.dp).padding(bottom = if (Sonora.visual.material) 96.dp else 0.dp)) {
        cover()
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
internal fun Field(label: String, value: String, tag: String, hint: String? = null, onChange: (String) -> Unit) {
    if (Sonora.visual.material) {
        MaterialBlockField(label, value, Modifier.fillMaxWidth().testTag(tag), hint = hint, onChange = onChange)
        return
    }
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
internal fun NumberField(label: String, value: Int?, modifier: Modifier, onChange: (Int?) -> Unit) {
    if (Sonora.visual.material) {
        MaterialBlockField(label, value?.toString().orEmpty(), modifier, number = true) { t -> onChange(t.filter(Char::isDigit).take(4).toIntOrNull()) }
        return
    }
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
internal fun fieldColors() =
    // Material: its own outlined fields (the scheme's outline and primary).
    if (Sonora.visual.material) androidx.compose.material3.OutlinedTextFieldDefaults.colors()
    else androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedBorderColor = Sonora.colors.accent,
        unfocusedBorderColor = Sonora.colors.divider,
        focusedLabelColor = Sonora.colors.accent,
        cursorColor = Sonora.colors.accent,
    )

@Composable
internal fun Note(text: String) {
    if (Sonora.visual.material) {
        val scheme = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(24.dp)).background(scheme.secondaryContainer).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).clip(androidx.compose.foundation.shape.CircleShape).background(scheme.secondary), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = scheme.onSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSecondaryContainer)
        }
        return
    }
    Text(text, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
}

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
internal fun ConfirmChanges(infoChanges: List<String>, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val material = Sonora.visual.material
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("upload") } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Guardar en Jellyfin?") },
        text = if (material) {
            { MaterialChangesBody(infoChanges) }
        } else { {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                infoChanges.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                Spacer(Modifier.padding(4.dp))
                Text(
                    "Se cambia en tu servidor y lo verás en todas las apps. Siempre podrás recuperar lo original desde aquí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        } },
        confirmButton = {
            if (material) com.rubengb.kalena.ui.material.MaterialDialogButton("Guardar", onConfirm, Modifier.testTag("song_editor_confirm"))
            else TextButton(onClick = onConfirm, modifier = Modifier.testTag("song_editor_confirm")) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Revisar") } },
    )
}

/**
 * Material 3 Expressive (Rubén, 17-dic): each change in a block of its own, arriving one after
 * another, and what it means in a card.
 */
@Composable
internal fun MaterialChangesBody(infoChanges: List<String>) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        infoChanges.forEachIndexed { k, change ->
            Row(
                Modifier.riseIn(k).fillMaxWidth().clip(com.rubengb.kalena.ui.material.groupedShape(k == 0, k == infoChanges.lastIndex, 0f))
                    .background(scheme.surfaceContainerHighest).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.rubengb.kalena.ui.material.MSym("edit", tint = scheme.primary, size = 18.dp)
                Spacer(Modifier.width(10.dp))
                Text(change, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            }
        }
        com.rubengb.kalena.ui.material.MaterialDialogNote(
            "Se cambia en tu servidor y lo verás en todas las apps. Siempre podrás recuperar lo original desde aquí.",
            Modifier.padding(top = 12.dp),
        )
    }
}

/**
 * «¿Salir sin guardar?» of the editors. Material 3 Expressive (Rubén, 17-dic): a red picture and a
 * red «Salir», «Seguir editando» beside it.
 */
@Composable
internal fun LeaveWithoutSaving(text: String, onLeave: () -> Unit, onStay: () -> Unit) {
    val material = Sonora.visual.material
    AlertDialog(
        onDismissRequest = onStay,
        icon = if (material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("close", danger = true) } } else null,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Salir sin guardar?") },
        text = { Text(text) },
        confirmButton = {
            if (material) com.rubengb.kalena.ui.material.MaterialDialogButton("Salir", onLeave, danger = true)
            else TextButton(onClick = onLeave) { Text("Salir", color = Sonora.colors.danger) }
        },
        dismissButton = { TextButton(onClick = onStay) { Text("Seguir editando") } },
    )
}

/**
 * The editor's window over the whole screen, bars included; its content keeps their room with the
 * insets paddings. Some phones (a Galaxy S26) still fitted the dialog window between the system
 * bars: it started below the status bar with the full screen's height, so its bottom was cut off.
 */
@Composable
internal fun WholeScreenWindow() {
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
internal fun Modifier.onScreen(): Modifier {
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

/**
 * A field of Material's editors (17-dic): a rounded block with its name small on top, as Android 16's
 * Settings; the block lights up while it is being written.
 */
@Composable
internal fun MaterialBlockField(label: String, value: String, modifier: Modifier, hint: String? = null, number: Boolean = false, onChange: (String) -> Unit) {
    androidx.compose.material3.TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingText = hint?.let { h -> @Composable { Text(h) } },
        singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        shape = RoundedCornerShape(16.dp),
        colors = androidx.compose.material3.TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier.padding(vertical = 3.dp),
    )
}
