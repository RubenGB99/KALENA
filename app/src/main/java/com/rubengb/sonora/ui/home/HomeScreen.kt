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
import com.rubengb.sonora.ui.components.MixCard
import com.rubengb.sonora.ui.components.PlaylistCard
import com.rubengb.sonora.ui.components.SectionHeader
import com.rubengb.sonora.ui.components.SongActionsSheet
import com.rubengb.sonora.ui.components.SongCard
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalMessenger
import com.rubengb.sonora.ui.navigation.LocalNavigator
import com.rubengb.sonora.ui.profile.UserAvatar
import com.rubengb.sonora.ui.theme.Sonora
import com.rubengb.sonora.ui.theme.glass
import com.rubengb.sonora.ui.theme.rememberArtworkColors
import kotlinx.coroutines.launch
import java.time.LocalTime

@Composable
fun HomeScreen(onOpenProfile: () -> Unit, contentPadding: PaddingValues) {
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

    val name = settings.localDisplayName ?: profile?.name ?: container.sessionManager.activeSession()?.userName.orEmpty()
    val greeting = when (LocalTime.now().hour) {
        in 6..13 -> "Buenos días"
        in 14..20 -> "Buenas tardes"
        else -> "Buenas noches"
    }

    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            item(key = "greeting") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(greeting, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textSecondary)
                        Text(
                            name.ifBlank { "Inicio" },
                            style = MaterialTheme.typography.headlineLarge,
                            color = Sonora.colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    UserAvatar(
                        size = 44.dp,
                        modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Abrir perfil", onClick = onOpenProfile),
                    )
                }
            }

            val feed = state.feed
            when {
                feed == null && state.loading -> item(key = "loading") { LoadingState() }
                feed == null && state.error != null -> item(key = "error") { ErrorState(state.error!!, onRetry = vm::refresh) }
                feed != null -> {
                    if (player.hasMedia && HomeSection.CONTINUE in settings.homeSections) {
                        item(key = "continue") { ContinueCard(player) }
                    }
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
                            onSeeAllPlaylists = { navigator.openLibrary() })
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
) {
    when (section) {
        HomeSection.CONTINUE -> Unit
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
        HomeSection.RECENT_ALBUMS -> if (feed.recentAlbums.isNotEmpty()) {
            item(key = "recent_albums") {
                Column {
                    SectionHeader(section.title)
                    Carousel(feed.recentAlbums, key = { it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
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

/** Hero card to resume the last queue (restored even after the app was closed). */
@Composable
private fun ContinueCard(player: PlayerUiState) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val song = player.current ?: return
    val colors = rememberArtworkColors(song.artwork)
    val position by container.player.position.collectAsStateWithLifecycle()
    Box(
        Modifier
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(150.dp)
            .glass(RoundedCornerShape(26.dp), strength = 1.2f)
            .clickable(role = Role.Button, onClickLabel = "Abrir reproductor") { navigator.openPlayer() }
    ) {
        ArtworkBackdrop(song.artwork, colors, fadeTo = Color.Transparent)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent))))
        Row(Modifier.fillMaxSize().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(118.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(16.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (player.isPlaying) "Sonando ahora" else "Continuar escuchando",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.75f),
                )
                Text(song.title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!player.isPlaying && position > 0) {
                    Text(
                        "Desde ${formatDuration(position)}" + (player.currentContext?.title?.let { " · $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FilledIconButton(
                onClick = { container.player.togglePlayPause() },
                modifier = Modifier.size(52.dp),
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Color.Black),
            ) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (player.isPlaying) "Pausar" else "Reanudar",
                )
            }
        }
    }
}
