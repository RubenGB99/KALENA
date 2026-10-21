package com.rubengb.kalena.ui.edit

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.edit.AlbumInfo
import com.rubengb.kalena.data.repository.PlaylistRepository
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.Button
import com.rubengb.kalena.ui.components.TextButton
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.settings.SettingsBackButton
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * «Editar álbum» from the album's menu (Rubén, 20-oct): its name, artist, year and cover, saved in
 * Jellyfin (administrators only) and carried to each of its [songs] («Álbum», «Artista del álbum»
 * and «Año» where they changed). As the song editor: nothing is sent until «Guardar» and a summary
 * of the changes, and the original can always be restored.
 */
@Composable
fun AlbumEditDialog(album: Album, songs: List<Song>, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val editor = container.songEditor
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val songIds = remember(songs) { songs.map { it.id }.distinct() }

    var original by remember { mutableStateOf<AlbumInfo?>(null) }
    var info by remember { mutableStateOf<AlbumInfo?>(null) }
    var canRestore by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var pickedCover by remember { mutableStateOf<android.net.Uri?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }

    LaunchedEffect(album.id) {
        if (!editor.permissions().info) {
            loadError = "Tu usuario de Jellyfin no puede editar álbumes. Hace falta ser administrador."
            return@LaunchedEffect
        }
        when (val r = editor.albumInfo(album.id)) {
            is Outcome.Success -> { original = r.value; info = r.value }
            is Outcome.Failure -> loadError = r.error.message
        }
        canRestore = runCatching { editor.originalAlbum(album.id) != null }.getOrDefault(false)
    }

    val infoChanged = info != null && info != original
    val changed = infoChanged || pickedCover != null
    val close = { if (changed && !saving) leaving = true else onDismiss() }

    fun done(message: String) {
        scope.launch {
            container.library.invalidate()
            messenger.show(message)
            onDismiss()
        }
    }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        WholeScreenWindow()
        BackHandler(onBack = close)
        Box(Modifier.fillMaxWidth().onScreen()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .background(Sonora.colors.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SettingsBackButton(onBack = close)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Editar álbum", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Sonora.colors.textPrimary)
                        Text(album.title, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = { confirming = true },
                        enabled = changed && !saving,
                        colors = ButtonDefaults.buttonColors(containerColor = Sonora.colors.accent),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        if (saving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Sonora.colors.background)
                        else Text("Guardar")
                    }
                }
                val current = info
                when {
                    loadError != null -> Message(loadError!!)
                    current == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Sonora.colors.accent) }
                    else -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Column(
                            Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                        ) {
                            CoverPicker(current = album.artwork, picked = pickedCover, onPick = { pickedCover = it }) {
                                Text(
                                    "La de todas sus canciones",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Sonora.colors.textSecondary,
                                    modifier = Modifier.padding(start = 12.dp),
                                )
                            }
                            Field("Título", current.title, "album_edit_title") { info = current.copy(title = it) }
                            Field("Artista del álbum", current.albumArtist, "album_edit_artist") { info = current.copy(albumArtist = it) }
                            NumberField("Año", current.year, Modifier.fillMaxWidth()) { info = current.copy(year = it) }
                            Note(
                                "Se guarda en tu Jellyfin y cambia también en sus ${songIds.size} canciones, así que lo verás igual en todas las apps. " +
                                    "El álbum y sus canciones quedan bloqueados para que los escaneos no deshagan tus cambios. Los archivos no se modifican.",
                            )
                            if (canRestore) {
                                TextButton(onClick = {
                                    scope.launch {
                                        saving = true
                                        when (val r = editor.restoreAlbum(album.id, songIds)) {
                                            is Outcome.Success -> done("Se han recuperado los datos originales")
                                            is Outcome.Failure -> messenger.show(r.error.message)
                                        }
                                        saving = false
                                    }
                                }) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, tint = Sonora.colors.accent)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Recuperar los datos originales", color = Sonora.colors.accent)
                                }
                            }
                        }
                    }
                }
            }

            if (confirming) {
                val before = original!!
                val after = info!!
                ConfirmChanges(
                    infoChanges = buildList {
                        fun item(label: String, a: String, b: String) { if (a.trim() != b.trim()) add("$label: «${a.ifBlank { "—" }}» → «${b.ifBlank { "—" }}»") }
                        item("Título", before.title, after.title)
                        item("Artista del álbum", before.albumArtist, after.albumArtist)
                        item("Año", before.year?.toString().orEmpty(), after.year?.toString().orEmpty())
                        if (pickedCover != null) add("Portada: una nueva")
                        if (infoChanged) add("También en sus ${songIds.size} canciones")
                    },
                    onDismiss = { confirming = false },
                    onConfirm = {
                        confirming = false
                        saving = true
                        scope.launch {
                            val picked = pickedCover
                            var r: Outcome<Unit> = if (infoChanged) editor.saveAlbum(album.id, before, after, songIds) else Outcome.Success(Unit)
                            if (r is Outcome.Success && picked != null) {
                                val image = runCatching { withContext(Dispatchers.IO) { com.rubengb.kalena.data.edit.CoverImages.read(context, picked, 1200) } }.getOrNull()
                                r = if (image == null) Outcome.Failure(AppError.Unknown) else editor.setCover(album.id, image, song = false)
                            }
                            when (r) {
                                is Outcome.Success -> done("Cambios guardados en Jellyfin")
                                is Outcome.Failure -> messenger.show(r.error.message)
                            }
                            saving = false
                        }
                    },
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
