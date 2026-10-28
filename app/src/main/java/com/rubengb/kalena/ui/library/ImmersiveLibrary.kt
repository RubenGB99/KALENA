package com.rubengb.kalena.ui.library

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.outlined.ArrowCircleDown
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.layout.positionInParent
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.Outcome
import com.rubengb.kalena.data.settings.Pin
import com.rubengb.kalena.domain.model.Album
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.CoverMark
import com.rubengb.kalena.ui.components.CreatePlaylistDialog
import com.rubengb.kalena.ui.components.DropdownMenuItem
import com.rubengb.kalena.ui.components.KalenaMenu
import com.rubengb.kalena.ui.components.SheetHeader
import com.rubengb.kalena.ui.home.HomeSectionTitle
import com.rubengb.kalena.ui.home.TITLE_ABOVE_CAPS
import com.rubengb.kalena.ui.home.TITLE_BELOW_CAPS
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.ScrollToTopOnRequest
import com.rubengb.kalena.ui.theme.ImmersiveHome
import com.rubengb.kalena.ui.theme.ImmersiveLibrary
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The sections Inmersivo's Biblioteca lists, in Apple Music's order (Playlists, Artists, Albums,
 * Songs, Downloaded), plus «Favoritos» when it is on.
 */
enum class LibraryShelf(val label: String) {
    PLAYLISTS("Playlists"),
    ARTISTS("Artistas"),
    ALBUMS("Álbumes"),
    SONGS("Canciones"),
    FAVORITES("Favoritos"),
    DOWNLOADS("Descargadas");

    /** The library tab it opens (none: «Favoritos» opens its own three, «Descargadas» its own page). */
    val tab: LibraryTab?
        get() = when (this) {
            PLAYLISTS -> LibraryTab.PLAYLISTS
            ARTISTS -> LibraryTab.ARTISTS
            ALBUMS -> LibraryTab.ALBUMS
            SONGS -> LibraryTab.SONGS
            FAVORITES, DOWNLOADS -> null
        }

    val icon: ImageVector
        get() = when (this) {
            PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
            ARTISTS -> Icons.Rounded.Mic
            ALBUMS -> Icons.Rounded.Album
            SONGS -> Icons.Rounded.MusicNote
            FAVORITES -> Icons.Outlined.FavoriteBorder
            DOWNLOADS -> Icons.Outlined.ArrowCircleDown
        }

    companion object {
        /** Listed in Biblioteca: «Favoritos» only with favourites on (Ajustes). */
        fun listed(favorites: Boolean): List<LibraryShelf> = entries.filter { favorites || it != FAVORITES }
    }
}

/** The four library tabs in the order of Inmersivo's pills (Apple's list order). */
internal val PILL_ORDER = listOf(LibraryTab.PLAYLISTS, LibraryTab.ARTISTS, LibraryTab.ALBUMS, LibraryTab.SONGS)

/**
 * Inmersivo's Biblioteca (design A, Rubén 27-oct): the large title, the pins, the list of sections
 * and «Añadido recientemente», all measured on Apple Music's (see [ImmersiveLibrary]).
 */
/** What Biblioteca last showed, while the app is open. */
private object LibraryHomeCache {
    @Volatile var pins: List<Pin> = emptyList()
    @Volatile var recent: List<Album>? = null
}

@Composable
fun ImmersiveLibraryHome(
    contentPadding: PaddingValues,
    onShelf: (LibraryShelf) -> Unit,
    onPin: (Pin) -> Unit,
    onAlbum: (String) -> Unit,
) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    // Both shown at once when coming back to Biblioteca (kept in memory): empty for its first frames,
    // a page going back found no card to go into and jumped (Rubén's video of 27-oct).
    val pins by container.pins.pins.collectAsStateWithLifecycle(initialValue = LibraryHomeCache.pins)
    LaunchedEffect(pins) { LibraryHomeCache.pins = pins }
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    // «Añadido recientemente»: Inicio's own list (kept on the phone, so it shows at once).
    val recent by produceState(LibraryHomeCache.recent) {
        container.library.homeFeed().filterIsInstance<Outcome.Success<com.rubengb.kalena.data.repository.HomeFeed>>()
            .map { it.value.recentlyAdded }
            .collect { value = it; LibraryHomeCache.recent = it }
    }
    var creating by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (creating) {
        CreatePlaylistDialog(
            onDismiss = { creating = false },
            onCreate = { name ->
                creating = false
                scope.launch {
                    when (val r = container.playlists.create(name, emptyList())) {
                        is Outcome.Success -> messenger.show("Playlist «$name» creada")
                        is Outcome.Failure -> messenger.show(r.error.message)
                    }
                }
            },
        )
    }
    val state = rememberLazyListState()
    ScrollToTopOnRequest { state.animateScrollToItem(0) }
    LibraryHomeContent(
        contentPadding = contentPadding,
        pins = pins,
        shelves = LibraryShelf.listed(settings.favorites),
        recent = recent.orEmpty(),
        onShelf = onShelf,
        onPin = onPin,
        onAlbum = onAlbum,
        onCreate = { creating = true },
        state = state,
    )
}

/** What [ImmersiveLibraryHome] draws, from its data (also for the render tests). */
@Composable
internal fun LibraryHomeContent(
    contentPadding: PaddingValues,
    pins: List<Pin>,
    shelves: List<LibraryShelf>,
    recent: List<Album>,
    onShelf: (LibraryShelf) -> Unit,
    onPin: (Pin) -> Unit,
    onAlbum: (String) -> Unit,
    onCreate: () -> Unit,
    state: androidx.compose.foundation.lazy.LazyListState = rememberLazyListState(),
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth
        val pinColumns = ImmersiveLibrary.columns(width, ImmersiveLibrary.PIN_MIN, ImmersiveLibrary.PIN_GAP, least = 3)
        val recentColumns = ImmersiveLibrary.columns(width, ImmersiveLibrary.RECENT_MIN, ImmersiveHome.SHELF_GAP, least = 2)
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
        ) {
            item(key = "header") {
                LargeTitleHeader("Biblioteca") {
                    GlassAction(Icons.Rounded.Add, "Nueva playlist", onCreate)
                }
            }
            if (pins.isNotEmpty()) {
                item(key = "pins_top") { Spacer(Modifier.height(ImmersiveLibrary.TITLE_TO_PINS - TITLE_BELOW_CAPS_LARGE)) }
                pins.chunked(pinColumns).forEachIndexed { row, line ->
                    item(key = "pins_$row") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ImmersiveHome.MARGIN)
                                .padding(top = if (row == 0) 0.dp else ImmersiveLibrary.PIN_ROW_GAP - LABEL_BELOW_CAPS)
                                .animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(ImmersiveLibrary.PIN_GAP),
                        ) {
                            line.forEach { pin ->
                                PinTile(
                                    pin = pin,
                                    index = pins.indexOf(pin),
                                    count = pins.size,
                                    onClick = { onPin(pin) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(pinColumns - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            item(key = "list_top") {
                // Pins: from their names' capitals; without them, from the title's.
                Spacer(
                    Modifier.height(
                        if (pins.isEmpty()) ImmersiveLibrary.TITLE_TO_PINS - TITLE_BELOW_CAPS_LARGE - ROW_ABOVE_CAPS
                        else ImmersiveLibrary.PINS_TO_LIST - LABEL_BELOW_CAPS - ROW_ABOVE_CAPS
                    )
                )
            }
            shelves.forEach { shelf ->
                item(key = "shelf_" + shelf.name) { ShelfRow(shelf, onClick = { onShelf(shelf) }) }
            }
            val albums = recent.take(recentColumns * ImmersiveLibrary.RECENT_ROWS)
            if (albums.isNotEmpty()) {
                item(key = "recent_title") {
                    // The separator is the row's last dp: measured from it, as on Apple's.
                    Column(Modifier.padding(top = ImmersiveLibrary.LIST_TO_RECENT - TITLE_ABOVE_CAPS - 1.dp).animateItem()) {
                        HomeSectionTitle("Añadido recientemente", onTitle = { onShelf(LibraryShelf.ALBUMS) })
                        Spacer(Modifier.height(ImmersiveHome.TITLE_TO_CARDS - TITLE_BELOW_CAPS))
                    }
                }
                albums.chunked(recentColumns).forEachIndexed { row, line ->
                    item(key = "recent_$row") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = ImmersiveHome.MARGIN)
                                .padding(top = if (row == 0) 0.dp else ImmersiveLibrary.PIN_ROW_GAP - LABEL_BELOW_CAPS)
                                .animateItem(),
                            horizontalArrangement = Arrangement.spacedBy(ImmersiveHome.SHELF_GAP),
                        ) {
                            line.forEach { album ->
                                GridAlbum(album, onClick = { onAlbum(album.id) }, modifier = Modifier.weight(1f))
                            }
                            repeat(recentColumns - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }
}

/*
 * Where the capitals sit in Kalena's own boxes, measured on LibraryRenderTest's render (Figtree,
 * 27-oct), so the gaps measured on Apple's go from capitals to capitals as there:
 * the large title's line ends 10.0 dp under its capitals, a 13 sp name's 3.5 dp under them, and a
 * list row's label starts its capitals 20.4 dp under the row's top.
 */
private val TITLE_BELOW_CAPS_LARGE = 10.0.dp
private val LABEL_BELOW_CAPS = 3.5.dp
private val ROW_ABOVE_CAPS = 20.4.dp

/** The large title (34 pt) on the toolbar's line, as every Apple Music tab; [actions] on its right. */
@Composable
fun LargeTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    /** Another title (another pill): a short cross-fade, at once with Reducir movimiento. */
    animateTitle: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column(modifier.fillMaxWidth().statusBarsPadding().padding(top = ImmersiveLibrary.HEADER_TOP)) {
        if (leading != null) {
            Row(
                Modifier.fillMaxWidth().height(ImmersiveLibrary.HEADER_HEIGHT).padding(horizontal = ImmersiveHome.MARGIN - 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                leading()
                Spacer(Modifier.weight(1f))
                actions()
            }
        }
        Row(
            Modifier.fillMaxWidth().height(ImmersiveLibrary.HEADER_HEIGHT).padding(start = ImmersiveHome.MARGIN, end = ImmersiveHome.MARGIN - 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val calm = Sonora.visual.reduceMotion
            androidx.compose.animation.Crossfade(
                title,
                animationSpec = androidx.compose.animation.core.tween(if (!animateTitle || calm) 0 else ImmersiveMotion.TEXT_OUT_MS),
                modifier = Modifier.weight(1f),
                label = "largeTitle",
            ) { shown ->
                Text(
                    shown,
                    style = largeTitleStyle(),
                    color = Sonora.colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
            }
            if (leading == null) actions()
        }
    }
}

@Composable
internal fun largeTitleStyle() = MaterialTheme.typography.headlineLarge.copy(
    fontSize = ImmersiveLibrary.TITLE,
    lineHeight = ImmersiveLibrary.TITLE * 1.2f,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.4).sp,
)

/** A round glass button of the toolbar (44 pt), as Apple's. */
@Composable
fun GlassAction(icon: ImageVector, description: String, onClick: () -> Unit) {
    com.rubengb.kalena.ui.components.IconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp).glass(CircleShape, strength = 0.8f),
    ) {
        Icon(icon, contentDescription = description, tint = Sonora.colors.textPrimary, modifier = Modifier.size(22.dp))
    }
}

/** Several toolbar buttons in one glass capsule (Apple's pill of two or three). */
@Composable
fun GlassActions(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.height(44.dp).glass(RoundedCornerShape(22.dp), strength = 0.8f).padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** One button inside [GlassActions]. */
@Composable
fun GlassActionIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    com.rubengb.kalena.ui.components.IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
        Icon(icon, contentDescription = description, tint = Sonora.colors.textPrimary, modifier = Modifier.size(22.dp))
    }
}

/** A pin: its cover (round for an artist) and its name under it; held, a menu to unpin or move it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PinTile(pin: Pin, index: Int, count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val round = pin.kind == Pin.Kind.ARTIST
    val shape = if (round) CircleShape else RoundedCornerShape(ImmersiveLibrary.PIN_RADIUS)
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = { menu = true }, onLongClickLabel = "Más opciones")
                .semantics(mergeDescendants = true) { contentDescription = pin.title },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Artwork(
                pin.artwork,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                size = ArtSize.MEDIUM,
                shape = shape,
                localPath = pin.localCover,
                placeholderIcon = when (pin.kind) {
                    Pin.Kind.ALBUM -> Icons.Rounded.Album
                    Pin.Kind.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
                    Pin.Kind.ARTIST -> Icons.Rounded.Mic
                },
                monogram = if (round) pin.title else null,
                mark = if (pin.kind == Pin.Kind.PLAYLIST) CoverMark(pin.title) else null,
            )
            Spacer(Modifier.height(ImmersiveLibrary.PIN_TEXT_GAP))
            Text(
                pin.title,
                style = gridText(),
                color = Sonora.colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        KalenaMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            header = SheetHeader.Picture(pin.artwork, pin.title, pin.subtitle, localPath = pin.localCover),
        ) {
            if (index > 0) DropdownMenuItem(
                text = { Text("Mover antes") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) },
                onClick = { menu = false; scope.launch { container.pins.move(index, index - 1) } },
            )
            if (index < count - 1) DropdownMenuItem(
                text = { Text("Mover después") },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null) },
                onClick = { menu = false; scope.launch { container.pins.move(index, index + 1) } },
            )
            DropdownMenuItem(
                text = { Text("Dejar de fijar") },
                leadingIcon = { Icon(Icons.Outlined.PushPin, null) },
                onClick = { menu = false; scope.launch { container.pins.remove(pin.kind, pin.id) } },
            )
        }
    }
}

/** A row of the list: icon, name, chevron, and the separator under it from the name to the right. */
@Composable
private fun ShelfRow(shelf: LibraryShelf, onClick: () -> Unit) {
    val colors = Sonora.colors
    val line = colors.textPrimary.copy(alpha = if (colors.isDark) 0.14f else 0.12f)
    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxWidth()
            .height(ImmersiveLibrary.ROW_HEIGHT)
            .combinedClickable(role = Role.Button, onClick = onClick)
            .drawBehind {
                val start = ImmersiveLibrary.ROW_TEXT_START.toPx()
                val end = size.width - ImmersiveLibrary.ROW_SEPARATOR_END.toPx()
                val y = size.height - with(density) { 0.5.dp.toPx() }
                drawLine(line, Offset(start, y), Offset(end, y), strokeWidth = with(density) { 1.dp.toPx() }.coerceAtLeast(1f))
            },
    ) {
        Icon(
            shelf.icon,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = ImmersiveLibrary.ROW_ICON_CENTRE - ImmersiveLibrary.ROW_ICON / 2)
                .size(ImmersiveLibrary.ROW_ICON),
        )
        Text(
            shelf.label,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = ImmersiveLibrary.ROW_TEXT, lineHeight = ImmersiveLibrary.ROW_TEXT * 1.25f),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.CenterStart)
                // Figtree's capitals start 1.7 dp into their box; Apple's 0.9 into theirs.
                .padding(start = ImmersiveLibrary.ROW_TEXT_START - 0.8.dp, end = ImmersiveLibrary.ROW_CHEVRON_END + ImmersiveLibrary.ROW_CHEVRON + 8.dp),
        )
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                // Material's chevron spans 8.59–15.41 × 6–18 of its 24: the box is sized for Apple's
                // 10.6 pt arrow and ends where the arrow does 22.9 pt from the edge.
                .padding(end = ImmersiveLibrary.ROW_CHEVRON_END - CHEVRON_BOX * (1f - 15.41f / 24f))
                .size(CHEVRON_BOX),
        )
    }
}

private val CHEVRON_BOX = ImmersiveLibrary.ROW_CHEVRON * 2

/** An album of «Añadido recientemente»: its cover across the column, title and artist under it. */
@Composable
internal fun GridAlbum(album: Album, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    Column(
        modifier
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = com.rubengb.kalena.ui.components.rememberCardMenu(com.rubengb.kalena.ui.components.MenuTarget.OfAlbum(album)), onLongClickLabel = "Más opciones")
            .semantics(mergeDescendants = true) { contentDescription = "${album.title}, de ${album.artistLine}" },
    ) {
        Artwork(album.artwork, contentDescription = null, modifier = Modifier.fillMaxWidth().aspectRatio(1f), size = ArtSize.MEDIUM, shape = RoundedCornerShape(ImmersiveHome.SHELF_RADIUS))
        Spacer(Modifier.height(ImmersiveHome.SHELF_TEXT_GAP))
        Text(album.title, style = gridText(), color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (album.artistLine.isNotBlank()) Text(album.artistLine, style = gridText(), color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun gridText() = MaterialTheme.typography.bodySmall.copy(fontSize = ImmersiveHome.SHELF_TEXT, lineHeight = ImmersiveHome.SHELF_TEXT * 1.3f)

/**
 * The section pages' pills (design B): the four library sections in glass capsules, the chosen one
 * filled; the fill slides to the one tapped with the smooth spring (Reducir movimiento: at once).
 * Three layers, so the fill passes over the capsules' glass and under every name.
 */
@Composable
fun SectionPills(tabs: List<LibraryTab>, selected: LibraryTab, onSelect: (LibraryTab) -> Unit, modifier: Modifier = Modifier) =
    GlassPills(tabs, selected, label = { it.label }, onSelect = onSelect, modifier = modifier)

/** [SectionPills] for any choices (Buscar's kinds of result, too). */
@Composable
fun <T> GlassPills(tabs: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = Sonora.colors
    val density = LocalDensity.current
    // Each pill's left edge and width in the row (the row starts after the margin).
    val bounds = remember { mutableStateMapOf<T, Pair<Dp, Dp>>() }
    val scroll = rememberScrollState()
    val calm = Sonora.visual.reduceMotion
    val target = bounds[selected]
    val spec = if (calm) androidx.compose.animation.core.snap() else ImmersiveMotion.smooth(Dp.VisibilityThreshold)
    val x by animateDpAsState(target?.first ?: 0.dp, spec, label = "pillX")
    val w by animateDpAsState(target?.second ?: 0.dp, spec, label = "pillW")
    // The chosen one always in sight with the margin around it (the four do not fit on a narrow phone).
    LaunchedEffect(selected, target) {
        val b = target ?: return@LaunchedEffect
        val margin = with(density) { ImmersiveHome.MARGIN.roundToPx() }
        val left = with(density) { b.first.roundToPx() } // + margin − margin
        val right = with(density) { (b.first + b.second).roundToPx() } + margin * 2
        // The same spring as the fill's: on screen the fill then goes straight to its place, never
        // first the other way (measured frame by frame in LibraryRenderTest.pillFrames).
        val scrollSpec = if (calm) androidx.compose.animation.core.snap() else ImmersiveMotion.smooth<Float>()
        when {
            left < scroll.value -> scroll.animateScrollTo(left, scrollSpec)
            right > scroll.value + scroll.viewportSize -> scroll.animateScrollTo(right - scroll.viewportSize, scrollSpec)
        }
    }
    val pill = Modifier.height(ImmersiveLibrary.PILL_HEIGHT)
    Box(modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = ImmersiveHome.MARGIN)) {
        // 1 · the capsules' glass (measured here)
        Row(horizontalArrangement = Arrangement.spacedBy(ImmersiveLibrary.PILL_GAP)) {
            tabs.forEach { tab ->
                Box(
                    pill
                        .onGloballyPositioned { c ->
                            bounds[tab] = with(density) { c.positionInParent().x.toDp() to c.size.width.toDp() }
                        }
                        .glass(CircleShape, strength = 0.8f)
                        .padding(horizontal = ImmersiveLibrary.PILL_PADDING),
                    contentAlignment = Alignment.Center,
                ) { PillLabel(label(tab), androidx.compose.ui.graphics.Color.Transparent) }
            }
        }
        // 2 · the fill
        if (target != null) {
            Box(pill.offset(x = x).width(w).clip(CircleShape).background(colors.textPrimary))
        }
        // 3 · the names, which take the taps
        Row(horizontalArrangement = Arrangement.spacedBy(ImmersiveLibrary.PILL_GAP)) {
            tabs.forEach { tab ->
                val chosen = tab == selected
                val ink by androidx.compose.animation.animateColorAsState(
                    if (chosen) colors.background else colors.textPrimary,
                    if (calm) androidx.compose.animation.core.snap() else ImmersiveMotion.smooth(),
                    label = "pillInk",
                )
                Box(
                    pill
                        .clip(CircleShape)
                        .combinedClickable(role = Role.Tab, onClick = { onSelect(tab) })
                        .semantics { this.selected = chosen }
                        .padding(horizontal = ImmersiveLibrary.PILL_PADDING),
                    contentAlignment = Alignment.Center,
                ) { PillLabel(label(tab), ink) }
            }
        }
    }
}

@Composable
private fun PillLabel(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(text, color = color, fontSize = ImmersiveLibrary.PILL_TEXT, fontWeight = FontWeight.SemiBold, maxLines = 1)
}
