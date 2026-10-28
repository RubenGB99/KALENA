package com.rubengb.kalena.ui.search

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.artwork.AppleGenres
import com.rubengb.kalena.data.artwork.GenreShelf
import com.rubengb.kalena.data.repository.SearchResults
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.IconButton
import com.rubengb.kalena.ui.components.ListSkeleton
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.library.GlassActionIcon
import com.rubengb.kalena.ui.library.GlassActions
import com.rubengb.kalena.ui.library.GlassPills
import com.rubengb.kalena.ui.library.GridAlbum
import com.rubengb.kalena.ui.library.ImmersiveBackButton
import com.rubengb.kalena.ui.library.LargeTitleHeader
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest
import com.rubengb.kalena.ui.theme.ImmersiveHome
import com.rubengb.kalena.ui.theme.ImmersiveLibrary
import com.rubengb.kalena.ui.theme.ImmersiveSearch
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/** What the results show: everything, or one kind (Buscar's pills). */
enum class ResultKind(val label: String) { ALL("Todo"), SONGS("Canciones"), ALBUMS("Álbumes"), ARTISTS("Artistas"), PLAYLISTS("Playlists") }

/**
 * Inmersivo's Buscar (design A, Rubén 27-oct, as Apple Music on iOS 26): the large title and the
 * genres of the library as cards (their genres from Apple Music, [AppleGenres]); typing, the
 * results, filtered with pills. On the phone the field is the tab bar ([SearchModeBar]); on
 * tablets it is under the title.
 */
@Composable
fun ImmersiveSearchScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val bar = LocalSearchBar.current ?: remember { SearchBarState() }
    val fieldInBar = com.rubengb.kalena.ui.player.LocalMiniStyle.current == com.rubengb.kalena.ui.player.MiniStyle.PHONE
    val vm: SearchViewModel = viewModel { SearchViewModel(container.library) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(bar.query) { vm.onQuery(bar.query) }
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        container.appleGenres.load()
        com.rubengb.kalena.data.artwork.AppleGenresWorker.start(context)
    }
    // While typing, the list ends over the keyboard and the field (the field rises with it).
    val ime = with(LocalDensity.current) { WindowInsets.ime.getBottom(this).toDp() }
    val bottom = contentPadding.calculateBottomPadding() + if (fieldInBar) ime else 0.dp
    val typing = bar.query.trim().length >= 2
    Column(Modifier.fillMaxSize()) {
        if (!fieldInBar) {
            LargeTitleHeader("Buscar")
            SearchFieldPill(bar, Modifier.padding(horizontal = ImmersiveHome.MARGIN).padding(top = 8.dp).height(ImmersiveSearch.BAR_HEIGHT))
        }
        if (typing) {
            Results(state, vm, bottom, topInset = fieldInBar)
        } else {
            GenreCards(bottom, showTitle = fieldInBar, onGenre = { navigator.openGenre(it) })
        }
    }
}

@Composable
private fun GenreCards(bottom: Dp, showTitle: Boolean, onGenre: (String) -> Unit) {
    val container = LocalAppContainer.current
    val index by container.appleGenres.index.collectAsStateWithLifecycle()
    val progress by container.appleGenres.progress.collectAsStateWithLifecycle()
    val shelves = remember(index) { index?.let { AppleGenres.shelves(it) }.orEmpty() }
    // Each card shows one of its albums: the first of each genre, in one question to Jellyfin.
    val covers by produceState<Map<String, Album>>(emptyMap(), shelves.map { it.genre }) {
        value = runCatching { container.library.albumsByIds(shelves.mapNotNull { it.albumIds.firstOrNull() }) }
            .getOrDefault(emptyList()).associateBy { it.id }
    }
    val list = rememberLazyListState()
    ScrollToTopOnRequest { list.animateScrollToItem(0) }
    GenreGrid(shelves, covers, progress.done, progress.total, bottom, showTitle, onGenre, list)
}

/** What [GenreCards] draws, from its data (also for the render tests). */
@Composable
internal fun GenreGrid(
    shelves: List<GenreShelf>,
    covers: Map<String, Album>,
    done: Int,
    total: Int,
    bottom: Dp,
    showTitle: Boolean,
    onGenre: (String) -> Unit,
    list: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ImmersiveLibrary.columns(maxWidth, ImmersiveSearch.CARD_MIN, ImmersiveSearch.CARD_GAP, least = 2)
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
            if (showTitle) item(key = "title") { LargeTitleHeader("Buscar") }
            item(key = "gap") { Spacer(Modifier.height(ImmersiveSearch.TITLE_TO_CARDS - TITLE_BELOW_CAPS_LARGE)) }
            if (shelves.isEmpty()) {
                item(key = "waiting") { Preparing(done, total) }
            }
            shelves.chunked(columns).forEachIndexed { row, line ->
                item(key = "row_" + line.first().genre) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ImmersiveHome.MARGIN)
                            .padding(top = if (row == 0) 0.dp else ImmersiveSearch.CARD_ROW_GAP)
                            .animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(ImmersiveSearch.CARD_GAP),
                    ) {
                        line.forEach { shelf ->
                            GenreCard(shelf, covers[shelf.albumIds.firstOrNull()]?.artwork, onClick = { onGenre(shelf.genre) }, modifier = Modifier.weight(1f))
                        }
                        repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** The large title's line ends 10 dp under its capitals (measured in LibraryRenderTest). */
private val TITLE_BELOW_CAPS_LARGE = 10.dp

/** While the genres are being found for the first time: what is going on, and how far. */
@Composable
private fun Preparing(done: Int, total: Int) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ImmersiveHome.MARGIN, vertical = 24.dp)) {
        Text("Ordenando tu música por géneros", style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            "Kalena busca el género de cada álbum en Apple Music (solo envía nombres). La primera vez tarda unos minutos; " +
                "mientras, puedes buscar con el campo." + if (total > 0) " Van $done de $total artistas." else "",
            style = MaterialTheme.typography.bodyMedium,
            color = Sonora.colors.textSecondary,
        )
    }
}

/** A genre's card: its colour, one of its covers leaning on the right and its name, as Apple's. */
@Composable
private fun GenreCard(shelf: GenreShelf, cover: ArtworkRef?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val base = genreColor(shelf.genre)
    BoxWithConstraints(
        modifier
            .aspectRatio(1f / ImmersiveSearch.CARD_RATIO)
            .clip(RoundedCornerShape(ImmersiveSearch.CARD_RADIUS))
            .background(base)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = shelf.genre },
    ) {
        val side = maxHeight * 0.94f
        Artwork(
            cover,
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = side * 0.18f, y = maxHeight * 0.1f)
                .rotate(COVER_TILT)
                .size(side)
                .shadow(10.dp, RoundedCornerShape(8.dp)),
            size = ArtSize.SMALL,
            shape = RoundedCornerShape(8.dp),
        )
        // The card's colour runs over the cover's left part, so the name always reads on it.
        Box(
            Modifier.matchParentSize().background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to base, 0.42f to base.copy(alpha = 0.92f), 0.78f to base.copy(alpha = 0f),
                ),
            ),
        )
        Text(
            shelf.genre,
            color = Color.White,
            fontSize = ImmersiveSearch.CARD_TEXT,
            lineHeight = ImmersiveSearch.CARD_TEXT * 1.15f,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = ImmersiveSearch.CARD_TEXT_START, end = ImmersiveSearch.CARD_TEXT_START, bottom = ImmersiveSearch.CARD_TEXT_BOTTOM - CARD_TEXT_BELOW_CAPS),
        )
    }
}

/** A 17 sp bold line ends ≈ 4.4 dp under its capitals (Figtree, 1.15 line height). */
private val CARD_TEXT_BELOW_CAPS = 4.4.dp
private const val COVER_TILT = 12f

/**
 * Each genre's own colour, always the same for the same name: deep tones that white text reads on
 * (at least 4.5:1), in the spirit of Apple's cards.
 */
internal fun genreColor(genre: String): Color {
    val palette = GENRE_PALETTE
    val i = Math.floorMod(genre.lowercase().hashCode(), palette.size)
    return palette[i]
}

private val GENRE_PALETTE = listOf(
    Color(0xFFB0365F), Color(0xFF8A3A2E), Color(0xFF2F6B5A), Color(0xFF3B3F8C), Color(0xFF6E5420),
    Color(0xFF9C2F2F), Color(0xFF2F5E7E), Color(0xFF2B6463), Color(0xFF6E2C80), Color(0xFF5E5233),
    Color(0xFF7A3B6E), Color(0xFF3F5E2A),
)

@Composable
private fun Results(state: SearchUiState, vm: SearchViewModel, bottom: Dp, topInset: Boolean) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    var kind by rememberSaveable { mutableStateOf(ResultKind.ALL) }
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    val results = state.results
    Column(Modifier.fillMaxSize()) {
        GlassPills(
            ResultKind.entries, kind, label = { it.label }, onSelect = { kind = it },
            modifier = Modifier.then(if (topInset) Modifier.statusBarsPadding() else Modifier).padding(top = 10.dp, bottom = 6.dp),
        )
        when {
            state.loading && results == null -> ListSkeleton()
            state.error != null && results == null -> ErrorState(state.error, onRetry = vm::retry)
            results == null -> Unit
            results.isEmpty -> EmptyState("Sin resultados", "No hay nada que coincida con «${results.query}».")
            else -> {
                val rows = remember(results, kind) { resultRows(results, kind) }
                val play = { song: Song ->
                    val songs = results.songs
                    container.player.play(songs, songs.indexOf(song).coerceAtLeast(0), PlaybackContext(ContextType.SEARCH, title = "Búsqueda: ${results.query}"))
                }
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
                    if (kind == ResultKind.ALL) item(key = "best") {
                        Text(
                            "Mejores resultados",
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = ImmersiveHome.SECTION_TITLE, fontWeight = FontWeight.Bold),
                            color = Sonora.colors.textPrimary,
                            modifier = Modifier.padding(horizontal = ImmersiveHome.MARGIN, vertical = 8.dp),
                        )
                    }
                    if (rows.isEmpty()) item(key = "none") { EmptyState("Sin ${kind.label.lowercase()}", "Nada de eso coincide con «${results.query}».") }
                    itemsIndexed(rows, key = { _, r -> r.key }) { _, row ->
                        ResultRow(
                            row,
                            onClick = {
                                when (row) {
                                    is ResultItem.SongItem -> play(row.song)
                                    is ResultItem.AlbumItem -> navigator.openAlbum(row.album.id)
                                    is ResultItem.ArtistItem -> navigator.openArtist(row.id)
                                    is ResultItem.PlaylistItem -> navigator.openPlaylist(row.id)
                                }
                            },
                            onMore = (row as? ResultItem.SongItem)?.let { s -> { sheetSong = s.song } },
                        )
                    }
                }
            }
        }
    }
}

/** One result, of any kind. */
sealed interface ResultItem {
    val key: String
    data class SongItem(val song: Song) : ResultItem { override val key = "s" + song.id }
    data class AlbumItem(val album: Album) : ResultItem { override val key = "a" + album.id }
    data class ArtistItem(val id: String, val name: String, val artwork: ArtworkRef?) : ResultItem { override val key = "r$id" }
    data class PlaylistItem(val id: String, val name: String, val artwork: ArtworkRef?, val songs: Int?) : ResultItem { override val key = "p$id" }
}

/**
 * The rows for [kind]. «Todo» as Apple's top results: the best artist, five songs, five albums,
 * then more artists and the playlists; each kind on its own shows all its results.
 */
fun resultRows(results: SearchResults, kind: ResultKind): List<ResultItem> {
    val songs = results.songs.map { ResultItem.SongItem(it) }
    val albums = results.albums.map { ResultItem.AlbumItem(it) }
    val artists = results.artists.map { ResultItem.ArtistItem(it.id, it.name, it.artwork) }
    val playlists = results.playlists.map { ResultItem.PlaylistItem(it.id, it.name, it.artwork, it.songCount) }
    return when (kind) {
        ResultKind.ALL -> artists.take(1) + songs.take(5) + albums.take(5) + artists.drop(1).take(3) + playlists.take(3)
        ResultKind.SONGS -> songs
        ResultKind.ALBUMS -> albums
        ResultKind.ARTISTS -> artists
        ResultKind.PLAYLISTS -> playlists
    }
}

@Composable
private fun ResultRow(item: ResultItem, onClick: () -> Unit, onMore: (() -> Unit)?) {
    val colors = Sonora.colors
    val (art, title, subtitle) = when (item) {
        is ResultItem.SongItem -> Triple(item.song.artwork, item.song.title, "Canción · " + item.song.artistLine)
        is ResultItem.AlbumItem -> Triple(item.album.artwork, item.album.title, listOfNotNull("Álbum", item.album.artistLine.ifBlank { null }, item.album.year?.toString()).joinToString(" · "))
        is ResultItem.ArtistItem -> Triple(item.artwork, item.name, "Artista")
        is ResultItem.PlaylistItem -> Triple(item.artwork, item.name, listOfNotNull("Playlist", item.songs?.let { com.rubengb.kalena.core.pluralEs(it, "canción", "canciones") }).joinToString(" · "))
    }
    val round = item is ResultItem.ArtistItem
    val placeholder: ImageVector = when (item) {
        is ResultItem.SongItem -> Icons.Rounded.MusicNote
        is ResultItem.AlbumItem -> Icons.Rounded.Album
        is ResultItem.ArtistItem -> Icons.Rounded.Mic
        is ResultItem.PlaylistItem -> Icons.AutoMirrored.Rounded.QueueMusic
    }
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onMore)
            .padding(horizontal = ImmersiveHome.MARGIN, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            art,
            contentDescription = null,
            modifier = Modifier.size(ImmersiveSearch.ROW_ART),
            size = ArtSize.SMALL,
            shape = if (round) CircleShape else RoundedCornerShape(6.dp),
            placeholderIcon = placeholder,
            monogram = if (round) title else null,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onMore != null) {
            IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreHoriz, contentDescription = "Más opciones", tint = colors.textSecondary) }
        }
    }
}

/**
 * A genre of Buscar: its albums (their genre from Apple Music), with a button to play them
 * shuffled. The title is the genre's name.
 */
/** The last albums shown of each genre, while the app is open. */
private val GenreAlbumsCache = java.util.concurrent.ConcurrentHashMap<String, List<Album>>()

@Composable
fun GenreScreen(genre: String, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val index by container.appleGenres.index.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { container.appleGenres.load() }
    val ids = remember(index, genre) { index?.let { AppleGenres.shelves(it, minAlbums = 1) }?.firstOrNull { it.genre == genre }?.albumIds.orEmpty() }
    // Shown at once coming back from an album (kept in memory): with the list empty for a moment it
    // came back at its top, and the album went back into nothing (Rubén's video of 27-oct).
    val albums by produceState(GenreAlbumsCache[genre], ids) {
        runCatching { container.library.albumsByIds(ids) }.getOrNull()
            ?.sortedWith(compareBy<Album>({ it.artistLine.lowercase() }, { it.year ?: 0 }))
            ?.let { value = it; GenreAlbumsCache[genre] = it }
    }
    val list = rememberLazyListState()
    ScrollToTopOnRequest { list.animateScrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ImmersiveLibrary.columns(maxWidth, ImmersiveLibrary.RECENT_MIN, ImmersiveHome.SHELF_GAP, least = 2)
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
            item(key = "header") {
                LargeTitleHeader(genre, leading = { ImmersiveBackButton(navigator::back) }) {
                    GlassActions {
                        GlassActionIcon(Icons.Rounded.Shuffle, "Reproducir $genre en aleatorio") {
                            scope.launch {
                                val songs = runCatching { container.library.albumsSongsShuffled(ids) }.getOrDefault(emptyList())
                                if (songs.isEmpty()) messenger.show("No se pudo cargar $genre")
                                else container.player.play(songs, 0, PlaybackContext(ContextType.LIBRARY, title = genre))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(ImmersiveSearch.TITLE_TO_CARDS - TITLE_BELOW_CAPS_LARGE))
            }
            val shown = albums
            when {
                shown == null -> item(key = "loading") { ListSkeleton() }
                shown.isEmpty() -> item(key = "empty") { EmptyState("Sin álbumes", "Ya no hay álbumes de $genre en tu biblioteca.") }
                else -> shown.chunked(columns).forEachIndexed { row, line ->
                    item(key = "albums_$row") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ImmersiveHome.MARGIN)
                                .padding(top = if (row == 0) 0.dp else ImmersiveLibrary.PIN_ROW_GAP),
                            horizontalArrangement = Arrangement.spacedBy(ImmersiveHome.SHELF_GAP),
                        ) {
                            line.forEach { album -> GridAlbum(album, onClick = { navigator.openAlbum(album.id) }, modifier = Modifier.weight(1f)) }
                            repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}
