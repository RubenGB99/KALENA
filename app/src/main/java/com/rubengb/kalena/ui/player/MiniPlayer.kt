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
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import com.rubengb.kalena.ui.theme.ImmersiveShapes
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.KalenaShapes
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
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
import androidx.compose.foundation.layout.offset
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
    // Held while the opening animation moves (see heldDuringIntro).
    val state = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val position by container.player.position.collectAsStateWithLifecycle()
    val song = state.current?.let { com.rubengb.kalena.data.radio.Radio.shown(it, state.liveTitle) } ?: return
    val radio = com.rubengb.kalena.data.radio.Radio.isRadio(song.id)
    // Galaxy (Jorge's note of 22-oct, G8): see-through play, «previous» too, and texts that move.
    val galaxy = Sonora.visual.galaxy
    val colors = rememberArtworkColors(song.artwork)
    var showActions by remember { mutableStateOf(false) }
    var drag by remember { mutableStateOf(Offset.Zero) }
    if (showActions && !radio) SongActionsSheet(song, onDismiss = { showActions = false })

    val shape = KalenaShapes.pill
    val scope = rememberCoroutineScope()
    val morph = LocalPlayerMorph.current
    // How folded Móvil's tab bar is. The copy fading inside the closing player takes the real
    // mini-player's (Rubén's video of 27-oct: folded, the copy showed play and next for a moment).
    if (!ghost) androidx.compose.runtime.SideEffect { morph.miniCompact = compact }
    val fold: () -> Float = if (ghost) morph.miniCompact else compact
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
    val style = LocalMiniStyle.current
    if (style != MiniStyle.CLASSIC) {
        Box(
            modifier
                .fillMaxWidth()
                .height(miniPlayerHeight(style))
                .then(interactive),
        ) {
            ImmersiveMiniContent(
                song, state, style, ghost, fold,
                slide = { slide.value },
                onPlayPause = container.player::togglePlayPause,
                onNext = { container.player.next() },
            )
        }
        return
    }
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
                        .then(if (ghost) Modifier else Modifier.onGloballyPositioned {
                            morph.miniArt = it.rectInRoot()
                            morph.miniArtCornerPx = it.size.width / 2f
                        })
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
            val playFolded by remember(fold) { androidx.compose.runtime.derivedStateOf { fold() >= 1f } }
            val prevSource = remember { MutableInteractionSource() }
            var prevTaps by remember { mutableIntStateOf(0) }
            if (galaxy && !playFolded) IconButton(
                onClick = { prevTaps++; (if (radio) container.player.previousSong() else container.player.previous()) },
                interactionSource = prevSource,
                modifier = Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        val w = (p.width * (1f - fold().coerceIn(0f, 1f))).toInt()
                        layout(w, p.height) { p.place(0, 0) }
                    }
                    .graphicsLayer { alpha = (1f - fold() * 2f).coerceIn(0f, 1f) }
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
                        val w = (p.width * (1f - fold().coerceIn(0f, 1f))).toInt()
                        layout(w, p.height) { p.place(0, 0) }
                    }
                    .graphicsLayer { alpha = (1f - fold() * 2f).coerceIn(0f, 1f) }
                    .size(42.dp)
                    .pressScale(playSource, pressedScale = 0.9f)
                    .clip(CircleShape)
                    .background(if (galaxy) Sonora.colors.textPrimary.copy(alpha = GALAXY_PLAY_CIRCLE) else Sonora.colors.textPrimary)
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
                    tint = if (galaxy) Sonora.colors.textPrimary else Sonora.colors.background,
                    modifier = Modifier
                        .size(26.dp)
                        .semantics { contentDescription = if (state.isPlaying) "Pausar" else "Reproducir" },
                )
            }
            val nextFolded by remember(fold) { androidx.compose.runtime.derivedStateOf { fold() >= 1f } }
            if (!nextFolded) IconButton(
                onClick = { nextTaps++; container.player.next() },
                enabled = state.hasNext,
                interactionSource = nextSource,
                modifier = Modifier
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val p = measurable.measure(constraints)
                        val w = (p.width * (1f - fold().coerceIn(0f, 1f))).toInt()
                        layout(w, p.height) { p.place(0, 0) }
                    }
                    .graphicsLayer { alpha = (1f - fold() * 2f).coerceIn(0f, 1f) }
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
                .graphicsLayer { alpha = (1f - fold() * 2f).coerceIn(0f, 1f) }
                .padding(horizontal = 32.dp)
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(Sonora.colors.textPrimary.copy(alpha = 0.12f))
        ) {
            Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(colors.vibrant))
        }
    }
}

/** Galaxy: the see-through circle of the play buttons (as the player's arrows; 22-oct, G8). */
internal const val GALAXY_PLAY_CIRCLE = 0.14f

/** Height of the floating mini-player in Galaxy and Coche (the scaffold reserves this space). */
val MINI_PLAYER_HEIGHT = 64.dp

/**
 * Which mini-player is drawn: Galaxy's and Coche's as always ([CLASSIC]), or Inmersivo's (Rubén's
 * reform of 27-oct, §9: Apple Music's, measured on the iPhone for Móvil and on the iPad for Tablet).
 */
enum class MiniStyle { CLASSIC, PHONE, TABLET }

/** Provided by the scaffold from the visual style and the screen mode. */
val LocalMiniStyle = androidx.compose.runtime.staticCompositionLocalOf { MiniStyle.CLASSIC }

/** The mini-player's height for [style] (what the scaffold reserves under the content). */
fun miniPlayerHeight(style: MiniStyle): androidx.compose.ui.unit.Dp = when (style) {
    MiniStyle.CLASSIC -> MINI_PLAYER_HEIGHT
    MiniStyle.PHONE -> ImmersiveShapes.MINI_HEIGHT_PHONE
    MiniStyle.TABLET -> ImmersiveShapes.MINI_HEIGHT_TABLET
}

/** Inmersivo's mini-player measures, for the iPhone (Móvil) or the iPad (Tablet). */
private class MiniMetrics(
    val art: androidx.compose.ui.unit.Dp,
    val artRadius: androidx.compose.ui.unit.Dp,
    val artStart: androidx.compose.ui.unit.Dp,
    val title: androidx.compose.ui.unit.TextUnit,
    val artist: androidx.compose.ui.unit.TextUnit,
    val play: androidx.compose.ui.unit.Dp,
    val nextW: androidx.compose.ui.unit.Dp,
    val nextH: androidx.compose.ui.unit.Dp,
    val nextFromEnd: androidx.compose.ui.unit.Dp,
)

private val PhoneMetrics = MiniMetrics(
    ImmersiveShapes.MINI_ART_PHONE, ImmersiveShapes.MINI_ART_RADIUS_PHONE, ImmersiveShapes.MINI_ART_START_PHONE,
    ImmersiveShapes.MINI_TITLE_PHONE, ImmersiveShapes.MINI_ARTIST_PHONE,
    ImmersiveShapes.MINI_PLAY_PHONE, ImmersiveShapes.MINI_NEXT_W_PHONE, ImmersiveShapes.MINI_NEXT_H_PHONE,
    ImmersiveShapes.MINI_NEXT_FROM_END_PHONE,
)

private val TabletMetrics = MiniMetrics(
    ImmersiveShapes.MINI_ART_TABLET, ImmersiveShapes.MINI_ART_RADIUS_TABLET, ImmersiveShapes.MINI_ART_START_TABLET,
    ImmersiveShapes.MINI_TITLE_TABLET, ImmersiveShapes.MINI_ARTIST_TABLET,
    ImmersiveShapes.MINI_PLAY_TABLET, ImmersiveShapes.MINI_NEXT_W_TABLET, ImmersiveShapes.MINI_NEXT_H_TABLET,
    ImmersiveShapes.MINI_NEXT_FROM_END_TABLET,
)

/**
 * Inmersivo's mini-player inside its glass capsule, as Apple Music's: a rounded square cover, title
 * and artist, play/pause and next as plain glyphs (no circle, no progress line: Rubén, 27-oct). A new
 * song changes with the player's own dissolve (cover) and fade (texts). In Móvil's folded tab bar
 * ([compact] → 1) «next» folds away and play stays, as in Apple Music's. [slide]: the sideways swipe.
 */
@Composable
internal fun ImmersiveMiniContent(
    song: com.rubengb.kalena.domain.model.Song,
    state: com.rubengb.kalena.player.PlayerUiState,
    style: MiniStyle,
    ghost: Boolean,
    compact: () -> Float,
    slide: () -> Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val morph = LocalPlayerMorph.current
    val m = if (style == MiniStyle.TABLET) TabletMetrics else PhoneMetrics
    val artShape = RoundedCornerShape(m.artRadius)
    val density = androidx.compose.ui.platform.LocalDensity.current
    val ink = Sonora.colors.textPrimary
    val calm = Sonora.visual.reduceMotion
    // The two buttons' room: «next» centred [nextFromEnd] from the end, pause one step before it.
    val buttonsEnd = (m.nextFromEnd - ImmersiveShapes.MINI_TOUCH / 2).coerceAtLeast(0.dp)
    val buttonsGap = ImmersiveShapes.MINI_BUTTON_STEP - ImmersiveShapes.MINI_TOUCH
    val folding: () -> Float = { compact().coerceIn(0f, 1f) }
    val folded by remember(compact) { androidx.compose.runtime.derivedStateOf { compact() >= 1f } }
    Row(
        Modifier
            .fillMaxSize()
            // Apple's content sits a little below the capsule's middle.
            .offset(y = miniPlayerHeight(style) * (ImmersiveShapes.MINI_CONTENT_CENTRE - 0.5f))
            .padding(start = m.artStart),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .graphicsLayer {
                    translationX = slide()
                    alpha = 1f - kotlin.math.abs(slide()) / 300f
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniCover(
                song = song,
                shape = artShape,
                calm = calm,
                modifier = Modifier
                    .size(m.art)
                    .then(if (ghost) Modifier else Modifier.onGloballyPositioned {
                        morph.miniArt = it.rectInRoot()
                        morph.miniArtCornerPx = with(density) { m.artRadius.toPx() }
                    })
                    // While the player opens or closes, the travelling cover is drawn by the morph.
                    .graphicsLayer { alpha = if (ghost || morph.progress.value > 0f) 0f else 1f },
            )
            Spacer(Modifier.width(ImmersiveShapes.MINI_TEXT_GAP))
            // The player's fade (§4): the old texts fade out in place, the new title fades in after a
            // moment and the artist a moment after it.
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = { (androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None).using(androidx.compose.animation.SizeTransform(clip = true)) },
                modifier = Modifier.weight(1f),
                label = "miniSongImmersive",
            ) { s ->
                fun Modifier.fade(delay: Int): Modifier = animateEnterExit(
                    enter = if (calm) fadeIn(androidx.compose.animation.core.tween(ImmersiveMotion.CALM_FADE_MS))
                    else fadeIn(androidx.compose.animation.core.tween(ImmersiveMotion.TEXT_IN_MS, ImmersiveMotion.TEXT_IN_DELAY + delay, ImmersiveMotion.EaseInOut)),
                    exit = if (calm) fadeOut(androidx.compose.animation.core.tween(ImmersiveMotion.CALM_FADE_MS))
                    else fadeOut(androidx.compose.animation.core.tween(ImmersiveMotion.TEXT_OUT_MS, easing = ImmersiveMotion.EaseInOut)),
                )
                Column {
                    Text(
                        s.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = m.title, lineHeight = m.title * ImmersiveShapes.MINI_LINE_HEIGHT),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fade(0),
                    )
                    Text(
                        s.artistLine,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = m.artist, lineHeight = m.artist * ImmersiveShapes.MINI_LINE_HEIGHT),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fade(ImmersiveMotion.ARTIST_DELAY),
                    )
                }
            }
        }
        // Play always stays (Apple Music's folded bar keeps it in the song's pill: Rubén, 27-oct).
        // «Next» and its gap fold away as the bar folds: their room shrinks while laying out and
        // they fade in the first half, so play glides to where next was, nothing recomposing.
        Row(
            Modifier.padding(start = 8.dp, end = buttonsEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniGlyphButton(
                label = if (state.isPlaying) "Pausar" else "Reproducir",
                enabled = !ghost,
                onClick = onPlayPause,
            ) {
                ApplePlayPauseIcon(
                    isPlaying = state.isPlaying,
                    tint = ink,
                    modifier = Modifier.size(m.play),
                    barShare = ImmersiveShapes.MINI_PAUSE_BAR,
                    gapShare = ImmersiveShapes.MINI_PAUSE_GAP,
                )
            }
            if (!folded) Row(
                Modifier
                    .layout { measurable, constraints ->
                        // Its room shrinks with the fold; the button stays centred in it, never cut
                        // by an edge (a clipped «next» looked like another symbol for a moment).
                        val p = measurable.measure(constraints)
                        val w = (p.width * (1f - folding())).roundToInt()
                        layout(w, p.height) { p.place((w - p.width) / 2, 0) }
                    }
                    .graphicsLayer {
                        // Gone (fading and shrinking a little from its centre) by NEXT_GONE_AT of the
                        // fold, before its room has narrowed much.
                        val t = (folding() / ImmersiveMotion.MINI_NEXT_GONE_AT).coerceIn(0f, 1f)
                        alpha = 1f - ImmersiveMotion.EaseOut.transform(t)
                        val k = 1f - (1f - ImmersiveMotion.MINI_NEXT_GONE_SCALE) * t
                        scaleX = k
                        scaleY = k
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(buttonsGap))
                var nextTaps by remember { mutableIntStateOf(0) }
                MiniGlyphButton(
                    label = "Siguiente",
                    enabled = !ghost && state.hasNext,
                    onClick = { nextTaps++; onNext() },
                ) {
                    AppleSkipIcon(
                        next = true,
                        trigger = nextTaps,
                        tint = if (state.hasNext) ink else ink.copy(alpha = 0.3f),
                        modifier = Modifier.width(m.nextW).height(m.nextH),
                    )
                }
            }
        }
    }
}

/** A mini-player button: the glyph alone, shrinking a little while pressed. */
@Composable
private fun MiniGlyphButton(label: String, enabled: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(ImmersiveShapes.MINI_TOUCH)
            .pressScale(source, pressedScale = ImmersiveMotion.PRESS_SCALE)
            .clickable(interactionSource = source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * The mini-player's cover, changing as the player's (§3): the one leaving grows to
 * [ImmersiveMotion.COVER_OUT_SCALE] and fades on top while the new one comes from
 * [ImmersiveMotion.COVER_IN_SCALE], opaque by [ImmersiveMotion.COVER_IN_OPAQUE_AT] of the way, all in
 * [ImmersiveMotion.COVER_CHANGE_MS]. With «Reducir movimiento», a short fade only.
 */
@Composable
private fun MiniCover(song: com.rubengb.kalena.domain.model.Song, shape: androidx.compose.ui.graphics.Shape, calm: Boolean, modifier: Modifier) {
    // 0 → 1 while the covers swap (1: nothing changing); read only while drawing.
    val progress = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var leaving by remember { mutableStateOf<com.rubengb.kalena.domain.model.Song?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    // Noted in the very composition the song changes in, so the new cover never shows whole first.
    val last = remember { arrayOf(song) }
    if (last[0].id != song.id) {
        leaving = last[0]
        last[0] = song
        progress.floatValue = 0f
        generation++
    }
    androidx.compose.runtime.LaunchedEffect(generation) {
        if (generation == 0) return@LaunchedEffect
        androidx.compose.animation.core.animate(
            0f,
            1f,
            animationSpec = androidx.compose.animation.core.tween(if (calm) ImmersiveMotion.CALM_FADE_MS else ImmersiveMotion.COVER_CHANGE_MS, easing = ImmersiveMotion.EaseInOut),
        ) { v, _ -> progress.floatValue = v }
        leaving = null
    }
    Box(modifier) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val t = progress.floatValue
                alpha = if (calm) t else ImmersiveMotion.EaseOut.transform((t / ImmersiveMotion.COVER_IN_OPAQUE_AT).coerceIn(0f, 1f))
                val k = if (calm) 1f else lerpF(ImmersiveMotion.COVER_IN_SCALE, 1f, ImmersiveMotion.EaseInOut.transform(t))
                scaleX = k
                scaleY = k
                this.shape = shape
                clip = true
            },
        ) {
            Artwork(song.artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.SMALL, shape = androidx.compose.ui.graphics.RectangleShape, animate = false)
        }
        leaving?.let { gone ->
            androidx.compose.runtime.key(gone.id) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val t = progress.floatValue
                        val k = if (calm) 1f else lerpF(1f, ImmersiveMotion.COVER_OUT_SCALE, ImmersiveMotion.EaseOut.transform(t))
                        scaleX = k
                        scaleY = k
                        alpha = 1f - t
                        this.shape = shape
                        clip = true
                    },
                ) {
                    Artwork(gone.artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.SMALL, shape = androidx.compose.ui.graphics.RectangleShape, animate = false)
                }
            }
        }
    }
}
