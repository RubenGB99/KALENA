package com.rubengb.kalena.ui.library

import androidx.compose.material.icons.rounded.Mic
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import com.rubengb.kalena.ui.home.oneUiGlass
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.rounded.PushPin
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.rememberCoroutineScope
import com.rubengb.kalena.data.settings.ViewConfig
import com.rubengb.kalena.data.settings.ViewMode
import com.rubengb.kalena.data.settings.ViewSection
import com.rubengb.kalena.ui.components.LocalDownloadedCollections
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import com.rubengb.kalena.ui.components.DropdownMenuItem
import com.rubengb.kalena.ui.components.FilledTonalButton
import com.rubengb.kalena.ui.components.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import com.rubengb.kalena.ui.components.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.components.AlbumCard
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.ArtistCard
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.CreatePlaylistDialog
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import com.rubengb.kalena.ui.components.LoadingState
import com.rubengb.kalena.ui.components.ListSkeleton
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.components.SongRow
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.components.reorderable
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.components.LocalDownloadedIds
import androidx.compose.material.icons.rounded.DeleteOutline

/** A one-off wish for the next Biblioteca opened (Galaxy): Álbumes, newest added first. */
object GalaxyLibraryLaunch { @Volatile var albumsByAdded = false }

/** Something the library can open (in the same pane on phones, in the detail pane on tablets). */
sealed interface LibraryTarget {
    data class Album(val id: String) : LibraryTarget
    data class Artist(val id: String) : LibraryTarget
    data class Playlist(val id: String) : LibraryTarget
}

@Composable
fun LibraryScreen(
    contentPadding: PaddingValues,
    initialSearch: String?,
    onOpen: (LibraryTarget) -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Biblioteca",
    /** Tabs shown; a single tab hides the tab row (library sections pinned to the tab bar). */
    tabs: List<LibraryTab> = LibraryTab.entries,
    initialTab: LibraryTab? = null,
    lockFavorites: Boolean = false,
) {
    val here = com.rubengb.kalena.ui.components.rememberPlaylistsHere()
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
    val scope = rememberCoroutineScope()
    val vmKey = "library_" + title + "_" + initialSearch.orEmpty()
    val vm: LibraryViewModel = viewModel(key = vmKey) {
        LibraryViewModel(
            container.library, container.playlists, container.sync, container.player, initialSearch,
            initialTab ?: tabs.first().takeIf { tabs.size == 1 }, lockFavorites,
            connected = container.endpoints.state.map { it is com.rubengb.kalena.data.network.ConnectionState.Connected },
        )
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    // The full Biblioteca shows only the sections switched on in Ajustes (Jorge, 4-nov); a page
    // pinned to the bar (one tab) always shows its own.
    val shownAny = if (tabs.size > 1) tabs.filter { it.section in settings.librarySections }.ifEmpty { tabs } else tabs
    // Galaxy in One UI (28-dic, Jorge: «que si cambio de estilo solo note diferencia de diseño no de uso»):
    // Material's sections, in its order, with «Todo» first and «Descargadas» last.
    val oneUi = Sonora.visual.galaxyNew && tabs.size > 1
    val shown = if (oneUi) shownAny.sortedBy { ONE_UI_ORDER.indexOf(it) } else shownAny
    val tab = if (state.tab in shown) state.tab else shown.first()
    val hasAll = oneUi && !lockFavorites && initialSearch.isNullOrBlank() && shown.any { it != LibraryTab.SONGS } &&
        com.rubengb.kalena.data.settings.LibrarySection.ALL in settings.librarySections
    // Where Biblioteca opens (as Material's), unless it was asked for a tab.
    var all by rememberSaveable { mutableStateOf(hasAll && initialTab == null) }
    LaunchedEffect(hasAll) { if (!hasAll) all = false }
    val allShown = hasAll && all
    // Galaxy (Jorge, 30-dic): Biblioteca opens on its widgets, each opening its section's page (‹ back to them).
    val homeOk = oneUi && !lockFavorites && initialSearch.isNullOrBlank()
    var home by rememberSaveable { mutableStateOf(homeOk && initialTab == null) }
    // Opened on a section (asked for a tab, Buscar's «Añadido recientemente»): back leaves, as before.
    var homeBehind by rememberSaveable { mutableStateOf(initialTab == null) }
    LaunchedEffect(homeOk) { if (!homeOk) home = false }
    // A tablet's width (its margins, 24: MaterialGutter).
    val wideLib = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    // How many favourite songs («Favoritas» in «Todo»): read once here, not each time «Todo» comes back.
    var favCount by rememberSaveable { mutableStateOf<Int?>(null) }
    val favoritesOn = Sonora.visual.favorites
    LaunchedEffect(hasAll, favoritesOn) {
        if (hasAll && favoritesOn && favCount == null) favCount = runCatching { container.library.favoriteSongs(shuffle = false).size }.getOrNull()
    }
    // The order and the view of «Todo», the same kept as Material's (a change of style keeps them).
    var allSort by remember { mutableStateOf(LibraryOrderStore.read("all", com.rubengb.kalena.ui.material.AllSort.RECENT)) }
    var allGrid by remember { mutableStateOf(LibraryOrderStore.get("all_view") == "grid") }
    LaunchedEffect(tab) { if (state.tab != tab) vm.selectTab(tab) }
    // 3.3.0 (as Material's): only what is downloaded, in every tab.
    var onlyDown by rememberSaveable { mutableStateOf(false) }
    // From Buscar's «Añadido recientemente» (3.3.0): Álbumes, newest added first.
    LaunchedEffect(Unit) {
        if (GalaxyLibraryLaunch.albumsByAdded && LibraryTab.ALBUMS in shown) {
            GalaxyLibraryLaunch.albumsByAdded = false
            vm.setAlbumSort(com.rubengb.kalena.data.repository.AlbumSort.ADDED)
            all = false; onlyDown = false; home = false; homeBehind = false
            vm.selectTab(LibraryTab.ALBUMS)
        }
    }
    // Opened on this screen (Playlists, Biblioteca…): the opening animation goes in once it has
    // something to show (Jorge's note of 20-oct, point 3: it waited still for its 4 s cap).
    androidx.compose.runtime.LaunchedEffect(tab, state.playlists, state.playlistsError) {
        if (tab != LibraryTab.PLAYLISTS || state.playlists != null || state.playlistsError != null) {
            com.rubengb.kalena.ui.components.StartIntroState.markReady()
        }
    }
    val section = tab.viewSection
    val config = settings.viewConfig(section)
    var viewSheet by remember { mutableStateOf(false) }
    // Search opens from the magnifier in the header (no permanent search bar).
    var searching by rememberSaveable { mutableStateOf(!initialSearch.isNullOrBlank()) }
    val closeSearch = {
        searching = false
        vm.setSearch("")
    }
    BackHandler(enabled = searching, onBack = closeSearch)
    // A section's page goes back to the widgets.
    BackHandler(enabled = homeOk && !home && homeBehind && !searching) { home = true; onlyDown = false }
    // A tablet: the widgets on the left and a section on the right (Álbumes, Artistas or Playlists).
    val tabletHome = homeOk && home && wideLib
    val phoneHome = homeOk && home && !wideLib
    LaunchedEffect(tabletHome) {
        if (tabletHome && (all || onlyDown || tab == LibraryTab.SONGS)) {
            all = false; onlyDown = false
            shown.firstOrNull { it != LibraryTab.SONGS }?.let { vm.selectTab(if (LibraryTab.ALBUMS in shown) LibraryTab.ALBUMS else it) }
        }
    }
    val openSpot: (LibrarySpot) -> Unit = { spot ->
        when (spot) {
            LibrarySpot.ALBUMS, LibrarySpot.ARTISTS, LibrarySpot.PLAYLISTS -> {
                all = false; onlyDown = false
                vm.selectTab(when (spot) { LibrarySpot.ALBUMS -> LibraryTab.ALBUMS; LibrarySpot.ARTISTS -> LibraryTab.ARTISTS; else -> LibraryTab.PLAYLISTS })
                if (!wideLib) home = false
            }
            LibrarySpot.SONGS -> { all = false; onlyDown = false; vm.selectTab(LibraryTab.SONGS); home = false }
            LibrarySpot.DOWNLOADED -> { all = hasAll; onlyDown = true; home = false }
            LibrarySpot.ALL -> { all = true; onlyDown = false; home = false }
        }
    }
    val spots = remember(shown, hasAll) {
        shown.map { when (it) { LibraryTab.ALBUMS -> LibrarySpot.ALBUMS; LibraryTab.ARTISTS -> LibrarySpot.ARTISTS; LibraryTab.PLAYLISTS -> LibrarySpot.PLAYLISTS; LibraryTab.SONGS -> LibrarySpot.SONGS } }.toSet() +
            LibrarySpot.DOWNLOADED + (if (hasAll) setOf(LibrarySpot.ALL) else emptySet())
    }
    // The section's name on its page (the widgets' page is «Biblioteca»).
    val heading = when { onlyDown -> "Descargadas"; allShown -> "Todo"; else -> tab.label }
    var creatingPlaylist by remember { mutableStateOf(false) }
    if (creatingPlaylist) {
        CreatePlaylistDialog(
            onDismiss = { creatingPlaylist = false },
            onCreate = { name ->
                vm.createPlaylist(name, messenger::show)
                creatingPlaylist = false
            },
        )
    }
    if (viewSheet) {
        ViewOptionsSheet(section, config, onChange = { c ->
            scope.launch { container.settings.update { it.copy(viewConfigs = it.viewConfigs + (section to c)) } }
        }, onDismiss = { viewSheet = false })
    }

    // One UI: its plain page, washed at the top in the colour of what is playing («Color arriba», 27-dic, as Inicio).
    // On a tablet held sideways, the list and what you open beside it, as Material's (Jorge, 29-dic: «la
    // biblioteca en tablet que esté partida como en Material»): the same pane, with Galaxy's pages in it.
    var paneStack by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val panePlaces = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().then(if (oneUi) Modifier.background(com.rubengb.kalena.ui.home.OneUi.page) else Modifier)) {
    // Laid out for the width it will end with (the player's panel may be opening beside).
    val settled = maxWidth + com.rubengb.kalena.ui.home.LocalWidthToCome.current
    val canPane = !tabletHome && hasAll && wideLib && settled >= com.rubengb.kalena.ui.material.PANE_FROM
    val paneList = com.rubengb.kalena.ui.material.paneListWidth(settled)
    val openOuter = onOpen
    // With the pane, what the list opens goes beside it (one at a time); else, its page, as always.
    val onOpen: (LibraryTarget) -> Unit = { t ->
        if (!canPane) openOuter(t) else paneStack = listOf(when (t) {
            is LibraryTarget.Album -> "album:${t.id}"
            is LibraryTarget.Artist -> "artist:${t.id}"
            is LibraryTarget.Playlist -> "playlist:${t.id}"
        })
    }
    // As Inicio (3.19.45, Samsung Health): dark, in a soft gradient of the colour of what plays.
    if (oneUi) {
        val playing by container.player.state.collectAsStateWithLifecycle()
        com.rubengb.kalena.ui.theme.CoverAurora(
            playing.current?.artwork, light = !com.rubengb.kalena.ui.theme.Sonora.colors.isDark,
            paused = com.rubengb.kalena.ui.theme.coverAuroraPaused(),
            fallback = { com.rubengb.kalena.ui.home.OneUiHealthBackdrop(com.rubengb.kalena.ui.theme.rememberArtworkColors(playing.current?.artwork).vibrant) },
        )
    }
    // The right side never empty: the first of «Todo» opens by itself, whatever tab the list is on (as Material's).
    if (canPane) {
        val firstAll = rememberGalaxyAll(false, "", allSort, remember(shown) { shown.map { when (it) { LibraryTab.PLAYLISTS -> "playlist"; LibraryTab.ARTISTS -> "artist"; LibraryTab.ALBUMS -> "album"; LibraryTab.SONGS -> "song" } }.toSet() }, favCount).second?.firstOrNull()
        LaunchedEffect(paneStack.isEmpty(), firstAll?.id) { if (paneStack.isEmpty()) firstAll?.let { paneStack = listOf("${it.kind}:${it.id}") } }
    }
    val openEntry: (com.rubengb.kalena.data.repository.LibraryEntry) -> Unit = { e ->
        when {
            e.kind == "album" -> onOpen(LibraryTarget.Album(e.id))
            e.kind == "artist" -> onOpen(LibraryTarget.Artist(e.id))
            e.id == com.rubengb.kalena.ui.material.LIBRARY_FAVORITES -> if (canPane) paneStack = listOf("playlist:${com.rubengb.kalena.ui.material.LIBRARY_FAVORITES}")
                else (navigator as? com.rubengb.kalena.ui.navigation.AppNavigator)?.openFavoriteSongs()
            else -> onOpen(LibraryTarget.Playlist(e.id))
        }
    }
    // The widgets' page's own header: «Biblioteca» and its buttons.
    val homeHeader: @Composable () -> Unit = {
        Row(Modifier.statusBarsPadding().padding(top = 8.dp, start = if (wideLib) 24.dp else 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = { navigator.openOffline() }) { Icon(Icons.Rounded.DownloadDone, contentDescription = "Descargas", tint = Sonora.colors.textSecondary) }
            if (!searchInBar(settings)) IconButton(onClick = { all = hasAll; onlyDown = false; home = false; searching = true }) {
                Icon(Icons.Rounded.Search, contentDescription = "Buscar en tu biblioteca", tint = Sonora.colors.textSecondary)
            }
            IconButton(onClick = { creatingPlaylist = true }) { Icon(Icons.Rounded.Add, contentDescription = "Nueva playlist", tint = Sonora.colors.textSecondary) }
        }
    }
    // Pins to show under the widgets (none, and no «Todo» under them: the widgets fill the screen).
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    // Until the pins are read, as if there were some: never the full-screen widgets first and a jump after.
    var pinsRead by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { container.libraryPins.load() }; pinsRead = true }
    val pinsOn = com.rubengb.kalena.data.settings.LibrarySection.PINNED in settings.librarySections
    val pinsShown = pinsOn && pins.isNotEmpty()
    val fillScreen = !(pinsOn && (!pinsRead || pins.isNotEmpty()))
    // Room for the widgets to grow (not lying down, split screen or a big font: then the usual list that scrolls).
    val roomy = androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenHeightDp >= 640 * it.fontScale.coerceAtLeast(1f) }
    val homeWidgets: @Composable (Boolean, Boolean, Modifier) -> Unit = { tablet, fill, m ->
        val overview = rememberLibraryOverview()
        val downloadedIds = LocalDownloadedIds.current
        val down = remember(downloadedIds) { container.offline.completedSongs().size }
        GalaxyLibraryWidgets(overview, state.playlists?.let { here(it) }, down, spots, allRow = tablet, side = if (wideLib) 24.dp else 16.dp, onSpot = openSpot, fill = fill, modifier = m)
        if (pinsShown) {
            Spacer(Modifier.height(16.dp))
            PinnedRow(onOpen, heading = "Fijados")
        }
    }
    // Each tab keeps where it was, also while the widgets' page is in front (the review of 3.21.0).
    val tabsState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    androidx.compose.runtime.CompositionLocalProvider(LocalGalaxyPane provides canPane) {
    if (phoneHome) {
        // A phone: the widgets, what is pinned and, scrolling down, «Todo» in its order (the approved mock-up).
        val kinds = remember(shown) { shown.map { when (it) { LibraryTab.PLAYLISTS -> "playlist"; LibraryTab.ARTISTS -> "artist"; LibraryTab.ALBUMS -> "album"; LibraryTab.SONGS -> "song" } }.toSet() }
        val (allVm, list) = rememberGalaxyAll(false, "", allSort, kinds, favCount)
        val phoneHeader: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
                item(key = "libHead") { homeHeader() }
                item(key = "libWidgets") { Column(Modifier.padding(top = 8.dp)) { homeWidgets(false, false, Modifier) } }
                if (hasAll) item(key = "libAll") {
                    Column(Modifier.padding(top = 12.dp)) {
                        Text("Todo", style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 20.dp))
                        AllBar(allSort, { o -> allSort = o; LibraryOrderStore.put("all", o.name) }, null, side = 16.dp)
                    }
                }
        }
        // (Where it was kept when a section opens and back.)
        tabsState.SaveableStateProvider("home") {
            if (!hasAll && fillScreen && roomy) Column(Modifier.fillMaxSize().padding(bottom = contentPadding.calculateBottomPadding() + 8.dp)) {
                homeHeader()
                Spacer(Modifier.height(8.dp))
                homeWidgets(false, true, Modifier.weight(1f))
            } else if (hasAll) GalaxyAllTab(
                allVm, list, allGrid, false, "", 0, LibraryTab.SONGS in shown, contentPadding,
                onOpen = openEntry, onSongs = { openSpot(LibrarySpot.SONGS) }, header = phoneHeader,
            ) else androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) { phoneHeader() }
        }
    } else Row(Modifier.fillMaxSize()) {
    if (tabletHome) Column(
        Modifier.width(paneList).fillMaxHeight().then(if (!(fillScreen && roomy)) Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()) else Modifier)
            .padding(bottom = contentPadding.calculateBottomPadding()),
    ) {
        homeHeader()
        Spacer(Modifier.height(8.dp))
        homeWidgets(true, fillScreen && roomy, if (fillScreen && roomy) Modifier.weight(1f) else Modifier)
    }
    // Galaxy (Jorge, 31-dic, option A: «el corte que tiene la lista»): the title, the pills and the filters go up with
    // the list and come back as soon as it goes down a little, as Inicio, where everything slides together: no
    // line where the list is cut. (Not beside the widgets, nor searching.)
    val sliding = oneUi && Sonora.visual.galaxyNew && !tabletHome && !searching
    val headHeight = remember { intArrayOf(0) }
    var headOffset by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(sliding, tab, all, onlyDown) { headOffset = 0f }
    val slide = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            // Back as soon as the list goes down (before the list moves)…
            override fun onPreScroll(available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (available.y <= 0f) return androidx.compose.ui.geometry.Offset.Zero
                val was = headOffset.coerceIn(-headHeight[0].toFloat(), 0f)
                headOffset = (was + available.y).coerceIn(-headHeight[0].toFloat(), 0f)
                return androidx.compose.ui.geometry.Offset(0f, headOffset - was)
            }
            // …and away only with what the list moves (a short list that does not move keeps it).
            override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: androidx.compose.ui.input.nestedscroll.NestedScrollSource): androidx.compose.ui.geometry.Offset {
                if (consumed.y >= 0f) return androidx.compose.ui.geometry.Offset.Zero
                headOffset = (headOffset.coerceIn(-headHeight[0].toFloat(), 0f) + consumed.y).coerceIn(-headHeight[0].toFloat(), 0f)
                return androidx.compose.ui.geometry.Offset.Zero
            }
        }
    }
    Column(
        (if (tabletHome) Modifier.weight(1f).fillMaxHeight().statusBarsPadding().padding(top = 8.dp, end = 24.dp, bottom = (contentPadding.calculateBottomPadding() - 8.dp).coerceAtLeast(0.dp))
            .oneUiGlass(RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp))
        else if (canPane) Modifier.width(paneList).fillMaxHeight() else Modifier.fillMaxSize())
            // (Sliding: the clock's room stays above, the list never under the status bar.)
            .then(if (sliding) Modifier.statusBarsPadding().nestedScroll(slide) else Modifier),
    ) {
        Column(
            Modifier.then(
                if (!sliding) Modifier else Modifier.zIndex(1f).clipToBounds().layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                    headHeight[0] = placeable.height
                    val shown = (placeable.height + headOffset).toInt().coerceIn(0, placeable.height)
                    layout(placeable.width, shown) { placeable.placeRelative(0, shown - placeable.height) }
                },
            ).then(if (tabletHome || sliding) Modifier else Modifier.statusBarsPadding()).padding(top = 8.dp),
        ) {
            // The title ⇄ the search bar with «Blur Focus», as in Buscar (Jorge, 10-dic: «la barra de
            // búsqueda no tiene la animación que te dije»).
            com.rubengb.kalena.ui.components.FocusSwap(searching) { searchingNow ->
            if (searchingNow) {
                Row(Modifier.padding(start = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SearchField(
                        state.filter.search,
                        vm::setSearch,
                        placeholder = if (allShown) "Buscar en tu biblioteca" else "Buscar en ${tab.label.lowercase()}",
                        modifier = Modifier.weight(1f),
                        horizontalPadding = 8.dp,
                        autoFocus = true,
                    )
                    IconButton(onClick = closeSearch) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar búsqueda", tint = Sonora.colors.textSecondary)
                    }
                }
            } else {
                Row(Modifier.padding(start = if (homeOk && !home) 4.dp else if (oneUi && wideLib) 24.dp else 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // A section's page: ‹ back to the widgets, and the section's name.
                    if (homeOk && !home) IconButton(onClick = { home = true; homeBehind = true; onlyDown = false }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver a Biblioteca", tint = Sonora.colors.textPrimary)
                    }
                    Text(
                        if (homeOk) heading else title,
                        // Material: the screens' big title of the prototype (750, 32/36).
                        style = if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialTitles.screen(com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT)
                            // One UI 9's app bar: the title big and bold, to the left (as Galaxy Themes, Samsung Health).
                            else if (oneUi) MaterialTheme.typography.headlineMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            else com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, title),
                        color = Sonora.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (tabs.size > 1 && !homeOk) {
                        IconButton(onClick = { navigator.openOffline() }) {
                            Icon(Icons.Rounded.DownloadDone, contentDescription = "Descargas", tint = Sonora.colors.textSecondary)
                        }
                    }
                    // Only when Buscar is not in the bar (Jorge, 3-nov): with it there, search there.
                    if (!searchInBar(settings)) IconButton(onClick = { searching = true }) {
                        Icon(Icons.Rounded.Search, contentDescription = if (allShown) "Buscar en tu biblioteca" else "Buscar en ${tab.label.lowercase()}", tint = Sonora.colors.textSecondary)
                    }
                    if (tab == LibraryTab.PLAYLISTS || (oneUi && !lockFavorites && !tabletHome)) {
                        IconButton(onClick = { creatingPlaylist = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Nueva playlist", tint = Sonora.colors.textSecondary)
                        }
                    }
                    // «Todo»: in a list or in a grid (as Material's); the rest, their «Visualización».
                    if (allShown) IconButton(onClick = { allGrid = !allGrid; LibraryOrderStore.put("all_view", if (allGrid) "grid" else "list") }) {
                        Icon(if (allGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView, contentDescription = if (allGrid) "Ver en lista" else "Ver en cuadrícula", tint = Sonora.colors.textSecondary)
                    } else IconButton(onClick = { viewSheet = true }) {
                        Icon(Icons.Rounded.GridView, contentDescription = "Visualización de ${section.label.lowercase()}", tint = Sonora.colors.textSecondary)
                    }
                }
            }
            }
            Spacer(Modifier.height(6.dp))
            // Galaxy too (Jorge, 11-nov: «los fijados en Galaxy no funcionan»: pinned, nothing showed).
            if ((com.rubengb.kalena.ui.theme.Sonora.visual.material || com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) && tabs.size > 1 && !searching && !homeOk &&
                com.rubengb.kalena.data.settings.LibrarySection.PINNED in settings.librarySections
            ) PinnedRow(onOpen)
            // One UI: its pill tabs, «Todo» first and «Descargadas» last (as Material's).
            val pageCount = (if (hasAll) 1 else 0) + shown.size + 1
            val pageIndex = if (onlyDown) pageCount - 1 else if (allShown) 0 else shown.indexOf(tab) + if (hasAll) 1 else 0
            val goPage: (Int) -> Unit = { n ->
                // Beside the widgets (tablet): «Todo», «Canciones» and «Descargadas» open their own page, as their widgets do.
                val spot = when {
                    !tabletHome -> null
                    n == pageCount - 1 -> LibrarySpot.DOWNLOADED
                    hasAll && n == 0 -> LibrarySpot.ALL
                    shown.getOrNull(n - if (hasAll) 1 else 0) == LibraryTab.SONGS -> LibrarySpot.SONGS
                    else -> null
                }
                if (spot != null) openSpot(spot)
                else if (n == pageCount - 1) onlyDown = true
                else {
                    onlyDown = false
                    if (hasAll && n == 0) all = true else { all = false; shown.getOrNull(n - if (hasAll) 1 else 0)?.let { vm.selectTab(it) } }
                }
            }
            // (Beside the widgets — a tablet — no pills: the widgets change the section; Jorge, 31-dic.)
            if (oneUi && tabletHome) Unit
            else if (oneUi) OneUiSegmented((if (hasAll) listOf("Todo") else emptyList()) + shown.map { it.label } + "Descargadas", pageIndex, goPage, side = if (wideLib) 24.dp else 16.dp)
            else if (shown.size > 1) {
                val selectedIndex = shown.indexOf(tab)
                ScrollableTabRow(
                    selectedTabIndex = selectedIndex,
                    containerColor = Color.Transparent,
                    contentColor = Sonora.colors.textPrimary,
                    edgePadding = 12.dp,
                    divider = {},
                    indicator = { positions ->
                        if (selectedIndex < positions.size) {
                            TabRowDefaults.PrimaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(positions[selectedIndex]),
                                color = Sonora.colors.accent,
                                width = 28.dp,
                            )
                        }
                    },
                ) {
                    shown.forEach { t ->
                        Tab(
                            selected = tab == t,
                            onClick = { vm.selectTab(t) },
                            text = { Text(t.label, style = MaterialTheme.typography.titleSmall) },
                            selectedContentColor = Sonora.colors.textPrimary,
                            unselectedContentColor = Sonora.colors.textTertiary,
                        )
                    }
                }
            }
            // In «Descargadas» (One UI): all of it or one kind, as Material's «Mostrar».
            val kindChip: (@Composable () -> Unit)? = if (!oneUi || !onlyDown) null else ({
                val kinds = (if (hasAll) listOf<LibraryTab?>(null) else emptyList()) + shown
                ShowChip(if (allShown) "Todo" else tab.label, kinds.map { it?.label ?: "Todo" }) { i ->
                    val k = kinds[i]
                    if (k == null) all = true else { all = false; vm.selectTab(k) }
                }
            })
            if (allShown) AllBar(allSort, { o -> allSort = o; LibraryOrderStore.put("all", o.name) }, kindChip, side = if (wideLib) 24.dp else 16.dp)
            else FilterBar(state.copy(tab = tab), vm, onlyDown, downChip = !oneUi, kindChip = kindChip) { onlyDown = !onlyDown }
        }
        // Each tab keeps where it was (Jorge, 27-oct): Canciones → Álbumes → back to Canciones shows
        // the list as it was left, not from the top.
        // 3.3.0 (as Material's): a swipe sideways on the list goes to the next or previous tab
        // (more than 60, 1.5 × more than down, under 600 ms; not when a song's own swipe took it).
        val density = androidx.compose.ui.platform.LocalDensity.current.density
        val swipe = Modifier.pointerInput(shown, tab, all, onlyDown, hasAll, oneUi) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                var last = down.position
                var upTime = down.uptimeMillis
                var taken = false
                while (true) {
                    val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Final)
                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                    if (c.isConsumed && c.pressed && kotlin.math.abs(c.position.x - down.position.x) > kotlin.math.abs(c.position.y - down.position.y)) taken = true
                    last = c.position
                    upTime = c.uptimeMillis
                    if (!c.pressed) break
                }
                val dx = (last.x - down.position.x) / density
                val dy = (last.y - down.position.y) / density
                if (!taken && kotlin.math.abs(dx) > 60f && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.5f && upTime - down.uptimeMillis < 600) {
                    // One UI: through «Todo» … «Descargadas», as its tabs.
                    if (oneUi) {
                        val n = (if (onlyDown) shown.size + (if (hasAll) 1 else 0) else if (hasAll && all) 0 else shown.indexOf(tab) + if (hasAll) 1 else 0) + if (dx < 0) 1 else -1
                        if (n >= 0 && n <= shown.size + (if (hasAll) 1 else 0)) {
                            if (n == shown.size + (if (hasAll) 1 else 0)) onlyDown = true
                            else { onlyDown = false; if (hasAll && n == 0) all = true else { all = false; vm.selectTab(shown[n - if (hasAll) 1 else 0]) } }
                        }
                    } else shown.getOrNull(shown.indexOf(tab) + if (dx < 0) 1 else -1)?.let { vm.selectTab(it) }
                }
            }
        }
        // Galaxy (Jorge, 9-dic, «como está en la radio»): what scrolls up fades out under the filters
        // instead of being cut straight. Only once the list has moved, so at rest the first row is clear.
        val listScrolled = remember { mutableStateOf(false) }
        LaunchedEffect(tab, onlyDown, allShown) { listScrolled.value = false }
        // Not in One UI's Galaxy (Jorge, 30-dic: no fade at the top, as Inicio).
        val galaxyFade = Sonora.visual.galaxy && !Sonora.visual.galaxyNew
        val libFade by androidx.compose.animation.core.animateFloatAsState(
            if (galaxyFade && listScrolled.value) 1f else 0f, androidx.compose.animation.core.tween(200), label = "libFade",
        )
        Box(
            Modifier.weight(1f).then(if (shown.size > 1 || oneUi) swipe else Modifier)
                .then(
                    // Its own layer only while fading (the review of 9-dic: always, every frame of a
                    // scroll went through it); no clip of its own, so nothing that reaches past the
                    // list (a playlist being dragged) is cut.
                    if (!galaxyFade) Modifier else Modifier
                        .graphicsLayer { compositingStrategy = if (libFade > 0f) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }
                        .drawWithContent {
                            drawContent()
                            if (libFade > 0f) drawRect(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    0f to Color.Black.copy(alpha = 1f - libFade), 1f to Color.Black,
                                    startY = 0f, endY = LIST_FADE.toPx(),
                                ),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        },
                ),
        ) {
            CompositionLocalProvider(LocalListScrolled provides listScrolled) {
            tabsState.SaveableStateProvider(if (allShown) "all$onlyDown" else if (oneUi && onlyDown) "down$tab" else tab) {
            when {
                allShown -> {
                    val kinds = remember(shown) { shown.map { when (it) { LibraryTab.PLAYLISTS -> "playlist"; LibraryTab.ARTISTS -> "artist"; LibraryTab.ALBUMS -> "album"; LibraryTab.SONGS -> "song" } }.toSet() }
                    val q = state.filter.search.trim()
                    val (allVm, list) = rememberGalaxyAll(onlyDown, q, allSort, kinds, favCount)
                    val downloadedIds = LocalDownloadedIds.current
                    val loose = remember(onlyDown, downloadedIds) { if (onlyDown) container.offline.completedSongs().size else 0 }
                    GalaxyAllTab(
                        allVm, list, allGrid, onlyDown, q, loose, LibraryTab.SONGS in shown, contentPadding,
                        onOpen = openEntry,
                        onSongs = { all = false; vm.selectTab(LibraryTab.SONGS) },
                    )
                }
                onlyDown -> DownloadedTab(tab, contentPadding, config, state.filter.search.trim(), state.songSort, state.albumSort, state.favoritesLocked, onOpen)
                else -> when (tab) {
                LibraryTab.SONGS -> SongsTab(vm, contentPadding, config, onError = messenger::show)
                LibraryTab.ALBUMS -> AlbumsTab(vm, contentPadding, config, onOpen)
                LibraryTab.ARTISTS -> ArtistsTab(vm, contentPadding, config, onOpen)
                LibraryTab.PLAYLISTS -> PlaylistsTab(
                    // Only the ones chosen for this mode (Jorge, 8-dic); searching finds them all, also the
                    // hidden ones (Jorge, 9-dic: «Dónde aparece» says you can find them by searching).
                    state.playlists?.let { all ->
                        val q = state.filter.search.trim()
                        if (q.isEmpty()) here(all) else all.filter { it.name.contains(q, ignoreCase = true) }
                    },
                    state.playlistsError,
                    contentPadding,
                    config,
                    onOpen,
                    vm::loadPlaylists,
                    searching = state.filter.search.isNotBlank(),
                    onNew = { creatingPlaylist = true },
                    onFavorites = if (canPane) ({ paneStack = listOf("playlist:${com.rubengb.kalena.ui.material.LIBRARY_FAVORITES}") }) else null,
                )
                }
            }
            }
            }
        }
    }
    }
    }
    // It comes and goes softly (the tablet turned, the player opened beside), as Material's.
    val paneK by androidx.compose.animation.core.animateFloatAsState(if (canPane) 1f else 0f, if (Sonora.visual.reduceMotion) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(if (canPane) 360 else 220), label = "galaxyPane")
    if (paneK > 0.001f) com.rubengb.kalena.ui.material.LibraryPane(
        paneStack, { change -> paneStack = change(paneStack) }, navigator, contentPadding, panePlaces, backOn = canPane && !searching, inside = { (paneK * 2f - 1f).coerceIn(0f, 1f) },
        Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset(x = paneList).width(settled - paneList).fillMaxHeight()
            .graphicsLayer { alpha = (paneK * 2f).coerceIn(0f, 1f) },
    )
    }
}

/** The fade under the filters (same 28 dp as the Radio's). */
private val LIST_FADE = 28.dp

/** Where each tab's list says whether it has moved from the top (for the fade under the filters). */
private val LocalListScrolled = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.runtime.MutableState<Boolean>?> { null }

@Composable
internal fun ReportScrolled(canScrollBack: () -> Boolean) {
    val sink = LocalListScrolled.current ?: return
    LaunchedEffect(sink) { androidx.compose.runtime.snapshotFlow(canScrollBack).collect { sink.value = it } }
}

/** Style Material: what is pinned, small and in a row above the tabs (round for artists). */
@Composable
private fun PinnedRow(onOpen: (LibraryTarget) -> Unit, heading: String? = null) {
    val container = LocalAppContainer.current
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { container.libraryPins.load() } }
    if (pins.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    if (heading != null) Text(heading, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Sonora.colors.textPrimary, modifier = Modifier.padding(start = 20.dp, bottom = 10.dp))
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(bottom = 8.dp),
    ) {
        items(pins.size, key = { pins[it].kind + pins[it].id }) { i ->
            val p = pins[i]
            Column(
                Modifier.width(72.dp).clickable(role = androidx.compose.ui.semantics.Role.Button) {
                    onOpen(when (p.kind) { "artist" -> LibraryTarget.Artist(p.id); "album" -> LibraryTarget.Album(p.id); else -> LibraryTarget.Playlist(p.id) })
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp)) {
                    com.rubengb.kalena.ui.components.Artwork(
                        p.artwork, contentDescription = null, localPath = p.localPath,
                        modifier = Modifier.fillMaxSize(), size = com.rubengb.kalena.ui.components.ArtSize.SMALL,
                        shape = if (p.kind == "artist") androidx.compose.foundation.shape.CircleShape else androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        monogram = if (p.kind == "artist") p.title else null,
                        // A playlist keeps Kalena's frame and K, as everywhere (Jorge, 12-nov).
                        mark = if (p.kind == "playlist") com.rubengb.kalena.ui.components.CoverMark(p.title) else null,
                    )
                    // The pin, top left (the K is top right), as Material's (Jorge, 12-nov).
                    Box(
                        Modifier.align(Alignment.TopStart).offset(x = (-2).dp, y = (-2).dp).size(20.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(Sonora.colors.background.copy(alpha = 0.8f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.PushPin, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(12.dp))
                    }
                }
                // Two lines, centred: one cut «Grand Theft…» where the name has to be read (Jorge's video, 22-dic).
                Text(p.title, style = MaterialTheme.typography.labelSmall, color = if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) Sonora.colors.textSecondary else scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center, minLines = 2, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Whether Buscar is one of the bar's tabs (then the library's own search is not offered). */
fun searchInBar(settings: com.rubengb.kalena.data.settings.AppSettings): Boolean =
    com.rubengb.kalena.data.settings.NavSection.SEARCH in com.rubengb.kalena.data.settings.NavSection.shown(settings.navSlots)

internal val LibraryTab.viewSection: ViewSection
    get() = when (this) {
        LibraryTab.SONGS -> ViewSection.SONGS
        LibraryTab.ALBUMS -> ViewSection.ALBUMS
        LibraryTab.ARTISTS -> ViewSection.ARTISTS
        LibraryTab.PLAYLISTS -> ViewSection.PLAYLISTS
    }

@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 20.dp,
    autoFocus: Boolean = false,
    /** Searching by voice (Buscar, 3.21.0), when the phone can. */
    onVoice: (() -> Unit)? = null,
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier = modifier
            .padding(horizontal = horizontalPadding, vertical = 4.dp)
            .fillMaxWidth()
            .glass(KalenaShapes.tile)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = Sonora.colors.textTertiary)
        // Changed from outside (Buscar's ↖ «Completar»), the cursor goes to the end (review of 3.11.0).
        var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
        // Only a change from outside: while what was typed is on its way back, the field keeps it as typed.
            val seen = remember { arrayOf(value) }
            if (value != seen[0]) { seen[0] = value; if (value != field.text) field = androidx.compose.ui.text.input.TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length)) }
        androidx.compose.foundation.text.BasicTextField(
            value = field,
            onValueChange = { field = it; if (it.text != value) onChange(it.text) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Sonora.colors.textPrimary),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(Sonora.colors.accent),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .padding(horizontal = 10.dp, vertical = 14.dp),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = Sonora.colors.textTertiary)
                inner()
            },
        )
        if (value.isNotEmpty()) {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda", tint = Sonora.colors.textSecondary)
            }
        } else if (onVoice != null) IconButton(onClick = onVoice) {
            Icon(androidx.compose.material.icons.Icons.Rounded.Mic, contentDescription = "Buscar por voz", tint = Sonora.colors.textSecondary)
        }
    }
}

@Composable
private fun FilterBar(state: LibraryUiState, vm: LibraryViewModel, onlyDown: Boolean, downChip: Boolean = true, kindChip: (@Composable () -> Unit)? = null, onDownloaded: () -> Unit) {
    var sortMenu by remember { mutableStateOf(false) }
    var yearDialog by remember { mutableStateOf(false) }
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = Sonora.colors.accent.copy(alpha = 0.22f),
        selectedLabelColor = Sonora.colors.textPrimary,
        labelColor = Sonora.colors.textSecondary,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state.tab != LibraryTab.PLAYLISTS) Box {
            val sortLabel = when (state.tab) {
                LibraryTab.SONGS -> state.songSort.label
                LibraryTab.ALBUMS -> state.albumSort.label
                else -> state.artistSort.label
            }
            FilterChip(
                selected = false,
                onClick = { sortMenu = true },
                label = { Text(sortLabel) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = chipColors,
            )
            com.rubengb.kalena.ui.components.KalenaMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }, header = com.rubengb.kalena.ui.components.SheetHeader.Plain(Icons.AutoMirrored.Rounded.Sort, "Ordenar")) {
                when (state.tab) {
                    LibraryTab.SONGS -> com.rubengb.kalena.data.repository.SongSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setSongSort(s); sortMenu = false })
                    }
                    LibraryTab.ALBUMS -> com.rubengb.kalena.data.repository.AlbumSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setAlbumSort(s); sortMenu = false })
                    }
                    else -> com.rubengb.kalena.data.repository.ArtistSort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(s.label) }, onClick = { vm.setArtistSort(s); sortMenu = false })
                    }
                }
            }
        }
        if (!onlyDown && state.tab != LibraryTab.PLAYLISTS && !state.favoritesLocked && (Sonora.visual.favorites || state.filter.favoritesOnly)) FilterChip(
            selected = state.filter.favoritesOnly,
            onClick = vm::toggleFavoritesOnly,
            label = { Text("Favoritos") },
            leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(16.dp)) },
            colors = chipColors,
        )
        if (!onlyDown && state.tab != LibraryTab.ARTISTS && state.tab != LibraryTab.PLAYLISTS) {
            FilterChip(
                selected = state.filter.year != null,
                onClick = { if (state.filter.year != null) vm.setYear(null) else yearDialog = true },
                label = { Text(state.filter.year?.toString() ?: "Año") },
                trailingIcon = { if (state.filter.year != null) Icon(Icons.Rounded.Close, contentDescription = "Quitar filtro de año", modifier = Modifier.size(16.dp)) },
                colors = chipColors,
            )
        }
        kindChip?.invoke()
        // 3.3.0 (as Material's): only what is downloaded (One UI: its own tab, «Descargadas»).
        if (downChip) FilterChip(
            selected = onlyDown,
            onClick = onDownloaded,
            label = { Text("Descargadas") },
            leadingIcon = { Icon(Icons.Rounded.DownloadDone, contentDescription = null, modifier = Modifier.size(16.dp)) },
            colors = chipColors,
        )
    }

    if (yearDialog) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { yearDialog = false },
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("Filtrar por año") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() }.take(4) },
                    singleLine = true,
                    label = { Text("Año (p. ej. 1997)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            },
            confirmButton = {
                TextButton(enabled = text.length == 4, onClick = {
                    vm.setYear(text.toIntOrNull())
                    yearDialog = false
                }) { Text("Aplicar") }
            },
            dismissButton = { TextButton(onClick = { yearDialog = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun <T : Any> PagedState(paged: LazyPagingItems<T>, emptyTitle: String, emptyMessage: String): Boolean {
    // When Jellyfin is reachable again, a list that failed loads by itself, without waiting for
    // «Reintentar» (Jorge's review of 2.57.0).
    val connection by LocalAppContainer.current.endpoints.state.collectAsStateWithLifecycle()
    val generation = (connection as? com.rubengb.kalena.data.network.ConnectionState.Connected)?.generation
    LaunchedEffect(generation) {
        if (generation != null && (paged.loadState.refresh is LoadState.Error || paged.loadState.append is LoadState.Error)) paged.retry()
    }
    val refresh = paged.loadState.refresh
    return when {
        // Also the moment before a list kept in memory shows its items again (coming back to a
        // tab): the list waits for them, so it opens where it was left instead of at the top.
        paged.itemCount == 0 && (refresh is LoadState.Loading || (refresh is LoadState.NotLoading && !paged.loadState.append.endOfPaginationReached)) -> {
            ListSkeleton()
            true
        }
        refresh is LoadState.Error && paged.itemCount == 0 -> {
            ErrorState(AppError.from(refresh.error), onRetry = { paged.retry() })
            true
        }
        refresh is LoadState.NotLoading && paged.itemCount == 0 && paged.loadState.append.endOfPaginationReached -> {
            EmptyState(emptyTitle, emptyMessage)
            true
        }
        else -> false
    }
}

@Composable
private fun SongsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onError: (String) -> Unit) {
    val container = LocalAppContainer.current
    val paged = vm.songs.collectAsLazyPagingItems()
    val player by container.player.state.collectAsStateWithLifecycle()
    val favorites by container.favorites.overrides.collectAsStateWithLifecycle()
    val toggleFavorite = rememberFavoriteToggler()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }

    if (PagedState(paged, "No hay canciones", "Prueba a cambiar la búsqueda o los filtros.")) return
    val songsList = androidx.compose.foundation.lazy.rememberLazyListState()
    ReportScrolled { songsList.canScrollBackward }
    LazyColumn(Modifier.fillMaxSize(), state = songsList, contentPadding = contentPadding) {
        item(key = "actions") {
            Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = { vm.playSongsFrom(0, paged.itemSnapshotList, onError) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Reproducir")
                }
                FilledTonalButton(onClick = { vm.shuffleAll(onError) }) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Aleatorio")
                }
            }
        }
        items(count = paged.itemCount, key = paged.itemKey { "s_" + it.id }) { index ->
            val song = paged[index] ?: return@items
            val fav = favorites[song.id] ?: song.isFavorite
            SongRow(
                song = song,
                onClick = { vm.playSongsFrom(index, paged.itemSnapshotList, onError) },
                onMore = { sheetSong = song },
                isCurrent = player.current?.id == song.id,
                isPlaying = player.isPlaying,
                isFavorite = fav,
                subtitle = listOfNotNull(song.artistLine, song.album).joinToString(" · "),
                onQueue = { container.player.addToQueue(listOf(song)) },
                onToggleFavorite = { toggleFavorite(song.id, fav) },
                showArtwork = config.mode != ViewMode.TEXT,
                compact = config.mode == ViewMode.COMPACT_LIST,
            )
        }
    }
}

@Composable
private fun <T : Any> ModeGrid(
    paged: LazyPagingItems<T>,
    config: ViewConfig,
    contentPadding: PaddingValues,
    key: (T) -> String,
    /** Animated covers move here (albums), standing still while scrolling and with battery saver on. */
    animatedCovers: Boolean = false,
    /** 3.3.0: a long press opens this card's menu (Fijar arriba, Reproducir, Descargar). */
    menuOf: ((T) -> CardMenu)? = null,
    toItem: (T) -> LibItem,
) {
    val m = gridMetrics(config)
    val state = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportScrolled { state.canScrollBackward }
    com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest { state.animateScrollToItem(0) }
    val animate = animatedCovers && !com.rubengb.kalena.ui.components.rememberPowerSaveMode()
    val scrolling = state.isScrollInProgress
    LazyVerticalGrid(
        state = state,
        columns = gridCells(config),
        contentPadding = PaddingValues(
            start = m.horizontal, end = m.horizontal, top = 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(m.spacing),
        verticalArrangement = Arrangement.spacedBy(m.rowSpacing),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(count = paged.itemCount, key = paged.itemKey { key(it) }) { index ->
            val value = paged[index] ?: return@items
            val item = toItem(value).let { if (animate) it.copy(animate = true, paused = scrolling) else it }
            if (menuOf == null) LibItemView(item, config.mode)
            else WithCardMenu(menuOf(value)) { open -> LibItemView(item.copy(onLongClick = open), config.mode) }
        }
    }
}

/**
 * Material and Galaxy: holding an album, artist or playlist pins it to the row at the top of the
 * library (or takes it away); null elsewhere.
 */
@Composable
private fun rememberPinToggle(): ((com.rubengb.kalena.data.library.LibraryPins.Pin) -> Unit)? {
    // Galaxy too, as Material (Jorge, 11-nov).
    if (!com.rubengb.kalena.ui.theme.Sonora.visual.material && !com.rubengb.kalena.ui.theme.Sonora.visual.galaxy) return null
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    return remember(container) {
        { pin ->
            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            scope.launch {
                messenger.show(when (container.libraryPins.toggle(pin)) {
                    com.rubengb.kalena.data.library.LibraryPins.Toggle.PINNED -> "${pin.title} fijado arriba"
                    com.rubengb.kalena.data.library.LibraryPins.Toggle.UNPINNED -> "${pin.title} ya no está fijado"
                    com.rubengb.kalena.data.library.LibraryPins.Toggle.FULL -> "Puedes fijar hasta 8. Quita uno para fijar otro"
                })
            }
        }
    }
}

@Composable
private fun AlbumsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.albums.collectAsLazyPagingItems()
    val offline = LocalDownloadedCollections.current
    if (PagedState(paged, "No hay álbumes", "Prueba a cambiar la búsqueda o los filtros.")) return
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxy
    val pin = rememberPinToggle()
    val actions = rememberLibraryActions()
    ModeGrid(
        paged, config, contentPadding, key = { "a_" + it.id }, animatedCovers = true,
        menuOf = { a -> actions.albumMenu(a.id, a.title, a.artistLine.ifBlank { null }, a.artwork) },
    ) { album ->
        LibItem(
            title = album.title,
            subtitle = listOfNotNull(album.artistLine.ifBlank { null }, album.year?.toString()).joinToString(" · ").ifBlank { null },
            artwork = com.rubengb.kalena.ui.components.rememberAlbumArtwork(album.id, album.artwork),
            placeholder = Icons.Rounded.Album,
            onClick = { onOpen(LibraryTarget.Album(album.id)) },
            onLongClick = pin?.let { p -> { p(com.rubengb.kalena.data.library.LibraryPins.Pin("album", album.id, album.title, album.artwork?.itemId, album.artwork?.tag, album.artwork?.type ?: "Primary")) } },
            offline = album.id in offline,
            titleFont = galaxy,
        )
    }
}

@Composable
private fun ArtistsTab(vm: LibraryViewModel, contentPadding: PaddingValues, config: ViewConfig, onOpen: (LibraryTarget) -> Unit) {
    val paged = vm.artists.collectAsLazyPagingItems()
    if (PagedState(paged, "No hay artistas", "Prueba a cambiar la búsqueda o los filtros.")) return
    val pin = rememberPinToggle()
    ModeGrid(paged, config, contentPadding, key = { "r_" + it.id }) { artist ->
        LibItem(
            title = artist.name,
            subtitle = if (config.mode.isGrid) null else "Artista",
            artwork = artist.artwork,
            placeholder = Icons.Rounded.Person,
            monogram = artist.name,
            onClick = { onOpen(LibraryTarget.Artist(artist.id)) },
            onLongClick = pin?.let { p -> { p(com.rubengb.kalena.data.library.LibraryPins.Pin("artist", artist.id, artist.name, artist.artwork?.itemId, artist.artwork?.tag, artist.artwork?.type ?: "Primary")) } },
            round = true,
        )
    }
}

@Composable
private fun PlaylistsTab(
    playlists: List<Playlist>?,
    error: AppError?,
    contentPadding: PaddingValues,
    config: ViewConfig,
    onOpen: (LibraryTarget) -> Unit,
    onRetry: () -> Unit,
    searching: Boolean = false,
    onNew: () -> Unit = {},
    /** With Biblioteca's pane: «Favoritas» opens beside the list, as from «Todo». */
    onFavorites: (() -> Unit)? = null,
) {
    val offline = LocalDownloadedCollections.current
    val actions = rememberLibraryActions()
    val navigator = com.rubengb.kalena.ui.navigation.LocalNavigator.current
    val tablet = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    val favoritesOn = Sonora.visual.favorites
    val container = LocalAppContainer.current
    var favoritesCount by remember { mutableStateOf<Int?>(null) }
    // Again when a favourite changes (review of 3.3.0: the number stayed as it was).
    val favOverrides by container.favorites.overrides.collectAsStateWithLifecycle()
    LaunchedEffect(favoritesOn, favOverrides) { if (favoritesOn) favoritesCount = runCatching { container.library.favoriteSongs(shuffle = false).size }.getOrNull() }
    // The order chosen in «Visualización · Orden» (kept in Jellyfin for every device).
    val store = LocalAppContainer.current.playlistOrder
    val order by store.order.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { store.sync() }
    val ordered = remember(playlists, order) { playlists?.let(order::apply) }
    var shown by remember(ordered) { mutableStateOf(ordered) }
    // «Personalizado»: hold a playlist and drag it (not while searching: only part is listed).
    val dragging = order.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM && !searching
    LaunchedEffect(ordered, searching) { if (!searching) ordered?.let { list -> store.shown(list.map { it.id }) } }
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportScrolled { gridState.canScrollBackward }
    val pin = rememberPinToggle()
    com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest { gridState.animateScrollToItem(0) }
    val reorder = com.rubengb.kalena.ui.components.rememberGridReorder(
        gridState,
        onMove = { from, to ->
            shown = shown?.toMutableList()?.apply {
                val a = indexOfFirst { it.id == from }
                val b = indexOfFirst { it.id == to }
                if (a >= 0 && b >= 0) add(b, removeAt(a))
            }
        },
        onEnd = { shown?.let { list -> store.setCustom(list.map { it.id }) } },
        canMoveOver = { key -> shown?.any { it.id == key } == true },
    )
    when {
        playlists == null && error != null -> ErrorState(error, onRetry)
        playlists == null -> ListSkeleton()
        else -> {
            val list = shown.orEmpty()
            val m = gridMetrics(config)
            LazyVerticalGrid(
                state = gridState,
                columns = gridCells(config),
                contentPadding = PaddingValues(start = m.horizontal, end = m.horizontal, top = 4.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(m.spacing),
                verticalArrangement = Arrangement.spacedBy(m.rowSpacing),
                modifier = Modifier.fillMaxSize(),
            ) {
                // 3.3.0 (as Material's): «Favoritas» as one more playlist (with Favoritos on). No
                // «Nueva playlist» square (Rubén, 19-nov): the + at the top does it.
                if (!searching && favoritesOn) item(key = "favoritas") {
                    WithCardMenu(actions.favoritesMenu()) { open ->
                        LibItemView(
                            LibItem(
                                title = "Favoritas",
                                subtitle = favoritesCount?.let { com.rubengb.kalena.core.pluralEs(it, "canción", "canciones") },
                                artwork = null, placeholder = Icons.Rounded.Favorite,
                                onClick = { onFavorites?.invoke() ?: (navigator as? com.rubengb.kalena.ui.navigation.AppNavigator)?.openFavoriteSongs() },
                                onLongClick = open,
                            ),
                            config.mode,
                        )
                    }
                }
                if (list.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        if (searching) EmptyState("Sin resultados", "Ninguna playlist coincide con la búsqueda.")
                        else EmptyState("Sin playlists", "Crea tu primera playlist con el botón + de arriba; se guardará en Jellyfin.")
                    }
                }
                gridItems(list, key = { it.id }) { playlist ->
                    WithCardMenu(
                        actions.playlistMenu(playlist.id, playlist.name, playlist.artwork, playlist.localCoverPath), enabled = !dragging,
                        modifier = Modifier
                            .then(if (reorder.dragging == playlist.id) Modifier else Modifier.animateItem())
                            .reorderable(reorder, playlist.id, enabled = dragging),
                    ) { open ->
                    LibItemView(
                        LibItem(
                            title = playlist.name,
                            subtitle = playlist.songCount?.let { com.rubengb.kalena.core.pluralEs(it, "canción", "canciones") },
                            artwork = playlist.artwork,
                            localPath = playlist.localCoverPath,
                            placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
                            onClick = { onOpen(LibraryTarget.Playlist(playlist.id)) },
                            // Holding pins it, except while «Personalizado» lets you drag them.
                            onLongClick = open.takeIf { !dragging },
                            offline = playlist.id in offline,
                            mark = com.rubengb.kalena.ui.components.CoverMark(playlist.name, outline = true),
                        ),
                        config.mode,
                    )
                    }
                }
            }
        }
    }
}

/** What a card's long press offers (3.3.0, as Material's ⋮ on its cards). */
internal class CardMenu(
    val title: String,
    val pinned: Boolean,
    val onPin: (() -> Unit)?,
    val onPlay: () -> Unit,
    val downloaded: Boolean,
    val onDownload: (() -> Unit)?,
)

/** [content] with [menu] under it, opened by the callback it gets (its long press). */
@Composable
internal fun WithCardMenu(menu: CardMenu, enabled: Boolean = true, modifier: Modifier = Modifier, content: @Composable (open: (() -> Unit)?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    // [modifier] on the outer box: a grid item's placement animation and drag layer (review of 3.3.0).
    Box(modifier) {
        content(if (enabled) ({ haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); open = true }) else null)
        com.rubengb.kalena.ui.components.KalenaMenu(expanded = open, onDismissRequest = { open = false }, header = null) {
            DropdownMenuItem(
                text = { Text("Reproducir") },
                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                onClick = { open = false; menu.onPlay() },
            )
            menu.onDownload?.let { down ->
                DropdownMenuItem(
                    text = { Text(if (menu.downloaded) "Quitar descarga" else "Descargar") },
                    leadingIcon = { Icon(if (menu.downloaded) Icons.Rounded.DeleteOutline else Icons.Rounded.DownloadDone, contentDescription = null) },
                    onClick = { open = false; down() },
                )
            }
            // Fijar last, as Material's menus (escuchar → guardar; Jorge, 21-dic: the same order in both styles).
            menu.onPin?.let { pin ->
                DropdownMenuItem(
                    text = { Text(if (menu.pinned) "Desfijar" else "Fijar arriba") },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                    onClick = { open = false; pin() },
                )
            }
        }
    }
}

/** Pinning, playing and downloading an album or a playlist from its card (shared by its menus). */
internal class LibraryActions(
    val albumMenu: (id: String, title: String, subtitle: String?, art: com.rubengb.kalena.domain.model.ArtworkRef?) -> CardMenu,
    val playlistMenu: (id: String, name: String, art: com.rubengb.kalena.domain.model.ArtworkRef?, local: String?) -> CardMenu,
    val favoritesMenu: () -> CardMenu,
)

@Composable
internal fun rememberLibraryActions(): LibraryActions {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    val downloaded = LocalDownloadedCollections.current
    fun pinned(kind: String, id: String) = pins.any { it.kind == kind && it.id == id }
    fun togglePin(pin: com.rubengb.kalena.data.library.LibraryPins.Pin) {
        scope.launch {
            messenger.show(when (container.libraryPins.toggle(pin)) {
                com.rubengb.kalena.data.library.LibraryPins.Toggle.PINNED -> "${pin.title} fijado arriba"
                com.rubengb.kalena.data.library.LibraryPins.Toggle.UNPINNED -> "${pin.title} ya no está fijado"
                com.rubengb.kalena.data.library.LibraryPins.Toggle.FULL -> "Puedes fijar hasta 8. Quita uno para fijar otro"
            })
        }
    }
    fun toggleDownload(type: com.rubengb.kalena.offline.OfflineCollection.Type, id: String, title: String, subtitle: String?, art: com.rubengb.kalena.domain.model.ArtworkRef?) {
        scope.launch {
            if (id in downloaded) {
                container.offline.removeCollection(id)
                messenger.show("$title ya no está descargado")
            } else {
                val songs = runCatching { if (type == com.rubengb.kalena.offline.OfflineCollection.Type.ALBUM) container.library.albumSongs(id) else container.library.playlistSongs(id) }.getOrDefault(emptyList())
                if (songs.isEmpty()) messenger.show("No se ha podido descargar $title")
                else {
                    container.offline.downloadCollection(com.rubengb.kalena.offline.OfflineCollection(id, type, title, subtitle, art, songIds = songs.map { it.id }), songs)
                    messenger.show("Descargando $title")
                }
            }
        }
    }
    val pinsOn = Sonora.visual.galaxy || Sonora.visual.material
    return LibraryActions(
        albumMenu = { id, title, subtitle, art ->
            CardMenu(
                title, pinned("album", id),
                onPin = if (pinsOn) ({ togglePin(com.rubengb.kalena.data.library.LibraryPins.Pin("album", id, title, art?.itemId, art?.tag, art?.type ?: "Primary")) }) else null,
                onPlay = {
                    scope.launch {
                        runCatching { container.library.albumSongs(id) }
                            .onSuccess { if (it.isNotEmpty()) container.player.play(it, 0, PlaybackContext(ContextType.ALBUM, id, title)) }
                            .onFailure { messenger.show(com.rubengb.kalena.core.AppError.from(it).message) }
                    }
                },
                downloaded = id in downloaded,
                onDownload = { toggleDownload(com.rubengb.kalena.offline.OfflineCollection.Type.ALBUM, id, title, subtitle, art) },
            )
        },
        playlistMenu = { id, name, art, local ->
            CardMenu(
                name, pinned("playlist", id),
                onPin = if (pinsOn) ({ togglePin(com.rubengb.kalena.data.library.LibraryPins.Pin("playlist", id, name, art?.itemId, art?.tag, localPath = local)) }) else null,
                onPlay = {
                    scope.launch {
                        runCatching { container.library.playlistSongs(id) }
                            .onSuccess { if (it.isNotEmpty()) container.player.play(it, 0, PlaybackContext(ContextType.PLAYLIST, id, name)) }
                            .onFailure { messenger.show(com.rubengb.kalena.core.AppError.from(it).message) }
                    }
                },
                downloaded = id in downloaded,
                onDownload = { toggleDownload(com.rubengb.kalena.offline.OfflineCollection.Type.PLAYLIST, id, name, null, art) },
            )
        },
        favoritesMenu = {
            CardMenu(
                "Favoritas", false, onPin = null,
                onPlay = {
                    scope.launch {
                        runCatching { container.library.favoriteSongs(shuffle = false) }
                            .onSuccess { if (it.isNotEmpty()) container.player.play(it, 0, PlaybackContext(ContextType.FAVORITES, title = "Favoritas")) }
                    }
                },
                downloaded = false, onDownload = null,
            )
        },
    )
}

/**
 * Biblioteca with «Descargadas» on (3.3.0, as Material's): only what is on the phone — the songs
 * downloaded, the albums and playlists downloaded, and the artists of those songs.
 */
@Composable
private fun DownloadedTab(tab: LibraryTab, contentPadding: PaddingValues, config: ViewConfig, query: String, songSort: com.rubengb.kalena.data.repository.SongSort, albumSort: com.rubengb.kalena.data.repository.AlbumSort, /** Favoritos: only the favourite songs. */ favorites: Boolean, onOpen: (LibraryTarget) -> Unit) {
    val container = LocalAppContainer.current
    val collections by container.offline.collections.collectAsStateWithLifecycle()
    val downloadedIds = LocalDownloadedIds.current
    // 3.17.0 (as Material's): the search and the order do work here too; in Favoritos, its songs.
    val hearts by container.favorites.overrides.collectAsStateWithLifecycle()
    val onPhone = remember(downloadedIds, favorites, hearts) { container.offline.completedSongs().let { l -> if (favorites) l.filter { hearts[it.id] ?: it.isFavorite } else l } }
    val songs = remember(onPhone, query, songSort) { downloadedInOrder(onPhone.filter { it.matches(query) }, songSort) }
    val actions = rememberLibraryActions()
    val player by container.player.state.collectAsStateWithLifecycle()
    var sheetSong by remember { mutableStateOf<Song?>(null) }
    sheetSong?.let { SongActionsSheet(it, onDismiss = { sheetSong = null }) }
    val empty = @Composable { if (query.isNotEmpty()) EmptyState("Sin resultados", "Nada de lo descargado coincide con «$query».") else EmptyState("Nada descargado", "Descarga canciones, álbumes o playlists para escucharlos sin conexión.") }
    if (tab == LibraryTab.SONGS) {
        if (songs.isEmpty()) { empty(); return }
        val downList = androidx.compose.foundation.lazy.rememberLazyListState()
        ReportScrolled { downList.canScrollBackward }
        LazyColumn(Modifier.fillMaxSize(), state = downList, contentPadding = contentPadding) {
            item(key = "actions") {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalButton(onClick = { container.player.play(songs, 0, PlaybackContext(ContextType.LIBRARY, title = "Descargadas")) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reproducir")
                    }
                    FilledTonalButton(onClick = { container.player.play(songs.shuffled(), 0, PlaybackContext(ContextType.LIBRARY, title = "Descargadas")) }) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Aleatorio")
                    }
                }
            }
            items(songs.size, key = { "sd" + songs[it].id }) { i ->
                val song = songs[i]
                SongRow(
                    song = song,
                    onClick = { container.player.play(songs, i, PlaybackContext(ContextType.LIBRARY, title = "Descargadas"), keepShuffle = true) },
                    onMore = { sheetSong = song },
                    isCurrent = player.current?.id == song.id,
                    isPlaying = player.isPlaying,
                    subtitle = listOfNotNull(song.artistLine, song.album).joinToString(" · "),
                    showArtwork = config.mode != ViewMode.TEXT,
                    compact = config.mode == ViewMode.COMPACT_LIST,
                )
            }
        }
        return
    }
    val items: List<Pair<String, @Composable () -> Unit>> = when (tab) {
        LibraryTab.ALBUMS -> collections.found(com.rubengb.kalena.offline.OfflineCollection.Type.ALBUM, query, albumSort).map { c ->
            ("a_" + c.id) to @Composable {
                WithCardMenu(actions.albumMenu(c.id, c.title, c.subtitle, c.artwork)) { open ->
                    LibItemView(LibItem(title = c.title, subtitle = c.subtitle, artwork = c.artwork, localPath = c.localCover, placeholder = Icons.Rounded.Album, onClick = { onOpen(LibraryTarget.Album(c.id)) }, onLongClick = open, offline = true, titleFont = Sonora.visual.galaxy), config.mode)
                }
            }
        }
        LibraryTab.PLAYLISTS -> collections.found(com.rubengb.kalena.offline.OfflineCollection.Type.PLAYLIST, query, albumSort).map { c ->
            ("p_" + c.id) to @Composable {
                WithCardMenu(actions.playlistMenu(c.id, c.title, c.artwork, c.localCover)) { open ->
                    LibItemView(LibItem(title = c.title, subtitle = c.subtitle, artwork = c.artwork, localPath = c.localCover, placeholder = Icons.AutoMirrored.Rounded.QueueMusic, onClick = { onOpen(LibraryTarget.Playlist(c.id)) }, onLongClick = open, offline = true, mark = com.rubengb.kalena.ui.components.CoverMark(c.title, outline = true)), config.mode)
                }
            }
        }
        else -> onPhone.flatMap { it.artists }.filter { it.id != null && it.name.contains(query, ignoreCase = true) }.distinctBy { it.id }.map { a ->
            ("r_" + a.id) to @Composable {
                LibItemView(LibItem(title = a.name, subtitle = if (config.mode.isGrid) null else "Artista", artwork = com.rubengb.kalena.domain.model.ArtworkRef(a.id!!, null), placeholder = Icons.Rounded.Person, monogram = a.name, onClick = { onOpen(LibraryTarget.Artist(a.id!!)) }, round = true), config.mode)
            }
        }
    }
    if (items.isEmpty()) { empty(); return }
    val m = gridMetrics(config)
    val downGrid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    ReportScrolled { downGrid.canScrollBackward }
    LazyVerticalGrid(
        state = downGrid,
        columns = gridCells(config),
        contentPadding = PaddingValues(start = m.horizontal, end = m.horizontal, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(m.spacing),
        verticalArrangement = Arrangement.spacedBy(m.rowSpacing),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(items.size, key = { items[it].first }) { i -> items[i].second() }
    }
}

@Composable
private fun galaxyChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = Sonora.colors.accent.copy(alpha = 0.22f),
    selectedLabelColor = Sonora.colors.textPrimary,
    labelColor = Sonora.colors.textSecondary,
)

/** «Todo»'s bar (One UI): its order, Material's (Recientes, Nombre, Añadidos), and in «Descargadas» what to show. */
@Composable
private fun AllBar(sort: com.rubengb.kalena.ui.material.AllSort, onSort: (com.rubengb.kalena.ui.material.AllSort) -> Unit, kindChip: (@Composable () -> Unit)?, side: androidx.compose.ui.unit.Dp) {
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = side, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            FilterChip(
                selected = false, onClick = { open = true }, label = { Text(sort.label) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = galaxyChipColors(),
            )
            com.rubengb.kalena.ui.components.KalenaMenu(expanded = open, onDismissRequest = { open = false }, header = com.rubengb.kalena.ui.components.SheetHeader.Plain(Icons.AutoMirrored.Rounded.Sort, "Ordenar")) {
                com.rubengb.kalena.ui.material.AllSort.entries.forEach { o ->
                    DropdownMenuItem(text = { Text(o.label) }, onClick = { onSort(o); open = false })
                }
            }
        }
        kindChip?.invoke()
    }
}

/** «Descargadas» (One UI): «Todo» or one kind, as Material's «Mostrar». */
@Composable
private fun ShowChip(name: String, labels: List<String>, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = true, onClick = { open = true }, label = { Text(name) },
            leadingIcon = { Icon(Icons.Rounded.DownloadDone, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.semantics { contentDescription = "Mostrar: $name" },
            colors = galaxyChipColors(),
        )
        com.rubengb.kalena.ui.components.KalenaMenu(expanded = open, onDismissRequest = { open = false }, header = com.rubengb.kalena.ui.components.SheetHeader.Plain(Icons.Rounded.DownloadDone, "Mostrar")) {
            labels.forEachIndexed { i, l -> DropdownMenuItem(text = { Text(l) }, onClick = { onPick(i); open = false }) }
        }
    }
}
