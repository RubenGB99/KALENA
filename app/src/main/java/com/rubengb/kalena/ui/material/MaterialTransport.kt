package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.components.holdToScrub
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.rubengb.kalena.player.PlayerUiState

/**
 * Style Material's playback controls, exactly the prototype's `.group`: previous and next 76 wide
 * in secondary-container, play / pause 132 wide in primary, all 96 high and 8 apart, round (48).
 * Pressing one, it widens 16 and its neighbours give way 8 (each width on the spatial-fast spring),
 * and its corners go to 20 (200 ms, standard curve). The icons are Material Symbols, filled
 * (32; play / pause 40), swapped at once as the prototype does.
 */
/**
 * How big previous, play / pause and next are (Jorge, 17-nov: «ocupan demasiado», on the phone's
 * player, the tablet's panel and its whole screen). They were the prototype's 96 high, 76 / 132 / 76
 * wide; Galaxy's are 56 / 60 / 56 circles. The tests draw the other proposal by changing these.
 */
internal object MaterialTransportSize {
    // Jorge chose B (17-nov): in between, 76 high, 68 / 112 / 68.
    var height = 76f
    var side = 68f
    var play = 112f
    var sideIcon = 30f
    var playIcon = 36f
}

@Composable
fun MaterialTransport(
    state: PlayerUiState,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    /** Smaller screens (and the tablet's panel) scale the group down; 1 = the prototype's sizes. */
    scale: Float = 1f,
    previousLabel: String = "Anterior",
    nextLabel: String = "Siguiente",
    /** Held, ⏮ / ⏭ go back / forward through the song (3.8.10); not for a radio station. */
    scrub: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val playing = state.isPlaying || (state.playWhenReady && state.isBuffering)
    var pressed by remember { mutableIntStateOf(-1) }
    Row(
        modifier.fillMaxWidth().height(MaterialTransportSize.height.dp * scale),
        horizontalArrangement = Arrangement.spacedBy(8.dp * scale, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupButton(0, pressed, { pressed = it }, "skip_previous", previousLabel, MaterialTransportSize.side, MaterialTransportSize.sideIcon.dp, scale, scheme.secondaryContainer, scheme.onSecondaryContainer, enabled = true, onClick = onPrevious, hold = Modifier.holdToScrub(forward = false, enabled = scrub && state.hasMedia))
        GroupButton(1, pressed, { pressed = it }, if (playing) "pause" else "play_arrow", if (playing) "Pausar" else "Reproducir", MaterialTransportSize.play, MaterialTransportSize.playIcon.dp, scale, scheme.primary, scheme.onPrimary, enabled = state.hasMedia, onClick = onPlayPause)
        GroupButton(2, pressed, { pressed = it }, "skip_next", nextLabel, MaterialTransportSize.side, MaterialTransportSize.sideIcon.dp, scale, scheme.secondaryContainer, scheme.onSecondaryContainer, enabled = state.hasNext, onClick = onNext, hold = Modifier.holdToScrub(forward = true, enabled = scrub && state.hasMedia))
    }
}

@Composable
private fun GroupButton(
    index: Int,
    pressed: Int,
    setPressed: (Int) -> Unit,
    icon: String,
    label: String,
    baseWidth: Float,
    iconSize: Dp,
    scale: Float,
    container: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    hold: Modifier = Modifier,
) {
    val source = remember { MutableInteractionSource() }
    val me by source.collectIsPressedAsState()
    LaunchedEffect(me) { if (me) setPressed(index) else if (pressed == index) setPressed(-1) }
    val target = when {
        pressed < 0 -> baseWidth
        pressed == index -> baseWidth + 16f
        else -> baseWidth - 8f
    }
    val width by animateFloatAsState(target, spring(dampingRatio = 0.6f, stiffness = 800f), label = "groupWidth")
    val corner by animateDpAsState(if (pressed == index) 20.dp else 48.dp, com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "groupCorner")
    val tint = if (enabled) content else content.copy(alpha = 0.38f)
    Box(
        Modifier
            .width(width.dp * scale)
            .height(MaterialTransportSize.height.dp * scale)
            .clip(RoundedCornerShape(corner * scale))
            .background(if (enabled) container else container.copy(alpha = 0.38f))
            .then(hold)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        MSym(icon, size = iconSize * scale, fill = true, tint = tint)
    }
}

/** The row under the group (`.extras`): plain icons spread out, an «on» one in a primary-container circle. */
@Composable
fun MaterialExtras(
    state: PlayerUiState,
    onShuffle: () -> Unit,
    onOutput: () -> Unit,
    onOutputPlaced: (androidx.compose.ui.layout.LayoutCoordinates) -> Unit = {},
    onQueue: (() -> Unit)?,
    queueOpen: Boolean = false,
    onRepeat: () -> Unit,
    showShuffleRepeat: Boolean,
    modifier: Modifier = Modifier,
) {
    // «Salida de audio» (Ajustes → Reproductor), as Galaxy's chip (3.3.0): where it sounds under
    // the buttons — «Este dispositivo», the headphones' name… — and, while it plays on another
    // device (Kalena Connect), «Sonando en …» in the accent, always, and its button lit.
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val controlling by container.connect.controlling.collectAsStateWithLifecycle()
    val outLabel = controlling?.name ?: com.rubengb.kalena.ui.player.outputLabel(diagnostics.device?.kind, diagnostics.device?.name)
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    // Material 3 Expressive's connected buttons (Rubén, 16-dic: «que no quede nada sin cambiar al
    // nuevo Material»; he chose A, «unidos», on 16-dic): the row's buttons joined, 2 apart, the ends of the row round.
    val extras = buildList<@Composable (Segment?, Modifier) -> Unit> {
        if (showShuffleRepeat) add { seg, m -> ExtraButton("shuffle", if (state.shuffle) "Desactivar aleatorio" else "Aleatorio", state.shuffle, ExtraMotion.SHUFFLE, m, seg, onShuffle) }
        add { seg, m -> ExtraButton("speaker_group", "Kalena Connect", controlling != null, onClick = onOutput, modifier = m.onGloballyPositioned { onOutputPlaced(it) }, segment = seg) }
        if (onQueue != null) add { seg, m -> ExtraButton("queue_music", if (queueOpen) "Cerrar la cola" else "Cola", queueOpen, onClick = onQueue, modifier = m, segment = seg) }
        if (showShuffleRepeat) add { seg, m ->
            ExtraButton(
                if (state.repeatMode == Player.REPEAT_MODE_ONE) "repeat_one" else "repeat",
                when (state.repeatMode) { Player.REPEAT_MODE_OFF -> "Repetir"; Player.REPEAT_MODE_ALL -> "Repetir una"; else -> "No repetir" },
                state.repeatMode != Player.REPEAT_MODE_OFF,
                ExtraMotion.REPEAT,
                m, seg, onRepeat,
            )
        }
    }
    ConnectedRow(extras)
    if (settings.showOutputChip || controlling != null) {
        val scheme = MaterialTheme.colorScheme
        val text = if (controlling != null) "Sonando en $outLabel" else outLabel
        androidx.compose.material3.Text(
            text, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            color = if (controlling != null) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Elegir dispositivo de salida", onClick = onOutput).padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
    }
}

/** How a button of the row moves when it is pressed (3.0.1, Rubén: «animaciones con sentido»). */
enum class ExtraMotion { NONE, SHUFFLE, REPEAT }

/**
 * A 48 round icon of the player (`.icon-btn`), on: on-primary-container on primary-container.
 *
 * Animations that say what the button does (Rubén, 3-nov):
 *  - its «on» circle grows from the middle on a springy curve (and shrinks away when off);
 *  - shuffle: turning it on, the icon's arrows cross — a quick side-to-side shake with a little
 *    tilt, as if mixing; off, it settles back;
 *  - repeat: each change turns the icon one full lap (the loop it stands for), and «repetir una»
 *    pops its «1» in;
 *  - every button gives a little under the finger (95 %).
 */
@Composable
fun ExtraButton(icon: String, label: String, on: Boolean, motion: ExtraMotion = ExtraMotion.NONE, modifier: Modifier = Modifier, segment: Segment? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val circle by animateFloatAsState(if (on) 1f else 0f, if (reduce) tween(120) else com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "extraCircle")
    val tint by animateColorAsState(if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant, label = "extraTint")
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.6f, stiffness = 800f), label = "extraPress")
    // Material 3 Expressive's toggle (Rubén, 16-dic: «quiero los elementos Material nuevos»): off
    // round, on a rounded square, and squarer still under the finger, as Android 16's buttons.
    val corner by animateFloatAsState(if (pressed) 10f else if (on) 14f else 24f, if (reduce) tween(120) else com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), label = "extraCorner")
    if (segment != null) {
        ConnectedExtra(icon, label, on, motion, onClick, modifier, segment, source, pressed)
        return
    }
    // Shuffle's shake and repeat's lap, started by a change (not on the first frame).
    val turn = remember { androidx.compose.animation.core.Animatable(0f) }
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(on, icon) {
        if (first) { first = false; return@LaunchedEffect }
        if (reduce) return@LaunchedEffect
        when (motion) {
            ExtraMotion.REPEAT -> { turn.snapTo(0f); turn.animateTo(1f, tween(520, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
            ExtraMotion.SHUFFLE -> if (on) {
                shake.snapTo(0f)
                shake.animateTo(1f, tween(460, easing = androidx.compose.animation.core.LinearEasing))
                shake.snapTo(0f)
            }
            ExtraMotion.NONE -> Unit
        }
    }
    Box(
        Modifier
            .size(48.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .clip(RoundedCornerShape(corner.dp))
            .drawBehind {
                if (circle > 0.001f) {
                    val side = size.minDimension * circle.coerceAtMost(1.08f)
                    drawRoundRect(
                        scheme.primaryContainer,
                        topLeft = androidx.compose.ui.geometry.Offset((size.width - side) / 2, (size.height - side) / 2),
                        size = androidx.compose.ui.geometry.Size(side, side),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(corner.dp.toPx() * side / size.minDimension),
                    )
                }
            }
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(bounded = true), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = icon,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), initialScale = 0.6f) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.fastEffects())) togetherWith
                    (androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects(), targetScale = 0.6f) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()))
            },
            label = "extraIcon",
        ) { name ->
            MSym(
                name, tint = tint,
                modifier = Modifier.graphicsLayer {
                    if (motion == ExtraMotion.REPEAT) rotationZ = 360f * turn.value
                    if (motion == ExtraMotion.SHUFFLE && shake.value > 0f) {
                        // Three swings that die out (≈ sin with a falling envelope).
                        val t = shake.value
                        val swing = kotlin.math.sin(t * 3f * 2f * Math.PI.toFloat()) * (1f - t)
                        translationX = swing * 4.dp.toPx()
                        rotationZ = swing * 10f
                    }
                },
            )
        }
    }
}


/** Where a button stands in a [ConnectedRow]: its outer corners are round, the inner ones small. */
enum class Segment { ONLY, LEADING, MIDDLE, TRAILING }

/**
 * Material 3 Expressive's connected button group: [buttons] joined, 2 apart, as wide as each other,
 * at most 360 wide and centred (the tablet's whole-screen player is wide).
 */
@Composable
fun ConnectedRow(buttons: List<@Composable (Segment?, Modifier) -> Unit>, modifier: Modifier = Modifier) {
    Row(
        // As wide as the row of previous, play and next above it (68 + 112 + 68 + 2 × 8), so the two
        // read as one block (Rubén, 16-dic: «más premium»).
        modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = ((MaterialTransportSize.side * 2 + MaterialTransportSize.play) + 16f).dp).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        buttons.forEachIndexed { i, b ->
            val seg = when {
                buttons.size == 1 -> Segment.ONLY
                i == 0 -> Segment.LEADING
                i == buttons.lastIndex -> Segment.TRAILING
                else -> Segment.MIDDLE
            }
            b(seg, Modifier.weight(1f))
        }
    }
}

/**
 * One button of a [ConnectedRow]: surface-container off, primary on (Google's toggle button); its outer corners
 * round (24), its inner ones 8, 4 under the finger and round all over when on — Google's connected
 * toggle buttons. The icon keeps its motions (shuffle's shake, repeat's lap).
 */
@Composable
private fun ConnectedExtra(
    icon: String, label: String, on: Boolean, motion: ExtraMotion, onClick: () -> Unit, modifier: Modifier,
    segment: Segment, source: MutableInteractionSource, pressed: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    val spec: androidx.compose.animation.core.AnimationSpec<Float> = if (reduce) tween(120) else MaterialTheme.motionScheme.fastSpatialSpec()
    val inner by animateFloatAsState(if (on) 20f else if (pressed) 4f else 8f, spec, label = "segInner")
    val leftOuter = segment == Segment.ONLY || segment == Segment.LEADING
    val rightOuter = segment == Segment.ONLY || segment == Segment.TRAILING
    val shape = RoundedCornerShape(
        topStart = (if (leftOuter) 20f else inner).dp, bottomStart = (if (leftOuter) 20f else inner).dp,
        topEnd = (if (rightOuter) 20f else inner).dp, bottomEnd = (if (rightOuter) 20f else inner).dp,
    )
    // Google's toggle button colours (Rubén, 16-dic: «sí», as Google): off surface-container with
    // on-surface-variant, on primary with on-primary.
    val bg by animateColorAsState(if (on) scheme.primary else scheme.surfaceContainer, label = "segBg")
    val fg by animateColorAsState(if (on) scheme.onPrimary else scheme.onSurfaceVariant, label = "segFg")
    // Shuffle's shake and repeat's lap, as [ExtraButton]'s.
    val lap = remember { androidx.compose.animation.core.Animatable(0f) }
    val shake = remember { androidx.compose.animation.core.Animatable(0f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(on, icon) {
        if (first) { first = false; return@LaunchedEffect }
        if (reduce) return@LaunchedEffect
        when (motion) {
            ExtraMotion.REPEAT -> { lap.snapTo(0f); lap.animateTo(1f, tween(520, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
            ExtraMotion.SHUFFLE -> if (on) { shake.snapTo(0f); shake.animateTo(1f, tween(460, easing = androidx.compose.animation.core.LinearEasing)); shake.snapTo(0f) }
            ExtraMotion.NONE -> Unit
        }
    }
    Box(
        modifier
            // 40 high (it was 48): lighter under the 76 of the row above.
            .height(40.dp)
            .clip(shape)
            .background(bg)
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label; if (motion != ExtraMotion.NONE || on) stateDescription = if (on) "Activado" else "Desactivado" },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = icon,
            transitionSpec = {
                (androidx.compose.animation.scaleIn(com.rubengb.kalena.ui.theme.Expressive.fastSpatial(), initialScale = 0.6f) + androidx.compose.animation.fadeIn(com.rubengb.kalena.ui.theme.Expressive.fastEffects())) togetherWith
                    (androidx.compose.animation.scaleOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects(), targetScale = 0.6f) + androidx.compose.animation.fadeOut(com.rubengb.kalena.ui.theme.Expressive.fastEffects()))
            },
            label = "segIcon",
        ) { name ->
            MSym(
                name, tint = fg, fill = on && motion == ExtraMotion.NONE,
                modifier = Modifier.graphicsLayer {
                    if (motion == ExtraMotion.REPEAT) rotationZ = 360f * lap.value
                    if (motion == ExtraMotion.SHUFFLE && shake.value > 0f) {
                        val t = shake.value
                        val swing = kotlin.math.sin(t * 3f * 2f * Math.PI.toFloat()) * (1f - t)
                        translationX = swing * 4.dp.toPx()
                        rotationZ = swing * 10f
                    }
                },
            )
        }
    }
}

