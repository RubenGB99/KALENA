package com.rubengb.kalena.ui.material

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.ui.library.LibItem
import com.rubengb.kalena.ui.library.LibItemView
import com.rubengb.kalena.ui.library.viewSection
import androidx.compose.ui.focus.focusRequester
import com.rubengb.kalena.core.outcome
import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.data.repository.AlbumSort
import com.rubengb.kalena.data.repository.ArtistSort
import com.rubengb.kalena.data.repository.SongSort
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.domain.model.Playlist
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.offline.OfflineCollection
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.CreatePlaylistDialog
import com.rubengb.kalena.ui.components.LocalDownloadedCollections
import com.rubengb.kalena.ui.components.LocalDownloadedIds
import com.rubengb.kalena.ui.library.LibraryTab
import com.rubengb.kalena.ui.library.LibraryViewModel
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.cardShell
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The prototype's tabs, in its order. */
private val ALL_TABS = listOf(LibraryTab.PLAYLISTS to "Playlists", LibraryTab.ARTISTS to "Artistas", LibraryTab.ALBUMS to "Álbumes", LibraryTab.SONGS to "Canciones")

/**
 * The orders, each section its own, the same as Galaxy's (3.3.0, Jorge 18-nov: «que la única
 * diferencia entre Galaxy y Material sea el aspecto»), «Recientes» kept: its icon in the menu.
 */
private fun sortIcon(name: String): String = when (name) {
    "RECENT", "LAST_PLAYED" -> "schedule"
    "TITLE", "NAME", "NAME_ASC" -> "sort_by_alpha"
    "NAME_DESC" -> "arrow_downward"
    "ARTIST" -> "person"
    "ALBUM" -> "album"
    "YEAR" -> "calendar_month"
    "ADDED", "CREATED" -> "library_add"
    "DURATION" -> "timer"
    "PLAYS" -> "trending_up"
    "RANDOM" -> "shuffle"
    "SONGS" -> "format_list_numbered"
    "CUSTOM" -> "drag_indicator"
    else -> "sort"
}

/** A request for Biblioteca's next opening, from Buscar's «Añadido recientemente». */
object MaterialLibraryLaunch {
    @Volatile var albumsByAdded = false
}

/** «Favoritas»: your favourite songs, as the first playlist (its id here). */
private const val FAVORITES_ID = "kalena:favoritas"

/**
 * Biblioteca in style Material, exactly the prototype's (`#tab-library`, `library()`):
 *
 * - «Biblioteca» (750 32/40) with «+» (new playlist) on the right.
 * - What you pinned (up to 8, long press anywhere to pin / unpin): 84 squares with 20 corners
 *   (artists round), a pin badge at their corner, the name under them.
 * - The tabs, sticking to the top: Playlists, Artistas, Álbumes, Canciones, with an indicator
 *   that slides between them (spatial-fast spring), and a swipe sideways on the list changes tab;
 *   the list leaves 40 towards where it came from (160 ms) and the new one comes 40 from the other
 *   side (340 ms, 60 later).
 * - The order (Recientes, Alfabético, Añadidos) and «Descargadas».
 * - Playlists and albums in two columns of 20-corner covers (their corners round to 32 pressed),
 *   ⋮ on each (Fijar arriba, Reproducir, Descargar); «Nueva playlist» first; artists in three
 *   columns of round photos; songs in a list after «Aleatorio».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MaterialLibraryScreen(
    contentPadding: PaddingValues,
    navigator: AppNavigator,
    /**
     * One section of Biblioteca on its own (3.1.3: «Canciones», «Álbumes», «Artistas» or «Playlists»
     * fixed in the bar, Rubén 10-nov: they still opened Galaxy's): its title, no tabs, no pins.
     */
    only: LibraryTab? = null,
    /**
     * Favoritos, the section (3.3.0, as Galaxy's): Canciones, Álbumes and Artistas with only the
     * favourites, no pins, no playlists.
     */
    favorites: Boolean = false,
    /** Buscar's «Ver todo» (3.3.0): Canciones, searching for it. */
    search: String? = null,
) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scheme = MaterialTheme.colorScheme
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val vm: LibraryViewModel = viewModel(key = "material-library" + (only?.name ?: "") + (if (favorites) "fav" else "") + (search?.let { "q:$it" } ?: "")) {
        LibraryViewModel(container.library, container.playlists, container.sync, container.player, search, only ?: if (favorites || search != null) LibraryTab.SONGS else LibraryTab.PLAYLISTS, lockFavorites = favorites)
    }
    val state by vm.state.collectAsStateWithLifecycle()
    val pins by container.libraryPins.pins.collectAsStateWithLifecycle()
    // Read here (the list below is not composable): Favoritos on (Ajustes → Reproducción).
    val favoritesShown = com.rubengb.kalena.ui.theme.Sonora.visual.favorites
    LaunchedEffect(Unit) { runCatching { container.libraryPins.load() } }
    val downloadedCollections = LocalDownloadedCollections.current
    val downloadedIds = LocalDownloadedIds.current
    val offlineCollections by container.offline.collections.collectAsStateWithLifecycle()

    // Kept while its page is in the back stack (Jorge, 9-nov: «al volver siempre se va a artistas»:
    // back from an album opened from Álbumes, the tab started again as Playlists and, that one being
    // off, the first one shown). The page's ViewModel remembers it; saved too, as the order.
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(vm.state.value.tab) }
    // The playlists' order: Galaxy's, kept in Jellyfin for every device (3.3.0).
    val playlistOrder by container.playlistOrder.order.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { container.playlistOrder.sync() } }
    // Galaxy's «Visualización» here too (Jorge, 3-nov): what you chose for each section; until
    // you choose, Material's own look (the prototype's covers, faces and songs).
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    // Only the sections switched on in Ajustes (Jorge, 4-nov); never none.
    val tabsShown = if (only != null) ALL_TABS.filter { it.first == only }
        else if (favorites) listOf(LibraryTab.SONGS to "Canciones", LibraryTab.ALBUMS to "Álbumes", LibraryTab.ARTISTS to "Artistas")
        else ALL_TABS.filter { it.first.section in settings.librarySections }.ifEmpty { ALL_TABS }
    val pinsOn = only == null && !favorites && com.rubengb.kalena.data.settings.LibrarySection.PINNED in settings.librarySections
    var viewSheet by remember { mutableStateOf(false) }
    // The section's own search (Jorge, 3-nov): only when Buscar is not in the bar.
    val ownSearch = !com.rubengb.kalena.ui.library.searchInBar(settings)
    var searching by remember { mutableStateOf(search != null) }
    LaunchedEffect(ownSearch) { if (!ownSearch && searching) { searching = false; vm.setSearch("") } }
    androidx.activity.compose.BackHandler(enabled = searching) { searching = false; vm.setSearch("") }
    var onlyDown by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var newPlaylist by remember { mutableStateOf(false) }
    var favoritesCount by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) { favoritesCount = runCatching { container.library.favoriteSongs(shuffle = false).size }.getOrNull() }
    var yearDialog by remember { mutableStateOf(false) }
    var arranging by remember { mutableStateOf(false) }
    if (yearDialog) {
        var text by remember { mutableStateOf("") }
        MaterialDialog(
            icon = "calendar_month", title = "Filtrar por año", text = null, confirm = "Aplicar",
            onConfirm = { text.toIntOrNull()?.takeIf { text.length == 4 }?.let(vm::setYear) ?: messenger.show("Escribe un año de cuatro cifras") },
            onDismiss = { yearDialog = false },
            body = {
                // 3.8.0: a soft block, as the other windows' fields.
                MaterialDialogField(
                    text, { v -> text = v.filter { it.isDigit() }.take(4) }, label = "Año (p. ej. 1997)",
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
            },
        )
    }
    if (arranging) {
        MaterialArrangePlaylists(
            playlistOrder.apply(state.playlists.orEmpty()),
            onDone = { ids -> container.playlistOrder.setCustom(ids) },
            onDismiss = { arranging = false; if (playlistOrder.sort != com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM) container.playlistOrder.setSort(com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM) },
        )
    }
    if (newPlaylist) CreatePlaylistDialog(onDismiss = { newPlaylist = false }, onCreate = { name ->
        newPlaylist = false
        vm.createPlaylist(name) { messenger.show(it) }
    })
    if (viewSheet) {
        val section = tab.viewSection
        com.rubengb.kalena.ui.library.ViewOptionsSheet(
            section,
            settings.viewConfigs[section]?.let(section::sanitize) ?: nativeConfig(section),
            onChange = { c -> scope.launch { container.settings.update { it.copy(viewConfigs = it.viewConfigs + (section to c)) } } },
            onDismiss = { viewSheet = false },
        )
    }

    // Pinning (long press, or ⋮ → Fijar arriba). The newest pin pops in (scale 0.6 → 1, overshoot).
    var popped by remember { mutableStateOf<String?>(null) }
    val togglePin: (LibraryPins.Pin) -> Unit = { pin ->
        scope.launch {
            when (container.libraryPins.toggle(pin)) {
                LibraryPins.Toggle.PINNED -> { popped = pin.kind + pin.id; messenger.show("${pin.title} fijado arriba") }
                LibraryPins.Toggle.UNPINNED -> messenger.show("${pin.title} ya no está fijado")
                LibraryPins.Toggle.FULL -> messenger.show("Puedes fijar hasta 8. Quita uno para fijar otro")
            }
        }
    }
    val longPin: (LibraryPins.Pin) -> Unit = { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); togglePin(it) }
    fun isPinned(kind: String, id: String) = pins.any { it.kind == kind && it.id == id }

    val playAlbum: (String, String) -> Unit = { id, title ->
        scope.launch {
            when (val r = outcome { container.library.albumSongs(id) }) {
                is Outcome.Success -> if (r.value.isNotEmpty()) container.player.play(r.value, 0, PlaybackContext(ContextType.ALBUM, id, title))
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
    val playPlaylist: (String, String) -> Unit = { id, title ->
        scope.launch {
            when (val r = outcome { if (id == FAVORITES_ID) container.library.favoriteSongs(shuffle = false) else container.library.playlistSongs(id) }) {
                is Outcome.Success -> if (r.value.isNotEmpty()) container.player.play(r.value, 0, if (id == FAVORITES_ID) PlaybackContext(ContextType.FAVORITES, title = "Favoritas") else PlaybackContext(ContextType.PLAYLIST, id, title))
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
    val toggleDownload: (OfflineCollection.Type, String, String, String?, ArtworkRef?) -> Unit = { type, id, title, subtitle, art ->
        scope.launch {
            if (id in downloadedCollections) {
                container.offline.removeCollection(id)
                messenger.show("$title ya no está descargado")
            } else {
                val songs = runCatching { if (type == OfflineCollection.Type.ALBUM) container.library.albumSongs(id) else container.library.playlistSongs(id) }.getOrDefault(emptyList())
                if (songs.isEmpty()) messenger.show("No se ha podido descargar $title")
                else {
                    container.offline.downloadCollection(OfflineCollection(id, type, title, subtitle, art, songIds = songs.map { it.id }), songs)
                    messenger.show("Descargando $title")
                }
            }
        }
    }

    // Tab change: the leaving list goes −dir × 40 fading (160 ms, emphasized-accelerate); the
    // new one comes from dir × 40 (340 ms emphasized-decelerate, 60 ms later).
    val listAnim = remember { Animatable(1f) }
    var shownTab by remember { mutableStateOf(tab) }
    var dir by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    var stickAt by remember { mutableIntStateOf(1) }
    val reduceMotion = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val selectTab: (LibraryTab) -> Unit = { k ->
        if (k != tab) {
            dir = (tabsShown.indexOfFirst { it.first == k } - tabsShown.indexOfFirst { it.first == tab }).let { if (it > 0) 1 else -1 }
            tab = k
            vm.selectTab(k)
        }
    }
    // A section switched off while it was open: the first one shown instead.
    LaunchedEffect(tabsShown) { if (tabsShown.none { it.first == tab }) selectTab(tabsShown.first().first) }
    // Buscar › «Añadido recientemente» (3.2.0): Álbumes, the newest added first.
    LaunchedEffect(Unit) {
        if (only == null && MaterialLibraryLaunch.albumsByAdded) {
            MaterialLibraryLaunch.albumsByAdded = false
            if (tabsShown.any { it.first == LibraryTab.ALBUMS }) selectTab(LibraryTab.ALBUMS)
            vm.setAlbumSort(AlbumSort.ADDED)
            listState.scrollToItem(0)
        }
    }
    LaunchedEffect(tab) {
        if (tab == shownTab) return@LaunchedEffect
        if (reduceMotion) { shownTab = tab; return@LaunchedEffect }
        listAnim.animateTo(-1f, tween(100, easing = EmphasizedAccelerate))
        shownTab = tab
        // Past the tabs: back to where they stick (prototype: scrollTop = stick).
        if (listState.firstVisibleItemIndex > stickAt) listState.scrollToItem(stickAt)
        listAnim.snapTo(0f)
        listAnim.animateTo(1f, tween(340, easing = EmphasizedDecelerate))
    }
    val density = LocalDensity.current
    val bodyLayer: Modifier = Modifier.graphicsLayer {
        val v = listAnim.value
        if (v < 0f) { alpha = 1f + v * 1.6f; translationX = -dir * 40.dp.toPx() * (-v) }
        else { alpha = v; translationX = dir * 40.dp.toPx() * (1f - v) }
    }

    // The body (what changes with the tab).
    val albums = vm.albums.collectAsLazyPagingItems()
    val artists = vm.artists.collectAsLazyPagingItems()
    val songs = vm.songs.collectAsLazyPagingItems()
    val query = state.filter.search.trim()
    // Only the ones chosen for this mode (Jorge, 8-dic).
    val here = com.rubengb.kalena.ui.components.rememberPlaylistsHere()
    val playlists = remember(state.playlists, playlistOrder, query, here) {
        // Searching finds them all, also the ones hidden in this mode (Jorge, 9-dic: «Dónde aparece» says
        // you can find them by searching, and the playlists' own search did not).
        val l = if (query.isEmpty()) here(state.playlists.orEmpty()) else state.playlists.orEmpty().filter { it.name.contains(query, ignoreCase = true) }
        playlistOrder.apply(l)
    }
    // (Galaxy's too: the order it shows, for «Personalizado» to start from.)
    // All of them, also the ones hidden in this mode («Dónde aparece»): «Personalizado» starts from the whole order.
    LaunchedEffect(state.playlists, playlistOrder, query) { if (query.isEmpty() && state.playlists != null) container.playlistOrder.shown(playlistOrder.apply(state.playlists.orEmpty()).map { it.id }) }
    // Rubén, 19-nov: with «A mano», hold a playlist and drag it, as in Galaxy (not while searching or
    // with «Descargadas»: only part is listed). The order shown follows the finger until let go.
    var dragOrder by remember(playlists) { mutableStateOf<List<String>?>(null) }
    val playlistsShown = dragOrder?.let { ids -> val byId = playlists.associateBy { it.id }; ids.mapNotNull(byId::get) } ?: playlists
    val playlistDrag = rememberMaterialRowDrag(
        listState,
        onMove = { from, to ->
            val ids = (dragOrder ?: playlists.map { it.id }).toMutableList()
            val a = ids.indexOf(from); val b = ids.indexOf(to)
            if (a >= 0 && b >= 0) { ids.add(b, ids.removeAt(a)); dragOrder = ids }
        },
        onEnd = { dragOrder?.let { container.playlistOrder.setCustom(it) } },
        canMoveOver = { k -> k != FAVORITES_ID },
    )
    val downloadedArtists = remember(downloadedIds, onlyDown) {
        if (!onlyDown) emptyList() else container.offline.completedSongs().flatMap { it.artists }.filter { it.id != null }.distinctBy { it.id }
            .sortedBy { it.name.lowercase() }
            .map { com.rubengb.kalena.domain.model.Artist(it.id!!, it.name, com.rubengb.kalena.domain.model.ArtworkRef(it.id, null), null, null, false) }
    }
    val side = if (tablet) 24.dp else 16.dp
    // The tab's chosen view (null: Material's own) and its columns.
    val chosen = settings.viewConfigs[shownTab.viewSection]?.let(shownTab.viewSection::sanitize)
    val native = chosen == null || chosen.mode == nativeConfig(shownTab.viewSection).mode
    val screenW = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    fun colsOf(c: com.rubengb.kalena.data.settings.ViewConfig): Int = when {
        !c.mode.isGrid -> 1
        c.columns > 0 -> c.columns
        else -> ((screenW - side * 2 + 12.dp) / (com.rubengb.kalena.ui.library.gridMinWidth(c.mode) + 12.dp)).toInt().coerceAtLeast(1)
    }
    val cols = chosen?.columns?.takeIf { native && it > 0 } ?: if (tablet) 5 else 2
    val faceCols = chosen?.columns?.takeIf { native && it > 0 } ?: if (tablet) 7 else 3
    val otherCols = if (chosen != null && !native) colsOf(chosen) else 1

    // Swipe sideways on the list: the next or previous tab (prototype: > 60, 1.5 × more than down, < 600 ms).
    val swipe = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val t0 = down.uptimeMillis
            var last = down.position
            var upTime = t0
            // A song's own swipe (its options, 3.2.5) takes the gesture: then no tab change too
            // (the independent review: a swipe on a song also moved to the next tab).
            var taken = false
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Final)
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (c.isConsumed && c.pressed && abs(c.position.x - down.position.x) > abs(c.position.y - down.position.y)) taken = true
                last = c.position
                upTime = c.uptimeMillis
                if (!c.pressed) break
            }
            val dx = (last.x - down.position.x) / density.density
            val dy = (last.y - down.position.y) / density.density
            if (!taken && abs(dx) > 60f && abs(dx) > abs(dy) * 1.5f && upTime - t0 < 600) {
                val i = tabsShown.indexOfFirst { it.first == tab } + if (dx < 0) 1 else -1
                tabsShown.getOrNull(i)?.let { selectTab(it.first) }
            }
        }
    }

    // Animated covers stand still here (their «Miniatura»): they move only in the album's page
    // (Rubén, 12-nov, 14:47: «quiero que se mueva solo al entrar en el álbum»; from 4-nov to then
    // they moved in this grid too). So the cover that flies to the page is the still one, and the
    // page's starts moving from its first frame, with no jump.
    // The list starts below the status bar (Rubén's video of 12-nov, 13:00: the tabs, stuck at the
    // top, went under the clock, the battery and the Wi-Fi): what scrolls up goes out of sight
    // there, and the tabs stop right below it.
    // (The tabs stay at the top once the list has gone past their own place: the title, and the
    // pinned row when there is one, above them. By index, not by where the sticky header is laid.)
    val pinsAbove = pinsOn && (if (favoritesShown) pins else pins.filter { it.id != FAVORITES_ID }).isNotEmpty()
    val tabsIndex = if (pinsAbove) 2 else 1
    val tabsStuck by remember(listState, tabsIndex) {
        androidx.compose.runtime.derivedStateOf {
            listState.firstVisibleItemIndex > tabsIndex || (listState.firstVisibleItemIndex == tabsIndex && listState.firstVisibleItemScrollOffset > 0)
        }
    }
    // Jorge, 18-nov: with the tabs stuck, the list showed round the card's corners and at its sides.
    // He chose «degradado»: nothing shows round the card, and under it the list fades out as it goes
    // up (cleared from the layer, so the page's own light shows there, whatever its colour).
    var tabsH by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().materialDragArea(playlistDrag)
            .graphicsLayer { compositingStrategy = if (tabsStuck) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }
            .drawWithContent {
                drawContent()
                if (tabsStuck && tabsH > 0) {
                    val h = tabsH.toFloat()
                    val fade = 28.dp.toPx()
                    // (3.8.16: round the pill, the same shape it is drawn with.)
                    val pill = pillRect(size.width, h, tabsShown.size, tablet, this)
                    val around = androidx.compose.ui.graphics.Path().apply {
                        op(
                            androidx.compose.ui.graphics.Path().apply { addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, h)) },
                            androidx.compose.ui.graphics.Path().apply { addRoundRect(pill) },
                            androidx.compose.ui.graphics.PathOperation.Difference,
                        )
                    }
                    drawPath(around, Color.Black, blendMode = androidx.compose.ui.graphics.BlendMode.DstOut)
                    // The fade comes in as the list goes past the point where the tabs stick (review:
                    // all at once it looked like a flicker there).
                    val past = if (listState.firstVisibleItemIndex > tabsIndex) 1f else (listState.firstVisibleItemScrollOffset / fade).coerceIn(0f, 1f)
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black.copy(alpha = past), 1f to Color.Transparent, startY = h, endY = h + fade),
                        topLeft = Offset(0f, h), size = Size(size.width, fade), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                    )
                }
            }
            .then(swipe),
        state = listState, contentPadding = contentPadding,
    ) {
        item(key = "title") {
            // The title ⇄ the search bar with «Blur Focus» (without the blur in Material), as in
            // Buscar (Jorge, 10-dic).
            com.rubengb.kalena.ui.components.FocusSwap(searching) { searchingNow ->
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searchingNow) {
                    LibrarySearchField(
                        query = state.filter.search,
                        onQuery = vm::setSearch,
                        placeholder = "Buscar en ${(ALL_TABS.firstOrNull { it.first == tab } ?: ALL_TABS.first()).second.lowercase()}",
                        onClose = { searching = false; vm.setSearch("") },
                        modifier = Modifier.weight(1f),
                    )
                    // On the phone «Visualización» stays up here while searching too (it never changes row).
                    if (!tablet) IconButton48("grid_view", "Visualización") { viewSheet = true }
                } else {
                    Text(if (favorites) "Favoritos" else tabsShown.singleOrNull()?.takeIf { only != null }?.second ?: "Biblioteca", style = MaterialTitles.screen(tablet), color = scheme.onSurface, maxLines = 1, softWrap = false,
                        // With four buttons on a narrow phone (or large text) the title shrinks, never breaks.
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTitles.screen(tablet).fontSize),
                        modifier = Modifier.weight(1f).semantics { heading() })
                    if (ownSearch) IconButton48("search", "Buscar en la biblioteca") { searching = true }
                    // 3.8.5 (Rubén, 17-dic, the review): on the phone «Visualización» goes up here, so the
                    // filters (Favoritos, Año, Descargadas) fit whole in their row and none looks cut.
                    if (!tablet) IconButton48("grid_view", "Visualización") { viewSheet = true }
                    // Descargas, as Galaxy's button (3.3.0).
                    if (only == null && !favorites) IconButton48("download", "Descargas") { navigator.openOffline() }
                    if (!favorites && (only == null || only == LibraryTab.PLAYLISTS)) IconButton48("add", "Nueva playlist") { newPlaylist = true }
                }
            }
            }
        }
        // Favoritos off: a «Favoritas» pinned before is not shown either.
        val shownPins = if (favoritesShown) pins else pins.filter { it.id != FAVORITES_ID }
        if (pinsOn && shownPins.isNotEmpty()) item(key = "pins") {
            FadingRow(
                Modifier.padding(top = 4.dp, bottom = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(shownPins, key = { it.kind + it.id }) { p ->
                    PinTile(p, pop = popped == p.kind + p.id, onOpen = {
                        when (p.kind) {
                            "artist" -> navigator.openArtist(p.id)
                            "album" -> navigator.openAlbum(p.id)
                            else -> if (p.id == FAVORITES_ID) navigator.openFavoriteSongs() else navigator.openPlaylist(p.id)
                        }
                    }, onLong = { longPin(p) })
                }
            }
        }
        if (tabsShown.size > 1) stickyHeader(key = "tabs") {
            Box(Modifier.onSizeChanged { tabsH = it.height }) { LibraryTabs(tabsShown, tab, onSelect = selectTab, tablet = tablet) }
        }
        item(key = "tools") {
            // The order of the section shown, its own (3.3.0: Galaxy's options, «Recientes» kept),
            // and the filters: Favoritos, Año, Descargadas; they scroll sideways when they do not fit.
            val sortLabel = when (tab) {
                LibraryTab.SONGS -> state.songSort.label
                LibraryTab.ALBUMS -> state.albumSort.label
                LibraryTab.ARTISTS -> state.artistSort.label
                else -> playlistOrder.sort.label
            }
            val sortEntries: List<MenuEntry> = when (tab) {
                LibraryTab.SONGS -> SongSort.entries.map { o -> MenuEntry(sortIcon(o.name), o.label, checked = o == state.songSort) { vm.setSongSort(o) } }
                LibraryTab.ALBUMS -> AlbumSort.entries.map { o -> MenuEntry(sortIcon(o.name), o.label, checked = o == state.albumSort) { vm.setAlbumSort(o) } }
                LibraryTab.ARTISTS -> ArtistSort.entries.map { o -> MenuEntry(sortIcon(o.name), o.label, checked = o == state.artistSort) { vm.setArtistSort(o) } }
                // «Personalizado» opens the list to place them by hand (Galaxy drags in its grid; here a
                // long press is the playlist's menu, so the list in a sheet).
                else -> com.rubengb.kalena.data.repository.PlaylistSort.entries.map { o ->
                    MenuEntry(sortIcon(o.name), o.label, checked = o == playlistOrder.sort) {
                        if (o == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM) arranging = true else container.playlistOrder.setSort(o)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                // More to the right: the row fades out at its edge (a chip cut there read as a fault).
                val chipsScroll = androidx.compose.foundation.rememberScrollState()
                Row(
                    Modifier.weight(1f)
                        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val fade = 32.dp.toPx()
                            if (chipsScroll.canScrollForward) drawRect(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.Black, startX = size.width - fade, endX = size.width),
                                topLeft = Offset(size.width - fade, 0f), size = Size(fade, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                            )
                            if (chipsScroll.canScrollBackward) drawRect(
                                androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = 0f, endX = fade),
                                size = Size(fade, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                            )
                        }
                        .horizontalScroll(chipsScroll),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    var sortOpen by remember { mutableStateOf(false) }
                    Box {
                        Row(
                            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { sortOpen = true }.padding(start = 8.dp, end = 12.dp)
                                .semantics { contentDescription = "Ordenar: $sortLabel" },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            MSym("swap_vert", size = 20.dp, tint = scheme.primary)
                            Text(sortLabel, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
                        }
                        MaterialMenu(sortOpen, { sortOpen = false }, sortEntries, fromRight = false, look = MenuLook.CHOICE)
                    }
                    // They do not touch what is downloaded (as Galaxy's, hidden then).
                    if (!onlyDown && tab != LibraryTab.PLAYLISTS && !state.favoritesLocked && (favoritesShown || state.filter.favoritesOnly)) {
                        FilterChip("Favoritos", state.filter.favoritesOnly) { vm.toggleFavoritesOnly() }
                    }
                    if (!onlyDown && (tab == LibraryTab.SONGS || tab == LibraryTab.ALBUMS)) {
                        val y = state.filter.year
                        FilterChip(y?.toString() ?: "Año", y != null) { if (y != null) vm.setYear(null) else yearDialog = true }
                    }
                    FilterChip("Descargadas", onlyDown) { onlyDown = !onlyDown }
                }
                if (tablet) IconButton48("grid_view", "Visualización") { viewSheet = true }
            }
        }
        // The list of the tab shown.
        when (shownTab) {
            LibraryTab.PLAYLISTS -> if (state.playlists == null) {
                // Loading or failed (3.3.0, as Galaxy): never an empty page with no word.
                item(key = "plState") {
                    val err = state.playlistsError
                    if (err != null) com.rubengb.kalena.ui.components.ErrorState(err, onRetry = { vm.loadPlaylists() }, modifier = Modifier.then(bodyLayer))
                    else com.rubengb.kalena.ui.components.ListSkeleton(Modifier.then(bodyLayer), rows = 6)
                }
            } else {
                val favorites = PlaylistRow(FAVORITES_ID, "Favoritas", favoritesCount, null)
                // Favoritos off (Ajustes → Reproducción): no «Favoritas», as Galaxy (Jorge, 10-nov).
                val all = (if (favoritesShown) listOf(favorites) else emptyList()) + playlistsShown.map { PlaylistRow(it.id, it.name, it.songCount, it) }
                val shown = if (onlyDown) all.filter { it.id in downloadedCollections } else all
                val canDrag = playlistOrder.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM && !onlyDown && query.isEmpty()
                val raised: (Any) -> Boolean = { c -> (c as? PlaylistRow)?.id == playlistDrag.dragging }
                // No «Nueva playlist» square (Jorge, 11-nov, on a tablet; Rubén, 19-nov, also on the
                // phone: «ya está también arriba a la derecha»): the + at the top does it.
                val cells: List<Any> = shown
                if (onlyDown && shown.isEmpty()) nothingDownloaded(bodyLayer)
                else if (!native) gridRows("plv", shown, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen), raised = raised) { p ->
                    val draggable = canDrag && p.playlist != null
                    Box(Modifier.materialDraggable(playlistDrag, p.id, draggable)) {
                    LibItemView(
                        LibItem(
                            title = p.name,
                            subtitle = p.count?.let { "$it ${if (it == 1) "canción" else "canciones"}" } ?: "Playlist",
                            artwork = p.playlist?.artwork,
                            localPath = p.playlist?.localCoverPath,
                            placeholder = if (p.playlist == null) androidx.compose.material.icons.Icons.Rounded.Favorite else androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic,
                            onClick = { if (p.id == FAVORITES_ID) navigator.openFavoriteSongs() else navigator.openPlaylist(p.id) },
                            onLongClick = if (canDrag) null else ({ longPin(pinOf("playlist", p.id, p.name, p.playlist?.artwork, p.playlist?.localCoverPath)) }),
                            offline = p.id in downloadedCollections,
                            // A playlist (not Favoritas): Kalena's frame and K, and its name where
                            // «Nombre de las playlists» says (Jorge, 10-nov), as in Galaxy.
                            mark = p.playlist?.let { com.rubengb.kalena.ui.components.CoverMark(p.name, outline = true) },
                        ),
                        chosen!!.mode,
                    )
                    }
                } else gridRows("pl", cells, cols, side, bodyLayer, rowGap = 16.dp, raised = raised) { cell ->
                    if (cell === NewPlaylistCell) NewPlaylistCard { newPlaylist = true }
                    else {
                        val p = cell as PlaylistRow
                        var menu by remember { mutableStateOf(false) }
                        val pinned = isPinned("playlist", p.id)
                        val down = p.id in downloadedCollections
                        // «Nombre de las playlists» (Jorge, 10-nov): what goes under the cover.
                        val names = com.rubengb.kalena.ui.theme.Sonora.visual.playlistNames
                        val isList = p.playlist != null
                        Box(Modifier.materialDraggable(playlistDrag, p.id, canDrag && isList)) {
                        CoverCard(
                            title = if (!isList || names.nameBelow) p.name else "",
                            subtitle = if (!isList || names.countBelow) p.count?.let { "$it ${if (it == 1) "canción" else "canciones"}" } ?: "Playlist" else "",
                            pinned = pinned, downloaded = down,
                            cover = { m -> if (p.playlist == null) FavoritesCover(m) else Artwork(p.playlist.artwork, contentDescription = null, modifier = m, size = ArtSize.MEDIUM, shape = RoundedCornerShape(20.dp), localPath = p.playlist.localCoverPath, placeholderIcon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic, mark = com.rubengb.kalena.ui.components.CoverMark(p.name)) },
                            onOpen = { if (p.id == FAVORITES_ID) navigator.openFavoriteSongs() else navigator.openPlaylist(p.id) },
                            // Jorge, 9-nov: no ⋮ on playlists (Kalena's K is in that corner); its menu
                            // (with «Fijar arriba») opens on a long press — with «A mano», the long
                            // press moves it instead (19-nov), as Galaxy's.
                            onLong = if (canDrag && isList) null else ({ menu = true }),
                            onMore = { menu = true },
                            more = false,
                            tint = if (p.playlist == null) MaterialTheme.colorScheme.surfaceContainerHigh else rememberCardTint(p.playlist.artwork, p.playlist.localCoverPath, 0.70f),
                        ) {
                            MaterialMenu(menu, { menu = false }, look = MenuLook.GROUPED, entries = listOfNotNull(
                                MenuEntry(if (pinned) "keep_off" else "push_pin", if (pinned) "Desfijar" else "Fijar arriba") { togglePin(pinOf("playlist", p.id, p.name, p.playlist?.artwork, p.playlist?.localCoverPath)) },
                                MenuEntry("play_arrow", "Reproducir") { playPlaylist(p.id, p.name) },
                                if (p.id == FAVORITES_ID) null else MenuEntry(if (down) "delete" else "download", if (down) "Quitar descarga" else "Descargar") { toggleDownload(OfflineCollection.Type.PLAYLIST, p.id, p.name, null, p.playlist?.artwork) },
                            ))
                        }
                        }
                    }
                }
            }
            LibraryTab.ALBUMS -> {
                if (onlyDown) {
                    val list = offlineCollections.filter { it.type == OfflineCollection.Type.ALBUM }.let { l ->
                        if (state.albumSort == AlbumSort.TITLE) l.sortedBy { it.title.lowercase() } else l
                    }
                    if (list.isEmpty()) nothingDownloaded(bodyLayer)
                    else if (!native) gridRows("aldv", list, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { c ->
                        LibItemView(albumItem(c.id, c.title, c.subtitle, c.artwork, c.localCover, true, navigator, longPin), chosen!!.mode)
                    } else gridRows("ald", list, cols, side, bodyLayer, rowGap = 16.dp) { c ->
                        AlbumCell(c.id, c.title, c.subtitle, c.artwork, c.localCover, isPinned("album", c.id), true, navigator, longPin, togglePin, playAlbum, toggleDownload)
                    }
                } else if (pagedState("al", albums, bodyLayer, "No hay álbumes")) Unit
                else if (!native) pagedGridRows("alv", albums, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { a ->
                    LibItemView(albumItem(a.id, a.title, a.artistLine, a.artwork, null, a.id in downloadedCollections, navigator, longPin), chosen!!.mode)
                } else pagedGridRows("al", albums, cols, side, bodyLayer, rowGap = 16.dp) { a ->
                    AlbumCell(a.id, a.title, a.artistLine, a.artwork, null, isPinned("album", a.id), a.id in downloadedCollections, navigator, longPin, togglePin, playAlbum, toggleDownload)
                }
            }
            LibraryTab.ARTISTS -> {
                if (onlyDown) {
                    // From the downloaded songs themselves (review of 15-nov: the filter looked only at
                    // the artists already loaded, so one far down the alphabet never showed).
                    val down = downloadedArtists
                    if (down.isEmpty()) item(key = "ardEmpty") { com.rubengb.kalena.ui.components.EmptyState("Sin artistas descargados", "Descarga canciones para escucharlas sin conexión.", Modifier.then(bodyLayer)) }
                    else if (!native) gridRows("ardv", down, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { a ->
                        LibItemView(LibItem(title = a.name, subtitle = if (chosen!!.mode.isGrid) null else "Artista", artwork = a.artwork, placeholder = androidx.compose.material.icons.Icons.Rounded.Person, monogram = a.name, round = true, onClick = { navigator.openArtist(a.id) }, onLongClick = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) }), chosen!!.mode)
                    } else gridRows("ard", down, faceCols, side, bodyLayer, rowGap = 20.dp) { a ->
                        FaceCard(a, onOpen = { navigator.openArtist(a.id) }, onLong = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) })
                    }
                } else if (pagedState("ar", artists, bodyLayer, "No hay artistas", circular = true)) Unit
                else if (!native) pagedGridRows("arv", artists, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { a ->
                    LibItemView(
                        LibItem(
                            title = a.name,
                            subtitle = if (chosen!!.mode.isGrid) null else "Artista",
                            artwork = a.artwork,
                            placeholder = androidx.compose.material.icons.Icons.Rounded.Person,
                            monogram = a.name,
                            round = true,
                            onClick = { navigator.openArtist(a.id) },
                            onLongClick = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) },
                        ),
                        chosen!!.mode,
                    )
                } else pagedGridRows("ar", artists, faceCols, side, bodyLayer, rowGap = 20.dp) { a ->
                    FaceCard(a, onOpen = { navigator.openArtist(a.id) }, onLong = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) })
                }
            }
            LibraryTab.SONGS -> {
                val downSongs = if (onlyDown) container.offline.completedSongs() else emptyList()
                if (!onlyDown || downSongs.isNotEmpty()) item(key = "shuffle") {
                    // «Reproducir» too, as Galaxy (3.3.0): from the first, in the order shown.
                    Row(Modifier.padding(start = side, end = side, top = 8.dp, bottom = 8.dp).then(bodyLayer), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaterialButton("Reproducir", "play_arrow", filled = true, iconFill = true, onClick = {
                            if (onlyDown) container.offline.completedSongs().takeIf { it.isNotEmpty() }?.let { container.player.play(it, 0, PlaybackContext(ContextType.LIBRARY, title = "Descargadas")) }
                            else vm.playSongsFrom(0, songs.itemSnapshotList) { messenger.show(it) }
                        })
                        MaterialButton("Aleatorio", "shuffle", filled = false, onClick = {
                            // With «Descargadas» on, only those (3.12.5: it mixed the whole library).
                            if (onlyDown) container.offline.completedSongs().takeIf { it.isNotEmpty() }?.let { container.player.play(it, 0, PlaybackContext(ContextType.LIBRARY, title = "Descargadas"), shuffle = true) }
                            else vm.shuffleAll { messenger.show(it) }
                        })
                    }
                }
                if (onlyDown) {
                    val list = downSongs
                    if (list.isEmpty()) nothingDownloaded(bodyLayer)
                    items(list.size, key = { "sd" + list[it].id }) { i ->
                        SongRow(list[i], downloaded = true, art = songArt(chosen), modifier = Modifier.padding(horizontal = side).then(bodyLayer)) {
                            container.player.play(list, i, PlaybackContext(ContextType.LIBRARY, title = "Descargadas"), keepShuffle = true)
                        }
                    }
                } else if (pagedState("s", songs, bodyLayer, "No hay canciones")) Unit
                else items(songs.itemCount, key = { i -> songs.peek(i)?.id?.let { "s$it" } ?: "s#$i" }) { i ->
                    val s = songs[i] ?: return@items
                    SongRow(s, downloaded = s.id in downloadedIds, art = songArt(chosen), modifier = Modifier.padding(horizontal = side).then(bodyLayer)) {
                        vm.playSongsFrom(i, songs.itemSnapshotList) { messenger.show(it) }
                    }
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(8.dp)) }
    }
    LaunchedEffect(pins.size, pinsOn) { stickAt = if (pinsOn && pins.isNotEmpty()) 2 else 1 }
}

private object NewPlaylistCell

/**
 * A paged list's loading, failure (with «Reintentar») or emptiness, as Galaxy's (3.3.0; the review
 * of 15-nov: without the server Álbumes, Artistas and Canciones were just blank). True when shown
 * (then the list itself is not). A list that failed loads again by itself when Jellyfin is back.
 */
private fun <T : Any> LazyListScope.pagedState(key: String, paged: androidx.paging.compose.LazyPagingItems<T>, layer: Modifier, empty: String, circular: Boolean = false): Boolean {
    val refresh = paged.loadState.refresh
    val what = when {
        paged.itemCount == 0 && (refresh is androidx.paging.LoadState.Loading || (refresh is androidx.paging.LoadState.NotLoading && !paged.loadState.append.endOfPaginationReached)) -> 0
        refresh is androidx.paging.LoadState.Error && paged.itemCount == 0 -> 1
        refresh is androidx.paging.LoadState.NotLoading && paged.itemCount == 0 && paged.loadState.append.endOfPaginationReached -> 2
        else -> return false
    }
    item(key = "${key}State$what") {
        val connection by LocalAppContainer.current.endpoints.state.collectAsStateWithLifecycle()
        val generation = (connection as? com.rubengb.kalena.data.network.ConnectionState.Connected)?.generation
        LaunchedEffect(generation) { if (generation != null && refresh is androidx.paging.LoadState.Error) paged.retry() }
        when (what) {
            0 -> com.rubengb.kalena.ui.components.ListSkeleton(Modifier.then(layer), rows = 6, circular = circular)
            1 -> com.rubengb.kalena.ui.components.ErrorState(com.rubengb.kalena.core.AppError.from((refresh as androidx.paging.LoadState.Error).error), onRetry = { paged.retry() }, modifier = Modifier.then(layer))
            else -> com.rubengb.kalena.ui.components.EmptyState(empty, "Prueba a cambiar la búsqueda o los filtros.", Modifier.then(layer))
        }
    }
    return true
}

private data class PlaylistRow(val id: String, val name: String, val count: Int?, val playlist: Playlist?)

private fun pinOf(kind: String, id: String, title: String, art: ArtworkRef?, local: String?) =
    LibraryPins.Pin(kind, id, title, art?.itemId, art?.tag, art?.type ?: "Primary", local)

/** [cells] in rows of [cols], [side] from the edges, 12 between columns, [rowGap] between rows. */
private fun <T> LazyListScope.gridRows(key: String, cells: List<T>, cols: Int, side: Dp, layer: Modifier, rowGap: Dp, raised: (T) -> Boolean = { false }, cell: @Composable (T) -> Unit) {
    val rows = (cells.size + cols - 1) / cols
    items(rows, key = { "$key$it" }) { r ->
        // The row of a playlist being dragged over the others (19-nov) is drawn above the rest.
        val up = (0 until cols).any { c -> cells.getOrNull(r * cols + c)?.let(raised) == true }
        Row(Modifier.zIndex(if (up) 1f else 0f).fillMaxWidth().padding(start = side, end = side, top = if (r == 0) 8.dp else 0.dp, bottom = rowGap).then(layer), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (c in 0 until cols) {
                // Keyed by the item: a row that now holds another one (the order changed) starts it
                // afresh, not with what the one before had loaded (Jorge's video of 25-nov, Artistas
                // by «Recientes»: Justice with Aitana's photo, then its initials, then nothing).
                Box(Modifier.weight(1f)) { cells.getOrNull(r * cols + c)?.let { androidx.compose.runtime.key(it) { cell(it) } } }
            }
        }
    }
}

/** The same for a paged list (rows load as they come). */
private fun <T : Any> LazyListScope.pagedGridRows(key: String, paged: LazyPagingItems<T>, cols: Int, side: Dp, layer: Modifier, rowGap: Dp, filter: ((T) -> Boolean)? = null, cell: @Composable (T) -> Unit) {
    if (filter != null) {
        val list = paged.itemSnapshotList.items.filter(filter)
        gridRows(key + "f", list, cols, side, layer, rowGap, cell = cell)
        return
    }
    val rows = (paged.itemCount + cols - 1) / cols
    items(rows, key = { "$key$it" }) { r ->
        Row(Modifier.fillMaxWidth().padding(start = side, end = side, top = if (r == 0) 8.dp else 0.dp, bottom = rowGap).then(layer), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (c in 0 until cols) {
                val i = r * cols + c
                Box(Modifier.weight(1f)) { if (i < paged.itemCount) paged[i]?.let { androidx.compose.runtime.key(it) { cell(it) } } }
            }
        }
    }
}

@Composable
private fun AlbumCell(
    id: String, title: String, subtitle: String?, art: ArtworkRef?, local: String?, pinned: Boolean, downloaded: Boolean,
    navigator: AppNavigator,
    longPin: (LibraryPins.Pin) -> Unit,
    togglePin: (LibraryPins.Pin) -> Unit,
    play: (String, String) -> Unit,
    toggleDownload: (OfflineCollection.Type, String, String, String?, ArtworkRef?) -> Unit,
    animate: Boolean = false,
    paused: Boolean = false,
) {
    var menu by remember { mutableStateOf(false) }
    CoverCard(
        title = title, subtitle = subtitle.orEmpty(), pinned = pinned, downloaded = downloaded,
        cover = { m -> Artwork(art, contentDescription = null, modifier = m, size = ArtSize.MEDIUM, shape = RoundedCornerShape(20.dp), localPath = local, placeholderIcon = androidx.compose.material.icons.Icons.Rounded.Album, animate = animate, paused = paused) },
        onOpen = { navigator.openAlbum(id) },
        onLong = { longPin(pinOf("album", id, title, art, local)) },
        onMore = { menu = true },
        tint = rememberCardTint(art, local, 0.70f),
    ) {
        MaterialMenu(menu, { menu = false }, look = MenuLook.GROUPED, entries = listOf(
            MenuEntry(if (pinned) "keep_off" else "push_pin", if (pinned) "Desfijar" else "Fijar arriba") { togglePin(pinOf("album", id, title, art, local)) },
            MenuEntry("play_arrow", "Reproducir") { play(id, title) },
            MenuEntry(if (downloaded) "delete" else "download", if (downloaded) "Quitar descarga" else "Descargar") { toggleDownload(OfflineCollection.Type.ALBUM, id, title, subtitle, art) },
        ))
    }
}

/** A 48 round icon button (prototype `.icon-btn`), the icon in on-surface-variant. */
@Composable
internal fun IconButton48(icon: String, label: String, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant, fill: Boolean = false, checked: Boolean? = null, onClick: () -> Unit) {
    // 3.8.0 (Rubén, 17-dic: «animaciones con sentido y oficiales de Material 3»): Material 3
    // Expressive's own icon buttons. Pressed, the round touch area turns into a rounded square on its
    // spring (IconButtonDefaults.shapes); one that is on or off ([checked]: «Me gusta», «Tus
    // emisoras») is a toggle whose shape changes too when it turns on (toggleableShapes), and its
    // symbol fills in, as Material Symbols do.
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    // Turned on (a «Me gusta»), the symbol gives a little jump as it fills: it says it took.
    // Only when it was this tap that turned it on, not when another song (already liked) comes in.
    val bump = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    var seen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(checked) }
    var tapped by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(checked) {
        val mine = tapped
        tapped = false
        if (mine && checked == true && seen == false && !reduce) {
            bump.snapTo(0.7f)
            bump.animateTo(1f, androidx.compose.animation.core.spring(0.35f, 600f))
        }
        seen = checked
    }
    val symbol: @Composable () -> Unit = {
        androidx.compose.animation.Crossfade(fill, Modifier.graphicsLayer { scaleX = bump.value; scaleY = bump.value }, animationSpec = if (reduce) androidx.compose.animation.core.snap() else com.rubengb.kalena.ui.theme.Expressive.fastEffects(), label = "fill") { f ->
            MSym(icon, tint = tint, fill = f)
        }
    }
    // Kalena's press too (Material's ripple is off in the app; a clear button shows no shape change).
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    if (checked != null) {
        androidx.compose.material3.IconToggleButton(
            checked = checked,
            interactionSource = press,
            onCheckedChange = { tapped = true; onClick() },
            shapes = androidx.compose.material3.IconButtonDefaults.toggleableShapes(),
            colors = androidx.compose.material3.IconButtonDefaults.iconToggleButtonColors(contentColor = tint, checkedContentColor = tint),
            modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(48.dp).pressOf(press) }.semantics { contentDescription = label },
            content = symbol,
        )
    } else {
        androidx.compose.material3.IconButton(
            onClick = onClick,
            shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
            colors = androidx.compose.material3.IconButtonDefaults.iconButtonColors(contentColor = tint),
            interactionSource = press,
            modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(48.dp).pressOf(press) }.semantics { contentDescription = label },
            content = symbol,
        )
    }
}

/** The prototype's filter chip (`.fchip`): outlined, filled tonal with a tick when on (the tick widens in). */
@Composable
internal fun FilterChip(label: String, on: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tick by animateDpAsState(if (on) 18.dp else 0.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "tick")
    val start by animateDpAsState(if (on) 8.dp else 14.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "chipStart")
    val bg by animateColorAsState(if (on) scheme.secondaryContainer else Color.Transparent, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "chipBg")
    val fg by animateColorAsState(if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "chipFg")
    Row(
        Modifier.height(32.dp).clip(RoundedCornerShape(8.dp)).background(bg)
            .then(if (on) Modifier else Modifier.border(1.dp, scheme.outlineVariant, RoundedCornerShape(8.dp)))
            .clickable(role = Role.Checkbox, onClick = onClick).padding(start = start, end = 14.dp)
            .semantics { contentDescription = label + if (on) ", activado" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(tick).height(18.dp), contentAlignment = Alignment.CenterStart) { if (tick > 1.dp) MSym("check", size = 18.dp, tint = fg) }
        if (tick > 0.dp) Spacer(Modifier.width(6.dp * (tick / 18.dp)))
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg, maxLines = 1)
    }
}

/**
 * The prototype's library tabs (`.ltabs`): on the screen's colour with a line under them, four
 * equal tabs 48 high (title-m 15, the chosen one in primary), and the indicator (3 high, at most
 * 72 wide, 24 narrower than its tab, rounded on top) moving on the spatial-fast spring.
 */
/** The pill's size (3.8.16): [PILL_H] high, [PILL_V] above and below it; in the tablet at most [PILL_TAB_W] for each tab. */
private val PILL_H = 52.dp
private val PILL_V = 6.dp
private const val PILL_TAB_W = 150

/**
 * Where the pill is in the tabs' row, [width] × [height] px (3.8.16): to clear the list round it
 * while the tabs are stuck at the top, the same shape the pill is drawn with.
 */
private fun pillRect(width: Float, height: Float, tabs: Int, tablet: Boolean, density: androidx.compose.ui.unit.Density): androidx.compose.ui.geometry.RoundRect = with(density) {
    // In whole pixels, as the layout places it (the review of 21-dic: in fractions it could miss
    // the pill by half a pixel, a thread of the list showing at its edge).
    val side = (if (tablet) 24.dp else 16.dp).roundToPx()
    val room = width.toInt() - 2 * side
    val w = if (tablet) minOf(room, (PILL_TAB_W * tabs + 8).dp.roundToPx()) else room
    val left = side + Math.round((room - w) / 2f)
    val top = PILL_V.roundToPx()
    val h = PILL_H.roundToPx()
    androidx.compose.ui.geometry.RoundRect(left.toFloat(), top.toFloat(), (left + w).toFloat(), (top + h).toFloat(), androidx.compose.ui.geometry.CornerRadius(h / 2f))
}

@Composable
private fun LibraryPillTabs(labels: List<String>, index: Int, onSelect: (Int) -> Unit, tablet: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val side = if (tablet) 24.dp else 16.dp
    // Where the fill is (a share of the row: 0 the first tab, 1 the second…); it glides from tab to
    // tab. Drawn from the pill's own size, so it is there in the very first frame (review of 21-dic:
    // laid out first and placed after, it came 1-2 frames late every time the page was shown).
    val x = remember { Animatable(index.toFloat()) }
    LaunchedEffect(index) { x.animateTo(index.toFloat(), MaterialSprings.spatialFast()) }
    Box(Modifier.fillMaxWidth().padding(horizontal = side, vertical = PILL_V), contentAlignment = Alignment.Center) {
        Box(
            (if (tablet) Modifier.widthIn(max = (PILL_TAB_W * labels.size + 8).dp).fillMaxWidth() else Modifier.fillMaxWidth())
                .height(PILL_H).clip(CircleShape).background(scheme.surfaceContainerHigh)
                .drawBehind {
                    val pad = 4.dp.toPx()
                    val each = (size.width - 2 * pad) / labels.size
                    val h = size.height - 2 * pad
                    drawRoundRect(scheme.secondaryContainer, topLeft = Offset(pad + each * x.value, pad), size = Size(each, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
                },
        ) {
          androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            // One size for all the names: the biggest (at most 15) at which every one fits its tab, in
            // the chosen tab's weight (review of 21-dic: on a narrow phone with big text each shrank
            // on its own, «Canciones» smaller than the rest).
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val base = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            val density = LocalDensity.current
            val room = with(density) { ((maxWidth - 8.dp) / labels.size - 12.dp).roundToPx() }
            val fontSize = remember(labels, room, base, density) {
                var f = 15f
                while (f > 11f && labels.any { measurer.measure(it, base.copy(fontSize = f.sp), maxLines = 1, softWrap = false).size.width > room }) f -= 0.5f
                f.sp
            }
            Row(Modifier.fillMaxSize().padding(4.dp).selectableGroup()) {
                labels.forEachIndexed { i, label ->
                    val sel = i == index
                    val c by animateColorAsState(if (sel) scheme.onSecondaryContainer else scheme.onSurfaceVariant, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "pillTab")
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(selected = sel, role = Role.Tab) { onSelect(i) }
                            .semantics { contentDescription = label + if (sel) ", seleccionada" else "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label, style = MaterialTheme.typography.titleMedium.copy(fontSize = fontSize, fontWeight = if (sel) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium),
                            color = c, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
        }
          }
    }
}

@Composable
private fun LibraryTabs(tabsShown: List<Pair<LibraryTab, String>>, current: LibraryTab, onSelect: (LibraryTab) -> Unit, tablet: Boolean) {
    LibraryPillTabs(tabsShown.map { it.second }, tabsShown.indexOfFirst { it.first == current }, { onSelect(tabsShown[it].first) }, tablet)
}

/** [LibraryTabs] for any list of [labels] (also «Sin conexión», 3.1.3). */
@Composable
internal fun MaterialLineTabs(labels: List<String>, index: Int, onSelect: (Int) -> Unit, tablet: Boolean, start: androidx.compose.ui.unit.Dp = 0.dp, background: Color? = null, line: Boolean = true) {
    val tabsShown = labels.mapIndexed { i, l -> i to l }
    val current = index
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var width by remember { mutableFloatStateOf(0f) }
    val x = remember { Animatable(0f) }
    val w = remember { Animatable(0f) }
    LaunchedEffect(index, width) {
        if (width <= 0f) return@LaunchedEffect
        val pad = with(density) { 8.dp.toPx() }
        val each = (width - 2 * pad) / tabsShown.size
        val iw = minOf(each - with(density) { 24.dp.toPx() }, with(density) { 72.dp.toPx() })
        val ix = pad + each * index + (each - iw) / 2
        if (w.value == 0f) { x.snapTo(ix); w.snapTo(iw) }
        else { launch { x.animateTo(ix, MaterialSprings.spatialFast()) }; launch { w.animateTo(iw, MaterialSprings.spatialFast()) } }
    }
    // The line under them goes all across (Jorge's video of 9-nov, tablet: with two tabs on, the
    // 720-wide block of four left the line stopping half way); on the tablet each tab is at most
    // 180 wide, from the left.
    Box(
        Modifier.fillMaxWidth().background(background ?: scheme.surface)
            .drawBehind { if (line) drawRect(scheme.outlineVariant, topLeft = Offset(0f, size.height - 1.dp.toPx()), size = Size(size.width, 1.dp.toPx())) },
    ) {
        Box(
            // start: where a centred page's column begins (Sin conexión on the tablet, 3.1.3).
            Modifier.padding(start = start).then(if (tablet) Modifier.width((180 * tabsShown.size + 16).dp) else Modifier.fillMaxWidth())
                .onGloballyPositioned { width = it.size.width.toFloat() }
                .drawBehind {
                    val h = 3.dp.toPx()
                    val r = 3.dp.toPx()
                    val path = Path().apply {
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(x.value, size.height - h, x.value + w.value, size.height + r, r, r))
                    }
                    clipRect(0f, 0f, size.width, size.height) { drawPath(path, scheme.primary) }
                },
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                tabsShown.forEach { (k, label) ->
                    val sel = k == current
                    val c by animateColorAsState(if (sel) scheme.primary else scheme.onSurfaceVariant, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "tabColour")
                    Box(
                        Modifier.weight(1f).height(48.dp).clickable(role = Role.Tab) { onSelect(k) }.semantics { contentDescription = label + if (sel) ", seleccionada" else "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), color = c, maxLines = 1)
                    }
                }
            }
        }
    }
}


/** A pinned item (`.pin`): 84 square with 20 corners (32 pressed; artists round), the pin badge, its name. */
@Composable
private fun PinTile(p: LibraryPins.Pin, pop: Boolean, onOpen: () -> Unit, onLong: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val round = p.kind == "artist"
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by animateDpAsState(if (round) 42.dp else if (pressed) 32.dp else 20.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "pinCorner")
    val appear = remember { Animatable(if (pop) 0f else 1f) }
    LaunchedEffect(pop) { if (pop && appear.value < 1f) appear.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.fastSpatial()) }
    Column(
        Modifier.width(84.dp)
            .graphicsLayer { val s = 0.6f + 0.4f * appear.value; scaleX = s; scaleY = s; alpha = appear.value.coerceIn(0f, 1f) }
            .combinedClickable(interactionSource = press, indication = null, role = Role.Button, onClick = onOpen, onLongClickLabel = "Desfijar", onLongClick = onLong)
            .semantics(mergeDescendants = true) { contentDescription = "${p.title}, fijado" },
    ) {
        Box(Modifier.size(84.dp)) {
            if (p.id == FAVORITES_ID) FavoritesCover(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)))
            else Artwork(p.artwork, contentDescription = null, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(corner)), size = ArtSize.SMALL, shape = RoundedCornerShape(corner), localPath = p.localPath, monogram = if (round) p.title else null, mark = if (p.kind == "playlist") com.rubengb.kalena.ui.components.CoverMark(p.title) else null)
            Box(
                // Top left (Jorge, 11-nov): the top right is the K's.
                Modifier.align(Alignment.TopStart).offset(x = 4.dp, y = 4.dp).size(22.dp).clip(CircleShape).background(scheme.surface.copy(alpha = 0.75f)),
                contentAlignment = Alignment.Center,
            ) { MSym("push_pin", size = 14.dp, fill = true, tint = scheme.primary) }
        }
        Text(p.title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(500)), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

/** «Favoritas»' card colour (its cover's purple, made deep as [rememberCardTint]'s). */

/** «Favoritas»' cover: the prototype's purple-to-pink square with a white heart. */
@Composable
private fun FavoritesCover(modifier: Modifier) {
    Box(modifier.drawBehind {
        drawRect(Brush.linearGradient(listOf(Color(0xFF7B2FF7), Color(0xFFF107A3)), start = Offset.Zero, end = Offset(size.width, size.height)))
        val k = size.width / 480f
        val heart = Path().apply {
            moveTo(240f * k, 352f * k)
            cubicTo(130f * k, 270f * k, 112f * k, 222f * k, 112f * k, 186f * k)
            cubicTo(112f * k, 146f * k, 144f * k, 116f * k, 182f * k, 116f * k)
            cubicTo(206f * k, 116f * k, 228f * k, 128f * k, 240f * k, 148f * k)
            cubicTo(252f * k, 128f * k, 274f * k, 116f * k, 298f * k, 116f * k)
            cubicTo(336f * k, 116f * k, 368f * k, 146f * k, 368f * k, 186f * k)
            cubicTo(368f * k, 222f * k, 350f * k, 270f * k, 240f * k, 352f * k)
            close()
        }
        drawPath(heart, Color.White)
    })
}

/**
 * A playlist or album (`.lcard`): the square cover with 20 corners (32 while pressed, 300 ms), ⋮
 * at its corner in white over a soft fade (3.1.4); the name in title-m 15 with the pin and the downloaded
 * marks after it in primary; what it holds under it.
 */
@Composable
internal fun CoverCard(
    title: String, subtitle: String, pinned: Boolean, downloaded: Boolean,
    cover: @Composable (Modifier) -> Unit,
    onOpen: () -> Unit, onLong: (() -> Unit)?, onMore: () -> Unit,
    more: Boolean = true,
    /** The new Material (16-nov): the card in its cover's colour ([rememberCardTint]), as on Inicio. */
    tint: Color? = null,
    menu: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 32.dp else 20.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "cardCorner")
    Column(
        // The whole card travels with its cover when its page opens or goes back (3.3.3).
        Modifier.cardShell().fillMaxWidth()
            .then(if (tint != null) Modifier.clip(RoundedCornerShape(TINTED_CORNER)).background(tint).padding(TINTED_PAD) else Modifier)
            .combinedClickable(interactionSource = press, indication = null, role = Role.Button, onClick = onOpen, onLongClickLabel = if (onLong == null) null else if (pinned) "Desfijar" else "Fijar arriba", onLongClick = onLong),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(corner)).background(scheme.surfaceContainerHigh)) {
            cover(Modifier.fillMaxSize())
            if (more) {
                // Rubén, 11-nov, 00:25-00:35: no circle with its shadow over the cover; a soft dark
                // fade from the corner (as over photos in Google's apps), with the symbol in white.
                // Inside the cover's clip, so it follows its corner (also while pressed).
                Box(
                    Modifier.align(Alignment.TopEnd).size(SCRIM).drawBehind {
                        drawRect(Brush.radialGradient(
                            // Light (Rubén, 00:42: «se nota demasiado lo oscuro»): the symbol's own soft shadow does the rest.
                            0f to Color.Black.copy(alpha = 0.36f), 0.55f to Color.Black.copy(alpha = 0.25f), 0.8f to Color.Black.copy(alpha = 0.08f), 1f to Color.Transparent,
                            center = Offset(size.width, 0f), radius = size.width,
                        ))
                    },
                )
            }
            Box(Modifier.align(Alignment.TopEnd).padding(4.dp)) {
                val morePress = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                if (more) androidx.compose.material3.IconButton(
                    onClick = onMore,
                    shapes = androidx.compose.material3.IconButtonDefaults.shapes(),
                    interactionSource = morePress,
                    modifier = with(com.rubengb.kalena.ui.components.KalenaPressScope) { Modifier.size(40.dp).pressOf(morePress) }.semantics { contentDescription = "Más opciones" },
                ) {
                    // White with a soft shadow of its own, so it reads on light covers (measured: CardMoreShots).
                    MSym("more_vert", tint = Color.White, weight = 500, shadow = OverPictureShadow)
                }
                menu()
            }
        }
        if (tint != null) {
            // The new Material's tinted card (Jorge, 25-nov: «Pon la chincheta en la parte derecha a la
            // altura del texto y que ese espacio se ajuste el tamaño dependiendo del contenido»): the
            // name only when it goes under the cover (not an empty line kept for it, nor for the pin),
            // and the pin and the downloaded mark at the right of what it holds. (The cards of a row
            // stay level: the name goes on the cover or under it for every playlist alike.)
            if (title.isNotEmpty()) Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), color = onCard(tint), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 4.dp, top = if (title.isEmpty()) 8.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(subtitle.ifEmpty { " " }, style = MaterialTheme.typography.bodyMedium, color = onCard(tint, variant = true), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (pinned) MSym("push_pin", size = 16.dp, fill = true, tint = scheme.primary)
                if (downloaded) MSym("download_done", size = 16.dp, tint = scheme.primary)
            }
            return@Column
        }
        // A playlist whose name is not wanted under it (Ajustes → «Nombre de las playlists»).
        if (title.isNotEmpty() || pinned || downloaded) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (pinned) MSym("push_pin", size = 16.dp, fill = true, tint = scheme.primary)
            if (downloaded) MSym("download_done", size = 16.dp, tint = scheme.primary)
        }
        if (subtitle.isNotEmpty() || title.isNotEmpty()) Text(subtitle.ifEmpty { " " }, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (title.isEmpty()) Modifier.padding(top = 8.dp) else Modifier)
    }
}

/** A tinted card ([CoverCard]'s tint): 24 corners, its cover 8 in (the cover's 20 inside, as on Inicio). */
private val TINTED_CORNER = 24.dp
private val TINTED_PAD = 8.dp

/** The fade behind a card's ⋮, from the cover's corner. */
private val SCRIM = 80.dp

/** «Nueva playlist» (`.lcard.new`): a dashed 20-corner square with «+» 40 in primary. */
@Composable
private fun NewPlaylistCard(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // (In the frame of the tinted cards beside it, the container's own colour: their covers level.)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(TINTED_CORNER)).background(scheme.surfaceContainer.copy(alpha = 0.6f)).clickable(role = Role.Button, onClick = onClick).padding(TINTED_PAD)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).drawBehind {
                val s = 2.dp.toPx()
                drawRoundRect(
                    scheme.outlineVariant,
                    topLeft = Offset(s / 2, s / 2),
                    size = Size(size.width - s, size.height - s),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx() - s / 2),
                    style = Stroke(width = s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            },
            contentAlignment = Alignment.Center,
        ) { MSym("add", size = 40.dp, tint = scheme.primary) }
        Text("Nueva playlist", style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp), color = scheme.onSurface, maxLines = 1, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        Text(" ", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 4.dp))
    }
}

/** An artist (`.lface`): the round photo, the name (label-l) and how many albums (label-m). */
@Composable
private fun FaceCard(a: Artist, onOpen: () -> Unit, onLong: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onClick = onOpen, onLongClickLabel = "Fijar arriba", onLongClick = onLong).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Artwork(a.artwork, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = CircleShape, monogram = a.name)
        Text(a.name, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        a.albumCount?.let { n ->
            Text("$n ${if (n == 1) "álbum" else "álbumes"}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(500)), color = scheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** A song (`.lsong`): the cover 52 with 10 corners, title body-l, «artist · album», downloaded mark, length, and its ⋮. */
@Composable
private fun SongRow(s: Song, downloaded: Boolean, modifier: Modifier, art: Dp? = 52.dp, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val player by LocalAppContainer.current.player.state.collectAsStateWithLifecycle()
    MaterialSongRow(
        s, listOfNotNull(s.artistLine.ifBlank { null }, s.album).joinToString(" · "), current = player.current?.id == s.id, onPlay = onClick, modifier = modifier, art = art,
    ) {
        if (downloaded) MSym("download_done", size = 18.dp, tint = scheme.primary)
        if (s.durationMs > 0) Text(formatDuration(s.durationMs), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = scheme.onSurfaceVariant)
        MaterialInPlaylistMark(s.id)
    }
}

/** Material's own look of each section, as «Visualización» would call it (shown until you choose). */
private fun nativeConfig(section: com.rubengb.kalena.data.settings.ViewSection): com.rubengb.kalena.data.settings.ViewConfig =
    com.rubengb.kalena.data.settings.ViewConfig(
        when (section) {
            com.rubengb.kalena.data.settings.ViewSection.ARTISTS -> com.rubengb.kalena.data.settings.ViewMode.GRID_ROUND
            com.rubengb.kalena.data.settings.ViewSection.SONGS -> com.rubengb.kalena.data.settings.ViewMode.LIST
            else -> com.rubengb.kalena.data.settings.ViewMode.GRID
        },
    )

/** The rows' gap of a chosen view: its grid spacing, or none between list rows. */
private fun rowGapOf(c: com.rubengb.kalena.data.settings.ViewConfig?): Dp =
    if (c != null && c.mode.isGrid) (c.spacing.dp + 6).dp else 0.dp

/** A song's cover in the chosen view: 52 (Lista, Material's own), 40 (Lista compacta), none (Solo texto). */
private fun songArt(c: com.rubengb.kalena.data.settings.ViewConfig?): Dp? = when (c?.mode) {
    com.rubengb.kalena.data.settings.ViewMode.COMPACT_LIST -> 40.dp
    com.rubengb.kalena.data.settings.ViewMode.TEXT -> null
    else -> 52.dp
}

private fun albumItem(
    id: String, title: String, subtitle: String?, art: ArtworkRef?, local: String?, downloaded: Boolean,
    navigator: AppNavigator, longPin: (LibraryPins.Pin) -> Unit,
) = LibItem(
    title = title,
    subtitle = subtitle?.ifBlank { null },
    artwork = art,
    localPath = local,
    placeholder = androidx.compose.material.icons.Icons.Rounded.Album,
    onClick = { navigator.openAlbum(id) },
    onLongClick = { longPin(pinOf("album", id, title, art, local)) },
    offline = downloaded,
)

/** The section's own search (Material's pill, 48 high): back arrow, the text, and «Borrar». */
@Composable
private fun LibrarySearchField(query: String, onQuery: (String) -> Unit, placeholder: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainerHigh),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton48("arrow_back", "Cerrar búsqueda", onClick = onClose)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, maxLines = 1)
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scheme.primary),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        if (query.isNotEmpty()) IconButton48("close", "Borrar") { onQuery("") }
    }
}

/** «Descargadas» with nothing in it: said, never an empty page (3.12.5; as Galaxy's). */
private fun androidx.compose.foundation.lazy.LazyListScope.nothingDownloaded(modifier: Modifier) = item(key = "nothingDown") {
    com.rubengb.kalena.ui.components.EmptyState("Nada descargado", "Descarga canciones, álbumes o playlists para escucharlos sin conexión.", modifier)
}
