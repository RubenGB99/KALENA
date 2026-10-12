package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import com.rubengb.kalena.ui.player.MiniPlayer
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.liquidGlass
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Size of the round Inicio / Buscar buttons of the collapsed bar. */
private val PILL_SIZE = 56.dp

/** Scroll distance over which the bar folds completely while following the finger. */
internal val COLLAPSE_DISTANCE = 80.dp

/** Space between the mini-player and the bar (and between the pieces of the collapsed row). */
private val GAP = 10.dp

/**
 * Móvil: how folded the floating tab bar is. [progress] goes from 0 (whole bar) to 1 (only the
 * Inicio and Buscar buttons, with the mini-player between them). Moving through the content
 * (what a list actually scrolled, never the finger alone) folds it, going back unfolds it: after
 * a short scroll in one direction it plays the change (option F of Jorge's «Barra inferior al
 * desplazar», 2.18.1: about half a second). With «Reducir movimiento» it switches with a quick
 * fade instead.
 */
@Stable
internal class TabBarCollapse(private val scope: CoroutineScope) {
    val progress = Animatable(0f)
    var distancePx = 1f
    var enabled = true
    var reduceMotion = false
    private var accumulated = 0f

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val dy = consumed.y
            if (!enabled || dy == 0f) return Offset.Zero
            accumulated = if ((accumulated < 0f) == (dy < 0f)) accumulated + dy else dy
            when {
                accumulated < -distancePx / 3 -> animateTo(1f)
                accumulated > distancePx / 3 -> animateTo(0f)
            }
            return Offset.Zero
        }
    }

    private fun animateTo(target: Float) {
        if (progress.targetValue == target) return
        scope.launch {
            // Linear in time: each step of the change has its own easing (see CollapsingTabBar).
            progress.animateTo(target, if (reduceMotion) tween(160, easing = KalenaMotion.Standard) else tween(CHANGE_MS, easing = LinearEasing))
        }
    }

    /** Back to the whole bar (new screen, offline…). */
    fun expand() {
        accumulated = 0f
        animateTo(0f)
    }

    companion object {
        /** The whole change (the three steps); in Jorge's canvas almost a second, here half. */
        const val CHANGE_MS = 520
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
            val p = collapse.progress.value
            if (reduceMotion) (if (p >= 0.5f) 1f else 0f) else p
        }
    }
    val hide: () -> Float = remember(shown) { { step(shown(), 0f, HIDE_END) } }
    val narrow: () -> Float = remember(shown) { { step(shown(), NARROW_START, NARROW_END) } }
    val reveal: () -> Float = remember(shown) { { step(shown(), REVEAL_START, 1f) } }
    val collapsed by remember { derivedStateOf { collapse.progress.value >= 0.5f } }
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
            { HomePill(reveal, collapsed, destination, navigator) },
            { SearchPill(reveal, collapsed, destination, navigator) },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { if (reduceMotion) alpha = abs(2f * collapse.progress.value - 1f) },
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

/** Round Inicio button on the left of the collapsed bar. */
@Composable
private fun HomePill(reveal: () -> Float, collapsed: Boolean, destination: NavDestination?, navigator: AppNavigator) {
    val selected = destination?.hierarchy?.any { it.hasRoute(HomeRoute::class) } == true
    RoundPill(reveal, collapsed, selected, "Inicio", onClick = { navigator.openTab(HomeRoute) }) { tint ->
        Icon(if (selected) NavIcons.HomeFilled else NavIcons.Home, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
    }
}

/** Round Buscar button on the right of the collapsed bar. */
@Composable
private fun SearchPill(reveal: () -> Float, collapsed: Boolean, destination: NavDestination?, navigator: AppNavigator) {
    val selected = destination?.hierarchy?.any { it.hasRoute(SearchRoute::class) } == true
    RoundPill(reveal, collapsed, selected, "Buscar", onClick = { navigator.openTab(SearchRoute) }) { tint ->
        Icon(Icons.Rounded.Search, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
    }
}

/** A round glass button that appears as it comes out from behind the mini-player ([reveal] 0 → 1). */
@Composable
private fun RoundPill(
    reveal: () -> Float,
    collapsed: Boolean,
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    icon: @Composable (androidx.compose.ui.graphics.Color) -> Unit,
) {
    val colors = Sonora.colors
    val tint by animateColorAsState(if (selected) colors.accent else colors.textSecondary, label = "pillTint")
    Box(
        Modifier
            .fillMaxSize()
            // Visible only as it comes out from behind the mini-player (never seen through it).
            .graphicsLayer { alpha = (reveal() / 0.35f).coerceIn(0f, 1f) }
            .liquidGlass(CircleShape, elevation = 18.dp)
            .clip(CircleShape)
            .then(
                if (collapsed) {
                    Modifier
                        .selectable(selected = selected, role = Role.Tab, onClick = onClick)
                        .semantics { contentDescription = label }
                } else Modifier.clearAndSetSemantics {}
            ),
        contentAlignment = Alignment.Center,
    ) {
        icon(tint)
    }
}

/** The three steps of the change, as parts of [progress] (they overlap a little, to flow). */
private const val HIDE_END = 0.4f
private const val NARROW_START = 0.3f
private const val NARROW_END = 0.75f
private const val REVEAL_START = 0.65f

private fun step(p: Float, from: Float, to: Float): Float = ((p - from) / (to - from)).coerceIn(0f, 1f)
private fun lerp(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).roundToInt()
private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t
