package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
 * Inicio and Buscar buttons, with the mini-player between them). It follows the content's real
 * vertical scroll (what a list actually moved, never the finger alone): moving through the
 * content folds it, going back unfolds it. When the finger lifts (and any fling ends) it settles
 * on the nearest state in the direction of travel. With «Reducir movimiento» it switches state
 * after a short scroll with a quick fade instead of following the gesture.
 */
@Stable
internal class TabBarCollapse(private val scope: CoroutineScope) {
    val progress = Animatable(0f)
    var distancePx = 1f
    var enabled = true
    var reduceMotion = false
    private var lastDelta = 0f
    private var accumulated = 0f

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            val dy = consumed.y
            if (!enabled || dy == 0f) return Offset.Zero
            if (reduceMotion) {
                accumulated = if ((accumulated < 0f) == (dy < 0f)) accumulated + dy else dy
                when {
                    accumulated < -distancePx / 3 -> animateTo(1f)
                    accumulated > distancePx / 3 -> animateTo(0f)
                }
            } else {
                lastDelta = dy
                // Same frame as the scroll (no dispatch delay): the bar moves with the content.
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    progress.snapTo((progress.value - dy / distancePx).coerceIn(0f, 1f))
                }
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (enabled && !reduceMotion) settle()
            return Velocity.Zero
        }
    }

    private fun settle() {
        val p = progress.value
        if (p <= 0f || p >= 1f) return
        // A little travel is enough to finish the gesture's direction; otherwise it springs back.
        val target = if (lastDelta < 0f) (if (p > 0.2f) 1f else 0f) else (if (p < 0.8f) 0f else 1f)
        animateTo(target)
    }

    private fun animateTo(target: Float) {
        if (progress.targetValue == target) return
        scope.launch {
            progress.animateTo(target, if (reduceMotion) tween(160, easing = KalenaMotion.Standard) else Spec)
        }
    }

    /** Back to the whole bar (new screen, offline…). */
    fun expand() {
        accumulated = 0f
        animateTo(0f)
    }

    companion object {
        /** Critically damped, quick: no bounce, continues smoothly from where the finger left it. */
        val Spec = spring<Float>(dampingRatio = 1f, stiffness = 500f)
    }
}

/**
 * Móvil's bottom area: the mini-player above the floating tab bar, folding into a single row
 * (Inicio on the left, Buscar on the right, the mini-player between them) as [collapse] moves.
 * At 0 it is exactly the usual layout.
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
    val collapsed by remember { derivedStateOf { collapse.progress.value >= 0.5f } }
    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                AnimatedVisibility(
                    visible = showMini,
                    enter = fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 80)) + scaleIn(KalenaMotion.enter(), initialScale = 0.92f),
                    exit = fadeOut(KalenaMotion.exit(140)) + scaleOut(KalenaMotion.exit(), targetScale = 0.96f),
                ) {
                    MiniPlayer(onExpand = onExpandPlayer, compact = shown)
                }
            },
            { FoldingBar(shown, collapsed, destination, navigator) },
            { SearchPill(shown, collapsed, destination, navigator) },
        ),
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { if (reduceMotion) alpha = abs(2f * collapse.progress.value - 1f) },
    ) { (miniMeasurables, barMeasurables, searchMeasurables), constraints ->
        val p = shown()
        val width = constraints.maxWidth
        val pill = PILL_SIZE.roundToPx()
        val gap = GAP.roundToPx()
        val barHeight = BAR_HEIGHT.roundToPx()
        val miniWidth = lerp(width, width - 2 * (pill + gap), p)
        val mini = miniMeasurables.firstOrNull()?.measure(Constraints(maxWidth = miniWidth))
        val bar = barMeasurables.first().measure(Constraints.fixed(width, barHeight))
        val search = searchMeasurables.first().measure(Constraints.fixed(pill, pill))
        val miniHeight = mini?.height ?: 0
        val row = max(pill, miniHeight)
        val expandedHeight = barHeight + if (miniHeight > 0) miniHeight + gap else 0
        val height = lerp(expandedHeight, row, p)
        layout(width, height) {
            mini?.let {
                // From above the bar to the middle of the collapsed row.
                val fromBottom = lerpF((barHeight + gap).toFloat(), (row - miniHeight) / 2f, p)
                it.place(lerp(0, pill + gap, p), (height - miniHeight - fromBottom).roundToInt())
            }
            // The bar's capsule is drawn bottom-left inside this box and shrinks into the Inicio button.
            bar.place(0, (height - barHeight - lerpF(0f, (row - pill) / 2f, p)).roundToInt())
            if (p > 0f) search.place(width - pill, height - pill - (row - pill) / 2)
        }
    }
}

/**
 * The tab bar's capsule: at 0 the usual bar; while folding it shrinks towards the left edge
 * (the tabs fade and are cut by the capsule) until it becomes the round Inicio button.
 */
@Composable
private fun FoldingBar(shown: () -> Float, collapsed: Boolean, destination: NavDestination?, navigator: AppNavigator) {
    val colors = Sonora.colors
    val homeSelected = destination?.hierarchy?.any { it.hasRoute(HomeRoute::class) } == true
    val homeTint by animateColorAsState(if (homeSelected) colors.accent else colors.textSecondary, label = "homePillTint")
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullWidth = constraints.maxWidth
        val fullHeight = constraints.maxHeight
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .layout { measurable, _ ->
                    val p = shown()
                    val pill = PILL_SIZE.roundToPx()
                    val w = lerp(fullWidth, pill, p)
                    val h = lerp(fullHeight, pill, p)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    layout(w, h) { placeable.place(0, 0) }
                }
                .liquidGlass(RoundedCornerShape(50), elevation = 18.dp)
                .clip(RoundedCornerShape(50))
                .then(
                    if (collapsed) {
                        Modifier
                            .selectable(selected = homeSelected, role = Role.Tab, onClick = { navigator.openTab(HomeRoute) })
                            .semantics { contentDescription = "Inicio" }
                    } else Modifier
                ),
        ) {
            if (!collapsed) {
                // The whole bar at its usual size, cut by the shrinking capsule.
                Row(
                    Modifier
                        .layout { measurable, c ->
                            val placeable = measurable.measure(Constraints.fixed(fullWidth, fullHeight))
                            layout(c.maxWidth, c.maxHeight) { placeable.place(0, (c.maxHeight - fullHeight) / 2) }
                        }
                        .graphicsLayer { alpha = (1f - shown() / 0.5f).coerceIn(0f, 1f) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TabBarItems(destination, navigator)
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = ((shown() - 0.35f) / 0.65f).coerceIn(0f, 1f) }
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (homeSelected) NavIcons.HomeFilled else NavIcons.Home, contentDescription = null, tint = homeTint, modifier = Modifier.size(28.dp))
            }
        }
    }
}

/** Round Buscar button on the right of the collapsed bar; it grows in as the bar folds. */
@Composable
private fun SearchPill(shown: () -> Float, collapsed: Boolean, destination: NavDestination?, navigator: AppNavigator) {
    val colors = Sonora.colors
    val selected = destination?.hierarchy?.any { it.hasRoute(SearchRoute::class) } == true
    val tint by animateColorAsState(if (selected) colors.accent else colors.textSecondary, label = "searchPillTint")
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val t = ((shown() - 0.3f) / 0.7f).coerceIn(0f, 1f)
                alpha = t
                val s = 0.7f + 0.3f * t
                scaleX = s
                scaleY = s
            }
            .liquidGlass(CircleShape, elevation = 18.dp)
            .clip(CircleShape)
            .then(
                if (collapsed) {
                    Modifier
                        .selectable(selected = selected, role = Role.Tab, onClick = { navigator.openTab(SearchRoute) })
                        .semantics { contentDescription = "Buscar" }
                } else Modifier.clearAndSetSemantics {}
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
    }
}

private fun lerp(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).roundToInt()
private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t
