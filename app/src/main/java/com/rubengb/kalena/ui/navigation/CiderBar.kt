package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.rubengb.kalena.ui.material.GlassKind
import com.rubengb.kalena.ui.material.MaterialMiniPlayer
import com.rubengb.kalena.ui.material.MaterialMotion
import com.rubengb.kalena.ui.material.materialGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * The new Material's bottom (Rubén's brief of 15-nov, «Material inspirado en Cider», pieces 1–2 and
 * section 7). Sizes in dp; [APK] read from Cider's code, [VÍDEO] measured at 120 Hz.
 */

/** The tablet's two ways for Rubén to choose from (brief, 0.1): A, the side rail; B, the pill at the bottom. */
enum class CiderTabletNav { RAIL, PILL }

/** The album on a tablet held sideways (brief, 0.1): A, two panes; B, one centred column. */
enum class CiderAlbumTablet { SPLIT, COLUMN }

/** What Rubén chose from the Cider trial (B pill on tablet, A two-pane album), shipped in 3.2.0; not a setting. */
data class CiderTrial(val nav: CiderTabletNav = CiderTabletNav.PILL, val album: CiderAlbumTablet = CiderAlbumTablet.SPLIT)

val LocalCiderTrial = compositionLocalOf { CiderTrial() }

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun smoothstep(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

/** The bar: 62 high [APK], 24 from the sides; the mini 64 high [APK], 16 from the sides, 8 above it [APK]. */
internal const val CIDER_BAR_H = 62f
internal const val CIDER_BAR_SIDE = 24f
internal const val CIDER_MINI_H = 64f
internal const val CIDER_MINI_SIDE = 16f
internal const val CIDER_GAP = 8f
/** Folded, the bar narrows ≈ 60 from its right to leave room for the cover, a ≈ 48 button. [VÍDEO] */
internal const val CIDER_FOLD_NARROW = 60f
internal const val CIDER_FOLDED_COVER = 48f
internal const val CIDER_BOTTOM = 12f
/** The tablet's bar and mini side by side (3.2.1, as Galaxy's tablet): widths at most, and the gap. */
internal const val CIDER_SIDE_BAR_MAX = 560f
internal const val CIDER_SIDE_MINI_MAX = 420f
internal const val CIDER_SIDE_GAP = 12f
/** The rail on a tablet: always narrow, 64, icons only. [APK] */
internal val CIDER_RAIL_W = 64.dp

/** Room the bottom takes over the lists: 12 + 62 + 8 + 64 and some air. */
internal val CIDER_BOTTOM_SPACE = (CIDER_BOTTOM + CIDER_BAR_H + CIDER_GAP + CIDER_MINI_H + 24f).dp

/**
 * How folded the bottom is, each piece on its own clock (brief 2.2, measured three times):
 * folding, the mini's texts go in ≈ 80 ms, the bar narrows on `tween(220, EaseStandard)` and the
 * cover travels on `SpringSheet`; unfolding, the bar widens on `spring(0.81, 650)` (a little
 * bounce, 95 % at 142–150 ms), the cover comes back on `SpringSheet` and the texts come in ≈ 120 ms
 * later, once the pill has widened.
 */
internal class CiderFold {
    val bar = Animatable(0f)
    val cover = Animatable(0f)
    val text = Animatable(1f)
}

@Composable
internal fun rememberCiderFold(folded: Boolean, reduceMotion: Boolean): CiderFold {
    val f = remember { CiderFold() }
    LaunchedEffect(folded, reduceMotion) {
        if (reduceMotion) {
            val to = if (folded) 1f else 0f
            f.bar.snapTo(to); f.cover.snapTo(to); f.text.snapTo(1f - to)
            return@LaunchedEffect
        }
        if (folded) {
            launch { f.text.animateTo(0f, tween(80)) }
            launch { f.bar.animateTo(1f, tween(220, easing = MaterialMotion.EaseStandard)) }
            launch { f.cover.animateTo(1f, MaterialMotion.springSheet()) }
        } else {
            // (The cover rises first: widening at once, the bar's end went under it, over the profile.)
            launch { delay(70); f.bar.animateTo(0f, spring(0.81f, 650f)) }
            launch { f.cover.animateTo(0f, MaterialMotion.springSheet()) }
            launch { delay(120); f.text.animateTo(1f, tween(150)) }
        }
    }
    return f
}

/**
 * The tabs, icons only, always (piece 2): the chosen one on a 48 × 48 circle in
 * `secondaryContainer` that slides between tabs (`spring(1, 1124)`, over-damped: 50 % at 60 ms,
 * 95 % at 320 [VÍDEO]) and squashes to 0.92 while pressed (`SpringSquishIn` / `SpringSquishOut`);
 * the icons' tint on `SpringColor`. [vertical]: the rail's column.
 */
@Composable
internal fun CiderTabs(
    tabs: List<TopLevel>,
    selected: (TopLevel) -> Boolean,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val here = tabs.indexOfFirst(selected)
    val at = remember { Animatable(here.coerceAtLeast(0).toFloat()) }
    val shown = remember { Animatable(if (here >= 0) 1f else 0f) }
    LaunchedEffect(here) {
        if (here >= 0) {
            if (shown.value == 0f) at.snapTo(here.toFloat())
            launch { shown.animateTo(1f, MaterialMotion.springColor()) }
            at.animateTo(here.toFloat(), MaterialMotion.springIndicator())
        } else shown.animateTo(0f, MaterialMotion.springColor())
    }
    var pressed by remember { mutableStateOf(-1) }
    val squish = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        if (pressed >= 0) squish.animateTo(0.92f, MaterialMotion.springSquishIn()) else squish.animateTo(1f, MaterialMotion.springSquishOut())
    }
    val indicator = scheme.secondaryContainer
    Layout(
        contents = listOf<@Composable () -> Unit>(
            { Box(Modifier.fillMaxSize().graphicsLayer { scaleX = squish.value; scaleY = squish.value; alpha = shown.value }.clip(CircleShape).background(indicator)) },
            {
                tabs.forEachIndexed { i, item ->
                    val sel = i == here
                    val tint by animateColorAsState(if (sel) scheme.onSecondaryContainer else scheme.onSurfaceVariant, MaterialMotion.springColor(), label = "ciderTab")
                    val source = remember { MutableInteractionSource() }
                    val down by source.collectIsPressedAsState()
                    LaunchedEffect(down) { if (down) pressed = i else if (pressed == i) pressed = -1 }
                    Box(
                        Modifier
                            .selectable(selected = sel, interactionSource = source, indication = null, role = Role.Tab, onClick = { item.openPage?.invoke(navigator) ?: navigator.openTab(item.route) })
                            .semantics { contentDescription = item.label },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.isProfile) com.rubengb.kalena.ui.profile.UserAvatar(size = 32.dp, decorative = true)
                        else {
                            val sym = materialSymbolOf(item)
                            if (sym != null) com.rubengb.kalena.ui.material.MSym(sym, size = 26.dp, fill = sel, weight = if (sel) 500 else 400, tint = tint)
                            else Icon(if (sel) item.selectedIcon else item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            },
        ),
        modifier = modifier,
    ) { (indM, tabM), c ->
        val n = tabM.size.coerceAtLeast(1)
        val cell = if (vertical) c.maxHeight.toFloat() / n else c.maxWidth.toFloat() / n
        val ind = 48.dp.roundToPx()
        val cross = if (vertical) c.maxWidth else c.maxHeight
        val placeables = tabM.map {
            if (vertical) it.measure(Constraints.fixed(c.maxWidth, cell.roundToInt())) else it.measure(Constraints.fixed(cell.roundToInt(), c.maxHeight))
        }
        val indP = indM.first().measure(Constraints.fixed(ind, ind))
        layout(c.maxWidth, c.maxHeight) {
            val pos = at.value * cell + (cell - ind) / 2f
            if (vertical) indP.place((cross - ind) / 2, pos.roundToInt()) else indP.place(pos.roundToInt(), (cross - ind) / 2)
            placeables.forEachIndexed { i, p -> if (vertical) p.place(0, (i * cell).roundToInt()) else p.place((i * cell).roundToInt(), 0) }
        }
    }
}

/**
 * The phone's bottom and the tablet's B (brief 2.1, 2.2 and section 7): the mini pill over the tab
 * pill. Scrolling down (with something playing) the mini's texts go, its pill narrows to the right
 * and its cover becomes a Cookie 12 of ≈ 48 at the bar's height, right of it, while the bar narrows
 * ≈ 60 from its right; scrolling up, the other way round. [maxWidth]: the tablet's (560); the
 * group centred in the width it is given.
 */
@Composable
internal fun CiderBottomArea(
    fold: MaterialNavFold,
    showMini: Boolean,
    destination: NavDestination?,
    navigator: AppNavigator,
    onExpandPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    maxWidth: Dp = Dp.Unspecified,
    showBar: Boolean = true,
    reduceMotion: Boolean = false,
    /**
     * The tablet (Jorge, 17-nov: «la barra inferior en tablet lo mismo que Galaxy»): the bar and the
     * mini side by side, together in the middle, as Galaxy's tablet (MainScaffold: the bar at most
     * 560, the mini 420 beside it, 12 between them; the bar alone, centred). Nothing folds then.
     */
    sideBySide: Boolean = false,
    /**
     * Side by side: whether the mini has its room beside the bar (something playing), even while
     * the mini itself is hidden under the player opening on the side. The bar never moves for that
     * (the audit: it went 80 px to a side and back as the player opened, a «do not return» fault).
     */
    miniRoom: Boolean = showMini,
    /**
     * How much of the mini's room is kept, 0 to 1, when the caller moves it itself (the tablet: it
     * goes as the player opens on the side, with the same progress, so the bar ends centred in the
     * page as Galaxy's — Jorge, 18-nov — and goes there straight, never off to a side and back).
     */
    miniRoomK: (() -> Float)? = null,
    /**
     * With [miniRoomK]: the room's width (px) with the player closed and with it open on the side.
     * The bar then goes in a straight line between where it sits in each (the audit, 18-nov: worked
     * out frame by frame from the shrinking room it went 32 px aside and back).
     */
    widths: (() -> Pair<Float, Float>)? = null,
) {
    val bar = rememberBarPages()
    val room by androidx.compose.animation.core.animateFloatAsState(if (miniRoom) 1f else 0f, com.rubengb.kalena.ui.material.MaterialSprings.spatial(), label = "ciderRoom")
    fun selected(item: TopLevel) = destination?.hierarchy?.any { item.matches(it) } == true
    val pages = bar.pages
    // The same pages as ever (1–4 and 5–8, Jorge 3-nov): the one with the screen you are on comes
    // by itself; swiping the bar sideways turns it (the review of 15-nov: with the new bar the
    // tabs 5–8 could not be reached).
    val here = pages.indexOfFirst { p -> p.any(::selected) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    val slide = remember { Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(here) { if (here >= 0 && here != page) { slide.snapTo(if (here > page) 1f else -1f); page = here; slide.animateTo(0f, com.rubengb.kalena.ui.material.MaterialSprings.spatial()) } }
    fun turn(to: Int) {
        if (to !in pages.indices || to == page) return
        scope.launch { slide.snapTo(if (to > page) 1f else -1f); page = to; slide.animateTo(0f, com.rubengb.kalena.ui.material.MaterialSprings.spatial()) }
    }
    val tabs = pages[page.coerceIn(0, pages.lastIndex)] + bar.profile
    // The mini coming and going (spatial spring), from 20 lower.
    val miniIn = remember { Animatable(if (showMini) 1f else 0f) }
    var miniComposed by remember { mutableStateOf(showMini) }
    // Folded only with a mini; and kept as it is while the mini goes (the player opening on the
    // side): unfolding then, it slid off its place under the opening player (review of 15-nov).
    val folded = !sideBySide && (showMini || miniComposed) && fold.folded
    val k = rememberCiderFold(folded, reduceMotion)
    LaunchedEffect(showMini) {
        if (showMini) { miniComposed = true; miniIn.animateTo(1f, com.rubengb.kalena.ui.material.MaterialSprings.spatial()) }
        else { miniIn.animateTo(0f, com.rubengb.kalena.ui.material.MaterialSprings.spatial()); miniComposed = false }
    }
    Layout(
        contents = listOf<@Composable () -> Unit>(
            {
                if (showBar) Box(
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
                        .padding(horizontal = 7.dp),
                ) {
                    CiderTabs(
                        tabs, ::selected, navigator,
                        Modifier.fillMaxSize().graphicsLayer {
                            alpha = (1f - kotlin.math.abs(slide.value)).coerceIn(0f, 1f)
                            translationX = slide.value * 24.dp.toPx()
                        },
                    )
                }
            },
            {
                if (miniComposed) MaterialMiniPlayer(
                    onExpand = onExpandPlayer,
                    modifier = Modifier.fillMaxSize(),
                    cider = true,
                    collapse = { k.cover.value },
                    contentAlpha = { k.text.value },
                )
            },
        ),
        modifier = modifier,
    ) { (barM, miniM), c ->
        val d = density
        fun px(v: Float) = v * d
        val W = c.maxWidth.toFloat()
        if (sideBySide) {
            // Where the bar and the mini sit in a room [w] wide with [m] of the mini's room kept:
            // the bar's left, the bar's width, the group's left, the mini's width.
            fun place(w: Float, m: Float): FloatArray {
                val half = (w - px(CIDER_SIDE_GAP + 2 * CIDER_BAR_SIDE)) / 2f
                // With no mini the bar has the whole room (at most 560), not half of it (review).
                val bw = lerp(minOf(w - px(2 * CIDER_BAR_SIDE), px(CIDER_SIDE_BAR_MAX)), minOf(half, px(CIDER_SIDE_BAR_MAX)), m).coerceAtLeast(1f)
                val mw = minOf(half, px(CIDER_SIDE_MINI_MAX)).coerceAtLeast(1f)
                val gx = (w - (bw + px(CIDER_SIDE_GAP) + mw)) / 2f
                // With nothing playing the bar is centred; as a song comes, both slide to share the middle.
                return floatArrayOf(lerp((w - bw) / 2f, gx, m), bw, gx, mw)
            }
            val r = room.coerceIn(0f, 1f)
            val p = if (miniRoomK != null && widths != null) {
                val (w0, w1) = widths()
                val k = (1f - miniRoomK()).coerceIn(0f, 1f)
                val a = place(w0, r)
                val b = place(w1, 0f)
                // The mini stays where it is with the player closed (review: it slid as the bar's width changed).
                floatArrayOf(lerp(a[0], b[0], k), lerp(a[1], b[1], k), a[2] + a[1], a[3])
            } else place(W, (r * (miniRoomK?.invoke() ?: 1f)).coerceIn(0f, 1f)).let { floatArrayOf(it[0], it[1], it[2] + it[1], it[3]) }
            val barX = p[0]
            val barW = p[1]
            val miniLeft = p[2] + px(CIDER_SIDE_GAP)
            val miniW = p[3]
            val height = px(CIDER_BOTTOM + maxOf(CIDER_BAR_H, CIDER_MINI_H)).roundToInt()
            val barTop = height - px(CIDER_BOTTOM + CIDER_BAR_H)
            val miniTop = barTop + px(CIDER_BAR_H - CIDER_MINI_H) / 2f
            val barP = barM.firstOrNull()?.measure(Constraints.fixed(barW.roundToInt(), px(CIDER_BAR_H).roundToInt()))
            val miniP = miniM.firstOrNull()?.measure(Constraints.fixed(miniW.roundToInt(), px(CIDER_MINI_H).roundToInt()))
            return@Layout layout(c.maxWidth, height) {
                barP?.placeWithLayer(barX.roundToInt(), barTop.roundToInt()) {}
                miniP?.placeWithLayer(miniLeft.roundToInt(), miniTop.roundToInt()) {
                    alpha = (miniIn.value * 1.6f).coerceIn(0f, 1f)
                    translationY = (1f - miniIn.value) * px(20f)
                }
            }
        }
        val limit = if (maxWidth == Dp.Unspecified) Float.MAX_VALUE else maxWidth.toPx()
        // The bar's whole width, and its left edge (centred).
        // (The mini, 16 wider, at most [maxWidth]: the bar 16 narrower.)
        val group = minOf(W - px(2 * CIDER_BAR_SIDE), limit - px(2 * (CIDER_BAR_SIDE - CIDER_MINI_SIDE)))
        val barLeft = (W - group) / 2f
        val barW = group - px(CIDER_FOLD_NARROW) * k.bar.value
        val height = px(CIDER_BOTTOM + CIDER_BAR_H + CIDER_GAP + CIDER_MINI_H).roundToInt()
        val barTop = height - px(CIDER_BOTTOM + CIDER_BAR_H)
        val barP = barM.firstOrNull()?.measure(Constraints.fixed(barW.roundToInt(), px(CIDER_BAR_H).roundToInt()))
        // The mini: whole, 8 wider than the bar each side; folded, the 48 cover at the bar's
        // height, its right edge on the bar's whole right edge.
        val wholeL = barLeft - px(CIDER_BAR_SIDE - CIDER_MINI_SIDE)
        val wholeR = barLeft + group + px(CIDER_BAR_SIDE - CIDER_MINI_SIDE)
        val wholeT = barTop - px(CIDER_GAP + CIDER_MINI_H)
        val coverR = barLeft + group
        val coverT = barTop + px((CIDER_BAR_H - CIDER_FOLDED_COVER) / 2f)
        // Across first, at the mini's height, then down into the room the bar leaves: going
        // straight, the cover crossed over the bar's tabs (measured on the phone, 15-nov).
        val ck = k.cover.value
        val h = (ck / 0.92f).coerceAtMost(1f)
        val v = smoothstep((ck - 0.85f) / 0.15f)
        val mL = lerp(wholeL, coverR - px(CIDER_FOLDED_COVER), h)
        val mR = lerp(wholeR, coverR, h)
        val mT = lerp(wholeT, coverT, v)
        val mH = lerp(px(CIDER_MINI_H), px(CIDER_FOLDED_COVER), h)
        val miniP = miniM.firstOrNull()?.measure(Constraints.fixed((mR - mL).roundToInt().coerceAtLeast(1), mH.roundToInt()))
        layout(c.maxWidth, height) {
            barP?.placeWithLayer(barLeft.roundToInt(), barTop.roundToInt()) {}
            miniP?.placeWithLayer(mL.roundToInt(), mT.roundToInt()) {
                val m = miniIn.value
                alpha = (m * 1.6f).coerceIn(0f, 1f)
                translationY = (1f - m) * px(20f)
            }
        }
    }
}

/**
 * The tablet's A (brief, section 7): the rail on the left, always narrow (64, icons only), the
 * chosen tab on its 48 circle; the profile at its foot, over the place the folded cover docks.
 */
@Composable
internal fun CiderRail(destination: NavDestination?, navigator: AppNavigator, modifier: Modifier = Modifier, dockRoom: Dp = 0.dp) {
    val bar = rememberBarPages()
    fun selected(item: TopLevel) = destination?.hierarchy?.any { item.matches(it) } == true
    val tabs = bar.pages.flatten()
    Column(modifier.width(CIDER_RAIL_W).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
        CiderTabs(tabs, ::selected, navigator, Modifier.padding(top = 12.dp).fillMaxWidth().height((64 * tabs.size).dp), vertical = true)
        Box(Modifier.weight(1f))
        CiderTabs(listOf(bar.profile), ::selected, navigator, Modifier.fillMaxWidth().height(64.dp), vertical = true)
        Box(Modifier.height(dockRoom))
    }
}

/**
 * The tablet's A, its mini (section 7): floating at the bottom, centred in the content's room, at
 * most 560 wide; folding, it becomes the 48 Cookie 12 and docks at the rail's foot (the same
 * travel and clocks as the phone's).
 */
@Composable
internal fun CiderRailMini(
    fold: MaterialNavFold,
    showMini: Boolean,
    onExpandPlayer: () -> Unit,
    /** The content's room (from the rail's right edge to the panel), px from this box's left. */
    contentLeft: () -> Float,
    contentWidth: () -> Float,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val miniIn = remember { Animatable(if (showMini) 1f else 0f) }
    var miniComposed by remember { mutableStateOf(showMini) }
    val folded = (showMini || miniComposed) && fold.folded
    val k = rememberCiderFold(folded, reduceMotion)
    LaunchedEffect(showMini) {
        if (showMini) { miniComposed = true; miniIn.animateTo(1f, com.rubengb.kalena.ui.material.MaterialSprings.spatial()) }
        else { miniIn.animateTo(0f, com.rubengb.kalena.ui.material.MaterialSprings.spatial()); miniComposed = false }
    }
    Layout(
        content = {
            if (miniComposed) MaterialMiniPlayer(
                onExpand = onExpandPlayer,
                modifier = Modifier.fillMaxSize(),
                cider = true,
                collapse = { k.cover.value },
                contentAlpha = { k.text.value },
            )
        },
        modifier = modifier,
    ) { m, c ->
        val d = density
        fun px(v: Float) = v * d
        val height = px(CIDER_BOTTOM + CIDER_MINI_H).roundToInt()
        val roomW = contentWidth()
        val w = minOf(roomW - px(2 * CIDER_BAR_SIDE), px(560f))
        val wholeL = contentLeft() + (roomW - w) / 2f
        val wholeT = height - px(CIDER_BOTTOM + CIDER_MINI_H)
        // Docked: centred in the rail (64), its bottom 12 above the bottom like the mini's.
        val dockL = (CIDER_RAIL_W.toPx() - px(CIDER_FOLDED_COVER)) / 2f
        val dockT = height - px(CIDER_BOTTOM + CIDER_FOLDED_COVER)
        val ck = k.cover.value
        val mL = lerp(wholeL, dockL, ck)
        val mW = lerp(w, px(CIDER_FOLDED_COVER), ck)
        val mT = lerp(wholeT, dockT, ck)
        val mH = lerp(px(CIDER_MINI_H), px(CIDER_FOLDED_COVER), ck)
        val p = m.firstOrNull()?.measure(Constraints.fixed(mW.roundToInt().coerceAtLeast(1), mH.roundToInt()))
        layout(c.maxWidth, height) {
            p?.placeWithLayer(mL.roundToInt(), mT.roundToInt()) {
                val a = miniIn.value
                alpha = (a * 1.6f).coerceIn(0f, 1f)
                translationY = (1f - a) * px(20f)
            }
        }
    }
}
