package com.rubengb.kalena.watch

import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.ui.input.rotary.onPreRotaryScrollEvent
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Kalena on the watch as one continuous screen (1.2.0, Jorge's note): the cover filling the
 * watch with the time, the title and the artist; under it the controls; under them «Buscar» and
 * the playlists. Since 1.3.0, on letting go it settles by itself on the whole cover or on the
 * controls centred (never halfway, with previous and next cut by the round edge); from the
 * playlists down it scrolls freely. With nothing loaded, the last song, paused.
 */
@Composable
fun MainScreen(
    ui: WatchUi,
    list: LazyListState,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    onSave: () -> Unit,
    onSearch: () -> Unit,
    onLibrary: () -> Unit,
    onOpen: (WearItem) -> Unit,
    onRetry: () -> Unit,
    onSettings: () -> Unit = {},
    page: androidx.compose.runtime.MutableState<ImmersivePage> = remember { mutableStateOf(ImmersivePage.CONTROLS) },
) {
    val state = ui.state
    // The time being chosen on the ring: the big ring shows it over everything (1.8.0).
    var seeking by remember { mutableStateOf<Long?>(null) }
    val playing = state?.songId != null
    val shown = shownState(ui)
    val focus = remember { FocusRequester() }
    val startFocus = remember { FocusRequester() }
    var rotary by remember { mutableStateOf(0f) }
    val context = androidx.compose.ui.platform.LocalContext.current
    // Rubén, 24-oct: the cover and the controls are separate screens, not one continuous one;
    // a swipe (or the bezel) goes straight from one to the other, as Spotify's watch app: the
    // cover stays, the controls fade out going a little down and the cover's texts fade in. The
    // start, below, is the only part that scrolls.
    val still = remember { reduceMotion(context) }
    val current = if (shown == null) ImmersivePage.START else page.value
    fun go(to: ImmersivePage) { if (shown != null || to == ImmersivePage.START) page.value = to }
    Scaffold(positionIndicator = { if (current == ImmersivePage.START) PositionIndicator(lazyListState = list) }) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Color.Black)
                .onRotaryScrollEvent { e ->
                    if (current == ImmersivePage.START) return@onRotaryScrollEvent false
                    rotary += e.verticalScrollPixels
                    when {
                        rotary > PAGE_TURN_PX -> { rotary = 0f; go(if (current == ImmersivePage.COVER) ImmersivePage.CONTROLS else ImmersivePage.START) }
                        rotary < -PAGE_TURN_PX -> { rotary = 0f; if (current == ImmersivePage.CONTROLS) go(ImmersivePage.COVER) }
                    }
                    true
                }
                .focusRequester(focus).focusable(),
        ) {
            val screen = maxHeight
            val screenPx = with(LocalDensity.current) { maxHeight.toPx() }
            val turn = with(LocalDensity.current) { PAGE_SWIPE.toPx() }
            val ms = if (still) 0 else PAGE_MS
            if (shown != null) {
                // The player's two screens, one over the other, sliding up together to the start.
                val up by animateFloatAsState(if (current == ImmersivePage.START) 1f else 0f, tween(ms, easing = FastOutSlowInEasing), label = "toStart")
                val onCover by animateFloatAsState(if (current == ImmersivePage.COVER) 1f else 0f, tween(ms, easing = FastOutSlowInEasing), label = "toCover")
                // Out of sight under the start: its long titles stand still.
                val away by remember { androidx.compose.runtime.derivedStateOf { up >= 1f } }
                val stillText = LocalStillText.current
                androidx.compose.runtime.CompositionLocalProvider(LocalStillText provides (stillText || away)) {
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { translationY = -up * screenPx }
                        .pointerInput(current) {
                            var dy = 0f
                            detectVerticalDragGestures(
                                onDragStart = { dy = 0f },
                                onDragEnd = {
                                    when {
                                        dy > turn && current == ImmersivePage.CONTROLS -> go(ImmersivePage.COVER)
                                        dy < -turn && current == ImmersivePage.COVER -> go(ImmersivePage.CONTROLS)
                                        dy < -turn && current == ImmersivePage.CONTROLS -> go(ImmersivePage.START)
                                    }
                                },
                            ) { change, amount -> change.consume(); dy += amount }
                        },
                ) {
                    // The page being left fades under the one coming (only the one shown takes touches).
                    @Composable fun cover(m: Modifier) = PlayerCover(ui, shown, resume = !playing, screen = screen, modifier = m, onControl = onControl)
                    @Composable fun controls(m: Modifier) = PlayerControls(
                        ui, shown, resume = !playing, modifier = m,
                        onControl = onControl, onSeek = onSeek, onOutput = onOutput, onQueue = onQueue, onSave = onSave,
                        onDragging = { seeking = it },
                    )
                    val drop = screenPx * CONTROLS_DROP
                    if (current == ImmersivePage.COVER) {
                        if (onCover < 1f) controls(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - onCover; translationY = onCover * drop })
                        cover(Modifier.fillMaxSize().graphicsLayer { alpha = onCover })
                    } else {
                        if (onCover > 0f) cover(Modifier.fillMaxSize().graphicsLayer { alpha = onCover })
                        controls(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - onCover; translationY = onCover * drop })
                    }
                }
                }
            }
            // The start: comes up from below; scrolled past its top (finger or bezel), back to the controls.
            androidx.compose.animation.AnimatedVisibility(
                visible = current == ImmersivePage.START,
                enter = androidx.compose.animation.slideInVertically(tween(ms, easing = FastOutSlowInEasing)) { it },
                exit = androidx.compose.animation.slideOutVertically(tween(ms, easing = FastOutSlowInEasing)) { it },
            ) {
                val back = remember(list) {
                    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                        var pulled = 0f
                        override fun onPostScroll(
                            consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset,
                            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                        ): androidx.compose.ui.geometry.Offset {
                            if (shown == null || available.y <= 0f) { pulled = 0f; return androidx.compose.ui.geometry.Offset.Zero }
                            pulled += available.y
                            if (pulled > turn) { pulled = 0f; go(ImmersivePage.CONTROLS) }
                            return available
                        }
                    }
                }
                StartList(
                    ui, list, back, focus = startFocus,
                    onTop = { if (shown != null) go(ImmersivePage.CONTROLS) },
                    onSearch = onSearch, onLibrary = onLibrary, onOpen = onOpen, onRetry = onRetry, onSettings = onSettings,
                    header = if (shown != null) null else {
                        { if (state == null && ui.problem == null) Waiting(Modifier.fillMaxWidth().height(screen)) else NothingPlaying(ui.problem) }
                    },
                )
            }
            // Moving in the song: the big ring over the whole screen while the ring is dragged.
            seeking?.let { target -> if (shown != null) BigSeekRing(ui, target, shown.durationMs, ringTone(shown)) }
        }
    }
    LaunchedEffect(current) {
        rotary = 0f
        runCatching { if (current == ImmersivePage.START) startFocus.requestFocus() else focus.requestFocus() }
    }
}

/** Inmersivo's main screen: the cover alone, the controls (where it opens) or the start below. */
enum class ImmersivePage { COVER, CONTROLS, START }

/** «Buscar» and «Biblioteca», then the start by sections (1.8.0, Rubén, 21-oct): the part that scrolls. */
@Composable
private fun StartList(
    ui: WatchUi,
    list: LazyListState,
    back: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
    focus: FocusRequester,
    onTop: () -> Unit,
    onSearch: () -> Unit,
    onLibrary: () -> Unit,
    onOpen: (WearItem) -> Unit,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
    header: (@Composable () -> Unit)?,
) {
    val state = ui.state
    LazyColumn(
        state = list,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .nestedScroll(back)
            .onPreRotaryScrollEvent {
                // At the top, turning the bezel back goes to the controls.
                if (it.verticalScrollPixels < 0 && !list.canScrollBackward) { onTop(); true } else false
            }
            .rotaryScrollable(RotaryScrollableDefaults.behavior(list), focus),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(bottom = 36.dp),
    ) {
        if (header != null) item(key = "header") { header() }
        item(key = "shortcuts") {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 18.dp)) {
                if (WatchLook.material) Text("Inicio", style = kalenaStyle(22.sp), color = Color.White)
                else Icon(Icons.Rounded.Home, contentDescription = "Inicio", tint = Color.White, modifier = Modifier.size(20.dp))
                StartShortcuts(onSearch, onLibrary)
            }
        }
        // What is kept on the watch (1.8.0): first; without the phone, all there is.
        val kept = ui.downloads.asItems()
        if (kept.isNotEmpty()) {
            item(key = "dlt") { SectionTitle("Descargas") }
            items(kept, key = { "dl:${it.kind}:${it.id}" }) { item ->
                HomeItem(item, playing = false) { onOpen(item) }
            }
        }
        val home = ui.home.takeIf { ui.problem == null || kept.isEmpty() }
        when {
            // Without the phone, only what is downloaded (Jorge's note of 21-oct, 2A).
            ui.problem != null && kept.isNotEmpty() -> Unit
            home != null && home.isNotEmpty() -> home.forEachIndexed { i, section ->
                item(key = "h:$i") { SectionTitle(section.title) }
                items(section.items, key = { "h:$i:${it.kind}:${it.id}" }) { item ->
                    val here = state?.contextId == item.id && (state.contextKind == item.kind || item.kind == WearKind.MIX)
                    HomeItem(item, playing = here, downloaded = ui.downloads.isDownloaded(item.kind, item.id)) { onOpen(item) }
                }
            }
            ui.problem != null && ui.playlists == null -> item(key = "problem") { Problem(ui.problem, onRetry) }
            home == null && ui.playlists == null -> items(4) { Box(Modifier.padding(horizontal = 22.dp)) { SkeletonRow() } }
            // An older Kalena on the phone (no sections): the playlists, as before.
            ui.playlists == null -> items(4) { Box(Modifier.padding(horizontal = 22.dp)) { SkeletonRow() } }
            ui.playlists.isEmpty() -> item(key = "empty") { Hint("No tienes playlists todavía.") }
            else -> {
                item(key = "pt") { SectionTitle("Tus playlists") }
                items(ui.playlists, key = { "p:${it.id}" }) { p ->
                    val here = state?.contextKind == WearKind.PLAYLIST && state.contextId == p.id
                    val item = WearItem(WearKind.PLAYLIST, p.id, p.name, p.songCount?.let(::songsLabel))
                    HomeItem(item, playing = here) { onOpen(item) }
                }
            }
        }
        item(key = "settings") { SettingsShortcut(onSettings) }
    }
}

/** Something of the start: in Material a wide card with its cover; otherwise a row. */
@Composable
private fun HomeItem(item: WearItem, playing: Boolean, downloaded: Boolean = false, onClick: () -> Unit) {
    if (WatchLook.material) Box(Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) { CoverCard(item, playing, downloaded, onClick) }
    else Box(Modifier.padding(horizontal = 22.dp)) { ItemRow(item = item, playing = playing, downloaded = downloaded, onClick = onClick) }
}

/** A swipe longer than this turns the page (shorter ones are taps or nothing). */
private val PAGE_SWIPE = 28.dp
/** The bezel turned this far (pixels) turns the page. */
private const val PAGE_TURN_PX = 90f
/** How long a page turn takes. */
private const val PAGE_MS = 260
/** How far the controls go down while fading to the cover (Rubén's video: 33 px of 480). */
private const val CONTROLS_DROP = 0.07f

/** What the cover and the controls show: what plays, or the last song paused (1.3.0). */
internal fun shownState(ui: WatchUi): WearState? {
    val state = ui.state
    val last = ui.last
    return when {
        state?.songId != null -> state
        last != null -> WearState(
            songId = last.songId,
            title = last.title,
            artist = last.artist,
            isPlaying = false,
            contextTitle = last.contextTitle,
            positionMs = last.positionMs,
            durationMs = last.durationMs,
            volume = state?.volume,
            artColor = state?.artColor,
            accentColor = state?.accentColor?.takeIf { WatchLook.material },
        )
        else -> null
    }
}

/** Where the controls were in the old continuous list (kept for Galaxy's code paths). */
internal const val PLAYER_INDEX = 0

/**
 * How far in from the sides text must keep at [fromBottom] above the bottom of a round screen
 * [screen] across (its width there, measured a little higher for the line's own height), plus a margin.
 */
internal fun sideInset(screen: Dp, fromBottom: Dp): Dp {
    val r = screen.value / 2f
    val y = (fromBottom.value + 6f).coerceAtMost(r)
    val halfChord = kotlin.math.sqrt((r * r - (r - y) * (r - y)).coerceAtLeast(0f))
    return (r - halfChord + 6f).dp.coerceAtLeast(16.dp)
}

/**
 * The time on the cover, in Kalena's font, with the soft two-layer shadow of the logo on the
 * playlists' covers. White (always in Inmersivo, Rubén, 21-oct); Galaxy's cover gives a [tone]
 * (it fades to the next song's).
 */
@Composable
internal fun CoverClock(modifier: Modifier, size: androidx.compose.ui.unit.TextUnit = 20.sp, tone: ClockTone? = null) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60_000 - value % 60_000)
        }
    }
    val color by animateColorAsState(tone?.let { Color(it.color) } ?: Color.White, tween(450), label = "clockColor")
    val shade = if (tone?.lighter == false) Color.White else Color.Black
    val px = with(LocalDensity.current) { size.toPx() }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }
    Box(modifier) {
        Text(time, style = kalenaStyle(size).copy(shadow = Shadow(shade.copy(alpha = 0.55f), Offset.Zero, px * 7f / 28f)), color = color)
        Text(time, style = kalenaStyle(size).copy(shadow = Shadow(shade.copy(alpha = 0.8f), Offset.Zero, px * 2f / 28f)), color = color)
    }
}

/** How dim a button is when it does nothing. */
internal const val DIMMED = 0.35f

/** «1:23» from milliseconds. */
internal fun clock(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** While the phone first answers: the logo where the cover goes. */
@Composable
internal fun Waiting(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) { KalenaLogo(height = 34.dp) }
}

/** Nothing plays on the phone (or it cannot be reached): says so; the playlists follow below. */
@Composable
internal fun NothingPlaying(problem: String?) {
    Column(
        Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 30.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(WatchColors.Surface), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicOff, contentDescription = null, tint = WatchColors.TextSecondary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("Nada sonando", style = kalenaStyle(19.sp), color = Color.White, textAlign = TextAlign.Center)
        Text(
            problem ?: "Elige una playlist o busca algo y sonará en el móvil.",
            color = WatchColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** The ring's drawn size (around the 60 dp play button). */
internal val RING = 72.dp

/** The space that catches a drag on the ring: a little inside and outside it, not over play. */
internal val RING_TOUCH = 88.dp

/**
 * The song's progress around the play button (it moves on by itself between the phone's
 * answers), and since 1.3.0 a way to move in the song (Jorge's note 13): put a finger on the ring
 * and drag it round, clockwise forward, the other way back. While dragging the ring is thicker,
 * [content] gets the time it will jump to (in place of the button) and it buzzes softly every
 * 10 seconds; the jump is made on letting go, once. It stops at the start and at the end. A tap
 * on the ring does nothing; a touch that starts on it never scrolls the screen; with no length
 * (a radio) it cannot be dragged. With a screen reader: «Adelantar 10 s» and «Atrasar 10 s».
 */
@Composable
internal fun SeekRing(
    state: WearState,
    stateAt: Long,
    canSeek: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier,
    ring: Dp = RING,
    touch: Dp = RING_TOUCH,
    tone: Color? = null,
    /**
     * Inmersivo (1.8.0): the time being chosen goes out as it changes (null on letting go), for
     * the big ring over the whole screen; the finger then goes round the screen's centre.
     */
    onDragging: ((Long?) -> Unit)? = null,
    /** Galaxy (21-oct, G2): where the song is being taken by holding previous or next, shown at once. */
    shownMs: Long? = null,
    /** Galaxy (22-oct, G9): the ring's own thickness, so it is the play button's outline. */
    stroke: Dp? = null,
    /** Inmersivo (23-oct): the progress in the cover's colour, with a white dot where the song is (as Spotify's). */
    accent: Color = WatchColors.Accent,
    headDot: Boolean = false,
    trackAlpha: Float = 0.18f,
    /** Nearer the centre than this is the play button, not the ring. */
    inner: Dp = 31.dp,
    content: @Composable (dragging: Long?) -> Unit,
) {
    // Where the ring is on the screen, for the screen's centre in its own terms (the big ring).
    val placed = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    val reportDrag by androidx.compose.runtime.rememberUpdatedState(onDragging)
    // The ring leaving the screen mid-drag: the big ring goes too.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { reportDrag?.invoke(null) } }
    val now by produceState(System.currentTimeMillis(), state.isPlaying, stateAt) {
        value = System.currentTimeMillis()
        while (state.isPlaying) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }
    val duration = state.durationMs
    val position = shownPosition(state.positionMs, state.positionAt, stateAt, state.isPlaying, now).coerceIn(0, duration.coerceAtLeast(0))
    var dragging by remember { mutableStateOf<Long?>(null) }
    val seekable = canSeek && duration > 0
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val density = LocalDensity.current
    val innerEdge = inner
    val shownPosition = dragging ?: shownMs ?: position
    // Read inside the gesture without restarting it when the phone's state arrives mid-drag.
    val livePosition = androidx.compose.runtime.rememberUpdatedState(position)
    val liveDuration = androidx.compose.runtime.rememberUpdatedState(duration)
    val progress = if (duration > 0) (shownPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Box(
        modifier
            .onGloballyPositioned { placed[0] = it }
            .then(
                if (!seekable) Modifier else Modifier
                    .semantics {
                        customActions = listOf(
                            androidx.compose.ui.semantics.CustomAccessibilityAction("Adelantar 10 s") { onSeek((position + 10_000).coerceAtMost(duration)); true },
                            androidx.compose.ui.semantics.CustomAccessibilityAction("Atrasar 10 s") { onSeek((position - 10_000).coerceAtLeast(0)); true },
                        )
                    }
                    .pointerInput(Unit) {
                        val inner = with(density) { innerEdge.toPx() }
                        val outer = with(density) { (touch / 2).toPx() }
                        val centre = Offset(size.width / 2f, size.height / 2f)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val from = (down.position - centre).getDistance()
                            // Only on the ring (not over play, not outside).
                            if (from < inner || from > outer) return@awaitEachGesture
                            down.consume()
                            val length = liveDuration.value
                            var target = livePosition.value.coerceIn(0, length)
                            // With the big ring: round the screen's centre, where it is drawn.
                            val pivot = if (reportDrag == null) centre else placed[0]?.let { c ->
                                val root = c.findRootCoordinates()
                                c.localPositionOf(root, Offset(root.size.width / 2f, root.size.height / 2f))
                            } ?: centre
                            var lastAngle = angleOf(down.position - pivot)
                            var moved = false
                            var lastTick = target / TICK_MS
                            // However the touch ends (also if the ring stops being draggable midway, a
                            // song ending), the big ring always goes away.
                            try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                // A touch that starts on the ring never scrolls the screen.
                                change.consume()
                                val travelled = (change.position - down.position).getDistance()
                                if (!moved && travelled < viewConfiguration.touchSlop) continue
                                moved = true
                                val angle = angleOf(change.position - pivot)
                                var delta = angle - lastAngle
                                if (delta > 180f) delta -= 360f
                                if (delta < -180f) delta += 360f
                                lastAngle = angle
                                // Stops at the ends: never round from the end to the start.
                                target = (target + (delta / 360f * length).toLong()).coerceIn(0, length)
                                dragging = target
                                reportDrag?.invoke(target)
                                val tick = target / TICK_MS
                                if (tick != lastTick) {
                                    lastTick = tick
                                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                }
                            }
                            if (moved) onSeek(target)
                            } finally {
                                dragging = null
                                reportDrag?.invoke(null)
                            }
                        }
                    },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(ring)) {
            val stroke = (stroke ?: if (dragging != null) 5.dp else if (tone != null) 4.dp else 3.dp).toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = trackAlpha), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (tone == null) {
                if (progress > 0.001f) drawArc(accent, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                if (headDot) {
                    val a = Math.toRadians((progress * 360f - 90f).toDouble())
                    val r = arcSize.width / 2
                    drawCircle(Color.White, radius = stroke * 1.15f, center = Offset(center.x + r * kotlin.math.cos(a).toFloat(), center.y + r * kotlin.math.sin(a).toFloat()))
                }
            } else {
                drawGalaxyProgress(tone, progress, stroke)
            }
        }
        content(dragging)
    }
}

/**
 * The Galaxy look of the progress (watch 1.6.0, Jorge's note of 16-oct, point 12): from a dark to a
 * light tone of the cover's colour [tone], round the ring from the top, ending in a white dot
 * where the song is. One start only (Jorge's note of 22-oct, G3): the arc begins rounded in its
 * darkest tone, with no dot of its own; the round end of the stroke took the light end of the
 * gradient there, a second dot.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGalaxyProgress(tone: Color, progress: Float, stroke: Float) {
    // As Samsung's own player (Jorge's reference, 11-nov): it starts in the colour itself (not
    // darkened) and lightens towards where the song is; the gradient always spans the drawn arc.
    val dark = tone
    val light = androidx.compose.ui.graphics.lerp(tone, Color.White, 0.35f)
    val inset = stroke / 2
    val arcSize = Size(size.width - stroke, size.height - stroke)
    val radius = arcSize.width / 2
    val c = center
    fun at(fraction: Float): Offset {
        val a = Math.toRadians((fraction * 360f - 90f).toDouble())
        return Offset(c.x + radius * kotlin.math.cos(a).toFloat(), c.y + radius * kotlin.math.sin(a).toFloat())
    }
    if (progress > 0.002f) {
        // The sweep starts at 3 o'clock: turned so it starts at the top, with the ring. Flat ends
        // (a round one picks the gradient's other end): the start is rounded by a dark half-circle.
        rotate(-90f, c) {
            drawArc(
                Brush.sweepGradient(0f to dark, progress.coerceAtLeast(0.01f) to light, 1f to light, center = c),
                0f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Butt),
            )
        }
        drawCircle(dark, stroke / 2f, at(0f))
        // No white dot (Jorge, 11-nov): the end is just rounded, in its light tone.
        drawCircle(light, stroke / 2f, at(progress))
    }
}

/** Every this much of the song dragged, a soft buzz. */
private const val TICK_MS = 10_000L

/** Angle of [v] from the top, clockwise, in degrees (0 to 360). */
private fun angleOf(v: Offset): Float {
    val a = Math.toDegrees(kotlin.math.atan2(v.x.toDouble(), -v.y.toDouble())).toFloat()
    return if (a < 0f) a + 360f else a
}

@Composable
fun RoundButton(icon: ImageVector, label: String, size: Dp, background: Color, tint: Color, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(background)
            .alpha(if (enabled) 1f else DIMMED)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** The artist under the title: light enough to read over any cover. */
val ArtistGrey = Color(0xFFD5D8DD)

/**
 * Where the song is at [now] (Jorge's note of 16-oct, point 13): from the [positionMs] the phone
 * read at [positionAt] (its clock; when the two clocks disagree by much, from when it arrived,
 * [receivedAt]), counting on only while it plays, and standing still if nothing has come from the
 * phone for a while (the connection was lost: it does not go on counting blind).
 */
internal fun shownPosition(positionMs: Long, positionAt: Long, receivedAt: Long, playing: Boolean, now: Long): Long {
    if (!playing) return positionMs
    val from = if (positionAt > 0 && kotlin.math.abs(receivedAt - positionAt) < CLOCKS_APART_MS) positionAt else receivedAt
    val until = minOf(now, receivedAt + LOST_AFTER_MS)
    return positionMs + (until - from).coerceAtLeast(0)
}

/** The phone and the watch clocks this far apart: the arrival time is used instead. */
private const val CLOCKS_APART_MS = 10_000L
/** Nothing from the phone in this long (it resends every 20 s while playing): the time stops. */
private const val LOST_AFTER_MS = 45_000L
