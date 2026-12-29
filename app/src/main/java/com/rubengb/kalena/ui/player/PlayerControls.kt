package com.rubengb.kalena.ui.player

import com.rubengb.kalena.ui.components.holdToScrub
import com.rubengb.kalena.ui.theme.LocalPlayerHaze
import com.rubengb.kalena.ui.theme.liquidGlass
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.Role
import com.rubengb.kalena.ui.components.PlayPauseIcon
import com.rubengb.kalena.ui.components.ShuffleIcon
import com.rubengb.kalena.ui.components.SkipIcon
import com.rubengb.kalena.ui.components.popOnChange
import com.rubengb.kalena.ui.components.jelly
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.lerp
import com.rubengb.kalena.ui.components.pressScale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.player.PlayerUiState

/**
 * Seek bar with a thin track that grows while dragging. Supports tap-to-seek, drag and
 * TalkBack's "set progress" action.
 */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    /** Shown centred between the elapsed and remaining times (e.g. the quality badge). */
    center: (@Composable () -> Unit)? = null,
    /** Look of the track (Ajustes → Reproductor → Estilo de la barra de progreso). */
    style: com.rubengb.kalena.data.settings.ProgressStyle = com.rubengb.kalena.data.settings.ProgressStyle.CLASSIC,
    /** Whether the song is playing (the "Onda" style only undulates while it plays). */
    playing: Boolean = false,
    /** Galaxy: its bar with waves (G3 of 16-oct, G2 of 20-oct), in these colours of the cover. */
    galaxy: List<Color>? = null,
    /** Inmersivo (reform of 26-oct): its one bar, «punta difuminada», in this colour. */
    fadedTip: Color? = null,
    /** The row of times is at least this tall (Inmersivo: as the quality pills, so nothing moves when they come). */
    timesMinHeight: androidx.compose.ui.unit.Dp = 0.dp,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    // Position just asked for: shown until the player reports it, so the bar never jumps back
    // to the old position for a moment after releasing it.
    var pendingMs by remember { mutableStateOf<Long?>(null) }
    val pending = pendingMs
    val currentPosition by rememberUpdatedState(positionMs)
    LaunchedEffect(pending) {
        if (pending == null) return@LaunchedEffect
        kotlinx.coroutines.withTimeoutOrNull(2_000) {
            snapshotFlow { currentPosition }.first { kotlin.math.abs(it - pending) < 1_500 }
        }
        pendingMs = null
    }
    val latestOnSeek by rememberUpdatedState(onSeek)
    val seekNow: (Long) -> Unit = { ms ->
        pendingMs = ms
        latestOnSeek(ms)
    }
    val basePosition = pending ?: positionMs
    val fraction = if (durationMs <= 0) 0f else if (dragging) dragFraction else (basePosition.toFloat() / durationMs).coerceIn(0f, 1f)
    val shownPosition = if (dragging) (dragFraction * durationMs).toLong() else basePosition

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .semantics {
                    contentDescription = "Posición de reproducción"
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        seekNow((target.coerceIn(0f, 1f) * durationMs).toLong())
                        true
                    }
                }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0) seekNow(((offset.x / size.width).coerceIn(0f, 1f) * durationMs).toLong())
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            if (durationMs > 0) seekNow((dragFraction * durationMs).toLong())
                            dragging = false
                        },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            dragFraction = (dragFraction + dx / size.width).coerceIn(0f, 1f)
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            ProgressTrack(style, fraction, color, dragging, playing, Modifier.fillMaxWidth().height(20.dp), galaxy = galaxy, fadedTip = fadedTip)
        }
        // The badge stays in the middle of the bar, whatever the width of the times beside it
        // (centred between them, it moved a little every second); digits all of the same width.
        val timeStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
        // While dragging the times light up, as the bar does (Rubén's video of 15-oct).
        val timeColor by androidx.compose.animation.animateColorAsState(
            color.copy(alpha = if (dragging) 1f else 0.7f),
            com.rubengb.kalena.ui.theme.KalenaMotion.change(com.rubengb.kalena.ui.theme.KalenaMotion.SHORT),
            label = "timeColor",
        )
        Box(Modifier.fillMaxWidth().heightIn(min = timesMinHeight), contentAlignment = Alignment.Center) {
            Text(formatDuration(shownPosition), style = timeStyle, color = timeColor, modifier = Modifier.align(Alignment.CenterStart))
            Box(Modifier.padding(horizontal = 48.dp), contentAlignment = Alignment.Center) { center?.invoke() }
            Text(
                "-" + formatDuration((durationMs - shownPosition).coerceAtLeast(0)),
                style = timeStyle,
                color = timeColor,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/** The play/pause circle while it is pressed: white darkened about a quarter. */
private val PressedPlayColor = Color(0xFFBDBABC)

@Composable
fun TransportControls(
    state: PlayerUiState,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = true,
    /** Size setting of the player controls (1 = normal). */
    scale: Float = 1f,
    showShuffleRepeat: Boolean = true,
    /**
     * Inmersivo (Rubén's reform, 26-oct): the cover's most characteristic colour, for shuffle and
     * repeat when on (they wobble like jelly when switched on). Play/pause is a white pill (wide
     * while playing, almost square paused) and previous / next stay white (Rubén, 26-oct: always
     * white). Null: as before (white circle, white buttons).
     */
    accent: Color? = null,
    /** Held, ⏮ / ⏭ go back / forward through the song (3.8.10); not for a radio station nor in the car. */
    scrub: Boolean = true,
    /** Without shuffle and repeat, their places kept empty (the player's row); false: none (the Radio's, between its own buttons). */
    gaps: Boolean = true,
) {
    if (accent != null) {
        ColouredTransport(state, onShuffle, onPrevious, onPlayPause, onNext, onRepeat, modifier, large, scale, showShuffleRepeat, accent, scrub)
        return
    }
    val main = (if (large) 76.dp else 60.dp) * scale
    val skip = 56.dp * scale
    val skipIcon = 40.dp * scale
    var prevTaps by remember { mutableIntStateOf(0) }
    var nextTaps by remember { mutableIntStateOf(0) }
    val prevSource = remember { MutableInteractionSource() }
    val nextSource = remember { MutableInteractionSource() }
    val playSource = remember { MutableInteractionSource() }
    val shuffleSource = remember { MutableInteractionSource() }
    // Galaxy (Jorge's note of 16-oct, G7, as One UI's music widget): each button's see-through
    // circle lights up when pressed and goes back in about 200 ms; the bar swallows the arrows.
    val galaxy = LocalGalaxyPlayer.current
    val calm = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    // G6 of 24-oct is for Móvil only (Tablet and Coche keep their own rows).
    val look by com.rubengb.kalena.ui.navigation.LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    val phoneMode = look.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
        com.rubengb.kalena.data.settings.ScreenMode.MOBILE
    // Galaxy (20-oct, G1): the arrow starts moving as soon as it is touched, with the light.
    if (galaxy) {
        LaunchedEffect(prevSource) { prevSource.interactions.collect { if (it is androidx.compose.foundation.interaction.PressInteraction.Press) prevTaps++ } }
        LaunchedEffect(nextSource) { nextSource.interactions.collect { if (it is androidx.compose.foundation.interaction.PressInteraction.Press) nextTaps++ } }
    }
    val prevFlash = rememberPressFlash(prevSource)
    val nextFlash = rememberPressFlash(nextSource)
    val playFlash = rememberPressFlash(playSource)
    val shuffleFlash = rememberPressFlash(shuffleSource)
    val repeatSource = remember { MutableInteractionSource() }
    val repeatFlash = rememberPressFlash(repeatSource)
    val shuffleTint by animateColorAsState(if (state.shuffle) Color.White else Color.White.copy(alpha = 0.5f), label = "shuffleTint")
    val repeatTint by animateColorAsState(if (state.repeatMode != Player.REPEAT_MODE_OFF) Color.White else Color.White.copy(alpha = 0.5f), label = "repeatTint")
    Row(
        modifier.fillMaxWidth(),
        // Galaxy, Móvil (Jorge's list of 24-oct, G6): a clear gap between previous, play and next.
        horizontalArrangement = if (galaxy && phoneMode) GalaxyTransportArrangement else Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!showShuffleRepeat) { if (gaps) Spacer(Modifier.size(48.dp)) } else androidx.compose.material3.IconButton(
            onClick = onShuffle,
            // Galaxy: no circle, only while it is pressed.
            modifier = Modifier.pressScale(shuffleSource).then(if (galaxy) Modifier.flashCircle { 0.22f * shuffleFlash() } else Modifier),
            interactionSource = shuffleSource,
        ) {
            ShuffleIcon(
                enabled = state.shuffle,
                tint = shuffleTint,
                modifier = Modifier
                    .size(24.dp)
                    .popOnChange(state.shuffle)
                    .semantics { contentDescription = if (state.shuffle) "Desactivar aleatorio" else "Activar aleatorio" },
            )
        }
        androidx.compose.material3.IconButton(
            onClick = { if (!galaxy) prevTaps++; onPrevious() },
            modifier = Modifier.size(skip).pressScale(prevSource).then(if (galaxy) Modifier.galaxyGlass { prevFlash() } else Modifier).holdToScrub(forward = false, enabled = scrub && state.hasMedia),
            interactionSource = prevSource,
        ) {
            SkipIcon(
                next = false,
                trigger = prevTaps,
                tint = Color.White,
                modifier = Modifier.size(skipIcon).semantics { contentDescription = "Anterior" },
                swallow = galaxy,
                durationMs = if (galaxy) 300 else 340,
            )
        }
        // While it is held, the whole circle turns grey (as in Spotify) instead of showing a ripple.
        val playPressed by playSource.collectIsPressedAsState()
        val playColor by animateColorAsState(if (playPressed && !galaxy) PressedPlayColor else Color.White, tween(90), label = "playPressed")
        Box(
            Modifier
                .size(main)
                .pressScale(playSource, pressedScale = 0.92f)
                // Galaxy (22-oct, G8): no white circle; a see-through one as the arrows', lit when pressed.
                .then(if (galaxy) Modifier.galaxyGlass { playFlash() } else Modifier)
                .clip(CircleShape)
                .then(if (galaxy) Modifier else Modifier.background(playColor))
                .clickable(interactionSource = playSource, indication = null, role = Role.Button, onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            PlayPauseIcon(
                isPlaying = state.isPlaying,
                tint = if (galaxy) Color.White else Color.Black,
                modifier = Modifier
                    .size((if (large) 42.dp else 34.dp) * scale)
                    .semantics { contentDescription = if (state.isPlaying) "Pausar" else "Reproducir" },
                durationMs = if (galaxy) 250 else 360,
            )
            if (state.isBuffering && state.playWhenReady) {
                CircularProgressIndicator(color = (if (galaxy) Color.White else Color.Black).copy(alpha = 0.35f), strokeWidth = 2.dp, modifier = Modifier.size(main - 8.dp))
            }
        }
        androidx.compose.material3.IconButton(
            onClick = { if (!galaxy) nextTaps++; onNext() },
            modifier = Modifier.size(skip).pressScale(nextSource).then(if (galaxy) Modifier.galaxyGlass { nextFlash() } else Modifier).holdToScrub(forward = true, enabled = scrub && state.hasMedia),
            enabled = state.hasNext,
            interactionSource = nextSource,
        ) {
            SkipIcon(
                next = true,
                trigger = nextTaps,
                tint = if (state.hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                modifier = Modifier.size(skipIcon).semantics { contentDescription = "Siguiente" },
                swallow = galaxy,
                durationMs = if (galaxy) 300 else 340,
            )
        }
        if (!showShuffleRepeat) { if (gaps) Spacer(Modifier.size(48.dp)) } else androidx.compose.material3.IconButton(
            onClick = onRepeat,
            modifier = if (galaxy) Modifier.flashCircle { 0.22f * repeatFlash() } else Modifier,
            interactionSource = repeatSource,
        ) {
            val (icon, label) = when (state.repeatMode) {
                Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne to "Repetir una (pulsa para desactivar)"
                Player.REPEAT_MODE_ALL -> Icons.Rounded.Repeat to "Repetir todo (pulsa para repetir una)"
                else -> Icons.Rounded.Repeat to "Repetir desactivado (pulsa para repetir todo)"
            }
            if (galaxy && !calm) {
                // Galaxy: each mode fades into the next, no jump.
                androidx.compose.animation.Crossfade(state.repeatMode, animationSpec = tween(220), label = "repeatMode") { mode ->
                    val i = if (mode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat
                    Icon(i, contentDescription = label, tint = repeatTint)
                }
            } else {
                Icon(icon, contentDescription = label, tint = repeatTint, modifier = if (galaxy) Modifier else Modifier.popOnChange(state.repeatMode, turn = true))
            }
        }
    }
}

@Composable
private fun ColouredTransport(
    state: PlayerUiState,
    onShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    modifier: Modifier,
    large: Boolean,
    scale: Float,
    showShuffleRepeat: Boolean,
    accent: Color,
    scrub: Boolean = true,
) {
    val main = (if (large) 76.dp else 60.dp) * scale
    val skip = 56.dp * scale
    val skipIcon = 40.dp * scale
    var prevTaps by remember { mutableIntStateOf(0) }
    var nextTaps by remember { mutableIntStateOf(0) }
    val prevSource = remember { MutableInteractionSource() }
    val nextSource = remember { MutableInteractionSource() }
    val playSource = remember { MutableInteractionSource() }
    val shuffleSource = remember { MutableInteractionSource() }
    val calm = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val light = com.rubengb.kalena.ui.theme.lighterTone(accent)
    // Only switching on wobbles; switched off, only their colour goes back to white (always animated).
    val shuffleTint by androidx.compose.animation.animateColorAsState(
        if (state.shuffle) light else Color.White.copy(alpha = 0.5f),
        com.rubengb.kalena.ui.theme.KalenaMotion.change(),
        label = "shuffleTint",
    )
    val repeatOn = state.repeatMode != Player.REPEAT_MODE_OFF
    val repeatTint by androidx.compose.animation.animateColorAsState(
        if (repeatOn) light else Color.White.copy(alpha = 0.5f),
        com.rubengb.kalena.ui.theme.KalenaMotion.change(),
        label = "repeatTint",
    )
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // The pill: wide while it plays, almost square (rounded corners) in pause; width and corners
    // from one value, so they change together, with no exaggerated bounce.
    val wide by animateFloatAsState(
        if (state.isPlaying) 1f else 0f,
        if (calm) tween(120) else androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "playPill",
    )
    // A tap beats once: 1 → 0.92 → 1.
    val beat = remember { androidx.compose.animation.core.Animatable(1f) }
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!showShuffleRepeat) Spacer(Modifier.size(48.dp)) else androidx.compose.material3.IconButton(
            onClick = onShuffle,
            modifier = Modifier.pressScale(shuffleSource),
            interactionSource = shuffleSource,
        ) {
            ShuffleIcon(
                enabled = state.shuffle,
                tint = shuffleTint,
                modifier = Modifier
                    .size(24.dp)
                    .jelly(state.shuffle, run = state.shuffle)
                    .semantics { contentDescription = if (state.shuffle) "Desactivar aleatorio" else "Activar aleatorio" },
            )
        }
        androidx.compose.material3.IconButton(
            onClick = { prevTaps++; onPrevious() },
            modifier = Modifier.size(skip).pressScale(prevSource).holdToScrub(forward = false, enabled = scrub && state.hasMedia),
            interactionSource = prevSource,
        ) {
            SkipIcon(next = false, trigger = prevTaps, tint = Color.White, modifier = Modifier.size(skipIcon).semantics { contentDescription = "Anterior" })
        }
        Box(
            Modifier
                .height(main)
                .width(main + main * 0.5f * wide)
                .graphicsLayer { scaleX = beat.value; scaleY = beat.value }
                .clip(RoundedCornerShape(lerp(main * 0.3f, main / 2, wide)))
                // Always white (Rubén, 26-oct): only shuffle, repeat and the bar take the colour.
                .background(Color.White)
                .clickable(interactionSource = playSource, indication = null, role = Role.Button) {
                    if (!calm) scope.launch {
                        beat.animateTo(0.92f, tween(90))
                        beat.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.5f, stiffness = 600f))
                    }
                    onPlayPause()
                },
            contentAlignment = Alignment.Center,
        ) {
            val ink = Color.Black
            PlayPauseIcon(
                isPlaying = state.isPlaying,
                tint = ink,
                modifier = Modifier
                    .size((if (large) 42.dp else 34.dp) * scale)
                    .semantics { contentDescription = if (state.isPlaying) "Pausar" else "Reproducir" },
                spin = true,
            )
            if (state.isBuffering && state.playWhenReady) {
                CircularProgressIndicator(color = ink.copy(alpha = 0.35f), strokeWidth = 2.dp, modifier = Modifier.size(main - 8.dp))
            }
        }
        androidx.compose.material3.IconButton(
            onClick = { nextTaps++; onNext() },
            modifier = Modifier.size(skip).pressScale(nextSource).holdToScrub(forward = true, enabled = scrub && state.hasMedia),
            enabled = state.hasNext,
            interactionSource = nextSource,
        ) {
            SkipIcon(
                next = true,
                trigger = nextTaps,
                tint = if (state.hasNext) Color.White else Color.White.copy(alpha = 0.3f),
                modifier = Modifier.size(skipIcon).semantics { contentDescription = "Siguiente" },
            )
        }
        if (!showShuffleRepeat) Spacer(Modifier.size(48.dp)) else androidx.compose.material3.IconButton(onClick = onRepeat) {
            val label = when (state.repeatMode) {
                Player.REPEAT_MODE_ONE -> "Repetir una (pulsa para desactivar)"
                Player.REPEAT_MODE_ALL -> "Repetir todo (pulsa para repetir una)"
                else -> "Repetir desactivado (pulsa para repetir todo)"
            }
            // «Repetir todo» wobbles; «repetir una» drops its «1» in (RepeatModeIcon).
            com.rubengb.kalena.ui.components.RepeatModeIcon(
                one = state.repeatMode == Player.REPEAT_MODE_ONE,
                tint = repeatTint,
                contentDescription = label,
                modifier = Modifier.jelly(state.repeatMode, run = state.repeatMode == Player.REPEAT_MODE_ALL),
            )
        }
    }
}

/**
 * 0..1: how lit a button is (Galaxy, G7): 1 while it is held, then back to 0 in about 200 ms (a
 * quick tap shows a whole flash; every tap starts it again, never stacking up).
 */
@Composable
private fun rememberPressFlash(source: MutableInteractionSource): () -> Float {
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.collect { i ->
            when (i) {
                is androidx.compose.foundation.interaction.PressInteraction.Press -> flash.snapTo(1f)
                is androidx.compose.foundation.interaction.PressInteraction.Release,
                is androidx.compose.foundation.interaction.PressInteraction.Cancel -> launch { flash.animateTo(0f, tween(200)) }
            }
        }
    }
    return { flash.value }
}

/** A see-through white circle behind a button, as lit as [alpha] says (read when drawing). */
/**
 * Galaxy's round buttons (Jorge, 10-nov): frosted glass as the tab bar and the mini-player, over
 * the player's own background, lit a little when pressed.
 */
@Composable
private fun Modifier.galaxyGlass(flash: () -> Float): Modifier =
    this.then(Modifier.liquidGlassCircle()).flashCircle { 0.16f * flash() }

@Composable
private fun Modifier.liquidGlassCircle(): Modifier =
    liquidGlass(CircleShape, state = LocalPlayerHaze.current)

private fun Modifier.flashCircle(alpha: () -> Float): Modifier = drawBehind {
    val a = alpha()
    if (a > 0f) drawCircle(Color.White.copy(alpha = a), radius = size.minDimension / 2f)
}

/**
 * Galaxy (Jorge's list of 24-oct, G6): shuffle and repeat go to the ends of the row (lined up with
 * the progress bar's ends) and previous, play and next stay together in the middle with a clear
 * gap between their circles (about 22 dp), instead of almost touching. When the row is too narrow
 * for that, it falls back to the even spacing used before.
 */
private object GalaxyTransportArrangement : Arrangement.Horizontal {
    private val gap = 22.dp
    private val minGap = 12.dp

    override fun androidx.compose.ui.unit.Density.arrange(
        totalSize: Int,
        sizes: IntArray,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        outPositions: IntArray,
    ) {
        if (sizes.size != 5) {
            with(Arrangement.SpaceEvenly) { arrange(totalSize, sizes, layoutDirection, outPositions) }
            return
        }
        // Jorge, 4-nov («separar un poco anterior y siguiente de Play/Pausa»): on a phone the row
        // was a little short for 22 dp plus a gap at each end too, so it fell back to even spacing
        // (about 9 dp between the circles). Shuffle and repeat sit at the ends anyway, so all the
        // room left goes mostly between previous, play and next (70 %, up to [gap]; the rest keeps
        // shuffle and repeat a little away from them), never under [minGap].
        val free = totalSize - sizes.sum()
        val g = minOf(gap.roundToPx(), (free * 0.35f).toInt())
        if (g < minGap.roundToPx()) {
            with(Arrangement.SpaceEvenly) { arrange(totalSize, sizes, layoutDirection, outPositions) }
            return
        }
        val middle = sizes[1] + sizes[2] + sizes[3] + 2 * g
        val start = (totalSize - middle) / 2
        val ltr = intArrayOf(
            0,
            start,
            start + sizes[1] + g,
            start + sizes[1] + g + sizes[2] + g,
            totalSize - sizes[4],
        )
        for (i in 0 until 5) {
            outPositions[i] = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) ltr[i]
            else totalSize - ltr[i] - sizes[i]
        }
    }
}
