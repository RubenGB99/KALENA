package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.LibraryTab
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.WindowChrome
import com.rubengb.kalena.desktop.data.Playlist
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.player.PlayerState
import com.rubengb.kalena.desktop.player.Repeat
import com.rubengb.kalena.desktop.ui.CaptionButtons
import com.rubengb.kalena.desktop.ui.ConnectItems
import com.rubengb.kalena.desktop.ui.Cover
import com.rubengb.kalena.desktop.ui.CoverZoom
import com.rubengb.kalena.desktop.ui.ListScrollbar
import com.rubengb.kalena.desktop.ui.LocalBottomInset
import com.rubengb.kalena.desktop.ui.LocalPlayerState
import com.rubengb.kalena.desktop.ui.LoginScreen
import com.rubengb.kalena.desktop.ui.ProfilePicture
import com.rubengb.kalena.desktop.ui.WindowControls
import com.rubengb.kalena.desktop.ui.ZoomedPicture
import com.rubengb.kalena.desktop.ui.barHit
import androidx.compose.ui.layout.boundsInWindow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Material's window on Windows (Rubén, 29-dic: «actualizar todo Kalena de Windows al Material de ahora»,
 * «que sea una interfaz muy de PC, no quiero otra similar a tablet»). The phone's Material of today
 * (Bricolage, calm greys, the cover's colour only on what is chosen or plays) in a program for a mouse
 * and a keyboard: a fixed menu with the playlists, lists in columns, the queue or the lyrics at the
 * right, the player across the foot. Galaxy keeps its own window (ui/Shell.kt).
 */

private val CAPTION = 46.dp
private val BAR = 84.dp
/** Under this width the menu is only icons. */
private val NARROW = 1180.dp
/** Under this one (a small window with a big interface) there is no room for the panel either. */
private val TIGHT = 860.dp

@Composable
fun PcWindow(app: AppState, controls: WindowControls) {
    // «Tamaño de la interfaz»: over Windows' own scale, everything in the same measure.
    val d = androidx.compose.ui.platform.LocalDensity.current
    val size = app.prefs.uiSize / 100f
    CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * size, d.fontScale)) { WithStill { PcInside(app, controls) } }
}

@Composable
private fun PcInside(app: AppState, controls: WindowControls) {
    val pc = app.pc
    BoxWithConstraints(Modifier.fillMaxSize().background(S.surfaceContainerLowest)) {
        val narrow = maxWidth < NARROW
        val tight = maxWidth < TIGHT
        // (Under the full player, once it covers everything, nothing of this is drawn.)
        Column(Modifier.fillMaxSize().drawWithContent { if (pc.full.value < 0.7f || app.session == null) drawContent() }) {
            Caption(app, controls, narrow)
            if (app.session == null) {
                Box(Modifier.weight(1f).fillMaxWidth()) { LoginScreen(app); Notice(app, 28.dp) }
                return@Column
            }
            LaunchedEffect(app.session) { pc.loadPlaylists(); app.loadProfile() }
            Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)) {
                if (narrow) Rail(app) else Side(app)
                if (narrow) Spacer(Modifier.width(8.dp))
                else Edge("Ancho del menú", { by -> pc.pull(menu = by) }, pc::pulled) { pc.pull(menu = 228f - pc.sideWidth) }
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(S.surfaceContainerLow)) { Pages(app) }
                if (!tight) Panel(app)
            }
            PlayerBar(app, narrow, tight)
        }
        if (app.session != null) {
            Notice(app, BAR + 16.dp)
            val song = LocalStill.current.current
            val full = app.fullPlayer && song != null
            LaunchedEffect(full) { pc.full.animateTo(if (full) 1f else 0f, tween(if (app.look.reduceMotion) 0 else if (full) 340 else 260, easing = Arrive)) }
            if (full || pc.full.value > 0f) PcFull(app)
            PcOver(app)
        }
        UpdateOver(app)
        // The window's own buttons, over everything of Kalena's (the full player, the search): only once.
        if (controls.merged || controls.ownTitleBar) Box(Modifier.align(Alignment.TopEnd).height(CAPTION)) { CaptionButtons(controls) }
        CoverZoom(app)
    }
}

/** A sentence for a moment, over the player. */
@Composable
private fun BoxScope.Notice(app: AppState, bottom: Dp) {
    val text = app.message ?: return
    LaunchedEffect(text) { delay(2_600); if (app.message == text) app.message = null }
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom).clip(RoundedCornerShape(10.dp)).background(S.inverseSurface).padding(horizontal = 16.dp, vertical = 9.dp)) {
        T(text, 13, FontWeight.Medium, S.inverseOnSurface, lines = 2)
    }
}

// --------------------------------------------------------------------------------- Arriba

/** The window's caption: back and forward, the search and the window's buttons. Dragged, it moves the window. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Caption(app: AppState, controls: WindowControls, narrow: Boolean) = Box(
    Modifier.fillMaxWidth().height(CAPTION)
        .onGloballyPositioned { WindowChrome.barHeightPx = it.size.height.toFloat() }
        // Anywhere of Kalena's: the pointer is not on Windows' maximise button any more.
        .onPointerEvent(PointerEventType.Move) { if (WindowChrome.maximizeHovered) WindowChrome.maximizeHovered = false },
) {
    val signedIn = app.session != null
    Row(Modifier.fillMaxHeight().padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (controls.merged || controls.ownTitleBar || narrow) Icon(painterResource("kalena/kalena_logo_white.png"), "Kalena", Modifier.size(24.dp), S.primary)
        if (!narrow) { Spacer(Modifier.width(9.dp)); T("Kalena", 14, FontWeight.Bold, m = Modifier.width(168.dp)) } else Spacer(Modifier.width(18.dp))
        if (signedIn) {
            Tool(Icons.AutoMirrored.Rounded.ArrowBack, "Atrás (Alt ←)", 18, 32.dp, enabled = app.canGoBack, tint = S.onSurface, above = false, modifier = Modifier.onBar(app, "back")) { app.back() }
            Spacer(Modifier.width(2.dp))
            Tool(Icons.AutoMirrored.Rounded.ArrowForward, "Adelante (Alt →)", 18, 32.dp, enabled = app.canGoForward, tint = S.onSurface, above = false, modifier = Modifier.onBar(app, "forward")) { app.forward() }
        }
    }
    if (signedIn) {
        val source = remember { MutableInteractionSource() }
        val hover by source.collectIsHoveredAsState()
        Row(
            Modifier.align(Alignment.Center).width(if (narrow) 320.dp else 420.dp).height(32.dp).onBar(app, "search").clip(RoundedCornerShape(8.dp))
                .background(if (hover) S.surfaceContainerHighest else S.surfaceContainerHigh).border(1.dp, S.outlineVariant, RoundedCornerShape(8.dp))
                .hoverable(source).tap("Buscar en tu música", source = source) { app.pc.searching = true }.semantics { contentDescription = "Buscar en tu música" }.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            I(Icons.Rounded.Search, 16); Spacer(Modifier.width(8.dp)); T("Buscar en tu música", 13, c = S.onSurfaceVariant, m = Modifier.weight(1f)); KeyCap("Ctrl K")
        }
        if (!app.fullPlayer) UpdatePill(app, narrow, Modifier.align(Alignment.CenterEnd).padding(end = if (controls.merged || controls.ownTitleBar) 150.dp else 14.dp).onBar(app, "update"))
    }
}

// ------------------------------------------------------------------------------- El menú

/** A part of the caption to press; under the full player it is not there, and the window is dragged from it. */
private fun Modifier.onBar(app: AppState, key: String) = if (app.fullPlayer) this else barHit(key)

private class Place(val icon: ImageVector, val label: String, val to: Route)

private val PLACES = listOf(Place(Icons.Rounded.Home, "Inicio", Route.Home), Place(Icons.Rounded.Radio, "Radio", Route.Radio))
private val LIBRARY = listOf(
    Place(Icons.Rounded.MusicNote, "Canciones", Route.Library(LibraryTab.SONGS)), Place(Icons.Rounded.Album, "Álbumes", Route.Library(LibraryTab.ALBUMS)),
    Place(Icons.Rounded.Person, "Artistas", Route.Library(LibraryTab.ARTISTS)), Place(Icons.Rounded.Favorite, "Favoritas", Route.Favorites),
)

/** The place of the menu a page belongs to. */
private fun Route.place(): Route = when (this) {
    is Route.Album -> Route.Library(LibraryTab.ALBUMS)
    is Route.Artist -> Route.Library(LibraryTab.ARTISTS)
    else -> this
}

@Composable
private fun Side(app: AppState) = Column(Modifier.width(app.pc.sideWidth.dp).fillMaxHeight()) {
    val at = app.route.place()
    Box {
        // What marks the place open goes from one to another; out of them (a playlist, Ajustes) it fades away.
        val i = PLACES.indexOfFirst { it.to == at }; val j = LIBRARY.indexOfFirst { it.to == at }
        val to = if (i >= 0) i * 34f else if (j >= 0) PLACES.size * 34f + 42f + j * 34f else null
        val y = remember { Animatable(to ?: 0f) }
        val seen = remember { Animatable(if (to != null) 1f else 0f) }
        LaunchedEffect(to) {
            val calm = app.look.reduceMotion
            if (to == null) seen.animateTo(0f, tween(if (calm) 0 else 120))
            else if (seen.value == 0f || calm) { y.snapTo(to); seen.animateTo(1f, tween(if (calm) 0 else 120)) }
            else { launch { seen.animateTo(1f, tween(120)) }; y.animateTo(to, tween(200, easing = Arrive)) }
        }
        val mark = S.primaryContainer
        Box(Modifier.fillMaxWidth().height(34.dp).graphicsLayer { translationY = y.value * density; alpha = seen.value }.clip(RoundedCornerShape(8.dp)).background(mark))
        Column {
            PLACES.forEach { NavRow(it, at == it.to) { app.open(it.to) } }
            Head("Biblioteca")
            LIBRARY.forEach { NavRow(it, at == it.to) { app.open(it.to) } }
        }
    }
    Head("Playlists") { Tool(Icons.Rounded.Add, "Nueva playlist", 16, 24.dp) { app.pc.newPlaylist = emptyList() } }
    val lists = playlists(app)
    val state = rememberLazyListState()
    Box(Modifier.weight(1f)) {
        LazyColumn(Modifier.fillMaxSize(), state) { items(lists, key = { it.id }) { p -> PlaylistRow(app, p, (at as? Route.Playlist)?.id == p.id) } }
        ListScrollbar(rememberScrollbarAdapter(state))
    }
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val name = app.profile?.name ?: app.session?.userName.orEmpty()
    val on = at == Route.Settings || at == Route.Profile || at == Route.Updates
    Row(
        Modifier.padding(top = 6.dp).fillMaxWidth().height(40.dp).rowBack(hover, on).hoverable(source).tap("Ajustes", source = source) { app.open(Route.Settings) }
            .semantics { contentDescription = "Ajustes" }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val c = if (on) S.onPrimaryContainer else S.onSurface
        ProfilePicture(app, 26.dp); Spacer(Modifier.width(10.dp)); T(name, 13, FontWeight.Medium, c, Modifier.weight(1f)); I(Icons.Rounded.Settings, 17, if (on) c else S.onSurfaceVariant)
    }
}

/** The playlists, in the order chosen on the phone. */
@Composable
internal fun playlists(app: AppState): List<Playlist> {
    val l = app.pc.playlists ?: return emptyList()
    val order = app.playlistOrder
    return remember(l, order) { order.apply(l) }
}

@Composable
private fun Head(t: String, more: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().height(42.dp).padding(start = 10.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    T(t, 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.weight(1f)); more()
}

@Composable
private fun NavRow(p: Place, on: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    Row(Modifier.fillMaxWidth().height(34.dp).rowBack(hover, on, slides = true).hoverable(source).tap(p.label, source = source, onClick = onClick).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        I(p.icon, 18, if (on) S.onPrimaryContainer else S.onSurfaceVariant); Spacer(Modifier.width(12.dp))
        T(p.label, 13, if (on) FontWeight.Bold else FontWeight.Medium, if (on) S.onPrimaryContainer else S.onSurface.copy(alpha = 0.88f))
    }
}

@Composable
private fun PlaylistRow(app: AppState, p: Playlist, on: Boolean) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    // Songs carried with the mouse can be left on it.
    androidx.compose.runtime.DisposableEffect(p.id) { onDispose { app.pc.shelves.remove(p.id) } }
    val taking = app.pc.carry?.over == p.id
    Row(Modifier.fillMaxWidth().height(34.dp).onGloballyPositioned { app.pc.shelves[p.id] = it.boundsInWindow() }.then(if (taking) Modifier.border(2.dp, S.primary, RoundedCornerShape(8.dp)) else Modifier).rowBack(hover, on).hoverable(source).tap(p.name, source = source) { app.open(Route.Playlist(p.id, p.name)) }.padding(start = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(app.images, p.art, 96, Modifier.size(24.dp), RoundedCornerShape(5.dp)); Spacer(Modifier.width(10.dp))
        T(p.name, 13, if (on) FontWeight.Bold else FontWeight.Normal, if (on) S.onPrimaryContainer else S.onSurface.copy(alpha = 0.88f), Modifier.weight(1f))
        if (hover) Tool(Icons.Rounded.PlayArrow, "Reproducir ${p.name}", 17, 26.dp, tint = if (on) S.onPrimaryContainer else S.onSurface) { app.pc.play(p) }
    }
}

/** A narrow window: the menu is only its icons (their names, with the pointer over them). */
@Composable
private fun Rail(app: AppState) = Column(Modifier.width(52.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
    val at = app.route.place()
    (PLACES + LIBRARY).forEach { p ->
        val on = at == p.to
        Box(Modifier.padding(vertical = 1.dp).size(38.dp).clip(RoundedCornerShape(8.dp)).background(if (on) S.primaryContainer else Color.Transparent)) {
            Tool(p.icon, p.label, 19, 38.dp, tint = if (on) S.onPrimaryContainer else null) { app.open(p.to) }
        }
    }
    Box(Modifier.padding(vertical = 6.dp).width(24.dp).height(1.dp).background(S.outlineVariant))
    val lists = playlists(app)
    LazyColumn(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        items(lists, key = { it.id }) { p ->
            val on = (at as? Route.Playlist)?.id == p.id
            Tip(p.name) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(if (on) S.primaryContainer else Color.Transparent).tap(p.name) { app.open(Route.Playlist(p.id, p.name)) }, contentAlignment = Alignment.Center) {
                    Cover(app.images, p.art, 96, Modifier.size(30.dp), RoundedCornerShape(6.dp), p.name)
                }
            }
        }
    }
    Tool(Icons.Rounded.Settings, "Ajustes", 18, 38.dp, on = at == Route.Settings) { app.open(Route.Settings) }
}

// ----------------------------------------------------------------------------- La página

/** The page open. Going back to one finds it as it was, where it was; a new one comes in with a short fade (never two at once). */
@Composable
private fun Pages(app: AppState) {
    val holder = rememberSaveableStateHolder()
    val r = app.route
    val key = r.toString()
    val seen = remember(key) { Animatable(if (app.look.reduceMotion) 1f else 0f) }
    val flights = app.pc.flights
    LaunchedEffect(seen) { seen.animateTo(1f, if (flights.now != null) tween(260, easing = LinearOutSlowInEasing) else tween(130)) }
    var area by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { area = it }.pointerInput(Unit) {
        awaitPointerEventScope { while (true) { val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial); if (e.type == androidx.compose.ui.input.pointer.PointerEventType.Press) flights.pressed = area?.takeIf { it.isAttached }?.localToRoot(e.changes.first().position) } }
    }) {
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }) {
        CompositionLocalProvider(LocalBottomInset provides 16.dp) {
            holder.SaveableStateProvider(key) {
                when (r) {
                    Route.Home, Route.Search -> PcHome(app)
                    is Route.Library -> when (r.tab) {
                        LibraryTab.ALBUMS -> PcAlbums(app)
                        LibraryTab.ARTISTS -> PcArtists(app)
                        LibraryTab.SONGS, LibraryTab.PLAYLISTS -> PcSongs(app)
                    }
                    Route.Playlists -> PcSongs(app)
                    Route.Favorites -> PcFavourites(app)
                    Route.Radio -> PcRadio(app)
                    Route.Settings, Route.Updates, Route.Profile -> PcSettings(app)
                    is Route.Album -> PcAlbum(app, r.id)
                    is Route.Artist -> PcArtist(app, r)
                    is Route.Playlist -> PcPlaylist(app, r.id, r.name)
                }
            }
        }
    }
    FlightOver(app) { area }
    }
}

// --------------------------------------------------------------------- El panel de la derecha

@Composable
private fun Panel(app: AppState) {
    val open = app.prefs.sidePanel
    var shown by remember { mutableStateOf(open.ifBlank { "COLA" }) }
    if (open.isNotBlank()) shown = open
    val ms = if (app.look.reduceMotion) 0 else 190
    val here = open.isNotBlank()
    val p = remember { Animatable(if (here) 1f else 0f) }
    LaunchedEffect(here) { p.animateTo(if (here) 1f else 0f, tween(if (here) ms else ms * 2 / 3, easing = Arrive)) }
    val gone by remember { androidx.compose.runtime.derivedStateOf { p.value == 0f } }
    // The page beside takes its new width at once and the panel comes in over its place. (Narrowing little by little, the
    // covers of Inicio grew and shrank as fewer fitted, and everything under them with them: Rubén, 31-dic, «la pantalla como que tiembla».)
    if (here || !gone) Box(Modifier.layout { m, c ->
        val it = m.measure(c.copy(minWidth = 0)); val w = if (here) it.width else 0
        layout(w, it.height) { it.place(w - it.width, 0) }
    }.graphicsLayer { if (!here) { alpha = p.value; translationX = (1f - p.value) * 36.dp.toPx() } }) {
        Row {
        Edge("Ancho del panel", { by -> app.pc.pull(panel = -by) }, app.pc::pulled) { app.pc.pull(panel = 300f - app.pc.panelWidth) }
        Column(Modifier.width(app.pc.panelWidth.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(S.surfaceContainerLow).graphicsLayer { if (here) { alpha = p.value; translationX = (1f - p.value) * 36.dp.toPx() } }) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                listOf("COLA" to "Cola", "LETRA" to "Letra").forEach { (k, l) ->
                    val on = k == shown
                    Column(Modifier.tap(l, onClick = { app.updatePrefs { it.copy(sidePanel = k) } }).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        T(l, 14, if (on) FontWeight.Bold else FontWeight.Medium, if (on) S.onSurface else S.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp)); Box(Modifier.width(22.dp).height(2.dp).background(if (on) S.primary else Color.Transparent))
                    }
                }
                Spacer(Modifier.weight(1f)); Tool(Icons.Rounded.Close, "Cerrar el panel", 16, 30.dp) { app.updatePrefs { it.copy(sidePanel = "") } }
            }
            Box(Modifier.weight(1f)) { if (shown == "LETRA") PcLyrics(app, 19) else PcQueue(app) }
        }
        }
    }
}

// ------------------------------------------------------------------------- El reproductor

/** The player: what plays at the left, the controls and the time in the middle, the rest at the right. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun PlayerBar(app: AppState, narrow: Boolean, tight: Boolean) = Row(Modifier.fillMaxWidth().height(BAR).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
    val state = LocalStill.current
    val radio = com.rubengb.kalena.desktop.data.Radio.isRadio(state.current?.id)
    val song = state.current?.let { com.rubengb.kalena.desktop.data.Radio.shown(it, state.liveTitle) }
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        if (song != null) {
            Box(Modifier.tap("Ver la portada en grande") { app.zoomed = ZoomedPicture(song.art, "Portada de ${song.album ?: song.title}") }) {
                SoftCover(app, song.art, 192, Modifier.size(56.dp).onGloballyPositioned { app.pc.coverAt = it.boundsInWindow() }.graphicsLayer { alpha = if (app.pc.full.value > 0f) 0f else 1f }, RoundedCornerShape(10.dp), "Portada de ${song.album ?: song.title}")
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f, fill = false)) {
                LinkText(song.title, 14, S.onSurface, FontWeight.Bold, onClick = if (!radio && song.albumId != null) ({ app.pc.openAlbum(song) }) else null)
                Spacer(Modifier.height(2.dp))
                if (radio) T(song.artistLine, 12, c = S.onSurfaceVariant) else Artists(app, song, 12)
            }
            Spacer(Modifier.width(10.dp))
            if (!radio) {
                val fav = app.pc.isFavourite(song)
                Tool(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (fav) "Quitar de favoritas" else "Añadir a favoritas", on = fav) { app.pc.favourite(listOf(song)) }
            }
        } else T(app.playerProblem ?: "Nada sonando", 13, c = S.onSurfaceVariant, lines = 2)
    }
    Column(Modifier.width(if (tight) 250.dp else if (narrow) 380.dp else 560.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Transport(app, state, radio, 1f)
        Spacer(Modifier.height(3.dp))
        TimeRow(app, radio)
    }
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(if (tight) 0.dp else 4.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        val open = app.prefs.sidePanel
        if (!narrow && !radio) state.current?.let { QualityTag(app, it); Spacer(Modifier.width(6.dp)) }
        if (!tight) Tool(Icons.Rounded.Lyrics, "Letra (Ctrl L)", on = open == "LETRA") { app.pc.panel("LETRA") }
        if (!tight) Tool(Icons.AutoMirrored.Rounded.QueueMusic, "Cola (Ctrl J)", 19, on = open == "COLA") { app.pc.panel("COLA") }
        Box {
            var devices by remember { mutableStateOf(false) }
            val there = app.connect.controlled
            Tool(Icons.Rounded.Devices, there?.let { "Sonando en «${it.name}»" } ?: "Reproducir en otro dispositivo", on = there != null) { devices = true }
            DropdownMenu(devices, { devices = false }, shape = RoundedCornerShape(12.dp), containerColor = S.surfaceContainerHighest) { ConnectItems(app, S.primary) { devices = false } }
        }
        Volume(app, state.volume, if (narrow) null else 92.dp)
        Tool(Icons.Rounded.PictureInPictureAlt, "Minirreproductor", 17, enabled = song != null) { app.miniShown = true }
        Tool(Icons.Rounded.OpenInFull, "Pantalla completa (F11)", 16, enabled = song != null) { app.fullPlayer = true }
    }
}

/** Volume: the icon silences and brings it back; the wheel over it moves it. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun Volume(app: AppState, volume: Int, width: Dp?) {
    var before by remember { mutableStateOf(70) }
    Row(
        Modifier.onPointerEvent(PointerEventType.Scroll) { e -> app.pc.volume(if (e.changes.first().scrollDelta.y > 0) -5 else 5) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tool(if (volume == 0) Icons.AutoMirrored.Rounded.VolumeOff else if (volume < 40) Icons.AutoMirrored.Rounded.VolumeDown else Icons.AutoMirrored.Rounded.VolumeUp, if (volume == 0) "Activar el sonido" else "Silenciar ($volume %)") {
            if (volume > 0) { before = volume; app.pc.volume(-100) } else app.pc.volume(before)
        }
        if (width != null) {
            Spacer(Modifier.width(4.dp))
            PcSlider(volume / 100f, "Volumen", Modifier.width(width), live = true, onChange = { f -> app.player?.setVolume((f * 100).toInt()) }, onDone = { app.pc.volume(0) })
        }
    }
}

@Composable
internal fun Transport(app: AppState, state: PlayerState, radio: Boolean, scale: Float, tint: Color = S.onSurfaceVariant, strong: Color = S.onSurface) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)) {
    val p = app.player
    val some = state.current != null
    Tool(Icons.Rounded.Shuffle, if (state.shuffle) "Aleatorio: activado" else "Aleatorio: desactivado", (17 * scale).toInt(), (32 * scale).dp, on = state.shuffle, enabled = some && !radio, tint = if (state.shuffle) null else tint) { p?.toggleShuffle() }
    Tool(Icons.Rounded.SkipPrevious, "Anterior (Ctrl ←)", (24 * scale).toInt(), (34 * scale).dp, enabled = some, tint = strong) { p?.previous() }
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val label = if (state.playing) (if (radio) "Parar" else "Pausa") else "Reproducir"
    Tip("$label (Espacio)") {
        Box(
            Modifier.size((52 * scale).dp, (36 * scale).dp).graphicsLayer { alpha = if (some) 1f else 0.4f }.clip(RoundedCornerShape((12 * scale).dp)).background(S.primary)
                .background(if (hover && some) Color.White.copy(alpha = 0.14f) else Color.Transparent).hoverable(source)
                .tap(label, some, source = source) { p?.togglePause() }.semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { I(if (!state.playing) Icons.Rounded.PlayArrow else if (radio) Icons.Rounded.Stop else Icons.Rounded.Pause, (22 * scale).toInt(), S.onPrimary) }
    }
    Tool(Icons.Rounded.SkipNext, "Siguiente (Ctrl →)", (24 * scale).toInt(), (34 * scale).dp, enabled = some, tint = strong) { p?.next() }
    val repeat = state.repeat
    Tool(if (repeat == Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, when (repeat) { Repeat.OFF -> "Repetir: desactivado"; Repeat.ONE -> "Repetir la canción"; else -> "Repetir la cola" },
        (17 * scale).toInt(), (32 * scale).dp, on = repeat != Repeat.OFF, enabled = some && !radio, tint = if (repeat != Repeat.OFF) null else tint) { p?.cycleRepeat() }
}

@Composable
internal fun TimeRow(app: AppState, radio: Boolean, colour: Color = S.primary, rest: Color = S.secondaryContainer, text: Color = S.onSurfaceVariant, edges: Boolean = false) = Row(
    Modifier.fillMaxWidth().height(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
) {
    val state = LocalPlayerState.current
    if (radio) { T(if (state.playing) "En directo" else "Parada", 11, FontWeight.SemiBold, if (state.playing) colour else text); return@Row }
    val length = state.durationMs
    T(clock(state.positionMs), 11, c = text, m = Modifier.width(if (edges) 32.dp else 40.dp), align = if (edges) null else androidx.compose.ui.text.style.TextAlign.End)
    PcWave(app, Modifier.weight(1f), 16.dp, colour, rest)
    T(clock(length), 11, c = text, m = Modifier.width(if (edges) 32.dp else 40.dp), align = if (edges) androidx.compose.ui.text.style.TextAlign.End else null)
}
