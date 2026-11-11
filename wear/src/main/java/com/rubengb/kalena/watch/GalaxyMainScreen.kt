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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.wear.compose.material.curvedText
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
                        .graphicsLayer {
                            translationY = if (shown == null) 0f else (2f - steps.value).coerceIn(0f, 1f) * height
                            // Design of 2-nov (as the watch's own sheets): a curved top while it rises,
                            // flat once it is up.
                            val curve = if (shown == null) 0f else ((2f - steps.value) / MENU_FLATTEN).coerceIn(0f, 1f)
                            if (curve > 0f) {
                                clip = true
                                shape = curvedTop(size.width * MENU_CURVE * curve)
                            } else {
                                clip = false
                            }
                        }
                        .background(Color.Black)
                        .nestedScroll(menu),
                ) {
                    GalaxyMenu(ui, shown, list, u, onSearch, onOpen, onRetry, onSettings)
                }
            }
        }
    }
}

/** The title and the artist on the controls, against the cover's (design of 2-nov: 18 → 23). */
// Jorge, 4-nov: a little smaller (23 → 21).
private const val CONTROLS_TEXT_SCALE = 21f / 18f

/** The controls' frosted glass: how much the cover blurs (dp) and how white the frost is. */
private const val FROST_BLUR = 22f
private const val FROST_WHITE = 0.06f

/** How deep the rising menu's top curves (share of the width: 56 of 240) and how near the top it flattens. */
private const val MENU_CURVE = 56f / 240f
private const val MENU_FLATTEN = 0.25f

/** A shape whose top is an arc [depth] deep at its sides (the middle reaches the top). */
private fun curvedTop(depth: Float) = androidx.compose.foundation.shape.GenericShape { size, _ ->
    moveTo(0f, depth)
    quadraticTo(size.width / 2f, -depth, size.width, depth)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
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
            // On the controls, frosted glass (Jorge, 4-nov): the cover blurs as they come in.
            art != null -> Image(
                art, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    val r = FROST_BLUR.dp.toPx() * c
                    renderEffect = if (r > 0.5f && android.os.Build.VERSION.SDK_INT >= 31) {
                        androidx.compose.ui.graphics.BlurEffect(r, r, androidx.compose.ui.graphics.TileMode.Clamp)
                    } else null
                },
            )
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
        // The glass: darker for the white controls, with a faint white frost (only darker on Wear OS 3, with no blur).
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (if (android.os.Build.VERSION.SDK_INT >= 31) 0.5f else 0.62f) * c)))
        if (android.os.Build.VERSION.SDK_INT >= 31) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = FROST_WHITE * c)))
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
                    // On the controls it gives way to the time curved along the edge (G4, 22-oct).
                    alpha = (1f - c * 2f).coerceIn(0f, 1f)
                },
            size = 22.sp,
        )
        if (c > 0.5f) CurvedClock(Modifier.fillMaxSize().alpha((c * 2f - 1f).coerceIn(0f, 1f)))
        Column(
            Modifier.align(Alignment.TopCenter).fillMaxWidth()
                .padding(top = u * lerp(152f, 24f, c), start = u * lerp(28f, 50f, c), end = u * lerp(28f, 50f, c))
                .graphicsLayer {
                    // On the controls about 12 % bigger than before (G4, 22-oct): no longer shrunk.
                    // Design of 2-nov: bigger again, 23 and 16.5 on the 240-unit face (title and artist).
                    val s = lerp(1f, CONTROLS_TEXT_SCALE, c)
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GalaxyMovingText(state.title.orEmpty(), kalenaStyle(18.sp), Color.White)
            GalaxyMovingText(state.artist.orEmpty(), kalenaStyle(13.sp), ArtistGrey)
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
    // Jorge's list of 24-oct, G1: the ring in the cover's own colour. The watch works it out from
    // the cover it shows (the phone's colour is an average and could be missing, which gave the
    // default teal with a purple cover); the phone's, and then the default, only without one.
    val tone = ui.clock?.vivid?.takeIf { ui.art != null && ui.artKey == state.artKey }?.let { Color(it) }
        ?: state.artColor?.let { Color(it) } ?: WatchColors.Accent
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
    // Jorge's note of 22-oct, G4: everything 10-15 % bigger and in proportion to the watch (40 and
    // 44 mm), placed on the round face: previous and next against its edge, the bottom row
    // following its curve (the side buttons a little higher). G9: the ring is the play button's
    // own outline, no dark gap. G1: «where it plays» in place of the heart, no pill under it.
    // Jorge's list of 24-oct, G1 (corrects G4 of 22-oct, which went too far): everything a share
    // of the face's diameter (240 units), the same on 40 and 44 mm. Play with its ring about 30 %
    // of the width, the ring thin (6 px of 480) and hugging the button; previous and next about
    // 18 %, whole inside the face with room to its edge; the bottom row all the same size (an
    // icon of about 28 px of 480 on a 48 px touch).
    val ringSize = u * RING_OF_FACE
    val ringStroke = u * RING_STROKE
    val playSize = ringSize - ringStroke * 2
    val skipSize = u * SKIP_OF_FACE
    val rowSize = u * ROW_OF_FACE
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            alpha = c
            translationY = (1f - c) * 24.dp.toPx()
        },
    ) {
        GalaxyButton(
            label = "Anterior", size = skipSize, background = Color.White.copy(alpha = 0.14f), enabled = on && !resume, press = prevPress,
            content = { m -> SkipIcon(next = false, trigger = prevTaps, tint = Color.White, still = still, modifier = m) },
            onHold = { hold(-1, it) },
            iconShare = SKIP_ICON,
            modifier = Modifier.align(Alignment.TopStart).padding(start = u * EDGE_GAP, top = u * CONTROLS_Y - skipSize / 2),
        ) { onControl(WearAction.PREVIOUS) }
        // The ring is no longer dragged in Galaxy (G2): previous and next are held instead.
        SeekRing(
            state = state,
            stateAt = ui.stateAt,
            canSeek = false,
            onSeek = onSeek,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = u * CONTROLS_Y - ringSize / 2).size(ringSize),
            ring = ringSize,
            touch = ringSize,
            // The phone's progress-bar colour when it sends it (Jorge, 11-nov: as on the phone).
            tone = state.accentColor?.let { Color(it) } ?: tone,
            shownMs = scrub,
            stroke = ringStroke,
        ) {
            Box(contentAlignment = Alignment.Center) {
                GalaxyButton(
                    label = if (playing) "Pausar" else if (resume) "Seguir con la última canción" else "Reproducir",
                    size = playSize, background = Color.White.copy(alpha = 0.16f), enabled = on, press = playPress,
                    content = { m ->
                        // The time being chosen, big, with the length small under it; play / pause fades back after.
                        androidx.compose.animation.Crossfade(
                            targetState = showTime,
                            animationSpec = tween(if (still) 0 else SCRUB_FADE_MS),
                            label = "scrubTime",
                        ) { time ->
                            if (time) {
                                Column(Modifier.size(playSize), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(clock(scrub ?: 0L), color = Color.White, fontSize = 21.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
                                    Text(clock(state.durationMs), color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, lineHeight = 12.sp)
                                }
                            } else {
                                Box(Modifier.size(playSize), contentAlignment = Alignment.Center) {
                                    PlayPauseIcon(isPlaying = playing, tint = Color.White, still = still, modifier = m)
                                }
                            }
                        }
                    },
                    // Pressed, it shrinks inside the ring and its light stays inside it (G9).
                    iconShare = PLAY_ICON,
                ) { onControl(if (resume) WearAction.RESUME else WearAction.TOGGLE) }
            }
        }
        GalaxyButton(
            label = "Siguiente", size = skipSize, background = Color.White.copy(alpha = 0.14f), enabled = on && !resume, press = nextPress,
            content = { m -> SkipIcon(next = true, trigger = nextTaps, tint = Color.White, still = still, modifier = m) },
            onHold = { hold(1, it) },
            iconShare = SKIP_ICON,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = u * EDGE_GAP, top = u * CONTROLS_Y - skipSize / 2),
        ) { onControl(WearAction.NEXT) }
        // The bottom row on the curve: volume and «where it plays» a little higher than the queue.
        val rowSideX = u * ROW_SIDE_X
        // G5 (24-oct): the three drawn as one set, all the same size and line.
        val muted = ui.state?.let { it.volumeMax != null && it.volumeMax!! > 0 && (it.volumeStep ?: 1) <= 0 } == true
        GalaxyButton(
            label = "Volumen", size = rowSize, background = Color.Transparent, enabled = on,
            content = { m -> GalaxyRowIcon(if (muted) GalaxyRowGlyph.VOLUME_OFF else GalaxyRowGlyph.VOLUME, m) },
            iconShare = ROW_ICON,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = u * ROW_SIDE_Y - rowSize / 2).offset(x = -rowSideX),
        ) { onVolume() }
        GalaxyButton(
            label = "Cola y opciones", size = rowSize, background = Color.Transparent, enabled = on && !resume,
            content = { m -> GalaxyRowIcon(GalaxyRowGlyph.QUEUE, m) },
            iconShare = ROW_ICON,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = u * ROW_MIDDLE_Y - rowSize / 2),
        ) { onQueue() }
        // G1 (22-oct): where it plays, and a touch to choose another; G5 (24-oct): always the same
        // icon (a play triangle with two arcs), no longer the device's.
        GalaxyButton(
            label = "Suena en ${outputName(state)}. Conectar un dispositivo", size = rowSize, background = Color.Transparent, enabled = on,
            content = { m -> GalaxyRowIcon(GalaxyRowGlyph.OUTPUT, m) },
            iconShare = ROW_ICON,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = u * ROW_SIDE_Y - rowSize / 2).offset(x = rowSideX),
        ) { onOutput() }
    }
}

/**
 * G1 (24-oct): sizes in units of the 240-unit face: play with its ring, its ring's line, previous / next,
 * the bottom row (30: Jorge, 27-oct, found 24 too small on the watch; its icon is 60 % of it).
 * Jorge's review of 2.46.0, point 7 (measured on his capture: 1.13.1 had it, but it did not show):
 * the bottom row 30 → 36 and previous / next 43 → 48. Checked on the 240-unit face: previous and
 * next reach 102 of 120 from the centre and keep 18 to the play's ring; the side buttons of the
 * row reach 104 of 120, and 64 apart from the middle one.
 */
// Jorge's design of 2-nov on the watch's board (canvas «Wear OS · Reloj», tuned with him on the
// 240-unit face): previous / next 48 → 60 with their arrows at 73 % of the circle, play 66 → 76
// with its symbol at 76 % (smaller than the arrows' circle but its symbol the biggest), the bottom
// row 36 → 50 with its icons at 66 %, lower on the curve.
// Jorge, 4-nov: previous / next a little smaller (60 → 54), play's symbol bigger (76 → 86 %), its
// ring thicker (3 → 5), the controls and the bottom row a little lower (+4).
private const val RING_OF_FACE = 82f
// A little thicker (Jorge, 10-nov; on Galaxy's watch screen 11-nov).
private const val RING_STROKE = 6.5f
private const val SKIP_OF_FACE = 54f
private const val ROW_OF_FACE = 50f
/** How much of each button its symbol takes (design of 2-nov). */
private const val SKIP_ICON = 0.73f
private const val PLAY_ICON = 0.86f
private const val ROW_ICON = 0.66f
/**
 * Previous and next: this far from the round edge (canvas units), whole inside the face with room
 * to it (Jorge, 27-oct, on 1.13.0: 10 left them too close to the edge).
 */
private const val EDGE_GAP = 10f
/** The bottom row's centres: the side buttons higher, on the curve. */
private const val ROW_SIDE_Y = 194f
private const val ROW_MIDDLE_Y = 211f
/** The side buttons of the bottom row: this far from the middle (canvas units). */
private const val ROW_SIDE_X = 54f
/** Centre of previous, play and next (a little under the middle, for the bigger title above). */
private const val CONTROLS_Y = 128f

/** A touch on previous or next this long becomes going back or forward (G2). */
private const val HOLD_MS = 400L
/** Song per real time while held: about 5 s a second, a little more after a few seconds. */
private const val SCRUB_RATE = 5f
private const val SCRUB_FAST_RATE = 8f
private const val SCRUB_FASTER_AFTER_MS = 3_000L
/** After letting go, the time stays this long and then fades into play / pause. */
private const val SCRUB_LINGER_MS = 1_000L
private const val SCRUB_FADE_MS = 300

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
    /** How much of the button its symbol takes; null: half (60 % without a circle). */
    iconShare: Float? = null,
    modifier: Modifier = Modifier,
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
        modifier.size(size)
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
        val modifier = Modifier.size(size * (iconShare ?: if (background == Color.Transparent) 0.6f else 0.5f))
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
                Modifier.edgeShrink().padding(bottom = 8.dp).heightIn(min = 38.dp).clip(RoundedCornerShape(19.dp)).background(Color(0xFF1E1F23))
                    .clickable(role = Role.Button, onClick = onSearch).padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text("Buscar", fontSize = 16.sp, color = Color.White)
            }
        }
        // What is kept on the watch (1.8.0): first; without the phone, all there is.
        if (kept.isNotEmpty()) {
            item(key = "dlt") { Text("Descargas", fontSize = 13.sp, color = WatchColors.TextSecondary, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) }
            items(kept, key = { "dl:${it.kind}:${it.id}" }) { item ->
                Box(Modifier.edgeShrink().padding(horizontal = 22.dp)) { GalaxyRow(item, false) { onOpen(item) } }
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
                Box(Modifier.edgeShrink().padding(horizontal = 22.dp)) { GalaxyRow(item, here) { onOpen(item) } }
            }
        }
        item(key = "settings") { SettingsShortcut(onSettings) }
    }
}

/** A playlist in the Galaxy list: a 50 dp cover, the name and how many songs (12 % bigger, G4). */
@Composable
private fun GalaxyRow(item: WearItem, playing: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fitRound().heightIn(min = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics { if (playing) contentDescription = "${item.title}, sonando" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ItemTile(item.kind, item.id, size = 50.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            FitText(item.title, style = kalenaStyle(17.sp), color = if (playing) WatchColors.Accent else Color.White, minSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                }
                item.subtitle?.let { Text(it, fontSize = 13.5.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/**
 * Galaxy's title and artist (Jorge's note of 22-oct, G2): if they fit, still and centred; if not,
 * after a pause they move slowly to the left, a gap, and round again, never cut short. Moved by
 * its own clock (the system's marquee stood still on some watches, leaving «Flower In A Hurric»);
 * with «Reducir movimiento», still with «…».
 */
@Composable
internal fun GalaxyMovingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val still = remember { reduceMotion(context) }
    val shown = remember(text) { forKalenaFont(text) }
    BoxWithConstraints(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val width = remember(shown, style) { measurer.measure(shown, style, maxLines = 1, softWrap = false).size.width.toFloat() }
        val room = constraints.maxWidth.toFloat()
        if (width <= room || still) {
            Text(shown, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            return@BoxWithConstraints
        }
        val gap = room / 3f
        val lap = width + gap
        val pxPerMs = with(LocalDensity.current) { MOVING_SPEED_DP_S.dp.toPx() } / 1000f
        var offset by remember(shown, room) { mutableFloatStateOf(0f) }
        LaunchedEffect(shown, room) {
            while (true) {
                offset = 0f
                kotlinx.coroutines.delay(MOVING_PAUSE_MS)
                val from = withFrameMillis { it }
                while (true) {
                    val moved = (withFrameMillis { it } - from) * pxPerMs
                    if (moved >= lap) break
                    offset = moved
                }
            }
        }
        val fade = with(LocalDensity.current) { 10.dp.toPx() }
        Box(
            Modifier.fillMaxWidth()
                .clipToBounds()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val f = (fade / size.width).coerceAtMost(0.3f)
                    drawRect(
                        Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
        ) {
            Row(
                Modifier.wrapContentWidth(Alignment.Start, unbounded = true).graphicsLayer { translationX = -offset },
            ) {
                Text(shown, style = style, color = color, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(with(LocalDensity.current) { gap.toDp() }))
                Text(shown, style = style, color = color, maxLines = 1, softWrap = false)
            }
        }
    }
}

private const val MOVING_SPEED_DP_S = 28f
private const val MOVING_PAUSE_MS = 1_800L

/**
 * The time on the controls, curved along the top of the round edge (Jorge's note of 22-oct, G4),
 * white, in Kalena's font.
 */
@Composable
private fun CurvedClock(modifier: Modifier) {
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000 - value % 60_000)
        }
    }
    val time = remember(now) { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(now)) }
    androidx.wear.compose.foundation.CurvedLayout(modifier, anchor = 270f) {
        curvedText(time, style = androidx.wear.compose.foundation.CurvedTextStyle(kalenaStyle(16.sp).copy(color = Color.White)))
    }
}

/**
 * In Galaxy's list, what comes near the top or the bottom of the round screen gets a little smaller
 * and fainter, as in the watch's own lists (Jorge's note of 22-oct, G4). Only drawing changes.
 */
private fun Modifier.edgeShrink(): Modifier = composed {
    var centre by remember { mutableFloatStateOf(Float.NaN) }
    var screen by remember { mutableFloatStateOf(0f) }
    this
        .onGloballyPositioned {
            val root = it.findRootCoordinates()
            screen = root.size.height.toFloat()
            centre = it.positionInRoot().y + it.size.height / 2f
        }
        .graphicsLayer {
            if (centre.isNaN() || screen <= 0f) return@graphicsLayer
            // 0 in the middle half of the screen, 1 at its top or bottom edge.
            val edge = ((kotlin.math.abs(centre / screen - 0.5f) - 0.25f) / 0.25f).coerceIn(0f, 1f)
            val s = 1f - EDGE_SHRINK * edge
            scaleX = s
            scaleY = s
            alpha = 1f - 0.4f * edge
        }
}

private const val EDGE_SHRINK = 0.18f
