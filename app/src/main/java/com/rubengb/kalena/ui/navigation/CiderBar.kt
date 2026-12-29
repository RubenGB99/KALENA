package com.rubengb.kalena.ui.navigation

import com.rubengb.kalena.ui.material.chosen
import com.rubengb.kalena.ui.material.onChosen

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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.rubengb.kalena.ui.material.MaterialMiniPlayer
import com.rubengb.kalena.ui.material.MaterialMotion
import com.rubengb.kalena.ui.material.BarCard
import com.rubengb.kalena.ui.material.barCard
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

/** 3.18.5 (Rubén, 27-dic, «la 8»): the bar 60 high and the mini 74, both 16 from the sides, 8 between them; side by side, both 74. */
internal const val CIDER_BAR_H = 60f
internal const val CIDER_BAR_SIDE = 16f
internal const val CIDER_MINI_H = 74f
/** The mini in the folded row, as high as the buttons at its ends. */
internal const val CIDER_MINI_FOLDED_H = 60f
internal const val CIDER_MINI_SIDE = 16f
internal const val CIDER_GAP = 8f
/** Folded, the bar narrows ≈ 60 from its right to leave room for the cover, a ≈ 48 button. [VÍDEO] */
internal const val CIDER_FOLD_NARROW = 60f
internal const val CIDER_FOLDED_COVER = 48f
internal const val CIDER_BOTTOM = 12f
/** The tablet's bar and mini side by side (3.2.1, as Galaxy's tablet): widths at most, and the gap. */
internal const val CIDER_SIDE_BAR_MAX = 500f
internal const val CIDER_SIDE_MINI_MAX = 460f
internal const val CIDER_SIDE_GAP = 8f
/** The rail on a tablet: always narrow, 64, icons only. [APK] */
internal val CIDER_RAIL_W = 64.dp

/** Room the bottom takes over the lists: 12 + 60 + 8 + 74 and some air. */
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
            launch { f.text.animateTo(0f, com.rubengb.kalena.ui.theme.Expressive.fastEffects()) }
            launch { f.bar.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.spatial()) }
            launch { f.cover.animateTo(1f, MaterialMotion.springSheet()) }
        } else {
            // (The cover rises first: widening at once, the bar's end went under it, over the profile.)
            launch { delay(70); f.bar.animateTo(0f, com.rubengb.kalena.ui.theme.Expressive.spatial()) }
            launch { f.cover.animateTo(0f, MaterialMotion.springSheet()) }
            launch { delay(120); f.text.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.effects()) }
        }
    }
    return f
}

/**
 * The tabs, icons only, always (piece 2): the chosen one on a 60 × 46 piece ([BarCard]) in the
 * colour of the cover that plays (Rubén, 27-dic; a 48 circle in the rail) that slides between tabs (`spring(1, 1124)`, over-damped: 50 % at 60 ms,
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
    val chosenNow = tabs.indexOfFirst(selected)
    // The tab left lit for the moment none is chosen (between two screens, held 300 ms below).
    val lastHere = remember { intArrayOf(chosenNow) }
    if (chosenNow >= 0) lastHere[0] = chosenNow
    // The bar turned to its other page (swiped), with the screen you are on in the first one: none is lit.
    val lastTabs = remember { arrayOf(tabs) }
    if (chosenNow >= 0) lastTabs[0] = tabs
    val turned = chosenNow < 0 && lastTabs[0] != tabs
    val here = chosenNow
    val at = remember { Animatable(here.coerceAtLeast(0).toFloat()) }
    val shown = remember { Animatable(if (here >= 0) 1f else 0f) }
    LaunchedEffect(here, turned) {
        if (turned) shown.snapTo(0f)
        else if (here >= 0) {
            if (shown.value == 0f) at.snapTo(here.toFloat())
            launch { shown.animateTo(1f, MaterialMotion.springColor()) }
            at.animateTo(here.toFloat(), MaterialMotion.springIndicator())
        } else {
            // A moment with no tab chosen (between two screens) keeps it where it is, so it slides
            // to the next one instead of fading out and in (Jorge, 8-dic, «Floating Pill»).
            kotlinx.coroutines.delay(300)
            shown.animateTo(0f, MaterialMotion.springColor())
        }
    }
    var pressed by remember { mutableStateOf(-1) }
    val squish = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        if (pressed >= 0) squish.animateTo(0.92f, MaterialMotion.springSquishIn()) else squish.animateTo(1f, MaterialMotion.springSquishOut())
    }
    val indicator = if (vertical) scheme.chosen else scheme.primary
    val onIndicator = if (vertical) scheme.onChosen else scheme.onPrimary
    val indicatorShape = if (vertical) CircleShape else RoundedCornerShape(BarCard.pieceCorner)
    Layout(
        contents = listOf<@Composable () -> Unit>(
            { Box(Modifier.fillMaxSize().graphicsLayer { scaleX = squish.value; scaleY = squish.value; alpha = shown.value }.clip(indicatorShape).background(indicator)) },
            {
                tabs.forEachIndexed { i, item ->
                    val sel = i == (if (here >= 0) here else if (turned) -1 else lastHere[0])
                    // On the bar, the icon takes the piece's ink as the piece gets to it, not before: dark ink on
                    // the dark bar was an icon gone for two frames (3.18.5). In 8 steps, only these icons.
                    val under by remember(i) { androidx.compose.runtime.derivedStateOf { (smoothstep((0.6f - kotlin.math.abs(at.value - i)) / 0.36f) * shown.value.coerceIn(0f, 1f) * 8f).roundToInt() / 8f } }
                    val tint = if (vertical) animateColorAsState(if (sel) onIndicator else scheme.onSurfaceVariant, MaterialMotion.springColor(), label = "ciderTab").value else androidx.compose.ui.graphics.lerp(scheme.onSurfaceVariant, onIndicator, under)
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
        // (Never past its own tab, with many of them on a narrow phone.)
        val ind = if (vertical) 48.dp.roundToPx() else minOf(BarCard.pieceW.toPx(), cell - 4.dp.toPx()).roundToInt().coerceAtLeast(1)
        val indH = if (vertical) ind else BarCard.pieceH.roundToPx()
        val cross = if (vertical) c.maxWidth else c.maxHeight
        val placeables = tabM.map {
            if (vertical) it.measure(Constraints.fixed(c.maxWidth, cell.roundToInt())) else it.measure(Constraints.fixed(cell.roundToInt(), c.maxHeight))
        }
        val indP = indM.first().measure(Constraints.fixed(ind, indH))
        layout(c.maxWidth, c.maxHeight) {
            val pos = at.value * cell + (cell - ind) / 2f
            if (vertical) indP.place((cross - ind) / 2, pos.roundToInt()) else indP.place(pos.roundToInt(), (cross - indH) / 2)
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
    if (com.rubengb.kalena.ui.material.SongPicking.on) { com.rubengb.kalena.ui.material.PickBottom(modifier); return }
    val bar = rememberBarPages()
    val ground = MaterialTheme.colorScheme.surface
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
    // The phone folds as Galaxy's (3.3.3, Jorge, 23-nov: «que al contraer sea igual que en Galaxy
    // pero manteniendo el estilo Material»), with or without a mini, on Galaxy's clock: the bar goes
    // up behind the mini and fades, the mini comes down into the row and narrows, and the section
    // and play / pause come out from behind it to the sides (CollapsingTabBar's three steps).
    val folded = !sideBySide && fold.folded
    val g = remember { Animatable(if (folded) 1f else 0f) }
    LaunchedEffect(folded, reduceMotion) {
        val to = if (folded) 1f else 0f
        if (reduceMotion) g.snapTo(to) else g.animateTo(to, tween(GALAXY_FOLD_MS, easing = androidx.compose.animation.core.CubicBezierEasing(0.45f, 0f, 0.2f, 1f)))
    }
    val shownG: () -> Float = { g.value.let { if (reduceMotion) (if (it >= 0.5f) 1f else 0f) else it } }
    val hideK: () -> Float = { com.rubengb.kalena.ui.theme.KalenaMotion.Standard.transform(((shownG() - 0f) / GALAXY_HIDE_END).coerceIn(0f, 1f)) }
    val narrowK: () -> Float = { com.rubengb.kalena.ui.theme.KalenaMotion.Standard.transform(shownG().coerceIn(0f, 1f)) }
    // With nothing playing (no mini to hide behind) the round buttons only come once the bar has gone.
    val revealFrom = if (showMini) GALAXY_REVEAL_START else GALAXY_HIDE_END
    val revealRaw: () -> Float = { ((shownG() - revealFrom) / (1f - revealFrom)).coerceIn(0f, 1f) }
    val revealK: () -> Float = { com.rubengb.kalena.ui.theme.KalenaMotion.Decelerate.transform(revealRaw()) }
    val collapsedG by androidx.compose.runtime.remember { androidx.compose.runtime.derivedStateOf { g.value >= 0.5f } }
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
                        .barCard(RoundedCornerShape(BarCard.corner))
                        .then(if (collapsedG) Modifier.clearAndSetSemantics {} else Modifier)
                        .then(
                            if (pages.size > 1 && !collapsedG) Modifier.pointerInput(pages.size, page) {
                                var dx = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { dx = 0f },
                                    onDragEnd = { if (kotlin.math.abs(dx) > 48.dp.toPx()) turn(if (dx < 0) page + 1 else page - 1) },
                                ) { change, amount -> change.consume(); dx += amount }
                            } else Modifier,
                        )
                        .padding(horizontal = 6.dp),
                ) {
                    if (!collapsedG) CiderTabs(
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
                    narrow = narrowK,
                )
            },
            { if (!sideBySide && showBar) SectionPill(revealK, collapsedG, destination, navigator) },
            { if (!sideBySide && showBar) MaterialPlayPill(revealK, collapsedG) },
        ),
        // The page fades into its ground behind the cards: no half lines of the list between the
        // mini and the bar, nor under them (3.18.5). Down to the screen's edge, past the system's bar.
        modifier = modifier.drawBehind {
            if (!showBar) return@drawBehind
            val barTop = size.height - (CIDER_BOTTOM + CIDER_BAR_H).dp.toPx()
            val top = if (sideBySide) 0f else lerp(lerp(barTop, 0f, miniIn.value.coerceIn(0f, 1f)), barTop, narrowK())
            val end = size.height + 64.dp.toPx()
            val solid = if (sideBySide) top + CIDER_MINI_H.dp.toPx() else lerp(top + CIDER_MINI_H.dp.toPx(), size.height, narrowK())
            val brush = androidx.compose.ui.graphics.Brush.verticalGradient(0f to ground.copy(alpha = 0f), ((solid - top) / (end - top)).coerceIn(0.01f, 1f) to ground.copy(alpha = 0.94f), 1f to ground.copy(alpha = 0.94f), startY = top, endY = end)
            drawRect(brush, androidx.compose.ui.geometry.Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, end - top))
        },
    ) { (barM, miniM, sectionM, playM), c ->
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
            // Both as high as the mini.
            val height = px(CIDER_BOTTOM + CIDER_MINI_H).roundToInt()
            val barTop = 0f
            val miniTop = 0f
            val barP = barM.firstOrNull()?.measure(Constraints.fixed(barW.roundToInt(), px(CIDER_MINI_H).roundToInt()))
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
        val height = px(CIDER_BOTTOM + CIDER_BAR_H + CIDER_GAP + CIDER_MINI_H).roundToInt()
        val barTop = height - px(CIDER_BOTTOM + CIDER_BAR_H)
        val a = hideK(); val b = narrowK(); val cR = revealK()
        val barP = barM.firstOrNull()?.measure(Constraints.fixed(group.roundToInt(), px(CIDER_BAR_H).roundToInt()))
        // The row folded: the mini's whole width, at the bar's height; the round buttons at its ends.
        val rowL = barLeft - px(CIDER_BAR_SIDE - CIDER_MINI_SIDE)
        val rowR = barLeft + group + px(CIDER_BAR_SIDE - CIDER_MINI_SIDE)
        val rowMid = barTop + px(CIDER_BAR_H) / 2f
        val pill = px(CIDER_MINI_FOLDED_H)
        val gap = px(CIDER_GAP)
        val wholeT = barTop - px(CIDER_GAP + CIDER_MINI_H)
        val foldW = (rowR - rowL) - 2 * (pill + gap)
        val mL = lerp(rowL, rowL + pill + gap, b)
        val mW = lerp(rowR - rowL, foldW, b)
        val mH = lerp(px(CIDER_MINI_H), px(CIDER_MINI_FOLDED_H), b)
        val mT = lerp(wholeT, rowMid - px(CIDER_MINI_FOLDED_H) / 2f, b)
        val miniP = miniM.firstOrNull()?.measure(Constraints.fixed(mW.roundToInt().coerceAtLeast(1), mH.roundToInt()))
        val pc = Constraints.fixed(pill.roundToInt(), pill.roundToInt())
        val secP = sectionM.firstOrNull()?.measure(pc)
        val playP = playM.firstOrNull()?.measure(pc)
        layout(c.maxWidth, height) {
            // Drawn first, so they pass behind the mini.
            // 1. The bar goes up behind the mini (to where it sits) and fades there.
            val lift = if (miniComposed) (px(CIDER_BAR_H) + gap) * a else px(CIDER_BAR_H) * 0.5f * a
            if (a < 1f) barP?.placeWithLayer(barLeft.roundToInt(), (barTop - lift).roundToInt()) { alpha = 1f - a }
            // 3. The section and play / pause come out from behind the mini, to the sides.
            if (cR > 0f) {
                val middle = (rowL + rowR) / 2f - pill / 2f
                val y = (rowMid - pill / 2f).roundToInt()
                secP?.place(lerp(middle, rowL, cR).roundToInt(), y)
                playP?.place(lerp(middle, rowR - pill, cR).roundToInt(), y)
            }
            // 2. The mini comes down into the row, narrowing.
            miniP?.placeWithLayer(mL.roundToInt(), mT.roundToInt()) {
                val m = miniIn.value
                alpha = (m * 1.6f).coerceIn(0f, 1f)
                translationY = (1f - m) * px(20f)
            }
        }
    }
}

/** The folded row's play / pause (3.3.3), as Galaxy's but Material's: its accent circle on glass; still with nothing loaded. */
@Composable
internal fun MaterialPlayPill(reveal: () -> Float, collapsed: Boolean) {
    val container = LocalAppContainer.current
    val state = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val enabled = state.current != null
    val scheme = MaterialTheme.colorScheme
    val label = if (state.isPlaying) "Pausar" else "Reproducir"
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = (reveal() / 0.35f).coerceIn(0f, 1f) }
            // (A button of its own, as the mini's play: filled, in the colour of what plays.)
            .barCard(RoundedCornerShape(BarCard.foldedCorner))
            .background(if (enabled) scheme.primary else scheme.onSurface.copy(alpha = 0.12f))
            .then(
                if (collapsed) Modifier.clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = container.player::togglePlayPause).semantics { contentDescription = label }
                else Modifier.clearAndSetSemantics {},
            ),
        contentAlignment = Alignment.Center,
    ) {
        run {
            com.rubengb.kalena.ui.material.MSym(if (state.isPlaying) "pause" else "play_arrow", size = 28.dp, fill = true, tint = if (enabled) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.38f))
        }
    }
}

/** Galaxy's folding (CollapsingTabBar): its clock and its steps. */
private const val GALAXY_FOLD_MS = 560
private const val GALAXY_HIDE_END = 0.7f
private const val GALAXY_REVEAL_START = 0.3f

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
