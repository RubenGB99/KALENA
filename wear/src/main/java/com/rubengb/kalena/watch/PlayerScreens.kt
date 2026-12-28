package com.rubengb.kalena.watch

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.vectorResource
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.blur
import androidx.compose.ui.semantics.customActions
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material.icons.rounded.MusicNote
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Nobody sees the text now (in ambient, or with another screen over it): it does not move. */
internal val LocalStillText = androidx.compose.runtime.staticCompositionLocalOf { false }

/** One line that moves by itself to show all of it when it does not fit (titles, artists). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MovingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Text(
        remember(text) { forKalenaFont(text) },
        style = style,
        color = color,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = if (WatchLook.material && LocalStillText.current) modifier else modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 2_000),
    )
}

/**
 * The phone's volume (watch 1.6.0, Jorge's note of 16-oct, point 12; both styles): the cover
 * blurred and darkened behind, an arc open at the bottom that fills with the level, a note in the
 * middle with the percentage, and «Volumen · Móvil» (or the Bluetooth speaker or headphones it
 * plays on). Turn the bezel, or drag a finger along the arc; what is chosen goes to the phone a
 * few times a second, never once per step. It stops at 0 and at the top. It closes by itself a
 * few seconds after the last touch, or with the back gesture. A screen reader says the level and
 * has «Subir» and «Bajar».
 */
@Composable
fun VolumeScreen(
    ui: WatchUi,
    onSet: (Int) -> Unit,
    onClose: () -> Unit,
    /**
     * Inmersivo (1.7.0, Rubén, 20-oct): the music passes from the phone to the watch's speaker
     * or back; null where there is no choice (Galaxy).
     */
    onOutput: (() -> Unit)? = null,
) {
    val max = ui.state?.volumeMax?.takeIf { it > 0 } ?: 15
    var step by remember { mutableIntStateOf(ui.state?.volumeStep ?: ((ui.state?.volume ?: 0.5f) * max).toInt()) }
    var sent by remember { mutableIntStateOf(step) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // The phone's answer, once the touches stop.
    LaunchedEffect(ui.state?.volumeStep, ui.state?.volume) {
        val s = ui.state ?: return@LaunchedEffect
        val now = s.volumeStep ?: s.volume?.let { (it * max).toInt() } ?: return@LaunchedEffect
        if (System.currentTimeMillis() - lastTouch > 700) {
            step = now
            sent = now
        }
    }
    // A few sends a second at most, the last one always.
    LaunchedEffect(Unit) {
        while (true) {
            delay(VOLUME_SEND_MS)
            if (step != sent) {
                sent = step
                onSet(step)
            }
        }
    }
    val latest by androidx.compose.runtime.rememberUpdatedState(step)
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { if (latest != sent) onSet(latest) }
    }
    LaunchedEffect(lastTouch) {
        delay(VOLUME_OPEN_MS)
        onClose()
    }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun set(next: Int) {
        val clamped = next.coerceIn(0, max)
        lastTouch = System.currentTimeMillis()
        if (clamped == step) return
        step = clamped
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }
    val level = step.toFloat() / max
    val context = androidx.compose.ui.platform.LocalContext.current
    val still = remember { reduceMotion(context) }
    val arc by androidx.compose.animation.core.animateFloatAsState(
        level,
        if (still) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(160),
        label = "volumeArc",
    )
    val percent = (level * 100).toInt()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    var turned by remember { mutableFloatStateOf(0f) }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black)
            .semantics {
                stateDescription = "Volumen al $percent %"
                customActions = listOf(
                    androidx.compose.ui.semantics.CustomAccessibilityAction("Subir") { set(step + 1); true },
                    androidx.compose.ui.semantics.CustomAccessibilityAction("Bajar") { set(step - 1); true },
                )
            }
            .onRotaryScrollEvent {
                turned += it.verticalScrollPixels
                if (kotlin.math.abs(turned) >= VOLUME_ROTARY_PX) {
                    set(step + if (turned > 0) 1 else -1)
                    turned = 0f
                }
                true
            }
            .focusRequester(focus)
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        val u = maxWidth / 240f
        val art = ui.shownArt
        if (art != null) {
            Image(
                art, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(24.dp),
            )
        } else {
            Box(Modifier.fillMaxSize().background(ui.state?.artColor?.let { Color(it) } ?: WatchColors.Surface))
        }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)))
        val ring = u * 156f
        // Much thicker while the finger is on it (Jorge, 10-nov); the canvas keeps its size.
        var touching by remember { mutableStateOf(false) }
        val stroke by androidx.compose.animation.core.animateDpAsState(if (touching) u * 24f else u * 8f, label = "volumeStroke")
        Canvas(
            Modifier.size(ring + u * 27f).pointerInput(max) {
                // Along the arc: where the finger is says the level (only near the arc, not in the middle).
                val centre = Offset(size.width / 2f, size.height / 2f)
                val radius = (ring / 2).toPx()
                val reach = 22.dp.toPx()
                fun levelAt(p: Offset): Int? {
                    val v = p - centre
                    if (kotlin.math.abs(v.getDistance() - radius) > reach) return null
                    return (arcFraction(v) * max).let { kotlin.math.round(it).toInt() }
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val first = levelAt(down.position) ?: return@awaitEachGesture
                    down.consume()
                    touching = true
                    try {
                        set(first)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            set((arcFraction(change.position - centre) * max).let { kotlin.math.round(it).toInt() })
                        }
                    } finally {
                        touching = false
                    }
                }
            },
        ) {
            val s = stroke.toPx()
            val d = ring.toPx()
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            // As Samsung's own (Jorge's reference, 11-nov): a grey that lightens towards the
            // level, over a dim track; while dragging, much thicker with a white knob at the end.
            drawArc(Color.White.copy(alpha = 0.18f), 135f, 270f, false, topLeft, Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
            if (arc > 0.001f) {
                val c = Offset(size.width / 2, size.height / 2)
                rotate(135f, c) {
                    drawArc(
                        Brush.sweepGradient(0f to Color(0xFF8A8A8E), (0.75f * arc).coerceAtLeast(0.01f) to Color(0xFFE4E4E6), 1f to Color(0xFFE4E4E6), center = c),
                        0f, 270f * arc, false, topLeft, Size(d, d), style = Stroke(s, cap = StrokeCap.Round),
                    )
                }
                if (touching) {
                    val a = Math.toRadians((135f + 270f * arc).toDouble())
                    val knob = Offset(c.x + d / 2 * kotlin.math.cos(a).toFloat(), c.y + d / 2 * kotlin.math.sin(a).toFloat())
                    drawCircle(Color.White, radius = s * 0.4f, center = knob)
                }
            }
        }
        // A bigger note in the middle, and the percentage low, in the arc's gap (Jorge, 11-nov, as Samsung's).
        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(54.dp))
        Text("$percent %", style = kalenaStyle(22.sp), color = Color.White, modifier = Modifier.offset(y = u * 62f))
        if (onOutput == null) {
            Text(
                "Volumen · " + (ui.state?.output ?: "Móvil"),
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = u * 22f, start = u * 60f, end = u * 60f),
            )
        } else {
            // Where it sounds, and a touch to take it to the other one: «Reloj» / «Móvil».
            val onWatch = ui.state?.output == WatchSpeaker.ON_WATCH
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = u * 16f)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.16f))
                    .clickable(onClickLabel = if (onWatch) "Pasar la música al móvil" else "Pasar la música al reloj") {
                        lastTouch = System.currentTimeMillis()
                        onOutput()
                    }
                    .padding(horizontal = u * 12f, vertical = u * 6f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (onWatch) Icons.Rounded.Watch else Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(u * 16f),
                )
                Spacer(Modifier.width(u * 5f))
                Text(
                    if (onWatch) "Reloj" else (ui.state?.output ?: "Móvil"),
                    fontSize = 12.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = u * 80f),
                )
                Spacer(Modifier.width(u * 5f))
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(u * 14f))
            }
        }
    }
}

/**
 * How far along the volume's arc (open at the bottom, from bottom-left round to bottom-right) the
 * point [v] from its centre is, 0 to 1; in the opening, the nearer end.
 */
internal fun arcFraction(v: Offset): Float {
    // From the top, clockwise; the arc starts at 225° (bottom-left) and runs 270°.
    var a = Math.toDegrees(kotlin.math.atan2(v.x.toDouble(), -v.y.toDouble())).toFloat()
    if (a < 0f) a += 360f
    val along = (a - 225f + 360f) % 360f
    return when {
        along <= 270f -> along / 270f
        along < 315f -> 1f
        else -> 0f
    }
}

/** Sends of the volume to the phone: at most one this often. */
private const val VOLUME_SEND_MS = 250L
/** Bezel turned this much: one step of volume. */
private const val VOLUME_ROTARY_PX = 40f

/** The volume's icon for its level: silence at 0, one wave low, two waves high. */
fun volumeIconFor(step: Int, max: Int): ImageVector = when {
    step <= 0 -> Icons.AutoMirrored.Rounded.VolumeOff
    step * 2 < max -> Icons.AutoMirrored.Rounded.VolumeDown
    else -> Icons.AutoMirrored.Rounded.VolumeUp
}

/** The volume button's icon on the controls, from what the phone last said. */
fun volumeIcon(state: WearState?): ImageVector {
    val max = state?.volumeMax?.takeIf { it > 0 } ?: return Icons.AutoMirrored.Rounded.VolumeUp
    return volumeIconFor(state.volumeStep ?: return Icons.AutoMirrored.Rounded.VolumeUp, max)
}

private const val VOLUME_OPEN_MS = 3_500L

/** «Cola y opciones»: what is playing from, shuffle, repeat and the sleep timer. */
@Composable
fun QueueScreen(
    ui: WatchUi,
    onControl: (String) -> Unit,
    onTimer: () -> Unit,
    onRefresh: () -> Unit,
    onMore: () -> Unit,
    onSkipTo: (Int) -> Unit,
    /** Material (28-dic): where it sounds and «Añadir a lista», which left the player for the cover's sake. */
    onOutput: () -> Unit = {},
    onSave: () -> Unit = {},
) {
    val state = ui.state
    val queue = ui.queue
    val list = rememberScalingLazyListState()
    // The queue again whenever the song changes (also on opening).
    LaunchedEffect(state?.songId) { onRefresh() }
    val nearEnd by remember {
        derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index >= list.layoutInfo.totalItemsCount - 4 } == true }
    }
    LaunchedEffect(nearEnd, queue?.songs?.size) { if (nearEnd) onMore() }
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            if (WatchLook.material) materialQueueHead(state, onControl, onTimer, onOutput, onSave)
            else {
            item { Text("Cola", style = kalenaStyle(24.sp)) }
            item { Text("Reproduciendo", color = WatchColors.TextSecondary, fontSize = 14.sp) }
            item {
                FitText(
                    state?.contextTitle ?: "Cola de reproducción",
                    style = if (state?.contextTitle != null) kalenaStyle(17.sp) else kalenaStyle(16.sp),
                    color = WatchColors.Text,
                    minSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Toggle(Icons.Rounded.Shuffle, "Aleatorio", active = state?.shuffle == true) { onControl(WearAction.SHUFFLE) }
                    Toggle(
                        if (state?.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        when (state?.repeat) { 1 -> "Repetir la canción"; 2 -> "Repetir todo"; else -> "Repetir" },
                        active = (state?.repeat ?: 0) != 0,
                    ) { onControl(WearAction.REPEAT) }
                    val timerOn = state?.sleepMinutesLeft != null || state?.sleepEndOfSong == true
                    Toggle(Icons.Rounded.Timer, "Temporizador", active = timerOn, below = state?.sleepMinutesLeft?.let { "$it min" }) { onTimer() }
                }
            }
            }
            // The song playing (Kalena's green, the bars) and the next ones, in order (Jorge's
            // note of 13-oct, night). Tapping one jumps to it.
            val songs = queue?.songs.orEmpty()
            songs.forEachIndexed { i, song ->
                item(key = "q:${song.queueIndex ?: i}:${song.id}") {
                    val playing = song.id == state?.songId
                    // With each song's cover, as Spotify's (Rubén's video of 21-oct).
                    ItemRow(song, playing = playing) { if (!playing) song.queueIndex?.let(onSkipTo) }
                }
            }
            if (queue == null || queue.loading && songs.isEmpty()) items(3) { SkeletonLine() }
        }
    }
}

/**
 * Material's top of the queue: five pieces as the phone's, in the cover's colour when on: shuffle, repeat
 * and the timer; where it sounds and «Añadir a lista»; then what it plays from.
 */
private fun androidx.wear.compose.foundation.lazy.ScalingLazyListScope.materialQueueHead(
    state: WearState?, onControl: (String) -> Unit, onTimer: () -> Unit, onOutput: () -> Unit, onSave: () -> Unit,
) {
    item { Text("Cola", style = kalenaStyle(22.sp)) }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            QueuePiece(Icons.Rounded.Shuffle, "Aleatorio", state?.shuffle == true) { onControl(WearAction.SHUFFLE) }
            QueuePiece(
                if (state?.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                when (state?.repeat) { 1 -> "Repetir la canción"; 2 -> "Repetir todo"; else -> "Repetir" }, (state?.repeat ?: 0) != 0,
            ) { onControl(WearAction.REPEAT) }
            QueuePiece(Icons.Rounded.Timer, "Temporizador", state?.sleepMinutesLeft != null || state?.sleepEndOfSong == true, state?.sleepMinutesLeft?.let { "$it min" }) { onTimer() }
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            QueuePiece(outputIcon(outputOf(state)), "Suena en ${outputName(state)}. Elegir dónde", false, wide = true, onClick = onOutput)
            QueuePiece(
                androidx.compose.ui.graphics.vector.ImageVector.vectorResource(if (state?.favorite == true) R.drawable.ic_favorite else R.drawable.ic_favorite_border),
                if (state?.favorite == true) "Guardada. Añadir a lista" else "Añadir a lista", state?.favorite == true, wide = true, enabled = state?.songId != null, onClick = onSave,
            )
        }
    }
    item {
        FitText(state?.contextTitle ?: "Cola de reproducción", style = kalenaStyle(15.sp), color = WatchColors.Text, minSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun QueuePiece(icon: ImageVector, label: String, active: Boolean, below: String? = null, wide: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val ink = if (active) WatchColors.OnAccent else Color.White
    val one = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp * 0.23f
    val width = if (wide) (one * 1.5f + 2.5f).dp else one.dp
    Column(
        Modifier.size(width, 48.dp).clip(RoundedCornerShape(18.dp)).background(if (active) WatchColors.Accent else WatchColors.Surface)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label; stateDescription = if (active) "activado" else "" },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) ink else ink.copy(alpha = DIMMED), modifier = Modifier.size(if (below != null) 19.dp else 23.dp))
        below?.let { Text(it, fontSize = 11.sp, color = ink) }
    }
}

/** An option: in Kalena's green with a dot under it when on (not only the colour says it). */
@Composable
private fun Toggle(icon: ImageVector, label: String, active: Boolean, below: String? = null, onClick: () -> Unit) {
    Column(
        Modifier.size(width = 56.dp, height = 72.dp).clip(CircleShape)
            .clickable(role = Role.Switch, onClickLabel = label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            contentDescription = "$label, ${if (active) "activado" else "desactivado"}",
            tint = if (active) WatchColors.Accent else Color.White,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.height(4.dp))
        if (below != null) {
            Text(below, fontSize = 11.sp, color = WatchColors.Accent)
        } else if (active) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(WatchColors.Accent))
        }
    }
}

/** «Temporizador de apagado»: some minutes, the end of the song, or off (the same timer as the phone's). */
@Composable
fun TimerScreen(ui: WatchUi, onChoose: (action: String, minutes: Int?) -> Unit) {
    val list = rememberScalingLazyListState()
    val on = ui.state?.sleepMinutesLeft != null || ui.state?.sleepEndOfSong == true
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { Text("Temporizador", style = kalenaStyle(20.sp)) }
            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                item { Option("$minutes minutos") { onChoose(WearAction.SLEEP_MINUTES, minutes) } }
            }
            item { Option("Al acabar la canción") { onChoose(WearAction.SLEEP_END_OF_SONG, null) } }
            if (on) item { Option("Apagar el temporizador", color = Color(0xFFFF8A80)) { onChoose(WearAction.SLEEP_OFF, null) } }
        }
    }
}

@Composable
private fun Option(label: String, color: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().fitRound().clip(CircleShape).background(WatchColors.Surface)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
    ) { Text(label, color = color, fontSize = 15.sp) }
}

/**
 * «En reposo» (ambient): the time, what is playing and Kalena's logo, on black and with
 * outlines only (the screen stays dimly on; nothing bright or moving).
 */
@Composable
fun AmbientScreen(state: WearState?, now: Long) {
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(time, style = kalenaStyle(30.sp), color = Color.White)
        if (state?.songId != null) {
            Box(Modifier.size(56.dp).border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(28.dp),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FitText(state.title.orEmpty(), style = kalenaStyle(17.sp), color = Color.White.copy(alpha = 0.9f), minSize = 14.sp, textAlign = TextAlign.Center)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KalenaLogo(height = 14.dp, tint = Color.White.copy(alpha = 0.6f))
                    Spacer(Modifier.width(6.dp))
                    Text(state.artist.orEmpty(), fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            KalenaLogo(height = 28.dp, tint = Color.White.copy(alpha = 0.6f))
            Spacer(Modifier.height(1.dp))
        }
    }
}
