package com.rubengb.kalena.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.KalenaShapes
import kotlinx.coroutines.launch
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.mutableIntStateOf
import com.rubengb.kalena.ui.components.PlayPauseIcon
import com.rubengb.kalena.ui.components.SkipIcon
import com.rubengb.kalena.ui.components.pressScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.liquidGlass
import com.rubengb.kalena.ui.theme.rememberArtworkColors

/**
 * Persistent mini-player. Tap or swipe up → full player; swipe sideways → next/previous;
 * long-press → song actions (album, artist, song page…).
 */
@Composable
fun MiniPlayer(
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Copy drawn inside the opening/closing player panel: only the texts and controls (no
     * capsule, no cover, no touch), fading as the full player takes over.
     */
    ghost: Boolean = false,
    /**
     * 0–1 while the Móvil tab bar collapses and the mini-player slides between the Inicio and
     * Buscar buttons: the "next" button folds away so the title keeps its room.
     */
    compact: () -> Float = { 0f },
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val position by container.player.position.collectAsStateWithLifecycle()
    val song = state.current ?: return
    val colors = rememberArtworkColors(song.artwork)
    var showActions by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    if (showActions) SongActionsSheet(song, onDismiss = { showActions = false })

    val shape = KalenaShapes.pill
    val scope = rememberCoroutineScope()
    val morph = LocalPlayerMorph.current
    // Horizontal drag offset of the content (follows the finger, springs back).
    val slide = remember { Animatable(0f) }
    val interactive = if (ghost) {
        Modifier.clearAndSetSemantics {}
    } else Modifier.then(Modifier
        .liquidGlass(shape, elevation = 14.dp)
        .onGloballyPositioned { morph.miniBounds = it.rectInRoot() }
        .pointerInput(song.id) {
            var vertical = false
            detectDragGestures(
                onDragStart = { vertical = false },
                onDragEnd = {
                    when {
                        // Swipe up: the full player has been following the finger; finish or undo.
                        // In Tablet it opens the integrated view instead (never the full player).
                        vertical && !morph.swipeOpens -> onExpand()
                        vertical -> morph.settle(morph.progress.value > 0.15f, 0f)
                        drag.x < -90f -> container.player.next()
                        drag.x > 90f -> container.player.previous()
                    }
                    drag = Offset.Zero
                    scope.launch { slide.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
                },
                onDragCancel = {
                    if (vertical && morph.swipeOpens) morph.settle(false, 0f)
                    drag = Offset.Zero
                    scope.launch { slide.animateTo(0f, spring()) }
                },
                onDrag = { change, amount ->
                    change.consume()
                    drag += amount
                    if (!vertical && drag.y < -24f && kotlin.math.abs(drag.y) > kotlin.math.abs(drag.x)) vertical = true
                    if (vertical) {
                        if (morph.swipeOpens) morph.dragByNow(scope, amount.y)
                    } else if (kotlin.math.abs(drag.x) > kotlin.math.abs(drag.y)) {
                        scope.launch { slide.snapTo((drag.x * 0.45f).coerceIn(-120f, 120f)) }
                    }
                },
            )
        }
        .combinedClickable(
            onClickLabel = "Abrir reproductor",
            onClick = onExpand,
            onLongClickLabel = "Opciones de la canción",
            onLongClick = { showActions = true },
        )
        .semantics {
            customActions = listOfNotNull(
                song.albumId?.let { id -> CustomAccessibilityAction("Ir al álbum") { navigator.openAlbum(id); true } },
                song.primaryArtist?.id?.let { id -> CustomAccessibilityAction("Ir al artista") { navigator.openArtist(id); true } },
                CustomAccessibilityAction("Siguiente canción") { container.player.next(); true },
            )
        })
    Box(
        modifier
            .fillMaxWidth()
            .height(MINI_PLAYER_HEIGHT)
            .then(interactive),
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 8.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .graphicsLayer {
                        translationX = slide.value
                        alpha = 1f - kotlin.math.abs(slide.value) / 300f
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Round cover; it dissolves on song change.
                Box(
                    Modifier
                        .size(48.dp)
                        .then(if (ghost) Modifier else Modifier.onGloballyPositioned { morph.miniArt = it.rectInRoot() })
                        // While the player opens or closes, the travelling cover is drawn by the morph.
                        .graphicsLayer { alpha = if (ghost || morph.progress.value > 0f) 0f else 1f },
                ) {
                    Crossfade(targetState = song.artwork, animationSpec = KalenaMotion.change(), label = "miniCover") { ref ->
                        Artwork(ref, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.SMALL, shape = CircleShape)
                    }
                }
                Spacer(Modifier.width(12.dp))
                AnimatedContent(
                    targetState = song,
                    transitionSpec = {
                        (fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 40)) + slideInVertically(KalenaMotion.enter()) { it / 2 }) togetherWith
                            fadeOut(KalenaMotion.exit(120))
                    },
                    modifier = Modifier.weight(1f),
                    label = "miniSong",
                    contentKey = { it.id },
                ) { s ->
                    Column {
                        Text(s.title, style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            // Play / pause as a solid round control; "next" stays a plain icon.
            val playSource = remember { MutableInteractionSource() }
            val nextSource = remember { MutableInteractionSource() }
            var nextTaps by remember { mutableIntStateOf(0) }
            Box(
                Modifier
                    .size(42.dp)
                    .pressScale(playSource, pressedScale = 0.9f)
                    .clip(CircleShape)
                    .background(Sonora.colors.textPrimary)
                    .clickable(
                        interactionSource = playSource,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = if (state.isPlaying) "Pausar" else "Reproducir",
                        onClick = container.player::togglePlayPause,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                PlayPauseIcon(
                    isPlaying = state.isPlaying,
                    tint = Sonora.colors.background,
                    modifier = Modifier
                        .size(26.dp)
                        .semantics { contentDescription = if (state.isPlaying) "Pausar" else "Reproducir" },
                )
            }
            val nextFolded by remember(compact) { androidx.compose.runtime.derivedStateOf { compact() >= 1f } }
            if (!nextFolded) IconButton(
                onClick = { nextTaps++; container.player.next() },
                enabled = state.hasNext,
                interactionSource = nextSource,
                modifier = Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        val w = (p.width * (1f - compact().coerceIn(0f, 1f))).toInt()
                        layout(w, p.height) { p.place(0, 0) }
                    }
                    .graphicsLayer { alpha = (1f - compact() * 2f).coerceIn(0f, 1f) }
                    .pressScale(nextSource),
            ) {
                SkipIcon(
                    next = true,
                    trigger = nextTaps,
                    tint = Sonora.colors.textPrimary,
                    modifier = Modifier.size(28.dp).semantics { contentDescription = "Siguiente" },
                )
            }
        }
        // The progress runs along the capsule's own bottom edge, following its curve from the left
        // end to the right one (Rubén, 15-oct).
        val duration = state.durationMs.takeIf { it > 0 } ?: song.durationMs
        val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        EdgeProgress(
            fraction,
            played = colors.vibrant,
            track = Sonora.colors.textPrimary.copy(alpha = 0.12f),
            modifier = Modifier
                .matchParentSize()
                // Goes away as the mini-player narrows (Móvil's folded bar), like «next».
                .graphicsLayer { alpha = (1f - compact() * 2f).coerceIn(0f, 1f) },
        )
    }
}

/** The progress ([fraction]) along the bottom edge of a capsule as big as [modifier]. */
@Composable
internal fun EdgeProgress(fraction: Float, played: Color, track: Color, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val stroke = EDGE_PROGRESS_WIDTH.toPx()
        val edge = bottomEdge(size.width, size.height, stroke / 2f)
        val style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawPath(edge, track, style = style)
        if (fraction > 0f) {
            val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(edge, false) }
            val part = androidx.compose.ui.graphics.Path()
            measure.getSegment(0f, measure.length * fraction, part, true)
            drawPath(part, played, style = style)
        }
    }
}

/**
 * The bottom half of a capsule [w] × [h] (ends fully round), [inset] inside its edge: from the
 * middle of its left end, down and round, along the bottom, and up round to the middle of its
 * right end.
 */
private fun bottomEdge(w: Float, h: Float, inset: Float): androidx.compose.ui.graphics.Path {
    val r = minOf(h, w) / 2f
    return androidx.compose.ui.graphics.Path().apply {
        moveTo(inset, r)
        arcTo(androidx.compose.ui.geometry.Rect(inset, inset, 2 * r - inset, 2 * r - inset), 180f, -90f, false)
        lineTo(w - r, h - inset)
        arcTo(androidx.compose.ui.geometry.Rect(w - 2 * r + inset, inset, w - inset, 2 * r - inset), 90f, -90f, false)
    }
}

/** The progress along the mini-player's bottom edge: this thick. */
private val EDGE_PROGRESS_WIDTH = 2.5.dp

/** Height of the floating mini-player (the scaffold reserves this space). */
val MINI_PLAYER_HEIGHT = 64.dp
