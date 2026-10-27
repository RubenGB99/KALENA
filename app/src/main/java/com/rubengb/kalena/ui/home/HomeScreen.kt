package com.rubengb.kalena.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.repository.HomeFeed
import com.rubengb.kalena.data.settings.HomeSection
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.components.AlbumCard
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.ArtistCard
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.ArtworkBackdrop
import com.rubengb.kalena.ui.components.Carousel
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.HomeSkeleton
import com.rubengb.kalena.ui.components.PlaylistCard
import com.rubengb.kalena.ui.components.SectionHeader
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongCard
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.profile.UserAvatar
import com.rubengb.kalena.ui.components.SonoraWordmark
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.ui.theme.rememberArtworkColors
import kotlinx.coroutines.launch
import java.time.LocalTime

@Composable
fun HomeScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: HomeViewModel = viewModel { HomeViewModel(container.library, container.sync, container.queuePersistence) }
    val live by vm.state.collectAsStateWithLifecycle()
    // The opening animation zooms into Inicio once it has something to show.
    LaunchedEffect(live.loading) { if (!live.loading) com.rubengb.kalena.ui.components.StartIntroState.markReady() }
    // While it moves, Inicio stays as it was when it started: the fresh one from Jellyfin (it comes
    // a moment later, in the middle of the animation) rebuilt the whole screen under the logo and
    // the animation stopped for an instant (Rubén, 21-oct). It comes in once the animation ends.
    val state = com.rubengb.kalena.ui.components.heldDuringIntro(live)
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val player = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val profile = com.rubengb.kalena.ui.components.heldDuringIntro(container.users.profile.collectAsStateWithLifecycle().value)
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    val scope = rememberCoroutineScope()

    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }

    val compact = LocalLayoutClass.current == LayoutClass.COMPACT
    val playMix: (SmartMix) -> Unit = { mix ->
        scope.launch {
            when (val r = outcome { container.library.mixSongs(mix.source) }) {
                is Outcome.Success ->
                    if (r.value.isEmpty()) messenger.show("No hay canciones para «${mix.title}»")
                    else {
                        container.player.play(r.value, 0, PlaybackContext(ContextType.MIX, null, mix.title))
                    }
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }

    com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest { vm.listState.animateScrollToItem(0) }
    // Inmersivo (Rubén, 27-oct): the sections change each time Kalena is opened (HomeSession); a new
    // session starts Inicio from the top, so it never opens halfway through a section that moved.
    val immersive = !Sonora.visual.galaxy
    val seed by HomeSession.seed.collectAsStateWithLifecycle()
    val extras by vm.extras.collectAsStateWithLifecycle()
    val hour = remember(seed) { LocalTime.now().hour }
    val firstSeed = remember { seed }
    LaunchedEffect(seed) { if (seed != firstSeed) vm.listState.scrollToItem(0) }
    val feedReady = state.feed != null
    LaunchedEffect(immersive, feedReady, seed) {
        val f = state.feed
        if (immersive && f != null) vm.ensureExtras(f, seed)
    }
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        val favoritesOn = Sonora.visual.favorites
        LazyColumn(Modifier.fillMaxSize(), state = vm.listState, contentPadding = contentPadding) {
            item(key = "header") {
                // Profile is reached from its tab (the user's photo in the bar), not from here.
                HomeHeader(settings.homeHeader)
            }

            val feed = state.feed
            when {
                feed == null && state.loading -> item(key = "loading") { HomeSkeleton() }
                feed == null && state.error != null -> item(key = "error") { ErrorState(state.error!!, onRetry = vm::refresh) }
                feed != null -> {
                    if (feed.isEmpty) {
                        item(key = "empty") {
                            EmptyState(
                                "Tu biblioteca está vacía",
                                "Cuando Jellyfin tenga música (o empieces a escuchar), aparecerá aquí.",
                            )
                        }
                    }
                    if (immersive) {
                        val actions = HomeActions(
                            playSongs = { songs, index, ctx -> container.player.play(songs, index, ctx) },
                            songMore = { sheetSong = it },
                            openAlbum = navigator::openAlbum,
                            openArtist = navigator::openArtist,
                            openPlaylist = navigator::openPlaylist,
                            seeAllPlaylists = { navigator.openLibrary() },
                            playMix = playMix,
                            openQuick = { q ->
                                when (q.kind) {
                                    ContextType.ARTIST -> navigator.openArtist(q.id)
                                    ContextType.PLAYLIST -> navigator.openPlaylist(q.id)
                                    else -> navigator.openAlbum(q.id)
                                }
                            },
                        )
                        for (section in homeOrder(settings.homeSections, seed)) {
                            immersiveHomeSection(
                                section, feed, extras?.takeIf { it.seed == seed }, favoritesOn, actions,
                                playingContextId = player.currentContext?.id,
                                columns = if (compact) 2 else 4,
                                hour = hour,
                            )
                        }
                    } else for (section in HomeSection.entries) {
                        if (section !in settings.homeSections) continue
                        homeSection(section, feed, favorites = favoritesOn, onSongClick = { songs, index, ctx ->
                            container.player.play(songs, index, ctx)
                        }, onSongMore = { sheetSong = it }, navigatorAlbum = navigator::openAlbum, navigatorArtist = navigator::openArtist,
                            navigatorPlaylist = navigator::openPlaylist,
                            onSeeAllPlaylists = { navigator.openLibrary() },
                            onPlayMix = playMix,
                            onQuick = { q ->
                                when (q.kind) {
                                    ContextType.ARTIST -> navigator.openArtist(q.id)
                                    ContextType.PLAYLIST -> navigator.openPlaylist(q.id)
                                    else -> navigator.openAlbum(q.id)
                                }
                            },
                            playingContextId = player.currentContext?.id,
                            columns = if (compact) 2 else 4)
                    }
                    item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.homeSection(
    section: HomeSection,
    feed: HomeFeed,
    /** «Favoritos» on (off: no favourites section nor «Tus favoritas al azar»). */
    favorites: Boolean,
    onSongClick: (List<Song>, Int, PlaybackContext) -> Unit,
    onSongMore: (Song) -> Unit,
    navigatorAlbum: (String) -> Unit,
    navigatorArtist: (String) -> Unit,
    navigatorPlaylist: (String) -> Unit,
    onSeeAllPlaylists: () -> Unit,
    onPlayMix: (SmartMix) -> Unit,
    onQuick: (QuickItem) -> Unit,
    playingContextId: String?,
    columns: Int,
) {
    when (section) {
        HomeSection.QUICK_ACCESS -> if (feed.quickAccess.isNotEmpty()) {
            item(key = "quick") {
                Column {
                    QuickAccessGrid(feed.quickAccess, columns, playingContextId, onQuick)
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
        HomeSection.SMART_MIXES -> if (feed.smartMixes.isNotEmpty()) {
            // «Favoritos» off: no «Tus favoritas al azar».
            val mixes = if (favorites) feed.smartMixes else feed.smartMixes.filter { it.source !is MixSource.Favorites }
            if (mixes.isNotEmpty()) item(key = "smart_mixes") {
                Column {
                    SectionHeader(section.title, subtitle = "Creadas al momento con tu propia música")
                    Carousel(mixes, key = { it.key }) { SmartMixCard(it, onClick = { onPlayMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.MOODS -> if (feed.moods.isNotEmpty()) {
            item(key = "moods") {
                Column {
                    SectionHeader(section.title, subtitle = "Música para cada momento")
                    Carousel(feed.moods, key = { it.key }, spacing = 12.dp) { MoodCard(it, onClick = { onPlayMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.FORGOTTEN -> if (feed.forgotten.isNotEmpty()) {
            item(key = "forgotten") {
                Column {
                    SectionHeader(section.title, subtitle = "Álbumes que escuchaste hace mucho")
                    Carousel(feed.forgotten, key = { "fg" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.UNDISCOVERED -> if (feed.undiscovered.isNotEmpty()) {
            item(key = "undiscovered") {
                Column {
                    SectionHeader(section.title, subtitle = "Tienen canciones que nunca has puesto")
                    Carousel(feed.undiscovered, key = { "ud" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.DECADE -> feed.decade?.let { decade ->
            item(key = "decade") {
                Column {
                    SectionHeader("Viaje en el tiempo: ${decade.label.lowercase()}", subtitle = "Álbumes de ${decade.startYear} a ${decade.startYear + 9} en tu biblioteca")
                    Carousel(decade.albums, key = { "dc" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RECENT_PLAYED -> if (feed.recentSongs.isNotEmpty()) {
            item(key = "recent_songs") {
                Column {
                    SectionHeader(section.title)
                    Carousel(feed.recentSongs, key = { it.id }) { song ->
                        SongCard(
                            song,
                            onClick = {
                                onSongClick(feed.recentSongs, feed.recentSongs.indexOf(song), PlaybackContext(ContextType.QUEUE, title = section.title))
                            },
                            onLongClick = { onSongMore(song) },
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RECENT_ALBUMS -> if (feed.recentAlbums.size > feed.quickAccess.count { it.kind == ContextType.ALBUM }) {
            item(key = "recent_albums") {
                val inGrid = feed.quickAccess.map { it.id }.toSet()
                Column {
                    SectionHeader(section.title)
                    Carousel(feed.recentAlbums.filter { it.id !in inGrid }, key = { it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RECENT_ARTISTS -> if (feed.recentArtists.isNotEmpty()) {
            item(key = "recent_artists") {
                Column {
                    SectionHeader(section.title)
                    Carousel(feed.recentArtists, key = { it.id }) { ArtistCard(it, onClick = { navigatorArtist(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RECENTLY_ADDED -> if (feed.recentlyAdded.isNotEmpty()) {
            item(key = "recently_added") {
                Column {
                    SectionHeader(section.title)
                    Carousel(feed.recentlyAdded, key = { it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }, width = 180.dp) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.FAVORITES -> if (favorites && (feed.favoriteAlbums.isNotEmpty() || feed.favoriteSongs.isNotEmpty())) {
            item(key = "favorites") {
                Column {
                    SectionHeader(section.title)
                    if (feed.favoriteAlbums.isNotEmpty()) {
                        Carousel(feed.favoriteAlbums, key = { "fa" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (feed.favoriteSongs.isNotEmpty()) {
                        Carousel(feed.favoriteSongs, key = { "fs" + it.id }) { song ->
                            SongCard(
                                song,
                                onClick = {
                                    onSongClick(feed.favoriteSongs, feed.favoriteSongs.indexOf(song), PlaybackContext(ContextType.FAVORITES, title = "Favoritos"))
                                },
                                onLongClick = { onSongMore(song) },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.PLAYLISTS -> if (feed.playlists.isNotEmpty()) {
            item(key = "playlists") {
                Column {
                    SectionHeader(section.title, onSeeAll = onSeeAllPlaylists)
                    Carousel(feed.playlists, key = { it.id }) { PlaylistCard(it, onClick = { navigatorPlaylist(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.MOST_PLAYED -> if (feed.mostPlayed.isNotEmpty()) {
            item(key = "most_played") {
                Column {
                    SectionHeader(section.title, subtitle = "Según tus reproducciones en Jellyfin")
                    Carousel(feed.mostPlayed, key = { "mp" + it.id }) { song ->
                        SongCard(
                            song,
                            onClick = { onSongClick(feed.mostPlayed, feed.mostPlayed.indexOf(song), PlaybackContext(ContextType.QUEUE, title = section.title)) },
                            onLongClick = { onSongMore(song) },
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        // Inmersivo's own sections (Galaxy keeps its Inicio as it was).
        HomeSection.ON_THIS_DAY, HomeSection.FOR_THIS_HOUR, HomeSection.ARTIST_SPOTLIGHT, HomeSection.BECAUSE_YOU_LISTENED -> Unit
        HomeSection.REDISCOVER -> if (feed.rediscover.isNotEmpty()) {
            item(key = "rediscover") {
                Column {
                    SectionHeader(section.title, subtitle = "Álbumes al azar de tu biblioteca")
                    Carousel(feed.rediscover, key = { "rd" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** Kalena header of Home, in the style chosen in Settings → Inicio y barra (fixed height). */
@Composable
private fun HomeHeader(style: com.rubengb.kalena.data.settings.HomeHeaderStyle) {
    val centered = style == com.rubengb.kalena.data.settings.HomeHeaderStyle.LOGO_CENTERED ||
        style == com.rubengb.kalena.data.settings.HomeHeaderStyle.CENTERED
    val withText = style == com.rubengb.kalena.data.settings.HomeHeaderStyle.CENTERED ||
        style == com.rubengb.kalena.data.settings.HomeHeaderStyle.LEFT
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp)) {
        androidx.compose.animation.Crossfade(
            targetState = centered to withText,
            label = "homeHeader",
            modifier = Modifier.align(Alignment.Center),
        ) { (c, t) ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                contentAlignment = if (c) Alignment.Center else Alignment.CenterStart,
            ) {
                SonoraWordmark(home = true, showText = t)
            }
        }
        // Kalena Recap, in its season (1 December – 15 January).
        com.rubengb.kalena.ui.recap.RecapHomeIcon(modifier = Modifier.align(Alignment.CenterEnd))
    }
}
