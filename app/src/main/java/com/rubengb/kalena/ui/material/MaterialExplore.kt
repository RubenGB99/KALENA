package com.rubengb.kalena.ui.material

import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.repository.ExploreItem
import com.rubengb.kalena.data.repository.ExplorePage
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.launch

/**
 * A genre's or decade's page (Buscar, Rubén 22-dic): its four covers, its name, «Reproducir mezcla»
 * and «Aleatorio», then what is heard most in it, its albums and its artists. It opens out of its
 * card (CardTransform) and its sections come in one after another once read («que no sea muy tosco
 * al entrar o salir»); the tablet keeps one centred column, as Buscar.
 */
@Composable
fun ExploreScreen(kind: String, id: String, title: String, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val known = (if (kind == "genre") SearchExploreData.genres else SearchExploreData.decades)?.firstOrNull { it.id == id }
    val item = known ?: ExploreItem(kind, id, title, emptyList())
    // A failed read says so, with «Reintentar» (not «no hay música»; review of 3.11.0).
    val vm: ExploreViewModel = androidx.lifecycle.viewmodel.compose.viewModel(key = "explore_page_${kind}_$id") { ExploreViewModel(container.library, kind, id) }
    val read = vm.read
    ExplorePageContent(item, (read as? Outcome.Success)?.value, contentPadding, error = (read as? Outcome.Failure)?.error, onRetry = vm::load)
}

/** What [ExploreScreen] shows, kept while its page is: coming back from an album it was read again and the place was lost (3.12.5). */
class ExploreViewModel(private val library: com.rubengb.kalena.data.repository.LibraryRepository, private val kind: String, private val id: String) : androidx.lifecycle.ViewModel() {
    var read by mutableStateOf<Outcome<ExplorePage>?>(null); private set
    init { load() }
    fun load() {
        read = null
        viewModelScope.launch { read = outcome { library.explorePage(kind, id) } }
    }
}

/** The page itself (also what the captures draw, with a page given). */
@Composable
fun ExplorePageContent(item: ExploreItem, page: ExplorePage?, contentPadding: PaddingValues, error: com.rubengb.kalena.core.AppError? = null, onRetry: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val player by container.player.state.collectAsStateWithLifecycle()
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val scheme = MaterialTheme.colorScheme
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val source = if (item.kind == "genre") MixSource.Genre(item.id) else MixSource.Decade(item.id.toIntOrNull() ?: 2020)
    val context = PlaybackContext(ContextType.MIX, null, item.title)
    // «Reproducir»: the most heard, in order; «Aleatorio»: a mix of the whole genre or decade.
    val play: (Boolean) -> Unit = { shuffle ->
        val ordered = page?.all.orEmpty()
        if (!shuffle && ordered.isNotEmpty()) container.player.play(ordered, 0, context, shuffle = false)
        else scope.launch {
            when (val r = outcome { container.library.mixSongs(source) }) {
                is Outcome.Success -> if (r.value.isEmpty()) messenger.show("No hay canciones de «${item.title}»")
                else container.player.play(r.value, 0, context, shuffle = shuffle)
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
    // The sections come in once: back from an album or artist they are already there.
    var shown by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(page != null) { if (page != null) { kotlinx.coroutines.delay(1000); shown = true } }
    val list = rememberLazyListState()
    val density = LocalDensity.current
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material) {
        // Material (3.14.5; Rubén, 25-dic): as its playlists. Galaxy's stays as it was (its look is Jorge's).
        val count = page?.count?.takeIf { it > 0 } ?: item.count
        MaterialPageTheme(item.covers.firstOrNull()) { MaterialAlbumPage(
            title = item.title, who = if (item.kind == "decade") "Década" else "Género", meta = if (count == 1) "1 canción" else if (count > 0) "$count canciones" else " ",
            cover = null, songs = emptyList(), onBack = navigator::back, onPlay = { play(false) }, onShuffle = { play(true) }, onWho = null, menu = emptyList(),
            contentPadding = contentPadding, listState = list, playable = true,
            pictures = { m -> Box(m) { ExploreMosaic(item, Modifier.fillMaxSize(), RoundedCornerShape(0.dp)); ExploreMosaic(item, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), ArtSize.LARGE, over = true) } },
            below = {
                item(key = "body") {
                    val side = LocalCollectionSide.current
                    val state = when { page != null -> 2; error != null -> 1; else -> 0 }
                    Crossfade(state, Modifier.comesIn(com.rubengb.kalena.ui.navigation.LocalPageOpen.current, 2), animationSpec = tween(if (still) 0 else 240), label = "explore") { st ->
                        when (st) {
                            0 -> com.rubengb.kalena.ui.components.ListSkeleton(Modifier.padding(horizontal = side))
                            1 -> com.rubengb.kalena.ui.components.ErrorState(error ?: com.rubengb.kalena.core.AppError.ServerUnreachable, onRetry = onRetry, modifier = Modifier.padding(horizontal = side))
                            else -> page?.let { p -> ExploreSections(item, p, side, animate = !shown, current = player.current?.id, play = { i -> container.player.play(p.songs, i, context, keepShuffle = true) }) }
                        }
                    }
                }
            },
        ) }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The tablet's centred column; the rows of albums and artists still scroll from edge to edge.
        val side = if (tablet) ((maxWidth - 752.dp) / 2).coerceAtLeast(0.dp) else 0.dp
        val top = with(density) { com.rubengb.kalena.ui.navigation.pageStatusTop(this).toDp() }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
            item(key = "hero") {
                Column(Modifier.fillMaxWidth().padding(horizontal = side).padding(top = top + 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // As an album's cover: a square, the four covers two by two (the card's picture lands on the first).
                    ExploreMosaic(item, Modifier.size(if (tablet) 280.dp else 240.dp), RoundedCornerShape(20.dp))
                    Text(
                        if (item.kind == "decade") "DÉCADA" else "GÉNERO",
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp, fontWeight = FontWeight(700)), color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                    Text(item.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), color = scheme.onSurface, textAlign = TextAlign.Center,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp))
                    val count = page?.count?.takeIf { it > 0 } ?: item.count
                    if (count > 0) Text(if (count == 1) "1 canción" else "$count canciones", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PillButton("play_arrow", "Reproducir", scheme.primary, scheme.onPrimary) { play(false) }
                        PillButton("shuffle", "Aleatorio", scheme.secondaryContainer, scheme.onSecondaryContainer) { play(true) }
                    }
                }
            }
            item(key = "body") {
                // Read: the sections come in one after another; meanwhile, the list's skeleton.
                val state = when { page != null -> 2; error != null -> 1; else -> 0 }
                Crossfade(state, animationSpec = tween(if (still) 0 else 240), label = "explore") { st ->
                    when {
                        st == 0 -> com.rubengb.kalena.ui.components.ListSkeleton(Modifier.padding(horizontal = side).padding(top = 24.dp))
                        st == 1 -> com.rubengb.kalena.ui.components.ErrorState(error ?: com.rubengb.kalena.core.AppError.ServerUnreachable, onRetry = onRetry, modifier = Modifier.padding(horizontal = side).padding(top = 24.dp))
                        else -> page?.let { p -> ExploreSections(item, p, side, animate = !shown, current = player.current?.id, play = { i -> container.player.play(p.songs, i, context, keepShuffle = true) }) }
                    }
                }
            }
        }
        // Back, and the band behind it once the cover has gone (as an album's page).
        val heroPx = with(density) { (top + 56.dp + (if (tablet) 280.dp else 240.dp)).toPx() }
        TopScrim {
            if (list.firstVisibleItemIndex > 0) 1f else ((list.firstVisibleItemScrollOffset - heroPx * 0.7f) / (heroPx * 0.3f)).coerceIn(0f, 1f)
        }
        PageBar(navigator::back, scheme.onSurface, 0f) {}
    }
}

@Composable
private fun ExploreSections(item: ExploreItem, p: ExplorePage, side: androidx.compose.ui.unit.Dp, animate: Boolean, current: String?, play: (Int) -> Unit) {
    val navigator = LocalNavigator.current
    val scheme = MaterialTheme.colorScheme
    // Material: in line with the page's texts, 24 in.
    val lead = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) 8.dp else 0.dp
    @Composable fun Entrance(order: Int, content: @Composable () -> Unit) = com.rubengb.kalena.ui.material.Entrance(order, animate, content)
    Column {
        if (p.songs.isNotEmpty()) {
            Box(Modifier.padding(horizontal = side + lead)) {
                Entrance(0) {
                    val app = navigator as? com.rubengb.kalena.ui.navigation.AppNavigator
                    if (p.count > p.songs.size && app != null) ForYouHead("Lo más escuchado", action = "Ver todas") { app.openExploreSongs(item.kind, item.id, item.title) }
                    else ExploreHead("Lo más escuchado")
                }
            }
            p.songs.forEachIndexed { i, s ->
                Box(Modifier.padding(horizontal = side)) {
                    Entrance(1 + i / 3) {
                        ExploreSongRow(i, s, current == s.id, play)
                    }
                }
            }
        }
        if (p.albums.isNotEmpty()) {
            Box(Modifier.padding(horizontal = side + lead)) { Entrance(5) { ExploreHead("Álbumes") } }
            Entrance(6) {
                FadingRow(contentPadding = PaddingValues(horizontal = side + 16.dp + lead), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(p.albums, key = { "al" + it.id }) { a ->
                        MaterialAlbumCard(a.title, a.artistLine.ifBlank { null }, a.artwork,
                            com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.ALBUM, a.id, a.title, a.artistLine.ifBlank { null }, a.artwork, a.artists.firstOrNull()?.id)) { navigator.openAlbum(a.id) }
                    }
                }
            }
        }
        if (p.artists.isNotEmpty()) {
            Box(Modifier.padding(horizontal = side + lead)) { Entrance(7) { ExploreHead("Artistas") } }
            Entrance(8) {
                FadingRow(contentPadding = PaddingValues(horizontal = side + 16.dp + lead), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(p.artists, key = { "ar" + it.id }) { a ->
                        Column(
                            Modifier.width(112.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { navigator.openArtist(a.id) }
                                .clearAndSetSemantics { contentDescription = a.name; role = Role.Button },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Artwork(a.artwork, contentDescription = null, modifier = Modifier.size(112.dp), size = ArtSize.MEDIUM, shape = CircleShape, placeholderIcon = Icons.Rounded.Person, monogram = a.name)
                            Text(a.name, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
        if (p.songs.isEmpty() && p.albums.isEmpty()) {
            com.rubengb.kalena.ui.components.EmptyState("Sin canciones", "No hay música de «${item.title}» en tu biblioteca.", Modifier.padding(horizontal = side), icon = Icons.Rounded.SearchOff)
        }
    }
}

/** A song of a genre: in Material as in its playlists, with no box (3.14.5); in Galaxy as it was. */
@Composable
private fun ExploreSongRow(i: Int, s: com.rubengb.kalena.domain.model.Song, now: Boolean, play: (Int) -> Unit) {
    if (com.rubengb.kalena.ui.theme.Sonora.visual.material) AlbumTrackRow(i, s, now, play, "", "", playlist = true, inPlaylistMark = true)
    else MaterialSongRow(s, s.artistLine, current = now, onPlay = { play(i) }, modifier = Modifier.padding(horizontal = 12.dp))
}

@Composable
private fun PillButton(symbol: String, label: String, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Row(
        Modifier.height(48.dp).clip(CircleShape).background(bg).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MSym(symbol, tint = fg, fill = true)
        Text(label, style = MaterialTheme.typography.titleSmall, color = fg)
    }
}

/** The songs of [ExploreSongsScreen], kept while its page is (coming back from an artist, the list is where it was). */
class ExploreSongsViewModel(private val library: com.rubengb.kalena.data.repository.LibraryRepository, private val kind: String, private val id: String) : androidx.lifecycle.ViewModel() {
    val songs = androidx.compose.runtime.mutableStateListOf<com.rubengb.kalena.domain.model.Song>()
    /** -1: not known yet. */
    var total by mutableIntStateOf(-1); private set
    var error by mutableStateOf<com.rubengb.kalena.core.AppError?>(null); private set
    private var ids: List<String>? = null
    private var read = 0

    init { load() }

    /** The whole list, a stretch after another, so what is played is the genre and not only what was seen. */
    fun load() {
        error = null
        viewModelScope.launch {
            val r = outcome {
                val all = ids ?: library.exploreSongIds(kind, id).also { ids = it; total = it.size }
                while (read < all.size) {
                    songs += library.songsByIds(all.subList(read, minOf(read + STRETCH, all.size)))
                    read += STRETCH
                }
            }
            if (r is Outcome.Failure) error = r.error
        }
    }

    private companion object { const val STRETCH = 150 }
}

/**
 * Every song of a genre or decade, most heard first («Ver todas», 3.12.5: the page showed ten of
 * its hundreds with no way to the rest).
 */
@Composable
fun ExploreSongsScreen(kind: String, id: String, title: String, contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val vm: ExploreSongsViewModel = androidx.lifecycle.viewmodel.compose.viewModel(key = "explore_${kind}_$id") { ExploreSongsViewModel(container.library, kind, id) }
    ExploreSongsContent(title, vm.songs, vm.total, vm.error, contentPadding, onRetry = vm::load)
}

@Composable
fun ExploreSongsContent(
    title: String, songs: List<com.rubengb.kalena.domain.model.Song>, total: Int, error: com.rubengb.kalena.core.AppError?, contentPadding: PaddingValues,
    list: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(), onRetry: () -> Unit = {},
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val player by container.player.state.collectAsStateWithLifecycle()
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = if (tablet) ((maxWidth - 752.dp) / 2).coerceAtLeast(0.dp) else 0.dp
        val top = with(LocalDensity.current) { com.rubengb.kalena.ui.navigation.pageStatusTop(this).toDp() }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = side, end = side, bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
            item(key = "head") {
                Column(Modifier.padding(horizontal = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) 24.dp else 16.dp).padding(top = top + 60.dp, bottom = 12.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight(800)), color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (total > 0) Text(if (total == 1) "1 canción" else "$total canciones, las más escuchadas primero", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            items(songs.size, key = { songs[it].id }) { i ->
                val s = songs[i]
                ExploreSongRow(i, s, player.current?.id == s.id) {
                        // The queue, at most as long as any other's: the one tapped, some before it and what follows.
                        val from = (i - 50).coerceIn(0, (songs.size - com.rubengb.kalena.data.repository.LibraryRepository.MAX_QUEUE).coerceAtLeast(0))
                        val queue = songs.subList(from, minOf(songs.size, from + com.rubengb.kalena.data.repository.LibraryRepository.MAX_QUEUE)).toList()
                        container.player.play(queue, i - from, PlaybackContext(ContextType.MIX, null, title), keepShuffle = true)
                }
            }
            if (error != null) item(key = "error") { com.rubengb.kalena.ui.components.ErrorState(error, onRetry = onRetry, modifier = Modifier.padding(top = 24.dp)) }
            else if (total < 0) item(key = "reading") { com.rubengb.kalena.ui.components.ListSkeleton(Modifier) }
        }
        TopScrim { if (list.firstVisibleItemIndex > 0) 1f else (list.firstVisibleItemScrollOffset / 120f).coerceIn(0f, 1f) }
        PageBar(navigator::back, scheme.onSurface, 0f) {}
    }
}
