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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.rubengb.kalena.ui.material.GlassKind
import com.rubengb.kalena.ui.material.MaterialMiniPlayer
import com.rubengb.kalena.ui.material.MaterialSprings
import com.rubengb.kalena.ui.material.materialGlass
import kotlin.math.roundToInt

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * Jorge's list of 8-nov: the bar as high as Galaxy's (64, it was 72) and, as Galaxy's, longer —
 * 8 from each side of the phone instead of 16 (the mini-player and the folded buttons too).
 */
private const val BAR_H = 64f
private const val BAR_SIDE = 8f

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
    /** How open the player on the side is (0 … 1), and the room it takes (Rubén's video of 13-nov, 20:21). */
    side: () -> Float = { 0f },
    room: androidx.compose.ui.unit.Dp = 0.dp,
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
    // Folded with music, the bar keeps only the tab of the screen you are on — or, «interactivo»
    // (Jorge's list of 8-nov), the section chosen in Ajustes, wherever you are.
    val fixedLeft = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.compactLeft
    val folding = showMini && fold.progress.value > 0f
    val fixedPage = if (fixedLeft != null) pages.indexOfFirst { p -> p.any { it.route::class == tabFor(fixedLeft).route::class } } else -1
    val shownPage = (if (folding && fixedPage >= 0) fixedPage else if (folding && here >= 0) here else page).coerceIn(0, pages.lastIndex)
    val pageTabs = pages[shownPage]
    val tabs = pageTabs + bar.profile
    val current = (if (folding && fixedPage >= 0) tabs.indexOfFirst { it.route::class == tabFor(fixedLeft!!).route::class } else tabs.indexOfFirst(::selected)).coerceAtLeast(0)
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
            navW = lerp(W - px(2 * BAR_SIDE), px(56f), cc); navH = lerp(px(BAR_H), px(56f), cc); navX = lerp(px(BAR_SIDE), px(BAR_SIDE), cc)
        } else {
            navW = lerp(W - px(2 * BAR_SIDE), minOf(W - px(2 * BAR_SIDE), px(312f)), cc); navH = lerp(px(BAR_H), px(56f), cc); navX = (W - navW) / 2f
        }
        val navP = barM.first().measure(Constraints.fixed(navW.roundToInt(), navH.roundToInt()))
        // Mini rect.
        val side = px(BAR_SIDE + 56f + 8f)
        val showP = hasMini && !onProfile
        val miniL = if (hasMini) lerp(px(BAR_SIDE), side, cc) else px(BAR_SIDE)
        val miniR = if (hasMini) lerp(px(BAR_SIDE), if (showP) side else px(BAR_SIDE), cc) else px(BAR_SIDE)
        val miniH = if (hasMini) lerp(px(64f), px(56f), cc) else px(64f)
        val miniB = if (hasMini) lerp(px(12f + BAR_H + 8f), px(12f), cc) else px(12f) + navH + px(8f)
        val miniP = miniM.firstOrNull()?.measure(Constraints.fixed((W - miniL - miniR).roundToInt().coerceAtLeast(0), miniH.roundToInt()))
        val profP = profileM.firstOrNull()?.measure(Constraints.fixed(px(56f).roundToInt(), px(56f).roundToInt()))
        bottom = px(12f)
        val height = (px(12f + BAR_H + 8f + 64f)).roundToInt()
        layout(constraints.maxWidth, height) {
            navP.placeWithLayer(navX.roundToInt(), (height - bottom - navH).roundToInt()) {}
            profP?.let {
                val pv = if (showP) ((cc - 0.35f) / 0.65f).coerceIn(0f, 1f) else 0f
                it.placeWithLayer((W - px(BAR_SIDE) - it.width).roundToInt(), (height - bottom - it.height).roundToInt()) {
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

/**
 * Style Material on the tablet, the prototype's bottom row (`layoutBar`, `updateBar`, Jorge 4-nov:
 * «haz la distribución»): the floating bar (560 wide, 72 high; folding while you scroll down to
 * 340 × 60, the labels going) and, 12 to its right, the mini-player (420 × 64), centred together
 * in the room left of the side panel. With the player open on the side the mini goes (it fades
 * and the bar recentres on the spatial spring) and the room narrows with the panel (the width
 * it is given).
 * The bar's pages are the same as everywhere (1–4, 5–8, swiping sideways).
 */
@Composable
internal fun MaterialTabletBottom(
    fold: MaterialNavFold,
    showMini: Boolean,
    sideOpen: Boolean,
    destination: NavDestination?,
    navigator: AppNavigator,
    onExpandPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    /** How open the player on the side is (0 … 1), and the room it takes (Rubén's video of 13-nov, 20:21). */
    side: () -> Float = { 0f },
    room: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val bar = rememberBarPages()
    fun selected(item: TopLevel) = destination?.hierarchy?.any { item.matches(it) } == true
    val pages = bar.pages
    val here = pages.indexOfFirst { p -> p.any(::selected) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val slide = remember { Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(here) { if (here >= 0 && here != page) { slide.snapTo(if (here > page) 1f else -1f); page = here; slide.animateTo(0f, MaterialSprings.spatial()) } }
    fun turn(to: Int) {
        if (to !in pages.indices || to == page) return
        scope.launch { slide.snapTo(if (to > page) 1f else -1f); page = to; slide.animateTo(0f, MaterialSprings.spatial()) }
    }
    val tabs = pages[page.coerceIn(0, pages.lastIndex)] + bar.profile
    val c: () -> Float = { fold.progress.value.coerceIn(0f, 1f) }

    // The mini's share of the row (`barMix`): there while something plays. Not with the side: that
    // spring of its own and the side's narrowing pushed the bar one way and then the other.
    val mix = remember { Animatable(if (showMini) 1f else 0f) }
    var miniComposed by remember { mutableStateOf(showMini) }
    LaunchedEffect(showMini) {
        if (showMini) miniComposed = true
        mix.animateTo(if (showMini) 1f else 0f, MaterialSprings.spatial())
        if (!showMini) miniComposed = false
    }
    // `.tablet #mini { transition: opacity .25s }`, gone while the side is open.
    val miniAlpha by androidx.compose.animation.core.animateFloatAsState(
        if (showMini && !sideOpen) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.effects(), label = "tabletMini",
    )

    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                Row(
                    Modifier
                        .fillMaxSize()
                        .materialGlass(RoundedCornerShape(50), GlassKind.BAR)
                        .then(
                            if (pages.size > 1) Modifier.pointerInput(pages.size, page) {
                                var dx = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dx = 0f },
                                    onDragEnd = { if (kotlin.math.abs(dx) > 48.dp.toPx()) turn(if (dx < 0) page + 1 else page - 1) },
                                ) { change, amount -> change.consume(); dx += amount }
                            } else Modifier,
                        )
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEach { item ->
                        MaterialTabItem(
                            item, selected(item), navigator,
                            Modifier.weight(1f).graphicsLayer {
                                val s = if (item.isProfile) 0f else slide.value
                                alpha = (1f - kotlin.math.abs(s)).coerceIn(0f, 1f)
                                translationX = s * 24.dp.toPx()
                            },
                            fold = c,
                        )
                    }
                }
            },
            {
                if (miniComposed) Box(Modifier.fillMaxSize().graphicsLayer { alpha = miniAlpha }) {
                    MaterialMiniPlayer(onExpand = onExpandPlayer, modifier = Modifier.fillMaxSize())
                }
            },
        ),
        modifier = modifier,
    ) { (barM, miniM), constraints ->
        val d = density
        fun px(v: Float) = v * d
        // Its place with the side closed (with the mini beside it) and with it open (centred in
        // what is left), each worked out once, and straight from one to the other as the side opens
        // (Rubén's video of 13-nov, 20:21, «porque coño se mueven tanto las barras de abajo cuando
        // abres o cierras el reproductor?»: worked out in a width shrinking every frame, it went
        // 280 px aside and back to nearly where it was). The mini fades where it is.
        val avail = constraints.maxWidth.toFloat()
        val availOpen = (avail - room.toPx()).coerceAtLeast(px(200f))
        val k = side().coerceIn(0f, 1f)
        val cc = c()
        val navBase = lerp(px(560f), px(340f), cc)
        val navW = lerp(navBase.coerceAtMost(avail - px(32f)), navBase.coerceAtMost(availOpen - px(32f)), k)
        val navH = lerp(px(72f), px(60f), cc)
        val miniW = px(420f).coerceAtMost((avail - navBase.coerceAtMost(avail - px(32f)) - px(44f)).coerceAtLeast(px(200f)))
        val miniH = px(64f)
        val m = mix.value
        val closedStart = (avail - (navW + (miniW + px(12f)) * m)) / 2f
        val openStart = (availOpen - navW) / 2f
        val start = lerp(closedStart, openStart, k)
        val navP = barM.first().measure(Constraints.fixed(navW.roundToInt(), navH.roundToInt()))
        val miniP = miniM.firstOrNull()?.measure(Constraints.fixed(miniW.roundToInt(), miniH.roundToInt()))
        val height = maxOf(navH, miniH).roundToInt()
        layout(constraints.maxWidth, height) {
            navP.placeWithLayer(start.roundToInt(), (height - navH).roundToInt() / 2) {}
            // (Faded out with the side open, not placed: over the side, it would take its touches.)
            if (miniAlpha > 0f) miniP?.placeWithLayer((closedStart + navW + px(12f)).roundToInt(), (height - miniP.height) / 2) {}
        }
    }
}
