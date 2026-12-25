package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.asPainter
import com.rubengb.kalena.data.artwork.forArtist
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalPageOpen

/** Which of its two looks an artist's page has on a tablet held sideways, for its opening out of a card. */
internal object ArtistLayouts {
    val beside = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    /** Upright with no wide picture: how much of the page's height the photo takes at most. */
    const val TALL = 0.55f
    /** A wide picture narrower than this (px) would be blurred across a tablet (Rubén, 24-dic). */
    const val SHARP = 1600
    /** The look of the page about to open: the one it had, else what is known of Apple's picture. */
    fun besideFor(id: String?, looks: com.rubengb.kalena.data.artwork.AppleLooks?): Boolean = id == null || beside[id]
        ?: looks?.peekArtist(id)?.forArtist(id)?.let { look -> wideArt(look, tablet = true, phoneVideo = false).let { it == null || it.width < SHARP } } ?: true
}

/** Reproducir, Aleatorio, Mezcla and the heart of an artist's page. The first in the logo's colour (Rubén, 15-dic). */
@Composable
internal fun ArtistButtons(name: String, favorite: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit, onMix: () -> Unit, onFavorite: () -> Unit, modifier: Modifier = Modifier) {
    val s = MaterialTheme.colorScheme
    BoxWithConstraints(modifier) {
        // Four in a row: smaller where «Reproducir» would lose its word (a 360 dp phone).
        val tight = maxWidth < 330.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val side = if (tight) 48.dp else 56.dp
        Row(horizontalArrangement = Arrangement.spacedBy(if (tight) 8.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayPill(true, onPlay, Modifier.weight(1f), ground = s.primary, ink = s.onPrimary)
            HeadButton("shuffle", "Aleatorio", side = side, onClick = onShuffle)
            HeadButton("sensors", "Mezcla de $name: sus canciones y otras parecidas", side = side, onClick = onMix)
            // Favoritos off: no heart (as Galaxy).
            if (com.rubengb.kalena.ui.theme.Sonora.visual.favorites) HeadButton("favorite", if (favorite) "Quitar de favoritos" else "Artista favorito", fill = favorite, tint = if (favorite) s.primary else null, side = side, onClick = onFavorite)
        }
    }
}

/** A song's cover in a list, with the sound mark over it while it is the one playing. */
@Composable
internal fun SongCover(song: Song, now: Boolean) = Box(Modifier.size(48.dp)) {
    val shape = RoundedCornerShape(10.dp)
    Artwork(song.artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.SMALL, shape = shape)
    if (now) Box(Modifier.fillMaxSize().clip(shape).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) { MSym("graphic_eq", tint = Color.White) }
}

/**
 * An artist's page on a tablet held sideways, with no wide picture: the photo on the left as an
 * album's cover ([MaterialAlbumPage]), «Canciones» and «Álbumes» on the right.
 */
@Composable
internal fun ArtistBeside(
    name: String, photo: ArtworkRef?, songs: List<Song>, albums: List<Album>, favorite: Boolean,
    onBack: () -> Unit, onFavorite: () -> Unit, onPlay: () -> Unit, onShuffle: () -> Unit, onMix: () -> Unit, onSong: (Int) -> Unit, onAlbum: (Album) -> Unit,
    menu: List<MenuEntry>, contentPadding: PaddingValues, listState: LazyListState?, artistId: String?, summary: String?, onRefresh: (() -> Unit)?, refreshedWith: Any?, logo: String?,
) {
    val s = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val list = listState ?: rememberLazyListState()
    val status = com.rubengb.kalena.ui.navigation.pageStatusTop(density)
    val inset = with(density) { status.toDp() }
    val open = LocalPageOpen.current
    var menuOpen by remember { mutableStateOf(false) }
    var logoShown by remember(logo) { mutableStateOf(false) }
    // One already in memory is there from the first frame (as the wide page's), with no name before it.
    val logoFade = remember(logo) { androidx.compose.animation.core.Animatable(0f) }
    val logoSince = remember(logo) { System.nanoTime() }
    LaunchedEffect(logoShown) {
        when {
            !logoShown -> logoFade.snapTo(0f)
            System.nanoTime() - logoSince < 80_000_000L -> logoFade.snapTo(1f)
            else -> logoFade.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.effects())
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(s.surface)) {
        val rect = albumCoverRect(with(density) { maxWidth.toPx() }, with(density) { maxHeight.toPx() }, true)
        val side = with(density) { rect.width.toDp() }
        val pane = maxWidth * SIDE_SHARE
        var textAt by remember { mutableFloatStateOf(0.73f) }
        val initials = name.takeIf { photo?.tag == null }
        val face = androidx.compose.ui.BiasAlignment(0f, -0.6f)
        Box(Modifier.size(side)) {
            Box(Modifier.fillMaxSize().growingBlur(begin = { 0.72f })) {
            Artwork(photo, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(0.dp), monogram = initials, transparentPlaceholder = initials == null, alignment = face, spotId = artistId)
            CarriedPicture(face)
            Artwork(photo, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.XL, shape = RoundedCornerShape(0.dp), transparentPlaceholder = true, animate = true, alignment = face, spotId = artistId)
            }
            Shade(s.surface, sides = false, right = true) { textAt }
        }
        val at = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(2) }
        val measure = {
            val p = at[0]; val t = at[1]
            if (p?.isAttached == true && t?.isAttached == true) textAt = p.localPositionOf(t, androidx.compose.ui.geometry.Offset.Zero).y / rect.height.coerceAtLeast(1f)
        }
        Box(Modifier.width(pane).fillMaxHeight().onGloballyPositioned { at[0] = it; measure() }) {
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 32.dp, end = 32.dp, top = inset + 64.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
                Box(Modifier.onGloballyPositioned { at[1] = it; measure() }.comesIn(open, 0), contentAlignment = Alignment.BottomStart) {
                    // The name, then the logo over its place: one goes before the other comes.
                    androidx.compose.foundation.text.BasicText(
                        name, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }.graphicsLayer { alpha = (1f - logoFade.value * 2f).coerceIn(0f, 1f) },
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800), color = s.onSurface),
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.titleLarge.fontSize, maxFontSize = MaterialTheme.typography.displaySmall.fontSize),
                    )
                    if (logo != null) coil3.compose.AsyncImage(
                        model = coil3.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(logo).build(), contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit, alignment = Alignment.BottomStart,
                        onSuccess = { logoShown = true }, onError = { logoShown = false },
                        // (No height until it is there: an artist whose logo does not load keeps no gap.)
                        modifier = Modifier.fillMaxWidth(0.86f).height(if (logoShown) 88.dp else 1.dp).graphicsLayer { alpha = (logoFade.value * 2f - 1f).coerceIn(0f, 1f) },
                    )
                }
                if (summary != null) Text(summary, Modifier.comesIn(open, 0).padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
                ArtistButtons(name, favorite, onPlay, onShuffle, onMix, onFavorite, Modifier.comesIn(open, 1, rise = false).padding(top = 18.dp))
            }
        }
        Box(Modifier.padding(start = pane).fillMaxSize()) {
            Refresh(onRefresh, refreshedWith) {
                LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(top = inset + 44.dp, bottom = contentPadding.calculateBottomPadding())) {
                    if (songs.isNotEmpty()) {
                        item(key = "top_h") { Box(Modifier.comesIn(open, 2).padding(start = 8.dp)) { MaterialShelfHead("Canciones") } }
                        item(key = "top") { Box(Modifier.comesIn(open, 3)) { SongColumns("top", songs, artistId, { it.artistLine }, onSong) } }
                    }
                    if (albums.isNotEmpty()) {
                        item(key = "al_h") { Box(Modifier.comesIn(open, 5).padding(start = 8.dp)) { MaterialShelfHead("Álbumes") } }
                        item(key = "al") {
                            FadingRow(Modifier.comesIn(open, 6), contentPadding = PaddingValues(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(albums, key = { it.id }) { a -> ArtistAlbumCard(a, onAlbum) }
                            }
                        }
                    }
                    item(key = "end") { Spacer(Modifier.height(24.dp)) }
                }
            }
            TopScrim { if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) 1f else 0f }
        }
        // The icons alone, with no circle behind (Rubén, 3-nov: «quitar la sombra de los botones»).
        Box(Modifier.comesIn(open, 0, rise = false)) {
            PageBar(onBack, s.onSurface, 0f) {
                if (menu.isNotEmpty()) Box {
                    BarIcon("more_vert", "Más opciones", s.onSurface, 0f, { menuOpen = true })
                    MaterialMenu(menuOpen, { menuOpen = false }, menu, look = MenuLook.GROUPED)
                }
            }
        }
    }
}

@Composable
internal fun ArtistAlbumCard(a: Album, onAlbum: (Album) -> Unit) =
    MaterialAlbumCard(a.title, a.year?.toString(), a.artwork, com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.ALBUM, a.id, a.title, a.artistLine.ifBlank { null }, a.artwork, a.artists.firstOrNull()?.id)) { onAlbum(a) }

/** The picture the card this page opened from was showing, until the page's own comes: its header is never empty. */
@Composable
internal fun CarriedPicture(alignment: Alignment = Alignment.Center) {
    val carried = com.rubengb.kalena.ui.navigation.LocalArtSpots.current?.cardPicture(com.rubengb.kalena.ui.navigation.LocalEntryId.current) ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    val painter = remember(carried) { carried.asPainter(context) }
    androidx.compose.foundation.Image(painter, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = alignment)
}
