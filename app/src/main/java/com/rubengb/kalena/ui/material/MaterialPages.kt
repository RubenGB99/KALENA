package com.rubengb.kalena.ui.material

import com.rubengb.kalena.data.artwork.forArtist
import com.rubengb.kalena.domain.mapper.releaseKind
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.Icons
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import androidx.compose.foundation.background
import com.rubengb.kalena.ui.components.reorderHandle
import com.rubengb.kalena.ui.components.draggedRow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.offline.OfflineCollection
import com.rubengb.kalena.ui.album.AlbumViewModel
import com.rubengb.kalena.ui.components.AddToPlaylistSheet
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.LocalDownloadedCollections
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.playlist.PlaylistViewModel
import kotlinx.coroutines.launch

/** The ⋮ of a page: pin, download, add to a playlist (what Kalena could do there before, now in the prototype's menu). */
@Composable
private fun rememberPageMenu(
    kind: String, id: String, title: String, subtitle: String?, art: ArtworkRef?, local: String?,
    songs: List<Song>, downloadable: OfflineCollection.Type?,
    extra: List<MenuEntry> = emptyList(),
    /** «Añadir a una playlist» (a playlist's own page has «Eliminar playlist» instead). */
    addToPlaylist: Boolean = true,
): Pair<List<MenuEntry>, @Composable () -> Unit> {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { container.libraryPins.load() } }
    val pinned = pins.any { it.kind == kind && it.id == id }
    val downloaded = id in LocalDownloadedCollections.current
    var addAll by remember { mutableStateOf(false) }
    val entries = listOfNotNull(
        MenuEntry(if (pinned) "keep_off" else "push_pin", if (pinned) "Desfijar" else "Fijar arriba") {
            scope.launch {
                messenger.show(when (container.libraryPins.toggle(LibraryPins.Pin(kind, id, title, art?.itemId, art?.tag, art?.type ?: "Primary", local))) {
                    LibraryPins.Toggle.PINNED -> "$title fijado arriba"
                    LibraryPins.Toggle.UNPINNED -> "$title ya no está fijado"
                    LibraryPins.Toggle.FULL -> "Puedes fijar hasta 8. Quita uno para fijar otro"
                })
            }
        },
        downloadable?.let { type ->
            MenuEntry(if (downloaded) "delete" else "download", if (downloaded) "Quitar descarga" else "Descargar") {
                scope.launch {
                    if (downloaded) { container.offline.removeCollection(id); messenger.show("$title ya no está descargado") }
                    else if (songs.isNotEmpty()) {
                        container.offline.downloadCollection(OfflineCollection(id, type, title, subtitle, art, local, songs.map { it.id }), songs)
                        messenger.show("Descargando $title")
                    }
                }
            }
        },
        if (addToPlaylist && songs.isNotEmpty()) MenuEntry("playlist_add", "Añadir a una playlist") { addAll = true } else null,
    ) + extra
    val sheets: @Composable () -> Unit = { if (addAll) AddToPlaylistSheet(songs.map { it.id }, onDismiss = { addAll = false }) }
    return entries to sheets
}

/** An album in style Material ([MaterialCollectionPage]). */
@Composable
fun MaterialAlbumScreen(albumId: String, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val vm: AlbumViewModel = viewModel(key = "album_$albumId") { AlbumViewModel(container.library, container.sync, albumId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val d = state.data
    if (d == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { state.error?.takeIf { !state.loading }?.let { ErrorState(it, onRetry = vm::load) } }
        return
    }
    val a = d.album
    val fav = rememberIsFavorite(a.id, a.isFavorite)
    val toggleFav = rememberFavoriteToggler()
    val ctx = PlaybackContext(ContextType.ALBUM, a.id, a.title)
    val messenger = com.rubengb.kalena.ui.navigation.LocalMessenger.current
    // Galaxy's (3.3.0): «Editar álbum» for administrators; several artists, which one to open.
    val profile by container.users.profile.collectAsStateWithLifecycle()
    var editAlbum by remember { mutableStateOf(false) }
    var pickArtists by remember { mutableStateOf(false) }
    var showMixed by remember { mutableStateOf(false) }
    val withPages = a.artists.filter { it.id != null }.distinctBy { it.id }
    val openWho: (() -> Unit)? = when {
        withPages.size > 1 -> { { pickArtists = true } }
        withPages.size == 1 -> { { navigator.openArtist(withPages.first().id!!) } }
        else -> null
    }
    val (menu, sheets) = rememberPageMenu(
        "album", a.id, a.title, a.artistLine, a.artwork, null, d.songs, OfflineCollection.Type.ALBUM,
        extra = listOfNotNull(
            if (!com.rubengb.kalena.ui.theme.Sonora.visual.favorites) null else MenuEntry("favorite", if (fav) "Quitar de favoritos" else "Añadir a favoritos", checked = fav) { toggleFav(a.id, fav) },
            MenuEntry("queue_music", "Añadir a la cola") { container.player.addToQueue(d.songs, ctx); messenger.show("Añadido a la cola") },
            MenuEntry("playlist_play", "Reproducir a continuación") { container.player.playNext(d.songs, ctx); messenger.show("Sonará a continuación") },
            if (profile?.isAdministrator == true) MenuEntry("edit", "Editar álbum") { editAlbum = true } else null,
            // No «Ir al artista» (Rubén, 16-dic: nothing twice): the artist's name under the title opens it.
        ),
    )
    sheets()
    if (editAlbum) com.rubengb.kalena.ui.edit.AlbumEditDialog(a, d.songs, onDismiss = { editAlbum = false; vm.load() })
    if (pickArtists) com.rubengb.kalena.ui.components.ArtistPickerSheet(a.artists, onPick = { id -> pickArtists = false; navigator.openArtist(id) }, onDismiss = { pickArtists = false })
    if (showMixed) com.rubengb.kalena.ui.components.MixedQualitySheet(d.songs, d.songFiles, onDismiss = { showMixed = false })
    val meta = listOfNotNull(
            when (a.releaseKind()) {
                com.rubengb.kalena.domain.model.ReleaseKind.SINGLE -> "Single"
                com.rubengb.kalena.domain.model.ReleaseKind.EP -> "EP"
                com.rubengb.kalena.domain.model.ReleaseKind.ALBUM -> "Álbum"
            },
            a.year?.toString(), "${d.songs.size} ${if (d.songs.size == 1) "canción" else "canciones"}",
            a.durationMs?.let { com.rubengb.kalena.core.formatLongDuration(it) },
        ).joinToString(" · ")
    val badges: @Composable () -> Unit = {
            // Galaxy's quality tag: one song's for an album of alike songs, else «Calidad mixta»
            // (tap: each song's); Atmos's logo when some are; «descargado».
            d.quality?.let { q ->
                if (q.file != null) com.rubengb.kalena.ui.components.QualityTag(q.file, null)
                else com.rubengb.kalena.ui.components.QualityPill(
                    com.rubengb.kalena.ui.components.TagLead.Symbol(androidx.compose.material.icons.Icons.Rounded.Layers), "Calidad mixta", onClick = { showMixed = true },
                )
            }
            if (d.quality?.atmos == true && d.quality.label != com.rubengb.kalena.domain.model.AudioQualityFormatter.DOLBY_ATMOS) com.rubengb.kalena.ui.components.AtmosTag()
            com.rubengb.kalena.ui.components.OfflineBadge(d.songs.map { it.id }, a.id)
        }
    val below: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
            d.quality?.detail?.let { note -> item(key = "quality_note") { BelowText(note) } }
            if (!a.overview.isNullOrBlank()) {
                item(key = "overview_h") { Box(Modifier.padding(horizontal = LocalCollectionSide.current)) { MaterialShelfHead("Información") } }
                item(key = "overview") { BelowText(a.overview) }
            }
            if (d.moreFromArtist.isNotEmpty()) {
                item(key = "more_h") { Box(Modifier.padding(horizontal = LocalCollectionSide.current)) { MaterialShelfHead("Más de ${a.artistLine}") } }
                item(key = "more") {
                    FadingRow(contentPadding = PaddingValues(horizontal = 16.dp + LocalCollectionSide.current), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        items(d.moreFromArtist.size, key = { d.moreFromArtist[it].id }) { k ->
                            val m = d.moreFromArtist[k]
                            MaterialAlbumCard(m.title, m.year?.toString(), m.artwork, com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.ALBUM, m.id, m.title, m.artistLine.ifBlank { null }, m.artwork, m.artists.firstOrNull()?.id)) { navigator.openAlbum(m.id) }
                        }
                    }
                }
            }
        }
    val overCover: @Composable (Modifier) -> Unit = { m -> com.rubengb.kalena.ui.components.AppleAlbumMotion(a.id, a.title, a.artists.firstOrNull()?.name.orEmpty(), a.artwork, m) }
    val notice = state.error?.let { "Mostrando datos guardados: ${it.message}" }
    val play: (Int) -> Unit = { i -> container.player.play(d.songs, i, ctx, keepShuffle = true) }
    // Aleatorio with the shuffle on, as Galaxy's (3.3.0; it started at a random song in order).
    val shuffle = { container.player.play(d.songs, 0, ctx, shuffle = true) }
    MaterialPageTheme(a.artwork) {
        // Beside Biblioteca's list, its narrow page as it was (3.13.0).
        if (LocalLibraryPane.current) MaterialCollectionPage(
            title = a.title, who = a.artistLine, meta = meta, cover = a.artwork, localCover = null, songs = d.songs,
            onBack = navigator::back, onPlay = play, onShuffle = shuffle, onWho = openWho, menu = menu, contentPadding = contentPadding,
            onAlbumPage = true, discs = d.discCount > 1, badges = badges, notice = notice, onRefresh = vm::load, refreshedWith = d, below = below, overCover = overCover,
        ) else MaterialAlbumPage(
            title = a.title, who = a.artistLine, meta = meta, cover = a.artwork, songs = d.songs,
            onBack = navigator::back, onPlay = play, onShuffle = shuffle, onWho = openWho,
            // (The heart is beside Reproducir on this page: not twice.)
            menu = menu.filterNot { it.icon == "favorite" }, contentPadding = contentPadding,
            favorite = fav.takeIf { com.rubengb.kalena.ui.theme.Sonora.visual.favorites }, onFavorite = { toggleFav(a.id, fav) },
            discs = d.discCount > 1, badges = badges, notice = notice, onRefresh = vm::load, refreshedWith = d, below = below, overCover = overCover, albumId = a.id,
        )
    }
}

/** A paragraph under an album's songs (Información, the quality note). */
@Composable
private fun BelowText(text: String) {
    androidx.compose.material3.Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp + LocalCollectionSide.current, vertical = 8.dp))
}

/** A playlist in style Material: as an album, «Playlist · N canciones», each song with its artist. */
@Composable
fun MaterialPlaylistScreen(playlistId: String, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: PlaylistViewModel = viewModel(key = "playlist_$playlistId") { PlaylistViewModel(container.library, container.playlists, container.sync, playlistId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val d = state.data
    if (d == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { state.error?.takeIf { !state.loading }?.let { ErrorState(it, onRetry = vm::load) } }
        return
    }
    val p = d.playlist
    // Jorge's list of 8-nov: what Galaxy's playlist menu has — «Editar orden y canciones»,
    // «Renombrar», «Cambiar portada» — and «Eliminar playlist» in the place of «Añadir a una playlist».
    val profile by container.users.profile.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var choosingModes by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val pickImage = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setCover(uri, profile?.isAdministrator == true) { messenger.show(it) }
    }
    val (menu, sheets) = rememberPageMenu(
        "playlist", p.id, p.name, null, p.artwork, p.localCoverPath, d.songs, OfflineCollection.Type.PLAYLIST,
        addToPlaylist = false,
        extra = listOfNotNull(
            if (d.songs.isNotEmpty()) MenuEntry("reorder", "Editar orden y canciones") { editing = true } else null,
            MenuEntry("edit", "Renombrar") { renaming = true },
            MenuEntry("devices", "Dónde aparece") { choosingModes = true },
            MenuEntry("image", "Cambiar portada") {
                pickImage.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            p.localCoverPath?.let { MenuEntry("photo", "Quitar portada local") { container.appScope.launch { container.playlists.clearLocalCover(p.id) } } },
            MenuEntry("delete", "Eliminar playlist") { confirmDelete = true },
        ),
    )
    sheets()
    // Where the playlist shows: Móvil, Tablet, Coche (Jorge, 8-dic; both styles).
    if (choosingModes) com.rubengb.kalena.ui.components.PlaylistModesDialog(p.id, p.name) { choosingModes = false }
    if (renaming) {
        com.rubengb.kalena.ui.components.CreatePlaylistDialog(
            onDismiss = { renaming = false },
            onCreate = { vm.rename(it) { m -> messenger.show(m) }; renaming = false },
            initial = p.name,
            title = "Renombrar playlist",
        )
    }
    if (confirmDelete) {
        com.rubengb.kalena.ui.components.ConfirmDialog(
            title = "Eliminar playlist",
            message = "Se eliminará «${p.name}» de Jellyfin para todos tus dispositivos.",
            confirmLabel = "Eliminar",
            onConfirm = { confirmDelete = false; vm.delete(onDone = { navigator.back() }, onMessage = { messenger.show(it) }) },
            onDismiss = { confirmDelete = false },
        )
    }
    if (editing) {
        MaterialPlaylistEditor(d.songs, vm, contentPadding, onDone = { editing = false })
        return
    }
    val ctx = PlaybackContext(ContextType.PLAYLIST, p.id, p.name)
    // The order chosen for this playlist, kept until another is chosen; played in it (Galaxy's, 3.3.0).
    val sort by remember(playlistId) { container.playlistSort.sort(playlistId) }.collectAsStateWithLifecycle(null)
    val current = sort ?: com.rubengb.kalena.data.settings.PlaylistSort.CUSTOM
    val songs = remember(d.songs, current) { current.apply(d.songs) }
    var dropDownload by remember { mutableStateOf(false) }
    val download = menu.firstOrNull { it.label == "Descargar" || it.label == "Quitar descarga" }
    val kept = download?.label == "Quitar descarga"
    if (dropDownload) com.rubengb.kalena.ui.components.ConfirmDialog(
        title = "Quitar descarga", message = "«${p.name}» dejará de estar disponible sin conexión.", confirmLabel = "Quitar",
        onConfirm = { dropDownload = false; download?.onClick?.invoke() }, onDismiss = { dropDownload = false },
    )
    val tools: (@Composable () -> Unit)? = if (d.songs.size < 2) null else { {
            MaterialSortButton(current.label, com.rubengb.kalena.data.settings.PlaylistSort.entries.map { o ->
                MenuEntry(when (o) {
                    com.rubengb.kalena.data.settings.PlaylistSort.CUSTOM -> "drag_indicator"
                    com.rubengb.kalena.data.settings.PlaylistSort.TITLE -> "sort_by_alpha"
                    com.rubengb.kalena.data.settings.PlaylistSort.ARTIST -> "person"
                    com.rubengb.kalena.data.settings.PlaylistSort.ALBUM -> "album"
                    com.rubengb.kalena.data.settings.PlaylistSort.RECENT -> "library_add"
                }, o.label, checked = o == current) { container.appScope.launch { container.playlistSort.set(p.id, o) } }
            })
        } }
    val below: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = if (d.songs.isNotEmpty()) null else { {
            item(key = "empty") { com.rubengb.kalena.ui.components.EmptyState("Playlist vacía", "Añade canciones desde cualquier lista con «Añadir a una playlist».") }
        } }
    MaterialPageTheme(p.artwork) {
    // Beside Biblioteca's list, its narrow page as it was.
    if (LocalLibraryPane.current) MaterialCollectionPage(
        title = p.name,
        who = "Playlist",
        // Who already says «Playlist»: what it is says how many and how long (Rubén, 3-nov: twice
        // «Playlist» under the title).
        meta = collectionMeta(d.songs),
        cover = p.artwork, localCover = p.localCoverPath, songs = songs,
        onBack = navigator::back,
        onPlay = { i -> container.player.play(songs, i, ctx, keepShuffle = true) },
        // Aleatorio with the shuffle on, as Galaxy's (3.3.0; it started at a random song in order).
        onShuffle = { container.player.play(songs, 0, ctx, shuffle = true) },
        tools = tools,
        badges = { com.rubengb.kalena.ui.components.OfflineBadge(d.songs.map { it.id }, p.id) },
        notice = state.error?.let { "Mostrando datos guardados: ${it.message}" },
        onRefresh = vm::load,
        refreshedWith = d,
        below = below,
        onWho = null,
        menu = menu,
        contentPadding = contentPadding,
        removeFromPlaylist = { _, song -> vm.remove(song) { messenger.show(it) } },
        // Inside a playlist every song is in one: no ✓ (as in Galaxy).
        markInPlaylist = false,
        playlistMark = true,
    ) else MaterialAlbumPage(
        title = p.name, who = "Playlist", meta = collectionMeta(d.songs), cover = p.artwork, localCover = p.localCoverPath, songs = songs,
        onBack = navigator::back, onPlay = { i -> container.player.play(songs, i, ctx, keepShuffle = true) }, onShuffle = { container.player.play(songs, 0, ctx, shuffle = true) }, onWho = null,
        // «Descargar» is beside Aleatorio on this page: not twice. Once downloaded, that button asks before removing it.
        // (With no songs there is nothing to download.)
        menu = menu.filterNot { it === download && !kept }.map { if (it === download) MenuEntry(it.icon, it.label) { dropDownload = true } else it }, contentPadding = contentPadding,
        third = download?.takeIf { kept || d.songs.isNotEmpty() }?.let { if (kept) MenuEntry("download_done", "Descargada. Quitar descarga", checked = true) { dropDownload = true } else it },
        badges = { com.rubengb.kalena.ui.components.OfflineBadge(d.songs.map { it.id }, p.id) },
        notice = state.error?.let { "Mostrando datos guardados: ${it.message}" }, onRefresh = vm::load, refreshedWith = d, tools = tools, below = below,
        albumId = p.id, playlist = true, removeFromPlaylist = { _, song -> vm.remove(song) { messenger.show(it) } },
    )
    }
}

/** «Favoritas» in style Material: your favourite songs as a playlist page. */
@Composable
fun MaterialFavoritesScreen(contentPadding: PaddingValues) = MaterialPageTheme(null, seed = FAVORITES_SEED) { FavoritesPage(contentPadding) }

@Composable
private fun FavoritesPage(contentPadding: PaddingValues) {
    val echoed = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    var failed by remember { mutableStateOf<com.rubengb.kalena.core.AppError?>(null) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(attempt) {
        when (val r = com.rubengb.kalena.core.outcome { container.library.favoriteSongs(shuffle = false) }) {
            is com.rubengb.kalena.core.Outcome.Success -> { songs = r.value; failed = null }
            is com.rubengb.kalena.core.Outcome.Failure -> failed = r.error
        }
    }
    val list = songs ?: run {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { failed?.let { ErrorState(it, onRetry = { attempt++ }) } }
        return
    }
    val ctx = PlaybackContext(ContextType.FAVORITES, title = "Favoritas")
    val play: (Int) -> Unit = { i -> container.player.play(list, i, ctx, keepShuffle = true) }
    val shuffle = { container.player.play(list, 0, ctx, shuffle = true) }
    val below: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)? = if (list.isNotEmpty()) null else { {
        item(key = "none") { com.rubengb.kalena.ui.components.EmptyState("Aún no tienes favoritas", "Toca el corazón de una canción y aparecerá aquí.") }
    } }
        CompositionLocalProvider(LocalHeartMarks provides false) {
            // Beside Biblioteca's list, its narrow page as it was, with the new picture.
            if (LocalLibraryPane.current) MaterialCollectionPage(
                title = "Favoritas", who = "Playlist", meta = collectionMeta(list), cover = null, localCover = null, songs = list,
                onBack = navigator::back, onPlay = play, onShuffle = shuffle, onWho = null, menu = emptyList(), contentPadding = contentPadding, favoritesCover = true, below = below,
            ) else MaterialAlbumPage(
                title = "Favoritas", who = "Playlist", meta = collectionMeta(list), cover = null, songs = list,
                onBack = navigator::back, onPlay = play, onShuffle = shuffle, onWho = null, menu = emptyList(), contentPadding = contentPadding,
                playlist = true, heart = true, overCover = { m -> FavoritesArt(m, echoed) }, below = below,
            )
        }
}

/** «12 canciones · 48 min» (or «1 h 05 min»). */
internal fun collectionMeta(songs: List<Song>): String {
    val n = "${songs.size} ${if (songs.size == 1) "canción" else "canciones"}"
    val min = songs.sumOf { it.durationMs } / 60_000
    val length = when { min <= 0 -> null; min < 60 -> "$min min"; else -> "${min / 60} h ${"%02d".format(min % 60)} min" }
    return listOfNotNull(n, length).joinToString(" · ")
}

/** An artist in style Material ([MaterialArtistPage]). */
@Composable
fun MaterialArtistScreen(artistId: String, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val vm: com.rubengb.kalena.ui.artist.ArtistViewModel = viewModel(key = "artist_$artistId") {
        com.rubengb.kalena.ui.artist.ArtistViewModel(container.library, container.player, container.sync, artistId)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val d = state.data
    if (d == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { state.error?.takeIf { !state.loading }?.let { ErrorState(it, onRetry = vm::load) } }
        return
    }
    val ar = d.artist
    val fav = rememberIsFavorite(ar.id, ar.isFavorite)
    val toggleFav = rememberFavoriteToggler()
    // «Cambiar foto» (Jorge, 10-nov): administrators only, as the other edits.
    val profile by container.users.profile.collectAsStateWithLifecycle()
    val changePhoto = com.rubengb.kalena.ui.edit.rememberChangeCover(ar.id, song = false, artist = true, onDone = vm::load)
    // «Quitar imágenes de Apple Music» (3.6.9, Jorge, 26-nov), as Galaxy's.
    var appleGone by androidx.compose.runtime.remember(ar.id) { androidx.compose.runtime.mutableStateOf(0) }
    val removeApple = com.rubengb.kalena.ui.edit.rememberRemoveApplePictures(ar.id, ar.name) { appleGone++; vm.load() }
    val (menu, sheets) = rememberPageMenu(
        "artist", ar.id, ar.name, null, ar.artwork, null, emptyList(), null,
        extra = listOfNotNull(
            if (profile?.isAdministrator == true) MenuEntry("image", "Cambiar foto") { changePhoto() } else null,
            if (profile?.isAdministrator == true) MenuEntry("delete", "Quitar imágenes de Apple Music") { removeApple() } else null,
        ),
    )
    sheets()
    // The artist's video banner (Apple Music): always on a tablet, on a phone with «Vídeo del
    // artista en el móvil» (Ajustes → Diseño → Páginas de artista).
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val wantsVideo = tablet || settings.artistVideoPhone
    // What is already in memory, from the first frame (Rubén, 19-nov): the wide picture or the video
    // start coming at once on a page seen before, not after the question to Apple.
    // A photo changed by hand (Jorge, 10-nov) is never covered by Apple's pictures, as in Galaxy's
    // page (Jorge, 24-nov: Omega's page showed Apple's wide picture of another Omega, a rock band).
    var look by androidx.compose.runtime.remember(ar.id) { androidx.compose.runtime.mutableStateOf(container.appleLooks.peekArtist(ar.id)?.forArtist(ar.id)) }
    // Always, for the logo too (Rubén, 3-nov, «logos de artistas en todos los lados», and 4-nov,
    // «sigo sin los logos»): before, only when a video was wanted, so a phone never had one.
    // Administrators with «Mantener al día» (as Galaxy's page since 2.17.4): what Jellyfin lacks or
    // Apple Music changed (photo, wide picture, logo) is saved there when the page opens. Material's
    // page never did (Rubén, 12-nov, 21:40: «no se cambian los logos de Jellyfin por los de Apple
    // Music, no se actualiza solo»): only the weekly pass, on Wi-Fi with battery, every 7 days.
    val keepUpToDate = settings.appleSync && profile?.isAdministrator == true
    androidx.compose.runtime.LaunchedEffect(ar.id, keepUpToDate, appleGone) {
        val found = runCatching {
            container.appleLooks.artist(ar.id, ar.name, (d.albums + d.singlesAndEps).map { it.title }, songs = d.topSongs.map { it.title })
        }.getOrNull()
        look = found?.forArtist(ar.id)
        if (found != null && keepUpToDate) container.artistPhotos.syncOne(ar, found)
    }
    val jellyfinLogoIsApples by androidx.compose.runtime.produceState(false, ar.id, ar.logo?.tag) {
        value = runCatching { container.artistPhotos.isApplesLogo(ar) }.getOrDefault(false)
    }
    // «Canciones»: every song of the artist, newest album first (Jorge, 11-nov: instead of «Lo que más escuchas»).
    // Theirs and those of others they take part in («feat.»), each with all its artists under it,
    // as Spotify (Rubén, 12-nov, 16:46 and 17:19: «yo no lo quiero como Jorge, en Material también
    // ponen el nombre de los colaboradores en la canción»; from 11-nov, Jorge's way, only theirs,
    // so an artist who only takes part in others' songs had an empty page: Swae Lee, rusowsky).
    // 3.10.0 (Rubén, 22-dic): the most heard first. If they cannot be read, the page's own few.
    val allSongs = vm.ownSongs.let { (known, songs) -> songs ?: if (known) d.topSongs else emptyList() }
    // On a tablet held sideways (Rubén, 24-dic: «B si queda bien y no queda borrosa, si no la A»): the
    // wide band when Apple has a wide picture or a video sharp enough to fill it (measured that day:
    // most are 2880 or 2160 high; some artists have none), else the photo on the left. Chosen as the
    // page opens and kept while it is there: it never changes from one to the other before the eyes.
    // First visit, Apple not asked yet: the wide picture Kalena saved in Jellyfin says there is one.
    val beside = androidx.compose.runtime.saveable.rememberSaveable(ar.id) {
        val art = wideArt(look, tablet, settings.artistVideoPhone)
        if (look != null) art == null || art.width < ArtistLayouts.SHARP
        else ar.backdrop == null || com.rubengb.kalena.data.edit.CustomArtistPhotos.has(ar.id)
    }
    val besideNow = beside && tablet && !LocalLibraryPane.current && splitScreen(androidx.compose.ui.platform.LocalConfiguration.current)
    val sharpWide = wideArt(look, tablet, settings.artistVideoPhone)?.takeIf { !besideNow && (!tablet || it.width >= ArtistLayouts.SHARP) }
    val tabletPx = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.coerceIn(2000, 2880)
    MaterialPageTheme(ar.artwork) {
    // The page the colour of the foot of the photo, the name and its buttons one light colour of
    // it (Jorge, 14-dic, Apple Music's artist pages).
    // 3.6.90: with Apple's video or wide picture on top, the colours Apple picked for it (Rubén, 15-dic).
    ArtistColours(
        com.rubengb.kalena.ui.artist.heroJellyfinPicture(ar, tablet && !besideNow) ?: ar.artwork,
        // A tablet showing Jellyfin's photo (Apple has no wide one) keeps that photo's colour.
        // Only when an Apple picture is on top (a phone without its video, or a tablet with no wide
        // one, shows Jellyfin's photo: that photo's colour, review of 3.6.95).
        apple = sharpWide?.let { wide -> pageColourArt(look) ?: wide },
        keyColour = look?.keyColor,
        logo = materialArtistLogo(look, ar, jellyfinLogoIsApples),
    ) {
    MaterialArtistPage(
        video = com.rubengb.kalena.ui.artist.heroVideo(look, tablet, settings.artistVideoPhone).takeIf { !besideNow },
        split = beside,
        // Apple Music's logo only (Rubén, 13-nov, 13:13: «actualizarme siempre a los logos de los
        // artistas de Apple Music, no quiero los que use Jellyfin»): Jellyfin's only when it is the
        // one Kalena saved there from Apple (the same picture, there at once while Apple's comes);
        // with none in Apple Music, the name.
        logo = materialArtistLogo(look, ar, jellyfinLogoIsApples),
        // Jorge, 9-nov (screenshots, tablet): Apple's picture first, as Galaxy — the video's first
        // frame when there is one (the video fades in over the same picture, not over Jellyfin's
        // photo: «se nota el salto de foto a vídeo»), else its wide picture or its header, when wide.
        wide = sharpWide?.url(tabletPx),
        // A small copy first (Rubén, 19-nov: about 2 seconds of the usual photo before the wide one):
        // it comes in a fraction of the time, and the big one sharpens it when it is there.
        widePreview = sharpWide?.url(640),
        name = ar.name,
        // The phone's header is tall: the photo (square) first; the tablet's is a wide band: the
        // background picture (wide) first (as Galaxy's heroJellyfinPicture).
        photo = com.rubengb.kalena.ui.artist.heroJellyfinPicture(ar, tablet && !besideNow),
        face = ar.artwork,
        topSongs = allSongs,
        // Every album of theirs, shared ones too (Rubén, 17:19: not Jorge's way of 11-nov, only those
        // where they come first).
        albums = d.albums + d.singlesAndEps,
        summary = listOfNotNull(
            d.albums.size.takeIf { it > 0 }?.let { com.rubengb.kalena.core.pluralEs(it, "álbum", "álbumes") },
            d.singlesAndEps.size.takeIf { it > 0 }?.let { com.rubengb.kalena.core.pluralEs(it, "single o EP", "singles y EPs") },
        ).joinToString(" · ").ifBlank { null },
        onRefresh = vm::load,
        refreshedWith = d,
        favorite = fav,
        onBack = navigator::back,
        onFavorite = { toggleFav(ar.id, fav) },
        onPlay = { vm.playCatalogue(shuffle = false, name = ar.name) { messenger.show(it) } },
        onShuffle = { vm.playCatalogue(shuffle = true, name = ar.name) { messenger.show(it) } },
        onMix = {
            scope.launch {
                val songs = runCatching { container.library.instantMix(ar.id) }.getOrDefault(emptyList())
                if (songs.isEmpty()) messenger.show("No hay canciones para la mezcla de ${ar.name}")
                else {
                    // No message: the music starting says it (Rubén, 3-nov).
                    container.player.play(songs, 0, PlaybackContext(ContextType.MIX, ar.id, "Mezcla de ${ar.name}"))
                }
            }
        },
        onSong = { i -> container.player.play(allSongs, i, PlaybackContext(ContextType.ARTIST, ar.id, ar.name), keepShuffle = true) },
        onAlbum = { navigator.openAlbum(it.id) },
        menu = menu,
        contentPadding = contentPadding,
        artistId = ar.id,
    )
    }
    }
}

/**
 * «Editar orden y canciones» in style Material (Jorge's list of 8-nov; Galaxy has had it since
 * 16-oct): the playlist's own order, each song with ⊖ to take it out and its handle (☰) to drag
 * it to its place; the changes are saved in Jellyfin as they are made. «Listo» or back ends it.
 */
@Composable
private fun MaterialPlaylistEditor(songs: List<Song>, vm: PlaylistViewModel, contentPadding: PaddingValues, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val messenger = LocalMessenger.current
    androidx.activity.compose.BackHandler(onBack = onDone)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val reorder = com.rubengb.kalena.ui.components.rememberListReorder(
        listState,
        onMove = { from, to -> vm.arrange(from, to) },
        onEnd = { vm.saveOrder { messenger.show(it) } },
        canMoveOver = { it is String && it.startsWith(com.rubengb.kalena.ui.playlist.ROW_PREFIX) },
    )
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxSize().background(scheme.surface)
            .statusBarsPadding(),
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().height(64.dp).padding(start = 8.dp, end = 12.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Terminar", onClick = onDone),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) { MSym("close", tint = scheme.onSurface) }
            androidx.compose.material3.Text(
                "Editar orden y canciones",
                style = MaterialTheme.typography.titleLarge, color = scheme.onSurface,
                maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            com.rubengb.kalena.ui.components.FilledTonalButton(onClick = onDone) { androidx.compose.material3.Text("Listo") }
        }
        androidx.compose.material3.Text(
            "Arrastra ☰ para reordenar y toca ⊖ para quitar.",
            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        ) {
            items(songs.size, key = { i -> com.rubengb.kalena.ui.playlist.rowKey(songs[i]) }) { i ->
                val song = songs[i]
                val key = com.rubengb.kalena.ui.playlist.rowKey(song)
                val dragged = reorder.dragging == key
                androidx.compose.foundation.layout.Row(
                    Modifier
                        .draggedRow(reorder, key)
                        .fillMaxWidth()
                        .background(if (dragged) scheme.surfaceContainerHigh else scheme.surface)
                        // A screen reader moves it one place up or down (Galaxy's, 3.3.0).
                        .semantics {
                            customActions = listOfNotNull(
                                androidx.compose.ui.semantics.CustomAccessibilityAction("Subir") { vm.move(i, i - 1) { messenger.show(it) }; true }.takeIf { i > 0 },
                                androidx.compose.ui.semantics.CustomAccessibilityAction("Bajar") { vm.move(i, i + 1) { messenger.show(it) }; true }.takeIf { i < songs.lastIndex },
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(48.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Quitar ${song.title}") { vm.remove(song) { messenger.show(it) } },
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { MSym("do_not_disturb_on", fill = true, tint = scheme.error) }
                    com.rubengb.kalena.ui.components.Artwork(
                        song.artwork, contentDescription = null, modifier = Modifier.size(48.dp),
                        size = com.rubengb.kalena.ui.components.ArtSize.SMALL, shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                    )
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        androidx.compose.material3.Text(song.title, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        androidx.compose.material3.Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Box(
                        Modifier.size(48.dp).reorderHandle(reorder, key),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) { MSym("drag_handle", tint = scheme.onSurfaceVariant) }
                }
            }
        }
    }
}


/**
 * The logo on Material's artist page: Apple Music's (Rubén, 13-nov, 13:13: «no quiero los que use
 * Jellyfin»); Jellyfin's only when [jellyfinIsApples] (the one Kalena saved there from Apple: the
 * same picture, at once while Apple's comes); else none, and the name shows.
 */
internal fun materialArtistLogo(look: com.rubengb.kalena.data.artwork.ArtistLook?, artist: com.rubengb.kalena.domain.model.Artist, jellyfinIsApples: Boolean): String? =
    look?.logo?.url(1200, png = true)
        ?: artist.logo?.takeIf { jellyfinIsApples }?.let { com.rubengb.kalena.data.jellyfin.JellyfinUrls.image(it.itemId, it.tag, 1200, it.type) }

/**
 * Where the artist page's colour comes from, the same on phone and tablet (Rubén, 15-dic: Lola
 * Indigo grey on the phone, olive on the tablet): Apple's phone picture (its moving one, else the
 * still one), whose colour is the one Apple Music's own page has, whenever an Apple picture is on
 * top; the tablet's wide one only when Apple has no phone picture.
 */
private fun pageColourArt(look: com.rubengb.kalena.data.artwork.ArtistLook?): com.rubengb.kalena.data.artwork.AppleArt? =
    look?.squareVideo?.preview?.takeIf { it.bgColor != null } ?: look?.header?.takeIf { it.bgColor != null }

/** The wide picture of an artist's header: the video's first frame, else Apple's wide one (tablet). */
internal fun wideArt(look: com.rubengb.kalena.data.artwork.ArtistLook?, tablet: Boolean, phoneVideo: Boolean): com.rubengb.kalena.data.artwork.AppleArt? =
    com.rubengb.kalena.ui.artist.heroVideo(look, tablet, phoneVideo)?.preview
        ?: if (tablet) (look?.wide ?: look?.header)?.takeIf { it.width >= it.height * 1.5f } else null
