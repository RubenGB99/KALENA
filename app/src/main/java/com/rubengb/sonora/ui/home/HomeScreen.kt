package com.rubengb.sonora.ui.home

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
import com.rubengb.sonora.core.Outcome
import com.rubengb.sonora.core.formatDuration
import com.rubengb.sonora.core.outcome
import com.rubengb.sonora.data.repository.HomeFeed
import com.rubengb.sonora.data.settings.HomeSection
import com.rubengb.sonora.domain.model.ContextType
import com.rubengb.sonora.domain.model.PlaybackContext
import com.rubengb.sonora.domain.model.Song
import com.rubengb.sonora.player.PlayerUiState
import com.rubengb.sonora.ui.components.AlbumCard
import com.rubengb.sonora.ui.components.ArtSize
import com.rubengb.sonora.ui.components.ArtistCard
import com.rubengb.sonora.ui.components.Artwork
import com.rubengb.sonora.ui.components.ArtworkBackdrop
import com.rubengb.sonora.ui.components.Carousel
import com.rubengb.sonora.ui.components.EmptyState
import com.rubengb.sonora.ui.components.ErrorState
import com.rubengb.sonora.ui.components.LoadingState
import com.rubengb.sonora.ui.components.HomeSkeleton
import com.rubengb.sonora.ui.components.MixCard
import com.rubengb.sonora.ui.components.PlaylistCard
import com.rubengb.sonora.ui.components.SectionHeader
import com.rubengb.sonora.ui.components.SongActionsSheet
import com.rubengb.sonora.ui.components.SongCard
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalMessenger
import com.rubengb.sonora.ui.navigation.LocalNavigator
import com.rubengb.sonora.ui.profile.UserAvatar
import com.rubengb.sonora.ui.components.SonoraWordmark
import com.rubengb.sonora.ui.navigation.LayoutClass
import com.rubengb.sonora.ui.navigation.LocalLayoutClass
import com.rubengb.sonora.data.repository.MixSource
import com.rubengb.sonora.data.repository.QuickItem
import com.rubengb.sonora.data.repository.SmartMix
import com.rubengb.sonora.ui.theme.Sonora
import com.rubengb.sonora.ui.theme.glass
import com.rubengb.sonora.ui.theme.rememberArtworkColors
import kotlinx.coroutines.launch
import java.time.LocalTime

@Composable
fun HomeScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: HomeViewModel = viewModel { HomeViewModel(container.library, container.sync, container.queuePersistence) }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val profile by container.users.profile.collectAsStateWithLifecycle()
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
                        val single = (mix.source as? MixSource.Genres)?.ids?.singleOrNull()
                        val ctx = if (single != null) PlaybackContext(ContextType.GENRE, single, mix.title)
                        else PlaybackContext(ContextType.MIX, null, mix.title)
                        container.player.play(r.value, 0, ctx)
                    }
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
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
                    for (section in HomeSection.entries) {
                        if (section !in settings.homeSections) continue
                        homeSection(section, feed, onSongClick = { songs, index, ctx ->
                            container.player.play(songs, index, ctx)
                        }, onSongMore = { sheetSong = it }, navigatorAlbum = navigator::openAlbum, navigatorArtist = navigator::openArtist,
                            navigatorPlaylist = navigator::openPlaylist,
                            onMix = { seed ->
                                scope.launch {
                                    when (val r = outcome { container.library.instantMix(seed.itemId) }) {
                                        is Outcome.Success ->
                                            if (r.value.isEmpty()) messenger.show("Jellyfin no ha podido generar esta mezcla")
                                            else container.player.play(r.value, 0, PlaybackContext(ContextType.MIX, seed.itemId, seed.title))
                                        is Outcome.Failure -> messenger.show(r.error.message)
                                    }
                                }
                            },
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
    onSongClick: (List<Song>, Int, PlaybackContext) -> Unit,
    onSongMore: (Song) -> Unit,
    navigatorAlbum: (String) -> Unit,
    navigatorArtist: (String) -> Unit,
    navigatorPlaylist: (String) -> Unit,
    onMix: (com.rubengb.sonora.data.repository.MixSeed) -> Unit,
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
            item(key = "smart_mixes") {
                Column {
                    SectionHeader(section.title, subtitle = "Creadas al momento con tu propia música")
                    Carousel(feed.smartMixes, key = { it.key }) { SmartMixCard(it, onClick = { onPlayMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.MOODS -> if (feed.moods.isNotEmpty()) {
            item(key = "moods") {
                Column {
                    SectionHeader(section.title, subtitle = "Según los géneros de tu biblioteca")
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
        HomeSection.MIXES -> if (feed.mixes.isNotEmpty()) {
            item(key = "mixes") {
                Column {
                    SectionHeader(section.title, subtitle = "Generadas por Jellyfin a partir de tus artistas recientes")
                    Carousel(feed.mixes, key = { it.itemId }) { MixCard(it, onClick = { onMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.FAVORITES -> if (feed.favoriteAlbums.isNotEmpty() || feed.favoriteSongs.isNotEmpty()) {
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

/** Kalena header of Home, in the style chosen in Settings → Pantalla de inicio (fixed height). */
@Composable
private fun HomeHeader(style: com.rubengb.sonora.data.settings.HomeHeaderStyle) {
    val centered = style == com.rubengb.sonora.data.settings.HomeHeaderStyle.LOGO_CENTERED ||
        style == com.rubengb.sonora.data.settings.HomeHeaderStyle.CENTERED
    val withText = style == com.rubengb.sonora.data.settings.HomeHeaderStyle.CENTERED ||
        style == com.rubengb.sonora.data.settings.HomeHeaderStyle.LEFT
    androidx.compose.animation.Crossfade(targetState = centered to withText, label = "homeHeader") { (c, t) ->
        Box(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 10.dp)
                .height(44.dp),
            contentAlignment = if (c) Alignment.Center else Alignment.CenterStart,
        ) {
            SonoraWordmark(home = true, showText = t)
        }
    }
}
