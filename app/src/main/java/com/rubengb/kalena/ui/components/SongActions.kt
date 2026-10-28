package com.rubengb.kalena.ui.components

import androidx.compose.foundation.clickable
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.Sonora
import androidx.compose.material.icons.rounded.Check
import kotlinx.coroutines.launch

fun downloadStartedMessage(wifiOnly: Boolean): String =
    if (wifiOnly) "Descarga añadida (se hará con Wi-Fi)" else "Descarga añadida"

/** Extra action shown in the song sheet by a specific screen (e.g. "remove from playlist"). */
data class ExtraSongAction(val label: String, val icon: ImageVector, val action: () -> Unit)

/**
 * Bottom sheet with every action available for a song, reachable from any list, the player,
 * the queue and search results.
 */
@Composable
fun SongActionsSheet(
    song: Song,
    onDismiss: () -> Unit,
    extraActions: List<ExtraSongAction> = emptyList(),
    /** Galaxy's player (22-oct, G8): its audio quality, a small line under the artist and album. */
    quality: String? = null,
) {
    // No «Mezcla instantánea (Jellyfin)» nor «Añadir a favoritos» anywhere (Rubén, 20-oct; first
    // only the player's, his note of 19-oct, point 7).
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var showLyricsEditor by remember { mutableStateOf(false) }
    var showLyricsVersions by remember { mutableStateOf(false) }
    var showArtists by remember { mutableStateOf(false) }
    var showGenre by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val largeScreen = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
    // «Editar canción» for Jellyfin administrators; not in the car. The cover is changed from there
    // («Cambiar carátula» left the menu: Jorge's list of 24-oct, point 2).
    val notInCar = settings.effectiveScreenMode(largeScreen) != com.rubengb.kalena.data.settings.ScreenMode.CAR
    val canEdit = profile?.isAdministrator == true && notInCar
    // «Editar letra» for users who may manage lyrics in Jellyfin.
    val canEditLyrics = profile?.canManageLyrics == true && notInCar

    if (showPlaylistPicker) {
        AddToPlaylistSheet(songIds = listOf(song.id), onDismiss = { showPlaylistPicker = false; onDismiss() })
        return
    }
    if (showGenre && song.albumId != null) {
        com.rubengb.kalena.ui.search.AlbumGenreSheet(song.albumId, song.album.orEmpty(), onDismiss = { showGenre = false; onDismiss() })
        return
    }
    if (showArtists) {
        ArtistPickerSheet(song.artists, onPick = { id -> showArtists = false; onDismiss(); navigator.openArtist(id) }, onDismiss = { showArtists = false; onDismiss() })
        return
    }
    if (showEditor) {
        com.rubengb.kalena.ui.edit.SongEditDialog(song, onDismiss = { showEditor = false; onDismiss() })
        return
    }
    if (showLyricsEditor) {
        com.rubengb.kalena.ui.edit.LyricsEditDialog(song, onDismiss = { showLyricsEditor = false; onDismiss() })
        return
    }
    if (showLyricsVersions) {
        com.rubengb.kalena.ui.player.LyricsVersionsSheet(song, onDismiss = { showLyricsVersions = false; onDismiss() })
        return
    }

    // Inmersivo: the «⋯» panel growing out of the button tapped or the card pressed, as the
    // album's (Rubén's video of 27-oct: «esos menús por toda la aplicación, a los nuevos»).
    val host = LocalMenuHost.current
    if (host != null && tintedMenus()) {
        SongMenuPanel(
            host = host,
            song = song,
            onDismiss = onDismiss,
            extraActions = extraActions,
            canEdit = canEdit,
            canEditLyrics = canEditLyrics,
            lyricsVersions = settings.onlineLyrics && settings.showLyrics && notInCar,
            onPlaylist = { showPlaylistPicker = true },
            onArtists = { showArtists = true },
            onEdit = { showEditor = true },
            onLyricsEditor = { showLyricsEditor = true },
            onLyricsVersions = { showLyricsVersions = true },
            onGenre = { showGenre = true },
        )
        return
    }

    KalenaSheet(onDismiss, SheetHeader.Picture(song.artwork, song.title, listOfNotNull(song.artistLine, song.album).joinToString(" — "))) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            // Galaxy: its own header, as before (Inmersivo's is the sheet's).
            if (!LocalSheetTinted.current) Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(56.dp), size = ArtSize.SMALL, shape = KalenaShapes.art)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Sonora.colors.textPrimary)
                    Text(
                        listOfNotNull(song.artistLine, song.album).joinToString(" — "),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = Sonora.colors.textSecondary,
                    )
                    if (quality != null) Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = Sonora.colors.textTertiary, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(quality, style = MaterialTheme.typography.labelSmall, color = Sonora.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (!LocalSheetTinted.current) HorizontalDivider(color = Sonora.colors.divider, modifier = Modifier.padding(vertical = 6.dp))
            SheetAction(Icons.AutoMirrored.Rounded.PlaylistPlay, "Reproducir a continuación") {
                container.player.playNext(listOf(song))
                onDismiss()
            }
            SheetAction(Icons.AutoMirrored.Rounded.QueueMusic, "Añadir a la cola") {
                container.player.addToQueue(listOf(song))
                onDismiss()
            }
            SheetAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Añadir a una playlist") { showPlaylistPicker = true }
            val offlineSongs by container.offline.songs.collectAsStateWithLifecycle()
            val offlineState = offlineSongs[song.id]
            if (offlineState != null) {
                SheetAction(
                    Icons.Rounded.DeleteOutline,
                    if (offlineState.completed) "Eliminar descarga" else "Cancelar descarga",
                ) {
                    scope.launch {
                        container.offline.removeSong(song.id)
                        messenger.show("Descarga eliminada")
                    }
                    onDismiss()
                }
            } else {
                SheetAction(Icons.Rounded.Download, "Descargar para escuchar sin conexión") {
                    scope.launch {
                        container.offline.downloadSongs(listOf(song))
                        messenger.show(downloadStartedMessage(container.settings.current.downloadWifiOnly))
                    }
                    onDismiss()
                }
            }
            song.albumId?.let { albumId ->
                SheetAction(Icons.Rounded.Album, "Ir al álbum") {
                    onDismiss()
                    navigator.openAlbum(albumId)
                }
            }
            val withPages = song.artists.withPages()
            when {
                withPages.size > 1 -> SheetAction(Icons.Rounded.Person, "Ir a los artistas") { showArtists = true }
                withPages.size == 1 -> SheetAction(Icons.Rounded.Person, "Ir al artista") {
                    onDismiss()
                    navigator.openArtist(withPages.first().id!!)
                }
            }
            if (canEdit) {
                SheetAction(Icons.Rounded.Edit, "Editar canción") { showEditor = true }
            }
            // Another version of the lyrics, for everyone (Rubén, 13-oct); not in the car.
            if (settings.onlineLyrics && settings.showLyrics && notInCar) {
                SheetAction(Icons.Rounded.SwapHoriz, "Versión de la letra") { showLyricsVersions = true }
            }
            if (canEditLyrics) {
                SheetAction(Icons.Rounded.FormatQuote, "Editar letra") { showLyricsEditor = true }
            }
            SheetAction(Icons.Rounded.Info, "Ver canción e información técnica") {
                onDismiss()
                navigator.openSong(song.id)
            }
            extraActions.forEach { extra ->
                SheetAction(extra.icon, extra.label) {
                    extra.action()
                    onDismiss()
                }
            }
        }
    }
}

/**
 * A song's actions in Inmersivo's panel: the three for the queue and playlists across the top (as
 * Apple's quick actions), then downloading, going to its album or artists, and the rest, in groups.
 */
@Composable
private fun SongMenuPanel(
    host: MenuHost,
    song: Song,
    onDismiss: () -> Unit,
    extraActions: List<ExtraSongAction>,
    canEdit: Boolean,
    canEditLyrics: Boolean,
    lyricsVersions: Boolean,
    onPlaylist: () -> Unit,
    onArtists: () -> Unit,
    onEdit: () -> Unit,
    onLyricsEditor: () -> Unit,
    onLyricsVersions: () -> Unit,
    onGenre: () -> Unit,
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val offlineSongs by container.offline.songs.collectAsStateWithLifecycle()
    val offlineState = offlineSongs[song.id]
    val spots = com.rubengb.kalena.ui.navigation.LocalArtSpots.current
    val quick = listOf(
        MenuQuick("Siguiente", Icons.AutoMirrored.Rounded.PlaylistPlay, rowLabel = "Reproducir a continuación") {
            container.player.playNext(listOf(song))
            onDismiss()
        },
        MenuQuick("Al final", Icons.AutoMirrored.Rounded.QueueMusic, rowLabel = "Añadir a la cola") {
            container.player.addToQueue(listOf(song))
            onDismiss()
        },
        MenuQuick("Playlist", Icons.AutoMirrored.Rounded.PlaylistAdd, rowLabel = "Añadir a una playlist", onClick = onPlaylist),
    )
    AnchoredMenu(host, onDismiss, quick, cover = { p -> spots?.coverAt(p) }) {
        if (offlineState != null) {
            PanelAction(Icons.Rounded.DeleteOutline, if (offlineState.completed) "Eliminar descarga" else "Cancelar descarga") {
                scope.launch {
                    container.offline.removeSong(song.id)
                    messenger.show("Descarga eliminada")
                }
                onDismiss()
            }
        } else {
            PanelAction(Icons.Rounded.Download, "Descargar") {
                scope.launch {
                    container.offline.downloadSongs(listOf(song))
                    messenger.show(downloadStartedMessage(container.settings.current.downloadWifiOnly))
                }
                onDismiss()
            }
        }
        val withPages = song.artists.withPages()
        if (song.albumId != null || withPages.isNotEmpty()) KalenaMenuDivider()
        song.albumId?.let { albumId ->
            PanelAction(Icons.Rounded.Album, "Ir al álbum") {
                onDismiss()
                navigator.openAlbum(albumId)
            }
        }
        when {
            withPages.size > 1 -> PanelAction(Icons.Rounded.Person, "Ir a los artistas", onArtists)
            withPages.size == 1 -> PanelAction(Icons.Rounded.Person, "Ir al artista") {
                onDismiss()
                navigator.openArtist(withPages.first().id!!)
            }
        }
        KalenaMenuDivider()
        // Its album's genre in Buscar (Rubén, 28-oct).
        if (song.albumId != null) PanelAction(Icons.Rounded.Sell, "Género del álbum", onGenre)
        if (canEdit) PanelAction(Icons.Rounded.Edit, "Editar canción", onEdit)
        if (lyricsVersions) PanelAction(Icons.Rounded.SwapHoriz, "Versión de la letra", onLyricsVersions)
        if (canEditLyrics) PanelAction(Icons.Rounded.FormatQuote, "Editar letra", onLyricsEditor)
        PanelAction(Icons.Rounded.Info, "Información") {
            onDismiss()
            navigator.openSong(song.id)
        }
        if (extraActions.isNotEmpty()) KalenaMenuDivider()
        extraActions.forEach { extra ->
            PanelAction(extra.icon, extra.label) {
                extra.action()
                onDismiss()
            }
        }
    }
}

@Composable
private fun PanelAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    PopupMenuRow(
        text = { Text(label, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        onClick = onClick,
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = null,
        enabled = true,
    )
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Sonora.colors.textSecondary)
        Spacer(Modifier.width(20.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary)
    }
}

/** Picks a Jellyfin playlist (or creates one) and adds the songs to it. */
@Composable
fun AddToPlaylistSheet(songIds: List<String>, onDismiss: () -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    /** The playlists that already have all of [songIds] (marked ✓). */
    var holding by remember { mutableStateOf<Set<String>>(emptySet()) }
    var offerRemove by remember { mutableStateOf<Playlist?>(null) }

    LaunchedEffect(Unit) {
        when (val r = outcome { container.library.playlists() }) {
            is Outcome.Success -> {
                playlists = r.value
                // Which ones have the songs already, a few at a time.
                val gate = kotlinx.coroutines.sync.Semaphore(6)
                kotlinx.coroutines.coroutineScope {
                    r.value.forEach { playlist ->
                        launch {
                            gate.acquire()
                            try {
                                val there = runCatching { container.playlists.contents(playlist.id).keys }.getOrNull() ?: return@launch
                                if (songIds.isNotEmpty() && songIds.all { it in there }) holding = holding + playlist.id
                            } finally { gate.release() }
                        }
                    }
                }
            }
            is Outcome.Failure -> error = r.error.message
        }
    }

    offerRemove?.let { playlist ->
        ConfirmDialog(
            title = "Ya está en «${playlist.name}»",
            message = if (songIds.size == 1) "¿Quieres quitarla de esta playlist?" else "¿Quieres quitarlas de esta playlist?",
            confirmLabel = "Quitar",
            onConfirm = {
                scope.launch {
                    val failed = songIds.mapNotNull { (container.playlists.removeSong(playlist.id, it) as? Outcome.Failure)?.error?.message }.firstOrNull()
                    messenger.show(failed ?: "Quitada de «${playlist.name}»")
                    offerRemove = null
                    onDismiss()
                }
            },
            onDismiss = { offerRemove = null },
        )
    }

    if (creating) {
        CreatePlaylistDialog(
            onDismiss = { creating = false },
            onCreate = { name ->
                scope.launch {
                    when (val r = container.playlists.create(name, songIds)) {
                        is Outcome.Success -> messenger.show("Playlist «$name» creada")
                        is Outcome.Failure -> messenger.show(r.error.message)
                    }
                    creating = false
                    onDismiss()
                }
            },
        )
    }

    KalenaSheet(onDismiss, SheetHeader.Plain(Icons.AutoMirrored.Rounded.PlaylistAdd, "Añadir a una playlist")) {
        Column(Modifier.navigationBarsPadding()) {
            if (!LocalSheetTinted.current) Text(
                "Añadir a una playlist",
                style = MaterialTheme.typography.titleLarge,
                color = Sonora.colors.textPrimary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            SheetAction(Icons.Rounded.Add, "Nueva playlist…") { creating = true }
            HorizontalDivider(color = Sonora.colors.divider)
            when {
                error != null -> Text(error!!, color = Sonora.colors.danger, modifier = Modifier.padding(24.dp))
                playlists == null -> Row(Modifier.fillMaxWidth().padding(24.dp)) { CircularProgressIndicator(Modifier.size(24.dp)) }
                playlists!!.isEmpty() -> Text(
                    "Aún no tienes playlists en Jellyfin.",
                    color = Sonora.colors.textSecondary,
                    modifier = Modifier.padding(24.dp),
                )
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(playlists!!, key = { it.id }) { playlist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    if (playlist.id in holding) {
                                        offerRemove = playlist
                                        return@clickable
                                    }
                                    scope.launch {
                                        when (val r = container.playlists.addSongs(playlist.id, songIds)) {
                                            is Outcome.Success -> messenger.show(addedMessage(r.value, playlist.name))
                                            is Outcome.Failure -> messenger.show(r.error.message)
                                        }
                                        onDismiss()
                                    }
                                }
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(
                                playlist.artwork,
                                localPath = playlist.localCoverPath,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                size = ArtSize.SMALL,
                                shape = KalenaShapes.art,
                                placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                                mark = CoverMark(playlist.name),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(playlist.name, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1)
                                playlist.songCount?.let {
                                    Text(com.rubengb.kalena.core.pluralEs(it, "canción", "canciones"), style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary)
                                }
                            }
                            if (playlist.id in holding) {
                                Icon(Icons.Rounded.Check, contentDescription = "Ya está", tint = Sonora.colors.accent)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.padding(8.dp))
        }
    }
}

@Composable
fun CreatePlaylistDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit, initial: String = "", title: String = "Nueva playlist") {
    var name by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                label = { Text("Nombre") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onCreate(name) }, enabled = name.isNotBlank()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** Confirmation dialog for destructive actions. */
@Composable
fun ConfirmDialog(title: String, message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
        title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text(title) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirmLabel, color = Sonora.colors.danger) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

/** «Añadido a…», «Ya está en…» or «Se añadieron 8, 2 ya estaban» (Jorge's note of 16-oct, point 10). */
internal fun addedMessage(r: com.rubengb.kalena.data.repository.PlaylistRepository.Added, name: String): String = when {
    r.added == 0 -> "Ya está en «$name»"
    r.already == 0 -> if (r.added == 1) "Añadida a «$name»" else "Se añadieron ${r.added} a «$name»"
    else -> "Se añadieron ${r.added}, ${r.already} ya estaban"
}
