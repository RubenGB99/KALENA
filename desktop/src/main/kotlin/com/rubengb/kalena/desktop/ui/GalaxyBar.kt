package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import dev.chrisbanes.haze.blur.hazeBlur
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.player.Repeat
import kotlin.math.roundToInt

/*
 * Galaxy's bar at the bottom on Windows (Jorge's review of Windows 1.4.0, «Nueva distribución»):
 * dark frosted glass all along the window, the pages passing under it; the bar of time in the
 * cover's colour; Galaxy's controls and animations from the phone; the volume opening as a pill
 * growing to the left. A station has no bar of time («● EN DIRECTO»), no shuffle, no repeat and
 * no full player, and its middle button is Stop.
 */

/** How tall the bar is, and the room the pages leave under their lists for it. */
val PLAYER_BAR = 120.dp
val LocalBottomInset = androidx.compose.runtime.staticCompositionLocalOf { 0.dp }

/** The floating bar (Jorge's list of 8-nov): its gap to the window's sides and bottom, its corners. */
val FLOATING_BAR_SIDE = 24.dp
val FLOATING_BAR_BOTTOM = 14.dp
val FLOATING_BAR_CORNER = 18.dp

/**
 * The pages under the bar (Shell draws them into it with `hazeSource`), so the bar blurs them:
 * real frosted glass, not only a tint (Jorge's review of Windows 1.5.0: covers and texts showed
 * sharp through the bar). Null where nothing is under it (the full player): the tint alone.
 */
val LocalBarHaze = androidx.compose.runtime.staticCompositionLocalOf<dev.chrisbanes.haze.HazeState?> { null }

/**
 * The player at the bottom. [full]: over the full player (what plays is already big there, so the
 * left side is empty).
 */
@Composable
fun PlayerBar(app: AppState, full: Boolean = false, onLyrics: () -> Unit = {}, onQueue: () -> Unit = {}, modifier: Modifier = Modifier, floating: Boolean = false) {
    val state = LocalPlayerState.current
    val song = state.current?.let { com.rubengb.kalena.desktop.data.Radio.shown(it, state.liveTitle) }
    val radio = com.rubengb.kalena.desktop.data.Radio.isRadio(song?.id)
    val p = app.player
    // Material (one distribution for both, 23-nov): its primary for the time, its container for the glass.
    val scheme = LocalLook.current.scheme
    val tone = scheme?.primary ?: barTone(coverColour(app.images, song?.art))
    val barColour by animateColorAsState(tone, tween(800), label = "barColour")
    val black = GalaxyBlack
    val glassTint = scheme?.surfaceContainerHigh ?: Color(0xFF141414)
    val glass = LocalBarHaze.current?.let { haze ->
        Modifier.hazeBlur(
            dev.chrisbanes.haze.HazeInput.Sources(haze),
            style = dev.chrisbanes.haze.blur.HazeBlurStyle {
                backgroundColor(black)
                colorEffects(listOf(dev.chrisbanes.haze.blur.HazeColorEffect.tint(glassTint.copy(alpha = if (scheme != null) 0.82f else GLASS_TINT))))
                blurRadius(GLASS_BLUR)
                noiseFactor(0.04f)
                fallbackColorEffect(dev.chrisbanes.haze.blur.HazeColorEffect.tint(glassTint.copy(alpha = 0.9f)))
            },
        )
    } ?: Modifier.background(glassTint.copy(alpha = 0.75f))
    Column(
        modifier.fillMaxWidth().height(PLAYER_BAR)
            .drawBehind {
                // A soft shade upwards and the glass's light edge on top.
                if (!floating) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.4f)), startY = -30.dp.toPx(), endY = 0f), Offset(0f, -30.dp.toPx()), Size(size.width, 30.dp.toPx()))
            }
            // Floating over the pages (Jorge's list of 8-nov): a little shorter and higher, its
            // corners slightly round.
            .then(if (floating) Modifier.clip(RoundedCornerShape(if (scheme != null) 28.dp else FLOATING_BAR_CORNER)) else Modifier)
            .then(glass)
            // Galaxy's glass light on top (Material's surface has none).
            .then(if (scheme != null) Modifier else Modifier.background(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.04f), 0.45f to Color.Transparent))
                .drawBehind { drawRect(Color.White.copy(alpha = 0.1f), size = Size(size.width, 1.dp.toPx())) })
            // A click on the glass does not fall through to the page under it.
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(start = 28.dp, end = 28.dp, bottom = 6.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(34.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (radio) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { LiveChip() }
            } else {
                val time = Fluent.style(13, color = scheme?.onSurfaceVariant ?: Color(0xFFD8D2CC))
                Text(clock(state.positionMs), style = time, modifier = Modifier.width(40.dp))
                val f = if (state.durationMs > 0) state.positionMs.toFloat() / state.durationMs else 0f
                TimeBar(f, barColour, { x -> if (state.durationMs > 0) p?.seek((x * state.durationMs).toLong()) }, Modifier.weight(1f))
                Text(clock(state.durationMs), style = time, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!full && song != null) {
                    // The cover shows itself big (Jorge's review of Windows 1.5.0, as Spotify's); the full
                    // player opens with its button at the right. A station's goes to Radio.
                    Cover(
                        app.images, song.art, 160,
                        Modifier.size(72.dp).clip(coverCorner(6.dp, 14.dp))
                            .clickable(onClickLabel = if (radio) "Ir a Radio" else "Ver la carátula en grande") {
                                if (radio) app.go(Route.Radio) else app.zoomed = ZoomedPicture(song.art, "Carátula de ${song.album ?: song.title}")
                            }
                            .pointerHoverIcon(PointerIcon.Hand),
                        shape = coverCorner(6.dp, 14.dp), description = "Carátula de ${song.album ?: song.title}",
                    )
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = Fluent.style(18, FontWeight.SemiBold, GalaxyText), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub = if (radio) song.artistLine else listOfNotNull(song.artistLine.ifBlank { null }, song.album?.ifBlank { null }).joinToString(" · ")
                        Text(sub, style = Fluent.style(13, color = GalaxyTextSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // Kalena Connect: the music of another device, controlled from here.
                        app.connect.controlled?.let { Text("Sonando en «${it.name}»", style = Fluent.style(12, FontWeight.SemiBold, GalaxyAccent), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                } else if (song == null) {
                    Text(app.connect.controlled?.let { "Controlando «${it.name}»: elige una canción" } ?: app.playerProblem ?: "Elige una canción para empezar", style = Fluent.style(14, color = GalaxyTextSecondary))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                if (!radio) ShuffleButton(state.shuffle, enabled = song != null) { p?.toggleShuffle() }
                SkipButton(next = false, enabled = song != null) { p?.previous() }
                PlayButton(state.playing, radio, enabled = song != null) { p?.togglePause() }
                SkipButton(next = true, enabled = song != null) { p?.next() }
                if (!radio) RepeatButton(state.repeat, enabled = song != null) { p?.cycleRepeat() }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                VolumePill(app, state.volume)
                if (!radio) {
                    if (full) BarButton(Icons.Rounded.CloseFullscreen, "Salir del reproductor completo", enabled = true) { app.fullPlayer = false }
                    else BarButton(Icons.Rounded.OpenInFull, "Reproductor completo", enabled = song != null) { app.fullPlayer = true }
                }
                // Always there: «Reproducir en» works with nothing playing too (Kalena Connect).
                MoreMenu(app, radio || song == null, onLyrics = onLyrics, onQueue = onQueue, enabled = true)
            }
        }
    }
}

/** How much the glass blurs what passes under it, and its dark tint over the blur (as Windows' taskbar). */
private val GLASS_BLUR = 30.dp
private const val GLASS_TINT = 0.62f

/** The bar of time's colour: the cover's hue, vivid and bright enough on dark (the design's); greys light grey. */
internal fun barTone(c: Color?): Color {
    val colour = c ?: return Color(0xFFE6E6E6)
    val r = colour.red
    val g = colour.green
    val b = colour.blue
    val mx = maxOf(r, g, b)
    val mn = minOf(r, g, b)
    val d = mx - mn
    var h = 0f
    if (d > 0f) h = when (mx) {
        r -> ((g - b) / d) % 6f
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    h = (h * 60f + 360f) % 360f
    val sat = if (mx > 0f) d / mx else 0f
    val ss = if (sat < 0.12f) 0f else (sat * 1.3f).coerceIn(0.5f, 0.85f)
    val vv = 0.9f
    val cc = vv * ss
    val x = cc * (1f - kotlin.math.abs(((h / 60f) % 2f) - 1f))
    val m = vv - cc
    val (r1, g1, b1) = when {
        h < 60f -> Triple(cc, x, 0f)
        h < 120f -> Triple(x, cc, 0f)
        h < 180f -> Triple(0f, cc, x)
        h < 240f -> Triple(0f, x, cc)
        h < 300f -> Triple(x, 0f, cc)
        else -> Triple(cc, 0f, x)
    }
    return Color(r1 + m, g1 + m, b1 + m)
}

/** «● EN DIRECTO» where the bar of time goes. */
@Composable
private fun LiveChip() {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 12.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "En directo" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE5484D)))
        Text("EN DIRECTO", style = Fluent.style(12, FontWeight.SemiBold, GalaxyText).copy(letterSpacing = 1.5.sp))
    }
}

/**
 * The bar of time (the design's): a 4 dp line, the played part in [colour], and a round knob of
 * [colour] with a white ring and a glow of its colour; clicked or dragged anywhere.
 */
@Composable
private fun TimeBar(fraction: Float, colour: Color, onSeek: (Float) -> Unit, modifier: Modifier) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = (dragging ?: fraction).coerceIn(0f, 1f)
    val seekNow by rememberUpdatedState(onSeek)
    Canvas(
        modifier.height(20.dp)
            .pointerInput(Unit) { detectTapGestures { pt -> seekNow((pt.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { pt -> dragging = (pt.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragging?.let { seekNow(it) }; dragging = null },
                    onDragCancel = { dragging = null },
                ) { change, _ ->
                    change.consume()
                    dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = "Barra de tiempo: ${(shown * 100).roundToInt()} %" },
    ) {
        val mid = size.height / 2f
        val line = 4.dp.toPx()
        val radius = CornerRadius(line / 2f)
        drawRoundRect(Color.White.copy(alpha = 0.22f), Offset(0f, mid - line / 2f), Size(size.width, line), radius)
        val x = size.width * shown
        if (x > 0f) drawRoundRect(colour, Offset(0f, mid - line / 2f), Size(x, line), radius)
        val knob = 8.dp.toPx()
        drawCircle(
            Brush.radialGradient(0f to colour.copy(alpha = 0.55f), 1f to Color.Transparent, center = Offset(x, mid), radius = knob + 10.dp.toPx()),
            radius = knob + 10.dp.toPx(), center = Offset(x, mid),
        )
        drawCircle(colour, knob, Offset(x, mid))
        drawCircle(Color.White, knob - 1.25.dp.toPx(), Offset(x, mid), style = Stroke(2.5.dp.toPx()))
    }
}

// ------------------------------------------------------------------------------ Buttons

/** A round button of the bar (44, no background until the pointer is over it), bouncing when pressed. */
@Composable
private fun BarButton(icon: ImageVector, label: String, enabled: Boolean, size: Dp = 44.dp, tint: Color = GalaxyText, iconModifier: Modifier = Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        Modifier.pressBounce(press).size(size).clip(CircleShape)
            .background(if (hovered && enabled) Color.White.copy(alpha = 0.08f) else Color.Transparent)
            .hoverable(hover)
            .clickable(interactionSource = press, indication = null, enabled = enabled, onClickLabel = label, onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.36f), modifier = iconModifier.size(if (size > 42.dp) 24.dp else 22.dp))
    }
}

/** Shuffle: in the accent when on; it «jumps» when touched. */
@Composable
private fun ShuffleButton(on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val pop = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    val reduce = LocalLook.current.reduceMotion
    LaunchedEffect(taps) {
        if (taps == 0 || reduce) return@LaunchedEffect
        pop.snapTo(0f)
        pop.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
    }
    BarButton(
        Icons.Rounded.Shuffle, if (on) "Desactivar aleatorio" else "Aleatorio", enabled, size = 42.dp,
        tint = if (on) GalaxyAccent else GalaxyText,
        iconModifier = Modifier.graphicsLayer {
            val t = pop.value
            val k = 1f + 0.22f * kotlin.math.sin(t * Math.PI.toFloat())
            scaleX = k; scaleY = k
        },
    ) { taps++; onClick() }
}

/** Repeat: in the accent when on, a «1» on it for one song; half a turn when touched. */
@Composable
private fun RepeatButton(repeat: Repeat, enabled: Boolean, onClick: () -> Unit) {
    val spin = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    val reduce = LocalLook.current.reduceMotion
    LaunchedEffect(taps) {
        if (taps == 0 || reduce) return@LaunchedEffect
        spin.snapTo(0f)
        spin.animateTo(1f, tween(360, easing = FastOutSlowInEasing))
    }
    val label = when (repeat) { Repeat.OFF -> "Repetir"; Repeat.ALL -> "Repetir una"; Repeat.ONE -> "No repetir" }
    Box {
        BarButton(
            Icons.Rounded.Repeat, label, enabled, size = 42.dp,
            tint = if (repeat != Repeat.OFF) GalaxyAccent else GalaxyText,
            iconModifier = Modifier.graphicsLayer {
                val t = spin.value
                // Ends where it began (the icon is the same after half a turn).
                rotationZ = if (t >= 1f) 0f else 180f * t
                val k = 1f + 0.15f * kotlin.math.sin(t * Math.PI.toFloat())
                scaleX = k; scaleY = k
            },
        ) { taps++; onClick() }
        if (repeat == Repeat.ONE) Text("1", style = Fluent.style(10, FontWeight.SemiBold, GalaxyAccent), modifier = Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 6.dp))
    }
}

/**
 * Previous / next on a translucent circle (50), Galaxy's own icon: the arrow and the bar; touched,
 * the arrow goes into the bar («se la traga») and a new one comes from behind.
 */
@Composable
private fun SkipButton(next: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val swap = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    val reduce = LocalLook.current.reduceMotion
    LaunchedEffect(taps) {
        if (taps == 0 || reduce) return@LaunchedEffect
        swap.snapTo(0f)
        swap.animateTo(1f, tween(340, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)))
    }
    val label = if (next) "Siguiente" else "Anterior"
    Box(
        Modifier.pressBounce(press).size(50.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
            .clickable(interactionSource = press, indication = null, enabled = enabled, onClickLabel = label) { taps++; onClick() }
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (enabled) GalaxyText else GalaxyText.copy(alpha = 0.36f)
        Canvas(Modifier.size(28.dp).graphicsLayer { if (!next) scaleX = -1f }) { skipIcon(swap.value, tint) }
    }
}

/** Galaxy's «next» drawn on a 24 grid: the bar at 16–18 and the arrow; [t] 0 → 1 the arrow's swap. */
private fun DrawScope.skipIcon(t: Float, tint: Color) {
    val u = size.minDimension / 24f
    drawRoundRect(tint, Offset(16f * u, 6f * u), Size(2f * u, 12f * u), CornerRadius(u))
    val arrow = Path().apply {
        moveTo(7.2f * u, 7.8f * u)
        lineTo(7.2f * u, 16.2f * u)
        lineTo(13.2f * u, 12f * u)
        close()
    }
    fun drawArrow(alpha: Float) {
        drawPath(arrow, tint.copy(alpha = tint.alpha * alpha))
        drawPath(arrow, tint.copy(alpha = tint.alpha * alpha), style = Stroke(1.6f * u, join = StrokeJoin.Round))
    }
    // The old one goes into the bar (only what is left of it is seen)…
    clipRect(right = 16f * u) {
        translate(left = 10f * u * t) { drawArrow(1f) }
    }
    // …and the new one comes from behind, growing.
    val k = 0.3f + 0.7f * t
    translate(left = -6f * u * (1f - t)) {
        scale(k, k, pivot = Offset(9.6f * u, 12f * u)) { drawArrow((t / 0.35f).coerceIn(0f, 1f)) }
    }
}

/**
 * Play / pause (Stop for a station) on a bigger translucent circle (66); the icon going out to the
 * right, small, as the new one comes from the left, growing.
 */
@Composable
private fun PlayButton(playing: Boolean, radio: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val reduce = LocalLook.current.reduceMotion
    val icon = when {
        !playing -> Icons.Rounded.PlayArrow
        radio -> Icons.Rounded.Stop
        else -> Icons.Rounded.Pause
    }
    val label = when {
        !playing && radio -> "Escuchar en directo"
        !playing -> "Reproducir"
        radio -> "Detener"
        else -> "Pausa"
    }
    Box(
        Modifier.pressBounce(press).size(66.dp).clip(if (LocalLook.current.scheme != null) RoundedCornerShape(22.dp) else CircleShape)
            .background(LocalLook.current.scheme?.let { if (enabled) it.primary else it.onSurface.copy(alpha = 0.12f) } ?: Color.White.copy(alpha = 0.16f))
            .clickable(interactionSource = press, indication = null, enabled = enabled, onClickLabel = label, onClick = onClick)
            .pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = {
                val spec = tween<Float>(if (reduce) 0 else 360, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))
                val move = tween<androidx.compose.ui.unit.IntOffset>(if (reduce) 0 else 360, easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f))
                (fadeIn(spec) + scaleIn(spec, initialScale = 0.2f) + slideInHorizontally(move) { -(it * 0.38f).roundToInt() }) togetherWith
                    (fadeOut(spec) + scaleOut(spec, targetScale = 0.5f) + slideOutHorizontally(move) { (it * 0.3f).roundToInt() })
            },
            label = "playIcon",
        ) { shown ->
            val on = LocalLook.current.scheme?.onPrimary ?: GalaxyText
            Icon(shown, null, tint = if (enabled) on else GalaxyText.copy(alpha = 0.36f), modifier = Modifier.size(32.dp))
        }
    }
}

// ------------------------------------------------------------------------------- Volume

/**
 * The volume (the design's): its icon; a click opens it as a pill growing to the left with the
 * number and the slider, with a bounce and no blinking; another click closes it.
 */
@Composable
private fun VolumePill(app: AppState, volume: Int) {
    var open by remember { mutableStateOf(false) }
    val reduce = LocalLook.current.reduceMotion
    val width by animateDpAsState(
        if (open) 44.dp + VOLUME_INSIDE else 44.dp,
        if (reduce) tween(0) else tween(if (open) 420 else 300, delayMillis = if (open) 0 else 80, easing = if (open) CubicBezierEasing(0.34f, 1.32f, 0.5f, 1f) else FastOutSlowInEasing),
        label = "volumeWidth",
    )
    val inside by animateFloatAsState(
        if (open) 1f else 0f,
        if (reduce) tween(0) else tween(if (open) 240 else 120, delayMillis = if (open) 120 else 0),
        label = "volumeInside",
    )
    val bg by animateColorAsState(if (open) Color.White.copy(alpha = 0.12f) else Color.Transparent, tween(250), label = "volumeBg")
    val icon = when {
        volume == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
        volume < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }
    Row(
        Modifier.height(44.dp).width(width).clip(RoundedCornerShape(22.dp)).background(bg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        // What is inside keeps its own width while the pill grows over it: nothing squeezes or jumps.
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
            Row(
                Modifier.wrapContentWidth(Alignment.End, unbounded = true).width(VOLUME_INSIDE).fillMaxHeight()
                    .graphicsLayer { alpha = inside; translationX = (1f - inside) * 12.dp.toPx() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(16.dp))
                Text("$volume", style = Fluent.style(14, color = Color(0xFFD8D2CC)), textAlign = TextAlign.End, modifier = Modifier.width(26.dp))
                Spacer(Modifier.width(10.dp))
                if (open) VolumeSlider(volume / 100f, { app.player?.setVolume((it * 100).roundToInt()) }, { app.saveVolume(app.player?.state?.value?.volume ?: 100) }, Modifier.width(130.dp))
                else Spacer(Modifier.width(130.dp))
                Spacer(Modifier.width(8.dp))
            }
        }
        BarButton(icon, if (open) "Cerrar el volumen ($volume %)" else "Volumen $volume %", enabled = true) { open = !open }
    }
}

/** What the open volume holds: margin, number, gap, slider and margin. */
private val VOLUME_INSIDE = 190.dp

/** The volume's slider: a thin line in the accent with a white knob. */
@Composable
private fun VolumeSlider(fraction: Float, onChange: (Float) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    BoxWithConstraints(
        modifier.height(20.dp)
            .pointerInput(Unit) { detectTapGestures { pt -> change((pt.x / size.width).coerceIn(0f, 1f)); done() } }
            .pointerInput(Unit) {
                detectDragGestures(onDragEnd = { done() }) { c, _ ->
                    c.consume()
                    change((c.position.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = "Volumen: ${(fraction * 100).roundToInt()} %" },
        contentAlignment = Alignment.CenterStart,
    ) {
        val w = maxWidth
        val f = fraction.coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.22f)))
        Box(Modifier.width(w * f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(GalaxyAccent))
        Box(Modifier.padding(start = (w * f - 7.dp).coerceIn(0.dp, (w - 14.dp).coerceAtLeast(0.dp))).size(14.dp).clip(CircleShape).background(Color.White))
    }
}

// --------------------------------------------------------------------------------- More

/** «⋯»: Letra and Cola (not for a station), the mini player and where it plays. */
@Composable
private fun MoreMenu(app: AppState, radio: Boolean, onLyrics: () -> Unit, onQueue: () -> Unit, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarButton(Icons.Rounded.MoreHoriz, "Más opciones", enabled = enabled) { open = true }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = Color(0xFF2C2C2C)) {
            if (!radio) {
                DropdownMenuItem(text = { Text("Letra", style = Fluent.style(14)) }, leadingIcon = { Icon(Icons.Rounded.FormatQuote, null, tint = Fluent.text) },
                    onClick = { open = false; onLyrics() })
                DropdownMenuItem(text = { Text("Cola", style = Fluent.style(14)) }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = Fluent.text) },
                    onClick = { open = false; onQueue() })
            }
            DropdownMenuItem(text = { Text("Minirreproductor", style = Fluent.style(14)) }, leadingIcon = { Icon(Icons.Rounded.PictureInPictureAlt, null, tint = Fluent.text) },
                onClick = { open = false; app.miniShown = true })
            ConnectItems(app, GalaxyAccent) { open = false }
        }
    }
}
