package com.rubengb.kalena.ui.car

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.SkeletonBox
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.GalaxyBlack
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora

/**
 * «Biblioteca» in the car (Jorge, 8-dic: only albums and artists, in two tabs): its title, the two
 * tabs as big pills and the covers in a grid big enough to touch while driving. An album opens its
 * page; an artist, theirs.
 */
@Composable
fun CarLibraryScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val galaxy = Sonora.visual.galaxy
    val colors = Sonora.colors
    var artistsTab by rememberSaveable { mutableStateOf(false) }
    var albums by remember { mutableStateOf<List<Album>?>(null) }
    var artists by remember { mutableStateOf<List<Artist>?>(null) }
    var error by remember { mutableStateOf<AppError?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(artistsTab, reload) {
        error = null
        if (artistsTab && artists == null) {
            when (val r = outcome { container.library.albumArtistsForBrowse() }) {
                is Outcome.Success -> artists = r.value
                is Outcome.Failure -> error = r.error
            }
        } else if (!artistsTab && albums == null) {
            when (val r = outcome { container.library.allAlbums() }) {
                is Outcome.Success -> albums = r.value
                is Outcome.Failure -> error = r.error
            }
        }
    }
    // Each tab keeps its own place.
    val albumsGrid = rememberLazyGridState()
    val artistsGrid = rememberLazyGridState()
    Box(Modifier.fillMaxSize().background(if (galaxy) GalaxyBlack else colors.background)) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(TILE),
            state = if (artistsTab) artistsGrid else albumsGrid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = SIDE, end = SIDE, bottom = contentPadding.calculateBottomPadding() + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
                    val style = MaterialTheme.typography.headlineMedium
                    Text(
                        "Biblioteca",
                        style = if (galaxy) com.rubengb.kalena.ui.theme.headerStyle(style, "Biblioteca") else style.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TabPill("Álbumes", !artistsTab) { artistsTab = false }
                        TabPill("Artistas", artistsTab) { artistsTab = true }
                    }
                }
            }
            val err = error
            if (artistsTab) {
                val list = artists
                when {
                    list == null && err != null -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) { ErrorState(err, onRetry = { reload++ }, plain = true) }
                    list == null -> items(8, key = { "ska$it" }) { SkeletonBox(Modifier.fillMaxWidth().aspectRatio(1f), CircleShape) }
                    list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) { EmptyState("Sin artistas", "Los artistas de tu biblioteca aparecerán aquí.", plain = true) }
                    else -> items(list, key = { "ar" + it.id }) { artist ->
                        Tile(artist.name, null, round = true, onClick = { navigator.openArtist(artist.id) }) {
                            Artwork(artist.artwork, null, Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = CircleShape, placeholderIcon = Icons.Rounded.Person)
                        }
                    }
                }
            } else {
                val list = albums
                when {
                    list == null && err != null -> item(key = "error", span = { GridItemSpan(maxLineSpan) }) { ErrorState(err, onRetry = { reload++ }, plain = true) }
                    list == null -> items(8, key = { "skb$it" }) { SkeletonBox(Modifier.fillMaxWidth().aspectRatio(1f), KalenaShapes.art) }
                    list.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) { EmptyState("Sin álbumes", "Los álbumes de tu biblioteca aparecerán aquí.", plain = true) }
                    else -> items(list, key = { "al" + it.id }) { album ->
                        Tile(album.title, album.artists.joinToString(", ") { it.name }, round = false, onClick = { navigator.openAlbum(album.id) }) {
                            Artwork(album.artwork, null, Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = KalenaShapes.art, placeholderIcon = Icons.Rounded.Album)
                        }
                    }
                }
            }
        }
    }
}

/** One of the two tabs: a big pill, lit when chosen. */
@Composable
private fun TabPill(label: String, chosen: Boolean, onClick: () -> Unit) {
    val galaxy = Sonora.visual.galaxy
    val colors = Sonora.colors
    val fill = when {
        chosen && galaxy -> Color.White
        chosen -> colors.accent
        galaxy -> Color.White.copy(alpha = 0.1f)
        else -> colors.backgroundElevated
    }
    Box(
        Modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(fill)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = chosen }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = when {
                chosen && galaxy -> GalaxyBlack
                chosen -> Color.White
                else -> colors.textPrimary
            },
        )
    }
}

/** A cover (square, or round for an artist) with its name, and the artist under an album's. */
@Composable
private fun Tile(title: String, subtitle: String?, round: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val colors = Sonora.colors
    Column(
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) { picture() }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (round) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A tile's least width: about four across beside the bar on a car's screen. */
private val TILE = 170.dp
