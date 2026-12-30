package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.ui.Bricolage

/* The small pieces of Material's window for a PC (Rubén, 29-dic): measures for a mouse, not for a finger. */

/**
 * What plays, without the second it is at: a list of songs does not draw itself again with every tick
 * of the time. Only the time's bar and the lyrics read [com.rubengb.kalena.desktop.ui.LocalPlayerState].
 */
internal val LocalStill = androidx.compose.runtime.compositionLocalOf { com.rubengb.kalena.desktop.player.PlayerState() }

/** [content] with [LocalStill] kept from the window's player. */
@Composable
internal fun WithStill(content: @Composable () -> Unit) {
    val now = androidx.compose.runtime.rememberUpdatedState(com.rubengb.kalena.desktop.ui.LocalPlayerState.current)
    val still by remember { androidx.compose.runtime.derivedStateOf(androidx.compose.runtime.structuralEqualityPolicy()) { now.value.copy(positionMs = 0) } }
    Still({ still }, content)
}

/** (Apart, so only this reads it.) */
@Composable
private fun Still(state: () -> com.rubengb.kalena.desktop.player.PlayerState, content: @Composable () -> Unit) =
    remember { Tips() }.let { tips -> androidx.compose.runtime.CompositionLocalProvider(LocalStill provides state(), LocalTips provides tips) { Box { content(); Box(Modifier.matchParentSize()) { TipsShown(tips) } } } }

internal val S @Composable get() = MaterialTheme.colorScheme

internal fun pcStyle(size: Int, w: FontWeight = FontWeight.Normal, c: Color = Color.Unspecified) = TextStyle(
    fontFamily = Bricolage, fontSize = size.sp, fontWeight = w, color = c, lineHeight = (size * 1.28f).sp, letterSpacing = if (size >= 20) (-0.03).em else 0.em,
)

@Composable
internal fun T(t: String, size: Int = 13, w: FontWeight = FontWeight.Normal, c: Color = S.onSurface, m: Modifier = Modifier, lines: Int = 1, align: TextAlign? = null, under: Boolean = false) =
    Text(t, m, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align, style = pcStyle(size, w, c), textDecoration = if (under) TextDecoration.Underline else null)

@Composable
internal fun I(i: ImageVector, size: Int = 18, c: Color = S.onSurfaceVariant, m: Modifier = Modifier) = Icon(i, null, m.size(size.dp), c)

/**
 * A click with the mouse that leaves the keyboard where it was: the space goes on being play and
 * pause after pressing any button of the window. A field being written in lets go.
 */
@Composable
internal fun Modifier.tap(label: String? = null, enabled: Boolean = true, hand: Boolean = true, source: MutableInteractionSource? = null, onClick: () -> Unit): Modifier {
    val focus = LocalFocusManager.current
    return focusProperties { canFocus = false }
        .clickable(source ?: remember { MutableInteractionSource() }, null, enabled, onClickLabel = label) { focus.clearFocus(); onClick() }
        .then(if (hand && enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier)
}

/** The name of the button the pointer rests on: said by the window ([TipsShown]), one at a time. */
internal class Tips {
    class Said(val text: String, val at: androidx.compose.ui.geometry.Rect, val above: Boolean)
    var said by mutableStateOf<Said?>(null)
}
internal val LocalTips = androidx.compose.runtime.staticCompositionLocalOf { Tips() }

/**
 * What a button without words does, when the pointer stays on it. Only drawn: in a window of its own, as
 * Compose's, it took the click meant for what was under it (Rubén, 30-dic: «a veces no hace caso»).
 */
@Composable
internal fun Tip(text: String, above: Boolean = true, content: @Composable () -> Unit) {
    val tips = LocalTips.current
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    var place by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    // Pressed: it goes, and does not come out again until the pointer comes back.
    var pressed by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(text)
    LaunchedEffect(hover, pressed) {
        if (!hover) { pressed = false; return@LaunchedEffect }
        if (pressed) return@LaunchedEffect
        kotlinx.coroutines.delay(550)
        val at = place?.takeIf { it.isAttached } ?: return@LaunchedEffect
        val mine = Tips.Said(now, at.boundsInRoot(), above)
        tips.said = mine
        try { kotlinx.coroutines.awaitCancellation() } finally { if (tips.said === mine) tips.said = null }
    }
    Box(Modifier.onGloballyPositioned { place = it }.hoverable(source).pointerInput(Unit) {
        awaitPointerEventScope { while (true) if (awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).type == androidx.compose.ui.input.pointer.PointerEventType.Press) pressed = true }
    }) { content() }
}

/** The name said now, over everything of the window and touching nothing. */
@Composable
private fun TipsShown(tips: Tips) = androidx.compose.ui.layout.Layout({
    tips.said?.let {
        Box(Modifier.shadow(8.dp, RoundedCornerShape(7.dp)).clip(RoundedCornerShape(7.dp)).background(S.surfaceContainerHighest).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(7.dp)).padding(horizontal = 9.dp, vertical = 5.dp)) { T(it.text, 12) }
    }
}) { m, c ->
    val p = m.firstOrNull()?.measure(c.copy(minWidth = 0, minHeight = 0))
    layout(c.maxWidth, c.maxHeight) {
        val s = tips.said
        if (p != null && s != null) {
            val gap = 6.dp.roundToPx()
            val up = s.at.top.toInt() - gap - p.height
            val down = s.at.bottom.toInt() + gap
            val y = if (s.above) (if (up >= 0) up else down) else if (down + p.height <= c.maxHeight) down else up
            p.place((s.at.center.x.toInt() - p.width / 2).coerceIn(gap, (c.maxWidth - p.width - gap).coerceAtLeast(gap)), y)
        }
    }
}

/** An icon to press: 32 of side, a soft background with the pointer over it. */
@Composable
internal fun Tool(
    icon: ImageVector, label: String, size: Int = 18, side: Dp = 32.dp, on: Boolean = false, enabled: Boolean = true, tint: Color? = null, above: Boolean = true,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) = Tip(label, above) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, tween(90), label = "tool")
    Box(
        modifier.size(side).clip(RoundedCornerShape(9.dp)).background(if (hover && enabled) S.onSurface.copy(alpha = 0.08f) else Color.Transparent)
            .hoverable(source).tap(label, enabled, source = source, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        I(icon, size, (tint ?: if (on) S.primary else if (hover) S.onSurface else S.onSurfaceVariant).copy(alpha = if (enabled) 1f else 0.35f), Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
    }
}

/** A button with words, 30 high: [main] in the cover's colour. */
@Composable
internal fun Btn(icon: ImageVector?, text: String, main: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val back = if (main) S.primary else S.surfaceContainerHighest
    Row(
        Modifier.height(30.dp).alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(9.dp)).background(back).background(if (hover && enabled) Color.White.copy(alpha = 0.1f) else Color.Transparent)
            .hoverable(source).tap(text, enabled, source = source, onClick = onClick).padding(start = if (icon != null) 10.dp else 14.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { I(icon, 16, if (main) S.onPrimary else S.onSurface); Spacer(Modifier.width(6.dp)) }
        T(text, 12, FontWeight.Bold, if (main) S.onPrimary else S.onSurface)
    }
}

/** The round play button that comes out over a cover, or the one of the player. */
@Composable
internal fun PlayDot(label: String, icon: ImageVector, side: Dp = 34.dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    val grow by animateFloatAsState(if (hover) 1.07f else 1f, tween(110), label = "dot")
    Box(
        modifier.graphicsLayer { scaleX = grow; scaleY = grow }.size(side).clip(CircleShape).background(S.primary).hoverable(source).tap(label, source = source, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { I(icon, (side.value * 0.56f).toInt(), S.onPrimary) }
}

/** A key's name, small («Ctrl K»). */
@Composable
internal fun KeyCap(t: String) = Box(Modifier.clip(RoundedCornerShape(4.dp)).background(S.surfaceContainerHighest).padding(horizontal = 6.dp, vertical = 1.dp)) { T(t, 11, FontWeight.Medium, S.onSurfaceVariant) }

/** A bar to drag: 4 thick, its knob only with the pointer over it. [onDone] when it is let go. */
@Composable
internal fun PcSlider(fraction: Float, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, colour: Color = S.primary, rest: Color = S.surfaceContainerHighest, live: Boolean = false, onChange: (Float) -> Unit, onDone: () -> Unit = {}) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    var dragged by remember { mutableStateOf<Float?>(null) }
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val knob = S.onSurface
    val f = (dragged ?: fraction).coerceIn(0f, 1f)
    androidx.compose.foundation.Canvas(
        modifier.height(16.dp).hoverable(source).then(if (enabled) Modifier.pointerHoverIcon(PointerIcon.Hand) else Modifier).semantics { contentDescription = label }
            .pointerInput(enabled, live) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                    down.consume()
                    dragged = at(down.position.x)
                    if (live) change(dragged!!)
                    try {
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            c.consume()
                            dragged = at(c.position.x)
                            if (live) change(dragged!!)
                        }
                        dragged?.let { if (!live) change(it) }
                        done()
                    } finally {
                        dragged = null
                    }
                }
            },
    ) {
        val h = 4.dp.toPx()
        val y = size.height / 2
        val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
        drawRoundRect(rest, androidx.compose.ui.geometry.Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size(size.width, h), r)
        if (f > 0f) drawRoundRect(colour, androidx.compose.ui.geometry.Offset(0f, y - h / 2), androidx.compose.ui.geometry.Size((size.width * f).coerceAtLeast(h), h), r)
        if (enabled && (hover || dragged != null)) drawCircle(knob, 6.dp.toPx(), androidx.compose.ui.geometry.Offset((size.width * f).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx()), y))
    }
}

/** A small field to filter the list open (Ctrl+F puts the writing in it). */
@Composable
internal fun FilterField(value: String, hint: String, icon: ImageVector, asked: Int, modifier: Modifier = Modifier, onWriting: (Boolean) -> Unit = {}, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val first = remember { asked }
    LaunchedEffect(asked) { if (asked != first) runCatching { focus.requestFocus() } }
    val manager = LocalFocusManager.current
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { onWriting(false) } }
    Row(modifier.height(30.dp).clip(RoundedCornerShape(8.dp)).background(S.surfaceContainerHigh).padding(start = 9.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        I(icon, 15); Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) T(hint, 12, c = S.onSurfaceVariant)
            BasicTextField(value, onChange, Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { onWriting(it.isFocused) }.onPreviewKeyEvent { e ->
                // Intro and Esc go back to the list.
                if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter || e.key == Key.Escape)) { manager.clearFocus(); true } else false
            }.semantics { contentDescription = hint }, singleLine = true, textStyle = pcStyle(12, c = S.onSurface), cursorBrush = SolidColor(S.primary))
        }
        if (value.isNotEmpty()) Tool(Icons.Rounded.Close, "Quitar el filtro", 13, 24.dp) { onChange("") }
    }
}

@Composable
internal fun Waiting(m: Modifier = Modifier) = Box(m.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), S.primary, 2.dp) }

/** A page with nothing in it: why, and what to do. */
@Composable
internal fun Empty(text: String, sub: String? = null, button: String? = null, onClick: () -> Unit = {}) = Column(Modifier.fillMaxSize().padding(48.dp), Arrangement.Center, Alignment.CenterHorizontally) {
    T(text, 16, FontWeight.Bold, lines = 2, align = TextAlign.Center)
    if (sub != null) { Spacer(Modifier.height(4.dp)); T(sub, 13, c = S.onSurfaceVariant, lines = 3, align = TextAlign.Center) }
    if (button != null) { Spacer(Modifier.height(14.dp)); Btn(null, button, true, onClick = onClick) }
}

/** A row that a list repeats: its background with the pointer over it, or chosen. */
/** ([slides]: what marks it chosen is drawn apart, going from one to another.) */
@Composable
internal fun Modifier.rowBack(hover: Boolean, on: Boolean, corner: Dp = 8.dp, slides: Boolean = false): Modifier =
    clip(RoundedCornerShape(corner)).background(if (on && !slides) S.primaryContainer else if (hover && !on) S.onSurface.copy(alpha = 0.06f) else Color.Transparent)

/** Words that open something: underlined with the pointer over them. */
@Composable
internal fun LinkText(t: String, size: Int = 13, c: Color = S.onSurfaceVariant, w: FontWeight = FontWeight.Normal, m: Modifier = Modifier, onClick: (() -> Unit)?) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    if (onClick == null) T(t, size, w, c, m)
    else T(t, size, w, if (hover) S.onSurface else c, m.hoverable(source).tap(t, onClick = onClick), under = hover)
}

internal val NoPadding = PaddingValues(0.dp)
