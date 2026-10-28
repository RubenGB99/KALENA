package com.rubengb.kalena.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.R
import com.rubengb.kalena.data.repository.HomeFeed
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.PlaylistCard
import com.rubengb.kalena.ui.theme.ImmersiveHome
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberArtworkColors

/** What Inicio's sections do when touched (the same in both styles). */
class HomeActions(
    val playSongs: (List<Song>, Int, PlaybackContext) -> Unit,
    val songMore: (Song) -> Unit,
    val openAlbum: (String) -> Unit,
    val openArtist: (String) -> Unit,
    val openPlaylist: (String) -> Unit,
    val seeAllPlaylists: () -> Unit,
    val playMix: (SmartMix) -> Unit,
    val openQuick: (QuickItem) -> Unit,
)

/**
 * One of Inicio's sections in Inmersivo (design A, as Apple Music's Home): a 20 pt bold title
 * (with a chevron when it opens something) and its shelf, spaced as Apple's. [hour] picks
 * «Para esta hora»'s part of the day.
 */
fun LazyListScope.immersiveHomeSection(
    section: HomeSection,
    feed: HomeFeed,
    extras: HomeExtras?,
    favorites: Boolean,
    actions: HomeActions,
    playingContextId: String?,
    columns: Int,
    hour: Int,
) {
    when (section) {
        HomeSection.SMART_MIXES -> {
            val mixes = if (favorites) feed.smartMixes else feed.smartMixes.filter { it.source !is MixSource.Favorites }
            if (mixes.isNotEmpty()) item(key = "i_mixes") {
                HomeShelf(section.title, spacing = ImmersiveHome.FEATURED_GAP, items = mixes, key = { it.key }, modifier = appear()) { mix ->
                    FeaturedMixCard(mix, onClick = { actions.playMix(mix) })
                }
            }
        }
        HomeSection.QUICK_ACCESS -> if (feed.quickAccess.isNotEmpty()) item(key = "i_quick") {
            // No title: the grid starts where a section's title capitals would (the same rhythm).
            Column(appear().padding(top = ImmersiveHome.SECTION_GAP)) {
                QuickAccessGrid(feed.quickAccess, columns, playingContextId, actions.openQuick, horizontal = ImmersiveHome.MARGIN)
            }
        }
        HomeSection.MOODS -> if (feed.moods.isNotEmpty()) item(key = "i_moods") {
            HomeShelf(section.title, items = feed.moods, key = { it.key }, modifier = appear()) { MoodCard(it, onClick = { actions.playMix(it) }) }
        }
        HomeSection.FOR_THIS_HOUR -> {
            val period = dayPeriod(hour)
            val moods = period.moods.mapNotNull { m -> feed.moods.firstOrNull { it.mood == m } }
            if (moods.isNotEmpty()) item(key = "i_hour") {
                HomeShelf(period.title, items = moods, key = { "h" + it.key }, modifier = appear()) { MoodCard(it, onClick = { actions.playMix(it) }) }
            }
        }
        HomeSection.FORGOTTEN -> albumShelf("i_forgotten", section.title, feed.forgotten, actions)
        HomeSection.UNDISCOVERED -> albumShelf("i_undiscovered", section.title, feed.undiscovered, actions)
        HomeSection.DECADE -> feed.decade?.let { albumShelf("i_decade", "Viaje en el tiempo: ${it.label.lowercase()}", it.albums, actions) }
        HomeSection.RECENT_ALBUMS -> {
            val inGrid = feed.quickAccess.map { it.id }.toSet()
            albumShelf("i_recent_albums", section.title, feed.recentAlbums.filter { it.id !in inGrid }, actions)
        }
        HomeSection.RECENTLY_ADDED -> albumShelf("i_added", section.title, feed.recentlyAdded, actions)
        HomeSection.REDISCOVER -> albumShelf("i_rediscover", section.title, feed.rediscover, actions)
        HomeSection.RECENT_PLAYED -> songShelf("i_recent_songs", section.title, feed.recentSongs, ContextType.QUEUE, actions)
        HomeSection.MOST_PLAYED -> songShelf("i_most", section.title, feed.mostPlayed, ContextType.QUEUE, actions)
        HomeSection.FAVORITES -> if (favorites) {
            albumShelf("i_fav_albums", section.title, feed.favoriteAlbums, actions)
            songShelf("i_fav_songs", if (feed.favoriteAlbums.isEmpty()) section.title else "Canciones favoritas", feed.favoriteSongs, ContextType.FAVORITES, actions)
        }
        HomeSection.RECENT_ARTISTS -> if (feed.recentArtists.isNotEmpty()) item(key = "i_artists") {
            HomeShelf(section.title, items = feed.recentArtists, key = { it.id }, modifier = appear()) { ShelfArtist(it, onClick = { actions.openArtist(it.id) }) }
        }
        HomeSection.PLAYLISTS -> if (feed.playlists.isNotEmpty()) item(key = "i_playlists") {
            HomeShelf(section.title, onTitle = actions.seeAllPlaylists, items = feed.playlists, key = { it.id }, modifier = appear()) {
                PlaylistCard(it, onClick = { actions.openPlaylist(it.id) }, width = ImmersiveHome.SHELF_WIDTH)
            }
        }
        HomeSection.ON_THIS_DAY -> {
            val picks = extras?.onThisDay.orEmpty()
            if (picks.isNotEmpty()) item(key = "i_on_this_day") {
                HomeShelf(section.title, items = picks, key = { "otd" + it.album.id }, modifier = appear()) { pick ->
                    ShelfItem(
                        artwork = pick.album.artwork,
                        title = pick.album.title,
                        subtitle = if (pick.sameDay) "Cumple ${pick.years} ${years(pick.years)}" else "Hace ${pick.years} ${years(pick.years)}",
                        description = "${pick.album.title}, de ${pick.album.artistLine}",
                        onClick = { actions.openAlbum(pick.album.id) },
                    )
                }
            }
        }
        HomeSection.ARTIST_SPOTLIGHT -> extras?.spotlight?.let { detail ->
            val songs = detail.topSongs.take(SPOTLIGHT_SONGS)
            item(key = "i_spotlight") {
                HomeShelf(
                    modifier = appear(),
                    title = "Artista a fondo: ${detail.artist.name}",
                    onTitle = { actions.openArtist(detail.artist.id) },
                    items = listOf<Any>(detail.artist) + songs + detail.albums.take(SPOTLIGHT_ALBUMS),
                    key = { item ->
                        when (item) {
                            is Artist -> "sa" + item.id
                            is Song -> "ss" + item.id
                            is Album -> "sb" + item.id
                            else -> item.hashCode()
                        }
                    },
                ) { item ->
                    when (item) {
                        is Artist -> ShelfArtist(item, onClick = { actions.openArtist(item.id) }, subtitle = "Ver artista")
                        is Song -> ShelfItem(
                            artwork = item.artwork,
                            title = item.title,
                            subtitle = item.album ?: item.artistLine,
                            description = item.title,
                            onClick = { actions.playSongs(songs, songs.indexOf(item), PlaybackContext(ContextType.ARTIST, detail.artist.id, detail.artist.name)) },
                            onLongClick = { actions.songMore(item) },
                        )
                        is Album -> ShelfItem(
                            artwork = item.artwork,
                            title = item.title,
                            subtitle = item.year?.toString() ?: "Álbum",
                            description = item.title,
                            onClick = { actions.openAlbum(item.id) },
                        )
                    }
                }
            }
        }
        HomeSection.BECAUSE_YOU_LISTENED -> {
            val because = extras?.because
            if (because != null) albumShelf("i_because", "Porque escuchaste «${because.title}»", extras.similar, actions)
        }
    }
}

private fun years(n: Int) = if (n == 1) "año" else "años"

/**
 * Sections come in as the rest of Inmersivo: those that arrive later (Jellyfin's own answers) fade
 * in while the ones below make room with Apple's `.smooth` spring, never pushed at once; a new
 * session's order moves the same way. With «Reducir movimiento», only a short fade.
 */
@Composable
internal fun LazyItemScope.appear(): Modifier {
    val calm = Sonora.visual.reduceMotion
    return Modifier.animateItem(
        fadeInSpec = androidx.compose.animation.core.tween(
            if (calm) com.rubengb.kalena.ui.theme.ImmersiveMotion.CALM_FADE_MS else com.rubengb.kalena.ui.theme.ImmersiveMotion.TEXT_IN_MS,
            easing = com.rubengb.kalena.ui.theme.ImmersiveMotion.EaseInOut,
        ),
        placementSpec = if (calm) null else com.rubengb.kalena.ui.theme.ImmersiveMotion.smooth(androidx.compose.ui.unit.IntOffset.VisibilityThreshold),
        fadeOutSpec = androidx.compose.animation.core.tween(com.rubengb.kalena.ui.theme.ImmersiveMotion.CALM_FADE_MS),
    )
}

/** Songs and albums of «Artista a fondo», after the artist's own card. */
private const val SPOTLIGHT_SONGS = 8
private const val SPOTLIGHT_ALBUMS = 6

private fun LazyListScope.albumShelf(key: String, title: String, albums: List<Album>, actions: HomeActions) {
    if (albums.isEmpty()) return
    item(key = key) {
        HomeShelf(title, items = albums, key = { key + it.id }, modifier = appear()) { album ->
            ShelfItem(
                artwork = album.artwork,
                title = album.title,
                subtitle = album.artistLine.ifBlank { album.year?.toString() ?: "" },
                description = "${album.title}, de ${album.artistLine}",
                onClick = { actions.openAlbum(album.id) },
                onLongClick = com.rubengb.kalena.ui.components.rememberCardMenu(com.rubengb.kalena.ui.components.MenuTarget.OfAlbum(album)),
            )
        }
    }
}

private fun LazyListScope.songShelf(key: String, title: String, songs: List<Song>, kind: ContextType, actions: HomeActions) {
    if (songs.isEmpty()) return
    item(key = key) {
        HomeShelf(title, items = songs, key = { key + it.id }, modifier = appear()) { song ->
            ShelfItem(
                artwork = song.artwork,
                title = song.title,
                subtitle = song.artistLine,
                description = "${song.title}, de ${song.artistLine}",
                onClick = { actions.playSongs(songs, songs.indexOf(song), PlaybackContext(kind, title = title)) },
                onLongClick = { actions.songMore(song) },
            )
        }
    }
}

/**
 * A section: its title (20 pt bold; tappable with a chevron when [onTitle] is given) and a
 * horizontal shelf of [items], 20 pt from the sides, spaced as Apple's Home.
 */
@Composable
fun <T> HomeShelf(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    onTitle: (() -> Unit)? = null,
    spacing: Dp = ImmersiveHome.SHELF_GAP,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    Column(modifier.fillMaxWidth().padding(top = ImmersiveHome.SECTION_GAP - TITLE_ABOVE_CAPS)) {
        HomeSectionTitle(title, onTitle)
        Spacer(Modifier.height(ImmersiveHome.TITLE_TO_CARDS - TITLE_BELOW_CAPS))
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = ImmersiveHome.MARGIN),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            items(items, key = key) { content(it) }
        }
    }
}

/**
 * The room a 20 sp title line keeps above its capitals and below them (its line is 1.25 × the size),
 * measured on HomeRenderTest's drawing so the capitals land where Apple's do: 17.7 pt down to the
 * cards (Apple 17.6) and 37.3 pt from the previous section (Apple 37.1).
 */
internal val TITLE_ABOVE_CAPS = 4.9.dp
internal val TITLE_BELOW_CAPS = 5.dp

@Composable
fun HomeSectionTitle(title: String, onTitle: (() -> Unit)? = null) {
    val colors = Sonora.colors
    Row(
        Modifier
            .padding(horizontal = ImmersiveHome.MARGIN)
            .then(
                if (onTitle != null) Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(role = Role.Button, onClickLabel = "Ver", onClick = onTitle)
                else Modifier
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontSize = ImmersiveHome.SECTION_TITLE,
                lineHeight = ImmersiveHome.SECTION_TITLE * 1.25f,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onTitle != null) Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * «Tus mezclas» as Apple's big cards (design A): the mix's covers in a 2 × 2 grid on the colour of
 * its first one, Kalena's logo in the corner and the name and what it is at the bottom.
 */
@Composable
fun FeaturedMixCard(mix: SmartMix, onClick: () -> Unit) {
    val ground = rememberArtworkColors(mix.covers.firstOrNull()).dominant
    val shape = RoundedCornerShape(ImmersiveHome.FEATURED_RADIUS)
    Box(
        Modifier
            .width(ImmersiveHome.FEATURED_WIDTH)
            .height(ImmersiveHome.FEATURED_HEIGHT)
            .shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f))
            .clip(shape)
            .background(lerp(ground, Color.Black, 0.35f))
            .combinedClickable(role = Role.Button, onClickLabel = "Reproducir mezcla", onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "${mix.title}. ${mix.subtitle}" },
    ) {
        val covers = mix.covers
        Column(
            Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (covers.size >= 4) {
                for (r in 0 until 2) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (c in 0 until 2) Artwork(
                        covers[r * 2 + c],
                        contentDescription = null,
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                        size = ArtSize.SMALL,
                        shape = RoundedCornerShape(ImmersiveHome.SHELF_RADIUS),
                    )
                }
            } else {
                Artwork(covers.firstOrNull(), contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = RoundedCornerShape(ImmersiveHome.SHELF_RADIUS))
            }
        }
        Image(
            painterResource(R.drawable.kalena_logo_white),
            contentDescription = null,
            // In the corner, clear of the covers (they start 18 dp in) and of the card's rounded corner.
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 5.dp).size(12.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) {
            Text(mix.title, style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Text(mix.subtitle, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp), color = Color.White.copy(alpha = 0.78f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A cover of a shelf (157 pt, ≈ 6 pt corners) with its title and subtitle at 13 pt, as Apple's. */
@Composable
fun ShelfItem(
    artwork: ArtworkRef?,
    title: String,
    subtitle: String,
    description: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = Sonora.colors
    Column(
        Modifier
            .width(ImmersiveHome.SHELF_WIDTH)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick, onLongClickLabel = if (onLongClick != null) "Más opciones" else null)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Artwork(artwork, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = RoundedCornerShape(ImmersiveHome.SHELF_RADIUS))
        Spacer(Modifier.height(ImmersiveHome.SHELF_TEXT_GAP))
        Text(title, style = shelfText(), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) Text(subtitle, style = shelfText(), color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An artist on a shelf: the round photo (initials when there is none) and the name. */
@Composable
fun ShelfArtist(artist: Artist, onClick: () -> Unit, subtitle: String? = null) {
    val colors = Sonora.colors
    Column(
        Modifier
            .width(ImmersiveHome.SHELF_WIDTH)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = com.rubengb.kalena.ui.components.rememberCardMenu(com.rubengb.kalena.ui.components.MenuTarget.OfArtist(artist)), onLongClickLabel = "Más opciones")
            .semantics(mergeDescendants = true) { contentDescription = artist.name },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(artist.artwork, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = CircleShape, monogram = artist.name)
        Spacer(Modifier.height(ImmersiveHome.SHELF_TEXT_GAP))
        Text(artist.name, style = shelfText(), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) Text(subtitle, style = shelfText(), color = colors.textSecondary, maxLines = 1)
    }
}

@Composable
private fun shelfText() = MaterialTheme.typography.bodySmall.copy(fontSize = ImmersiveHome.SHELF_TEXT, lineHeight = ImmersiveHome.SHELF_TEXT * 1.3f)
