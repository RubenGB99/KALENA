package com.rubengb.kalena.ui.car

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Phonelink
import androidx.compose.material.icons.rounded.PhonelinkOff
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.CarHomeRoute
import com.rubengb.kalena.ui.navigation.CarNowPlayingRoute
import com.rubengb.kalena.ui.navigation.CarRecentRoute
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.CarLibraryRoute
import com.rubengb.kalena.ui.navigation.RadioRoute
import com.rubengb.kalena.ui.player.MINI_PLAYER_HEIGHT
import com.rubengb.kalena.ui.player.MiniPlayer
import com.rubengb.kalena.ui.theme.GalaxyBlack
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch

/**
 * Coche (3.6.30, Jorge, 4-dic): Android Auto's layout with Galaxy's look. On the left, a bar of
 * big icons — Sonando, Playlists, Radio, Recientes — and, at its foot, Kalena Connect (on or off,
 * only for the car) and the profile; on the right, the screen chosen. Out of Sonando, the
 * mini-player is at the bottom (a touch takes you to Sonando). Galaxy: the deep black and
 * see-through pills; Kalena: its own colours.
 */
@Composable
fun CarShell(
    navigator: AppNavigator,
    onNowPlaying: Boolean,
    onProfile: Boolean,
    /** The tab under the page shown (Sonando, Playlists, Radio or Recientes), if any. */
    tabRoute: Any?,
    miniVisible: Boolean,
    offlineChip: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    val galaxy = Sonora.visual.galaxy
    val background = if (galaxy) GalaxyBlack else Sonora.colors.background
    // A page opened from a tab (a playlist, an album) keeps its tab lit.
    var lastTab by remember { mutableStateOf<Any>(CarHomeRoute) }
    LaunchedEffect(tabRoute) { if (tabRoute != null) lastTab = tabRoute }
    val navBottom = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    // The background first, under the system bars' sides too (a notch or side buttons).
    Row(Modifier.fillMaxSize().background(background).then(modifier)) {
        CarRail(navigator, tabRoute = if (onProfile) null else tabRoute ?: lastTab, onProfile = onProfile)
        // Clipped: Sonando's glows never spill over the side bar.
        Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
            val mini = miniVisible && !onNowPlaying
            val bottom = if (mini) MINI_PLAYER_HEIGHT + MINI_MARGIN * 2 else 0.dp
            content(PaddingValues(bottom = bottom + navBottom))
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = MINI_MARGIN, end = MINI_MARGIN, bottom = MINI_MARGIN),
            ) {
                offlineChip(Modifier.align(Alignment.CenterHorizontally).padding(bottom = 8.dp))
                androidx.compose.animation.AnimatedVisibility(
                    visible = mini,
                    enter = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                    exit = fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                ) {
                    MiniPlayer(onExpand = { navigator.openTab(CarNowPlayingRoute) })
                }
            }
        }
    }
}

@Composable
private fun CarRail(navigator: AppNavigator, tabRoute: Any?, onProfile: Boolean) {
    val container = LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val galaxy = Sonora.visual.galaxy
    // A phone across (≈ 360 dp left between the bars): the icons alone, smaller (measured in the
    // review: with their names, Connect and Perfil fell off the bottom). It scrolls if still short.
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 520
    Column(
        Modifier
            .width(if (compact) RAIL_WIDTH_COMPACT else RAIL_WIDTH)
            .fillMaxHeight()
            .background(if (galaxy) Color.White.copy(alpha = 0.04f) else Sonora.colors.backgroundElevated)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
            .then(if (compact) Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()) else Modifier)
            .padding(vertical = if (compact) 8.dp else 12.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp),
    ) {
        RailItem(Icons.Rounded.PlayCircle, "Sonando", tabRoute == CarNowPlayingRoute, compact = compact) { navigator.openTab(CarNowPlayingRoute) }
        RailItem(Icons.AutoMirrored.Rounded.QueueMusic, "Playlists", tabRoute == CarHomeRoute, compact = compact) { navigator.openTab(CarHomeRoute) }
        RailItem(Icons.Rounded.LibraryMusic, "Biblioteca", tabRoute == CarLibraryRoute, compact = compact) { navigator.openTab(CarLibraryRoute) }
        RailItem(Icons.Rounded.Radio, "Radio", tabRoute == RadioRoute, compact = compact) { navigator.openTab(RadioRoute) }
        RailItem(Icons.Rounded.History, "Recientes", tabRoute == CarRecentRoute, compact = compact) { navigator.openTab(CarRecentRoute) }
        Spacer(if (compact) Modifier.height(8.dp) else Modifier.weight(1f))
        // Kalena Connect, only for the car: off, this device is out of it altogether.
        val on = settings.carConnect
        RailItem(
            if (on) Icons.Rounded.Phonelink else Icons.Rounded.PhonelinkOff,
            "Connect",
            selected = false,
            state = if (on) "Activado" else "Desactivado",
            dimmed = !on,
            compact = compact,
        ) { scope.launch { container.settings.update { it.copy(carConnect = !it.carConnect) } } }
        RailItem(null, "Perfil", onProfile, compact = compact) {
            // Profile is a page over the tab: again, back to the tab.
            if (onProfile) navigator.back() else navigator.openProfile()
        }
    }
}

/** One of the bar's buttons: a big icon with its name under it, the chosen one on a pill. */
@Composable
private fun RailItem(
    icon: ImageVector?,
    label: String,
    selected: Boolean,
    state: String? = null,
    dimmed: Boolean = false,
    /** A phone across: the icon alone, smaller (its name still read aloud by TalkBack). */
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = Sonora.colors
    val galaxy = Sonora.visual.galaxy
    val pill by animateColorAsState(
        when {
            !selected -> Color.Transparent
            galaxy -> Color.White.copy(alpha = 0.12f)
            else -> colors.accent.copy(alpha = 0.18f)
        },
        label = "carRailPill",
    )
    val tint = when {
        dimmed -> colors.textSecondary
        selected && !galaxy -> colors.accent
        else -> colors.textPrimary
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RAIL_PILL_RADIUS))
            .background(pill)
            .clickable(role = if (state != null) Role.Switch else Role.Tab, onClick = onClick)
            .semantics(mergeDescendants = true) {
                this.selected = selected
                if (state != null) stateDescription = state
                contentDescription = label
            }
            .padding(vertical = if (compact) 11.dp else 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val iconSize = if (compact) RAIL_ICON_COMPACT else RAIL_ICON
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
        } else {
            com.rubengb.kalena.ui.profile.UserAvatar(size = iconSize, decorative = true)
        }
        if (compact) return@Column
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = tint, textAlign = TextAlign.Center, maxLines = 1)
        if (state != null) {
            Text(state, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

private val RAIL_WIDTH = 112.dp
private val RAIL_WIDTH_COMPACT = 84.dp
private val RAIL_ICON = 40.dp
private val RAIL_ICON_COMPACT = 30.dp
private val RAIL_PILL_RADIUS = 24.dp
private val MINI_MARGIN = 16.dp
