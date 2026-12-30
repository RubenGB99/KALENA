package com.rubengb.kalena.ui.navigation

import com.rubengb.kalena.ui.material.barCard
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.rubengb.kalena.ui.player.MiniPlayer
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.liquidGlass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/** Size of the round Inicio / Buscar buttons of the collapsed bar. */
private val PILL_SIZE = 56.dp

/** A list scrolling a third of this one way folds (or unfolds) the bar. */
internal val COLLAPSE_DISTANCE = 80.dp

/** Space between the mini-player and the bar (and between the pieces of the collapsed row). */
private val GAP = 10.dp

/**
 * Móvil: how folded the floating tab bar is. [progress] goes from 0 (whole bar) to 1 (only the
 * Inicio and Buscar buttons, with the mini-player between them). The finger only decides when
 * (Jorge's note of 16-oct, point 1, instead of following it as on 12-oct): once a list has
 * scrolled a little one way ([distancePx] / 3) the bar folds or unfolds by itself, unhurried
 * ([FOLD_MS], soft start and stop), whatever the speed of the scroll; never left half-way. With
 * «Reducir movimiento» it switches at once.
 */
@Stable
internal class TabBarCollapse(private val scope: CoroutineScope) {
    /** 0 = whole bar, 1 = folded. */
    val progress = androidx.compose.runtime.mutableFloatStateOf(0f)
    var distancePx = 1f
    var enabled = true
    var reduceMotion = false
    private var settling: Job? = null
    /** Where it is going (or is): 0 or 1. */
    private var target = 0f
    private var accumulated = 0f

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val dy = consumed.y
            if (!enabled || dy == 0f) return Offset.Zero
            // Down the list (content going up, dy < 0) folds; back up unfolds.
            accumulated = if ((accumulated < 0f) == (dy < 0f)) accumulated + dy else dy
            when {
                accumulated < -distancePx / 3 && target != 1f -> animateTo(1f)
                accumulated > distancePx / 3 && target != 0f -> animateTo(0f)
            }
            return Offset.Zero
        }
    }

    private fun animateTo(to: Float) {
        target = to
        settling?.cancel()
        if (reduceMotion) {
            progress.floatValue = to
            return
        }
        settling = scope.launch {
            androidx.compose.animation.core.animate(
                progress.floatValue,
                to,
                animationSpec = androidx.compose.animation.core.tween(FOLD_MS, easing = androidx.compose.animation.core.CubicBezierEasing(0.45f, 0f, 0.2f, 1f)),
            ) { value, _ -> progress.floatValue = value.coerceIn(0f, 1f) }
        }
    }

    /** Back to the whole bar (new screen, offline…). */
    fun expand() {
        accumulated = 0f
        animateTo(0f)
    }
}

/**
 * Móvil's bottom area: the mini-player above the floating tab bar, folding into a single row
 * (Inicio on the left, Buscar on the right, the mini-player between them) as [collapse] moves.
 * At 0 it is exactly the usual layout. Option F (2.18.1), in three steps that never overlap
 * anything see-through: the tab bar goes up and hides behind the mini-player, the mini-player
 * comes down to its place and narrows (its «next» button and progress line go away), and
 * Inicio and Buscar come out from behind it to the sides. Unfolding is the same, backwards.
 */
@Composable
internal fun CollapsingTabBar(
    collapse: TabBarCollapse,
    showMini: Boolean,
    destination: NavDestination?,
    navigator: AppNavigator,
    onExpandPlayer: () -> Unit,
) {
    val reduceMotion = Sonora.visual.reduceMotion
    // With «Reducir movimiento» the pieces don't travel: the layout swaps half-way through a fade.
    val shown: () -> Float = remember(collapse, reduceMotion) {
        {
            val p = collapse.progress.floatValue
            if (reduceMotion) (if (p >= 0.5f) 1f else 0f) else p
        }
    }
    val hide: () -> Float = remember(shown) { { step(shown(), 0f, HIDE_END) } }
    val narrow: () -> Float = remember(shown) { { step(shown(), NARROW_START, NARROW_END) } }
    val reveal: () -> Float = remember(shown) { { step(shown(), REVEAL_START, 1f) } }
    val collapsed by remember { derivedStateOf { collapse.progress.floatValue >= 0.5f } }
    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                AnimatedVisibility(
                    visible = showMini,
                    enter = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                    exit = fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                ) {
                    MiniPlayer(onExpand = onExpandPlayer, compact = narrow)
                }
            },
            { HidingBar(hide, collapsed, destination, navigator) },
            { SectionPill(reveal, collapsed, destination, navigator) },
            { PlayPausePill(reveal, collapsed) },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) { (miniMeasurables, barMeasurables, homeMeasurables, searchMeasurables), constraints ->
        val a = KalenaMotion.Standard.transform(hide())
        val b = KalenaMotion.Standard.transform(narrow())
        val c = KalenaMotion.Decelerate.transform(reveal())
        val width = constraints.maxWidth
        val pill = PILL_SIZE.roundToPx()
        val gap = GAP.roundToPx()
        val barHeight = BAR_HEIGHT.roundToPx()
        val miniWidth = lerp(width, width - 2 * (pill + gap), b)
        val mini = miniMeasurables.firstOrNull()?.measure(Constraints(maxWidth = miniWidth))
        val bar = barMeasurables.first().measure(Constraints.fixed(width, barHeight))
        val home = homeMeasurables.first().measure(Constraints.fixed(pill, pill))
        val search = searchMeasurables.first().measure(Constraints.fixed(pill, pill))
        val miniHeight = mini?.height ?: 0
        val row = max(pill, miniHeight)
        val expandedHeight = barHeight + if (miniHeight > 0) miniHeight + gap else 0
        val height = lerp(expandedHeight, row, b)
        layout(width, height) {
            // Drawn first, so they pass behind the mini-player.
            // 1. The bar goes up behind the mini-player (to where it sits) and fades there.
            val barLift = if (mini != null) (barHeight + gap) * a else barHeight * 0.5f * a
            if (a < 1f) bar.place(0, (height - barHeight - barLift).roundToInt())
            // 3. Inicio and Buscar come out from behind the mini-player, to the sides.
            if (c > 0f) {
                val middle = (width - pill) / 2
                val y = height - pill - (row - pill) / 2
                home.place(lerp(middle, 0, c), y)
                search.place(lerp(middle, width - pill, c), y)
            }
            // 2. The mini-player comes down from above the bar to the middle of the row, narrowing.
            mini?.let {
                val fromBottom = lerpF((barHeight + gap).toFloat(), (row - miniHeight) / 2f, b)
                it.place((width - it.width) / 2, (height - miniHeight - fromBottom).roundToInt())
            }
        }
    }
}

/** The usual tab bar; while it goes up behind the mini-player it fades ([hide] 0 → 1). */
@Composable
private fun HidingBar(hide: () -> Float, collapsed: Boolean, destination: NavDestination?, navigator: AppNavigator) {
    Row(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - KalenaMotion.Standard.transform(hide()) }
            .liquidGlass(RoundedCornerShape(50), elevation = 18.dp)
            .then(if (collapsed) Modifier.clearAndSetSemantics {} else Modifier)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!collapsed) TabBarItems(destination, navigator)
    }
}

/**
 * Left of the collapsed bar: the section you are in (Inicio, Playlists, Biblioteca…), with its
 * icon (Jorge's note of 20-oct, point 5). A touch goes back to its start, up to its top, and
 * unfolds the bar.
 */
@Composable
internal fun SectionPill(reveal: () -> Float, collapsed: Boolean, destination: NavDestination?, navigator: AppNavigator) {
    val topLevels = rememberTopLevels()
    val tabRoute = navigator.currentTabRoute()
    // «Interactivo» (Jorge's list of 8-nov): always the section chosen in Ajustes, a touch takes there.
    val fixed = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.compactLeft
        ?.let { s -> topLevels.firstOrNull { it.route::class == tabFor(s).route::class } }
    val section = fixed
        ?: topLevels.firstOrNull { item -> item.openPage == null && destination?.hierarchy?.any { item.matches(it) } == true }
        ?: topLevels.firstOrNull { item -> item.openPage == null && tabRoute != null && item.route::class == tabRoute::class }
        ?: topLevels.firstOrNull { it.openPage == null }
        ?: return
    // Jorge, 10-nov (as in Material): «La página en la que estás» only shows where you are — a touch
    // does nothing, not even the press (it used to unfold the bar); «Interactivo» takes to its section.
    RoundPill(reveal, collapsed, selected = true, section.label, onClick = if (fixed == null) null else ({
        navigator.openTab(section.route)
        ScrollToTop.request()
    })) { tint ->
        // Material: its own symbol, as in its bar (3.3.3).
        val sym = if (Sonora.visual.material) materialSymbolOf(section) else null
        if (sym != null) com.rubengb.kalena.ui.material.MSym(sym, size = 28.dp, fill = true, weight = 500, tint = tint)
        else Icon(section.selectedIcon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
    }
}

/**
 * Right of the collapsed bar: play / pause, round and white as the mini-player's was (it has
 * none folded, so there is only one); grey and still with nothing loaded (point 5).
 */
@Composable
private fun PlayPausePill(reveal: () -> Float, collapsed: Boolean) {
    val container = LocalAppContainer.current
    val state = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val enabled = state.current != null
    val colors = Sonora.colors
    // Galaxy (Jorge's note of 22-oct, G8): no white circle; glass as the section's button, icon white.
    val galaxy = Sonora.visual.galaxy
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (reveal() / 0.35f).coerceIn(0f, 1f) }
            .then(if (galaxy) Modifier.liquidGlass(CircleShape, elevation = 18.dp) else Modifier)
            .clip(CircleShape)
            .then(if (galaxy) Modifier else Modifier.background(if (enabled) colors.textPrimary else colors.textSecondary.copy(alpha = 0.35f)))
            .then(
                if (collapsed) {
                    Modifier.clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClickLabel = if (state.isPlaying) "Pausar" else "Reproducir",
                        onClick = container.player::togglePlayPause,
                    )
                } else Modifier.clearAndSetSemantics {}
            ),
        contentAlignment = Alignment.Center,
    ) {
        com.rubengb.kalena.ui.components.PlayPauseIcon(
            isPlaying = state.isPlaying,
            tint = if (galaxy) colors.textPrimary.copy(alpha = if (enabled) 1f else 0.4f) else colors.background.copy(alpha = if (enabled) 1f else 0.6f),
            modifier = Modifier.size(30.dp).semantics { contentDescription = if (state.isPlaying) "Pausar" else "Reproducir" },
        )
    }
}

/** Screens with a list go up to its top when asked (the section's button of the collapsed bar). */
object ScrollToTop {
    private val _requests = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val requests: kotlinx.coroutines.flow.SharedFlow<Unit> = _requests

    fun request() {
        _requests.tryEmit(Unit)
    }
}

/** Takes [scrollToTop] up to the top on every [ScrollToTop.request] while this screen shows. */
@Composable
fun ScrollToTopOnRequest(scrollToTop: suspend () -> Unit) {
    val latest by androidx.compose.runtime.rememberUpdatedState(scrollToTop)
    androidx.compose.runtime.LaunchedEffect(Unit) {
        ScrollToTop.requests.collect { runCatching { latest() } }
    }
}

/** A round glass button that appears as it comes out from behind the mini-player ([reveal] 0 → 1). */
@Composable
internal fun RoundPill(
    reveal: () -> Float,
    collapsed: Boolean,
    selected: Boolean,
    label: String,
    /** Null: it only shows (no touch, no press). */
    onClick: (() -> Unit)?,
    icon: @Composable (androidx.compose.ui.graphics.Color) -> Unit,
) {
    val colors = Sonora.colors
    val tint by animateColorAsState(
        when {
            Sonora.visual.material -> androidx.compose.material3.MaterialTheme.colorScheme.primary
            selected -> colors.accent
            else -> colors.textSecondary
        },
        label = "pillTint",
    )
    Box(
        Modifier
            .fillMaxSize()
            // Visible only as it comes out from behind the mini-player (never seen through it).
            .graphicsLayer { alpha = (reveal() / 0.35f).coerceIn(0f, 1f) }
            .then(if (Sonora.visual.material) Modifier.barCard(androidx.compose.foundation.shape.RoundedCornerShape(com.rubengb.kalena.ui.material.BarCard.foldedCorner)) else Modifier.liquidGlass(CircleShape, elevation = 18.dp).clip(CircleShape))
            .then(
                if (collapsed && onClick != null) {
                    Modifier
                        .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                        .semantics { contentDescription = label }
                } else if (collapsed) Modifier.semantics { contentDescription = label }
                else Modifier.clearAndSetSemantics {}
            ),
        contentAlignment = Alignment.Center,
    ) {
        icon(tint)
    }
}

/** The three steps of the change, as parts of [progress] (they overlap a little, to flow). */
// All the pieces move at once and arrive together (point 1); the bar is gone a little before the
// end and Inicio and Buscar start a little after the beginning, so nothing see-through overlaps.
private const val HIDE_END = 0.7f
private const val NARROW_START = 0f
private const val NARROW_END = 1f
private const val REVEAL_START = 0.3f
/** How long the bar takes to fold or unfold: a bit more than half a second. */
private const val FOLD_MS = 560

private fun step(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)
private fun lerp(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).roundToInt()
private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * Galaxy's bottom (Jorge, 30-dic, bars option C): one glass card, what plays on top (its cover, title and
 * artists, ⏮ ⏯ ⏭) and the tabs with their names under it, the profile at the end. Nothing playing: only the
 * tabs. «Compactar barras al desplazar» ([collapse]): going down the list the tabs fold away and the card is
 * only what plays, the page's icon on its left; a touch on it, or going back up, brings the tabs again.
 */
@Composable
internal fun GalaxyDock(
    collapse: TabBarCollapse,
    showMini: Boolean,
    destination: NavDestination?,
    navigator: AppNavigator,
    onExpandPlayer: () -> Unit,
) {
    val folded by remember { derivedStateOf { collapse.progress.floatValue >= 0.5f } }
    val tabsShown = !showMini || !folded
    val reduceMotion = Sonora.visual.reduceMotion
    val shape = RoundedCornerShape(30.dp)
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth()
            .then(if (reduceMotion) Modifier else Modifier.animateContentSize(androidx.compose.animation.core.tween(320, easing = KalenaMotion.Standard)))
            .liquidGlass(shape, elevation = 18.dp).clip(shape),
    ) {
        AnimatedVisibility(
            visible = showMini,
            enter = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + androidx.compose.animation.expandVertically(KalenaMotion.enter()),
            exit = fadeOut(KalenaMotion.exit(140)) + androidx.compose.animation.shrinkVertically(KalenaMotion.exit()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Folded: the page's icon on the left; a touch unfolds the tabs.
                AnimatedVisibility(
                    visible = folded,
                    enter = fadeIn(tween(200)) + androidx.compose.animation.expandHorizontally(),
                    exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkHorizontally(),
                ) {
                    val section = rememberTopLevels().firstOrNull { item -> item.openPage == null && destination?.hierarchy?.any { item.matches(it) } == true }
                    Box(
                        Modifier.padding(start = 8.dp).size(46.dp).clip(CircleShape).background(Sonora.colors.textPrimary.copy(alpha = 0.1f))
                            .clickable(role = Role.Button, onClickLabel = "Mostrar las pestañas") { collapse.expand() }
                            .semantics { contentDescription = "Mostrar las pestañas" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon((section?.selectedIcon ?: section?.icon) ?: androidx.compose.material.icons.Icons.Rounded.Menu, contentDescription = null, tint = Sonora.colors.accent, modifier = Modifier.size(24.dp))
                    }
                }
                Box(Modifier.weight(1f)) { MiniPlayer(onExpand = onExpandPlayer, bare = true) }
            }
        }
        AnimatedVisibility(
            visible = tabsShown,
            enter = fadeIn(tween(220, 60)) + androidx.compose.animation.expandVertically(tween(320, easing = KalenaMotion.Standard)),
            exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkVertically(tween(320, easing = KalenaMotion.Standard)),
        ) {
            androidx.compose.foundation.layout.Column {
                if (showMini) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Sonora.colors.textPrimary.copy(alpha = 0.1f))
                FloatingTabBar(destination, navigator, bare = true)
            }
        }
    }
}
