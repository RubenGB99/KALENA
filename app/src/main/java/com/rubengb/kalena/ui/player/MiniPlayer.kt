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
import com.rubengb.kalena.ui.material.materialGlass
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
    // Style Material: the prototype's own mini-player (nothing of this one).
    if (Sonora.visual.material) {
        com.rubengb.kalena.ui.material.MaterialMiniPlayer(onExpand, modifier.height(MINI_PLAYER_HEIGHT), ghost = ghost)
        return
    }
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    // Held while the opening animation moves (see heldDuringIntro).
    val state = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val position by container.player.position.collectAsStateWithLifecycle()
    val song = state.current?.let { com.rubengb.kalena.data.radio.Radio.shown(it, state.liveTitle) } ?: return
    val radio = com.rubengb.kalena.data.radio.Radio.isRadio(song.id)
    // Galaxy (Jorge's note of 22-oct, G8): see-through play, «previous» too, and texts that move.
    val galaxy = Sonora.visual.galaxy
    // Style Material (prototype): flat blurred container, plain play and next, the line in primary.
    val material = Sonora.visual.material
    val scheme = MaterialTheme.colorScheme
    val colors = rememberArtworkColors(song.artwork)
    var showActions by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    if (showActions && !radio) SongActionsSheet(song, onDismiss = { showActions = false })

    val shape = KalenaShapes.pill
    val scope = rememberCoroutineScope()
    val morph = LocalPlayerMorph.current
    // Horizontal drag offset of the content (follows the finger, springs back).
    val slide = remember { Animatable(0f) }
    val interactive = if (ghost) {
        Modifier.clearAndSetSemantics {}
    } else Modifier.then(Modifier
        .then(if (material) Modifier.materialGlass(shape) else Modifier.liquidGlass(shape, elevation = 14.dp))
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
                        drag.x > 90f -> (if (radio) container.player.previousSong() else container.player.previous())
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
                        // Hidden only once the travelling cover can be drawn (it needs the
                        // big cover's place, known a frame after the player is put in): before, the
                        // first frame of opening had no cover at all (OpenShots, 3-nov; every style, Rubén's OK).
                        .graphicsLayer { alpha = if (ghost || (morph.progress.value > 0f && morph.travellerShown)) 0f else 1f },
                ) {
                    // A station: the cover of what is on when it is known (Jorge's list of 8-nov: Material
                    // showed it, Galaxy only the logo), else its logo.
                    val radioCover = if (radio) com.rubengb.kalena.ui.material.rememberRadioCover(state.liveTitle) else null
                    Crossfade(targetState = radioCover ?: song.artwork, animationSpec = KalenaMotion.change(), label = "miniCover") { ref ->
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
                        if (galaxy && !ghost) {
                            com.rubengb.kalena.ui.components.MarqueeText(s.title, MaterialTheme.typography.titleSmall, Sonora.colors.textPrimary)
                            com.rubengb.kalena.ui.components.MarqueeText(s.artistLine, MaterialTheme.typography.bodySmall, Sonora.colors.textSecondary)
                        } else {
                            Text(s.title, style = MaterialTheme.typography.titleSmall, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artistLine, style = MaterialTheme.typography.bodySmall, color = Sonora.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            // Play / pause as a solid round control; "next" stays a plain icon. In Móvil's folded bar
            // both go: play has its own round button there (Jorge's note of 20-oct, point 5).
            val playSource = remember { MutableInteractionSource() }
            val nextSource = remember { MutableInteractionSource() }
            var nextTaps by remember { mutableIntStateOf(0) }
            // Material keeps play / pause in the folded row (the prototype's «pause a little to the right»).
            val playFolded by remember(compact, material) { androidx.compose.runtime.derivedStateOf { !material && compact() >= 1f } }
            val playShrink: () -> Float = if (material) ({ 0f }) else compact
            val prevSource = remember { MutableInteractionSource() }
            var prevTaps by remember { mutableIntStateOf(0) }
            if (galaxy && !playFolded) IconButton(
                onClick = { prevTaps++; (if (radio) container.player.previousSong() else container.player.previous()) },
                interactionSource = prevSource,
                modifier = Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        val w = (p.width * (1f - compact().coerceIn(0f, 1f))).toInt()
                        layout(w, p.height) { p.place(0, 0) }
                    }
                    .graphicsLayer { alpha = (1f - compact() * 2f).coerceIn(0f, 1f) }
                    .pressScale(prevSource),
            ) {
                SkipIcon(
                    next = false,
                    trigger = prevTaps,
                    tint = Sonora.colors.textPrimary,
                    modifier = Modifier.size(28.dp).semantics { contentDescription = "Anterior" },
                )
            }
            if (!playFolded) Spacer(Modifier.width(4.dp))
            if (!playFolded) Box(
                Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        val w = (p.width * (1f - playShrink().coerceIn(0f, 1f))).toInt()
                        layout(w, p.height) { p.place(0, 0) }
                    }
                    .graphicsLayer { alpha = (1f - playShrink() * 2f).coerceIn(0f, 1f) }
                    .size(if (material) 48.dp else 42.dp)
                    .pressScale(playSource, pressedScale = 0.9f)
                    .clip(CircleShape)
                    .background(
                        when {
                            material -> androidx.compose.ui.graphics.Color.Transparent
                            galaxy -> Sonora.colors.textPrimary.copy(alpha = GALAXY_PLAY_CIRCLE)
                            else -> Sonora.colors.textPrimary
                        },
                    )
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
                    // Playing while the next song loads too (3.6.10, Jorge, 30-nov: it blinked ▶).
                    isPlaying = state.isPlaying || (state.playWhenReady && state.isBuffering),
                    tint = if (galaxy || material) Sonora.colors.textPrimary else Sonora.colors.background,
                    modifier = Modifier
                        .size(if (material) 28.dp else 26.dp)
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
        // Thin straight progress line right on the capsule's bottom edge (Rubén, 15-oct: lower).
        val duration = state.durationMs.takeIf { it > 0 } ?: song.durationMs
        val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        // A radio station has no length: no line.
        if (!radio) Box(
            Modifier
                .align(Alignment.BottomCenter)
                // Goes away as the mini-player narrows (Móvil's folded bar), like «next».
                .graphicsLayer { alpha = (1f - compact() * 2f).coerceIn(0f, 1f) }
                .padding(horizontal = if (material) 20.dp else 32.dp)
                .fillMaxWidth()
                .height(if (material) 3.dp else 2.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (material) scheme.surfaceVariant.copy(alpha = 0.6f) else Sonora.colors.textPrimary.copy(alpha = 0.12f))
        ) {
            Box(Modifier.fillMaxWidth(fraction).height(if (material) 3.dp else 2.dp).background(if (material) scheme.primary else colors.vibrant))
        }
    }
}

/** Galaxy: the see-through circle of the play buttons (as the player's arrows; 22-oct, G8). */
internal const val GALAXY_PLAY_CIRCLE = 0.14f

/** Height of the floating mini-player (the scaffold reserves this space). */
val MINI_PLAYER_HEIGHT = 64.dp
