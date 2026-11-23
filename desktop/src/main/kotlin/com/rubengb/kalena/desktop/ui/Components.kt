package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Images
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/** A cover from Jellyfin (or a soft square with a note while there is none). */
@Composable
fun Cover(images: Images, art: Art?, size: Int, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(8.dp), description: String? = null) {
    // Jorge's list 1, point 3: when the song changes, the old picture goes at once (the new
    // one's, if it is already here, or the note) and the new one is asked for.
    val bitmap by produceState<ImageBitmap?>(art?.let { images.cached(it, size) }, art, size) {
        value = art?.let { images.cached(it, size) }
        if (art != null && value == null) value = images.load(art, size)
    }
    val scheme = LocalLook.current.scheme
    Box(modifier.clip(shape).background(scheme?.surfaceContainerHighest ?: Color(0xFF24262C)), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(b, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.MusicNote, null, tint = scheme?.onSurfaceVariant ?: Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
    }
}

/** The cover's colour, once read (null meanwhile). */
@Composable
fun coverColour(images: Images, art: Art?): Color? {
    val c by produceState<Color?>(null, art) { value = images.colour(art) }
    return c
}

/** A round button with an icon (the design's 44 px ones). */
@Composable
fun RoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    background: Color = Color.White.copy(alpha = 0.12f),
    tint: Color = Color.White,
    enabled: Boolean = true,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Box(
        modifier.size(size).clip(CircleShape)
            .background(if (hovered && enabled) lift(background) else background)
            .hoverable(hover)
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(iconSize))
    }
}

/** A colour a little lighter, for the pointer over a button. */
fun lift(c: Color): Color = if (c.alpha < 0.02f) Color.White.copy(alpha = 0.08f) else c.copy(alpha = (c.alpha + 0.08f).coerceAtMost(1f))

/** «Reproducir» (white) and «Aleatorio» (see-through) pills. */
@Composable
fun PillButton(text: String, icon: ImageVector?, onClick: () -> Unit, primary: Boolean, modifier: Modifier = Modifier, height: Dp = 40.dp) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    // Material: primary and secondary-container, as the phone's buttons.
    val scheme = LocalLook.current.scheme
    val bg = when {
        scheme != null -> if (primary) scheme.primary else scheme.secondaryContainer
        primary -> Color.White
        else -> Color.White.copy(alpha = 0.12f)
    }
    val hoverBg = when {
        scheme != null -> androidx.compose.ui.graphics.lerp(bg, if (primary) scheme.onPrimary else scheme.onSecondaryContainer, 0.08f)
        primary -> Color(0xFFE8E8E8)
        else -> lift(bg)
    }
    Row(
        modifier.height(height).clip(RoundedCornerShape(50)).background(if (hovered) hoverBg else bg)
            .hoverable(hover).clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val fg = when {
            scheme != null -> if (primary) scheme.onPrimary else scheme.onSecondaryContainer
            primary -> Color(0xFF111111)
            else -> Color.White
        }
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Text(text, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The chips «Título», «Favoritos», «Año» (Material: its filter chips, 8 round, with a tick when on). */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = LocalLook.current.scheme
    if (scheme != null) {
        val shape = RoundedCornerShape(8.dp)
        Row(
            Modifier.height(32.dp).clip(shape)
                .then(if (selected) Modifier.background(scheme.secondaryContainer) else Modifier.border(1.dp, scheme.outlineVariant, shape))
                .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(start = if (selected) 8.dp else 16.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (selected) Icon(Icons.Rounded.Check, null, tint = scheme.onSecondaryContainer, modifier = Modifier.size(18.dp))
            Text(text, color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        return
    }
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
            .then(if (selected) Modifier.background(Color.White) else Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp)))
            .clickable(onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) Color(0xFF111111) else Color.White, fontSize = 14.sp)
    }
}

/** Galaxy's soft glows of the cover's colour behind a page (static: nothing moves). */
@Composable
fun BoxScope.Glows(colour: Color, vararg spots: Glow) {
    // Clipped to its own box: the glows never spill over the side bar or the list below.
    Canvas(Modifier.matchParentSize().clipToBounds()) {
        spots.forEach { g ->
            val c = Offset(size.width * g.x, size.height * g.y)
            val r = size.minDimension * g.radius
            drawCircle(Brush.radialGradient(listOf(colour.copy(alpha = g.alpha), Color.Transparent), center = c, radius = r), radius = r, center = c)
        }
    }
}

data class Glow(val x: Float, val y: Float, val radius: Float, val alpha: Float)

/**
 * The progress bar. Galaxy: the cover's colour with soft waves of lighter tones of it behind the
 * played part, moving slowly forward while it plays, and a dot with a white ring (the phone's
 * bar). Material: the phone's wavy bar ([drawSeekWave]). Click or drag to move in the song.
 */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    playing: Boolean,
    accent: Color,
    galaxy: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    thickness: Dp = 6.dp,
    still: Boolean = false,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val phase = remember { mutableFloatStateOf(0f) }
    val scheme = LocalLook.current.scheme
    if (!galaxy && scheme != null) {
        // Material: the phone's wavy bar (flat while paused, near the ends and with «Reducir movimiento»).
        val waving = playing && !still && fraction > 0.1f && fraction < 0.95f
        val amplitude by animateFloatAsState(if (waving) 1f else 0f, tween(300))
        if (playing && !still) {
            LaunchedEffect(Unit) {
                var last = 0L
                while (true) withFrameNanos { now ->
                    if (last != 0L) phase.floatValue = (phase.floatValue + (now - last) / 1e9f) % 1f
                    last = now
                }
            }
        }
        Canvas(
            modifier.fillMaxWidth().height(28.dp)
                .pointerHoverIcon(PointerIcon.Hand)
                .pointerInput(durationMs) {
                    detectTapGestures { o -> if (durationMs > 0) onSeek((o.x / size.width * durationMs).toLong().coerceIn(0, durationMs)) }
                }
                .pointerInput(durationMs) {
                    detectDragGestures(
                        onDragStart = { o -> dragging = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { dragging?.let { onSeek((it * durationMs).toLong()) }; dragging = null },
                        onDragCancel = { dragging = null },
                    ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) }
                }
                .semantics { contentDescription = "Progreso" },
        ) {
            drawSeekWave(fraction, amplitude, phase.floatValue, scheme.primary, scheme.secondaryContainer)
        }
        return
    }
    if (galaxy && playing && !still) {
        LaunchedEffect(Unit) {
            var last = 0L
            while (true) withFrameNanos { now ->
                if (last != 0L) phase.floatValue = (phase.floatValue + (now - last) / 1e9f * 0.15f) % 1f
                last = now
            }
        }
    }
    val amp by animateFloatAsState(if (galaxy && (playing || dragging != null)) 1f else 0f, tween(500))
    Canvas(
        modifier.fillMaxWidth().height(if (galaxy) 44.dp else 20.dp)
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(durationMs) {
                detectTapGestures { o -> if (durationMs > 0) onSeek((o.x / size.width * durationMs).toLong().coerceIn(0, durationMs)) }
            }
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { o -> dragging = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragging?.let { onSeek((it * durationMs).toLong()) }; dragging = null },
                    onDragCancel = { dragging = null },
                ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) }
            }
            .semantics { contentDescription = "Progreso" },
    ) {
        val bar = thickness.toPx()
        val mid = if (galaxy) size.height - bar * 1.6f else size.height / 2
        val x = size.width * fraction
        if (galaxy && amp > 0.01f && x > bar) {
            // Three soft waves, each a fill (no edge line), wider than tall, born at the start.
            val layers = listOf(Triple(0.9f, 0.55f, 1.0f), Triple(1.4f, 0.4f, 0.75f), Triple(0.7f, 0.25f, 0.6f))
            layers.forEachIndexed { i, (crests, light, h) ->
                val p = Path()
                p.moveTo(0f, mid)
                var px = 0f
                val step = 2f
                while (px < x) {
                    px = (px + step).coerceAtMost(x)
                    val t = px / size.width
                    val env = (px / 40f).coerceAtMost(1f) * ((x - px) / 46f).coerceIn(0f, 1f)
                    val w = (1f + sin(2 * PI * (t * crests - phase.floatValue * (i % 2 + 1) + i * 0.37)).toFloat()) / 2f
                    p.lineTo(px, mid - bar / 2 - bar * 2.6f * h * amp * env * w * w)
                }
                p.lineTo(x, mid)
                p.close()
                drawPath(p, Look.lighter(accent, light).copy(alpha = 0.6f))
            }
        }
        drawLine(Color.White.copy(alpha = if (galaxy) 0.22f else 0.3f), Offset(0f, mid), Offset(size.width, mid), bar, StrokeCap.Round)
        if (x > 0f) drawLine(if (galaxy) accent else Color.White, Offset(0f, mid), Offset(x, mid), bar, StrokeCap.Round)
        if (galaxy) {
            val dot = bar * 1.5f
            drawCircle(accent.copy(alpha = 0.25f), dot * 1.7f, Offset(x, mid))
            drawCircle(accent, dot, Offset(x, mid))
            drawCircle(Color.White, dot, Offset(x, mid), style = Stroke(2.5.dp.toPx()))
        }
    }
}

/** The official logo of Kalena (Jorge: always the official images). */
@Composable
fun KalenaLogo(modifier: Modifier = Modifier) {
    Image(androidx.compose.ui.res.painterResource("kalena/icon.png"), "Kalena", modifier.shadow(0.dp))
}

/** A list of a screen as the keyboard moves it (see AppState.scrollKeys). */
interface ScrollTarget {
    fun page(): Float
    fun by(px: Float)
    fun toStart()
    fun toEnd()
}

/**
 * [state] is the screen's list for the keyboard while it shows. Its moves run in the screen's
 * own scope: animating a list needs the window's frames, which the app's scope does not have.
 */
@Composable
fun KeyScroll(app: com.rubengb.kalena.desktop.AppState, state: androidx.compose.foundation.gestures.ScrollableState, count: () -> Int, viewport: () -> Int, toItem: suspend (Int) -> Unit) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.DisposableEffect(state) {
        val t = object : ScrollTarget {
            override fun page() = viewport() * 0.85f
            override fun by(px: Float) { scope.launch { state.animateScrollBy(px) } }
            override fun toStart() { scope.launch { toItem(0) } }
            override fun toEnd() { scope.launch { toItem((count() - 1).coerceAtLeast(0)) } }
        }
        app.scrollTarget = t
        onDispose { if (app.scrollTarget === t) app.scrollTarget = null }
    }
}

@Composable
fun KeyScroll(app: com.rubengb.kalena.desktop.AppState, state: androidx.compose.foundation.lazy.LazyListState) =
    KeyScroll(app, state, { state.layoutInfo.totalItemsCount }, { state.layoutInfo.viewportSize.height }, state::animateScrollToItem)

@Composable
fun KeyScroll(app: com.rubengb.kalena.desktop.AppState, state: androidx.compose.foundation.lazy.grid.LazyGridState) =
    KeyScroll(app, state, { state.layoutInfo.totalItemsCount }, { state.layoutInfo.viewportSize.height }, state::animateScrollToItem)

/**
 * A thin scroll bar at the right of a list, seen when the pointer is over the list or while
 * it moves (Jorge's list 1, point 1).
 */
@Composable
fun BoxScope.ListScrollbar(adapter: androidx.compose.foundation.v2.ScrollbarAdapter) {
    androidx.compose.foundation.VerticalScrollbar(
        adapter,
        Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(vertical = 4.dp, horizontal = 2.dp),
        style = androidx.compose.foundation.ScrollbarStyle(
            minimalHeight = 32.dp,
            thickness = 6.dp,
            shape = RoundedCornerShape(3.dp),
            hoverDurationMillis = 250,
            unhoverColor = Color.White.copy(alpha = 0.14f),
            hoverColor = Color.White.copy(alpha = 0.35f),
        ),
    )
}

/**
 * A list of a screen: the wheel and the touchpad move it (Compose does), the thin bar shows at
 * the right and the keyboard moves it too ([keys] false for the side panel's, the queue's and
 * the lyrics', which are not the screen's).
 */
@Composable
fun ScrollList(
    app: com.rubengb.kalena.desktop.AppState,
    modifier: Modifier = Modifier,
    state: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    keys: Boolean = true,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    if (keys) KeyScroll(app, state)
    Box(modifier) {
        // Galaxy: room under the list for the bar at the bottom, which the page passes under.
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxSize(), state = state,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = if (keys) LocalBottomInset.current else 0.dp),
            content = content,
        )
        ListScrollbar(androidx.compose.foundation.rememberScrollbarAdapter(state))
    }
}

/** The same for a grid of covers. */
@Composable
fun ScrollGrid(
    app: com.rubengb.kalena.desktop.AppState,
    columns: androidx.compose.foundation.lazy.grid.GridCells,
    modifier: Modifier = Modifier,
    state: androidx.compose.foundation.lazy.grid.LazyGridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(),
    /** Between the cards (Galaxy's «Espaciado», Windows list 2, G6). */
    spacing: Dp = 12.dp,
    content: androidx.compose.foundation.lazy.grid.LazyGridScope.() -> Unit,
) {
    KeyScroll(app, state)
    Box(modifier) {
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns, Modifier.fillMaxSize(), state = state,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = LocalBottomInset.current),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(spacing),
            content = content,
        )
        ListScrollbar(androidx.compose.foundation.rememberScrollbarAdapter(state))
    }
}

/**
 * What to show for a failure: nothing for a cancelled search or screen (null), Jellyfin's own
 * Spanish message, or a plain Spanish one (Jorge's list 1, point 5: no English on screen).
 */
fun failureText(e: Throwable, fallback: String): String? = when (e) {
    is kotlinx.coroutines.CancellationException -> null
    is com.rubengb.kalena.desktop.data.JellyfinException -> e.message ?: fallback
    is java.io.IOException -> "No se puede conectar con el servidor. Revisa la conexión."
    else -> fallback
}

/** A cover's corner: Galaxy's [galaxy], Material's rounder [material] (one distribution for both, 23-nov). */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
internal fun coverCorner(galaxy: androidx.compose.ui.unit.Dp, material: androidx.compose.ui.unit.Dp): Shape =
    RoundedCornerShape(if (LocalLook.current.scheme != null) material else galaxy)
