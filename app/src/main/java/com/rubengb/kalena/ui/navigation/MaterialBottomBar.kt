package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.rubengb.kalena.ui.material.GlassKind
import com.rubengb.kalena.ui.material.MaterialMiniPlayer
import com.rubengb.kalena.ui.material.MaterialSprings
import com.rubengb.kalena.ui.material.materialGlass
import kotlin.math.roundToInt

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/** Room the bottom area takes over the lists (the prototype's screens end 184 above the bottom). */
internal val MATERIAL_BOTTOM_SPACE = 184.dp

/**
 * Style Material's bottom on the phone, exactly the prototype's `#nav`, `#mini` and `#nav-profile`
 * and its `paintNav`, every size a straight line between the whole and the folded bar on [fold]:
 *
 * - The bar: 72 high and 16 from each side, 12 above the bottom, round (36), padding 8; its tabs
 *   share it equally.
 * - The mini-player: 64 high, 12 from each side, 8 above the bar.
 * - Folded with music: the bar becomes the button of the tab you are on, 56 round, 12 from the
 *   left (the other tabs close up and fade 2.5 × as fast); your photo comes in on the right, 56
 *   round, 12 from the edge (from 35 % of the way, growing from 70 %) — not on Perfil itself; the
 *   mini-player drops between them, 8 from each, to the bottom row, 56 high.
 * - Folded with nothing playing: the bar only shrinks to its icons, at most 312 wide, 60 high,
 *   centred.
 *
 * The mini-player comes in rising 20 and fading in on the spatial spring (`updateMini`).
 */
@Composable
internal fun MaterialBottomArea(
    fold: MaterialNavFold,
    showMini: Boolean,
    destination: NavDestination?,
    navigator: AppNavigator,
    onExpandPlayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bar = rememberBarPages()
    fun selected(item: TopLevel) = destination?.hierarchy?.any { item.matches(it) } == true
    // The same pages as Galaxy (Jorge, 3-nov): 1–4 and 5–8; swiping the bar sideways changes
    // page, the page with the screen you are on comes by itself, and Perfil stays at the end.
    val pages = bar.pages
    val here = pages.indexOfFirst { p -> p.any(::selected) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val slide = remember { Animatable(0f) }
    LaunchedEffect(here) { if (here >= 0 && here != page) { slide.snapTo(if (here > page) 1f else -1f); page = here; slide.animateTo(0f, MaterialSprings.spatial()) } }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun turn(to: Int) {
        if (to !in pages.indices || to == page) return
        scope.launch { slide.snapTo(if (to > page) 1f else -1f); page = to; slide.animateTo(0f, MaterialSprings.spatial()) }
    }
    // Folded with music, the bar keeps only the tab of the screen you are on.
    val shownPage = (if (showMini && fold.progress.value > 0f && here >= 0) here else page).coerceIn(0, pages.lastIndex)
    val pageTabs = pages[shownPage]
    val tabs = pageTabs + bar.profile
    val current = tabs.indexOfFirst(::selected).coerceAtLeast(0)
    val onProfile = tabs.getOrNull(current)?.isProfile == true
    val c: () -> Float = { fold.progress.value.coerceIn(0f, 1f) }

    // The mini-player's entrance (spatial spring): opacity t × 1.6, from 20 lower.
    val miniIn = remember { Animatable(if (showMini) 1f else 0f) }
    var miniComposed by remember { mutableStateOf(showMini) }
    LaunchedEffect(showMini) {
        if (showMini) { miniComposed = true; miniIn.animateTo(1f, MaterialSprings.spatial()) }
        else { miniIn.animateTo(0f, MaterialSprings.spatial()); miniComposed = false }
    }

    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                // The bar.
                Row(
                    Modifier
                        .fillMaxSize()
                        .materialGlass(RoundedCornerShape(50), GlassKind.BAR)
                        .then(
                            if (pages.size > 1 && !(showMini && fold.progress.value > 0f)) Modifier.pointerInput(pages.size, page) {
                                var dx = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dx = 0f },
                                    onDragEnd = { if (kotlin.math.abs(dx) > 48.dp.toPx()) turn(if (dx < 0) page + 1 else page - 1) },
                                ) { change, amount -> change.consume(); dx += amount }
                            } else Modifier,
                        )
                        // Padding 8, going to nothing as it folds into one button (with music).
                        .padding(horizontal = if (showMini) (8f * (1f - c())).dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Each tab's share: the current one keeps 1, the others go to nothing (folded with music).
                    tabs.forEachIndexed { i, item ->
                        val isCur = i == current
                        val folding = showMini
                        val share = if (folding && !isCur) lerp(1f, 0.0001f, c()) else 1f
                        val inPage = !item.isProfile
                        MaterialTabItem(
                            item, selected(item), navigator,
                            Modifier
                                .weight(share)
                                .graphicsLayer {
                                    val fade = if (folding && !isCur) (1f - c() * 2.5f).coerceIn(0f, 1f) else 1f
                                    // A new page comes in from its side.
                                    val s = if (inPage) slide.value else 0f
                                    alpha = fade * (1f - kotlin.math.abs(s)).coerceIn(0f, 1f)
                                    translationX = s * 24.dp.toPx()
                                    clip = true
                                },
                            fold = c,
                        )
                    }
                }
            },
            {
                // Your photo, right of the folded bar.
                if (showMini && !onProfile) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .materialGlass(CircleShape, GlassKind.BAR)
                            .selectable(selected = false, role = Role.Tab, onClick = { navigator.openProfile() })
                            .semantics { contentDescription = "Perfil" },
                        contentAlignment = Alignment.Center,
                    ) { com.rubengb.kalena.ui.profile.UserAvatar(size = 30.dp, decorative = true) }
                }
            },
            {
                if (miniComposed) MaterialMiniPlayer(onExpand = onExpandPlayer, modifier = Modifier.fillMaxSize(), fold = { if (showMini) c() else 0f })
            },
        ),
        modifier = modifier,
    ) { (barM, profileM, miniM), constraints ->
        val W = constraints.maxWidth.toFloat()
        val cc = c()
        val d = density
        fun px(v: Float) = v * d
        val hasMini = showMini
        val m = miniIn.value
        val bottom: Float
        // Bar rect.
        val navW: Float; val navH: Float; val navX: Float
        if (hasMini) {
            navW = lerp(W - px(32f), px(56f), cc); navH = lerp(px(72f), px(56f), cc); navX = lerp(px(16f), px(12f), cc)
        } else {
            navW = lerp(W - px(32f), minOf(W - px(32f), px(312f)), cc); navH = lerp(px(72f), px(60f), cc); navX = (W - navW) / 2f
        }
        val navP = barM.first().measure(Constraints.fixed(navW.roundToInt(), navH.roundToInt()))
        // Mini rect.
        val side = px(12f + 56f + 8f)
        val showP = hasMini && !onProfile
        val miniL = if (hasMini) lerp(px(12f), side, cc) else px(12f)
        val miniR = if (hasMini) lerp(px(12f), if (showP) side else px(12f), cc) else px(12f)
        val miniH = if (hasMini) lerp(px(64f), px(56f), cc) else px(64f)
        val miniB = if (hasMini) lerp(px(12f + 72f + 8f), px(12f), cc) else px(12f) + navH + px(8f)
        val miniP = miniM.firstOrNull()?.measure(Constraints.fixed((W - miniL - miniR).roundToInt().coerceAtLeast(0), miniH.roundToInt()))
        val profP = profileM.firstOrNull()?.measure(Constraints.fixed(px(56f).roundToInt(), px(56f).roundToInt()))
        bottom = px(12f)
        val height = (px(12f + 72f + 8f + 64f)).roundToInt()
        layout(constraints.maxWidth, height) {
            navP.placeWithLayer(navX.roundToInt(), (height - bottom - navH).roundToInt()) {}
            profP?.let {
                val pv = if (showP) ((cc - 0.35f) / 0.65f).coerceIn(0f, 1f) else 0f
                it.placeWithLayer((W - px(12f) - it.width).roundToInt(), (height - bottom - it.height).roundToInt()) {
                    alpha = pv; scaleX = lerp(0.7f, 1f, pv); scaleY = lerp(0.7f, 1f, pv)
                }
            }
            miniP?.placeWithLayer(miniL.roundToInt(), (height - miniB - miniH).roundToInt()) {
                alpha = (m * 1.6f).coerceIn(0f, 1f)
                translationY = (1f - m) * px(20f)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }
        }
    }
}
