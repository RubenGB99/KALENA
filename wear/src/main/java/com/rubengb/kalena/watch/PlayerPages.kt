package com.rubengb.kalena.watch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.delay

/**
 * The player of Inmersivo on the watch (Rubén's video of 21-oct, Spotify's watch app in Kalena's
 * look): two full screens one above the other in the main screen, with two dots on the right
 * saying which one shows. It opens on the controls; up (crown or finger), the cover; down, the start.
 *  - The controls: over the cover darkened, the time, the title moving when it is long and the
 *    artist in a light tone of the cover's colour; previous, play inside the song's ring and next,
 *    bare; under them where it sounds, the queue and «Añadir a lista». The ring, as Spotify's
 *    (Rubén, 23-oct) but in the cover's colour, with a white dot where the song is; play is on
 *    white only when paused.
 *  - The cover alone: the time big, the title and the artist at the bottom with Kalena's logo.
 *    Paused, or for a moment after a touch, play / pause big with «Toca dos veces para saltar de
 *    canción»; a double touch on the right goes to the next song, on the left to the previous one.
 * The time is always white and every text in ZunekiKalena (Rubén, 21-oct).
 */
@Composable
fun PlayerControls(
    ui: WatchUi,
    state: WearState,
    resume: Boolean,
    modifier: Modifier,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    onSave: () -> Unit,
    onDragging: (Long?) -> Unit,
) {
    Box(modifier) {
        ControlsPage(ui, state, resume, onControl, onSeek, onOutput, onQueue, onSave, onDragging)
        PageDots(shown = 1, Modifier.align(Alignment.CenterEnd))
    }
}

/** The cover alone, above the controls (see [PlayerControls]). */
@Composable
fun PlayerCover(ui: WatchUi, state: WearState, resume: Boolean, screen: Dp, modifier: Modifier, onControl: (String) -> Unit) {
    Box(modifier) {
        CoverPage(ui, state, resume, screen, onControl)
        PageDots(shown = 0, Modifier.align(Alignment.CenterEnd))
    }
}

/** Which of the two shows (0: the cover, above; 1: the controls): two small dots, as the watch's own apps. */
@Composable
private fun PageDots(shown: Int, modifier: Modifier) {
    Column(modifier.padding(end = 5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(2) { i ->
            Box(
                Modifier.size(if (shown == i) 6.dp else 5.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = if (shown == i) 0.9f else 0.35f)),
            )
        }
    }
}

/** A light tone of the cover's colour, to read on the darkened cover (the artist, as Spotify's). */
@Composable
private fun artistTone(state: WearState): Color {
    val base = state.artColor?.let { Color(it) } ?: WatchColors.Accent
    val tone by animateColorAsState(lerp(base, Color.White, 0.45f), tween(450), label = "artistTone")
    return tone
}

/**
 * The ring's colour in Inmersivo (Rubén, 23-oct: Spotify's ring, but in the cover's colour): the
 * cover's colour made bright enough to see on the darkened cover; a grey cover gives a light grey.
 */
internal fun coverRing(argb: Int?): Color {
    val c = argb?.let { Color(it) } ?: return WatchColors.Accent
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    if (max < 0.02f || max - min < 0.08f) return Color(0xFFDDDDDD)
    val k = 0.95f / max
    val r = c.red * k
    val g = c.green * k
    val b = c.blue * k
    // A little more colour: away from the grey of the same brightness.
    val grey = (r + g + b) / 3f
    fun s(v: Float) = (grey + (v - grey) * 1.2f).coerceIn(0f, 1f)
    return Color(s(r), s(g), s(b))
}

@Composable
internal fun ringTone(state: WearState): Color {
    val tone by animateColorAsState(coverRing(state.artColor), tween(450), label = "ringTone")
    return tone
}

/** The cover filling the page, darkened by [dark] (more at the edges), or its colour while it comes. */
@Composable
private fun CoverBehind(ui: WatchUi, state: WearState, dark: Float) {
    val art = ui.shownArt
    if (art != null) {
        Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Box(Modifier.fillMaxSize().background(state.artColor?.let { Color(it) } ?: WatchColors.Surface))
    }
    Box(
        Modifier.fillMaxSize().background(
            Brush.radialGradient(0f to Color.Black.copy(alpha = dark * 0.85f), 1f to Color.Black.copy(alpha = (dark + 0.25f).coerceAtMost(1f))),
        ),
    )
}

@Composable
private fun ControlsPage(
    ui: WatchUi,
    state: WearState,
    resume: Boolean,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    onSave: () -> Unit,
    onDragging: (Long?) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        CoverBehind(ui, state, dark = 0.62f)
        Column(Modifier.fillMaxSize().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CoverClock(Modifier, size = 15.sp)
            MovingText(state.title.orEmpty(), kalenaStyle(19.sp), Color.White, Modifier.padding(horizontal = 26.dp))
            MovingText(state.artist.orEmpty(), kalenaStyle(13.sp), artistTone(state), Modifier.padding(horizontal = 34.dp))
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BareButton(Icons.Rounded.SkipPrevious, "Anterior", enabled = !resume) { onControl(WearAction.PREVIOUS) }
                SeekRing(
                    state = state,
                    stateAt = ui.stateAt,
                    canSeek = !resume,
                    onSeek = onSeek,
                    modifier = Modifier.size(RING_TOUCH),
                    onDragging = onDragging,
                    accent = ringTone(state),
                    headDot = true,
                    trackAlpha = 0.3f,
                ) {
                    // As Spotify's: playing, pause on a see-through circle inside the ring; paused, play on white.
                    RoundButton(
                        if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (state.isPlaying) "Pausar" else if (resume) "Seguir con la última canción" else "Reproducir",
                        60.dp,
                        if (state.isPlaying) Color.White.copy(alpha = 0.14f) else Color.White,
                        if (state.isPlaying) Color.White else Color.Black,
                    ) { onControl(if (resume) WearAction.RESUME else WearAction.TOGGLE) }
                }
                BareButton(Icons.Rounded.SkipNext, "Siguiente", enabled = !resume) { onControl(WearAction.NEXT) }
            }
            // As Spotify's: the three in a gentle arc, the middle one a little lower.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                OutputButton(ui.state, 44.dp, background = Color.Transparent, tint = Color.White, onClick = onOutput)
                Box(
                    Modifier.offset(y = 10.dp).size(44.dp).clip(CircleShape).alpha(if (resume) DIMMED else 1f)
                        .clickable(enabled = !resume, role = Role.Button, onClickLabel = "Cola y opciones", onClick = onQueue),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Menu, contentDescription = "Cola y opciones", tint = Color.White, modifier = Modifier.size(26.dp)) }
                SavedMark(state, enabled = !resume, tone = ringTone(state), onClick = onSave)
            }
        }
    }
}

/**
 * «Añadir a lista» as Spotify's: «⊕» when the song is in no list, a filled circle with a tick
 * when it is saved (in the cover's colour, as the ring, not Spotify's green).
 */
@Composable
private fun SavedMark(state: WearState, enabled: Boolean, tone: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).alpha(if (enabled) 1f else DIMMED)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Añadir a lista", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (state.favorite) {
            Box(Modifier.size(25.dp).clip(CircleShape).background(tone), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = "Guardada. Añadir a lista", tint = Color.Black, modifier = Modifier.size(17.dp))
            }
        } else {
            Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Añadir a lista", tint = Color.White, modifier = Modifier.size(28.dp))
        }
    }
}

/** Previous or next with no circle: only the symbol, over the cover. */
@Composable
private fun BareButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(CircleShape).alpha(if (enabled) 1f else DIMMED)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(34.dp)) }
}

@Composable
private fun CoverPage(ui: WatchUi, state: WearState, resume: Boolean, screen: Dp, onControl: (String) -> Unit) {
    val context = LocalContext.current
    val still = remember { reduceMotion(context) }
    // A touch shows play / pause for a moment; each touch starts the moment again.
    var shownAt by remember { mutableIntStateOf(0) }
    var showPlay by remember { mutableStateOf(false) }
    LaunchedEffect(shownAt) {
        if (shownAt == 0) return@LaunchedEffect
        showPlay = true
        delay(COVER_PLAY_MS)
        showPlay = false
    }
    Box(
        Modifier.fillMaxSize().pointerInput(resume) {
            detectTapGestures(
                onTap = { shownAt++ },
                onDoubleTap = { at ->
                    if (resume) return@detectTapGestures
                    onControl(if (at.x > size.width / 2f) WearAction.NEXT else WearAction.PREVIOUS)
                },
            )
        }.semantics { contentDescription = "Carátula. Toca dos veces para saltar de canción" },
    ) {
        CoverBehind(ui, state, dark = 0f)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
        CoverClock(Modifier.align(Alignment.TopCenter).padding(top = 10.dp), size = 26.sp)
        AnimatedVisibility(
            // Paused: always, as in Rubén's video; playing: for a moment after a touch.
            visible = showPlay || !state.isPlaying,
            enter = fadeIn(tween(if (still) 0 else 180)),
            exit = fadeOut(tween(if (still) 0 else 260)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // On one line, as Spotify's, with a soft shadow to read on any cover.
                FitText(
                    "Toca dos veces para saltar de canción",
                    style = kalenaStyle(11.sp).copy(shadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset.Zero, 6f)),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp),
                    minSize = 9.sp,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                RoundButton(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (state.isPlaying) "Pausar" else "Reproducir",
                    64.dp, Color.White, Color.Black,
                ) {
                    shownAt++
                    onControl(if (resume) WearAction.RESUME else WearAction.TOGGLE)
                }
            }
        }
        val bottom = screen * 0.12f
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom, start = sideInset(screen, bottom), end = sideInset(screen, bottom)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            FitText(state.title.orEmpty(), style = kalenaStyle(19.sp), color = Color.White, maxLines = 1, minSize = 14.sp, textAlign = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically) {
                KalenaLogo(height = 14.dp, tint = artistTone(state))
                Spacer(Modifier.width(5.dp))
                MovingText(state.artist.orEmpty(), kalenaStyle(13.sp), artistTone(state))
            }
        }
    }
}

/** How long play / pause shows on the cover after a touch. */
private const val COVER_PLAY_MS = 2_500L
