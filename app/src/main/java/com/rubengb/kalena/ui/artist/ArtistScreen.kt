package com.rubengb.kalena.ui.artist

import com.rubengb.kalena.ui.home.oneUiGlass
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.PushPin
import com.rubengb.kalena.ui.components.pressScale
import androidx.compose.material.icons.rounded.MoreVert
import com.rubengb.kalena.ui.theme.glass
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.HideImage
import com.rubengb.kalena.data.artwork.forArtist
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.repository.ArtistDetail
import com.rubengb.kalena.data.repository.LibraryRepository
import com.rubengb.kalena.data.sync.LibraryEvent
import com.rubengb.kalena.data.sync.SyncManager
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerConnection
import com.rubengb.kalena.ui.components.AlbumCard
import com.rubengb.kalena.ui.components.ArtistCard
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
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.foundation.layout.size
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.components.loadInto
import com.rubengb.kalena.ui.components.PullToRefresh
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberArtworkColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ArtistViewModel(
    private val library: LibraryRepository,
    private val player: PlayerConnection,
    sync: SyncManager,
    private val artistId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(DetailState<ArtistDetail>())
    val state: StateFlow<DetailState<ArtistDetail>> = _state.asStateFlow()
    private var job: Job? = null

    init {
        load()
        viewModelScope.launch {
            sync.events.collect { if (it is LibraryEvent.Changed || it == LibraryEvent.FullRefresh) load() }
        }
    }

    /**
     * Every song of theirs, the most heard first; not read yet (false), or it could not be (true, null).
     * Kept here (3.12.5): read by the page itself, coming back from an album it was empty for a moment
     * and everything under it moved.
     */
    var ownSongs by mutableStateOf<Pair<Boolean, List<Song>?>>(false to null)
        private set
    private var songsJob: Job? = null

    fun load() {
        job = viewModelScope.loadInto(_state, job) { library.artist(artistId) }
        songsJob?.cancel()
        songsJob = viewModelScope.launch {
            when (val r = outcome { library.artistSongsMostPlayed(artistId) }) {
                is Outcome.Success -> ownSongs = true to r.value
                is Outcome.Failure -> ownSongs = true to ownSongs.second
            }
        }
    }

    /** The small play on the latest album's card: the album from its first song. */
    fun playAlbum(album: com.rubengb.kalena.domain.model.Album, onError: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = outcome { library.albumSongs(album.id) }) {
                is Outcome.Success -> if (r.value.isEmpty()) onError("Este álbum no tiene canciones disponibles")
                else player.play(r.value, 0, PlaybackContext(ContextType.ALBUM, album.id, album.title))
                is Outcome.Failure -> onError(r.error.message)
            }
        }
    }

    /** "Play" on an artist plays the whole available catalogue, in album order or shuffled. */
    fun playCatalogue(shuffle: Boolean, name: String, onError: (String) -> Unit) {
        viewModelScope.launch {
            when (val r = outcome { library.artistSongs(artistId, shuffle) }) {
                is Outcome.Success -> if (r.value.isEmpty()) onError("Este artista no tiene canciones disponibles")
                else player.play(r.value, 0, PlaybackContext(ContextType.ARTIST, artistId, name), shuffle = shuffle)
                is Outcome.Failure -> onError(r.error.message)
            }
        }
    }
}

@Composable
fun ArtistScreen(artistId: String, contentPadding: PaddingValues, showBack: Boolean = true) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val vm: ArtistViewModel = viewModel(key = "artist_$artistId") { ArtistViewModel(container.library, container.player, container.sync, artistId) }
    val state by vm.state.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    var showFullBio by remember { mutableStateOf(false) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }

    val detail = state.data
    when {
        detail == null && state.loading -> DetailSkeleton(circular = true)
        detail == null -> state.error?.let { ErrorState(it, onRetry = vm::load) }
        else -> {
            val artist = detail.artist
            val colors = rememberArtworkColors(artist.backdrop ?: artist.artwork)
            val isFav = rememberIsFavorite(artist.id, artist.isFavorite)
            val mixScope = androidx.compose.runtime.rememberCoroutineScope()
            val artistMix: () -> Unit = {
                mixScope.launch {
                    val songs = runCatching { container.library.instantMix(artist.id) }.getOrDefault(emptyList())
                    if (songs.isEmpty()) messenger.show("No hay canciones para la mezcla de ${artist.name}")
                    else container.player.play(songs, 0, com.rubengb.kalena.domain.model.PlaybackContext(com.rubengb.kalena.domain.model.ContextType.MIX, artist.id, "Mezcla de ${artist.name}"))
                }
            }
            val settings by container.settings.settings.collectAsStateWithLifecycle()
            // As Apple Music shows it (2.17.0): its picture, logo and colours when it has the artist.
            var look by remember(artist.id) { mutableStateOf<com.rubengb.kalena.data.artwork.ArtistLook?>(null) }
            // «Quitar imágenes de Apple Music» (3.6.9): a question to Apple under way starts again (and gives nothing).
            var appleGone by remember(artist.id) { mutableStateOf(0) }
            // Administrators (2.17.4): what Jellyfin lacks or Apple Music changed is saved there too.
            val profile by container.users.profile.collectAsStateWithLifecycle()
            val keepUpToDate = settings.appleSync && profile?.isAdministrator == true
            if (settings.appleLooks || keepUpToDate) {
                androidx.compose.runtime.LaunchedEffect(artist.id, keepUpToDate, appleGone) {
                    val found = container.appleLooks.artist(
                        artist.id, artist.name, (detail.albums + detail.singlesAndEps).map { it.title },
                        songs = detail.topSongs.map { it.title },
                    )
                    look = found?.forArtist(artist.id)
                    if (found != null && keepUpToDate) container.artistPhotos.syncOne(artist, found)
                }
            }
            val apple = settings.appleLooks
            // «Cambiar foto» (Jorge, 10-nov): administrators only, as the other edits.
            val changePhoto = com.rubengb.kalena.ui.edit.rememberChangeCover(artist.id, song = false, artist = true, onDone = vm::load)
            val removeApple = com.rubengb.kalena.ui.edit.rememberRemoveApplePictures(artist.id, artist.name) { look = null; appleGone++; vm.load() }
            val admin = profile?.isAdministrator == true
            // «Modo inmersivo» (Rubén, 15-oct): the header's latest looks only when it is on.
            val immersive = settings.immersiveMode
            val phoneVideo = immersive && settings.artistVideoPhone
            // «Galaxia» (Jorge's note of 14-oct): the photo in a circle, glows behind, black below.
            val galaxy = settings.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY
            val page = if (galaxy) {
                com.rubengb.kalena.ui.theme.GalaxyBlack
            } else if (immersive) {
                // The page's colour comes from the photo shown at the top (Rubén, 15-oct): Apple
                // Music's when it has one, else Jellyfin's; Apple's own colour only until it is read.
                val wideHero = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
                val shownApple = heroApplePicture(look, wideHero, phoneVideo)
                val startTone = (look?.header?.bgColor ?: look?.photo?.bgColor)?.toLongOrNull(16)?.let { Color((0xFF000000 or it).toInt()) }
                val photoStart = com.rubengb.kalena.ui.theme.ArtworkColors.Default.let { it.copy(tone = startTone ?: it.tone) }
                val photoColors = if (shownApple != null) {
                    com.rubengb.kalena.ui.theme.rememberUrlColors(shownApple.url(96), photoStart)
                } else {
                    rememberArtworkColors(heroJellyfinPicture(artist, wideHero), fallback = photoStart)
                }
                pageTone(photoColors.tone)
            } else {
                pageTone(look?.header?.bgColor ?: look?.photo?.bgColor, colors.dominant)
            }
            val meta = listOfNotNull(
                detail.albums.size.takeIf { it > 0 }?.let { com.rubengb.kalena.core.pluralEs(it, "álbum", "álbumes") },
                detail.singlesAndEps.size.takeIf { it > 0 }?.let { com.rubengb.kalena.core.pluralEs(it, "single o EP", "singles y EPs") },
            ).joinToString(" · ")
            // Pull down to read the page again from Jellyfin (Jorge's note of 19-oct, point 1).
            PullToRefresh(onRefresh = vm::load, refreshedWith = detail) {
                // Galaxy: the aurora of its own cover behind the whole page (Jorge, 30-dic).
                com.rubengb.kalena.ui.theme.GalaxyCoverGround(artist.artwork)
                // Galaxy (Jorge, 12-nov, as Material since 3.1.12): every song of the artist, also
                // the others' they take part in, newest album first, each with all its artists under
                // it, as Spotify; elsewhere the most heard.
                // Galaxy: the artist's own songs, the most heard first (3.10.0, Rubén, 22-dic). Until they arrive
                // no songs are shown: the top songs first and these a moment later swapped the list in front of you
                // (Jorge's tablet video, 22-dic). If they cannot be read, the top songs.
                val ownSongs = vm.ownSongs
                val songs = when {
                    !galaxy -> detail.topSongs
                    !ownSongs.first -> emptyList()
                    else -> ownSongs.second?.takeIf { it.isNotEmpty() } ?: detail.topSongs
                }
                // Galaxy on a tablet (Jorge, 30-dic): the cover and its buttons on the left, what it has on the right.
                val twoPane = com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew && com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT && !com.rubengb.kalena.ui.material.LocalLibraryPane.current
                val heroPane: @androidx.compose.runtime.Composable () -> Unit = {
                    if (apple) run {
                        ArtistHero(
                            artist = artist,
                            look = look,
                            page = page,
                            meta = meta,
                            onBack = if (showBack) navigator::back else null,
                            // «Cambiar foto» in a ⋮ menu, in a glass circle as the back button (Jorge, 11-nov).
                            topActions = { ArtistMoreButton(artist, if (admin) changePhoto else null, if (admin) removeApple else null) },
                            phoneVideo = phoneVideo,
                            immersive = immersive,
                            galaxy = galaxy,
                        ) {
                            // Shuffle, play and the heart, under the logo (Rubén, 13-oct).
                            HeroRoundButton("Aleatorio", onClick = { vm.playCatalogue(true, artist.name, messenger::show) }) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            // White with a black triangle, as Apple Music's (Rubén, 13-oct).
                            HeroPlayButton(onClick = { vm.playCatalogue(false, artist.name, messenger::show) })
                            // 3.3.0 (as Material's): the artist's mix — their songs and others like them.
                            if (galaxy) HeroRoundButton("Mezcla de ${artist.name}: sus canciones y otras parecidas", onClick = artistMix) {
                                Icon(Icons.Rounded.Sensors, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            if (Sonora.visual.favorites) {
                                HeroRoundButton(if (isFav) "Quitar de favoritos" else "Añadir a favoritos", onClick = { toggleFavorite(artist.id, isFav) }) {
                                    com.rubengb.kalena.ui.components.FavoriteIcon(
                                        isFavorite = isFav,
                                        contentDescription = if (isFav) "En favoritos" else "No está en favoritos",
                                        tint = Color.White,
                                        activeTint = Sonora.colors.accent,
                                    )
                                }
                            }
                        }
                    } else run {
                        DetailHero(
                            artwork = artist.artwork,
                            colors = colors,
                            title = artist.name,
                            subtitle = null,
                            meta = meta,
                            onBack = if (showBack) navigator::back else null,
                            circular = true,
                            placeholderIcon = Icons.Rounded.Person,
                            monogram = artist.name,
                            galaxy = galaxy,
                            topActions = {
                                FavoriteIconButton(isFav, onToggle = { toggleFavorite(artist.id, isFav) })
                                ArtistMoreButton(artist, if (admin) changePhoto else null, if (admin) removeApple else null)
                            },
                        ) {
                            PlayButton(onClick = { vm.playCatalogue(false, artist.name, messenger::show) })
                            ShuffleButton(onClick = { vm.playCatalogue(true, artist.name, messenger::show) })
                            // Over the page's own background here (light in the light theme).
                            if (galaxy) HeroRoundButton("Mezcla de ${artist.name}: sus canciones y otras parecidas", onClick = artistMix) {
                                Icon(Icons.Rounded.Sensors, contentDescription = null, tint = Sonora.colors.textPrimary, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                // Galaxy on a tablet with little to show (Jorge, 1-ene, option A: «Demi Lovato» left the right card
                // almost empty): «Aparece en» and «Artistas similares» fill it (not on a phone: Jorge, 11-nov).
                val fillUp = twoPane && ownSongs.first && songs.size <= SONGS_PER_COLUMN && (detail.albums.size + detail.singlesAndEps.size) <= 3
                androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                if (twoPane) androidx.compose.foundation.layout.Column(Modifier.width(380.dp).fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(bottom = contentPadding.calculateBottomPadding())) {
                    androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalLayoutClass provides com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) { heroPane() }
                }
                LazyColumn(
                    Modifier.weight(1f).then(if (twoPane) Modifier.statusBarsPadding().padding(top = 8.dp, end = 24.dp, bottom = 12.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(28.dp)).background(com.rubengb.kalena.ui.home.OneUi.card) else Modifier).fillMaxSize().then(
                        if ((galaxy && !com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) || (!galaxy && apple)) Modifier.background(page) else Modifier,
                    ),
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
                ) {
                    if (!twoPane) item(key = "hero") { heroPane() }
                    else item(key = "top") { androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp)) }
                    // The artist's song and album added last, in cards like Apple Music's latest
                    // release (Rubén, 13-oct): tapping one opens its album, its small play plays it.
                    // Jorge, 11-nov: no «latest» cards in Galaxy.
                    if (!galaxy && (detail.latest != null || detail.latestAlbum != null)) {
                        item(key = "latest") {
                            val latest = detail.latest
                            val album = detail.latestAlbum
                            LatestCards(
                                song = latest,
                                album = album,
                                onOpenSong = { latest?.let { s -> s.albumId?.let(navigator::openAlbum) ?: navigator.openSong(s.id) } },
                                onPlaySong = { latest?.let { s -> container.player.play(listOf(s), 0, PlaybackContext(ContextType.ARTIST, artist.id, artist.name)) } },
                                onOpenAlbum = { album?.let { navigator.openAlbum(it.id) } },
                                onPlayAlbum = { album?.let { vm.playAlbum(it, messenger::show) } },
                            )
                        }
                    }
                    if (songs.isNotEmpty()) {
                        // Always «Canciones», with no line under it (Rubén, 13-oct).
                        item(key = "top_header") { SectionHeader("Canciones") }
                        // Columns of four, side by side: swipe right to left for the next four (as in
                        // Apple Music, Rubén 13-oct). The next column peeks in at the edge.
                        item(key = "top_songs") {
                            val pages = songs.chunked(SONGS_PER_COLUMN)
                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                                // Tablet (and Móvil in landscape): columns no wider than a phone's, so
                                // two or three show side by side instead of one stretched across.
                                val columnWidth = minOf(if (pages.size > 1) maxWidth - NEXT_COLUMN_PEEK else maxWidth, MAX_COLUMN_WIDTH)
                                // One column per swipe, however hard (a pager), as in Apple Music; the last
                                // one stops at the right edge, with the one before it peeking in.
                                val pagerState = androidx.compose.foundation.pager.rememberPagerState { pages.size }
                                androidx.compose.foundation.pager.HorizontalPager(
                                    state = pagerState,
                                    pageSize = androidx.compose.foundation.pager.PageSize.Fixed(columnWidth),
                                    beyondViewportPageCount = 1,
                                    verticalAlignment = androidx.compose.ui.Alignment.Top,
                                    key = { "top_page_$it" },
                                ) { p ->
                                    val column = pages[p]
                                    // 3.24.0 (Jorge, 2-ene): each column a grey group with fine lines (One UI's SmartThings).
                                    val gGroup = com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew
                                    Column(Modifier.width(columnWidth).then(if (gGroup && !twoPane) Modifier.padding(horizontal = 8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp)).background(com.rubengb.kalena.ui.home.OneUi.card).padding(vertical = 4.dp) else Modifier)) {
                                        column.forEachIndexed { i, song ->
                                            val index = p * SONGS_PER_COLUMN + i
                                            // No swipe actions here: a sideways swipe moves the columns
                                            // (queue and favourite stay in «⋮» and the long press).
                                            SongRow(
                                                song = song,
                                                onClick = {
                                                    container.player.play(songs, index, PlaybackContext(ContextType.ARTIST, artist.id, artist.name), keepShuffle = true)
                                                },
                                                onMore = { sheetSong = song },
                                                isCurrent = player.current?.id == song.id,
                                                isPlaying = player.isPlaying,
                                                isFavorite = favorites[song.id] ?: song.isFavorite,
                                                // «Artist · year» under each title, rows a little denser, no
                                                // duration or marks (Apple Music).
                                                subtitle = listOfNotNull(song.artistLine.ifBlank { null }, song.year?.toString()).joinToString(" · "),
                                                compact = true,
                                                bare = true,
                                                // Jorge, 10-nov: the playlist marks here too, and long
                                                // names move instead of «…».
                                                marksWhenBare = true,
                                                marquee = true,
                                                background = if (gGroup) androidx.compose.ui.graphics.Color.Transparent else if (galaxy || apple) page else Sonora.colors.background,
                                            )
                                            // A thin line between songs, from where the text starts.
                                            if (i < column.lastIndex) {
                                                androidx.compose.material3.HorizontalDivider(
                                                    Modifier.padding(start = 74.dp, end = 20.dp),
                                                    thickness = if (gGroup) 1.dp else 0.5.dp,
                                                    color = if (gGroup) com.rubengb.kalena.ui.home.OneUi.line else Sonora.colors.divider,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Galaxy: «Álbumes» with the singles and EPs too, only the artist's own (as Material).
                    // Also the shared ones (Jorge, 12-nov, as Material since 3.1.12).
                    val albumsShown = if (galaxy) detail.albums + detail.singlesAndEps else detail.albums
                    if (albumsShown.isNotEmpty()) {
                        item(key = "albums") {
                            Column {
                                SectionHeader("Álbumes")
                                Carousel(albumsShown, key = { it.id }) { AlbumCard(it, onClick = { navigator.openAlbum(it.id) }) }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                    if (!galaxy && detail.singlesAndEps.isNotEmpty()) {
                        item(key = "singles") {
                            Column {
                                SectionHeader("Singles y EPs")
                                Carousel(detail.singlesAndEps, key = { it.id }) { AlbumCard(it, onClick = { navigator.openAlbum(it.id) }, width = 140.dp) }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                    if ((!galaxy || fillUp) && detail.appearsOn.isNotEmpty()) {
                        item(key = "appears") {
                            Column {
                                SectionHeader("Aparece en")
                                Carousel(detail.appearsOn, key = { it.id }) { AlbumCard(it, onClick = { navigator.openAlbum(it.id) }, width = 140.dp) }
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                    }
                    if (!galaxy && !artist.overview.isNullOrBlank()) {
                        item(key = "bio") {
                            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                                Text("Biografía", style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    artist.overview,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Sonora.colors.textSecondary,
                                    maxLines = if (showFullBio) Int.MAX_VALUE else 5,
                                )
                                TextButton(onClick = { showFullBio = !showFullBio }) { Text(if (showFullBio) "Ver menos" else "Ver más") }
                            }
                        }
                    }
                    // Jorge, 11-nov: no «Artistas similares» in Galaxy.
                    if ((!galaxy || fillUp) && detail.similar.isNotEmpty()) {
                        item(key = "similar") {
                            Column {
                                SectionHeader("Artistas similares")
                                Carousel(detail.similar, key = { it.id }) { ArtistCard(it, onClick = { navigator.openArtist(it.id) }) }
                            }
                        }
                    }
                }
                }
            }
        }
    }
}

/** Songs in each column of «Canciones»; the next column is reached by swiping. */
private const val SONGS_PER_COLUMN = 4

/** How much of the next column of songs shows at the right edge. */
private val NEXT_COLUMN_PEEK = 56.dp

/** Widest column of songs (about a phone's width). */
private val MAX_COLUMN_WIDTH = 420.dp

/**
 * The artist's ⋮, in a glass circle as the back button (Jorge, 11-nov): «Fijar arriba» (as
 * Material's) and, for administrators, «Cambiar foto».
 */
@Composable
private fun ArtistMoreButton(artist: com.rubengb.kalena.domain.model.Artist, onChangePhoto: (() -> Unit)?, onRemoveApple: (() -> Unit)? = null) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { container.libraryPins.load() } }
    val pinned = pins.any { it.kind == "artist" && it.id == artist.id }
    var open by remember { mutableStateOf(false) }
    androidx.compose.foundation.layout.Box {
        val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        androidx.compose.material3.IconButton(
            onClick = { open = true },
            modifier = Modifier.pressScale(source, pressedScale = 0.92f).glass(androidx.compose.foundation.shape.CircleShape, strength = 0.8f),
            interactionSource = source,
        ) {
            Icon(androidx.compose.material.icons.Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = Color.White)
        }
        com.rubengb.kalena.ui.components.KalenaMenu(open, onDismissRequest = { open = false }, header = null) {
            com.rubengb.kalena.ui.components.DropdownMenuItem(
                text = { Text(if (pinned) "Desfijar" else "Fijar arriba") },
                onClick = {
                    open = false
                    val art = artist.artwork
                    scope.launch {
                        val pin = com.rubengb.kalena.data.library.LibraryPins.Pin("artist", artist.id, artist.name, art?.itemId, art?.tag, art?.type ?: "Primary", null)
                        messenger.show(when (container.libraryPins.toggle(pin)) {
                            com.rubengb.kalena.data.library.LibraryPins.Toggle.PINNED -> "${artist.name} fijado arriba"
                            com.rubengb.kalena.data.library.LibraryPins.Toggle.UNPINNED -> "${artist.name} ya no está fijado"
                            com.rubengb.kalena.data.library.LibraryPins.Toggle.FULL -> "Puedes fijar hasta 8. Quita uno para fijar otro"
                        })
                    }
                },
                leadingIcon = { Icon(if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, contentDescription = null) },
            )
            if (onChangePhoto != null) com.rubengb.kalena.ui.components.DropdownMenuItem(
                text = { Text("Cambiar foto") },
                onClick = { open = false; onChangePhoto() },
                leadingIcon = { Icon(Icons.Rounded.AddAPhoto, contentDescription = null) },
            )
            // «Quitar imágenes de Apple Music» (3.6.9, Jorge, 26-nov), as Material's.
            if (onRemoveApple != null) com.rubengb.kalena.ui.components.DropdownMenuItem(
                text = { Text("Quitar imágenes de Apple Music") },
                onClick = { open = false; onRemoveApple() },
                leadingIcon = { Icon(Icons.Rounded.HideImage, contentDescription = null) },
            )
        }
    }
}
