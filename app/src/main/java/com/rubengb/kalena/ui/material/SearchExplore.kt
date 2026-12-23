package com.rubengb.kalena.ui.material

import androidx.compose.ui.unit.sp
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.async
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.ExploreItem
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/*
 * Buscar «tipo app de streaming, con tu servidor» (Rubén, 22-dic), in the look he left to Leo («la
 * que creas que queda mejor con todo lo actual», the Apple Music one, as Inicio): the library's
 * genres as image cards, its decades as four covers with the decade on them, the shortcuts as
 * covers; a genre or decade opens out of its card ([ExploreScreen], CardTransform).
 */

/** Worked out once while Kalena is open (a query per genre and decade). */
object SearchExploreData {
    @Volatile var genres: List<ExploreItem>? = null
    @Volatile var decades: List<ExploreItem>? = null
    /** When they were read: read again (behind what is shown) after half an hour, empty or not. */
    @Volatile var readAt = 0L
    /** Which of Apple Music's genre sortings the genres shown come from (3.12.0). */
    @Volatile var genresVersion = -1
    fun stale() = System.currentTimeMillis() - readAt > 30 * 60_000L
    /** Signing out or changing server: another library. */
    fun clear() { genres = null; decades = null; readAt = 0L; genresVersion = -1 }

    private val lock = kotlinx.coroutines.sync.Mutex()

    /** Reads them again; what could not be read stays as it was. */
    suspend fun refresh(container: com.rubengb.kalena.di.AppContainer) = lock.withLock {
        val server = container.sessionManager.activeSession()?.serverId
        val version = container.appleGenres.version.value
        kotlinx.coroutines.coroutineScope {
            val g = async { runCatching { container.library.exploreGenres() }.getOrNull() }
            val d = async { runCatching { container.library.exploreDecades() }.getOrNull() }
            val newGenres = g.await(); val newDecades = d.await()
            // Signed out meanwhile: they were another library's.
            if (container.sessionManager.activeSession()?.serverId != server) return@coroutineScope
            newDecades?.let { decades = it }
            newGenres?.let { genres = it; genresVersion = version; readAt = System.currentTimeMillis() }
        }
    }
}

/** The genres and decades for Buscar (both styles), and whether they are still being read the first time. */
@Composable
fun rememberExploreData(): ExploreState {
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    var genres by remember { mutableStateOf(SearchExploreData.genres ?: emptyList()) }
    var decades by remember { mutableStateOf(SearchExploreData.decades ?: emptyList()) }
    var reading by remember { mutableStateOf(SearchExploreData.genres == null) }
    // What is on screen never changes in front of you (3.12.5: coming back from a genre while they were
    // being sorted, the cards moved as the picture landed): only the first time is it filled here; anything newer
    // is read when leaving Buscar and shown the next time.
    val sorting by container.appleGenres.progress.collectAsState()
    LaunchedEffect(Unit) {
        if (SearchExploreData.genres == null) {
            SearchExploreData.refresh(container)
            SearchExploreData.genres?.let { genres = it }
            SearchExploreData.decades?.let { decades = it }
        }
        reading = false
        container.appleGenres.start()
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            if (SearchExploreData.genres != null && (SearchExploreData.stale() || SearchExploreData.genresVersion != container.appleGenres.version.value))
                container.appScope.launch { SearchExploreData.refresh(container) }
        }
    }
    return ExploreState(genres, decades, reading, sorting?.let { "Ordenando con Apple Music · ${it.done} de ${it.total} álbumes" })
}

/** Buscar's genres and decades; [reading]: the first time; [sorting]: the genres being sorted by Apple Music. */
data class ExploreState(val genres: List<ExploreItem>, val decades: List<ExploreItem>, val reading: Boolean, val sorting: String?)

@Composable
internal fun ExploreHead(title: String) {
    Text(
        title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(750)), color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 12.dp).semantics { heading() },
    )
}

/**
 * Comes in once, rising a little and fading in, [order] × 40 ms after the first (Material's
 * staggered entrance); at once with «Reducir movimiento».
 */
@Composable
internal fun Entrance(order: Int, animate: Boolean = true, content: @Composable () -> Unit) {
    // Once: coming back to the page (from a genre, another tab) it is already there, so what comes
    // back into its card lands on a card that is still (review of 3.11.0).
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion || !animate
    val state = remember { MutableTransitionState(still).apply { targetState = true } }
    AnimatedVisibility(
        state,
        enter = fadeIn(androidx.compose.animation.core.tween(260, delayMillis = order * 40)) +
            slideInVertically(androidx.compose.animation.core.tween(320, delayMillis = order * 40, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { it / 8 },
    ) { content() }
}

/** «Géneros», «Décadas» and «Atajos», before writing. */
@Composable
fun SearchExplore(
    columns: Int, genres: List<ExploreItem>, decades: List<ExploreItem>, shortcuts: List<SearchCategory>, onExplore: (ExploreItem) -> Unit, onShortcut: (SearchCategory) -> Unit,
    // Galaxy (Jorge, 18-nov: «la única diferencia entre Galaxy y Material sea el aspecto»): its own headings and 20 dp margins.
    gutter: Dp = 16.dp, head: @Composable (String) -> Unit = { ExploreHead(it) },
    animate: Boolean = true, reading: Boolean = false, sorting: String? = null,
) {
    @Composable fun Entrance(order: Int, content: @Composable () -> Unit) = com.rubengb.kalena.ui.material.Entrance(order, animate, content)
    Column {
        if (genres.isEmpty() && reading) {
            // Read the first time: their place is kept, so what is below does not jump down when they come.
            head("Géneros")
            Column(Modifier.padding(horizontal = gutter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        repeat(columns) { Box(Modifier.weight(1f).aspectRatio(1.45f).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))) }
                    }
                }
            }
        }
        if (genres.isNotEmpty()) {
            Entrance(0) { head("Géneros") }
            // While Apple Music's genres are being looked at (the first time it takes a while).
            if (sorting != null) Text(
                sorting, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = gutter, end = gutter, bottom = 12.dp),
            )
            Column(Modifier.padding(horizontal = gutter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                genres.chunked(columns).forEachIndexed { r, row ->
                    Entrance(r + 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { g -> GenreCard(g, Modifier.weight(1f)) { onExplore(g) } }
                            repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (decades.isNotEmpty()) {
            Entrance(3) { head("Décadas") }
            // Phone: a row that scrolls to the screen's edge. Tablet: the column's grid, as the genres
            // (a row there was cut at the column's edge, mid-card).
            if (columns > 2) Column(Modifier.padding(horizontal = gutter).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                decades.chunked(columns).forEachIndexed { r, row ->
                    Entrance(4 + r) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { d -> DecadeCard(d, Modifier.weight(1f).aspectRatio(1f)) { onExplore(d) } }
                            repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            } else Entrance(4) {
                LazyRow(contentPadding = PaddingValues(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(decades, key = { it.key }) { d -> DecadeCard(d, Modifier.size(148.dp)) { onExplore(d) } }
                }
            }
        }
        if (shortcuts.isNotEmpty()) {
            Entrance(5) { head("Atajos") }
            Entrance(6) {
                LazyRow(contentPadding = PaddingValues(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(shortcuts, key = { it.id }) { c ->
                        Column(
                            Modifier.width(if (columns > 2) 168.dp else 132.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onShortcut(c) }
                                .semantics(mergeDescendants = true) {},
                        ) {
                            Artwork(c.art, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = RoundedCornerShape(12.dp), placeholderIcon = Icons.Rounded.Album)
                            Text(c.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            Text(c.kind, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** A genre: its most heard cover across, the name on a dark foot. Its page opens out of the picture. */
@Composable
private fun GenreCard(g: ExploreItem, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.aspectRatio(1.45f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "Género ${g.title}"; role = Role.Button },
    ) {
        Artwork(g.covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(14.dp), placeholderIcon = Icons.Rounded.Album, spotId = g.key)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.8f))))
        Text(g.title, color = Color.White, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(750)), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
    }
}

/** A decade: four of its covers, darkened, and the decade written big on them. */
@Composable
private fun DecadeCard(d: ExploreItem, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "Década: ${d.title}"; role = Role.Button },
    ) {
        ExploreMosaic(d, Modifier.fillMaxSize(), RoundedCornerShape(14.dp))
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.5f)))
        // «Los 2010» in one line in the 148 dp card too.
        androidx.compose.foundation.text.BasicText(
            d.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800), color = Color.White), maxLines = 1,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 12.dp),
        )
    }
}

/** Four covers two by two; the first carries the item's key, so its page opens out of it. */
@Composable
internal fun ExploreMosaic(d: ExploreItem, modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) {
    Column(modifier.clip(shape)) {
        for (r in 0 until 2) Row(Modifier.weight(1f)) {
            for (c in 0 until 2) {
                val i = r * 2 + c
                // Fewer than four: they take turns (A B / B A), not the first one three times.
                Artwork(if (d.covers.isEmpty()) null else d.covers[if (d.covers.size >= 4) i else (i + r) % d.covers.size], contentDescription = null, modifier = Modifier.weight(1f).fillMaxSize(), size = ArtSize.SMALL,
                    shape = RoundedCornerShape(0.dp), spotId = if (i == 0) d.key else null)
            }
        }
    }
}

/** A suggestion while writing: what it is, its picture, and what it opens. */
data class Suggestion(val kind: String, val title: String, val detail: String?, val art: ArtworkRef?, val open: () -> Unit)

/**
 * The suggestions of [results] (both styles): two artists, two albums, four songs and a playlist, the
 * names that begin with what was written first. [keep] puts what is opened in «Recientes».
 */
fun suggestionsOf(
    results: com.rubengb.kalena.data.repository.SearchResults,
    keep: (com.rubengb.kalena.data.search.RecentSearches.Item) -> Unit,
    navigator: com.rubengb.kalena.ui.navigation.Navigator,
    play: (List<com.rubengb.kalena.domain.model.Song>, Int) -> Unit,
): List<Suggestion> {
    val q = results.query.trim().lowercase()
    val list = buildList {
        results.artists.take(2).forEach { a -> add(Suggestion("Artista", a.name, null, a.artwork) {
            keep(com.rubengb.kalena.data.search.RecentSearches.Item("artist", a.id, a.name, a.artwork?.itemId, a.artwork?.tag, a.artwork?.type ?: "Primary")); navigator.openArtist(a.id) }) }
        results.albums.take(2).forEach { a -> add(Suggestion("Álbum", a.title, a.artistLine.ifBlank { null }, a.artwork) {
            keep(com.rubengb.kalena.data.search.RecentSearches.Item("album", a.id, a.title, a.artwork?.itemId, a.artwork?.tag)); navigator.openAlbum(a.id) }) }
        results.songs.take(4).forEachIndexed { i, s -> add(Suggestion("Canción", s.title, s.artistLine, s.artwork) {
            keep(com.rubengb.kalena.data.search.RecentSearches.Item("song", s.id, s.title, s.artwork?.itemId, s.artwork?.tag, albumId = s.albumId)); play(results.songs, i) }) }
        results.playlists.take(1).forEach { p -> add(Suggestion("Playlist", p.name, null, p.artwork) {
            keep(com.rubengb.kalena.data.search.RecentSearches.Item("playlist", p.id, p.name, p.artwork?.itemId, p.artwork?.tag)); navigator.openPlaylist(p.id) }) }
    }
    return list.sortedBy { if (it.title.lowercase().startsWith(q)) 0 else 1 }
}

/**
 * Suggestions while writing (as Spotify's): the artists, albums and songs whose name has what was
 * written, the written part in bold; ↖ puts the name in the box.
 */
@Composable
fun SearchSuggestions(query: String, items: List<Suggestion>, onComplete: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
        items.forEach { s ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = s.open).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Artwork(s.art, contentDescription = null, modifier = Modifier.size(48.dp), size = ArtSize.SMALL, shape = if (s.kind == "Artista") CircleShape else RoundedCornerShape(8.dp),
                    placeholderIcon = if (s.kind == "Artista") Icons.Rounded.Person else Icons.Rounded.Album, monogram = if (s.kind == "Artista") s.title else null)
                Column(Modifier.weight(1f)) {
                    val q = query.trim()
                    val at = if (q.isEmpty()) -1 else s.title.lowercase().indexOf(q.lowercase())
                    Text(buildAnnotatedString {
                        if (at < 0) append(s.title) else {
                            append(s.title.substring(0, at))
                            withStyle(SpanStyle(fontWeight = FontWeight(750))) { append(s.title.substring(at, at + q.length)) }
                            append(s.title.substring(at + q.length))
                        }
                    }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(s.kind, s.detail).joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // ↖: the name into the search box (as Google's and Spotify's suggestions).
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Completar") { onComplete(s.title) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Completar con ${s.title}", tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = 45f })
                }
            }
        }
    }
}
