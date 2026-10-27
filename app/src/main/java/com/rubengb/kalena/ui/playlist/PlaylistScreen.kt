package com.rubengb.kalena.ui.playlist

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import com.rubengb.kalena.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.formatLongDuration
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.repository.PlaylistDetail
import com.rubengb.kalena.data.repository.PlaylistRepository
import com.rubengb.kalena.data.sync.LibraryEvent
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.components.CreatePlaylistDialog
import com.rubengb.kalena.ui.components.DetailHero
import com.rubengb.kalena.ui.components.DetailState
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.ExtraSongAction
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.DetailSkeleton
import com.rubengb.kalena.ui.components.PlayButton
import com.rubengb.kalena.ui.components.ShuffleButton
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.components.draggedRow
import com.rubengb.kalena.ui.components.loadInto
import com.rubengb.kalena.ui.components.PullToRefresh
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.ui.theme.rememberArtworkColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.rubengb.kalena.data.settings.PlaylistSort

class PlaylistViewModel(
    private val library: LibraryRepository,
    private val playlists: PlaylistRepository,
    sync: SyncManager,
    private val playlistId: String,
) : ViewModel() {
    // A page opened before shows at once, while Jellyfin is asked again (27-oct).
    private val _state = MutableStateFlow(library.keptPlaylist(playlistId).let { DetailState(it, loading = it == null) })
    val state: StateFlow<DetailState<PlaylistDetail>> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch {
            sync.events.collect { e ->
                if (e == LibraryEvent.FullRefresh || (e is LibraryEvent.Changed && (playlistId in e.updated || playlistId in e.removed))) load()
            }
        }
        viewModelScope.launch { playlists.changes.collect { if (it == playlistId) load() } }
    }

    fun load() {
        job = viewModelScope.loadInto(_state, job) { library.playlist(playlistId) }
    }

    fun remove(song: Song, onMessage: (String) -> Unit) {
        val entry = song.playlistItemId ?: return onMessage("No se puede quitar esta canción")
        // Optimistic update
        _state.update { s -> s.copy(data = s.data?.let { d -> d.copy(songs = d.songs.filter { it.playlistItemId != entry }) }) }
        viewModelScope.launch {
            when (val r = playlists.removeEntries(playlistId, listOf(entry))) {
                is Outcome.Success -> onMessage("Quitada de la playlist")
                is Outcome.Failure -> {
                    onMessage(r.error.message)
                    load()
                }
            }
        }
    }

    /** The order saved in Jellyfin before a drag started (to go back to it if saving fails). */
    private var beforeDrag: List<Song>? = null

    /** While a row is dragged: [from] (a row key, [rowKey]) takes [to]'s place, on screen only. */
    fun arrange(from: Any, to: Any) {
        val songs = _state.value.data?.songs ?: return
        val a = songs.indexOfFirst { rowKey(it) == from }
        val b = songs.indexOfFirst { rowKey(it) == to }
        if (a < 0 || b < 0 || a == b) return
        if (beforeDrag == null) beforeDrag = songs
        _state.update { s -> s.copy(data = s.data?.copy(songs = songs.toMutableList().apply { add(b, removeAt(a)) })) }
    }

    /** The row is let go: the new order is saved in Jellyfin; if that fails, the songs go back. */
    fun saveOrder(onMessage: (String) -> Unit) {
        val before = beforeDrag ?: return
        beforeDrag = null
        val songs = _state.value.data?.songs ?: return
        if (songs == before) return
        save(songs, before, onMessage)
    }

    /** Moves the song at [from] to [to] (the screen reader's «Subir» and «Bajar»). */
    fun move(from: Int, to: Int, onMessage: (String) -> Unit) {
        val songs = _state.value.data?.songs ?: return
        if (from !in songs.indices || to !in songs.indices) return
        val reordered = songs.toMutableList().apply { add(to, removeAt(from)) }
        _state.update { s -> s.copy(data = s.data?.copy(songs = reordered)) }
        save(reordered, songs, onMessage)
    }

    private fun save(reordered: List<Song>, before: List<Song>, onMessage: (String) -> Unit) {
        val wanted = reordered.map { song ->
            song.playlistItemId ?: run {
                _state.update { s -> s.copy(data = s.data?.copy(songs = before)) }
                return onMessage("No se puede mover esta canción")
            }
        }
        viewModelScope.launch {
            val r = playlists.reorder(playlistId, wanted)
            if (r is Outcome.Failure) {
                onMessage(r.error.message)
                _state.update { s -> s.copy(data = s.data?.copy(songs = before)) }
                load()
            }
        }
    }

    fun rename(name: String, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = playlists.rename(playlistId, name)) {
                is Outcome.Success -> onMessage("Playlist renombrada")
                is Outcome.Failure -> onMessage(r.error.message)
            }
        }
    }

    fun delete(onDone: () -> Unit, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = playlists.delete(playlistId)) {
                is Outcome.Success -> {
                    onMessage("Playlist eliminada")
                    onDone()
                }
                is Outcome.Failure -> onMessage(r.error.message)
            }
        }
    }

    fun setCover(uri: Uri, asAdmin: Boolean, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = playlists.setCover(playlistId, uri, uploadToServer = asAdmin)) {
                is Outcome.Success -> onMessage(
                    if (r.value) "Portada actualizada en Jellyfin"
                    else "Portada guardada solo en este dispositivo (subirla a Jellyfin requiere ser administrador)"
                )
                is Outcome.Failure -> onMessage(r.error.message)
            }
        }
    }
}

@Composable
fun PlaylistScreen(playlistId: String, contentPadding: PaddingValues, showBack: Boolean = true) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: PlaylistViewModel = viewModel(key = "playlist_$playlistId") {
        PlaylistViewModel(container.library, container.playlists, container.sync, playlistId)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    // The order chosen for this playlist stays until another one is chosen.
    val sort by remember(playlistId) { container.playlistSort.sort(playlistId) }.collectAsStateWithLifecycle(null)
    var sortMenu by remember { mutableStateOf(false) }
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var editing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setCover(uri, profile?.isAdministrator == true, messenger::show)
    }

    val detail = state.data
    sheetSong?.let { song ->
        SongActionsSheet(
            song,
            onDismiss = { sheetSong = null },
            extraActions = listOf(ExtraSongAction("Quitar de esta playlist", Icons.Rounded.RemoveCircleOutline) { vm.remove(song, messenger::show) }),
        )
    }
    if (renaming && detail != null) {
        CreatePlaylistDialog(
            onDismiss = { renaming = false },
            onCreate = { vm.rename(it, messenger::show); renaming = false },
            initial = detail.playlist.name,
            title = "Renombrar playlist",
        )
    }
    if (confirmDelete && detail != null) {
        ConfirmDialog(
            title = "Eliminar playlist",
            message = "Se eliminará «${detail.playlist.name}» de Jellyfin para todos tus dispositivos.",
            confirmLabel = "Eliminar",
            onConfirm = {
                val id = detail.playlist.id
                // Deleted from Jellyfin: it leaves Biblioteca's pins too.
                vm.delete(onDone = {
                    container.appScope.launch { container.pins.remove(com.rubengb.kalena.data.settings.Pin.Kind.PLAYLIST, id) }
                    navigator.back()
                }, onMessage = messenger::show)
            },
            onDismiss = { confirmDelete = false },
        )
    }

    when {
        detail == null && state.loading -> DetailSkeleton()
        detail == null -> state.error?.let { ErrorState(it, onRetry = vm::load) }
        else -> {
            val playlist = detail.playlist
            val playlistPin = com.rubengb.kalena.data.settings.Pin(
                com.rubengb.kalena.data.settings.Pin.Kind.PLAYLIST, playlist.id, playlist.name, "Playlist", playlist.artwork, playlist.localCoverPath,
            )
            com.rubengb.kalena.ui.components.KeepPinFresh(playlistPin)
            val playlistCollection = com.rubengb.kalena.offline.OfflineCollection(
                id = playlist.id,
                type = com.rubengb.kalena.offline.OfflineCollection.Type.PLAYLIST,
                title = playlist.name,
                subtitle = "Playlist",
                artwork = playlist.artwork,
                localCover = playlist.localCoverPath,
            )
            val colors = rememberArtworkColors(playlist.artwork)
            val context = PlaybackContext(ContextType.PLAYLIST, playlist.id, playlist.name)
            // What is shown (and played from the list) follows the chosen order; editing always
            // works on the playlist's own order, which is the one saved in Jellyfin.
            val currentSort = sort ?: PlaylistSort.CUSTOM
            val songs = remember(detail.songs, currentSort, editing) { if (editing) detail.songs else currentSort.apply(detail.songs) }
            // «Galaxia» (Jorge's note of 14-oct): only the background changes, the cover stays as it is.
            val galaxy = container.settings.settings.collectAsStateWithLifecycle().value.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY
            // Inmersivo's phone, as Apple Music since iOS 26.4 (Rubén, 27-oct): the page in the cover's
            // colour, the cover centred.
            val appleSettings = container.settings.settings.collectAsStateWithLifecycle().value
            val centeredHero = !galaxy && appleSettings.appleLooks &&
                com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
            val page = com.rubengb.kalena.ui.artist.pageTone(colors.tone)
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            val reorder = com.rubengb.kalena.ui.components.rememberListReorder(
                listState,
                onMove = { from, to -> vm.arrange(from, to) },
                onEnd = { vm.saveOrder(messenger::show) },
                canMoveOver = { it is String && it.startsWith(ROW_PREFIX) },
            )
            // Pull down to read the page again from Jellyfin (Jorge's note of 19-oct, point 1).
            PullToRefresh(onRefresh = vm::load, refreshedWith = detail) {
                LazyColumn(
                    Modifier.fillMaxSize().then(
                        when {
                            galaxy -> Modifier.background(com.rubengb.kalena.ui.theme.GalaxyBlack)
                            centeredHero -> Modifier.background(page)
                            else -> Modifier
                        },
                    ),
                    state = listState,
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
                ) {
                    item(key = "hero") {
                        DetailHero(
                            galaxy = galaxy,
                            centered = centeredHero,
                            fadeTo = if (centeredHero) page else Sonora.colors.background,
                            titleOnCover = true,
                            artwork = playlist.artwork,
                            localCover = playlist.localCoverPath,
                            colors = colors,
                            title = playlist.name,
                            subtitle = "Playlist",
                            meta = listOfNotNull(
                                com.rubengb.kalena.core.pluralEs(detail.songs.size, "canción", "canciones"),
                                playlist.durationMs?.takeIf { it > 0 }?.let { formatLongDuration(it) },
                            ).joinToString(" · "),
                            onBack = if (showBack) navigator::back else null,
                            placeholderIcon = Icons.AutoMirrored.Rounded.QueueMusic,
                            badges = { com.rubengb.kalena.ui.components.OfflineBadge(detail.songs.map { it.id }, playlist.id) },
                            topActions = {
                            Box {
                                IconButton(onClick = { menu = true }, modifier = Modifier.glass(CircleShape, strength = 0.8f)) {
                                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "Opciones de la playlist", tint = Color.White)
                                }
                                // Inmersivo's panel (Rubén, 27-oct): download, pin and rename on top.
                                val playlistQuick = listOf(
                                    com.rubengb.kalena.ui.components.rememberOfflineQuick(playlistCollection, detail.songs) { menu = false },
                                    com.rubengb.kalena.ui.components.rememberPinQuick(playlistPin) { menu = false },
                                    com.rubengb.kalena.ui.components.MenuQuick("Renombrar", Icons.Rounded.Edit) { renaming = true; menu = false },
                                )
                                com.rubengb.kalena.ui.components.KalenaMenu(
                                    expanded = menu,
                                    onDismissRequest = { menu = false },
                                    quick = playlistQuick,
                                    header = com.rubengb.kalena.ui.components.SheetHeader.Picture(
                                        playlist.artwork,
                                        playlist.name,
                                        "Playlist · " + com.rubengb.kalena.core.pluralEs(detail.songs.size, "canción", "canciones"),
                                        localPath = playlist.localCoverPath,
                                        placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
                                        mark = com.rubengb.kalena.ui.components.CoverMark(playlist.name),
                                    ),
                                ) {
                                    val panel = com.rubengb.kalena.ui.components.isMenuPanel
                                    if (panel) {
                                        DropdownMenuItem(
                                            text = { Text("Reproducir a continuación") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                                            enabled = songs.isNotEmpty(),
                                            onClick = { container.player.playNext(songs, context); menu = false },
                                        )
                                        com.rubengb.kalena.ui.components.KalenaMenuDivider()
                                    }
                                    DropdownMenuItem(
                                        text = { Text(if (editing) "Terminar edición" else "Editar orden y canciones") },
                                        leadingIcon = { Icon(if (editing) Icons.Rounded.Check else Icons.Rounded.Edit, null) },
                                        onClick = { editing = !editing; menu = false },
                                    )
                                    if (!panel) DropdownMenuItem(
                                        text = { Text("Renombrar") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                        onClick = { renaming = true; menu = false },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Cambiar portada") },
                                        leadingIcon = { Icon(Icons.Rounded.Image, null) },
                                        onClick = {
                                            menu = false
                                            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                    )
                                    if (playlist.localCoverPath != null) {
                                        DropdownMenuItem(
                                            text = { Text("Quitar portada local") },
                                            leadingIcon = { Icon(Icons.Rounded.Image, null) },
                                            onClick = {
                                                menu = false
                                                container.appScope.launch { container.playlists.clearLocalCover(playlist.id) }
                                            },
                                        )
                                    }
                                    if (panel) {
                                        // Download and pin are on top; deleting goes apart, as Apple's.
                                        com.rubengb.kalena.ui.components.KalenaMenuDivider()
                                    } else {
                                        com.rubengb.kalena.ui.components.OfflineCollectionMenuItem(playlistCollection, detail.songs) { menu = false }
                                        com.rubengb.kalena.ui.components.PinMenuItem(playlistPin) { menu = false }
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Eliminar playlist", color = Sonora.colors.danger) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Sonora.colors.danger) },
                                        onClick = { confirmDelete = true; menu = false },
                                    )
                                }
                            }
                            },
                        ) {
                            if (centeredHero) {
                                // As Apple Music: shuffle, «Reproducir» and download.
                                val d = com.rubengb.kalena.ui.theme.ImmersiveDetail
                                com.rubengb.kalena.ui.components.RoundAction(
                                    androidx.compose.material.icons.Icons.Rounded.Shuffle, "Aleatorio",
                                    onClick = { container.player.play(songs, 0, context, shuffle = true) },
                                    enabled = songs.isNotEmpty(), size = d.ROUND,
                                )
                                PlayButton(onClick = { container.player.play(songs, 0, context) }, enabled = songs.isNotEmpty(), modifier = Modifier.size(d.PLAY_WIDTH, d.PLAY_HEIGHT))
                                val download = com.rubengb.kalena.ui.components.rememberOfflineQuick(playlistCollection, detail.songs) {}
                                com.rubengb.kalena.ui.components.RoundAction(download.icon, download.rowLabel, onClick = download.onClick, enabled = download.enabled, size = d.ROUND)
                            } else {
                                PlayButton(onClick = { container.player.play(songs, 0, context) }, enabled = songs.isNotEmpty())
                                ShuffleButton(onClick = { container.player.play(songs, 0, context, shuffle = true) }, enabled = songs.isNotEmpty())
                            }
                        }
                    }
                    if (detail.songs.isEmpty()) {
                        item(key = "empty") {
                            EmptyState("Playlist vacía", "Añade canciones desde cualquier lista con «Añadir a una playlist».")
                        }
                    }
                    if (!editing && detail.songs.size > 1) {
                        item(key = "sort") {
                            Box(Modifier.padding(horizontal = 12.dp)) {
                                TextButton(onClick = { sortMenu = true }) {
                                    Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, tint = Sonora.colors.textSecondary, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(currentSort.label, color = Sonora.colors.textSecondary, style = MaterialTheme.typography.labelLarge)
                                }
                                com.rubengb.kalena.ui.components.KalenaMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, header = com.rubengb.kalena.ui.components.SheetHeader.Plain(Icons.AutoMirrored.Rounded.Sort, "Ordenar", playlist.name)) {
                                    PlaylistSort.entries.forEach { option ->
                                        DropdownMenuItem(
                                            text = { Text(option.label) },
                                            trailingIcon = { if (option == currentSort) Icon(Icons.Rounded.Check, contentDescription = "Seleccionado", tint = Sonora.colors.accent) },
                                            onClick = {
                                                sortMenu = false
                                                container.appScope.launch { container.playlistSort.set(playlist.id, option) }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (editing) {
                        item(key = "edit_hint") {
                            Text(
                                "Arrastra ☰ para reordenar o pulsa ⊖ para quitar. Los cambios se guardan en Jellyfin.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Sonora.colors.textTertiary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                        }
                    }
                    itemsIndexed(songs, key = { i, s -> if (editing) rowKey(s) else "${s.playlistItemId ?: s.id}_$i" }) { index, song ->
                        if (editing) {
                            val key = rowKey(song)
                            EditableRow(
                                song = song,
                                reorder = reorder,
                                rowKey = key,
                                canMoveUp = index > 0,
                                canMoveDown = index < detail.songs.lastIndex,
                                onUp = { vm.move(index, index - 1, messenger::show) },
                                onDown = { vm.move(index, index + 1, messenger::show) },
                                onRemove = { vm.remove(song, messenger::show) },
                                modifier = Modifier.draggedRow(reorder, key),
                            )
                        } else {
                            val fav = favorites[song.id] ?: song.isFavorite
                            SongRow(
                                song = song,
                                onClick = { container.player.play(songs, index, context) },
                                onMore = { sheetSong = song },
                                isCurrent = player.current?.id == song.id,
                                isPlaying = player.isPlaying,
                                isFavorite = fav,
                                onQueue = { container.player.addToQueue(listOf(song)) },
                                onToggleFavorite = { toggleFavorite(song.id, fav) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A song's row in «Editar orden y canciones»: always the same key while it moves. */
private const val ROW_PREFIX = "row:"
private fun rowKey(song: Song): String = ROW_PREFIX + (song.playlistItemId ?: song.id)

/**
 * A song in «Editar orden y canciones» (Jorge's note of 16-oct, point 7): ⊖ removes it; its handle
 * (☰), held, drags it to its place. The arrows of before were drawn in the background's colour and
 * never showed. With a screen reader, «Subir» and «Bajar» move it one place.
 */
@Composable
private fun EditableRow(
    song: Song,
    reorder: com.rubengb.kalena.ui.components.ListReorder,
    rowKey: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dragged = reorder.dragging == rowKey
    Row(
        modifier
            .fillMaxWidth()
            .background(if (dragged) Sonora.colors.backgroundElevated else Sonora.colors.background)
            .padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 2.dp)
            .semantics {
                customActions = listOfNotNull(
                    CustomAccessibilityAction("Subir") { onUp(); true }.takeIf { canMoveUp },
                    CustomAccessibilityAction("Bajar") { onDown(); true }.takeIf { canMoveDown },
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.RemoveCircleOutline, contentDescription = "Quitar ${song.title}", tint = Sonora.colors.danger)
        }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textPrimary, maxLines = 1)
            Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1)
        }
        Box(
            Modifier.size(48.dp).reorderHandle(reorder, rowKey),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.DragHandle, contentDescription = null, tint = Sonora.colors.textSecondary)
        }
    }
}
