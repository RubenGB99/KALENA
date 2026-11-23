package com.rubengb.kalena.desktop.ui

import dev.chrisbanes.haze.hazeSource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.LibraryTab
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.player.PlayerState
import kotlinx.coroutines.delay

/** The window's own buttons (Windows draws none: the bar is Kalena's, as in the design). */
class WindowControls(
    val minimize: () -> Unit = {},
    val toggleMaximize: () -> Unit = {},
    val close: () -> Unit = {},
    /** Lets the bar move the window (WindowDraggableArea in the real window). */
    val dragArea: @Composable (Modifier, @Composable () -> Unit) -> Unit = { m, c -> Box(m) { c() } },
    /** Kalena draws its own bar (false in the real window: Windows' own one, see Main). */
    val ownTitleBar: Boolean = true,
    /**
     * Galaxy's one bar is the window's caption (Windows list 3, point 12; see WindowChrome):
     * Kalena draws the window's buttons in it and Windows moves the window by it.
     */
    val merged: Boolean = false,
    /** The window is maximised (the middle button says «Restaurar»). */
    val maximized: Boolean = false,
)

/** Everything inside Kalena's main window. */
@Composable
fun KalenaWindow(app: AppState, controls: WindowControls) {
    val look = app.look
    val state by (app.player?.state ?: remember { kotlinx.coroutines.flow.MutableStateFlow(PlayerState()) }).collectAsState()
    KalenaTheme(look, app.images, state.current?.art, onChrome = { app.materialChrome = it }) {
        CompositionLocalProvider(LocalPlayerState provides state) {
            // Galaxy speaks Windows 11 (Jorge's Windows list 2): its own window, below.
            // One distribution for both styles (Jorge, 23-nov): Galaxy's window; Material only
            // changes how it looks (its colours, letters and shapes).
            // (Started over when the style changes: every text takes its letters, Fluent.override.)
            androidx.compose.runtime.key(look.galaxy) { GalaxyWindow(app, controls) }
            return@CompositionLocalProvider
            Column(Modifier.fillMaxSize().background(LocalLook.current.background)) {
                // Windows draws the window's bar (in Kalena's colour), so it moves, snaps and resizes
                // as any window; Kalena's own bar only where there is no system one (the tests).
                if (controls.ownTitleBar) TitleBar(controls, translucent = app.fullPlayer)
                // A newer Kalena: Windows' InfoBar at the top (Ajustes has its own page for it).
                if (app.session != null && !app.fullPlayer && !app.onUpdatesPage) {
                    UpdateInfoBar(app, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp))
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (app.session == null) LoginScreen(app) else MainArea(app)
                    Toast(app)
                }
            }
        }
    }
}

@Composable
private fun TitleBar(controls: WindowControls, translucent: Boolean) {
    val look = LocalLook.current
    controls.dragArea(Modifier.fillMaxWidth().height(40.dp)) {
        Row(Modifier.fillMaxSize().background(if (translucent) Color.Black.copy(alpha = 0.35f) else look.chrome).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            KalenaLogo(Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Kalena", color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
            Spacer(Modifier.weight(1f))
            WindowButton(Icons.Rounded.Remove, "Minimizar", controls.minimize)
            WindowButton(Icons.Rounded.CropSquare, "Maximizar", controls.toggleMaximize)
            WindowButton(Icons.Rounded.Close, "Cerrar", controls.close, danger = true)
        }
    }
}

@Composable
private fun WindowButton(icon: ImageVector, label: String, onClick: () -> Unit, danger: Boolean = false) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.width(46.dp).fillMaxHeight()
            .background(if (hovered) (if (danger) Color(0xFFC42B1C) else Color.White.copy(alpha = 0.08f)) else Color.Transparent)
            .hoverable(hover).clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun MainArea(app: AppState) {
    val look = LocalLook.current
    val state = LocalPlayerState.current
    var fullTab by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            SideBar(app)
            Box(Modifier.weight(1f).fillMaxHeight()) {
                when (val r = app.route) {
                    // Galaxy's «Biblioteca»: Material has no such page, its own library instead.
                    Route.Home -> LibraryScreen(app, LibraryTab.SONGS)
                    is Route.Library -> LibraryScreen(app, r.tab)
                    Route.Playlists -> PlaylistsScreen(app)
                    Route.Search -> SearchScreen(app)
                    // Ajustes as Windows' own (Jorge, 12-nov): the profile is its «Inicio», Actualizaciones a page of it.
                    Route.Settings, Route.Updates, Route.Profile -> SettingsWindow(app)
                    Route.Radio -> RadioScreen(app)
                    is Route.Album -> AlbumScreen(app, r.id)
                    is Route.Artist -> ArtistScreen(app, r.id, r.name)
                    is Route.Playlist -> PlaylistScreen(app, r.id, r.name)
                }
            }
            AnimatedVisibility(
                app.panelShown,
                enter = slideInHorizontally(tween(if (look.reduceMotion) 0 else 260)) { it } + fadeIn(),
                exit = slideOutHorizontally(tween(if (look.reduceMotion) 0 else 220)) { it } + fadeOut(),
            ) {
                NowPlayingPanel(app, onFull = { fullTab = it; app.fullPlayer = true }, modifier = Modifier.width(392.dp).fillMaxHeight().padding(end = 12.dp, bottom = 12.dp))
            }
        }
        // The panel hidden: a small capsule at the bottom right brings it back.
        if (!app.panelShown && state.current != null) {
            ShowPanelPill(app, state, Modifier.align(Alignment.BottomEnd).padding(20.dp))
        }
        AnimatedVisibility(
            app.fullPlayer,
            enter = slideInVertically(tween(if (look.reduceMotion) 0 else 320)) { it / 3 } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(if (look.reduceMotion) 0 else 260)) { it / 3 } + fadeOut(tween(200)),
        ) {
            FullPlayer(app, fullTab)
        }
    }
}

@Composable
private fun SideBar(app: AppState) {
    val r = app.route
    Column(Modifier.width(232.dp).fillMaxHeight().padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NavItem(Icons.AutoMirrored.Rounded.QueueMusic, "Playlists", r == Route.Playlists || r is Route.Playlist) { app.go(Route.Playlists) }
            NavItem(Icons.Rounded.LibraryMusic, "Biblioteca", r is Route.Library || r is Route.Album || r is Route.Artist) { app.go(Route.Library(LibraryTab.SONGS)) }
            NavItem(Icons.Rounded.Search, "Buscar", r == Route.Search) { app.go(Route.Search) }
            // Windows list 3, point 9: the radio, in both styles.
            NavItem(Icons.Rounded.Radio, "Radio", r == Route.Radio) { app.go(Route.Radio) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NavItem(Icons.Rounded.Settings, "Ajustes", r == Route.Settings || r == Route.Profile || r == Route.Updates) { app.go(Route.Settings) }
            val name = app.session?.userName.orEmpty()
            // The profile, as on the phone (Windows list 2, point 5): a click on the name opens it.
            Row(Modifier.height(52.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Tu perfil") { app.go(Route.Profile) }.pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val scheme = LocalLook.current.scheme
                Box(Modifier.size(32.dp).clip(CircleShape)
                    .background(if (scheme != null) SolidColor(scheme.primaryContainer) else Brush.linearGradient(listOf(Color(0xFFD9A441), Color(0xFF7A4A18)))),
                    contentAlignment = Alignment.Center) {
                    Text(name.take(1).uppercase(), color = scheme?.onPrimaryContainer ?: Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                Text(name, color = scheme?.onSurface ?: Color.White.copy(alpha = 0.85f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun NavItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val scheme = look.scheme
    // Material: the navigation drawer's item, a full pill in secondary-container when chosen.
    Row(
        Modifier.fillMaxWidth().height(if (scheme != null) 52.dp else 44.dp).clip(if (scheme != null) RoundedCornerShape(50) else RoundedCornerShape(12.dp))
            .background(
                when {
                    selected && scheme != null -> scheme.secondaryContainer
                    hovered && scheme != null -> scheme.onSurface.copy(alpha = 0.08f)
                    selected -> if (look.galaxy) Look.DefaultAccent.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.10f)
                    hovered -> Color.White.copy(alpha = 0.05f)
                    else -> Color.Transparent
                },
            )
            .hoverable(hover).clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val tint = when {
            scheme != null -> if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant
            selected -> Color.White
            else -> Color.White.copy(alpha = 0.75f)
        }
        Icon(icon, null, tint = tint, modifier = Modifier.size(if (scheme != null) 24.dp else 20.dp))
        Text(label, color = tint, fontSize = if (scheme != null) 14.sp else 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium)
    }
}

@Composable
private fun ShowPanelPill(app: AppState, state: PlayerState, modifier: Modifier) {
    val song = state.current ?: return
    Row(
        modifier.height(56.dp).width(300.dp).clip(RoundedCornerShape(28.dp)).background(LocalLook.current.scheme?.surfaceContainerHighest ?: Color(0xFF1C1D22))
            .clickable(onClickLabel = "Mostrar el reproductor") { app.panelShown = true }.pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Cover(app.images, song.art, 96, Modifier.size(40.dp), shape = CircleShape)
        Column(Modifier.weight(1f)) {
            Text(song.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artistLine, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RoundButton(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.playing) "Pausa" else "Reproducir", { app.player?.togglePause() },
            size = 40.dp, iconSize = 20.dp, background = LocalLook.current.playBackground, tint = LocalLook.current.playIcon)
    }
}

/** A sentence for a moment at the bottom. */
@Composable
private fun BoxScope.Toast(app: AppState, bottom: androidx.compose.ui.unit.Dp = 28.dp) {
    val text = app.message ?: return
    LaunchedEffect(text) {
        delay(2_600)
        if (app.message == text) app.message = null
    }
    Box(
        // Material: its snackbar (inverse-surface).
        Modifier.align(Alignment.BottomCenter).padding(bottom = bottom).clip(RoundedCornerShape(if (LocalLook.current.scheme != null) 12.dp else 20.dp))
            .background(LocalLook.current.scheme?.inverseSurface ?: Color(0xFF2A2B31))
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Text(text, color = LocalLook.current.scheme?.inverseOnSurface ?: Color.White, fontSize = 14.sp)
    }
}

/**
 * Galaxy's window on Windows (Jorge's review of Windows 1.4.0, «Nueva distribución», as Galaxy on
 * the phone): Galaxy's black behind everything; the bar at the top, see-through and part of the
 * window (no line under it); the page; and the player all along the bottom. The full player takes
 * the whole window under the bar.
 */
@Composable
private fun GalaxyWindow(app: AppState, controls: WindowControls) {
    var fullTab by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize().background(GalaxyBlack)) {
        // Behind the bar at the top too: the full player's aurora, or the page's.
        val playing = LocalPlayerState.current.current
        if (app.fullPlayer && playing != null) FullPlayerAurora(app, playing) else PageGlowLayer(app)
        Column(Modifier.fillMaxSize()) {
            // One bar at the top (Windows list 3, point 12): Kalena's, also the window's caption.
            GalaxyTopBar(app, controls)
            if (app.session == null) {
                Box(Modifier.weight(1f).fillMaxWidth()) { LoginScreen(app); Toast(app) }
                return@Column
            }
            if (app.fullPlayer && LocalPlayerState.current.current != null) {
                Box(Modifier.weight(1f).fillMaxWidth()) { GalaxyFullPlayer(app, fullTab); Toast(app, bottom = PLAYER_BAR + 20.dp) }
                return@Column
            }
            if (!app.onUpdatesPage) UpdateInfoBar(app, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp))
            // The page goes down to the bottom, under the bar's glass; its lists leave room for it.
            Box(Modifier.weight(1f).fillMaxWidth()) {
                // The pages are drawn into [barHaze] too, so the bar's glass blurs them.
                val barHaze = androidx.compose.runtime.remember { dev.chrisbanes.haze.HazeState() }
                // Radio with a station on (Jorge, 13-nov, as the phone's): the bar goes, the page's
                // card has the controls; music of Jellyfin keeps it.
                val barHidden = app.route == Route.Radio && com.rubengb.kalena.desktop.data.Radio.isRadio(LocalPlayerState.current.current?.id)
                CompositionLocalProvider(LocalBottomInset provides if (barHidden) 24.dp else PLAYER_BAR + FLOATING_BAR_BOTTOM + 16.dp) {
                Box(Modifier.fillMaxSize().hazeSource(barHaze)) {
                when (val r = app.route) {
                    Route.Home -> GalaxyHome(app)
                    is Route.Library -> LibraryScreen(app, r.tab)
                    Route.Playlists -> PlaylistsScreen(app)
                    Route.Search -> SearchScreen(app)
                    // Ajustes as Windows' own (Jorge, 12-nov): the profile is its «Inicio», Actualizaciones a page of it.
                    Route.Settings, Route.Updates, Route.Profile -> SettingsWindow(app)
                    Route.Radio -> RadioScreen(app)
                    is Route.Album -> AlbumScreen(app, r.id)
                    is Route.Artist -> ArtistScreen(app, r.id, r.name)
                    is Route.Playlist -> PlaylistScreen(app, r.id, r.name)
                }
                }
                }
                Toast(app, bottom = if (barHidden) 28.dp else PLAYER_BAR + FLOATING_BAR_BOTTOM + 20.dp)
                CompositionLocalProvider(LocalBarHaze provides barHaze) {
                    // It slides down and fades (an AnimatedVisibility here would take the Column's scope).
                    val gone by androidx.compose.animation.core.animateFloatAsState(if (barHidden) 1f else 0f, tween(if (app.look.reduceMotion) 0 else 240))
                    if (gone < 1f) PlayerBar(
                        app, onLyrics = { fullTab = 0; app.fullPlayer = true }, onQueue = { fullTab = 1; app.fullPlayer = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .graphicsLayer { translationY = size.height * 1.2f * gone; alpha = 1f - gone }
                            .padding(start = FLOATING_BAR_SIDE, end = FLOATING_BAR_SIDE, bottom = FLOATING_BAR_BOTTOM),
                        floating = true,
                    )
                }
            }
        }
        // A cover or a photo shown big, over everything (the bars too).
        CoverZoom(app)
    }
}

/** Galaxy's black (the phone's), behind the whole window. */
val GalaxyBlack: Color
    @Composable @androidx.compose.runtime.ReadOnlyComposable
    get() = LocalLook.current.scheme?.surface ?: Color(0xFF0B0C0F)
