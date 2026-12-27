package com.rubengb.kalena.ui.material

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.ui.player.OutputPlace
import com.rubengb.kalena.ui.player.rememberOutputPlaces
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/**
 * Where it sounds (3.16.15; Rubén, 26-dic, with a video of Apple Music's, chose «la 2»): a card over the
 * player's controls that grows out of its button and goes back into it. The place that sounds is big, with
 * its volume; the others, joined, are one touch away: the big one passes from one to the other and the card
 * stays. A touch outside, «atrás» or the place one was at closes it.
 *
 * [shown]: 0 the button … 1 the card. [area]: where it goes, at the foot. [from]: the button. Both in this box's px.
 */
@Composable
internal fun OutputCard(shown: () -> Float, open: Boolean, area: () -> Rect?, from: () -> Rect?, onTop: (Float) -> Unit, onClose: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val close by rememberUpdatedState(onClose)
    // (A second tap on the button, as the card comes, is not one on what grows over it.)
    val here by remember { androidx.compose.runtime.derivedStateOf { shown() > 0.5f } }
    Box(
        Modifier.fillMaxSize()
            // Nothing under it answers, and a touch outside closes it. (On its way out, what is under answers already.)
            .then(if (open) Modifier.pointerInput(Unit) { detectTapGestures { close() } } else Modifier),
    ) {
        val quiet = scheme.surfaceContainerHigh
        val button = scheme.surfaceContainerHighest
        Box(
            Modifier
                .layout { m, c ->
                    val a = area() ?: Rect(0f, 0f, c.maxWidth.toFloat(), c.maxHeight.toFloat())
                    val w = minOf(a.width - 32.dp.toPx(), 460.dp.toPx()).roundToInt().coerceAtLeast(1)
                    val p = m.measure(androidx.compose.ui.unit.Constraints(minWidth = w, maxWidth = w, maxHeight = (a.height * 0.74f).roundToInt().coerceAtLeast(1)))
                    val x = a.center.x - w / 2f
                    val y = a.bottom - p.height - 4.dp.toPx()
                    onTop(y)
                    layout(c.maxWidth, c.maxHeight) {
                        p.placeWithLayer(x.roundToInt(), y.roundToInt()) {
                            val t = shown().coerceIn(0f, 1.03f)
                            val b = from()?.translate(-x, -y) ?: Rect(p.width * 0.35f, p.height.toFloat(), p.width * 0.65f, p.height + 1f)
                            val r = Rect(mix(b.left, 0f, t), mix(b.top, 0f, t), mix(b.right, p.width.toFloat(), t), mix(b.bottom, p.height.toFloat(), t))
                            val round = mix(minOf(b.width, b.height) / 2f, 36.dp.toPx(), t.coerceAtMost(1f))
                            shape = CardShape(r, round)
                            clip = true
                            shadowElevation = 10.dp.toPx() * t.coerceIn(0f, 1f)
                            alpha = (t / 0.12f).coerceIn(0f, 1f)
                        }
                    }
                }
                .drawBehind { drawRect(lerp(button, quiet, shown().coerceIn(0f, 1f))) }
                // (A touch on the card itself is not one outside.)
                .pointerInput(Unit) { detectTapGestures { } }
                .deaf(!open || !here)
                .semantics { paneTitle = "Dónde suena" },
        ) {
            Box(Modifier.graphicsLayer { val t = ((shown() - 0.25f) / 0.55f).coerceIn(0f, 1f); alpha = t; translationY = (1f - t) * 28.dp.toPx() }) { OutputList(close = { close() }) }
        }
    }
}

private class CardShape(private val r: Rect, private val round: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        androidx.compose.ui.graphics.Outline.Rounded(RoundRect(r, CornerRadius(round)))
}

@Composable
private fun OutputList(close: () -> Unit) {
    val out = rememberOutputPlaces()
    // The one that sounds, first; while the card is open each keeps its place, whichever is chosen.
    val order = remember { ArrayList<String>() }
    remember(out.places.map { it.key }) { out.places.sortedByDescending { it.active }.forEach { if (it.key !in order) order += it.key }; 0 }
    val places = out.places.sortedBy { order.indexOf(it.key) }
    // Chosen and not there yet (another device takes a moment): shown at once, given up if it does not come.
    var going by remember { mutableStateOf<String?>(null) }
    val now = places.firstOrNull { it.active }?.key
    LaunchedEffect(now, going, out.moving, order.size) {
        if (going == null || out.moving) return@LaunchedEffect
        // There, or nowhere any more; else it has a moment, once nothing is on its way.
        if (now != going && places.any { it.key == going }) kotlinx.coroutines.delay(2_500)
        going = null
    }
    LaunchedEffect(going) { if (going != null) { kotlinx.coroutines.delay(15_000); going = null } }
    val big = going?.takeIf { g -> places.any { it.key == g } } ?: now
    // One that comes or goes with the card open does it little by little.
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val rows = remember { androidx.compose.runtime.mutableStateMapOf<String, OutputPlace>() }
    val states = remember { HashMap<String, androidx.compose.animation.core.MutableTransitionState<Boolean>>() }
    val began = remember { places.mapTo(HashSet()) { it.key } }
    fun state(key: String) = states.getOrPut(key) { androidx.compose.animation.core.MutableTransitionState(began.remove(key) || still) }
    androidx.compose.runtime.SideEffect { places.forEach { if (rows[it.key] != it) rows[it.key] = it } }
    val present = places.map { it.key }
    LaunchedEffect(present, still) {
        rows.keys.filter { it !in present }.forEach { k ->
            launch {
                state(k).targetState = false
                if (!still) androidx.compose.runtime.snapshotFlow { state(k).let { it.isIdle && !it.currentState } }.first { it }
                rows -= k; states -= k
            }
        }
    }
    val drawn = (places + rows.values.filter { it.key !in present }).sortedBy { order.indexOf(it.key) }
    androidx.compose.foundation.layout.BoxWithConstraints {
    val wanted = nameSizes(drawn, maxWidth)
    // (With a long name that comes or goes, the others change little by little.)
    val pace = if (still) snap<Float>() else spring(dampingRatio = 1f, stiffness = 400f)
    val row by animateFloatAsState(wanted.row.value, pace, label = "row")
    val inBig by animateFloatAsState(wanted.big.value, pace, label = "big")
    val less by animateFloatAsState(wanted.small.value, pace, label = "small")
    val sizes = NameSizes(row.sp, inBig.sp, less.sp, wanted.long)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        drawn.forEachIndexed { i, p ->
            androidx.compose.runtime.key(p.key) {
                val here = p.key in present
                val seen = remember { state(p.key) }
                seen.targetState = here
                androidx.compose.animation.AnimatedVisibility(
                    seen,
                    enter = androidx.compose.animation.expandVertically(spring(stiffness = 400f), Alignment.Top) + androidx.compose.animation.fadeIn(),
                    exit = androidx.compose.animation.shrinkVertically(spring(stiffness = 400f), Alignment.Top) + androidx.compose.animation.fadeOut(),
                ) { PlaceRow(
                    p, big = p.key == big, waiting = p.key == going, first = i == 0,
                    volume = out.volume, setVolume = out.setVolume, disconnect = out.disconnect?.takeIf { p.active },
                    known = out.volumeKnown, playing = out.playing, steps = out.steps, sizes = sizes,
                ) {
                    if (!here) return@PlaceRow
                    if (p.leaves) { p.pick(); close() }
                    else if (p.key == big) close()
                    else { if (p.key != "auto") going = p.key; p.pick() }
                } }
            }
        }
        val scheme = MaterialTheme.colorScheme
        Row(
            Modifier.padding(top = 3.dp).fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(6.dp, 6.dp, 24.dp, 24.dp)).background(scheme.surfaceContainerHighest)
                .clickable(role = Role.Button) { if (out.connectOther()) close() }.padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Add, null, Modifier.size(24.dp), scheme.primary)
            Fitted(OTHER, MaterialTheme.typography.titleMedium.copy(color = scheme.primary, fontSize = sizes.row), Modifier.weight(1f).padding(start = 18.dp, top = 8.dp, bottom = 8.dp))
        }
        // (Down with the card: by itself it came in sideways, cut.)
        androidx.compose.animation.AnimatedVisibility(
            out.hint != null,
            enter = androidx.compose.animation.expandVertically(spring(stiffness = 400f), Alignment.Top) + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically(spring(stiffness = 400f), Alignment.Top) + androidx.compose.animation.fadeOut(),
        ) {
            val said = remember { mutableStateOf("") }; out.hint?.let { said.value = it }
            Text(said.value, Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
    }
}

private const val OTHER = "Conectar otro aparato"

/** [small]: what it is and the volume, always less than the names. */
private class NameSizes(val row: androidx.compose.ui.unit.TextUnit, val big: androidx.compose.ui.unit.TextUnit, val small: androidx.compose.ui.unit.TextUnit, val long: Set<String>)

/**
 * One size for every name (Rubén, 27-dic: «¿por qué hay textos más grandes que otros según el dispositivo?»;
 * each got smaller by itself): the largest at which all are whole, in a row and in big, there with room for
 * «Desconectar». A name so long that it would leave them all tiny gets smaller alone.
 */
@Composable
private fun nameSizes(places: List<OutputPlace>, width: androidx.compose.ui.unit.Dp): NameSizes {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer(0)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val type = MaterialTheme.typography
    return remember(places.map { Triple(it.name, it.kind, it.far) }, width, density, type) {
        fun wide(text: String, style: androidx.compose.ui.text.TextStyle) = measurer.measure(text, style, softWrap = false, maxLines = 1, density = density).size.width.toFloat()
        val inner = width - 24.dp - 36.dp
        val name = type.titleMedium.copy(fontWeight = FontWeight(500)); val title = name.copy(fontWeight = FontWeight(700)); val what = type.bodyMedium
        val most = name.fontSize.value
        fun small(row: Float) = kotlin.math.floor(what.fontSize.value * row / most * 2f) / 2f
        // From an estimate down to where it is whole, measured: Android's large letters do not grow all in proportion.
        // (With some to spare: just at the edge, the text itself took half a point less.)
        val slack = with(density) { 3.dp.toPx() }
        fun fit(max: Float, room: Float, wide: (Float) -> Float): Float {
            var size = minOf(max, kotlin.math.ceil(max * room / wide(max).coerceAtLeast(1f) * 2f) / 2f)
            while (size > SMALLEST && wide(size) > room - slack) size -= 0.5f
            return size
        }
        fun all(max: Float, each: List<Float>) = minOf(max, each.filter { it > SMALLEST }.minOrNull() ?: max)
        with(density) {
            val inBig = places.map { p -> fit(type.titleLarge.fontSize.value, (inner - 48.dp - 28.dp - if (p.far) 48.dp else 0.dp).toPx()) { wide(p.name, title.copy(fontSize = it.sp)) } }
            // (The name and, beside it, what it is, get smaller together. In a row, never larger than in big.)
            val inRow = places.map { p -> fit(most, (inner - 24.dp - 28.dp).toPx()) { wide(p.name, name.copy(fontSize = it.sp)) + (p.kind?.let { k -> wide(k, what.copy(fontSize = small(it).sp)) } ?: 0f) } }
            val long = places.filterIndexed { i, _ -> inBig[i] <= SMALLEST || inRow[i] <= SMALLEST || places[i].name.length > 26 }.map { it.name }.toSet()
            val big = all(type.titleLarge.fontSize.value, inBig.filterIndexed { i, _ -> places[i].name !in long })
            val row = minOf(big, all(most, inRow.filterIndexed { i, _ -> places[i].name !in long } + fit(most, (inner - 24.dp - 18.dp).toPx()) { wide(OTHER, name.copy(fontSize = it.sp)) }))
            NameSizes(row.sp, big.sp, small(row).sp, long)
        }
    }
}

/** A name that would have to be this small, or less, is not one to go by. */
private const val SMALLEST = 11.5f

/** One line, whole: smaller if it has to be. */
@Composable
private fun Fitted(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier, max: androidx.compose.ui.unit.TextUnit = style.fontSize, min: androidx.compose.ui.unit.TextUnit = 9.sp) =
    androidx.compose.foundation.text.BasicText(text, modifier, style, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = min, maxFontSize = max, stepSize = 0.5.sp))

/** A place: a row, or, if it sounds there, big and in colour with its volume; it grows from one to the other. */
@Composable
private fun PlaceRow(p: OutputPlace, big: Boolean, waiting: Boolean, first: Boolean, volume: Float, setVolume: (Float, Boolean) -> Unit, disconnect: (() -> Unit)?, known: Boolean = true, playing: Boolean? = true, steps: Int, sizes: NameSizes, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val k by animateFloatAsState(if (big) 1f else 0f, if (still) snap() else spring(dampingRatio = 0.9f, stiffness = 320f), label = "place")
    val t = k.coerceIn(0f, 1f)
    val on = lerp(scheme.onSurface, scheme.onPrimary, t)
    val outer = mix(if (first) 24f else 6f, 26f, t).dp
    val inner = mix(6f, 26f, t).dp
    // Rubén, 27-dic: «el sonando aquí suena demasiado ambiguo»; he chose only the volume (that it plays
    // there is said by its size and colour). In words, for a screen reader and when it does not play.
    val state = if (waiting) "Conectando…" else if (playing == null) "Sin música" else if (playing) "Reproduciendo" else "En pausa"
    // Chosen at the foot of a long list, it grows out of sight: the list goes with it.
    val seen = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    var was by remember { mutableStateOf(big) }
    LaunchedEffect(big) { if (big && !was) { kotlinx.coroutines.delay(320); seen.bringIntoView() }; was = big }
    Column(
        Modifier.padding(top = if (first) 0.dp else mix(3f, 8f, t).dp, bottom = mix(0f, 5f, t).dp).fillMaxWidth()
            .bringIntoViewRequester(seen)
            .clip(RoundedCornerShape(outer, outer, inner, inner))
            .background(lerp(scheme.surfaceContainerHighest, scheme.primary, t))
            .clickable(role = Role.RadioButton, onClickLabel = if (big) "Cerrar" else "Escuchar aquí", onClick = onClick)
            .semantics { selected = big },
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = mix(58f, 80f, t).dp).padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            // (Its ground, not a cut: small, it took the tablet's corners off.)
            Box(Modifier.size(mix(24f, 48f, t).dp).background(scheme.onPrimary.copy(alpha = 0.14f * t), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                Icon(p.icon, null, Modifier.size(mix(24f, 26f, t).dp), on)
            }
            Column(Modifier.weight(1f).padding(start = 18.dp, end = 10.dp)) {
                // At its size exactly, step by step with the block; only a very long one finds its own.
                val at = androidx.compose.ui.unit.lerp(sizes.row, sizes.big, t)
                val style = MaterialTheme.typography.titleMedium.copy(color = on, fontWeight = if (t > 0.5f) FontWeight(700) else FontWeight(500), fontSize = at)
                if (p.name in sizes.long) Fitted(p.name, style, min = 11.sp)
                else androidx.compose.foundation.text.BasicText(p.name, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
                if (t > 0.02f) androidx.compose.foundation.text.BasicText(
                    listOfNotNull(state.takeIf { waiting || playing != true || !known }, "Volumen ${(volume * 100).roundToInt()} %".takeIf { known && !waiting }).joinToString(" · "),
                    Modifier.layout { m, c -> val q = m.measure(c); layout(q.width, (q.height * t).roundToInt()) { q.place(0, 0) } }.graphicsLayer { alpha = ((t - 0.4f) / 0.6f).coerceIn(0f, 1f) }
                        // (Read when it changes, not at each step of the volume, which the bar says itself.)
                        .clearAndSetSemantics { text = androidx.compose.ui.text.AnnotatedString(state); liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium.copy(color = scheme.onPrimary.copy(alpha = 0.8f)), maxLines = 1,
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = sizes.small, stepSize = 0.5.sp),
                )
            }
            if (t < 0.5f) p.kind?.let { Fitted(it, MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurfaceVariant, fontSize = sizes.small), Modifier.widthIn(max = 104.dp).graphicsLayer { alpha = (1f - 4f * t).coerceAtLeast(0f) }) }
            else if (disconnect != null) Box(
                Modifier.graphicsLayer { alpha = 2f * t - 1f }.size(48.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClickLabel = "Desconectar", onClick = disconnect).semantics { contentDescription = "Desconectar" },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.LinkOff, null, Modifier.size(24.dp), scheme.onPrimary) }
        }
        if (t > 0.02f) Box(
            Modifier.fillMaxWidth().layout { m, c -> val q = m.measure(c); layout(q.width, (q.height * t).roundToInt()) { q.place(0, 0) } }
                .graphicsLayer { alpha = ((t - 0.35f) / 0.65f).coerceIn(0f, 1f) },
        ) { VolumeBar(volume, p.name, enabled = big && !waiting, steps, setVolume, Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp)) }
    }
}

/** Material 3's slider with its handle: touch or drag anywhere on it. */
@Composable
private fun VolumeBar(value: Float, name: String, enabled: Boolean, steps: Int, set: (Float, Boolean) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val set2 by rememberUpdatedState(set)
    val now by rememberUpdatedState(value)
    var held by remember { mutableStateOf<Float?>(null) }
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    // The phone's own has a few levels (15 in his): the bar goes from one to the next, as the volume does.
    // It showed the 10 % under the finger and, let go, went by itself to the 7 % there really was (Rubén, 27-dic).
    fun level(v: Float) = if (steps > 0) (v * steps).roundToInt() / steps.toFloat() else v
    val aim = held?.let(::level) ?: value
    val eased by animateFloatAsState(aim, if (still || held != null && steps == 0) snap() else spring(dampingRatio = 1f, stiffness = if (held != null) 1600f else 500f), label = "volume")
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    if (steps > 0) LaunchedEffect(aim) { if (held != null) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentFrequentTick) }
    val thin by animateFloatAsState(if (held != null) 2f else 4f, label = "handle")
    Box(
        modifier.fillMaxWidth().height(48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Volumen de $name"
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, if (steps > 0) steps - 1 else 15)
                setProgress { v -> set2(v.coerceIn(0f, 1f), true); true }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val edge = 4.dp.toPx()
                fun at(x: Float) = ((x - edge) / (size.width - 2 * edge)).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val start = held ?: now
                    // (Whose volume it is, for the whole of the drag.)
                    val mine = set2
                    // (Up and down is the card scrolling; a tap, or sideways, the volume.)
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { c, _ -> c.consume() }
                    if (drag == null) {
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed) { up.consume(); mine(at(up.position.x), true) }
                        return@awaitEachGesture
                    }
                    // From where it is, not from where the finger is: it does not jump.
                    val off = if (kotlin.math.abs(at(down.position.x) - start) < 0.12f) start - at(down.position.x) else 0f
                    fun to(x: Float) = (at(x) + off).coerceIn(0f, 1f)
                    held = to(drag.position.x); mine(held!!, false)
                    try { horizontalDrag(drag.id) { c -> held = to(c.position.x); mine(held!!, false); c.consume() } }
                    finally { held?.let { mine(it, true) }; held = null }
                }
            }
            .drawBehind {
                val h = 28.dp.toPx(); val top = (size.height - h) / 2; val gap = 6.dp.toPx(); val r = h / 2; val s = 3.dp.toPx(); val w = thin.dp.toPx()
                val x = (eased * size.width).coerceIn(w / 2, size.width - w / 2)
                fun part(l: Float, e: Float, a: Float, b: Float, c: Color) { if (e - l > 1f) drawPath(Path().apply { addRoundRect(RoundRect(l, top, e, top + h, CornerRadius(minOf(a, e - l)), CornerRadius(minOf(b, e - l)), CornerRadius(minOf(b, e - l)), CornerRadius(minOf(a, e - l)))) }, c) }
                part(0f, x - gap, r, s, scheme.onPrimary)
                part(x + gap, size.width, s, r, scheme.onPrimary.copy(alpha = 0.24f))
                drawRoundRect(scheme.onPrimary, Offset(x - w / 2, 2.dp.toPx()), Size(w, size.height - 4.dp.toPx()), CornerRadius(w / 2))
            },
    )
}

/** Opening it takes about 0.55 s and closing 0.3 (measured in Rubén's video). */
internal suspend fun Animatable<Float, androidx.compose.animation.core.AnimationVector1D>.toOutput(open: Boolean, still: Boolean) {
    val to = if (open) 1f else 0f
    if (still) snapTo(to) else animateTo(to, if (open) spring(dampingRatio = 0.86f, stiffness = 240f, visibilityThreshold = 0.001f) else spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = 0.001f))
}

/** The same card on its own, where there is no player behind (Radio's page). */
@Composable
internal fun OutputCardDialog(onDismiss: () -> Unit) {
    val p = remember { Animatable(0f) }
    var open by remember { mutableStateOf(true) }
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    LaunchedEffect(open) { p.toOutput(open, still); if (!open) onDismiss() }
    androidx.compose.ui.window.Dialog({ open = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        var size by remember { mutableStateOf<Rect?>(null) }
        val density = androidx.compose.ui.platform.LocalDensity.current
        val foot = maxOf(with(density) { 32.dp.toPx() }, androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density) + with(density) { 8.dp.toPx() })
        Box(Modifier.fillMaxSize().layout { m, c -> val q = m.measure(c); size = Rect(0f, 0f, q.width.toFloat(), q.height - foot); layout(q.width, q.height) { q.place(0, 0) } }) {
            OutputCard({ p.value }, open, { size }, { null }, {}, { open = false })
        }
    }
}
