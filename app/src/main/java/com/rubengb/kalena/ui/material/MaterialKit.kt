package com.rubengb.kalena.ui.material

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/** The prototype's standard curve (`cubic-bezier(.2,0,0,1)`). */
val StandardEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** The prototype's emphasized-accelerate curve (`cubic-bezier(.3,0,.8,.15)`), for what leaves. */
val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * The prototype's `.btn`: 56 high, padding 24, round (28) — its corners tighten to 12 while
 * pressed (250 ms, standard curve) —, an icon and title-m 8 apart; filled in primary or tonal
 * in secondary-container.
 */
@Composable
fun MaterialButton(text: String, icon: String?, filled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 56.dp, iconFill: Boolean = false, sides: androidx.compose.ui.unit.Dp = 24.dp, enabled: Boolean = true, interactionSource: MutableInteractionSource? = null) {
    val scheme = MaterialTheme.colorScheme
    val press = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 12.dp else height / 2, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "btnCorner")
    // Not available: Material's disabled button (on-surface at 12 % with its words at 38 %).
    val bg = if (!enabled) scheme.onSurface.copy(alpha = 0.12f) else if (filled) scheme.primary else scheme.secondaryContainer
    val fg = if (!enabled) scheme.onSurface.copy(alpha = 0.38f) else if (filled) scheme.onPrimary else scheme.onSecondaryContainer
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(bg)
            .clickable(enabled = enabled, interactionSource = press, indication = ripple(color = fg), role = Role.Button, onClick = onClick)
            .padding(horizontal = sides),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) MSym(icon, tint = fg, fill = iconFill)
        // Never cut (Rubén, 11-nov: «Reproduci» on a narrow phone with large text): with no room for
        // it whole, the words get smaller, down to 12 sp. Where it is tight, the screens narrow its sides first ([sides], [materialButtonWidth]).
        val style = MaterialTheme.typography.titleMedium
        Text(
            text, style = style, color = fg, maxLines = 1, softWrap = false,
            // No weight: a Row already gives it what is left after the icon (and a weight in a Row
            // without a limit, inside something that scrolls sideways, would leave it at 0).
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
        )
    }
}

/** What a [MaterialButton] with [text] (and an icon when [icon]) needs to show it whole, at the user's text size. */
@Composable
fun materialButtonWidth(text: String, icon: Boolean = true): androidx.compose.ui.unit.Dp {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = remember(text, style, density) { measurer.measure(text, style, softWrap = false, maxLines = 1).size.width }
    return with(density) { px.toDp() } + 48.dp + (if (icon) 32.dp else 0.dp)
}

/** One entry of a [MaterialMenu]: its icon (a Material Symbol) and words; [checked] shows it in primary. */
data class MenuEntry(val icon: String, val label: String, val checked: Boolean = false, val onClick: () -> Unit)

/**
 * The prototype's pop-up menu (`popMenu`): at least 200 wide, 16 corners, surface-container-highest
 * with a deep shadow, 6 above and below; 48-high entries, icon then body-l 12 apart, 16 in.
 * It grows from the corner of what opened it ([fromRight]: its top-right corner, under it) —
 * scale 0.85 → 1 and fading in, 220 ms emphasized-decelerate — and goes scaling to 0.9 and
 * fading in 120 ms. It stays 8 from the screen's sides and 96 above its bottom.
 */
@Composable
fun MaterialMenu(open: Boolean, onDismiss: () -> Unit, entries: List<MenuEntry>, fromRight: Boolean = true, look: MenuLook = MenuLook.PLAIN) {
    var shown by remember { mutableStateOf(open) }
    // Opening (0 → 1) and closing (0 → 1) apart. Before, one value went 0 → 1 to open and 1 → −1
    // to close, read as «opening» while above 0: closing it faded as an opening undone, then at 0
    // came back almost whole and faded again (audit of 14-nov: 1 → 0.44 → 0.77 → 0.37, a blink
    // every time an entry was chosen).
    // (From 0 even when it is open from the start: it is opened with its animation below, not
    // shown whole for a frame and then snapped to nothing; independent review, 15-nov.)
    val enter = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    // One choice per opening: while it fades out (120 ms) a second tap on an entry did it again
    // («Añadir a la cola» twice; independent review, 15-nov).
    val chosen = remember { booleanArrayOf(false) }
    val reduceMenu = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    LaunchedEffect(open) {
        if (open) {
            chosen[0] = false
            shown = true
            exit.snapTo(0f)
            enter.snapTo(0f)
            enter.animateTo(1f, if (reduceMenu) tween(220, easing = EmphasizedDecelerate) else com.rubengb.kalena.ui.theme.Expressive.fastSpatial())
        } else if (shown) {
            exit.animateTo(1f, if (reduceMenu) tween(120) else com.rubengb.kalena.ui.theme.Expressive.fastEffects())
            shown = false
        }
    }
    if (!shown) return
    val density = androidx.compose.ui.platform.LocalDensity.current
    val position = remember(fromRight, density) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val side = with(density) { 8.dp.roundToPx() }
                val bottom = with(density) { 96.dp.roundToPx() }
                // The content has 8 of room round it for its shadow: the menu itself is placed, not the room.
                val pad = side
                val w = popupContentSize.width - 2 * pad
                val h = popupContentSize.height - 2 * pad
                val x = if (fromRight) anchorBounds.right - w else anchorBounds.left
                val y = anchorBounds.bottom
                return IntOffset(
                    x.coerceIn(side, (windowSize.width - w - side).coerceAtLeast(side)) - pad,
                    y.coerceAtMost(windowSize.height - h - bottom).coerceAtLeast(0) - pad,
                )
            }
        }
    }
    val scheme = MaterialTheme.colorScheme
    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        // Material 3 Expressive's menu (Rubén, 16-dic: «los menús de los tres puntos también
        // cambian»): its entries in groups — what to listen to, what to keep, where to go, what to
        // edit — each a rounded block 2 apart, the ends of the menu rounder than the joins; the
        // chosen entry (an order) a pill in tertiary-container. Same entries, same order.
        val groups = remember(entries, look) { if (look == MenuLook.GROUPED) menuGroups(menuOrder(entries)) else listOf(entries) }
        val pill = look == MenuLook.CHOICE
        Column(
            Modifier
                .graphicsLayer {
                    // (Read as it is drawn, not as the menu is composed.)
                    val e = enter.value
                    val x = exit.value
                    transformOrigin = if (fromRight) TransformOrigin(1f, 0f) else TransformOrigin(0f, 0f)
                    val s = (0.85f + 0.15f * e) * (1f - 0.1f * x)
                    scaleX = s; scaleY = s
                    alpha = (e * (1f - x)).coerceIn(0f, 1f)
                }
                .padding(8.dp)
                .widthIn(min = 200.dp)
                .width(androidx.compose.foundation.layout.IntrinsicSize.Max)
                // A long menu on a low screen (the tablet lying down) scrolls instead of being cut.
                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
            // A little more room between the blocks than Google's 2 (6): on the dark theme they ran together.
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            groups.forEachIndexed { gi, group ->
                val groupShape = androidx.compose.material3.MenuDefaults.groupShape(gi, groups.size).shape
                Column(
                    Modifier
                        .fillMaxWidth()
                        // One deep shadow for one block; a lighter one each when they are several 2 apart
                        // (the deep one darkened the edge of the block above; review of 16-dic).
                        .shadow(if (groups.size == 1) 10.dp else 4.dp, groupShape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
                        .clip(groupShape)
                        .background(scheme.surfaceContainerHighest)
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    group.forEachIndexed { i, e ->
                        val itemShapes = androidx.compose.material3.MenuDefaults.itemShape(i, group.size)
                        // The chosen order: Material 3 Expressive's pill in tertiary-container. An entry that
                        // is on in a menu of actions (the timer, «Quitar de Me gusta»): in primary, as before.
                        val chosenPill = pill && e.checked
                        val tint = if (chosenPill) scheme.onTertiaryContainer else if (e.checked) scheme.primary else scheme.onSurfaceVariant
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(if (chosenPill) itemShapes.selectedShape else itemShapes.shape)
                                .background(if (chosenPill) scheme.tertiaryContainer else Color.Transparent)
                                .clickable(role = Role.Button) {
                                    if (!chosen[0]) {
                                        chosen[0] = true
                                        onDismiss(); e.onClick()
                                    }
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MSym(e.icon, tint = tint, fill = chosenPill)
                            Text(e.label, style = MaterialTheme.typography.bodyLarge, color = if (chosenPill) scheme.onTertiaryContainer else if (e.checked) scheme.primary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/**
 * How a [MaterialMenu] looks: [PLAIN] one block (a page's or a card's menu); [GROUPED] in blocks by
 * what they are for (a song's menu, whose entries already come in that order); [CHOICE] one block,
 * the chosen entry a pill (an order to pick).
 */
enum class MenuLook { PLAIN, GROUPED, CHOICE }

/** What a menu's entry is for, by its icon: to listen, to keep, to go somewhere, to change things; the timer apart. */
private fun menuKind(icon: String): Int = when (icon) {
    "play_arrow", "playlist_play", "queue_music", "playlist_add", "playlist_remove", "shuffle", "sensors", "check_circle" -> 0
    "favorite", "download", "push_pin", "keep_off" -> 1
    "album", "person" -> 2
    "bedtime" -> 4
    else -> 3
}

/**
 * The order of a grouped menu (Rubén, 16-dic: «ordena los menús para que tengan sentido»), the same
 * in every menu: to listen (play, next, queue, a playlist), to keep (favourite, download, pin), to go
 * (album, artist), to change (edits, information; deleting last) and the timer. Entries of one rank
 * keep their order.
 */
internal fun menuOrder(entries: List<MenuEntry>): List<MenuEntry> {
    fun rank(e: MenuEntry): Int = when (e.icon) {
        "play_arrow" -> 0; "shuffle" -> 1; "sensors" -> 2; "playlist_play" -> 3; "queue_music" -> 4; "playlist_add" -> 5; "playlist_remove" -> 6; "check_circle" -> 7
        "favorite" -> 10; "download" -> 11; "push_pin", "keep_off" -> 12
        "album" -> 20; "person" -> 21
        "delete" -> if (e.label.contains("descarga", ignoreCase = true)) 11 else 35
        "bedtime" -> 40
        else -> 30
    }
    return entries.sortedBy(::rank)
}

/**
 * [entries] in groups: a new group where the kind changes ([menuKind]), keeping their order. «Quitar descarga» goes with
 * what you keep. An order to choose (its icons none of these) is one group; an entry that is on
 * (the timer) stays in its own.
 */
internal fun menuGroups(entries: List<MenuEntry>): List<List<MenuEntry>> {
    fun kind(e: MenuEntry) = if (e.icon == "delete" && e.label.contains("descarga", ignoreCase = true)) 1 else menuKind(e.icon)
    val out = ArrayList<MutableList<MenuEntry>>()
    var last = -1
    for (e in entries) {
        val k = kind(e)
        if (out.isEmpty() || k != last) out += ArrayList<MenuEntry>()
        out.last() += e
        last = k
    }
    return out
}

/** Opens the full player (provided by the scaffold). */
val LocalExpandPlayer = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/**
 * The side margin that keeps a page's column at most [max] wide, centred, on a tablet (16 on a
 * phone): as padding of a whole-width list, so the list still scrolls from anywhere (3.1.3).
 */
fun centredSide(width: androidx.compose.ui.unit.Dp, max: androidx.compose.ui.unit.Dp = 720.dp): androidx.compose.ui.unit.Dp =
    maxOf(16.dp, (width - max) / 2)



/** One button of an [ActionGroup]: [content] draws it with the given press source and modifier. */
class GroupButton(val label: String, val icon: String, val onClick: () -> Unit, val content: @Composable (MutableInteractionSource, Modifier) -> Unit)

/**
 * Material 3 Expressive's button group (Rubén, 16-dic: «quiero los elementos Material nuevos»):
 * the pressed button widens on a spring (15 %, as Google's) and the others move aside to make room,
 * as in Android 16. Unlike Google's, it widens into the row's free room and never squeezes the
 * others below what their words need (Google's cut «Aleatorio» to «Alea» on a phone): with no room
 * free it widens less. Does what the row of buttons did; only how it moves changes.
 */
@Composable
fun ActionGroup(buttons: List<GroupButton>, modifier: Modifier = Modifier, space: androidx.compose.ui.unit.Dp = 8.dp) {
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val sources = remember(buttons.size) { List(buttons.size) { MutableInteractionSource() } }
    val grow = sources.map { s ->
        val pressed by s.collectIsPressedAsState()
        animateFloatAsState(if (pressed && !reduce) 1f else 0f, spec, label = "groupGrow")
    }
    androidx.compose.ui.layout.Layout(
        content = { buttons.forEachIndexed { i, b -> b.content(sources[i], Modifier) } },
        modifier = modifier,
    ) { measurables, constraints ->
        val gap = space.roundToPx()
        val natural = measurables.map { it.maxIntrinsicWidth(constraints.maxHeight) }
        val room = if (constraints.hasBoundedWidth) constraints.maxWidth else natural.sum() + gap * (natural.size - 1)
        var free = (room - natural.sum() - gap * (natural.size - 1)).coerceAtLeast(0)
        val widths = natural.mapIndexed { i, w ->
            // (Never below what it needs: the spring overshoots on its way back.)
            val extra = (w * 0.15f * grow[i].value.coerceAtLeast(0f)).toInt().coerceAtMost(free)
            free -= extra
            w + extra
        }
        // Too narrow for them all (a narrow phone with large text): shared out, as before.
        val total = widths.sum() + gap * (widths.size - 1)
        val scale = if (total > room) (room - gap * (widths.size - 1)).toFloat() / widths.sum() else 1f
        val placeables = measurables.mapIndexed { i, m ->
            // (Never below 0: a panel of almost no width while it opens; review of 16-dic.)
            val w = (widths[i] * scale.coerceAtLeast(0f)).toInt().coerceAtLeast(0)
            m.measure(androidx.compose.ui.unit.Constraints.fixedWidth(w).copy(minHeight = 0, maxHeight = constraints.maxHeight))
        }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val used = placeables.sumOf { it.width } + gap * (placeables.size - 1)
        val width = maxOf(constraints.minWidth, used)
        layout(width, height) {
            var x = (width - used) / 2
            placeables.forEach { p -> p.placeRelative(x, (height - p.height) / 2); x += p.width + gap }
        }
    }
}
