package com.rubengb.kalena.ui.home

import com.rubengb.kalena.ui.components.RefreshIndicator
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

import androidx.compose.ui.semantics.contentDescription

import androidx.compose.ui.semantics.clearAndSetSemantics

import androidx.compose.foundation.background
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Radio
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.graphicsLayer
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
import com.rubengb.kalena.ui.material.materialAlbumShelf
import com.rubengb.kalena.ui.material.materialArtistShelf
import com.rubengb.kalena.ui.material.materialSongShelf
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

    // Style Material: what comes from Kalena's own listening history («Tu semana», «Un día como
    // hoy») and the pinned stations («Tus emisoras»), as the prototype's Inicio.
    val material = Sonora.visual.material
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    // Kept in the view model, so coming back to Inicio (e.g. from an album opened out of one of its
    // cards) shows it at once exactly as it was: loaded again here, «Tu semana» came in a moment
    // later and moved every card under it, so the page going back into its card landed off it
    // (Rubén's video, 3-nov).
    val extras = vm.materialExtras
    // Both styles since 3.3.0 (Galaxy has «Tu semana» and «Un día como hoy» too).
    // Inicio's playlists: only the ones chosen for this mode (Jorge, 8-dic; both styles).
    val here = com.rubengb.kalena.ui.components.rememberPlaylistsHere()
    LaunchedEffect(state.feed) {
        val fresh = loadMaterialHomeExtras(container)
        if (fresh != vm.materialExtras) vm.materialExtras = fresh
    }

    com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest { vm.listState.animateScrollToItem(0) }
    // Material 3 Expressive's loading indicator in Material (16-dic), as the pages'.
    val pull = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = vm::refresh, modifier = Modifier.fillMaxSize(), state = pull, indicator = { RefreshIndicator(pull, state.refreshing) }) {
        val favoritesOn = Sonora.visual.favorites
        // Galaxy in One UI 9 (3.17.5, Jorge 27-dic: «Galaxy tiene que representar One UI»): One UI's page
        // colour, the top washed in what plays, and the page fading out at the top as it scrolls.
        val oneUi = Sonora.visual.galaxyNew
        val (pageScroll, scrolled) = rememberPageScroll(vm.listState)
        androidx.compose.runtime.CompositionLocalProvider(LocalGalaxyHomeLook provides if (oneUi) GalaxyHomeLook.ONEUI else GalaxyHomeLook.TODAY, LocalRisen provides vm.risen) {
        Box(Modifier.fillMaxSize().then(if (oneUi) Modifier.background(OneUi.page).nestedScroll(pageScroll) else Modifier)) {
        // (Only what plays, as Biblioteca: the same colour going from one tab to the other.)
        // As Samsung Health (Jorge, 30-dic): dark, in a soft gradient of the colour of what plays.
        // The aurora C (Jorge, 30-dic): the cover of what plays, blurred and turning; nothing playing, the page's gradient.
        if (oneUi) com.rubengb.kalena.ui.theme.CoverAurora(
            player.current?.artwork, light = !Sonora.colors.isDark,
            paused = com.rubengb.kalena.ui.theme.coverAuroraPaused(),
            fallback = { OneUiHealthBackdrop(com.rubengb.kalena.ui.theme.rememberArtworkColors(player.current?.artwork).vibrant) },
        )
        // The new Material (Rubén, 16-nov): the colours of what plays as a light at the top of
        // Inicio, standing still behind the page: MainScaffold's, behind every tab (its route is lit).
        // (No fade at the top since 3.21.0: Jorge, 30-dic, «este difuminado quítalo».)
        LazyColumn(Modifier.fillMaxSize(), state = vm.listState, contentPadding = contentPadding) {
            item(key = "header") {
                // Profile is reached from its tab (the user's photo in the bar), not from here.
                HomeHeader(if (Sonora.visual.material) settings.materialHomeHeader else settings.homeHeader)
            }

            val feed = state.feed?.let { f -> f.copy(playlists = here(f.playlists)) }
            when {
                feed == null && state.loading -> item(key = "loading") { HomeSkeleton() }
                feed == null && state.error != null -> item(key = "error") { ErrorState(state.error!!, onRetry = vm::refresh) }
                feed != null -> {
                    if (feed.isEmpty) {
                        item(key = "empty") {
                            EmptyState(
                                "Tu biblioteca está vacía",
                                "Aquí aparecerá tu música.",
                            )
                        }
                    }
                    if (material) {
                        materialHome(feed, extras, stations, compact,
                            sections = settings.homeSections, favorites = favoritesOn,
                            onPlaySongs = { songs, i, ctx -> container.player.play(songs, i, ctx, keepShuffle = true) },
                            onPlaylist = navigator::openPlaylist,
                            onSeeAllPlaylists = { navigator.openLibrary() },
                            onQuick = { q ->
                                when (q.kind) {
                                    ContextType.ARTIST -> navigator.openArtist(q.id)
                                    ContextType.PLAYLIST -> navigator.openPlaylist(q.id)
                                    else -> navigator.openAlbum(q.id)
                                }
                            },
                            playingContextId = player.currentContext?.id,
                            onPlayMix = playMix,
                            onPlayWeek = { i -> container.player.play(extras.week, i, PlaybackContext(ContextType.QUEUE, title = "Tu semana"), keepShuffle = true) },
                            onAlbum = navigator::openAlbum,
                            onArtist = navigator::openArtist,
                            onStation = { st -> container.player.playRadio(stations, stations.indexOfFirst { it.uuid == st.uuid }.coerceAtLeast(0)) },
                        )
                    } else galaxyHome(feed, extras, stations, settings.homeSections, favoritesOn, compact,
                        onPlaySongs = { songs, index, ctx -> container.player.play(songs, index, ctx, keepShuffle = true) },
                        onSongMore = { sheetSong = it }, onAlbum = navigator::openAlbum, onArtist = navigator::openArtist,
                        onPlaylist = navigator::openPlaylist, onSeeAllPlaylists = { navigator.openLibrary() }, onPlayMix = playMix,
                        onQuick = { q ->
                            when (q.kind) {
                                ContextType.ARTIST -> navigator.openArtist(q.id)
                                ContextType.PLAYLIST -> navigator.openPlaylist(q.id)
                                else -> navigator.openAlbum(q.id)
                            }
                        },
                        onPlayWeek = { i -> container.player.play(extras.week, i, PlaybackContext(ContextType.QUEUE, title = "Tu semana"), keepShuffle = true) },
                        onStation = { st -> container.player.playRadio(stations, stations.indexOfFirst { it.uuid == st.uuid }.coerceAtLeast(0)) },
                        playingContextId = player.currentContext?.id, playingId = player.current?.id,
                        widgets = oneUi, onAllStations = { navigator.openRadio() })
                    item(key = "bottom_space") { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
        // (No band over the aurora, nor a fade at the top: Jorge, 30-dic.)
        }
        }
    }
}

/**
 * Galaxy's Inicio: the same sections as Material's [materialHome], in its order and with its names
 * (Jorge, 27-dic: «me gustaría que tuviera las mismas secciones que Material, que si cambio de estilo
 * solo note diferencia de diseño, no de uso»): «Descubre en tu biblioteca» goes with the mixes in
 * «Hecho para ti», as there. If Material's order changes, this one changes with it.
 */
internal val GalaxyHomeOrder = listOf(
    HomeSection.QUICK_ACCESS, HomeSection.SMART_MIXES, HomeSection.NEW_FOR_YOU, HomeSection.ESSENTIALS, HomeSection.RADIOS,
    HomeSection.WEEK, HomeSection.FORGOTTEN_FAVORITES, HomeSection.ON_THIS_DAY, HomeSection.PLAYLISTS, HomeSection.STATIONS,
    HomeSection.RECENT_ALBUMS, HomeSection.RECENTLY_ADDED, HomeSection.ARTIST_OF_DAY, HomeSection.RECENT_ARTISTS, HomeSection.MOST_PLAYED,
    HomeSection.RECENT_PLAYED, HomeSection.FAVORITES, HomeSection.FORGOTTEN, HomeSection.DECADE, HomeSection.REDISCOVER, HomeSection.UNDISCOVERED,
)

internal fun androidx.compose.foundation.lazy.LazyListScope.galaxyHome(
    feed: HomeFeed, extras: MaterialHomeExtras, stations: List<com.rubengb.kalena.data.radio.RadioStation>, sections: Set<HomeSection>,
    favorites: Boolean, compact: Boolean,
    onPlaySongs: (List<Song>, Int, PlaybackContext) -> Unit, onSongMore: (Song) -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit,
    onPlaylist: (String) -> Unit, onSeeAllPlaylists: () -> Unit, onPlayMix: (SmartMix) -> Unit, onQuick: (QuickItem) -> Unit,
    onPlayWeek: (Int) -> Unit, onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit, playingContextId: String?, playingId: String?,
    /** One UI's Inicio in widgets (3.20.0); off: the sections as before. */
    widgets: Boolean = false,
    onAllStations: () -> Unit = {},
) {
    if (widgets) {
        oneUiWidgetHome(feed, extras, stations, sections, favorites, compact, onPlaySongs, onSongMore, onAlbum, onArtist, onPlaylist,
            onSeeAllPlaylists, onPlayMix, onQuick, onPlayWeek, onStation, playingContextId, playingId, onAllStations)
        return
    }
    // «Hecho para ti» as Material's: «Descubre» first, then the mixes, each with its own switch.
    val mixes = if (HomeSection.SMART_MIXES in sections) feed.smartMixes else emptyList()
    val made = listOfNotNull(feed.discover?.takeIf { HomeSection.DISCOVER in sections }) + mixes
    // «Vuelve a escuchar» leaves out what is in Accesos rápidos only when those are shown, as Material.
    val shown = feed.copy(smartMixes = made, discover = null, quickAccess = if (HomeSection.QUICK_ACCESS in sections) feed.quickAccess else emptyList())
    for (section in GalaxyHomeOrder) {
        if (section == HomeSection.SMART_MIXES) { if (made.isEmpty()) continue } else if (section !in sections) continue
        when (section) {
            HomeSection.WEEK, HomeSection.ON_THIS_DAY, HomeSection.ARTIST_OF_DAY, HomeSection.STATIONS ->
                galaxyExtraSection(section, shown, extras, stations, onPlayWeek = onPlayWeek, onSongMore = onSongMore,
                    onAlbum = onAlbum, onArtist = onArtist, onStation = onStation, playingId = playingId)
            else -> homeSection(section, shown, favorites = favorites, onSongClick = onPlaySongs, onSongMore = onSongMore, navigatorAlbum = onAlbum,
                navigatorArtist = onArtist, navigatorPlaylist = onPlaylist, onSeeAllPlaylists = onSeeAllPlaylists, onPlayMix = onPlayMix,
                onQuick = onQuick, playingContextId = playingContextId, columns = if (compact) 2 else 4)
        }
    }
}

/**
 * Galaxy's One UI Inicio in widgets (Jorge, 30-dic, his mock-up): the same sections as Material, each its own
 * shape; two small ones side by side. The ones with no widget of their own keep their card of 3.19.50.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.oneUiWidgetHome(
    feed: HomeFeed, extras: MaterialHomeExtras, stations: List<com.rubengb.kalena.data.radio.RadioStation>, sections: Set<HomeSection>,
    favorites: Boolean, compact: Boolean,
    onPlaySongs: (List<Song>, Int, PlaybackContext) -> Unit, onSongMore: (Song) -> Unit, onAlbum: (String) -> Unit, onArtist: (String) -> Unit,
    onPlaylist: (String) -> Unit, onSeeAllPlaylists: () -> Unit, onPlayMix: (SmartMix) -> Unit, onQuick: (QuickItem) -> Unit,
    onPlayWeek: (Int) -> Unit, onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit, playingContextId: String?, playingId: String?,
    onAllStations: () -> Unit,
) {
    fun on(s: HomeSection) = s in sections
    val quick = if (on(HomeSection.QUICK_ACCESS)) feed.quickAccess else emptyList()
    val shown = feed.copy(quickAccess = quick)
    val mixes = if (on(HomeSection.SMART_MIXES)) feed.smartMixes.filter { favorites || it.source !is MixSource.Favorites } else emptyList()
    val discover = feed.discover?.takeIf { on(HomeSection.DISCOVER) }
    val forgotten = feed.forgottenFavorites.takeIf { on(HomeSection.FORGOTTEN_FAVORITES) && it.isNotEmpty() }
    val day = extras.onThisDay?.takeIf { on(HomeSection.ON_THIS_DAY) }
    val myStations = stations.takeIf { on(HomeSection.STATIONS) && it.isNotEmpty() }

    if (quick.isNotEmpty()) item(key = "w_quick") {
        OneUiWide { m -> Box(m.clip(RoundedCornerShape(28.dp)).background(OneUi.card).padding(vertical = 16.dp)) { OneUiQuickIcons(quick, wide = !compact, playingContextId, onQuick) } }
    }
    if (mixes.isNotEmpty()) item(key = "w_mixes") {
        Column(Modifier.homePanel(card = false)) {
            SectionHeader("Hecho para ti", subtitle = "Mezclas personalizadas de tu biblioteca")
            OneUiHero(mixes, !compact, onPlayMix)
            Spacer(Modifier.height(10.dp))
        }
    }
    // The widgets' cells (null: that section off or empty).
    val favCell: (@Composable (Modifier) -> Unit)? = forgotten?.let { list -> { m: Modifier -> OneUiSongSquare(HomeSection.FORGOTTEN_FAVORITES.title, list, m,
        onPlay = { k -> onPlaySongs(list, k, PlaybackContext(ContextType.QUEUE, title = HomeSection.FORGOTTEN_FAVORITES.title)) }, onLongClick = onSongMore) } }
    val discoverCell: (@Composable (Modifier) -> Unit)? = discover?.let { d -> { m: Modifier -> OneUiMixSquare(HomeSection.DISCOVER.title, d, m, onPlayMix) } }
    val radioCell: (@Composable (Modifier) -> Unit)? = feed.radios.takeIf { on(HomeSection.RADIOS) && it.isNotEmpty() }?.let { r ->
        { m: Modifier -> OneUiRadioWide(HomeSection.RADIOS.title, r.map { it.mix }, m, onPlayMix) } }
    val weekCell: (@Composable (Modifier) -> Unit)? = extras.week.takeIf { on(HomeSection.WEEK) && it.isNotEmpty() }?.let { w ->
        { m: Modifier -> OneUiWeekWidget(HomeSection.WEEK.title, w, m, onPlayWeek, onSongMore, wide = !compact) } }
    val dayCell: (@Composable (Modifier) -> Unit)? = day?.let { d -> { m: Modifier -> OneUiDaySquare(HomeSection.ON_THIS_DAY.title, d.year, d.album, d.art, m) { onAlbum(d.albumId) } } }
    val stationsCell: (@Composable (Modifier) -> Unit)? = myStations?.let { list -> { m: Modifier -> OneUiStations(HomeSection.STATIONS.title, list, m, onStation, onAllStations) } }
    val newOn = on(HomeSection.NEW_FOR_YOU) && feed.newForYou.isNotEmpty()
    val essentials = if (on(HomeSection.ESSENTIALS)) feed.essentials.map { essentialsMix(it) } else emptyList()

    if (compact) {
        // A phone: two small ones side by side, the wide ones across (Jorge's mock-up).
        // «Radios para ti» before «Descubre», as on a tablet (Jorge, 31-dic: swap them).
        if (radioCell != null) item(key = "w_radios") { OneUiRow(listOf(radioCell to 1f)) }
        if (favCell != null || discoverCell != null) item(key = "w_pair1") { OneUiPair(favCell, discoverCell, height = scaled(214.dp)) }
        if (newOn) item(key = "w_new") { OneUiAlbumBento(HomeSection.NEW_FOR_YOU.title, "Últimas incorporaciones de tus artistas", feed.newForYou, wide = !compact, onAlbum = onAlbum) }
        if (weekCell != null) item(key = "w_week") { OneUiRow(listOf(weekCell to 1f)) }
        if (essentials.isNotEmpty()) item(key = "w_essentials") { OneUiEssentials(essentials, onPlayMix) }
        // Both: two squares. «Tus emisoras» alone: its wide row (a square stretched across looked odd).
        if (dayCell != null && stationsCell != null) item(key = "w_pair2") { OneUiPair(dayCell, stationsCell, height = scaled(196.dp)) }
        else if (dayCell != null) item(key = "w_pair2") { OneUiPair(dayCell, null, height = scaled(196.dp)) }
        else if (stationsCell != null) item(key = "w_stations") { OneUiRow(listOf(stationsCell to 1f)) }
    } else {
        // A tablet: four shares across, two squares and a wide one in a row.
        if (favCell != null || discoverCell != null || radioCell != null) item(key = "w_row1") { OneUiRow(listOf(favCell to 1f, radioCell to 2f, discoverCell to 1f), height = scaled(214.dp)) /* Radios beside Favoritos, Descubre at the end (Jorge, 31-dic) */ }
        if (newOn) item(key = "w_new") { OneUiAlbumBento(HomeSection.NEW_FOR_YOU.title, "Últimas incorporaciones de tus artistas", feed.newForYou, wide = !compact, onAlbum = onAlbum) }
        if (weekCell != null || dayCell != null || stationsCell != null) item(key = "w_row2") { OneUiRow(listOf(weekCell to 2f, dayCell to 1f, stationsCell to 1f), height = scaled(290.dp)) }
        if (essentials.isNotEmpty()) item(key = "w_essentials") { OneUiEssentials(essentials, onPlayMix) }
    }
    if (on(HomeSection.PLAYLISTS) && feed.playlists.isNotEmpty()) item(key = "w_playlists") {
        Column {
            // (Its title in line with the tiles: the widgets' side, less the header's own 20 dp.)
            val inset = 20.dp - widgetSide()
            Box(Modifier.layout { m, c ->
                val d = inset.roundToPx()
                val p = m.measure(c.copy(minWidth = 0, maxWidth = (c.maxWidth + 2 * d).coerceAtLeast(0)))
                layout(c.maxWidth, p.height) { p.place(-d, 0) }
            }) { SectionHeader(HomeSection.PLAYLISTS.title, onSeeAll = onSeeAllPlaylists) }
            OneUiPlaylistTiles(feed.playlists, onPlaylist)
        }
    }
    // The rest, with their cards (as 3.19.50), in Galaxy's order.
    val done = setOf(HomeSection.QUICK_ACCESS, HomeSection.SMART_MIXES, HomeSection.DISCOVER, HomeSection.FORGOTTEN_FAVORITES, HomeSection.RADIOS,
        HomeSection.NEW_FOR_YOU, HomeSection.WEEK, HomeSection.ESSENTIALS, HomeSection.ON_THIS_DAY, HomeSection.STATIONS, HomeSection.PLAYLISTS)
    for (section in GalaxyHomeOrder) {
        if (section in done || section !in sections) continue
        when (section) {
            HomeSection.ARTIST_OF_DAY -> galaxyExtraSection(section, shown, extras, stations, onPlayWeek = onPlayWeek, onSongMore = onSongMore,
                onAlbum = onAlbum, onArtist = onArtist, onStation = onStation, playingId = playingId)
            else -> homeSection(section, shown, favorites = favorites, onSongClick = onPlaySongs, onSongMore = onSongMore, navigatorAlbum = onAlbum,
                navigatorArtist = onArtist, navigatorPlaylist = onPlaylist, onSeeAllPlaylists = onSeeAllPlaylists, onPlayMix = onPlayMix,
                onQuick = onQuick, playingContextId = playingContextId, columns = if (compact) 2 else 4)
        }
    }
}

/** A widget row's height, grown with the system's text size (the review: big text cut its last rows). */
@Composable
private fun scaled(h: androidx.compose.ui.unit.Dp) = h * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)

/** «Esenciales de tus artistas» in the widgets: its card, the artists in circles (the approved mock-up). */
@Composable
private fun OneUiEssentials(mixes: List<SmartMix>, onPlayMix: (SmartMix) -> Unit) {
    // A «colour» card in the tone of the first artist (between «Tu semana», glass, and the squares).
    val side = widgetSide()
    Column(Modifier.oneUiAppear().padding(start = side, end = side, top = 6.dp, bottom = 6.dp).oneUiTone(mixes.firstOrNull()?.covers?.firstOrNull(), hero = true).padding(top = 6.dp, bottom = 2.dp)) {
    // White on the deep tone, in the light theme too.
    androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.theme.LocalSonoraColors provides com.rubengb.kalena.ui.theme.DarkSonoraColors.copy(accent = com.rubengb.kalena.ui.theme.Sonora.colors.accent)) {
        SectionHeader(HomeSection.ESSENTIALS.title, subtitle = "Los éxitos de tus artistas más escuchados")
        // All of them fit (a tablet): spread across the card (Jorge, 30-dic), else the carousel.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (112.dp * mixes.size + 14.dp * (mixes.size - 1) + 40.dp <= maxWidth) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly) {
                    mixes.forEach { OneUiEssentialRound(it, onClick = { onPlayMix(it) }) }
                }
            } else Carousel(mixes, key = { it.key }, spacing = 14.dp) { OneUiEssentialRound(it, onClick = { onPlayMix(it) }) }
        }
        Spacer(Modifier.height(16.dp))
    }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.homeSection(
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
                Column(Modifier.homePanel(card = false)) {
                    QuickAccessGrid(feed.quickAccess, columns, playingContextId, onQuick)
                    Spacer(Modifier.height(18.dp))
                }
            }
        }
        HomeSection.SMART_MIXES -> if (feed.smartMixes.isNotEmpty()) {
            // «Favoritos» off: no «Tus favoritas al azar».
            val mixes = if (favorites) feed.smartMixes else feed.smartMixes.filter { it.source !is MixSource.Favorites }
            if (mixes.isNotEmpty()) item(key = "smart_mixes") {
                Column(Modifier.homePanel(card = false)) {
                    SectionHeader("Hecho para ti", subtitle = "Mezclas personalizadas de tu biblioteca")
                    // Galaxy's tablet (Jorge, 21-dic, as Material's of 3.8.5): three wide mixes across the row
                    // when each still has 380 dp, else two; decided on the width the window will settle at
                    // (the player's panel may be opening), so the row never jumps halfway.
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) OneUiHero(mixes, columns > 2, onPlayMix)
                    else if (columns > 2 && com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val gap = 14.dp
                        val settled = maxWidth + LocalWidthToCome.current
                        val across = if ((settled - 40.dp - gap * 2) / 3 >= 380.dp) 3 else 2
                        val cardW = (maxWidth - 40.dp - gap * (across - 1)) / across
                        Carousel(mixes, key = { it.key }, spacing = gap) { GalaxyWideMixCard(it, cardW, onClick = { onPlayMix(it) }) }
                    } else Carousel(mixes, key = { it.key }) { SmartMixCard(it, onClick = { onPlayMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        // 22-dic, Inicio «tipo app de streaming» (Rubén): the same sections as Material, in Galaxy's look.
        HomeSection.DISCOVER -> feed.discover?.let { d ->
            item(key = "discover") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title, subtitle = "Canciones sin escuchar, según tu estilo")
                    Carousel(listOf(d), key = { it.key }) { SmartMixCard(it, onClick = { onPlayMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.NEW_FOR_YOU -> if (feed.newForYou.isNotEmpty()) {
            item(key = "new_for_you") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title, subtitle = "Últimas incorporaciones de tus artistas")
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) OneUiTwoRows(feed.newForYou, navigatorAlbum)
                    else Carousel(feed.newForYou, key = { "nfy" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.ESSENTIALS -> if (feed.essentials.isNotEmpty()) {
            item(key = "essentials") {
                val mixes = remember(feed.essentials) { feed.essentials.map { essentialsMix(it) } }
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title, subtitle = "Los éxitos de tus artistas más escuchados")
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) Carousel(mixes, key = { it.key }, spacing = 12.dp) { OneUiEssential(it, onClick = { onPlayMix(it) }) }
                    else Carousel(feed.essentials.map { essentialsMix(it) }, key = { it.key }) { SmartMixCard(it, onClick = { onPlayMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RADIOS -> if (feed.radios.isNotEmpty()) {
            item(key = "radios") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title, subtitle = "Emisoras basadas en tu música")
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) Carousel(feed.radios.map { it.mix }, key = { it.key }, spacing = 12.dp) { OneUiWideCard(it, onClick = { onPlayMix(it) }) }
                    else Carousel(feed.radios.map { it.mix }, key = { it.key }) { SmartMixCard(it, onClick = { onPlayMix(it) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.FORGOTTEN_FAVORITES -> if (feed.forgottenFavorites.isNotEmpty()) {
            item(key = "forgotten_favs") {
                // One UI (Jorge, 28-dic): the only band, as «El mundo del fútbol»: each song its own card, the
                // picture on top following the one in front as the row slides.
                if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) OneUiSongBand(
                    section.title, "Canciones que hace tiempo que no escuchas", feed.forgottenFavorites,
                    onClick = { k -> onSongClick(feed.forgottenFavorites, k, PlaybackContext(ContextType.QUEUE, title = section.title)) }, onLongClick = onSongMore,
                ) else Column(Modifier.homePanel()) {
                    SectionHeader(section.title, subtitle = "Canciones que hace tiempo que no escuchas")
                    Carousel(feed.forgottenFavorites, key = { "ff" + it.id }) { song ->
                        SongCard(
                            song,
                            onClick = { onSongClick(feed.forgottenFavorites, feed.forgottenFavorites.indexOf(song), PlaybackContext(ContextType.QUEUE, title = section.title)) },
                            onLongClick = { onSongMore(song) },
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.FORGOTTEN -> if (feed.forgotten.isNotEmpty()) {
            item(key = "forgotten") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title, subtitle = "Álbumes que escuchaste hace mucho")
                    Carousel(feed.forgotten, key = { "fg" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.UNDISCOVERED -> if (feed.undiscovered.isNotEmpty()) {
            item(key = "undiscovered") {
                Column(Modifier.homePanel()) {
                    SectionHeader("Sin estrenar", subtitle = "Tienen canciones que nunca has puesto")
                    Carousel(feed.undiscovered, key = { "ud" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.DECADE -> feed.decade?.let { decade ->
            item(key = "decade") {
                Column(Modifier.homePanel()) {
                    SectionHeader("Viaje en el tiempo: ${decade.label.lowercase()}", subtitle = "Álbumes de ${decade.startYear} a ${decade.startYear + 9} en tu biblioteca")
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) Carousel(decade.albums, key = { "dc" + it.id }, spacing = 12.dp) { OneUiPoster(it, onClick = { navigatorAlbum(it.id) }) }
                    else Carousel(decade.albums, key = { "dc" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RECENT_PLAYED -> if (feed.recentSongs.isNotEmpty()) {
            item(key = "recent_songs") {
                Column(Modifier.homePanel(card = false)) {
                    SectionHeader(section.title)
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) OneUiSongList(feed.recentSongs, onClick = { k -> onSongClick(feed.recentSongs, k, PlaybackContext(ContextType.QUEUE, title = section.title)) }, onLongClick = onSongMore)
                    else Carousel(feed.recentSongs, key = { it.id }) { song ->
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
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title)
                    Carousel(feed.recentAlbums.filter { it.id !in inGrid }, key = { it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RECENT_ARTISTS -> if (feed.recentArtists.isNotEmpty()) {
            item(key = "recent_artists") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title)
                    Carousel(feed.recentArtists, key = { it.id }) { ArtistCard(it, onClick = { navigatorArtist(it.id) }, width = if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) 150.dp else 128.dp) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.RECENTLY_ADDED -> if (feed.recentlyAdded.isNotEmpty()) {
            item(key = "recently_added") {
                Column(Modifier.homePanel()) {
                    SectionHeader("Nuevo en tu biblioteca")
                    Carousel(feed.recentlyAdded, key = { it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }, width = 180.dp) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.FAVORITES -> if (favorites && (feed.favoriteAlbums.isNotEmpty() || feed.favoriteSongs.isNotEmpty())) {
            item(key = "favorites") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title)
                    if (feed.favoriteAlbums.isNotEmpty()) {
                        Carousel(feed.favoriteAlbums, key = { "fa" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                        Spacer(Modifier.height(12.dp))
                    }
                    if (feed.favoriteSongs.isNotEmpty()) {
                        if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) OneUiSongList(feed.favoriteSongs, onClick = { k -> onSongClick(feed.favoriteSongs, k, PlaybackContext(ContextType.FAVORITES, title = "Favoritos")) }, onLongClick = onSongMore)
                        else Carousel(feed.favoriteSongs, key = { "fs" + it.id }) { song ->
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
                Column(Modifier.homePanel(card = false)) {
                    SectionHeader(section.title, onSeeAll = onSeeAllPlaylists)
                    // One UI: each playlist on its own glass card (Jorge, 29-dic).
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) Carousel(feed.playlists, key = { it.id }, spacing = 12.dp) {
                        Box(Modifier.oneUiGlass(RoundedCornerShape(24.dp), radius = 24.dp).padding(10.dp)) { PlaylistCard(it, onClick = { navigatorPlaylist(it.id) }, width = 150.dp) }
                    } else Carousel(feed.playlists, key = { it.id }) { PlaylistCard(it, onClick = { navigatorPlaylist(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.MOST_PLAYED -> if (feed.mostPlayed.isNotEmpty()) {
            item(key = "most_played") {
                Column(Modifier.homePanel(card = false)) {
                    SectionHeader(section.title, subtitle = "Según tus reproducciones en Jellyfin")
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) OneUiSongList(feed.mostPlayed, onClick = { k -> onSongClick(feed.mostPlayed, k, PlaybackContext(ContextType.QUEUE, title = section.title)) }, onLongClick = onSongMore)
                    else Carousel(feed.mostPlayed, key = { "mp" + it.id }) { song ->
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
                Column(Modifier.homePanel()) {
                    SectionHeader("Redescubre", subtitle = "Álbumes al azar de tu biblioteca")
                    Carousel(feed.rediscover, key = { "rd" + it.id }) { AlbumCard(it, onClick = { navigatorAlbum(it.id) }) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        else -> Unit
    }
}

/** Kalena header of Home, in the style chosen in Settings → Inicio y barra (fixed height). */
@Composable
internal fun HomeHeader(style: com.rubengb.kalena.data.settings.HomeHeaderStyle) {
    // Style Material (prototype, Rubén 2-nov: «el título Inicio quítalo y la K va en medio»): only
    // the K, centred, in the cover's colour, scrolling away with the page. No Recap here: Material
    // has «Tu mes en Kalena» in Perfil instead.
    if (Sonora.visual.material) {
        // Jorge, 4-nov: «Logo de Kalena» (Ajustes → Inicio y barra) works in Material too: the K
        // alone at the left or in the middle, or with «Kalena» beside it, in the middle or at the left.
        val centred = style == com.rubengb.kalena.data.settings.HomeHeaderStyle.LOGO_CENTERED ||
            style == com.rubengb.kalena.data.settings.HomeHeaderStyle.CENTERED
        val withText = style == com.rubengb.kalena.data.settings.HomeHeaderStyle.CENTERED ||
            style == com.rubengb.kalena.data.settings.HomeHeaderStyle.LEFT
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 20.dp)
                .semantics(mergeDescendants = true) { contentDescription = "Kalena"; heading() },
            horizontalArrangement = if (centred) Arrangement.Center else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.rubengb.kalena.ui.components.ThemedKalenaLogo(
                size = 31.dp,
                modifier = Modifier
                    // Where the opening's K lands (it hands over to this one).
                    .then(if (com.rubengb.kalena.ui.components.StartIntroState.done) Modifier else Modifier.onGloballyPositioned { c ->
                        com.rubengb.kalena.ui.components.StartIntroState.homeLogo = androidx.compose.ui.geometry.Rect(c.positionInWindow(), androidx.compose.ui.geometry.Size(c.size.width.toFloat(), c.size.height.toFloat()))
                    })
                    .graphicsLayer { alpha = if (com.rubengb.kalena.ui.components.StartIntroState.done) 1f else 0f }
                    .clearAndSetSemantics {},
            )
            if (withText) {
                Spacer(Modifier.width(10.dp))
                Text(
                    "Kalena",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
        return
    }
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
    }
}

/** «Tu semana» and «Un día como hoy» of Inicio in style Material. */
data class MaterialHomeExtras(val week: List<Song> = emptyList(), val onThisDay: com.rubengb.kalena.ui.material.HomeDay.OnThisDay? = null)

private suspend fun loadMaterialHomeExtras(container: com.rubengb.kalena.di.AppContainer): MaterialHomeExtras {
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    val now = System.currentTimeMillis()
    val log = container.listeningLog
    val recent = runCatching {
        log.month(java.time.YearMonth.from(today)) + log.month(java.time.YearMonth.from(today).minusMonths(1))
    }.getOrDefault(emptyList())
    val ids = com.rubengb.kalena.ui.material.HomeDay.week(recent, now)
    val week = if (ids.isEmpty()) emptyList() else runCatching {
        val found = container.library.songsByIds(ids).associateBy { it.id }
        ids.mapNotNull { found[it] }
    }.getOrDefault(emptyList())
    // Earlier years' listens of today's month (up to ten years back).
    val past = (1..10).flatMap { back ->
        runCatching { log.month(java.time.YearMonth.from(today.minusYears(back.toLong()))) }.getOrDefault(emptyList())
    }
    return MaterialHomeExtras(week, com.rubengb.kalena.ui.material.HomeDay.onThisDay(past, today, zone))
}

/**
 * Inicio in style Material, in the prototype's order. 3.3.0 (Jorge, 18-nov: «la única diferencia
 * entre Galaxy y Material sea el aspecto»): Galaxy's sections too, each in Material's look, and all
 * of them follow Ajustes → Inicio y barra (its switches did nothing in Material). The prototype's
 * own (Tu semana, Un día como hoy, Artista del día, Tus emisoras) have their switches too, and are
 * in Galaxy as well ([galaxyExtraSection]).
 */
// Its order and names are also Galaxy's ([GalaxyHomeOrder], Jorge 27-dic): change both together.
internal fun androidx.compose.foundation.lazy.LazyListScope.materialHome(
    feed: HomeFeed,
    extras: MaterialHomeExtras,
    stations: List<com.rubengb.kalena.data.radio.RadioStation>,
    compact: Boolean,
    onQuick: (QuickItem) -> Unit,
    playingContextId: String?,
    onPlayMix: (SmartMix) -> Unit,
    onPlayWeek: (Int) -> Unit,
    onAlbum: (String) -> Unit,
    onArtist: (String) -> Unit,
    onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit,
    sections: Set<HomeSection> = HomeSection.entries.toSet() - HomeSection.OLD,
    favorites: Boolean = true,
    onPlaySongs: (List<Song>, Int, PlaybackContext) -> Unit = { _, _, _ -> },
    onPlaylist: (String) -> Unit = {},
    onSeeAllPlaylists: () -> Unit = {},
) {
    fun on(s: HomeSection) = s in sections
    // Prototype `.recent`: 8 above, 4 below. Nothing goes above it (Rubén, 15-nov).
    if (on(HomeSection.QUICK_ACCESS) && feed.quickAccess.isNotEmpty()) item(key = "quick") {
        Box(Modifier.padding(top = 8.dp, bottom = 4.dp)) { QuickAccessGrid(feed.quickAccess, if (compact) 2 else 4, playingContextId, onQuick) }
    }
    // 22-dic, Inicio «tipo app de streaming, con la música de tu servidor» (Rubén), the look he chose
    // («me quedo con la de Apple Music»): HomeSection's order. «Favoritos» off: no «Tus favoritas al azar».
    val mixes = if (favorites) feed.smartMixes else feed.smartMixes.filter { it.source !is MixSource.Favorites }
    val made = listOfNotNull(feed.discover?.takeIf { on(HomeSection.DISCOVER) }) + (if (on(HomeSection.SMART_MIXES)) mixes else emptyList())
    if (made.isNotEmpty()) item(key = "made_for_you") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead("Hecho para ti", "Mezclas personalizadas de tu biblioteca")
            com.rubengb.kalena.ui.material.MadeForYouCarousel(made, compact, onPlayMix)
        }
    }
    if (on(HomeSection.NEW_FOR_YOU) && feed.newForYou.isNotEmpty()) item(key = "new_for_you") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead("Novedades para ti", "Últimas incorporaciones de tus artistas")
            com.rubengb.kalena.ui.material.TwoRowAlbums(feed.newForYou, compact, onAlbum)
        }
    }
    if (on(HomeSection.ESSENTIALS) && feed.essentials.isNotEmpty()) item(key = "essentials") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead("Esenciales de tus artistas", "Los éxitos de tus artistas más escuchados")
            com.rubengb.kalena.ui.material.EssentialsRow(feed.essentials, compact) { a -> onPlayMix(essentialsMix(a)) }
        }
    }
    if (on(HomeSection.RADIOS) && feed.radios.isNotEmpty()) item(key = "radios") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead("Radios para ti", "Emisoras basadas en tu música")
            com.rubengb.kalena.ui.material.RadiosRow(feed.radios, compact) { onPlayMix(it.mix) }
        }
    }
    if (on(HomeSection.WEEK) && extras.week.isNotEmpty()) item(key = "week") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead("Tu semana", "Lo más escuchado en los últimos 7 días")
            com.rubengb.kalena.ui.material.MaterialWeekList(extras.week, onPlayWeek)
        }
    }
    if (on(HomeSection.FORGOTTEN_FAVORITES) && feed.forgottenFavorites.isNotEmpty()) item(key = "forgotten_favs") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead("Favoritos olvidados", "Canciones que hace tiempo que no escuchas")
            com.rubengb.kalena.ui.material.SongPages(feed.forgottenFavorites, compact) { i ->
                onPlaySongs(feed.forgottenFavorites, i, PlaybackContext(ContextType.QUEUE, title = "Favoritos olvidados"))
            }
        }
    }
    extras.onThisDay?.takeIf { on(HomeSection.ON_THIS_DAY) }?.let { day ->
        item(key = "otd") {
            Column(Modifier.padding(bottom = 8.dp)) {
                com.rubengb.kalena.ui.material.ForYouHead("Un día como hoy")
                com.rubengb.kalena.ui.material.MaterialOnThisDay(day) { onAlbum(day.albumId) }
            }
        }
    }
    if (on(HomeSection.PLAYLISTS) && feed.playlists.isNotEmpty()) item(key = "playlists") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead(HomeSection.PLAYLISTS.title, action = "Ver todo", onAction = onSeeAllPlaylists)
            com.rubengb.kalena.ui.material.FadingRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(feed.playlists.size, key = { "pl" + feed.playlists[it].id }) { i ->
                    val p = feed.playlists[i]
                    com.rubengb.kalena.ui.material.MaterialAlbumCard(p.name, p.songCount?.let { n -> if (n == 1) "1 canción" else "$n canciones" }, p.artwork, com.rubengb.kalena.ui.components.CollectionRef(com.rubengb.kalena.ui.components.CollectionRef.Kind.PLAYLIST, p.id, p.name, null, p.artwork)) { onPlaylist(p.id) }
                }
            }
        }
    }
    if (on(HomeSection.STATIONS) && stations.isNotEmpty()) item(key = "stations") {
        Column(Modifier.padding(bottom = 8.dp)) {
            com.rubengb.kalena.ui.material.ForYouHead("Tus emisoras")
            com.rubengb.kalena.ui.material.MaterialStationsRow(stations, onStation)
        }
    }
    // The old sections, only if turned on again in Ajustes (off since 22-dic).
    if (on(HomeSection.RECENT_ALBUMS)) {
        val inGrid = if (on(HomeSection.QUICK_ACCESS)) feed.quickAccess.map { it.id }.toSet() else emptySet()
        materialAlbumShelf("again", HomeSection.RECENT_ALBUMS.title, feed.recentAlbums.filter { it.id !in inGrid }) { onAlbum(it.id) }
    }
    if (on(HomeSection.RECENTLY_ADDED)) materialAlbumShelf("new", "Nuevo en tu biblioteca", feed.recentlyAdded) { onAlbum(it.id) }
    com.rubengb.kalena.ui.material.HomeDay.ofTheDay(feed.recentArtists, java.time.LocalDate.now())?.takeIf { on(HomeSection.ARTIST_OF_DAY) }?.let { artist ->
        item(key = "spot") {
            Column(Modifier.padding(bottom = 8.dp)) {
                com.rubengb.kalena.ui.material.MaterialShelfHead("Artista del día")
                com.rubengb.kalena.ui.material.MaterialArtistOfDay(artist) { onArtist(artist.id) }
            }
        }
    }
    if (on(HomeSection.RECENT_ARTISTS)) materialArtistShelf("artists", HomeSection.RECENT_ARTISTS.title, feed.recentArtists) { onArtist(it.id) }
    if (on(HomeSection.MOST_PLAYED)) materialSongShelf("most", HomeSection.MOST_PLAYED.title, feed.mostPlayed) { i ->
        onPlaySongs(feed.mostPlayed, i, PlaybackContext(ContextType.QUEUE, title = HomeSection.MOST_PLAYED.title))
    }
    if (on(HomeSection.RECENT_PLAYED)) materialSongShelf("recent_songs", HomeSection.RECENT_PLAYED.title, feed.recentSongs) { i ->
        onPlaySongs(feed.recentSongs, i, PlaybackContext(ContextType.QUEUE, title = HomeSection.RECENT_PLAYED.title))
    }
    if (on(HomeSection.FAVORITES) && favorites) {
        if (feed.favoriteAlbums.isNotEmpty()) materialAlbumShelf("fav", HomeSection.FAVORITES.title, feed.favoriteAlbums) { onAlbum(it.id) }
        materialSongShelf("fav_songs", if (feed.favoriteAlbums.isEmpty()) HomeSection.FAVORITES.title else null, feed.favoriteSongs) { i ->
            onPlaySongs(feed.favoriteSongs, i, PlaybackContext(ContextType.FAVORITES, title = "Favoritos"))
        }
    }
    if (on(HomeSection.FORGOTTEN)) materialAlbumShelf("forgotten", HomeSection.FORGOTTEN.title, feed.forgotten) { onAlbum(it.id) }
    if (on(HomeSection.DECADE)) feed.decade?.let { d ->
        materialAlbumShelf("decade", "Viaje en el tiempo: ${d.label.lowercase()}", d.albums) { onAlbum(it.id) }
    }
    if (on(HomeSection.REDISCOVER)) materialAlbumShelf("redisc", "Redescubre", feed.rediscover) { onAlbum(it.id) }
    if (on(HomeSection.UNDISCOVERED)) materialAlbumShelf("unplayed", "Sin estrenar", feed.undiscovered) { onAlbum(it.id) }
}

/** «Esenciales de…» of an artist, as a mix to play (both styles). */
internal fun essentialsMix(a: com.rubengb.kalena.domain.model.Artist) =
    SmartMix("ess_" + a.id, "Esenciales de ${a.name}", "Sus mejores canciones", MixSource.Essentials(a.id), listOfNotNull(a.artwork))

/**
 * Material's own sections in Galaxy's look (3.3.0, Jorge 18-nov: the same in both styles): «Tu
 * semana» as numbered song rows, «Un día como hoy» and «Artista del día» as glass cards, «Tus
 * emisoras» as a row of round logos.
 */
internal fun androidx.compose.foundation.lazy.LazyListScope.galaxyExtraSection(
    section: HomeSection,
    feed: HomeFeed,
    extras: MaterialHomeExtras,
    stations: List<com.rubengb.kalena.data.radio.RadioStation>,
    onPlayWeek: (Int) -> Unit,
    onSongMore: (Song) -> Unit,
    onAlbum: (String) -> Unit,
    onArtist: (String) -> Unit,
    onStation: (com.rubengb.kalena.data.radio.RadioStation) -> Unit,
    playingId: String?,
) {
    when (section) {
        HomeSection.WEEK -> if (extras.week.isNotEmpty()) {
            // One block (27-dic): as before (numbered rows) or, in One UI, its cards of rows.
            item(key = "g_week") {
                Column(Modifier.homePanel(card = false)) {
                    SectionHeader(section.title, subtitle = "Lo más escuchado en los últimos 7 días")
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) {
                        OneUiSongList(extras.week, onClick = onPlayWeek, onLongClick = onSongMore, numbered = true)
                    } else extras.week.forEachIndexed { i, song ->
                        androidx.compose.runtime.key(song.id) {
                            com.rubengb.kalena.ui.components.SongRow(
                                song = song, onClick = { onPlayWeek(i) }, onMore = { onSongMore(song) },
                                isCurrent = playingId == song.id, leadingNumber = i + 1, bare = true,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.ON_THIS_DAY -> extras.onThisDay?.let { day ->
            item(key = "g_otd") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title, subtitle = "Lo que escuchabas este día en ${day.year}")
                    GalaxyFeatureCard(day.art, round = false, kicker = day.year.toString(), title = day.album, subtitle = day.artist) { onAlbum(day.albumId) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.ARTIST_OF_DAY -> com.rubengb.kalena.ui.material.HomeDay.ofTheDay(feed.recentArtists, java.time.LocalDate.now())?.let { artist ->
            item(key = "g_spot") {
                Column(Modifier.homePanel(card = false)) {
                    SectionHeader(section.title)
                    if (LocalGalaxyHomeLook.current == GalaxyHomeLook.ONEUI) OneUiArtistBand(artist) { onArtist(artist.id) }
                    else GalaxyFeatureCard(artist.artwork, round = true, kicker = "Hoy", title = artist.name, subtitle = null) { onArtist(artist.id) }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        HomeSection.STATIONS -> if (stations.isNotEmpty()) {
            item(key = "g_stations") {
                Column(Modifier.homePanel()) {
                    SectionHeader(section.title)
                    Carousel(stations, key = { "st" + it.uuid }) { st ->
                        Column(
                            Modifier.width(96.dp).clip(RoundedCornerShape(18.dp)).clickable(role = androidx.compose.ui.semantics.Role.Button) { onStation(st) }.padding(vertical = 4.dp),
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        ) {
                            com.rubengb.kalena.ui.components.Artwork(
                                com.rubengb.kalena.data.radio.Radio.song(st).artwork, contentDescription = null,
                                modifier = Modifier.size(84.dp), size = com.rubengb.kalena.ui.components.ArtSize.SMALL, shape = androidx.compose.foundation.shape.CircleShape,
                                placeholderIcon = androidx.compose.material.icons.Icons.Rounded.Radio, iconBehind = false,
                            )
                            Text(st.shownName, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        else -> Unit
    }
}

/** A wide glass card with a picture, a small accent line, a title and a line under it (Galaxy). */
@Composable
private fun GalaxyFeatureCard(art: com.rubengb.kalena.domain.model.ArtworkRef?, round: Boolean, kicker: String, title: String, subtitle: String?, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        // At most 560 wide (review of 3.3.0: edge to edge on a tablet).
        Modifier.padding(horizontal = 20.dp).widthIn(max = 560.dp).fillMaxWidth().glass(com.rubengb.kalena.ui.theme.KalenaShapes.container)
            .clip(com.rubengb.kalena.ui.theme.KalenaShapes.container).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick).padding(14.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        com.rubengb.kalena.ui.components.Artwork(
            art, contentDescription = null, modifier = Modifier.size(96.dp), size = com.rubengb.kalena.ui.components.ArtSize.MEDIUM,
            shape = if (round) androidx.compose.foundation.shape.CircleShape else com.rubengb.kalena.ui.theme.KalenaShapes.art, monogram = if (round) title else null,
        )
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(kicker, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.accent)
            Text(title, style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.titleLarge, title), color = Sonora.colors.textPrimary, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Sonora.colors.textSecondary, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

/** 3.8.5: how much the window's width will still change before the player's panel settles (MainScaffold). */
val LocalWidthToCome = androidx.compose.runtime.compositionLocalOf { 0.dp }
