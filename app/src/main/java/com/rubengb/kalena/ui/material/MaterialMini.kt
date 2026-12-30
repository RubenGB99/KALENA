package com.rubengb.kalena.ui.material

import androidx.compose.ui.preferredFrameRate
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.rectInRoot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

/** The prototype's emphasized-decelerate curve (`cubic-bezier(.05,.7,.1,1)`). */
internal val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** The prototype's springs (`SPRING` in src.html: stiffness k, damping ratio z, mass 1). */
object MaterialSprings {
    fun <T> spatial() = com.rubengb.kalena.ui.theme.Expressive.spatial<T>()
    fun <T> spatialFast() = com.rubengb.kalena.ui.theme.Expressive.fastSpatial<T>()
    fun <T> spatialSlow() = com.rubengb.kalena.ui.theme.Expressive.slowSpatial<T>()
    fun <T> effects() = com.rubengb.kalena.ui.theme.Expressive.effects<T>()
}

private fun lerpDp(a: Dp, b: Dp, t: Float): Dp = a + (b - a) * t

/**
 * The mini-player of style Material, exactly the prototype's `#mini`: a 64-high card with 20
 * corners on the frosted mini surface, padding 8; the cover 48 × 48 with 12 corners; 12 after it
 * the title (label-l) and the artist (body-m, on-surface-variant); pause / play and next as plain
 * 48 round buttons; a 3-high line in primary on the bottom edge, 20 in from each side, with no
 * track behind it (none for radio). While the bar folds ([fold] 0 → 1) it becomes 56 high with 18
 * corners and a 40 cover (`paintNav`).
 *
 * Moving: swipe up opens the player following the finger; sideways the cover (×0.8) and the texts
 * (×1) follow the finger fading (1 − |dx| / 180 × 0.8) and past 70 dp, or a flick past 0.4 dp/ms,
 * change song, else they spring back (spatial-fast). A new song comes in from the side it was
 * changed to: the cover from 18 dp inside its frame, the texts from 28, fading in, 380 ms
 * emphasized-decelerate, the texts 40 ms later (`animateMini`).
 * Cider (3.6.10, Jorge, 30-nov): the cover moves with the texts (×1), both only inside the pill and
 * left of play (`insideRoom`); a swipe that changes song goes on out of the pill (200 ms,
 * emphasized-accelerate) until the new one comes in; play shows «pause» while the next one loads.
 */
@Composable
fun MaterialMiniPlayer(
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    fold: () -> Float = { 0f },
    /** Copy drawn inside the opening player: only texts and controls, no surface, no touch. */
    ghost: Boolean = false,
    /**
     * The new Material's mini: since 3.18.5 (Rubén, 27-dic, «la 8») a card ([BarCard]) 74 high, the
     * cover 52, «next» bare, play a 60 × 46 piece in the cover's colour as the chosen section, the
     * progress from side to side along its foot. [collapse] 0 → 1 makes it the folded cover (48, Cookie 12, its
     * surface gone), its box given by the bar; [contentAlpha] fades the texts and controls.
     */
    cider: Boolean = false,
    collapse: () -> Float = { 0f },
    contentAlpha: () -> Float = { 1f },
    /**
     * The phone's bar folding as Galaxy's (3.3.3, Jorge, 23-nov): 0 → 1 as the mini narrows into
     * the middle of the folded row; its play, «next» and progress go (play is the round button on
     * the right of the row then).
     */
    narrow: () -> Float = { 0f },
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val state = com.rubengb.kalena.ui.components.heldDuringIntro(container.player.state.collectAsStateWithLifecycle().value)
    val position by container.player.position.collectAsStateWithLifecycle()
    val song = state.current?.let { Radio.shown(it, state.liveTitle) } ?: return
    val radio = Radio.isRadio(song.id)
    val scheme = MaterialTheme.colorScheme
    val morph = LocalPlayerMorph.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // The gesture below lives as long as the song: it reads the queue as it is now.
    val latest = androidx.compose.runtime.rememberUpdatedState(state)
    var showActions by remember { mutableStateOf(false) }
    if (showActions && !radio) SongActionsSheet(song, onDismiss = { showActions = false })

    // What is shown: changes at once, then plays the prototype's entrance from [dir].
    val artX = remember { Animatable(0f) }
    val textX = remember { Animatable(0f) }
    val artA = remember { Animatable(1f) }
    val textA = remember { Animatable(1f) }
    var lastId by remember { mutableStateOf(song.id) }
    val place = state.playPlace // In the order it plays (3.12.5).
    var lastIndex by remember { mutableStateOf(place) }
    // The drag sideways (px, the finger's).
    var dragX by remember { mutableStateOf(0f) }
    // What moves the pill sideways on its own (its way out after a swipe that changes song, or back
    // to its place) and the late way back: stopped by a new song or a new drag (3.6.10).
    var leaving by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var late by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun slideTo(target: Float, spec: androidx.compose.animation.core.AnimationSpec<Float>) {
        leaving?.cancel()
        val from = dragX
        leaving = scope.launch { Animatable(from).animateTo(target, spec) { dragX = value } }
    }
    // Where the moving cover and texts are (root px), for [insideRoom].
    val coverAt = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    val textsAt = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    // Where the moving cover and texts may show (cider): the pill, up to play (root px).
    var pillBox by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    var controlsLeft by remember { androidx.compose.runtime.mutableFloatStateOf(Float.NaN) }
    val reduceMotion = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    LaunchedEffect(song.id, place) {
        if (song.id == lastId) { lastIndex = place; return@LaunchedEffect }
        val d = sign((place - lastIndex).toFloat())
        lastId = song.id
        lastIndex = place
        leaving?.cancel()
        leaving = null
        dragX = 0f
        if (d == 0f || reduceMotion) {
            artX.snapTo(0f); textX.snapTo(0f); artA.snapTo(1f); textA.snapTo(1f)
            return@LaunchedEffect
        }
        val px18 = with(density) { 18.dp.toPx() } * d
        val px28 = with(density) { 28.dp.toPx() } * d
        artX.snapTo(px18); artA.snapTo(0f); textX.snapTo(px28); textA.snapTo(0f)
        val spec = tween<Float>(380, easing = EmphasizedDecelerate)
        launch { artX.animateTo(0f, spec) }
        launch { artA.animateTo(1f, spec) }
        launch { delay(40); textX.animateTo(0f, spec) }
        launch { delay(40); textA.animateTo(1f, spec) }
    }

    val f = if (cider) 0f else fold().coerceIn(0f, 1f)
    if (!ghost) androidx.compose.runtime.SideEffect { morph.miniCider = cider; morph.miniCollapse = if (cider) collapse().coerceIn(0f, 1f) else 0f; morph.miniNarrow = if (cider) narrow().coerceIn(0f, 1f) else 0f }
    // Folded, play and «next» are gone: not touchable either while they fade (independent review, 15-nov).
    val controlsOn by remember { androidx.compose.runtime.derivedStateOf { contentAlpha() > 0.5f } }
    val k = if (cider) collapse().coerceIn(0f, 1f) else 0f
    val n = if (cider) narrow().coerceIn(0f, 1f) else 0f
    val corner = lerpDp(20.dp, 18.dp, f)
    val shape = if (cider) RoundedCornerShape(lerpDp(BarCard.corner, BarCard.foldedCorner, n)) else RoundedCornerShape(corner)
    val artSize = if (cider) lerpDp(lerpDp(BarCard.cover, BarCard.foldedCover, n), 48.dp, k) else lerpDp(48.dp, 40.dp, f)
    val artShape = if (cider && k == 0f) RoundedCornerShape(lerpDp(BarCard.coverCorner, BarCard.foldedCoverCorner, n)) else if (cider) remember { MorphShape(androidx.graphics.shapes.Morph(CiderShapes.miniCover, ExpressiveShapes.cookie12)) { collapse().coerceIn(0f, 1f) } } else RoundedCornerShape(12.dp)
    val fadeOf: (Float) -> Float = { x -> 1f - (abs(x) / with(density) { 180.dp.toPx() }).coerceIn(0f, 1f) * 0.8f }

    val interactive = if (ghost) Modifier.clearAndSetSemantics {} else Modifier
        .then(if (cider) Modifier else Modifier.materialGlass(shape, GlassKind.MINI))
        .onGloballyPositioned { morph.miniBounds = it.rectInRoot(); pillBox = it.rectInRoot() }
        .pointerInput(song.id) {
            var vertical = false
            var horizontal = false
            var total = androidx.compose.ui.geometry.Offset.Zero
            val tracker = VelocityTracker()
            detectDragGestures(
                onDragStart = {
                    vertical = false; horizontal = false; total = androidx.compose.ui.geometry.Offset.Zero; tracker.resetTracking()
                    // A new drag takes the pill where it is (nothing else moves it meanwhile).
                    leaving?.cancel(); late?.cancel()
                },
                onDragEnd = {
                    when {
                        vertical && !morph.swipeOpens -> onExpand()
                        vertical -> morph.settle(morph.progress.value > 0.15f, 0f)
                        horizontal -> {
                            val vx = tracker.calculateVelocity().x / density.density / 1000f // dp per ms
                            val dxDp = total.x / density.density
                            // Only towards a song there is (Jorge, 3-nov: with no song before or after it
                            // stayed half-way, faded): else it springs back.
                            val can = if (dxDp < 0) latest.value.hasNext else latest.value.hasPrevious
                            // Back more than 3 s into the song: it starts again, as Galaxy's mini
                            // (3.3.0) — the mini goes back to its place at once (the same song stays).
                            val restart = dxDp > 0 && !radio && container.player.currentPositionNow() > 3_000L &&
                                (abs(dxDp) > 70f || (abs(vx) > 0.4f && sign(vx) == sign(dxDp)))
                            if (restart) {
                                container.player.seekTo(0L)
                                slideTo(0f, MaterialSprings.spatialFast())
                            } else if (can && (abs(dxDp) > 70f || (abs(vx) > 0.4f && sign(vx) == sign(dxDp)))) {
                                // The new song's entrance plays from where it is (LaunchedEffect above).
                                // Always the song before, never «the start of this one» (which kept
                                // the same song, and the mini stuck to the side).
                                val was = song.id
                                if (dxDp < 0) container.player.next() else container.player.previousSong()
                                // On out of the pill the way it went (Jorge, 30-nov: it stayed half-way,
                                // faded, with the pill half empty until the new song came in at once).
                                if (cider && !reduceMotion) slideTo(sign(dxDp) * maxOf(pillBox.width, size.width.toFloat()), com.rubengb.kalena.ui.theme.Expressive.fastSpatial())
                                late?.cancel()
                                late = scope.launch {
                                    delay(700)
                                    if (lastId == was && dragX != 0f) slideTo(0f, MaterialSprings.spatialFast())
                                }
                            } else {
                                slideTo(0f, MaterialSprings.spatialFast())
                            }
                        }
                    }
                },
                onDragCancel = {
                    if (vertical && morph.swipeOpens) morph.settle(false, 0f)
                    slideTo(0f, MaterialSprings.spatialFast())
                },
                onDrag = { change, amount ->
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    total += amount
                    if (!vertical && !horizontal) {
                        // Prototype: sideways once past 10 and more sideways than up; up from 8.
                        // (Folded to its cover it does not slide: it left its place, over the bar.)
                        if (abs(total.x) > 10.dp.toPx() && abs(total.x) > abs(total.y) && !(cider && collapse() > 0.5f)) horizontal = true
                        else if (-total.y >= 8.dp.toPx()) vertical = true
                    }
                    if (vertical && morph.swipeOpens) morph.dragByNow(scope, amount.y)
                    if (horizontal) {
                        // No song that way: it only gives a little, like an edge.
                        val can = if (total.x < 0) latest.value.hasNext else latest.value.hasPrevious
                        dragX = if (can) total.x else total.x / 4f
                    }
                },
            )
        }
        .combinedClickable(
            onClickLabel = "Abrir el reproductor",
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
        }

        // Playing while the next song loads too: the button no longer blinks ▶ at each change
        // (3.6.10, Jorge, 30-nov), as the full player (MaterialTransport) already did.
        val playingShown = state.isPlaying || (state.playWhenReady && state.isBuffering)
        val duration = state.durationMs.takeIf { it > 0 } ?: song.durationMs
        val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        // The line of progress (Jorge, 3-nov: a dash under the cover that hardly said where the
        // song was): with its track, from side to side. Rubén, 11-nov, 16:41: «van a 2 FPS… no se
        // ve nítida»: it glided between the position's updates (4 a second) and Android drew it
        // fewer times a second still (a small part of the screen changing). Now the place of every
        // frame while it plays ([PlayerConnection.voicePosition], the lyrics' smooth clock), asking
        // the screen for its normal rate; drawn, so the mini is not rebuilt for it.
        val frameFraction = remember { androidx.compose.runtime.mutableFloatStateOf(fraction) }
        val playingNow = state.isPlaying && !radio && !ghost && duration > 0
        LaunchedEffect(playingNow, duration) {
            if (!playingNow) return@LaunchedEffect
            while (true) androidx.compose.runtime.withFrameMillis { ms ->
                frameFraction.floatValue = (container.player.voicePosition(ms).toFloat() / duration).coerceIn(0f, 1f)
            }
        }
        val shown = if (playingNow) frameFraction else androidx.compose.runtime.rememberUpdatedState(fraction)
        val track = scheme.onSurface.copy(alpha = 0.14f)
        val fill = scheme.primary
    // (Read once a change, not every frame of the way.)
    val underBox by remember { androidx.compose.runtime.derivedStateOf { morph.material && morph.progress.value > 0f } }
    Box(
        modifier.fillMaxWidth()
            // While the player opens or closes, the mini is the growing box (with its ghost): this
            // one steps aside, so no part of it shows beside the box (Jorge's video of 24-nov,
            // tablet: «Fast…» peeked out next to the bar under the panel coming up).
            .then(if (ghost) Modifier else Modifier.graphicsLayer { alpha = if (morph.material && morph.progress.value > 0f) 0f else 1f })
            .then(if (!ghost && underBox) Modifier.clearAndSetSemantics { } else Modifier)
            .then(interactive),
    ) {
        // (The pill's surface on its own layer, fading as it becomes the folded cover.)
        if (cider && !ghost) Box(Modifier.matchParentSize().graphicsLayer { alpha = 1f - collapse().coerceIn(0f, 1f) }.barCard(shape))
        Row(
            Modifier.fillMaxSize()
                // The new mini: 8 of air round the cover, and the progress under it all (none on the radio).
                .then(if (cider) Modifier.padding(top = lerpDp(if (radio) 0.dp else lerpDp(8.dp, 0.dp, n), 0.dp, k), bottom = lerpDp(if (radio) 0.dp else lerpDp(14.dp, 0.dp, n), 0.dp, k)) else Modifier)
                .padding(start = if (cider) lerpDp(8.dp, 0.dp, k) else 8.dp, end = if (cider) lerpDp(8.dp, 0.dp, k) else lerpDp(8.dp, 2.dp, f)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The cover: its picture moves inside its rounded frame (overflow hidden).
            Box(
                Modifier
                    .size(artSize)
                    .then(if (ghost) Modifier else Modifier.onGloballyPositioned { morph.miniArt = it.rectInRoot() })
                    .then(if (cider && k == 0f && !ghost) Modifier.insideRoom(coverAt, { pillBox }, { controlsLeft }) else Modifier)
                    .graphicsLayer {
                        // While the player opens or closes, the travelling cover is drawn by the morph,
                        // once it has its picture; until then the mini's own (in the growing box, the
                        // ghost's) stays: the audit, 13-nov, measured a first frame with no cover at all.
                        alpha = if (morph.travellerShown && (ghost || morph.progress.value > 0f)) 0f else fadeOf(dragX)
                        // Cider: with the texts, as one (3.6.10); the classic mini as before.
                        translationX = if (cider) dragX else dragX * 0.8f
                    }
                    // Folded, the cover is a button of its own, with its shadow (piece 1): a round one (the
                    // cookie's own outline, concave, cost 100 s a frame to shadow in the tests).
                    .then(if (cider && k > 0f) Modifier.graphicsLayer { shadowElevation = 6.dp.toPx() * k; this.shape = CircleShape; clip = false } else Modifier)
                    .clip(artShape)
                    .clipToBounds(),
            ) {
                val radioCover = if (radio) rememberRadioCover(state.liveTitle) else null
                Artwork(
                    radioCover ?: song.artwork,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().graphicsLayer { translationX = artX.value; alpha = artA.value },
                    size = ArtSize.SMALL,
                    shape = if (cider) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(12.dp),
                    placeholderIcon = if (radio) Icons.Rounded.Radio else Icons.Rounded.MusicNote,
                    iconBehind = !radio,
                    onPicture = if (ghost) null else { d -> morph.miniPicture = d; morph.miniPictureOf = radioCover ?: song.artwork },
                )
            }
            if (cider) {
                // Everything but the cover, fading on its own clock while it folds (piece 1).
                // Clipped only while folding: at rest the texts move in [insideRoom] (3.6.10: cut at
                // the cover's side, they read «enito» while the cover slid out of the pill).
                val folding = k > 0f || narrow() > 0f || ghost
                Row(Modifier.weight(1f).then(if (folding) Modifier.clipToBounds() else Modifier).graphicsLayer { alpha = contentAlpha().coerceIn(0f, 1f) }, verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(12.dp))
                    Column(
                        Modifier.weight(1f)
                            .then(if (folding) Modifier.clipToBounds() else Modifier.insideRoom(textsAt, { pillBox }, { controlsLeft }))
                            .graphicsLayer {
                                translationX = dragX + textX.value
                                alpha = fadeOf(dragX) * textA.value
                            },
                    ) {
                        // Two lines in the 52 there are over the progress: letters no larger than × 1.15 (3.18.5: with
                        // the phone's large text the artist lost its foot).
                        androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
                            com.rubengb.kalena.ui.components.SyncedLines(song.id) {
                            com.rubengb.kalena.ui.components.MarqueeText(song.title, MaterialTheme.typography.titleMedium, scheme.onSurface, Modifier.fillMaxWidth())
                            com.rubengb.kalena.ui.components.MarqueeText(song.artistLine, MaterialTheme.typography.bodyMedium, scheme.onSurfaceVariant, Modifier.fillMaxWidth())
                            }
                        }
                    }
                    // Narrowing (the bar folding as Galaxy's): play and «next» close up and fade, as
                    // the classic mini's «next» does (width 96 → 0, fading twice as fast).
                    if (n < 1f) {
                        Box(Modifier.width(lerpDp(CONTROLS_W, 0.dp, n)).clipToBounds().onGloballyPositioned { controlsLeft = it.rectInRoot().left }.graphicsLayer { alpha = (1f - narrow().coerceIn(0f, 1f) * 2f).coerceIn(0f, 1f) }) {
                            // (By its right side: centred, pause lost a straight slice of it as it closed up.)
                            Row(Modifier.wrapContentWidth(Alignment.End, unbounded = true).requiredWidth(CONTROLS_W), verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(4.dp))
                                MiniControl("skip_next", "Siguiente", touchable = !ghost && controlsOn && state.hasNext && n < 0.5f, dimmed = !state.hasNext, onClick = container.player::next)
                                Spacer(Modifier.width(2.dp))
                                CiderPlay(playingShown, touchable = !ghost && controlsOn && n < 0.5f, onClick = container.player::togglePlayPause)
                            }
                        }
                    } else Spacer(Modifier.width(8.dp))
                }
            } else {
                Spacer(Modifier.width(12.dp))
                // The texts move inside their own room (Jorge, 3-nov: sliding, they went over pause
                // and «next»).
                Column(
                    Modifier.weight(1f).clipToBounds().graphicsLayer {
                        translationX = dragX + textX.value
                        alpha = fadeOf(dragX) * textA.value
                    },
                ) {
                    // What does not fit moves, as in Galaxy (Jorge's list of 8-nov).
                    com.rubengb.kalena.ui.components.SyncedLines(song.id) {
                    com.rubengb.kalena.ui.components.MarqueeText(song.title, MaterialTheme.typography.labelLarge, scheme.onSurface, Modifier.fillMaxWidth())
                    com.rubengb.kalena.ui.components.MarqueeText(song.artistLine, MaterialTheme.typography.bodyMedium, scheme.onSurfaceVariant, Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.width(12.dp))
                // «Previous» before play (Jorge's list of 8-nov); folding, it goes as «next» does.
                if (f < 1f) {
                    Box(Modifier.width(lerpDp(48.dp, 0.dp, f)).clipToBounds().graphicsLayer { alpha = (1f - f * 2f).coerceIn(0f, 1f) }) {
                        Box(Modifier.requiredWidth(48.dp)) {
                            MiniControl(
                                "skip_previous", "Anterior", touchable = !ghost && f < 0.5f, dimmed = false,
                                onClick = { if (radio) container.player.previousSong() else container.player.previous() },
                            )
                        }
                    }
                    Spacer(Modifier.width(lerpDp(12.dp, 0.dp, f)))
                }
                MiniControl(
                    if (playingShown) "pause" else "play_arrow",
                    if (playingShown) "Pausar" else "Reproducir",
                    touchable = !ghost,
                    dimmed = false,
                    onClick = container.player::togglePlayPause,
                )
                // Folding, «next» narrows to nothing and its gap closes (prototype: width 48 → 0, margin 0 → −12, fading 2 × as fast).
                if (f < 1f) {
                    Spacer(Modifier.width(lerpDp(12.dp, 0.dp, f)))
                    Box(Modifier.width(lerpDp(48.dp, 0.dp, f)).clipToBounds().graphicsLayer { alpha = (1f - f * 2f).coerceIn(0f, 1f) }) {
                        Box(Modifier.requiredWidth(48.dp)) {
                            MiniControl("skip_next", "Siguiente", touchable = !ghost && state.hasNext && f < 0.5f, dimmed = !state.hasNext, onClick = container.player::next)
                        }
                    }
                }
            }
        }
        // The new mini's progress: from side to side along its foot; it goes as the bar folds.
        if (cider && !radio && !ghost && n < 0.5f) MovingLine(
            playingNow,
            Modifier
                .align(Alignment.BottomStart)
                .graphicsLayer { alpha = contentAlpha().coerceIn(0f, 1f) * (1f - narrow().coerceIn(0f, 1f) * 2f).coerceIn(0f, 1f) }
                .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                .fillMaxWidth()
                .height(3.dp),
        ) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = r)
            val w = size.width * shown.value.coerceIn(0f, 1f)
            if (w > 0f) drawRoundRect(fill, size = androidx.compose.ui.geometry.Size(w.coerceAtLeast(size.height), size.height), cornerRadius = r)
        }
        if (!radio && !ghost && !cider) MovingLine(
            playingNow,
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, end = 20.dp, bottom = 2.dp)
                .fillMaxWidth()
                .height(3.dp),
        ) {
            val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = r)
            val w = size.width * shown.value.coerceIn(0f, 1f)
            if (w > 0f) drawRoundRect(fill, size = androidx.compose.ui.geometry.Size(w.coerceAtLeast(size.height), size.height), cornerRadius = r)
        }
    }
}

/** What the new mini's «next» and play take. */
private val CONTROLS_W = 4.dp + 48.dp + 2.dp + BarCard.pieceW

/** The new mini's play / pause: the piece of the chosen tab, in the same colour (27-dic). */
@Composable
private fun CiderPlay(playing: Boolean, touchable: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by androidx.compose.animation.animateColorAsState(scheme.primary, MaterialMotion.springColor(), label = "ciderPlay")
    val label = if (playing) "Pausar" else "Reproducir"
    Box(
        Modifier
            .size(BarCard.pieceW, BarCard.pieceH)
            .clip(RoundedCornerShape(BarCard.pieceCorner))
            .background(bg)
            .clickable(enabled = touchable, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { MSym(if (playing) "pause" else "play_arrow", size = 26.dp, fill = true, tint = scheme.onPrimary) }
}

/** A 48 round control of the mini-player (`#mini .ctl`): the icon in the text colour, filled. */
@Composable
private fun MiniControl(icon: String, label: String, touchable: Boolean, dimmed: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = touchable,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        MSym(icon, fill = true, tint = scheme.onSurface.copy(alpha = if (dimmed) 0.38f else 1f))
    }
}

/**
 * Draws this (moving: the cider mini's cover and texts while they slide) only inside the pill
 * [pill] (its round left corners) and left of play ([controlsLeft]), both in root px (3.6.10, Jorge,
 * 30-nov: the cover slid out over the pill's edge, and the texts were cut at the cover's side).
 * Before it is measured, its own box (as the plain clip before).
 */
private fun Modifier.insideRoom(
    /** Where this is (root px): kept by the caller (remembered), as it is not measured again on every rebuild. */
    at: androidx.compose.runtime.MutableState<androidx.compose.ui.geometry.Offset>,
    pill: () -> androidx.compose.ui.geometry.Rect,
    controlsLeft: () -> Float,
): Modifier =
    this
        .onGloballyPositioned { at.value = it.rectInRoot().topLeft }
        .drawWithContent {
            val me = at.value
            val p = pill()
            val right = controlsLeft()
            if (p.isEmpty || right.isNaN() || !me.isSpecified) {
                // Not measured yet: its own box, as the plain clip it replaces.
                clipRect { this@drawWithContent.drawContent() }
                return@drawWithContent
            }
            val r = androidx.compose.ui.geometry.CornerRadius(BarCard.corner.toPx())
            val room = androidx.compose.ui.graphics.Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = p.left - me.x, top = p.top - me.y, right = right - me.x, bottom = p.bottom - me.y,
                        topLeftCornerRadius = r, bottomLeftCornerRadius = r,
                        topRightCornerRadius = androidx.compose.ui.geometry.CornerRadius.Zero,
                        bottomRightCornerRadius = androidx.compose.ui.geometry.CornerRadius.Zero,
                    ),
                )
            }
            clipPath(room) { this@drawWithContent.drawContent() }
        }

/**
 * A line of progress. While it [moves], at the screen's normal rate, or at its highest while
 * something else moves (see [com.rubengb.kalena.ui.ScreenMotion]): read here, on its own, so the
 * mini is not rebuilt at a touch.
 */
@Composable
private fun MovingLine(moves: Boolean, modifier: Modifier, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    val rate = if (com.rubengb.kalena.ui.ScreenMotion.moving) androidx.compose.ui.FrameRateCategory.High else androidx.compose.ui.FrameRateCategory.Normal
    Box((if (moves) modifier.preferredFrameRate(rate) else modifier).drawBehind(draw))
}
