package com.rubengb.kalena.watch

import androidx.compose.foundation.Image
import androidx.compose.ui.semantics.stateDescription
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
        modifier = modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 2_000),
    )
}

/**
 * The phone's volume on the screen (1.2.0): big − and + buttons and an arc around the edge that
 * shows the level. The watch's bezel scrolls Kalena, so the volume always goes by buttons. It
 * closes by itself a few seconds after the last touch, or with the back gesture.
 *
 * 1.3.0 (Jorge's note): no number (phones with more volume steps than Android tells apps, like
 * Samsung's, made it jump); the arc moves smoothly and the icon says the level (silence at 0, one
 * wave low, two waves high). At 0 the − is off and does nothing; at the top the + is. The name
 * of the Bluetooth speaker or headphones it plays on, when it does. A screen reader still says
 * the level («Volumen al 50 %»).
 */
@Composable
fun VolumeScreen(ui: WatchUi, onControl: (String) -> Unit, onClose: () -> Unit) {
    val max = ui.state?.volumeMax?.takeIf { it > 0 } ?: 15
    var step by remember { mutableIntStateOf(ui.state?.volumeStep ?: ((ui.state?.volume ?: 0.5f) * max).toInt()) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // The phone's answer, once the presses stop.
    LaunchedEffect(ui.state?.volumeStep, ui.state?.volume) {
        val s = ui.state ?: return@LaunchedEffect
        val now = s.volumeStep ?: s.volume?.let { (it * max).toInt() } ?: return@LaunchedEffect
        if (System.currentTimeMillis() - lastTouch > 700) step = now
    }
    LaunchedEffect(lastTouch) {
        delay(VOLUME_OPEN_MS)
        onClose()
    }
    fun change(up: Boolean) {
        val next = (step + if (up) 1 else -1).coerceIn(0, max)
        if (next == step) return
        onControl(if (up) WearAction.VOLUME_UP else WearAction.VOLUME_DOWN)
        step = next
        lastTouch = System.currentTimeMillis()
    }
    val level = step.toFloat() / max
    val context = androidx.compose.ui.platform.LocalContext.current
    val still = remember { reduceMotion(context) }
    val arc by androidx.compose.animation.core.animateFloatAsState(
        level,
        if (still) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(220),
        label = "volumeArc",
    )
    val percent = (level * 100).toInt()
    Box(
        Modifier.fillMaxSize().background(Color.Black).semantics { stateDescription = "Volumen al $percent %" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            val size2 = Size(size.width - stroke, size.height - stroke)
            drawArc(Color.White.copy(alpha = 0.16f), 135f, 270f, false, Offset(inset, inset), size2, style = Stroke(stroke, cap = StrokeCap.Round))
            if (arc > 0.001f) drawArc(WatchColors.Accent, 135f, 270f * arc, false, Offset(inset, inset), size2, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // A bigger icon, closer to the buttons: no gap where the number was (Jorge's note of 13-oct).
            Icon(volumeIconFor(step, max), contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RoundButton(Icons.Rounded.Remove, "Bajar el volumen", 60.dp, WatchColors.Surface, Color.White, enabled = step > 0) { change(up = false) }
                RoundButton(Icons.Rounded.Add, "Subir el volumen", 60.dp, WatchColors.Surface, Color.White, enabled = step < max) { change(up = true) }
            }
            Text(
                ui.state?.output?.let { "Volumen de $it" } ?: "Volumen del móvil",
                fontSize = 12.sp,
                color = WatchColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp, start = 28.dp, end = 28.dp),
            )
        }
    }
}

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
            item { Text("Cola", style = kalenaStyle(24.sp)) }
            item { Text("Reproduciendo", color = WatchColors.TextSecondary, fontSize = 14.sp) }
            item {
                FitText(
                    state?.contextTitle ?: "Cola de reproducción",
                    style = if (state?.contextTitle != null) kalenaStyle(17.sp) else TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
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
            // The song playing (Kalena's green, the bars) and the next ones, in order (Jorge's
            // note of 13-oct, night). Tapping one jumps to it.
            val songs = queue?.songs.orEmpty()
            songs.forEach { song ->
                item(key = "q:${song.id}") {
                    val playing = song.id == state?.songId
                    SongLine(song, playing = playing) { if (!playing) song.queueIndex?.let(onSkipTo) }
                }
            }
            if (queue == null || queue.loading && songs.isEmpty()) items(3) { SkeletonLine() }
        }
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
