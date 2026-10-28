package com.rubengb.kalena.ui.album

import com.rubengb.kalena.domain.mapper.releaseKind
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.DropdownMenu
import com.rubengb.kalena.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.rubengb.kalena.ui.components.withPages
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.core.formatLongDuration
import com.rubengb.kalena.data.repository.AlbumDetail
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.sync.LibraryEvent
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.AddToPlaylistSheet
import com.rubengb.kalena.ui.components.AlbumCard
import com.rubengb.kalena.ui.components.Carousel
import com.rubengb.kalena.ui.components.DetailHero
import com.rubengb.kalena.ui.components.DetailState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.FavoriteIconButton
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.DetailSkeleton
import com.rubengb.kalena.ui.components.PlayButton
import com.rubengb.kalena.ui.components.SectionHeader
import com.rubengb.kalena.ui.components.ShuffleButton
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.components.loadInto
import com.rubengb.kalena.ui.components.PullToRefresh
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.ui.theme.rememberArtworkColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AlbumViewModel(private val library: LibraryRepository, sync: SyncManager, private val albumId: String) : ViewModel() {
    // A page opened before shows at once, while Jellyfin is asked again (27-oct).
    private val _state = MutableStateFlow(library.keptAlbum(albumId).let { DetailState(it, loading = it == null) })
    val state: StateFlow<DetailState<AlbumDetail>> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch {
            sync.events.collect { event ->
                val ids = (state.value.data?.songs?.map { it.id } ?: emptyList()) + albumId
                val relevant = when (event) {
                    is LibraryEvent.Changed -> (event.updated + event.removed + event.added).any { it in ids } || event.added.isNotEmpty()
                    LibraryEvent.FullRefresh -> true
                    is LibraryEvent.UserData -> false // favourites are applied live through FavoritesStore
                }
                if (relevant) load()
            }
        }
    }

    fun load() {
        job = viewModelScope.loadInto(_state, job) { library.album(albumId) }
    }
}

@Composable
fun AlbumScreen(albumId: String, contentPadding: PaddingValues, showBack: Boolean = true) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val vm: AlbumViewModel = viewModel(key = "album_$albumId") { AlbumViewModel(container.library, container.sync, albumId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var showMixed by remember { mutableStateOf(false) }
    var addAllToPlaylist by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // «Editar álbum» (Rubén, 20-oct): administrators only, as songs.
    val profile by container.users.profile.collectAsStateWithLifecycle()
    var editAlbum by remember { mutableStateOf(false) }
    var editGenre by remember { mutableStateOf(false) }

    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    val detail = state.data
    if (editAlbum && detail != null) {
        com.rubengb.kalena.ui.edit.AlbumEditDialog(detail.album, detail.songs, onDismiss = { editAlbum = false; vm.load() })
    }
    if (editGenre && detail != null) {
        com.rubengb.kalena.ui.search.AlbumGenreSheet(detail.album.id, detail.album.title, onDismiss = { editGenre = false })
    }
    if (showMixed && detail != null) {
        com.rubengb.kalena.ui.components.MixedQualitySheet(detail.songs, detail.songFiles, onDismiss = { showMixed = false })
    }
    if (addAllToPlaylist && detail != null) {
        AddToPlaylistSheet(detail.songs.map { it.id }, onDismiss = { addAllToPlaylist = false })
    }

    when {
        detail == null && state.loading -> DetailSkeleton()
        detail == null -> state.error?.let { ErrorState(it, onRetry = vm::load) }
        else -> {
            val album = detail.album
            val albumPin = com.rubengb.kalena.data.settings.Pin(
                com.rubengb.kalena.data.settings.Pin.Kind.ALBUM, album.id, album.title, album.artistLine.ifBlank { null }, album.artwork,
            )
            com.rubengb.kalena.ui.components.KeepPinFresh(albumPin)
            // The cover as it shows standing still (its «Miniatura» if it has one).
            val ownColors = rememberArtworkColors(album.artwork?.still())
            // As Apple Music shows it (2.17.0): the cover fades into the album's colour, the page too.
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            // «Modo inmersivo» (Rubén, 15-oct): that colour from the cover itself; without it, Apple
            // Music's colour for the album, as before.
            var look by remember(album.id) { mutableStateOf(container.appleLooks.keptAlbum(album.id)) }
            // «Galaxia» (Jorge's note of 14-oct): the cover in its card, glows behind, black below.
            val galaxy = settings.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY
            if (settings.appleLooks && !settings.immersiveMode && !galaxy) {
                androidx.compose.runtime.LaunchedEffect(album.id) {
                    look = container.appleLooks.album(album.id, album.title, album.artists.firstOrNull()?.name ?: album.artistLine)
                }
            }
            // The end of the page as Apple Music's (Rubén, 23-oct): date, ℗ and label from Apple.
            var footer by remember(album.id) { mutableStateOf(container.appleLooks.keptAlbumFooter(album.id)) }
            if (settings.appleLooks && !galaxy) {
                androidx.compose.runtime.LaunchedEffect(album.id) {
                    footer = container.appleLooks.albumFooter(album.id, album.title, album.artists.firstOrNull()?.name ?: album.artistLine)
                }
            }
            val page = when {
                galaxy -> com.rubengb.kalena.ui.theme.GalaxyBlack
                settings.immersiveMode -> com.rubengb.kalena.ui.artist.pageTone(ownColors.tone)
                else -> com.rubengb.kalena.ui.artist.pageTone(look?.cover?.bgColor, ownColors.dominant)
            }
            val colors = if (settings.appleLooks) ownColors.copy(dominant = page, dark = page) else ownColors
            val albumFavorite = rememberIsFavorite(album.id, album.isFavorite)
            val context = PlaybackContext(ContextType.ALBUM, album.id, album.title)
            var pickArtists by remember { mutableStateOf(false) }
            if (pickArtists) {
                com.rubengb.kalena.ui.components.ArtistPickerSheet(
                    album.artists,
                    onPick = { id -> pickArtists = false; navigator.openArtist(id) },
                    onDismiss = { pickArtists = false },
                )
            }
            val withPages = album.artists.withPages()
            // Phones: the cover across the page as Apple Music's album page (2.17.3).
            val appleHero = !galaxy && settings.appleLooks && com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
            // As Apple Music since iOS 26.4 (Rubén, 27-oct): the cover centred on the page's colour;
            // an animated one still across the page, as Apple's moving covers.
            val movingCover = album.artwork?.let { com.rubengb.kalena.domain.model.AnimatedPrimaries.isAnimated(it) } == true
            val centeredHero = appleHero && !movingCover
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
            // Pull down to read the page again from Jellyfin (Jorge's note of 19-oct, point 1).
            PullToRefresh(onRefresh = vm::load, refreshedWith = detail) {
                LazyColumn(
                    Modifier.fillMaxSize().then(
                        if (galaxy || settings.appleLooks) Modifier.background(page) else Modifier,
                    ),
                    state = listState,
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
                ) {
                    item(key = "hero") {
                        DetailHero(
                            artwork = album.artwork,
                            colors = colors,
                            fadeTo = if (galaxy || settings.appleLooks) page else com.rubengb.kalena.ui.theme.Sonora.colors.background,
                            title = album.title,
                            titleFont = galaxy,
                            subtitle = album.artistLine,
                            meta = listOfNotNull(
                                // The same rule as the artist's «Álbumes» / «Singles y EPs».
                                when (album.releaseKind()) {
                                    com.rubengb.kalena.domain.model.ReleaseKind.SINGLE -> "Single"
                                    com.rubengb.kalena.domain.model.ReleaseKind.EP -> "EP"
                                    com.rubengb.kalena.domain.model.ReleaseKind.ALBUM -> "Álbum"
                                },
                                album.year?.toString(),
                                com.rubengb.kalena.core.pluralEs(detail.songs.size, "canción", "canciones"),
                                album.durationMs?.let { formatLongDuration(it) },
                            ).joinToString(" · "),
                            onBack = if (showBack) navigator::back else null,
                            // Several artists: choose which one (as in Spotify).
                            onSubtitleClick = when {
                                withPages.size > 1 -> { { pickArtists = true } }
                                withPages.size == 1 -> { { navigator.openArtist(withPages.first().id!!) } }
                                else -> null
                            },
                            placeholderIcon = Icons.Rounded.Album,
                            animateCover = true,
                            fullBleed = appleHero && movingCover,
                            centered = centeredHero,
                            galaxy = galaxy,
                            description = album.overview.takeIf { appleHero },
                            badges = {
                                // The same quality tag as in the player (Rubén, 15-oct): one song stands for
                                // an album whose songs are all alike; otherwise what they have in common.
                                detail.quality?.let { q ->
                                    if (q.file != null) {
                                        com.rubengb.kalena.ui.components.QualityTag(q.file, null)
                                    } else {
                                        // Songs of different quality: «Calidad mixta»; tapping it shows each
                                        // song's (Rubén, 15-oct).
                                        com.rubengb.kalena.ui.components.QualityPill(
                                            com.rubengb.kalena.ui.components.TagLead.Symbol(androidx.compose.material.icons.Icons.Rounded.Layers),
                                            "Calidad mixta",
                                            onClick = { showMixed = true },
                                        )
                                    }
                                }
                                // Some songs in Atmos (not all, or the tag above is already its logo): its logo too.
                                if (detail.quality?.atmos == true && detail.quality.label != com.rubengb.kalena.domain.model.AudioQualityFormatter.DOLBY_ATMOS) {
                                    com.rubengb.kalena.ui.components.AtmosTag()
                                }
                                com.rubengb.kalena.ui.components.OfflineBadge(detail.songs.map { it.id }, album.id)
                            },
                            topActions = {
                                // Apple Music's page: the heart goes beside «Reproducir».
                                if (!appleHero) {
                                    FavoriteIconButton(albumFavorite, onToggle = { toggleFavorite(album.id, albumFavorite) })
                                    Spacer(Modifier.width(8.dp))
                                }
                                androidx.compose.foundation.layout.Box {
                                IconButton(onClick = { menu = true }, modifier = Modifier.glass(androidx.compose.foundation.shape.CircleShape, strength = 0.8f)) {
                                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "Más opciones del álbum", tint = Color.White)
                                }
                                val albumCollection = com.rubengb.kalena.offline.OfflineCollection(
                                    id = album.id,
                                    type = com.rubengb.kalena.offline.OfflineCollection.Type.ALBUM,
                                    title = album.title,
                                    subtitle = album.artistLine,
                                    artwork = album.artwork,
                                )
                                // Inmersivo's panel (Rubén, 27-oct): favourite, download and pin on top, as Apple
                                // Music's Favorite · Add · Share; playing next goes with the queue, as its Play Next.
                                val albumQuick = listOfNotNull(
                                    if (Sonora.visual.favorites) com.rubengb.kalena.ui.components.MenuQuick(
                                        "Favorito",
                                        if (albumFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        rowLabel = if (albumFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                                    ) { toggleFavorite(album.id, albumFavorite); menu = false } else null,
                                    com.rubengb.kalena.ui.components.rememberOfflineQuick(albumCollection, detail.songs) { menu = false },
                                    com.rubengb.kalena.ui.components.rememberPinQuick(albumPin) { menu = false },
                                )
                                com.rubengb.kalena.ui.components.KalenaMenu(expanded = menu, onDismissRequest = { menu = false }, header = com.rubengb.kalena.ui.components.SheetHeader.Picture(album.artwork, album.title, album.artistLine), quick = albumQuick) {
                                    if (com.rubengb.kalena.ui.components.isMenuPanel) {
                                        DropdownMenuItem(
                                            text = { Text("Añadir a una playlist") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                                            onClick = { addAllToPlaylist = true; menu = false },
                                        )
                                        com.rubengb.kalena.ui.components.KalenaMenuDivider()
                                        DropdownMenuItem(
                                            text = { Text("Reproducir a continuación") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                                            onClick = { container.player.playNext(detail.songs, context); menu = false },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Añadir a la cola") },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
                                            onClick = { container.player.addToQueue(detail.songs, context); menu = false },
                                        )
                                        // Its genre in Buscar, chosen by hand (Rubén, 28-oct).
                                        com.rubengb.kalena.ui.components.KalenaMenuDivider()
                                        DropdownMenuItem(
                                            text = { Text("Género") },
                                            leadingIcon = { Icon(Icons.Rounded.Sell, null) },
                                            onClick = { editGenre = true; menu = false },
                                        )
                                        if (profile?.isAdministrator == true) {
                                            com.rubengb.kalena.ui.components.KalenaMenuDivider()
                                            DropdownMenuItem(
                                                text = { Text("Editar álbum") },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                                onClick = { editAlbum = true; menu = false },
                                            )
                                        }
                                        return@KalenaMenu
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Añadir a la cola") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                                        onClick = { container.player.addToQueue(detail.songs, context); menu = false },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Reproducir a continuación") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null) },
                                        onClick = { container.player.playNext(detail.songs, context); menu = false },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Añadir a una playlist") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                                        onClick = { addAllToPlaylist = true; menu = false },
                                    )
                                    if (profile?.isAdministrator == true) DropdownMenuItem(
                                        text = { Text("Editar álbum") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                                        onClick = { editAlbum = true; menu = false },
                                    )
                                    com.rubengb.kalena.ui.components.OfflineCollectionMenuItem(
                                        albumCollection,
                                        detail.songs,
                                    ) { menu = false }
                                    com.rubengb.kalena.ui.components.PinMenuItem(albumPin) { menu = false }
                                }
                            }
                            },
                        ) {
                            if (appleHero) {
                                // As Apple Music: shuffle round on the left, «Reproducir» in the middle, the heart on the right.
                                val d = com.rubengb.kalena.ui.theme.ImmersiveDetail
                                val round = if (centeredHero) d.ROUND else 52.dp
                                com.rubengb.kalena.ui.components.RoundAction(
                                    Icons.Rounded.Shuffle,
                                    "Aleatorio",
                                    onClick = { container.player.play(detail.songs, 0, context, shuffle = true) },
                                    enabled = detail.songs.isNotEmpty(),
                                    size = round,
                                )
                                PlayButton(
                                    onClick = { container.player.play(detail.songs, 0, context) },
                                    enabled = detail.songs.isNotEmpty(),
                                    modifier = if (centeredHero) Modifier.size(d.PLAY_WIDTH, d.PLAY_HEIGHT) else Modifier.widthIn(min = 168.dp),
                                )
                                if (Sonora.visual.favorites) {
                                    FavoriteIconButton(albumFavorite, onToggle = { toggleFavorite(album.id, albumFavorite) }, modifier = Modifier.size(round))
                                } else {
                                    Spacer(Modifier.size(round))
                                }
                            } else {
                                PlayButton(onClick = { container.player.play(detail.songs, 0, context) }, enabled = detail.songs.isNotEmpty())
                                ShuffleButton(onClick = { container.player.play(detail.songs, 0, context, shuffle = true) }, enabled = detail.songs.isNotEmpty())
                            }
                        }
                    }
                    state.error?.let { err ->
                        item(key = "stale") {
                            Text(
                                "Mostrando datos guardados: ${err.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Sonora.colors.textTertiary,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                        }
                    }
                    val multiDisc = detail.discCount > 1
                    var lastDisc: Int? = null
                    detail.songs.forEachIndexed { index, song ->
                        if (multiDisc && song.discNumber != lastDisc) {
                            lastDisc = song.discNumber
                            item(key = "disc_${song.discNumber}_$index") {
                                Text(
                                    "Disco ${song.discNumber ?: 1}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Sonora.colors.textSecondary,
                                    modifier = Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp),
                                )
                            }
                        }
                        item(key = "song_${song.id}") {
                            val fav = favorites[song.id] ?: song.isFavorite
                            SongRow(
                                song = song,
                                onClick = { container.player.play(detail.songs, index, context) },
                                onMore = { sheetSong = song },
                                isCurrent = player.current?.id == song.id,
                                isPlaying = player.isPlaying,
                                isFavorite = fav,
                                showArtwork = false,
                                leadingNumber = song.trackNumber ?: (index + 1),
                                subtitle = if (song.artistLine != album.artistLine) song.artistLine else album.artistLine,
                                onQueue = { container.player.addToQueue(listOf(song)) },
                                onToggleFavorite = { toggleFavorite(song.id, fav) },
                                background = if (galaxy || settings.appleLooks) page else com.rubengb.kalena.ui.theme.Sonora.colors.background,
                            )
                        }
                    }
                    // Galaxy is not changed without Jorge.
                    if (!galaxy && detail.songs.isNotEmpty()) {
                        item(key = "footer") {
                            AlbumFooterInfo(
                                date = albumDateText(album.releaseDate, footer?.releaseDate, album.year),
                                songs = detail.songs.size,
                                durationMs = detail.songs.sumOf { it.durationMs },
                                copyright = footer?.copyright,
                                label = footer?.label,
                            )
                        }
                    }
                    detail.quality?.detail?.let { note ->
                        item(key = "quality_note") {
                            Text(note, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textTertiary, modifier = Modifier.padding(20.dp))
                        }
                    }
                    if (!album.overview.isNullOrBlank() && !appleHero) {
                        item(key = "overview") {
                            Column(Modifier.padding(20.dp)) {
                                Text("Información", style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary)
                                Spacer(Modifier.height(6.dp))
                                Text(album.overview, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary)
                            }
                        }
                    }
                    if (detail.moreFromArtist.isNotEmpty()) {
                        item(key = "more") {
                            Column {
                                SectionHeader("Más de ${album.artistLine}")
                                Carousel(detail.moreFromArtist, key = { it.id }) { AlbumCard(it, onClick = { navigator.openAlbum(it.id) }) }
                            }
                        }
                    }
                }
            }
            // Scrolled past the cover: a bar in the page's colour with the album's name (as Apple Music).
            if (appleHero) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val collapsed by remember {
                    androidx.compose.runtime.derivedStateOf {
                        listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > with(density) { 380.dp.toPx() }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = collapsed,
                    enter = androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.fadeOut(),
                ) {
                    androidx.compose.foundation.layout.Row(
                        Modifier.fillMaxWidth().background(page).statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        if (showBack) {
                            IconButton(onClick = navigator::back) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás", tint = Color.White)
                            }
                        } else {
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(
                            album.title,
                            style = if (galaxy) com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.titleMedium, album.title) else MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        )
                    }
                }
            }
            }
        }
    }
}

/**
 * The end of an album as Apple Music's (Rubén, 23-oct): the day it came out, how many songs and
 * how long, its ℗ line and, under «DISCOGRÁFICA», its record label.
 */
@Composable
private fun AlbumFooterInfo(date: String?, songs: Int, durationMs: Long, copyright: String?, label: String?) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) {
        val style = MaterialTheme.typography.bodyMedium
        val color = Sonora.colors.textSecondary
        date?.let { Text(it, style = style, color = color) }
        Text("${com.rubengb.kalena.core.pluralEs(songs, "canción", "canciones")}, ${albumLengthText(durationMs)}", style = style, color = color)
        copyright?.let { Text(it, style = style, color = color) }
        if (label != null) {
            Spacer(Modifier.height(16.dp))
            Text("DISCOGRÁFICA", style = MaterialTheme.typography.labelMedium, color = Sonora.colors.textTertiary)
            Spacer(Modifier.height(2.dp))
            Text(label, style = style, color = color)
        }
    }
}

/** «21 de enero de 2011»: Jellyfin's day, else Apple's, else only the year. */
internal fun albumDateText(jellyfin: String?, apple: String?, year: Int?): String? {
    fun day(iso: String?): java.time.LocalDate? = iso?.takeIf { it.length >= 10 }?.let { runCatching { java.time.LocalDate.parse(it.substring(0, 10)) }.getOrNull() }
    // A date Jellyfin made up from the year alone (1 January) gives way to Apple's real day.
    val own = day(jellyfin)?.takeIf { !(it.monthValue == 1 && it.dayOfMonth == 1) }
    val appleDay = day(apple)?.takeIf { year == null || it.year == year }
    val d = own ?: appleDay ?: day(jellyfin)
    return d?.format(java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", java.util.Locale("es", "ES")))
        ?: year?.toString()
}

/** «51 minutos», «1 hora y 5 minutos» (as Apple Music). */
internal fun albumLengthText(ms: Long): String {
    val minutes = ((ms + 30_000) / 60_000).toInt()
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> com.rubengb.kalena.core.pluralEs(m, "minuto", "minutos")
        m == 0 -> com.rubengb.kalena.core.pluralEs(h, "hora", "horas")
        else -> "${com.rubengb.kalena.core.pluralEs(h, "hora", "horas")} y ${com.rubengb.kalena.core.pluralEs(m, "minuto", "minutos")}"
    }
}
