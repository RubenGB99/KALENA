package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
        if (songs.isNotEmpty()) MenuEntry("playlist_add", "Añadir a una playlist") { addAll = true } else null,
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
    val (menu, sheets) = rememberPageMenu(
        "album", a.id, a.title, a.artistLine, a.artwork, null, d.songs, OfflineCollection.Type.ALBUM,
        extra = listOfNotNull(
            MenuEntry("favorite", if (fav) "Quitar de favoritos" else "Añadir a favoritos", checked = fav) { toggleFav(a.id, fav) },
            a.artists.firstOrNull { it.id != null }?.let { ar -> MenuEntry("person", "Ir al artista") { navigator.openArtist(ar.id!!) } },
        ),
    )
    sheets()
    val ctx = PlaybackContext(ContextType.ALBUM, a.id, a.title)
    MaterialCollectionPage(
        title = a.title,
        who = a.artistLine,
        meta = listOfNotNull("Álbum", a.year?.toString(), "${d.songs.size} ${if (d.songs.size == 1) "canción" else "canciones"}").joinToString(" · "),
        cover = a.artwork, localCover = null, songs = d.songs,
        onBack = navigator::back,
        onPlay = { i -> container.player.play(d.songs, i, ctx) },
        onShuffle = { if (d.songs.isNotEmpty()) container.player.play(d.songs, d.songs.indices.random(), ctx) },
        onWho = a.artists.firstOrNull { it.id != null }?.let { ar -> { navigator.openArtist(ar.id!!) } },
        menu = menu,
        contentPadding = contentPadding,
        onAlbumPage = true,
    )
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
    val (menu, sheets) = rememberPageMenu("playlist", p.id, p.name, null, p.artwork, p.localCoverPath, d.songs, OfflineCollection.Type.PLAYLIST)
    sheets()
    val ctx = PlaybackContext(ContextType.PLAYLIST, p.id, p.name)
    MaterialCollectionPage(
        title = p.name,
        who = "Playlist",
        // Who already says «Playlist»: what it is says how many and how long (Rubén, 3-nov: twice
        // «Playlist» under the title).
        meta = collectionMeta(d.songs),
        cover = p.artwork, localCover = p.localCoverPath, songs = d.songs,
        onBack = navigator::back,
        onPlay = { i -> container.player.play(d.songs, i, ctx) },
        onShuffle = { if (d.songs.isNotEmpty()) container.player.play(d.songs, d.songs.indices.random(), ctx) },
        onWho = null,
        menu = menu,
        contentPadding = contentPadding,
        removeFromPlaylist = { _, song -> vm.remove(song) { messenger.show(it) } },
        // Inside a playlist every song is in one: no ✓ (as in Galaxy).
        markInPlaylist = false,
        playlistMark = true,
    )
}

/** «Favoritas» in style Material: your favourite songs as a playlist page. */
@Composable
fun MaterialFavoritesScreen(contentPadding: PaddingValues) {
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
    MaterialCollectionPage(
        title = "Favoritas",
        who = "Playlist",
        meta = collectionMeta(list),
        cover = null, localCover = null, songs = list,
        onBack = navigator::back,
        onPlay = { i -> container.player.play(list, i, ctx) },
        onShuffle = { if (list.isNotEmpty()) container.player.play(list, list.indices.random(), ctx) },
        onWho = null,
        menu = emptyList(),
        contentPadding = contentPadding,
        favoritesCover = true,
    )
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
    val (menu, sheets) = rememberPageMenu("artist", ar.id, ar.name, null, ar.artwork, null, emptyList(), null)
    sheets()
    // The artist's video banner (Apple Music): always on a tablet, on a phone with «Vídeo del
    // artista en el móvil» (Ajustes → Diseño → Páginas de artista).
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val wantsVideo = tablet || settings.artistVideoPhone
    var look by androidx.compose.runtime.remember(ar.id) { androidx.compose.runtime.mutableStateOf<com.rubengb.kalena.data.artwork.ArtistLook?>(null) }
    // Always, for the logo too (Rubén, 3-nov, «logos de artistas en todos los lados», and 4-nov,
    // «sigo sin los logos»): before, only when a video was wanted, so a phone never had one.
    androidx.compose.runtime.LaunchedEffect(ar.id) {
        look = runCatching {
            container.appleLooks.artist(ar.id, ar.name, (d.albums + d.singlesAndEps).map { it.title }, songs = d.topSongs.map { it.title })
        }.getOrNull()
    }
    MaterialArtistPage(
        video = com.rubengb.kalena.ui.artist.heroVideo(look, tablet, settings.artistVideoPhone),
        logo = com.rubengb.kalena.ui.artist.artistLogoUrl(ar, look),
        name = ar.name,
        // The phone's header is tall: the photo (square) first; the tablet's is a wide band: the
        // background picture (wide) first (as Galaxy's heroJellyfinPicture).
        photo = com.rubengb.kalena.ui.artist.heroJellyfinPicture(ar, LocalLayoutClass.current != LayoutClass.COMPACT),
        face = ar.artwork,
        topSongs = d.topSongs,
        albums = d.albums + d.singlesAndEps,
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
        onSong = { i -> container.player.play(d.topSongs.take(10), i, PlaybackContext(ContextType.ARTIST, ar.id, ar.name)) },
        onAlbum = { navigator.openAlbum(it.id) },
        menu = menu,
        contentPadding = contentPadding,
        artistId = ar.id,
    )
}
