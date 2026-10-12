package com.rubengb.kalena.watch

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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
 * the playlists. It scrolls freely (no snapping) with the finger or the bezel, with the position
 * bar on the right edge. With nothing playing, the notice and then the playlists.
 */
@Composable
fun MainScreen(
    ui: WatchUi,
    list: LazyListState,
    onControl: (String) -> Unit,
    onVolume: () -> Unit,
    onQueue: () -> Unit,
    onSearch: () -> Unit,
    onOpen: (WearItem) -> Unit,
    onRetry: () -> Unit,
) {
    val state = ui.state
    val playing = state?.songId != null
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Scaffold(positionIndicator = { PositionIndicator(lazyListState = list) }) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            // The cover leaves the top of the play button showing: there is more below.
            val heroHeight = maxHeight - PEEK
            LazyColumn(
                state = list,
                modifier = Modifier
                    .fillMaxSize()
                    .rotaryScrollable(RotaryScrollableDefaults.behavior(list), focus),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(bottom = 36.dp),
            ) {
                when {
                    playing -> {
                        item(key = "cover") { Cover(ui, state!!, Modifier.fillMaxWidth().height(heroHeight)) }
                        item(key = "controls") { Controls(ui, state!!, onControl, onVolume, onQueue) }
                    }
                    state == null && ui.problem == null -> item(key = "wait") { Waiting(Modifier.fillMaxWidth().height(heroHeight)) }
                    else -> item(key = "nothing") { NothingPlaying(ui.problem) }
                }
                item(key = "search") {
                    Pill(onClick = onSearch, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)) {
                        Icon(Icons.Rounded.Search, null, tint = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("Buscar", fontSize = 18.sp)
                    }
                }
                when {
                    ui.problem != null && ui.playlists == null -> item(key = "problem") { Problem(ui.problem, onRetry) }
                    ui.playlists == null -> items(4) { Box(Modifier.padding(horizontal = 22.dp)) { SkeletonRow() } }
                    ui.playlists.isEmpty() -> item(key = "empty") { Hint("No tienes playlists todavía.") }
                    else -> items(ui.playlists, key = { "p:${it.id}" }) { p ->
                        val here = state?.contextKind == WearKind.PLAYLIST && state.contextId == p.id
                        val item = WearItem(WearKind.PLAYLIST, p.id, p.name, p.songCount?.let(::songsLabel))
                        Box(Modifier.padding(horizontal = 22.dp)) { ItemRow(item = item, playing = here, onClick = { onOpen(item) }) }
                    }
                }
            }
        }
    }
}

/** How much of the controls shows under the cover. */
private val PEEK = 26.dp

/**
 * The cover over the whole watch, darker at the bottom so the title (two lines if needed) and
 * the artist always read; the time on top in a light tone of the cover's own colour.
 */
@Composable
private fun Cover(ui: WatchUi, state: WearState, modifier: Modifier) {
    Box(modifier) {
        val art = ui.art
        if (art != null) {
            Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(WatchColors.Surface), contentAlignment = Alignment.Center) {
                KalenaLogo(height = 40.dp, tint = Color.White.copy(alpha = 0.25f))
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.42f to Color.Transparent, 0.72f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black),
            ),
        )
        CoverClock(ui.clock, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
        Column(
            Modifier.align(Alignment.BottomCenter).padding(start = 30.dp, end = 30.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                state.title.orEmpty(),
                style = kalenaStyle(20.sp),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            MovingText(state.artist.orEmpty(), TextStyle(fontSize = 14.sp), ArtistGrey)
        }
    }
}

/**
 * The time on the cover, in Kalena's font and in [tone]'s colour (it fades to the next song's),
 * with the soft two-layer shadow of the logo on the playlists' covers.
 */
@Composable
private fun CoverClock(tone: ClockTone?, modifier: Modifier) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(60_000 - value % 60_000)
        }
    }
    val color by animateColorAsState(tone?.let { Color(it.color) } ?: Color.White, tween(450), label = "clockColor")
    val shade = if (tone?.lighter == false) Color.White else Color.Black
    val size = 20.sp
    val px = with(LocalDensity.current) { size.toPx() }
    val time = remember(now) { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)) }
    Box(modifier) {
        Text(time, style = kalenaStyle(size).copy(shadow = Shadow(shade.copy(alpha = 0.55f), Offset.Zero, px * 7f / 28f)), color = color)
        Text(time, style = kalenaStyle(size).copy(shadow = Shadow(shade.copy(alpha = 0.8f), Offset.Zero, px * 2f / 28f)), color = color)
    }
}

/** Previous, play with the song's progress around it, next; under them volume, queue and the heart. */
@Composable
private fun Controls(ui: WatchUi, state: WearState, onControl: (String) -> Unit, onVolume: () -> Unit, onQueue: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundButton(Icons.Rounded.SkipPrevious, "Anterior", 48.dp, WatchColors.Surface, Color.White) { onControl(WearAction.PREVIOUS) }
            Box(contentAlignment = Alignment.Center) {
                ProgressRing(state, ui.stateAt, Modifier.size(72.dp))
                RoundButton(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (state.isPlaying) "Pausar" else "Reproducir",
                    60.dp, Color.White, Color.Black,
                ) { onControl(WearAction.TOGGLE) }
            }
            RoundButton(Icons.Rounded.SkipNext, "Siguiente", 48.dp, WatchColors.Surface, Color.White) { onControl(WearAction.NEXT) }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.AutoMirrored.Rounded.VolumeUp, "Volumen", 46.dp, WatchColors.Surface, Color.White) { onVolume() }
            RoundButton(Icons.AutoMirrored.Rounded.QueueMusic, "Cola y opciones", 46.dp, WatchColors.Surface, Color.White) { onQueue() }
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(WatchColors.Surface)
                    .clickable(role = Role.Button, onClickLabel = if (state.favorite) "Quitar de favoritos" else "Añadir a favoritos") { onControl(WearAction.FAVORITE) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (state.favorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border),
                    contentDescription = if (state.favorite) "En favoritos" else "No está en favoritos",
                    tint = if (state.favorite) WatchColors.Accent else Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** While the phone first answers: the logo where the cover goes. */
@Composable
private fun Waiting(modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) { KalenaLogo(height = 34.dp) }
}

/** Nothing plays on the phone (or it cannot be reached): says so; the playlists follow below. */
@Composable
private fun NothingPlaying(problem: String?) {
    Column(
        Modifier.fillMaxWidth().padding(start = 26.dp, end = 26.dp, top = 30.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(46.dp).clip(CircleShape).background(WatchColors.Surface), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicOff, contentDescription = null, tint = WatchColors.TextSecondary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("Nada sonando", style = kalenaStyle(19.sp), color = Color.White)
        Text(
            problem ?: "Elige una playlist o busca algo y sonará en el móvil.",
            color = WatchColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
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

@Composable
fun RoundButton(icon: ImageVector, label: String, size: Dp, background: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(background).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** The artist under the title: light enough to read over any cover. */
val ArtistGrey = Color(0xFFD5D8DD)
