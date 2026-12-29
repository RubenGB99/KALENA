package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.navigation.artSpot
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
import androidx.compose.foundation.layout.wrapContentWidth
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
import com.rubengb.kalena.ui.library.downloadedInOrder
import com.rubengb.kalena.ui.library.downloadedOrder
import com.rubengb.kalena.ui.library.found
import com.rubengb.kalena.ui.library.matches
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/** The tabs, in Rubén's order (27-dic: «Todo | Artistas | Álbumes | Canciones | Playlists | Descargadas»). */
private val ALL_TABS = listOf(LibraryTab.ARTISTS to "Artistas", LibraryTab.ALBUMS to "Álbumes", LibraryTab.SONGS to "Canciones", LibraryTab.PLAYLISTS to "Playlists")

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

/** «Favoritas»: your favourite songs, as the first playlist (its id here). */
private const val FAVORITES_ID = LIBRARY_FAVORITES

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
    // «Todo» (3.13.0): playlists, artists and albums in one list; where Biblioteca opens.
    val hasAll = only == null && !favorites && search == null && tabsShown.any { it.first != LibraryTab.SONGS } &&
        com.rubengb.kalena.data.settings.LibrarySection.ALL in settings.librarySections
    var all by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(hasAll) }
    var allSort by remember { mutableStateOf(com.rubengb.kalena.ui.library.LibraryOrderStore.read("all", AllSort.RECENT)) }
    var allGrid by remember { mutableStateOf(com.rubengb.kalena.ui.library.LibraryOrderStore.get("all_view") == "grid") }
    val allVm: LibraryAllViewModel? = if (!hasAll) null else viewModel(key = "material-library-all") { LibraryAllViewModel(container.library, container.sync, container.playlists.changes) }
    LaunchedEffect(hasAll) { if (!hasAll) all = false }
    val pinsOn = only == null && !favorites && com.rubengb.kalena.data.settings.LibrarySection.PINNED in settings.librarySections
    var viewSheet by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(search != null) }
    // («Canciones» is read as it goes: no «Todas» there.)
    val picks = rememberPickScope(null)
    androidx.activity.compose.BackHandler(enabled = searching) { searching = false; vm.setSearch("") }
    // «Descargadas», the last tab: what is on the phone, all of it or one kind ([all] and [tab], as outside).
    var down by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    /** The same, of the list on screen (it changes as the one before leaves). */
    var onlyDown by remember { mutableStateOf(down) }
    /** Its «Todo» is worked out (from the touch on, so it comes in already right). */
    var downReady by remember { mutableStateOf(false) }
    var newPlaylist by remember { mutableStateOf(false) }
    // Which songs are favourites (null: not known, without Jellyfin; then what the downloads remember).
    var favoriteSongs by remember { mutableStateOf<Set<String>?>(null) }
    val favoritesCount = favoriteSongs?.size
    LaunchedEffect(Unit) { favoriteSongs = runCatching { container.library.favoriteSongs(shuffle = false).mapTo(HashSet()) { it.id } }.getOrNull() }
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
            settings.viewConfigs[section]?.let(section::sanitize) ?: rowConfig(),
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
    var leaving by remember { mutableStateOf(false) }
    var shownTab by remember { mutableStateOf(tab) }
    var shownAll by remember { mutableStateOf(all) }
    var dir by remember { mutableIntStateOf(0) }
    // Each section keeps its own place.
    val allList = rememberLazyListState()
    val playlistList = rememberLazyListState()
    val artistList = rememberLazyListState()
    val albumList = rememberLazyListState()
    val songList = rememberLazyListState()
    val downList = rememberLazyListState()
    val listState = if (onlyDown) downList else if (shownAll) allList else when (shownTab) {
        LibraryTab.PLAYLISTS -> playlistList; LibraryTab.ARTISTS -> artistList; LibraryTab.ALBUMS -> albumList; LibraryTab.SONGS -> songList
    }
    val reduceMotion = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    // «Todo» is the first place; then the sections, in their order.
    fun placeOf(everything: Boolean, t: LibraryTab) = if (everything) -1 else tabsShown.indexOfFirst { it.first == t }
    fun move(everything: Boolean, k: LibraryTab, onPhone: Boolean) {
        if (onPhone != down || everything != all || (!everything && k != tab)) {
            dir = if (if (onPhone != down) onPhone else placeOf(everything, k) > placeOf(all, tab)) 1 else -1
            down = onPhone
            all = everything
            if (!everything) { tab = k; vm.selectTab(k) }
        } else scope.launch { listState.animateScrollToItem(0) } // Touched again: to its top.
    }
    val go: (Boolean, LibraryTab) -> Unit = { everything, k -> move(everything, k, false) }
    // (In Favoritos, its songs: of an album or an artist on the phone nobody says whether it is a favourite.)
    val goDown = { move(hasAll, if (favorites) LibraryTab.SONGS else tab, true) }
    val selectTab: (LibraryTab) -> Unit = { k -> go(false, k) }
    // A section switched off while it was open: the first one shown instead.
    LaunchedEffect(tabsShown) { if (!all && tabsShown.none { it.first == tab }) move(false, tabsShown.first().first, down) }
    LaunchedEffect(tab, all, down) {
        // Back to the same before it had left (two quick touches): as it was, never half gone.
        if (tab == shownTab && all == shownAll && down == onlyDown) { leaving = false; if (listAnim.value < 1f) listAnim.snapTo(1f); return@LaunchedEffect }
        if (all && shownAll && down == onlyDown) { shownTab = tab; leaving = false; if (listAnim.value < 1f) listAnim.snapTo(1f); return@LaunchedEffect }
        // (Never the list before for a moment: 0.4 s at most for the right one.)
        suspend fun right() { if (down && all) kotlinx.coroutines.withTimeoutOrNull(400) { androidx.compose.runtime.snapshotFlow { downReady }.first { it } } }
        if (reduceMotion) { right(); shownTab = tab; shownAll = all; if (down) downList.requestScrollToItem(0); onlyDown = down; return@LaunchedEffect }
        // (Its own way out: from 1 down to −1 the list began by moving to the wrong side, 3.13.0.)
        // (Already on its way out, or gone and waiting for the right one: it goes on from there.)
        if (!leaving) { listAnim.snapTo(0f); leaving = true }
        listAnim.animateTo(1f, tween(100, easing = EmphasizedAccelerate))
        right()
        shownTab = tab
        shownAll = all
        if (down) downList.requestScrollToItem(0)
        onlyDown = down
        listAnim.snapTo(0f)
        leaving = false
        listAnim.animateTo(1f, tween(340, easing = EmphasizedDecelerate))
    }
    val density = LocalDensity.current
    val bodyLayer: Modifier = Modifier.graphicsLayer {
        val v = listAnim.value
        if (leaving) { alpha = (1f - v * 1.6f).coerceAtLeast(0f); translationX = -dir * 40.dp.toPx() * v }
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
        playlistList,
        onMove = { from, to ->
            val ids = (dragOrder ?: playlists.map { it.id }).toMutableList()
            val a = ids.indexOf(from); val b = ids.indexOf(to)
            if (a >= 0 && b >= 0) { ids.add(b, ids.removeAt(a)); dragOrder = ids }
        },
        onEnd = { dragOrder?.let { container.playlistOrder.setCustom(it) } },
        canMoveOver = { k -> k != FAVORITES_ID },
    )
    // «Descargadas», from the touch on it (before its list is on screen).
    val needDown = down || onlyDown
    val hearts by container.favorites.overrides.collectAsStateWithLifecycle()
    val songsOnPhone = remember(downloadedIds, needDown, favorites, favoriteSongs, hearts) {
        if (!needDown) emptyList() else container.offline.completedSongs().let { l -> if (favorites) l.filter { hearts[it.id] ?: favoriteSongs?.contains(it.id) ?: it.isFavorite } else l }
    }
    val downSongs = remember(songsOnPhone, state.songSort, query) { downloadedInOrder(songsOnPhone.filter { it.matches(query) }, state.songSort) }
    val downloadedArtists = remember(songsOnPhone) {
        songsOnPhone.flatMap { it.artists }.filter { it.id != null }.distinctBy { it.id }
            .sortedBy { it.name.lowercase() }
            .map { com.rubengb.kalena.domain.model.Artist(it.id!!, it.name, com.rubengb.kalena.domain.model.ArtworkRef(it.id, null), null, null, false) }
    }
    val side = if (tablet) 24.dp else 16.dp
    // What was opened beside the list (tablet), the last on top; and how much of it is there (0 none, 1 all).
    var paneStack by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(emptyList<String>()) }
    val playing by container.player.state.collectAsStateWithLifecycle()
    val playingId = playing.currentContext?.takeUnless { it.isAutoplay }?.id
        ?: if (playing.currentContext?.type == ContextType.FAVORITES) FAVORITES_ID else null

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
    val total = maxWidth
    // Laid out at once for the width it will end with (the player's panel may be opening or closing).
    // (Material's tablet: the player on the side takes 432 of it as it comes; counted at once, both ways.)
    val playerIn = LocalPlayerBeside.current
    val opening = com.rubengb.kalena.ui.player.LocalPlayerMorph.current.progress
    val toCome = if (!tablet || !opening.isRunning || opening.value <= 0f) 0.dp
        else (com.rubengb.kalena.ui.navigation.MATERIAL_SIDE_WIDTH + com.rubengb.kalena.ui.navigation.MATERIAL_SIDE_GAP * 2) * (playerIn() * (1f - opening.targetValue.coerceIn(0f, 1f) / opening.value.coerceIn(0.01f, 1f)))
    val settled = total + com.rubengb.kalena.ui.home.LocalWidthToCome.current + toCome
    // Two panes when there is room for both: held sideways, the player not open beside (then the list alone).
    val canPane = hasAll && tablet && settled >= PANE_FROM
    val paneK by androidx.compose.animation.core.animateFloatAsState(if (canPane) 1f else 0f, if (reduceMotion) androidx.compose.animation.core.snap() else tween(if (canPane) 360 else 220), label = "libraryPaneK")
    // The list's own share (it was 420 on every tablet; Rubén, 27-dic: «la biblioteca un poco más ancha
    // en la tablet, se ve muy estrecha»). Both kept as they are while the pane goes.
    var paneList by remember { mutableStateOf(paneListWidth(PANE_FROM)) }
    var paneW by remember { mutableStateOf(PANE_FROM - paneList) }
    // While the player comes in beside, never narrower: the album jumped to the left and its title broke
    // in two for the moment before it went.
    if (canPane && paneList + paneW != settled && (settled > paneList + paneW || playerIn().let { it <= 0f || it >= 1f })) { paneList = paneListWidth(settled); paneW = settled - paneList }
    val listW = if (canPane) paneList else settled
    val panePlaces = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    // The first of the list opens by itself, so the right side is never empty.
    val nav: com.rubengb.kalena.ui.navigation.Navigator = remember(canPane, navigator) {
        if (!canPane) navigator else object : com.rubengb.kalena.ui.navigation.Navigator by navigator {
            override fun openAlbum(id: String) { paneStack = listOf("album:$id") }
            override fun openArtist(id: String) { paneStack = listOf("artist:$id") }
            override fun openPlaylist(id: String) { paneStack = listOf("playlist:$id") }
        }
    }
    val openFavorites: () -> Unit = { if (canPane) paneStack = listOf("playlist:$FAVORITES_ID") else navigator.openFavoriteSongs() }
    val openKey = if (canPane) paneStack.firstOrNull() else null
    // The tab's chosen view; until one is chosen, or with «Lista», Biblioteca's own rows.
    val chosen = settings.viewConfigs[shownTab.viewSection]?.let(shownTab.viewSection::sanitize)
    val asRows = chosen == null || chosen.mode == com.rubengb.kalena.data.settings.ViewMode.LIST
    val native = asRows || chosen!!.mode == coverConfig(shownTab.viewSection).mode
    fun colsOf(c: com.rubengb.kalena.data.settings.ViewConfig): Int = when {
        !c.mode.isGrid -> 1
        c.columns > 0 -> if (canPane) c.columns.coerceAtMost(3) else c.columns
        else -> ((listW - side * 2 + 12.dp) / (com.rubengb.kalena.ui.library.gridMinWidth(c.mode) + 12.dp)).toInt().coerceAtLeast(1)
    }
    // Rows: two side by side where one would leave half the screen empty (tablet with the list alone).
    val rowCols = if (canPane || listW < 680.dp) 1 else 2
    fun colsIn(c: com.rubengb.kalena.data.settings.ViewConfig?, default: Int, most: Int) = c?.columns?.takeIf { it > 0 }?.let { if (canPane) it.coerceAtMost(most) else it } ?: default
    val cardCols = if (canPane || !tablet) 2 else 5
    val cols = colsIn(chosen?.takeIf { native }, cardCols, 3)
    val faceCols = colsIn(chosen?.takeIf { native }, if (canPane || !tablet) 3 else 7, 4)
    // From one across to two (or back; also when the tablet is turned), what was at the top stays there.
    fun acrossIn(t: LibraryTab): Int {
        val c = settings.viewConfigs[t.viewSection]?.let(t.viewSection::sanitize)
        return when {
            c == null || c.mode == com.rubengb.kalena.data.settings.ViewMode.LIST -> rowCols
            c.mode != coverConfig(t.viewSection).mode -> colsOf(c)
            t == LibraryTab.ARTISTS -> colsIn(c, if (canPane || !tablet) 3 else 7, 4)
            else -> colsIn(c, cardCols, 3)
        }
    }
    val across = intArrayOf(if (allGrid) cardCols else rowCols, acrossIn(LibraryTab.PLAYLISTS), acrossIn(LibraryTab.ARTISTS), acrossIn(LibraryTab.ALBUMS))
    val acrossBefore = androidx.compose.runtime.saveable.rememberSaveable { across.copyOf() }
    listOf(allList, playlistList, artistList, albumList).forEachIndexed { k, l ->
        if (acrossBefore[k] != across[k]) {
            val first = l.firstVisibleItemIndex
            if (first > 1) l.requestScrollToItem(1 + (first - 1) * acrossBefore[k] / across[k])
            acrossBefore[k] = across[k]
        }
    }
    // The same for «Descargadas», while it goes on showing the same kind.
    val downNow = intArrayOf(if (!onlyDown) -2 else if (shownAll) -1 else shownTab.ordinal, if (shownAll) across[0] else if (shownTab == LibraryTab.SONGS) 1 else acrossIn(shownTab))
    val downBefore = androidx.compose.runtime.saveable.rememberSaveable { downNow.copyOf() }
    if (downBefore[0] == downNow[0] && downBefore[1] != downNow[1]) {
        val first = downList.firstVisibleItemIndex
        if (first > 1) downList.requestScrollToItem(1 + (first - 1) * downBefore[1] / downNow[1])
    }
    downNow.copyInto(downBefore)
    val otherCols = if (chosen != null && !native) colsOf(chosen) else 1

    // One thing of the library, the same everywhere: a row, or a card in «Todo» seen as a grid.
    val openEntry: (com.rubengb.kalena.data.repository.LibraryEntry) -> Unit = { e ->
        when (e.kind) { "album" -> nav.openAlbum(e.id); "artist" -> nav.openArtist(e.id); else -> if (e.id == FAVORITES_ID) openFavorites() else nav.openPlaylist(e.id) }
    }
    val playArtist: (String, String) -> Unit = { id, name ->
        scope.launch {
            when (val r = outcome { container.library.artistSongs(id, false) }) {
                is Outcome.Success -> if (r.value.isNotEmpty()) container.player.play(r.value, 0, PlaybackContext(ContextType.ARTIST, id, name))
                is Outcome.Failure -> messenger.show(r.error.message)
            }
        }
    }
    val entryMenu: (com.rubengb.kalena.data.repository.LibraryEntry) -> List<MenuEntry> = { e ->
        val pin = pinOf(e.kind, e.id, e.title, e.artwork, e.localCover)
        listOfNotNull(
            MenuEntry(if (isPinned(e.kind, e.id)) "keep_off" else "push_pin", if (isPinned(e.kind, e.id)) "Desfijar" else "Fijar arriba") { togglePin(pin) },
            MenuEntry("play_arrow", "Reproducir") { when (e.kind) { "album" -> playAlbum(e.id, e.title); "artist" -> playArtist(e.id, e.title); else -> playPlaylist(e.id, e.title) } },
            if (e.kind == "artist" || e.id == FAVORITES_ID) null else MenuEntry(if (e.id in downloadedCollections) "delete" else "download", if (e.id in downloadedCollections) "Quitar descarga" else "Descargar") {
                toggleDownload(if (e.kind == "album") OfflineCollection.Type.ALBUM else OfflineCollection.Type.PLAYLIST, e.id, e.title, if (e.kind == "album") e.by else null, e.artwork)
            },
        )
    }
    // [mixed]: among others («Todo»), it says what it is.
    fun said(e: com.rubengb.kalena.data.repository.LibraryEntry, mixed: Boolean): String {
        val what = when (e.kind) { "album" -> "Álbum"; "artist" -> "Artista"; else -> "Playlist" }
        return if (!mixed) e.by.ifBlank { what } else if (e.kind == "artist" || e.by.isBlank()) what else "$what · ${e.by}"
    }
    val entryCover: @Composable (com.rubengb.kalena.data.repository.LibraryEntry, Modifier, Dp) -> Unit = { e, m, corner ->
        if (e.id == FAVORITES_ID) FavoritesCover(m, RoundedCornerShape(corner))
        else Artwork(
            e.artwork, contentDescription = null, modifier = m, size = ArtSize.MEDIUM, shape = if (e.kind == "artist") CircleShape else RoundedCornerShape(corner), localPath = e.localCover,
            placeholderIcon = if (e.kind == "album") androidx.compose.material.icons.Icons.Rounded.Album else androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic, monogram = if (e.kind == "artist") e.title else null,
        )
    }
    val entryRow: @Composable (com.rubengb.kalena.data.repository.LibraryEntry, Boolean, Modifier) -> Unit = { e, mixed, m ->
        val pinned = isPinned(e.kind, e.id)
        val hand = shownTab == LibraryTab.PLAYLISTS && !shownAll && !onlyDown && query.isEmpty() && playlistOrder.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM
        LibraryRow(
            e.title, said(e, mixed), { cm -> entryCover(e, cm, 10.dp) }, pinned = pinned, downloaded = e.id in downloadedCollections,
            chosen = openKey != null && openKey == e.kind + ":" + e.id, playing = playingId == e.id,
            onOpen = { openEntry(e) },
            // By hand, the long press moves it instead.
            onLong = if (hand) null else ({ longPin(pinOf(e.kind, e.id, e.title, e.artwork, e.localCover)) }), longLabel = if (pinned) "Desfijar" else "Fijar arriba",
            entries = entryMenu(e), modifier = m, raised = playlistDrag.dragging == e.id && !shownAll,
        )
    }
    val entryCard: @Composable (com.rubengb.kalena.data.repository.LibraryEntry) -> Unit = { e ->
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .combinedClickable(role = Role.Button, onClick = { openEntry(e) }, onLongClick = { longPin(pinOf(e.kind, e.id, e.title, e.artwork, e.localCover)) }, onLongClickLabel = if (isPinned(e.kind, e.id)) "Desfijar" else "Fijar arriba"),
        ) {
            entryCover(e, Modifier.fillMaxWidth().aspectRatio(1f), 14.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(start = 4.dp, top = 8.dp, bottom = 6.dp)) {
                    Text(e.title, style = MaterialTheme.typography.titleSmall, color = if (playingId == e.id) scheme.primary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isPinned(e.kind, e.id)) MSym("push_pin", size = 14.dp, fill = true, tint = scheme.primary)
                        if (e.id in downloadedCollections) MSym("download_done", size = 14.dp, tint = scheme.primary)
                        Text(said(e, true), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton48("more_vert", "Opciones de ${e.title}") { menu = true }
                    MaterialMenu(menu, { menu = false }, look = MenuLook.GROUPED, entries = entryMenu(e))
                }
            }
        }
    }
    // How many albums each artist has (their own list does not say it).
    val albumsOf = remember(allVm?.entries) { allVm?.entries.orEmpty().filter { it.kind == "artist" && it.by.isNotBlank() }.associate { it.id to it.by } }

    // Swipe sideways on the list: the next or previous tab (prototype: > 60, 1.5 × more than down, < 600 ms).
    val swipe = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val touch = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val t0 = touch.uptimeMillis
            var last = touch.position
            var upTime = t0
            // A song's own swipe (its options, 3.2.5) takes the gesture: then no tab change too
            // (the independent review: a swipe on a song also moved to the next tab).
            var taken = false
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Final)
                val c = e.changes.firstOrNull { it.id == touch.id } ?: break
                if (c.isConsumed && c.pressed && abs(c.position.x - touch.position.x) > abs(c.position.y - touch.position.y)) taken = true
                last = c.position
                upTime = c.uptimeMillis
                if (!c.pressed) break
            }
            val dx = (last.x - touch.position.x) / density.density
            val dy = (last.y - touch.position.y) / density.density
            // (Nor while songs are being chosen: a careless move lost them all.)
            if (!taken && picks?.picking != true && abs(dx) > 60f && abs(dx) > abs(dy) * 1.5f && upTime - t0 < 600) {
                val i = (if (down) tabsShown.size else if (all) -1 else tabsShown.indexOfFirst { it.first == tab }) + if (dx < 0) 1 else -1
                if (i == -1 && hasAll) go(true, tab) else if (i == tabsShown.size && only == null) goDown() else tabsShown.getOrNull(i)?.let { selectTab(it.first) }
            }
        }
    }

    // Animated covers stand still here (their «Miniatura»): they move only in the album's page
    // (Rubén, 12-nov, 14:47: «quiero que se mueva solo al entrar en el álbum»; from 4-nov to then
    // they moved in this grid too). So the cover that flies to the page is the still one, and the
    // page's starts moving from its first frame, with no jump.
    // «Todo»: what is pinned first (in its own order), then «Favoritas», then the rest in the order chosen.
    val kindsShown = remember(tabsShown) { tabsShown.map { when (it.first) { LibraryTab.PLAYLISTS -> "playlist"; LibraryTab.ARTISTS -> "artist"; LibraryTab.ALBUMS -> "album"; LibraryTab.SONGS -> "song" } }.toSet() }
    val shownPins = if (!pinsOn) emptyList() else if (favoritesShown) pins else pins.filter { it.id != FAVORITES_ID }
    val heardHere by com.rubengb.kalena.ui.library.LibraryOrderStore.heardFlow.collectAsStateWithLifecycle()
    // What is on the phone, from its own list: it is there without Jellyfin too.
    val onPhone = remember(offlineCollections, downloadedArtists, needDown) {
        if (!needDown) null else offlineCollections.map { com.rubengb.kalena.data.repository.LibraryEntry(if (it.type == OfflineCollection.Type.ALBUM) "album" else "playlist", it.id, it.title, it.subtitle.orEmpty(), it.artwork, it.localCover) } +
            downloadedArtists.map { com.rubengb.kalena.data.repository.LibraryEntry("artist", it.id, it.name, "", it.artwork) }
    }
    // Worked out away from the screen's own thread (thousands of albums to order), only while «Todo» needs it.
    val needAll = hasAll && (all || shownAll || (canPane && paneStack.isEmpty()))
    val gone by container.playlists.deleted.collectAsStateWithLifecycle()
    // [phone]: only what is there («Descargadas»), or null for the whole library.
    suspend fun workOut(phone: List<com.rubengb.kalena.data.repository.LibraryEntry>?): Pair<AllSort, List<com.rubengb.kalena.data.repository.LibraryEntry>?> {
        val read = allVm?.entries
        val heardAt = com.rubengb.kalena.ui.library.LibraryOrderStore.heard + playlistOrder.lastPlayed
        return allSort to kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val known = if (phone == null) emptyMap() else read.orEmpty().associateBy { it.kind + it.id }
            val source = (phone?.map { e -> known[e.kind + e.id]?.let { e.copy(added = it.added, heard = it.heard, by = e.by.ifBlank { it.by }) } ?: e } ?: read)?.filter { it.id !in gone }
            libraryEverything(
                source, kindsShown, shownPins.filter { it.id !in gone }, allSort, query, phone?.mapTo(HashSet()) { it.id }, heardAt,
                hidden = { id -> query.isEmpty() && here(listOf(Playlist(id, "", null, null, null))).isEmpty() },
                favorites = if (favoritesShown) com.rubengb.kalena.data.repository.LibraryEntry("playlist", FAVORITES_ID, "Favoritas", favoritesCount?.let { if (it == 1) "1 canción" else "$it canciones" }.orEmpty(), null) else null,
            )
        }
    }
    val workedAll by androidx.compose.runtime.produceState(allVm?.shown, needAll, gone, allVm?.entries, kindsShown, shownPins, allSort, query, playlistOrder.lastPlayed, heardHere, here, favoritesShown, favoritesCount) {
        if (!needAll) return@produceState
        value = workOut(null)
        allVm?.shown = value
    }
    // Its own, so going in and out of «Descargadas» never shows the other's list for a moment.
    val workedDown by androidx.compose.runtime.produceState<Pair<AllSort, List<com.rubengb.kalena.data.repository.LibraryEntry>?>?>(allVm?.shownDown, hasAll, gone, allVm?.entries, onPhone, kindsShown, shownPins, allSort, query, playlistOrder.lastPlayed, heardHere, here, favoritesShown, favoritesCount) {
        val phone = onPhone
        if (phone == null || !hasAll) { downReady = false; return@produceState }
        value = workOut(phone); downReady = true
        allVm?.shownDown = value // Back from an album, it is there at once and in its place.
    }
    val worked = if (onlyDown) workedDown else workedAll
    // Jellyfin is back: what could not be read is read by itself, as the other lists.
    if (allVm != null) {
        val connection by container.endpoints.state.collectAsStateWithLifecycle()
        val generation = (connection as? com.rubengb.kalena.data.network.ConnectionState.Connected)?.generation
        LaunchedEffect(generation) { if (generation != null && (allVm.error != null || allVm.stale)) allVm.load() }
    }
    val everything = worked?.second?.let { l -> if (gone.isEmpty()) l else l.filter { it.id !in gone } }
    LaunchedEffect(canPane, paneStack.isEmpty(), everything?.firstOrNull()?.id) { if (canPane && paneStack.isEmpty()) everything?.firstOrNull()?.let { paneStack = listOf("${it.kind}:${it.id}") } }

    Box(Modifier.fillMaxSize()) {
    // The list starts below the status bar (Rubén's video of 12-nov, 13:00). The title and the
    // sections stay (3.13.0): the list goes under them, fading out as it goes up (Jorge's
    // «degradado» of 18-nov), so changing section never moves anything but the list.
    androidx.compose.runtime.CompositionLocalProvider(LocalPaneOver provides remember { PaneOver({ paneList }, { paneK }) }, LocalPickScope provides picks) {
    Column(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(listW).fillMaxHeight().statusBarsPadding()) {
        run {
            // The title ⇄ the search bar with «Blur Focus» (without the blur in Material), as in
            // Buscar (Jorge, 10-dic).
            com.rubengb.kalena.ui.components.FocusSwap(searching) { searchingNow ->
            Row(
                Modifier.fillMaxWidth().padding(start = side, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (searchingNow) {
                    LibrarySearchField(
                        query = state.filter.search,
                        onQuery = vm::setSearch,
                        placeholder = if (all) "Buscar en tu biblioteca" else "Buscar en ${(ALL_TABS.firstOrNull { it.first == tab } ?: ALL_TABS.first()).second.lowercase()}",
                        onClose = { searching = false; vm.setSearch("") },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Text(if (favorites) "Favoritos" else tabsShown.singleOrNull()?.takeIf { only != null }?.second ?: "Biblioteca", style = MaterialTitles.screen(tablet), color = scheme.onSurface, maxLines = 1, softWrap = false,
                        // With four buttons on a narrow phone (or large text) the title shrinks, never breaks.
                        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTitles.screen(tablet).fontSize),
                        modifier = Modifier.weight(1f).semantics { heading() })
                    IconButton48("search", "Buscar en la biblioteca") { searching = true }
                    // Descargas, as Galaxy's button (3.3.0).
                    if (only == null && !favorites) IconButton48("download", "Descargas") { navigator.openOffline() }
                    if (!favorites && (only == null || only == LibraryTab.PLAYLISTS)) IconButton48("add", "Nueva playlist") { newPlaylist = true }
                }
            }
            }
        }
        if (only == null) SectionChips(
            (if (hasAll) listOf("Todo") else emptyList()) + tabsShown.map { it.second } + "Descargadas",
            (if (down) tabsShown.size else if (all) -1 else tabsShown.indexOfFirst { it.first == tab }) + if (hasAll) 1 else 0,
            onSelect = { n -> val i = if (hasAll) n - 1 else n; if (i == -1) go(true, tab) else if (i == tabsShown.size) goDown() else selectTab(tabsShown[i].first) },
            side = side,
        )
    LazyColumn(
        Modifier.weight(1f).fillMaxWidth().materialDragArea(playlistDrag)
            .graphicsLayer { compositingStrategy = if (listState.canScrollBackward) androidx.compose.ui.graphics.CompositingStrategy.Offscreen else androidx.compose.ui.graphics.CompositingStrategy.Auto }
            .drawWithContent {
                drawContent()
                if (listState.canScrollBackward) {
                    val fade = 28.dp.toPx()
                    val past = if (listState.firstVisibleItemIndex > 0) 1f else (listState.firstVisibleItemScrollOffset / fade).coerceIn(0f, 1f)
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black.copy(alpha = past), 1f to Color.Transparent, startY = 0f, endY = fade),
                        size = Size(size.width, fade), blendMode = androidx.compose.ui.graphics.BlendMode.DstOut,
                    )
                }
            }
            .then(swipe),
        state = listState, contentPadding = contentPadding,
    ) {
        item(key = "tools") {
            // The order of the section shown, its own (3.3.0: Galaxy's options, «Recientes» kept),
            // and the filters: Favoritos, Año, Descargadas; they scroll sideways when they do not fit.
            // («Descargadas»: only the orders that can be worked out on the phone, and the one it is in.)
            val sortLabel = if (all) allSort.label else when (tab) {
                LibraryTab.SONGS -> (if (down) downloadedOrder(state.songSort) else state.songSort).label
                LibraryTab.ALBUMS -> (if (down) downloadedOrder(state.albumSort) else state.albumSort).label
                LibraryTab.ARTISTS -> state.artistSort.label
                else -> playlistOrder.sort.label
            }
            val sortEntries: List<MenuEntry> = if (all) AllSort.entries.map { o ->
                MenuEntry(o.icon, o.label, checked = o == allSort) { allSort = o; com.rubengb.kalena.ui.library.LibraryOrderStore.put("all", o.name) }
            } else when (tab) {
                LibraryTab.SONGS -> SongSort.entries.filter { !down || downloadedOrder(it) == it }.map { o -> MenuEntry(sortIcon(o.name), o.label, checked = o.label == sortLabel) { vm.setSongSort(o) } }
                LibraryTab.ALBUMS -> AlbumSort.entries.filter { !down || downloadedOrder(it) == it }.map { o -> MenuEntry(sortIcon(o.name), o.label, checked = o.label == sortLabel) { vm.setAlbumSort(o) } }
                LibraryTab.ARTISTS -> ArtistSort.entries.map { o -> MenuEntry(sortIcon(o.name), o.label, checked = o == state.artistSort) { vm.setArtistSort(o) } }
                // «Personalizado» opens the list to place them by hand (Galaxy drags in its grid; here a
                // long press is the playlist's menu, so the list in a sheet).
                else -> com.rubengb.kalena.data.repository.PlaylistSort.entries.map { o ->
                    MenuEntry(sortIcon(o.name), o.label, checked = o == playlistOrder.sort) {
                        if (o == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM) arranging = true else container.playlistOrder.setSort(o)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = side - 8.dp, end = 4.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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
                    // (The artists of what is downloaded, always by name: nothing to choose.)
                    if (!down || all || tab != LibraryTab.ARTISTS) Box {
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
                    // In «Descargadas»: all of it, or one kind.
                    if (down && !favorites && (tabsShown.size > 1 || hasAll)) {
                        var kindOpen by remember { mutableStateOf(false) }
                        val kinds = (if (hasAll) listOf(null to "Todo") else emptyList()) + tabsShown
                        val name = if (all) "Todo" else tabsShown.firstOrNull { it.first == tab }?.second ?: "Todo"
                        Box {
                            Row(
                                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { kindOpen = true }.padding(start = 8.dp, end = 12.dp)
                                    .semantics { contentDescription = "Mostrar: $name" },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                MSym("filter_list", size = 20.dp, tint = scheme.primary)
                                Text(name, style = MaterialTheme.typography.labelLarge, color = scheme.onSurface, maxLines = 1)
                            }
                            MaterialMenu(kindOpen, { kindOpen = false }, kinds.map { (k, label) ->
                                MenuEntry(when (k) { LibraryTab.PLAYLISTS -> "queue_music"; LibraryTab.ARTISTS -> "person"; LibraryTab.ALBUMS -> "album"; LibraryTab.SONGS -> "music_note"; null -> "library_music" }, label, checked = label == name) { if (label != name) move(k == null, k ?: tab, true) }
                            }, fromRight = false, look = MenuLook.CHOICE)
                        }
                    }
                    // They do not touch what is downloaded (as Galaxy's, hidden then).
                    if (!all && !down && tab != LibraryTab.PLAYLISTS && !state.favoritesLocked && (favoritesShown || state.filter.favoritesOnly)) {
                        FilterChip("Favoritos", state.filter.favoritesOnly) { vm.toggleFavoritesOnly() }
                    }
                    if (!all && !down && (tab == LibraryTab.SONGS || tab == LibraryTab.ALBUMS)) {
                        val y = state.filter.year
                        FilterChip(y?.toString() ?: "Año", y != null) { if (y != null) vm.setYear(null) else yearDialog = true }
                    }
                }
                if (all) IconButton48(if (allGrid) "view_list" else "grid_view", if (allGrid) "Ver en lista" else "Ver en cuadrícula") {
                    allGrid = !allGrid
                    com.rubengb.kalena.ui.library.LibraryOrderStore.put("all_view", if (allGrid) "grid" else "list")
                } else IconButton48("tune", "Visualización") { viewSheet = true }
            }
        }
        // The list of the tab shown.
        if (shownAll) {
            val list = everything
            // The songs on the phone, also those of no album nor playlist: one touch away.
            val loose = onlyDown && query.isEmpty() && downSongs.isNotEmpty() && tabsShown.any { it.first == LibraryTab.SONGS }
            if (loose && list != null) item(key = "downSongs") {
                DownloadedSongsRow(downSongs.size, Modifier.fillMaxWidth().then(bodyLayer).padding(horizontal = side - 8.dp)) { move(false, LibraryTab.SONGS, true) }
            }
            when {
                list == null -> item(key = "allState") {
                    val err = allVm?.error
                    if (err != null) com.rubengb.kalena.ui.components.ErrorState(err, onRetry = { allVm.load() }, modifier = Modifier.then(bodyLayer))
                    else com.rubengb.kalena.ui.components.ListSkeleton(Modifier.then(bodyLayer), rows = 8)
                }
                list.isEmpty() && onlyDown && query.isEmpty() -> if (!loose) nothingDownloaded(bodyLayer)
                list.isEmpty() -> item(key = "allNone") {
                    if (query.isNotEmpty()) com.rubengb.kalena.ui.components.EmptyState("Sin resultados", "Ninguna playlist, artista o álbum coincide con «$query».", Modifier.then(bodyLayer))
                    else com.rubengb.kalena.ui.components.EmptyState("Tu biblioteca está vacía", "Aquí aparecerá tu música.", Modifier.then(bodyLayer))
                }
                allGrid -> gridRows("allg", list, cardCols, side, bodyLayer, rowGap = 16.dp) { e -> entryCard(e) }
                else -> entryRows("all", list, rowCols, side, bodyLayer, letters = worked?.first == AllSort.NAME, byId = true, skip = { e -> shownPins.any { it.id == e.id } || e.id == FAVORITES_ID }) { e -> entryRow(e, true, Modifier) }
            }
            // Songs are not in «Todo»: the same search there, one touch away.
            if (query.isNotEmpty() && tabsShown.any { it.first == LibraryTab.SONGS }) item(key = "allSongs") {
                Row(
                    Modifier.fillMaxWidth().then(bodyLayer).padding(horizontal = side - 8.dp, vertical = 8.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { move(false, LibraryTab.SONGS, down) }.padding(horizontal = 8.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MSym("music_note", tint = scheme.primary)
                    Text("Buscar «$query» en Canciones", style = MaterialTheme.typography.bodyLarge, color = scheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else when (shownTab) {
            LibraryTab.PLAYLISTS -> if (state.playlists == null && !onlyDown) {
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
                // (Without Jellyfin their list is not read: then, as they were downloaded.)
                val shown = if (!onlyDown) all else if (state.playlists != null) all.filter { it.id in downloadedCollections } else offlineCollections
                    .filter { it.type == OfflineCollection.Type.PLAYLIST && it.title.contains(query, ignoreCase = true) }
                    .map { PlaylistRow(it.id, it.title, it.songIds.size, Playlist(it.id, it.title, it.songIds.size, null, it.artwork, it.localCover)) }
                val canDrag = playlistOrder.sort == com.rubengb.kalena.data.repository.PlaylistSort.CUSTOM && !onlyDown && query.isEmpty()
                val raised: (Any) -> Boolean = { c -> (c as? PlaylistRow)?.id == playlistDrag.dragging }
                // No «Nueva playlist» square (Jorge, 11-nov, on a tablet; Rubén, 19-nov, also on the
                // phone: «ya está también arriba a la derecha»): the + at the top does it.
                val cells: List<Any> = shown
                if (onlyDown && shown.isEmpty()) nothingDownloaded(bodyLayer, query)
                else if (asRows) entryRows("plr", shown.map { it.entry() }, rowCols, side, bodyLayer, raised = { it.id == playlistDrag.dragging }) { e ->
                    val draggable = canDrag && e.id != FAVORITES_ID
                    entryRow(e, false, Modifier.materialDraggable(playlistDrag, e.id, draggable))
                }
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
                            onClick = { if (p.id == FAVORITES_ID) openFavorites() else nav.openPlaylist(p.id) },
                            onLongClick = if (canDrag) null else ({ longPin(pinOf("playlist", p.id, p.name, p.playlist?.artwork, p.playlist?.localCoverPath)) }),
                            offline = p.id in downloadedCollections,
                            // A playlist (not Favoritas): Kalena's frame and K, and its name where
                            // «Nombre de las playlists» says (Jorge, 10-nov), as in Galaxy.
                            art = if (p.playlist == null) { m, shape -> FavoritesCover(m, shape) } else null,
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
                            cover = { m -> if (p.playlist == null) FavoritesCover(m, RoundedCornerShape(20.dp)) else Artwork(p.playlist.artwork, contentDescription = null, modifier = m, size = ArtSize.MEDIUM, shape = RoundedCornerShape(20.dp), localPath = p.playlist.localCoverPath, placeholderIcon = androidx.compose.material.icons.Icons.AutoMirrored.Rounded.QueueMusic, mark = com.rubengb.kalena.ui.components.CoverMark(p.name)) },
                            onOpen = { if (p.id == FAVORITES_ID) openFavorites() else nav.openPlaylist(p.id) },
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
                    val list = offlineCollections.found(OfflineCollection.Type.ALBUM, query, state.albumSort)
                    if (list.isEmpty()) nothingDownloaded(bodyLayer, query)
                    else if (asRows) entryRows("aldr", list.map { com.rubengb.kalena.data.repository.LibraryEntry("album", it.id, it.title, it.subtitle.orEmpty(), it.artwork, it.localCover) }, rowCols, side, bodyLayer) { e -> entryRow(e, false, Modifier) }
                    else if (!native) gridRows("aldv", list, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { c ->
                        LibItemView(albumItem(c.id, c.title, c.subtitle, c.artwork, c.localCover, true, nav, longPin), chosen!!.mode)
                    } else gridRows("ald", list, cols, side, bodyLayer, rowGap = 16.dp) { c ->
                        AlbumCell(c.id, c.title, c.subtitle, c.artwork, c.localCover, isPinned("album", c.id), true, nav, longPin, togglePin, playAlbum, toggleDownload)
                    }
                } else if (pagedState("al", albums, bodyLayer, "No hay álbumes")) Unit
                else if (asRows) pagedRows("alr", albums, rowCols, side, bodyLayer, nameOf = { a: Album -> a.title }.takeIf { state.albumSort == AlbumSort.TITLE }) { a ->
                    entryRow(com.rubengb.kalena.data.repository.LibraryEntry("album", a.id, a.title, a.artistLine, a.artwork), false, Modifier)
                }
                else if (!native) pagedGridRows("alv", albums, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { a ->
                    LibItemView(albumItem(a.id, a.title, a.artistLine, a.artwork, null, a.id in downloadedCollections, nav, longPin), chosen!!.mode)
                } else pagedGridRows("al", albums, cols, side, bodyLayer, rowGap = 16.dp) { a ->
                    AlbumCell(a.id, a.title, a.artistLine, a.artwork, null, isPinned("album", a.id), a.id in downloadedCollections, nav, longPin, togglePin, playAlbum, toggleDownload)
                }
            }
            LibraryTab.ARTISTS -> {
                if (onlyDown) {
                    // From the downloaded songs themselves (review of 15-nov: the filter looked only at
                    // the artists already loaded, so one far down the alphabet never showed).
                    val down = downloadedArtists.filter { it.name.contains(query, ignoreCase = true) }
                    if (down.isEmpty() && query.isNotEmpty()) nothingDownloaded(bodyLayer, query)
                    else if (down.isEmpty()) item(key = "ardEmpty") { com.rubengb.kalena.ui.components.EmptyState("Sin artistas descargados", "Descarga canciones para escucharlas sin conexión.", Modifier.then(bodyLayer)) }
                    else if (asRows) entryRows("ardr", down.map { com.rubengb.kalena.data.repository.LibraryEntry("artist", it.id, it.name, "Artista", it.artwork) }, rowCols, side, bodyLayer, letters = true) { e -> entryRow(e, false, Modifier) }
                    else if (!native) gridRows("ardv", down, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { a ->
                        LibItemView(LibItem(title = a.name, subtitle = if (chosen!!.mode.isGrid) null else "Artista", artwork = a.artwork, placeholder = androidx.compose.material.icons.Icons.Rounded.Person, monogram = a.name, round = true, onClick = { nav.openArtist(a.id) }, onLongClick = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) }), chosen!!.mode)
                    } else gridRows("ard", down, faceCols, side, bodyLayer, rowGap = 20.dp) { a ->
                        FaceCard(a, onOpen = { nav.openArtist(a.id) }, onLong = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) })
                    }
                } else if (pagedState("ar", artists, bodyLayer, "No hay artistas", circular = true)) Unit
                else if (asRows) pagedRows("arr", artists, rowCols, side, bodyLayer, nameOf = { a: Artist -> a.name }.takeIf { state.artistSort == ArtistSort.NAME }) { a ->
                    entryRow(com.rubengb.kalena.data.repository.LibraryEntry("artist", a.id, a.name, a.albumCount?.let { n -> if (n == 1) "1 álbum" else "$n álbumes" } ?: albumsOf[a.id] ?: "Artista", a.artwork), false, Modifier)
                }
                else if (!native) pagedGridRows("arv", artists, otherCols, side, bodyLayer, rowGap = rowGapOf(chosen)) { a ->
                    LibItemView(
                        LibItem(
                            title = a.name,
                            subtitle = if (chosen!!.mode.isGrid) null else "Artista",
                            artwork = a.artwork,
                            placeholder = androidx.compose.material.icons.Icons.Rounded.Person,
                            monogram = a.name,
                            round = true,
                            onClick = { nav.openArtist(a.id) },
                            onLongClick = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) },
                        ),
                        chosen!!.mode,
                    )
                } else pagedGridRows("ar", artists, faceCols, side, bodyLayer, rowGap = 20.dp) { a ->
                    FaceCard(a, onOpen = { nav.openArtist(a.id) }, onLong = { longPin(pinOf("artist", a.id, a.name, a.artwork, null)) })
                }
            }
            LibraryTab.SONGS -> {
                if (!onlyDown || downSongs.isNotEmpty()) item(key = "shuffle") {
                    // «Reproducir» too, as Galaxy (3.3.0): from the first, in the order shown.
                    Row(Modifier.padding(start = side, end = side, top = 8.dp, bottom = 8.dp).then(bodyLayer), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MaterialButton("Reproducir", "play_arrow", filled = true, iconFill = true, onClick = {
                            if (onlyDown) downSongs.takeIf { it.isNotEmpty() }?.let { container.player.play(it, 0, PlaybackContext(ContextType.LIBRARY, title = "Descargadas")) }
                            else vm.playSongsFrom(0, songs.itemSnapshotList) { messenger.show(it) }
                        })
                        MaterialButton("Aleatorio", "shuffle", filled = false, onClick = {
                            // With «Descargadas» on, only those (3.12.5: it mixed the whole library).
                            if (onlyDown) downSongs.takeIf { it.isNotEmpty() }?.let { container.player.play(it, 0, PlaybackContext(ContextType.LIBRARY, title = "Descargadas"), shuffle = true) }
                            else vm.shuffleAll { messenger.show(it) }
                        })
                    }
                }
                if (onlyDown) {
                    val list = downSongs
                    if (list.isEmpty()) nothingDownloaded(bodyLayer, query)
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
    }
    }
    if (picks != null) {
        LaunchedEffect(tab, all, onlyDown) { picks.end() }
        PickOverlay(picks, Modifier.wrapContentWidth(Alignment.Start, unbounded = true).width(listW).fillMaxHeight())
    }
    // It comes in and goes out over the list, which is already in its place.
    if (paneK > 0.001f) LibraryPane(
        paneStack, { change -> paneStack = change(paneStack) }, navigator, contentPadding, panePlaces, backOn = canPane && !searching && picks?.picking != true, inside = { (paneK * 2f - 1f).coerceIn(0f, 1f) },
        Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset(x = paneList).width(paneW).fillMaxHeight()
            .graphicsLayer { alpha = (paneK * 2f).coerceIn(0f, 1f) },
    )
    }
    }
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

private data class PlaylistRow(val id: String, val name: String, val count: Int?, val playlist: Playlist?) {
    fun entry() = com.rubengb.kalena.data.repository.LibraryEntry("playlist", id, name, count?.let { if (it == 1) "1 canción" else "$it canciones" } ?: "Playlist", playlist?.artwork, playlist?.localCoverPath)
}

/** Two panes from this width on; the list's, beside the other. */
internal val PANE_FROM = 1080.dp
internal fun paneListWidth(total: androidx.compose.ui.unit.Dp) = (total * 0.4f).coerceIn(420.dp, 600.dp)

/**
 * «Todo» (3.13.0): the pinned first, in their order and even if [all] does not have them yet; then
 * «Favoritas»; then the rest by [sort]. «Recientes»: what was heard or came in last, the newest of
 * the two. Null: not read yet. [downloaded]: only those (null: everything).
 */
internal fun libraryEverything(
    all: List<com.rubengb.kalena.data.repository.LibraryEntry>?, kinds: Set<String>, pins: List<LibraryPins.Pin>, sort: AllSort, query: String,
    downloaded: Set<String>?, playlistsHeard: Map<String, Long>, hidden: (String) -> Boolean, favorites: com.rubengb.kalena.data.repository.LibraryEntry?,
): List<com.rubengb.kalena.data.repository.LibraryEntry>? {
    if (all == null) return null
    fun found(e: com.rubengb.kalena.data.repository.LibraryEntry) = (downloaded == null || e.id in downloaded) &&
        (query.isEmpty() || e.title.contains(query, ignoreCase = true) || (e.kind == "album" && e.by.contains(query, ignoreCase = true)))
    val byKey = all.associateBy { it.kind + it.id }
    fun wanted(e: com.rubengb.kalena.data.repository.LibraryEntry) = e.kind in kinds && found(e)
    val fav = favorites?.takeIf(::wanted)
    val top = pins.mapNotNull { p ->
        if (p.id == LIBRARY_FAVORITES) favorites
        else byKey[p.kind + p.id] ?: com.rubengb.kalena.data.repository.LibraryEntry(p.kind, p.id, p.title, "", p.artwork, p.localPath)
    }.filter(::found).distinctBy { it.kind + it.id } // What is pinned shows also with its section off.
    val used = top.mapTo(HashSet()) { it.kind + it.id }
    val rest = all.distinctBy { it.kind + it.id }.filter { wanted(it) && it.kind + it.id !in used && !(it.kind == "playlist" && hidden(it.id)) }
    val names = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("es")).apply { strength = java.text.Collator.PRIMARY }
    val byName = compareBy<Pair<com.rubengb.kalena.data.repository.LibraryEntry, java.text.CollationKey>> { it.second }
    val sorted = rest.map { it to names.getCollationKey(it.title.trim()) }.sortedWith(
        when (sort) {
            // The letters first, as the heading over them («#» last).
            AllSort.NAME -> compareBy<Pair<com.rubengb.kalena.data.repository.LibraryEntry, java.text.CollationKey>> { letterOf(it.first.title) == "#" }.then(byName)
            AllSort.ADDED -> compareByDescending<Pair<com.rubengb.kalena.data.repository.LibraryEntry, java.text.CollationKey>> { it.first.added }.then(byName)
            AllSort.RECENT -> compareByDescending<Pair<com.rubengb.kalena.data.repository.LibraryEntry, java.text.CollationKey>> { maxOf(it.first.heard, it.first.added, playlistsHeard[it.first.id] ?: 0L) }.then(byName)
        },
    ).map { it.first }
    return top + listOfNotNull(fav?.takeIf { it.kind + it.id !in used }) + sorted
}

/** [LibraryRow]s, one or two across; [letters]: the letter over the first of each (one across, by name; not over [skip]). */
private fun LazyListScope.entryRows(
    key: String, list: List<com.rubengb.kalena.data.repository.LibraryEntry>, cols: Int, side: Dp, layer: Modifier, letters: Boolean = false, byId: Boolean = false,
    skip: (com.rubengb.kalena.data.repository.LibraryEntry) -> Boolean = { false }, raised: (com.rubengb.kalena.data.repository.LibraryEntry) -> Boolean = { false },
    row: @Composable (com.rubengb.kalena.data.repository.LibraryEntry) -> Unit,
) {
    if (cols > 1) { gridRows(key, list, cols, side - 8.dp, layer, rowGap = 0.dp, raised = raised, cell = row); return }
    // By place where they can be dragged: keyed by what they are, the list followed the first one.
    items(list.size, key = { if (byId) key + list[it].kind + list[it].id else "$key$it" }) { i ->
        val e = list[i]
        Column(Modifier.zIndex(if (raised(e)) 1f else 0f).then(layer)) {
            if (letters && !skip(e)) {
                val l = letterOf(e.title)
                if (i == 0 || skip(list[i - 1]) || letterOf(list[i - 1].title) != l) LetterHead(l, side)
            }
            Box(Modifier.padding(start = side - 8.dp, end = 4.dp)) { androidx.compose.runtime.key(e.kind + e.id) { row(e) } }
        }
    }
}

/** The same for a paged list. */
private fun <T : Any> LazyListScope.pagedRows(key: String, paged: LazyPagingItems<T>, cols: Int, side: Dp, layer: Modifier, nameOf: ((T) -> String)?, row: @Composable (T) -> Unit) {
    if (cols > 1) { pagedGridRows(key, paged, cols, side - 8.dp, layer, rowGap = 0.dp, cell = row); return }
    items(paged.itemCount, key = { "$key$it" }) { i ->
        val e = paged[i]
        if (e == null) Spacer(Modifier.height(76.dp))
        else Column(Modifier.then(layer)) {
            if (nameOf != null) {
                val l = letterOf(nameOf(e))
                if (i == 0 || paged.peek(i - 1)?.let { letterOf(nameOf(it)) } != l) LetterHead(l, side)
            }
            Box(Modifier.padding(start = side - 8.dp, end = 4.dp)) { androidx.compose.runtime.key(e) { row(e) } }
        }
    }
}

private fun pinOf(kind: String, id: String, title: String, art: ArtworkRef?, local: String?) =
    LibraryPins.Pin(kind, id, title, art?.itemId, art?.tag, art?.type ?: "Primary", local)

/** The pane over the list while it comes or goes: where it starts and how much of it there is. */
private class PaneOver(val from: () -> Dp, val shown: () -> Float)
private val LocalPaneOver = androidx.compose.runtime.staticCompositionLocalOf { PaneOver({ 0.dp }, { 0f }) }

/** Cell [c] of a row, not seen while the pane's edge cuts it (27-dic: a strip of covers showed beside the album as the player opened). */
@Composable
private fun Modifier.besidePane(c: Int, side: Dp): Modifier {
    val pane = LocalPaneOver.current
    return if (c == 0) this else graphicsLayer {
        val k = pane.shown()
        if (k > 0f) {
            val left = side.toPx() + c * (size.width + 12.dp.toPx())
            val edge = pane.from().toPx()
            if (left < edge && left + size.width > edge + 1f) alpha = (1f - k * 2f).coerceIn(0f, 1f)
        }
    }
}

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
                Box(Modifier.weight(1f).besidePane(c, side)) { cells.getOrNull(r * cols + c)?.let { androidx.compose.runtime.key(it) { cell(it) } } }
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
                Box(Modifier.weight(1f).besidePane(c, side)) { if (i < paged.itemCount) paged[i]?.let { androidx.compose.runtime.key(it) { cell(it) } } }
            }
        }
    }
}

@Composable
private fun AlbumCell(
    id: String, title: String, subtitle: String?, art: ArtworkRef?, local: String?, pinned: Boolean, downloaded: Boolean,
    navigator: com.rubengb.kalena.ui.navigation.Navigator,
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
        // A plain button (every row's ⋮) has nothing to fade: a list came in with a fade ready in each (28-dic).
        if (checked == null && !fill) MSym(icon, tint = tint, fill = false)
        else androidx.compose.animation.Crossfade(fill, Modifier.graphicsLayer { scaleX = bump.value; scaleY = bump.value }, animationSpec = if (reduce) androidx.compose.animation.core.snap() else com.rubengb.kalena.ui.theme.Expressive.fastEffects(), label = "fill") { f ->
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

/** Tabs with a line under the chosen one («Sin conexión», 3.1.3). */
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


/** «Favoritas»' cover: its page's picture, still (3.14.5; Rubén, 25-dic: «también se cambia»). */
@Composable
internal fun FavoritesCover(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape) = FavoritesArt(
    // Its page opens out of it, as a playlist's.
    modifier.artSpot(null, null, ArtSize.MEDIUM, shape, spotId = FAVORITES_ID).clip(shape), moving = false,
)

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

/** Biblioteca's own rows, as «Visualización» would call them (shown until you choose). */
private fun rowConfig() = com.rubengb.kalena.data.settings.ViewConfig(com.rubengb.kalena.data.settings.ViewMode.LIST)

/** Each section as covers (the look until 3.13.0), with «Cuadrícula» chosen in «Visualización». */
private fun coverConfig(section: com.rubengb.kalena.data.settings.ViewSection): com.rubengb.kalena.data.settings.ViewConfig =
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
    navigator: com.rubengb.kalena.ui.navigation.Navigator, longPin: (LibraryPins.Pin) -> Unit,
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
private fun androidx.compose.foundation.lazy.LazyListScope.nothingDownloaded(modifier: Modifier, query: String = "") = item(key = "nothingDown") {
    if (query.isNotEmpty()) com.rubengb.kalena.ui.components.EmptyState("Sin resultados", "Nada de lo descargado coincide con «$query».", modifier)
    else com.rubengb.kalena.ui.components.EmptyState("Nada descargado", "Descarga canciones, álbumes o playlists para escucharlos sin conexión.", modifier)
}

/** «Todo» of «Descargadas»: the way to its songs (those of no album nor playlist are only there). */
@Composable
private fun DownloadedSongsRow(count: Int, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) { MSym("music_note", tint = scheme.primary) }
        Column(Modifier.weight(1f)) {
            Text("Canciones", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(600), fontSize = 17.sp), color = scheme.onSurface)
            Text(if (count == 1) "1 en este dispositivo" else "$count en este dispositivo", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        MSym("chevron_right", tint = scheme.onSurfaceVariant)
    }
}
