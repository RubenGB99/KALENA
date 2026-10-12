package com.rubengb.kalena.watch

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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

/**
 * «Sonando»: the cover well darkened behind (title and artist read on any cover, also light ones),
 * title and artist moving by themselves when long, previous / pause / next with the song's
 * progress around pause, the queue and the heart. The bezel turns the phone's volume, with a
 * small indicator that shows while turning and hides by itself. With nothing playing, a clear
 * notice and a way to choose music.
 */
@Composable
fun NowPlayingScreen(ui: WatchUi, onControl: (String) -> Unit, onQueue: () -> Unit, onBrowse: () -> Unit, active: Boolean = true) {
    val state = ui.state
    if (state?.songId == null) {
        NothingPlaying(ui.problem, onBrowse)
        return
    }
    // The bezel: the phone's volume (in lists it scrolls instead; never both at once).
    val focus = remember { FocusRequester() }
    var turned by remember { mutableFloatStateOf(0f) }
    var lastTurn by remember { mutableLongStateOf(0L) }
    var shownVolume by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(state.volume) { if (System.currentTimeMillis() - lastTurn > 600) shownVolume = state.volume }
    LaunchedEffect(active) { if (active) runCatching { focus.requestFocus() } }
    val volumeVisible by produceState(false, lastTurn) {
        if (lastTurn == 0L) return@produceState
        value = true
        delay(VOLUME_SHOWN_MS)
        value = false
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onRotaryScrollEvent { event ->
                turned += event.verticalScrollPixels
                while (kotlin.math.abs(turned) >= VOLUME_STEP_PX) {
                    val up = turned > 0
                    turned -= if (up) VOLUME_STEP_PX else -VOLUME_STEP_PX
                    onControl(if (up) WearAction.VOLUME_UP else WearAction.VOLUME_DOWN)
                    shownVolume = ((shownVolume ?: state.volume ?: 0.5f) + if (up) 1f / 15 else -1f / 15).coerceIn(0f, 1f)
                    lastTurn = System.currentTimeMillis()
                }
                true
            }
            .focusRequester(focus)
            .focusable(),
    ) {
        ui.art?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.55f), 0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f))))
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 10.dp, start = 22.dp, end = 22.dp)) {
                MovingText(state.title.orEmpty(), kalenaStyle(19.sp), Color.White)
                MovingText(state.artist.orEmpty(), TextStyle(fontSize = 14.sp), ArtistGrey)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoundButton(Icons.Rounded.SkipPrevious, "Anterior", 48.dp, Color.White.copy(alpha = 0.18f), Color.White) { onControl(WearAction.PREVIOUS) }
                Box(contentAlignment = Alignment.Center) {
                    ProgressRing(state, ui.stateAt, Modifier.size(72.dp))
                    RoundButton(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (state.isPlaying) "Pausar" else "Reproducir",
                        60.dp, Color.White, Color.Black,
                    ) { onControl(WearAction.TOGGLE) }
                }
                RoundButton(Icons.Rounded.SkipNext, "Siguiente", 48.dp, Color.White.copy(alpha = 0.18f), Color.White) { onControl(WearAction.NEXT) }
            }
            // Phase 1: no «Reproducir en» (it arrives with the watch playing by itself).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(48.dp))
                RoundButton(Icons.AutoMirrored.Rounded.QueueMusic, "Cola y opciones", 48.dp, Color.Transparent, Color.White) { onQueue() }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (state.favorite) "Quitar de favoritos" else "Añadir a favoritos") { onControl(WearAction.FAVORITE) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(if (state.favorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border),
                        contentDescription = if (state.favorite) "En favoritos" else "No está en favoritos",
                        tint = if (state.favorite) WatchColors.Accent else Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = volumeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
        ) {
            VolumeIndicator(shownVolume ?: state.volume ?: 0f)
        }
    }
}

/** Nothing is playing on the phone: says so clearly, with a way to choose something. */
@Composable
private fun NothingPlaying(problem: String?, onBrowse: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(WatchColors.Surface), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicOff, contentDescription = null, tint = WatchColors.TextSecondary, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text("Nada sonando", style = kalenaStyle(20.sp), color = Color.White)
        Text(
            problem ?: "Elige una playlist o busca algo y sonará en el móvil.",
            color = WatchColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
        )
        Pill(onClick = onBrowse) { Text("Elegir música") }
    }
}

/**
 * The clean view (swiping down from «Sonando»): a big cover, play, title and artist; a double
 * tap skips to the next song. The same as «En reposo», at hand at any moment.
 */
@Composable
fun CleanScreen(ui: WatchUi, onControl: (String) -> Unit) {
    val state = ui.state
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onControl(WearAction.NEXT) }) }
            .semantics { onClick(label = "Siguiente canción (doble toque)") { onControl(WearAction.NEXT); true } }
            .padding(horizontal = 26.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (state?.songId == null) {
            KalenaLogo(height = 34.dp)
            Spacer(Modifier.height(8.dp))
            Text("Nada sonando", style = kalenaStyle(18.sp), color = WatchColors.TextSecondary)
            return@Column
        }
        Box(contentAlignment = Alignment.Center) {
            val art = ui.art
            if (art != null) {
                Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(104.dp).clip(RoundedCornerShape(18.dp)))
            } else {
                Box(Modifier.size(104.dp).clip(RoundedCornerShape(18.dp)).background(WatchColors.Surface))
            }
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                    .clickable(role = Role.Button, onClickLabel = if (state.isPlaying) "Pausar" else "Reproducir") { onControl(WearAction.TOGGLE) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        MovingText(state.title.orEmpty(), kalenaStyle(18.sp), Color.White)
        MovingText(state.artist.orEmpty(), TextStyle(fontSize = 13.sp), ArtistGrey)
    }
}

/** One line that moves by itself to show all of it when it does not fit (titles, artists). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MovingText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = style,
        color = color,
        maxLines = 1,
        textAlign = TextAlign.Center,
        modifier = modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 2_000),
    )
}

/** The song's progress around the play button; it moves on by itself between the phone's answers. */
@Composable
private fun ProgressRing(state: WearState, stateAt: Long, modifier: Modifier) {
    val now by produceState(System.currentTimeMillis(), state.isPlaying, stateAt) {
        value = System.currentTimeMillis()
        while (state.isPlaying) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }
    val duration = state.durationMs
    val position = state.positionMs + if (state.isPlaying) (now - stateAt).coerceAtLeast(0) else 0
    val progress = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Canvas(modifier) {
        val stroke = 3.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(Color.White.copy(alpha = 0.18f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(WatchColors.Accent, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

/** The phone's volume while the bezel turns: a small bar that fills. */
@Composable
private fun VolumeIndicator(volume: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(width = 8.dp, height = 64.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.22f)), contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(volume.coerceIn(0f, 1f)).background(WatchColors.Accent))
        }
        Spacer(Modifier.height(4.dp))
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Volumen ${(volume * 100).toInt()} %", tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/** The artist under the title: light enough to read over any cover. */
private val ArtistGrey = Color(0xFFD5D8DD)
private const val VOLUME_STEP_PX = 40f
private const val VOLUME_SHOWN_MS = 1_500L

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Dp, background: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(background).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** «Cola y opciones»: what is playing from, shuffle, repeat and the sleep timer. */
@Composable
fun QueueScreen(ui: WatchUi, onControl: (String) -> Unit, onTimer: () -> Unit) {
    val state = ui.state
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Cola", style = kalenaStyle(24.sp))
        Text("Reproduciendo", color = WatchColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Text(
            state?.contextTitle ?: "Cola de reproducción",
            style = if (state?.contextTitle != null) kalenaStyle(17.sp) else TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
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
        Modifier.fillMaxWidth().clip(CircleShape).background(WatchColors.Surface)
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
                Text(state.title.orEmpty(), style = kalenaStyle(17.sp), color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
