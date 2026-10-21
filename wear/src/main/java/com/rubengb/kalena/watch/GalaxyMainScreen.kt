package com.rubengb.kalena.watch

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Where the Galaxy main screen is: 0 the cover, 1 the controls, 2 the playlists, and anything
 * between while the finger moves it. Kept by the activity, so it stays while something opens
 * over it.
 */
@Stable
class GalaxySteps {
    var value by mutableFloatStateOf(0f)
        internal set
    private var moving: Job? = null

    /** The finger moved it: any settling stops. */
    internal fun dragBy(steps: Float, min: Float = 0f, max: Float = 2f) {
        moving?.cancel()
        value = (value + steps).coerceIn(min, max)
    }

    internal fun settle(scope: kotlinx.coroutines.CoroutineScope, target: Float, still: Boolean) {
        moving?.cancel()
        if (still) {
            value = target
            return
        }
        moving = scope.launch {
            animate(value, target, animationSpec = tween(320, easing = FastOutSlowInEasing)) { v, _ -> value = v }
        }
    }

    /** Back to the cover at once (opening Kalena again). */
    fun reset() {
        moving?.cancel()
        value = 0f
    }
}

/** The step a let-go finger leads to: the next one with a quick flick, if not the nearer one. */
internal fun settleTarget(value: Float, velocity: Float, fast: Float): Float {
    val target = when {
        velocity < -fast -> kotlin.math.floor(value + 0.001f) + 1f
        velocity > fast -> kotlin.math.ceil(value - 0.001f) - 1f
        else -> kotlin.math.round(value)
    }
    return target.coerceIn(0f, 2f)
}

/**
 * Kalena on the watch in the Galaxy style (watch 1.6.0, Jorge's note of 16-oct, point 12; the
 * phone's player in Galaxy): three steps that follow the finger up and down. The cover over the
 * whole watch with the time, the title and the artist; then the same cover darkened with the
 * controls over it (the time and the song move up, small); then, on black, «Buscar» and the
 * playlists. Down goes back one step; it never goes back to the cover by itself. The bezel moves
 * a step at a time, and through the playlists. Still: nothing moves unless touched (battery).
 */
@Composable
fun GalaxyMainScreen(
    ui: WatchUi,
    steps: GalaxySteps,
    list: LazyListState,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onVolume: () -> Unit,
    onQueue: () -> Unit,
    onSearch: () -> Unit,
    onOpen: (WearItem) -> Unit,
    onRetry: () -> Unit,
    /** «Reproducir en…» (21-oct, 2B). */
    onOutput: () -> Unit = {},
    onSettings: () -> Unit = {},
) {
    val shown = shownState(ui)
    val resume = ui.state?.songId == null
    val context = LocalContext.current
    val still = remember { reduceMotion(context) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val height = with(density) { maxHeight.toPx() }
        // The canvas is drawn for a 240 px round watch: everything measured on it.
        val u = maxWidth / 240f
        val fast = with(density) { 400.dp.toPx() }
        var turned by remember { mutableFloatStateOf(0f) }
        val p = steps.value
        Box(
            Modifier.fillMaxSize()
                .onRotaryScrollEvent { e ->
                    val px = e.verticalScrollPixels
                    // With nothing to show, only the playlists (where it was stays for when music starts).
                    if (shown == null || steps.value >= 2f - 0.001f && (px > 0 || list.canScrollBackward)) {
                        scope.launch { list.scrollBy(px) }
                    } else {
                        turned += px
                        if (kotlin.math.abs(turned) >= ROTARY_STEP_PX) {
                            val target = (kotlin.math.round(steps.value) + if (turned > 0) 1f else -1f).coerceIn(0f, 2f)
                            turned = 0f
                            steps.settle(scope, target, still)
                        }
                    }
                    true
                }
                .focusRequester(focus)
                .focusable(),
        ) {
            if (shown != null && p < 2f) {
                val c = p.coerceIn(0f, 1f)
                Box(
                    Modifier.fillMaxSize().draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { dy -> steps.dragBy(-dy / height) },
                        onDragStopped = { v -> steps.settle(scope, settleTarget(steps.value, v, fast), still) },
                    ),
                ) {
                    GalaxyCover(ui, shown, c, u, onTap = { if (steps.value < 0.5f) steps.settle(scope, 1f, still) })
                    if (c > 0.01f) GalaxyControls(ui, shown, resume, c, u, onControl, onSeek, onVolume, onQueue, onOutput)
                }
            }
            if (p > 1f || shown == null) {
                val menu = remember(height) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (shown == null || steps.value >= 2f || source != NestedScrollSource.UserInput) return Offset.Zero
                            steps.dragBy(-available.y / height, 1f, 2f)
                            return Offset(0f, available.y)
                        }

                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (shown == null || available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                            steps.dragBy(-available.y / height, 1f, 2f)
                            return Offset(0f, available.y)
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (shown == null || steps.value >= 2f) return Velocity.Zero
                            steps.settle(scope, settleTarget(steps.value, available.y, fast).coerceAtLeast(1f), still)
                            return available
                        }
                    }
                }
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer { translationY = if (shown == null) 0f else (2f - steps.value).coerceIn(0f, 1f) * height }
                        .background(Color.Black)
                        .nestedScroll(menu),
                ) {
                    GalaxyMenu(ui, shown, list, u, onSearch, onOpen, onRetry, onSettings)
                }
            }
        }
    }
}

/** Bezel turned this much: one step. */
private const val ROTARY_STEP_PX = 40f

/**
 * The cover over the whole watch; as [c] goes to the controls it darkens and the time and the song
 * move up and get smaller. A small mark at the bottom says there is more below.
 */
@Composable
private fun GalaxyCover(ui: WatchUi, state: WearState, c: Float, u: Dp, onTap: () -> Unit) {
    val context = LocalContext.current
    val still = remember { reduceMotion(context) }
    val tint by animateColorAsState(state.artColor?.let { Color(it) } ?: WatchColors.Surface, tween(if (still) 0 else 450), label = "artColor")
    Box(Modifier.fillMaxSize().clickable(enabled = c < 0.5f, role = Role.Button, onClickLabel = "Mostrar los controles", onClick = onTap)) {
        val art = ui.shownArt
        when {
            art != null -> Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            ui.artLoading -> Box(Modifier.fillMaxSize().background(tint))
            else -> Box(Modifier.fillMaxSize().background(WatchColors.Surface), contentAlignment = Alignment.Center) {
                KalenaLogo(height = 40.dp, tint = Color.White.copy(alpha = 0.25f))
            }
        }
        Box(
            Modifier.fillMaxSize().alpha(1f - c).background(
                Brush.verticalGradient(0.4f to Color.Transparent, 0.7f to Color.Black.copy(alpha = 0.55f), 1f to Color.Black),
            ),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f * c)))
        // On the controls the time is white, as the title (Jorge's note of 19-oct, G2: tinted with
        // the cover it hardly read); on the cover it keeps the cover's tone. The shadow stays soft.
        CoverClock(
            tone = if (c >= 0.5f) null else ui.clock,
            modifier = Modifier.align(Alignment.TopCenter)
                .padding(top = u * lerp(12f, 10f, c))
                .graphicsLayer {
                    val s = lerp(1f, 14f / 22f, c)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
            size = 22.sp,
        )
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .padding(top = u * lerp(152f, 30f, c), start = u * lerp(28f, 44f, c), end = u * lerp(28f, 44f, c))
                .graphicsLayer {
                    val s = lerp(1f, 16f / 18f, c)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MovingText(state.title.orEmpty(), kalenaStyle(18.sp), Color.White)
            MovingText(state.artist.orEmpty(), kalenaStyle(13.sp), ArtistGrey)
        }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = u * 12f).alpha(1f - c)
                .size(width = 22.dp, height = 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.6f)),
        )
    }
}

/**
 * The controls over the darkened cover: previous, play inside the song's ring (from a dark to a
 * light tone of the cover's colour), next; under them volume, queue and the heart, with no
 * circle. They come in with [c] and only answer once mostly there.
 */
@Composable
private fun GalaxyControls(
    ui: WatchUi,
    state: WearState,
    resume: Boolean,
    c: Float,
    u: Dp,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onVolume: () -> Unit,
    onQueue: () -> Unit,
    onOutput: () -> Unit,
) {
    val on = c > 0.6f
    val tone = state.artColor?.let { Color(it) } ?: WatchColors.Accent
    // G3 (20-oct): the movements start on touch, before the phone answers.
    val context = LocalContext.current
    val still = remember { reduceMotion(context) }
    val prevPress = remember { MutableInteractionSource() }
    val nextPress = remember { MutableInteractionSource() }
    val playPress = remember { MutableInteractionSource() }
    var prevTaps by remember { mutableIntStateOf(0) }
    var nextTaps by remember { mutableIntStateOf(0) }
    val optimistic = remember { OptimisticPlaying() }
    val playingNow by androidx.compose.runtime.rememberUpdatedState(state.isPlaying)
    LaunchedEffect(prevPress) { prevPress.interactions.collect { if (it is PressInteraction.Press) prevTaps++ } }
    LaunchedEffect(nextPress) { nextPress.interactions.collect { if (it is PressInteraction.Press) nextTaps++ } }
    LaunchedEffect(playPress) {
        playPress.interactions.collect {
            when (it) {
                is PressInteraction.Press -> optimistic.touch(playingNow)
                is PressInteraction.Cancel -> optimistic.settle()
            }
        }
    }
    LaunchedEffect(state.isPlaying) { optimistic.settle() }
    LaunchedEffect(optimistic.touched) {
        if (optimistic.touched == null) return@LaunchedEffect
        kotlinx.coroutines.delay(OptimisticPlaying.TIMEOUT_MS)
        optimistic.settle()
    }
    val playing = optimistic.shown(state.isPlaying)
    // G2 (21-oct, as Samsung Music): holding previous or next goes back or forward through the
    // song, about 5 s of song per second held (a little faster after a few seconds), the ring and
    // the time following at once; the jump is made on letting go, and a second later the time
    // gives way to play / pause again.
    var scrub by remember { mutableStateOf<Long?>(null) }
    var scrubDirection by remember { mutableIntStateOf(0) }
    var showTime by remember { mutableStateOf(false) }
    val latestState by androidx.compose.runtime.rememberUpdatedState(state)
    val latestAt by androidx.compose.runtime.rememberUpdatedState(ui.stateAt)
    fun hold(direction: Int, holding: Boolean) {
        if (holding) {
            val s = latestState
            scrub = shownPosition(s.positionMs, s.positionAt, latestAt, s.isPlaying, System.currentTimeMillis()).coerceIn(0, s.durationMs.coerceAtLeast(0))
            scrubDirection = direction
            showTime = true
        } else {
            scrubDirection = 0
            scrub?.let(onSeek)
        }
    }
    LaunchedEffect(scrubDirection) {
        val direction = scrubDirection
        if (direction == 0) {
            // After letting go: the time a second longer, then play / pause fades back.
            if (scrub != null) {
                kotlinx.coroutines.delay(SCRUB_LINGER_MS)
                showTime = false
                kotlinx.coroutines.delay(SCRUB_FADE_MS.toLong())
                scrub = null
            }
            return@LaunchedEffect
        }
        val started = withFrameMillis { it }
        var last = started
        while (true) {
            val now = withFrameMillis { it }
            val rate = if (now - started > SCRUB_FASTER_AFTER_MS) SCRUB_FAST_RATE else SCRUB_RATE
            val length = latestState.durationMs.coerceAtLeast(0)
            scrub = ((scrub ?: 0L) + (direction * rate * (now - last)).toLong()).coerceIn(0, length)
            last = now
        }
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = c
            translationY = (1f - c) * 24.dp.toPx()
        },
    ) {
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = u * 120f - GALAXY_TOUCH / 2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            GalaxyButton(
                label = "Anterior", size = 46.dp, background = Color.White.copy(alpha = 0.14f), enabled = on && !resume, press = prevPress,
                content = { m -> SkipIcon(next = false, trigger = prevTaps, tint = Color.White, still = still, modifier = m) },
                onHold = { hold(-1, it) },
            ) { onControl(WearAction.PREVIOUS) }
            // The ring is no longer dragged in Galaxy (G2): previous and next are held instead.
            SeekRing(
                state = state,
                stateAt = ui.stateAt,
                canSeek = false,
                onSeek = onSeek,
                modifier = Modifier.size(GALAXY_TOUCH),
                ring = 76.dp,
                touch = GALAXY_TOUCH,
                tone = tone,
                shownMs = scrub,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    GalaxyButton(
                        label = if (playing) "Pausar" else if (resume) "Seguir con la última canción" else "Reproducir",
                        size = 60.dp, background = Color.White.copy(alpha = 0.16f), enabled = on, press = playPress,
                        content = { m ->
                            // The time being chosen, big, with the length small under it; play / pause fades back after.
                            androidx.compose.animation.Crossfade(
                                targetState = showTime,
                                animationSpec = tween(if (still) 0 else SCRUB_FADE_MS),
                                label = "scrubTime",
                            ) { time ->
                                if (time) {
                                    Column(Modifier.size(60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                        Text(clock(scrub ?: 0L), color = Color.White, fontSize = 19.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
                                        Text(clock(state.durationMs), color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, lineHeight = 11.sp)
                                    }
                                } else {
                                    Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                                        PlayPauseIcon(isPlaying = playing, tint = Color.White, still = still, modifier = m)
                                    }
                                }
                            }
                        },
                    ) { onControl(if (resume) WearAction.RESUME else WearAction.TOGGLE) }
                }
            }
            GalaxyButton(
                label = "Siguiente", size = 46.dp, background = Color.White.copy(alpha = 0.14f), enabled = on && !resume, press = nextPress,
                content = { m -> SkipIcon(next = true, trigger = nextTaps, tint = Color.White, still = still, modifier = m) },
                onHold = { hold(1, it) },
            ) { onControl(WearAction.NEXT) }
        }
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = u * 170f),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GalaxyButton(volumeIcon(ui.state), "Volumen", 40.dp, Color.Transparent, enabled = on) { onVolume() }
            GalaxyButton(Icons.AutoMirrored.Rounded.QueueMusic, "Cola y opciones", 40.dp, Color.Transparent, enabled = on && !resume) { onQueue() }
            GalaxyButton(
                painter = if (state.favorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border,
                label = if (state.favorite) "Quitar de favoritos" else "Añadir a favoritos",
                size = 40.dp,
                background = Color.Transparent,
                tint = if (state.favorite) tone.lighten() else Color.White,
                enabled = on && !resume,
            ) { onControl(WearAction.FAVORITE) }
        }
        // «Reproducir en…» (Jorge's note of 21-oct, 2B): where it plays, and a touch to choose.
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = u * 214f)
                .clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f))
                .clickable(enabled = on, role = Role.Button, onClickLabel = "Reproducir en…") { onOutput() }
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .semantics { contentDescription = "Suena en ${outputName(state)}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(outputIcon(outputOf(state)), contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(5.dp))
            Text(outputName(state), fontSize = 11.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 90.dp))
        }
    }
}

/** A touch on previous or next this long becomes going back or forward (G2). */
private const val HOLD_MS = 400L
/** Song per real time while held: about 5 s a second, a little more after a few seconds. */
private const val SCRUB_RATE = 5f
private const val SCRUB_FAST_RATE = 8f
private const val SCRUB_FASTER_AFTER_MS = 3_000L
/** After letting go, the time stays this long and then fades into play / pause. */
private const val SCRUB_LINGER_MS = 1_000L
private const val SCRUB_FADE_MS = 300

/** The space that catches a drag on the Galaxy ring. */
private val GALAXY_TOUCH = 90.dp

/** A colour light enough to read on the darkened cover. */
private fun Color.lighten(): Color = androidx.compose.ui.graphics.lerp(this, Color.White, 0.35f)

/**
 * A round button of the Galaxy watch: while pressed it gets a little smaller and its circle lights
 * up, fading back in about 200 ms (Jorge's note of 20-oct, G3); only on touch, none with «Reducir
 * movimiento». [press] lets the caller start its own animation on touch; [content] draws the
 * symbol instead of [icon] / [painter].
 */
@Composable
private fun GalaxyButton(
    icon: ImageVector? = null,
    label: String,
    size: Dp,
    background: Color,
    enabled: Boolean = true,
    painter: Int? = null,
    tint: Color = Color.White,
    press: MutableInteractionSource = remember { MutableInteractionSource() },
    content: (@Composable (Modifier) -> Unit)? = null,
    /**
     * Held down (21-oct, G2): true once the touch has lasted [HOLD_MS], false on letting go; a
     * shorter touch is a click. Null: a plain button.
     */
    onHold: ((Boolean) -> Unit)? = null,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val still = remember { reduceMotion(context) }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && !still) 0.88f else 1f, tween(if (still) 0 else 140), label = "press")
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(press, still) {
        if (still) return@LaunchedEffect
        press.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> flash.snapTo(1f)
                is PressInteraction.Release, is PressInteraction.Cancel -> launch { flash.animateTo(0f, tween(200)) }
            }
        }
    }
    Box(
        Modifier.size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape).background(background)
            .drawBehind { if (flash.value > 0f) drawCircle(Color.White.copy(alpha = 0.22f * flash.value)) }
            .then(
                if (onHold == null) {
                    Modifier.clickable(interactionSource = press, indication = null, enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
                } else {
                    Modifier
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            onClick(label = label) { if (enabled) onClick(); enabled }
                        }
                        .pointerInput(enabled) {
                            if (!enabled) return@pointerInput
                            detectTapGestures(onPress = { at ->
                                val touch = PressInteraction.Press(at)
                                press.emit(touch)
                                var held = false
                                val released = kotlinx.coroutines.coroutineScope {
                                    val timer = launch {
                                        kotlinx.coroutines.delay(HOLD_MS)
                                        held = true
                                        onHold(true)
                                    }
                                    val up = tryAwaitRelease()
                                    timer.cancel()
                                    up
                                }
                                press.emit(if (released) PressInteraction.Release(touch) else PressInteraction.Cancel(touch))
                                if (held) onHold(false) else if (released) onClick()
                            })
                        }
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val modifier = Modifier.size(if (background == Color.Transparent) size * 0.6f else size * 0.5f)
        if (content != null) content(modifier.semantics { contentDescription = label })
        else if (painter != null) Icon(painterResource(painter), contentDescription = label, tint = tint, modifier = modifier)
        else if (icon != null) Icon(icon, contentDescription = label, tint = tint, modifier = modifier)
    }
}

/** On black: «Buscar» and the playlists (their covers small, the name and how many songs). */
@Composable
private fun GalaxyMenu(
    ui: WatchUi,
    shown: WearState?,
    list: LazyListState,
    u: Dp,
    onSearch: () -> Unit,
    onOpen: (WearItem) -> Unit,
    onRetry: () -> Unit,
    onSettings: () -> Unit,
) {
    val state = ui.state
    val kept = ui.downloads.asItems()
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(top = u * 22f, bottom = 36.dp),
    ) {
        if (shown == null) {
            if (state == null && ui.problem == null) item(key = "wait") { Waiting(Modifier.fillMaxWidth().heightIn(min = 90.dp)) }
            else item(key = "nothing") { NothingPlaying(ui.problem) }
        }
        item(key = "search") {
            Row(
                Modifier.padding(bottom = 8.dp).heightIn(min = 34.dp).clip(RoundedCornerShape(17.dp)).background(Color(0xFF1E1F23))
                    .clickable(role = Role.Button, onClick = onSearch).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Buscar", fontSize = 14.sp, color = Color.White)
            }
        }
        // What is kept on the watch (1.8.0): first; without the phone, all there is.
        if (kept.isNotEmpty()) {
            item(key = "dlt") { Text("Descargas", fontSize = 13.sp, color = WatchColors.TextSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) }
            items(kept, key = { "dl:${it.kind}:${it.id}" }) { item ->
                Box(Modifier.padding(horizontal = 22.dp)) { GalaxyRow(item, false) { onOpen(item) } }
            }
        }
        when {
            ui.problem != null && kept.isNotEmpty() -> Unit
            ui.problem != null && ui.playlists == null -> item(key = "problem") { Problem(ui.problem, onRetry) }
            ui.playlists == null -> items(4) { Box(Modifier.padding(horizontal = 22.dp)) { SkeletonRow() } }
            ui.playlists.isEmpty() -> item(key = "empty") { Hint("No tienes playlists todavía.") }
            else -> items(ui.playlists, key = { "p:${it.id}" }) { p ->
                val here = state?.contextKind == WearKind.PLAYLIST && state.contextId == p.id
                val item = WearItem(WearKind.PLAYLIST, p.id, p.name, p.songCount?.let(::songsLabel))
                Box(Modifier.padding(horizontal = 22.dp)) { GalaxyRow(item, here) { onOpen(item) } }
            }
        }
        item(key = "settings") { SettingsShortcut(onSettings) }
    }
}

/** A playlist in the Galaxy list: a 44 dp cover, the name and how many songs. */
@Composable
private fun GalaxyRow(item: WearItem, playing: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fitRound().heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics { if (playing) contentDescription = "${item.title}, sonando" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemTile(item.kind, item.id, size = 44.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            FitText(item.title, style = kalenaStyle(15.sp), color = if (playing) WatchColors.Accent else Color.White, minSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                }
                item.subtitle?.let { Text(it, fontSize = 12.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}
