package com.rubengb.kalena.ui.material

import androidx.compose.ui.semantics.role
import com.rubengb.kalena.ui.theme.playerCoverCornerPx
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.core.formatDuration
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioLive
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.player.FullArtTarget
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.QualitySheet
import com.rubengb.kalena.ui.player.SleepTimerDialog
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.preferredFrameRate
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun lerpRect(a: Rect, b: Rect, t: Float) = Rect(lerpF(a.left, b.left, t), lerpF(a.top, b.top, t), lerpF(a.right, b.right, t), lerpF(a.bottom, b.bottom, t))

/**
 * Style Material's full player over the app, opening and closing exactly as the prototype's
 * (`openPlayer` / `playerFrame`): one progress (the [LocalPlayerMorph]'s, 0 mini-player … 1 full)
 * drives a box growing from the mini-player to the whole screen (corners 20 → 0) with the player
 * laid out at its full size scaled into it, appearing between 15 % and 55 %; the cover flies on
 * its own from the mini-player's (12 corners) to its place (36), its shadow growing; the
 * mini-player fades between 5 % and 35 %. It runs on the spatial spring; the finger drives it
 * swiping the mini-player up or the player down (past 120 dp or a flick, it closes).
 */
@Composable
fun MaterialPlayerOverlay(
    onCollapse: () -> Unit,
    /**
     * Tablet: where the open player sits (root coordinates): the side panel, or the whole screen
     * as [full] goes to 1 (the prototype's `togglePlayerMode`); null on the phone: the whole screen.
     */
    panel: (() -> Rect?)? = null,
    full: () -> Float = { 1f },
    onToggleFull: (() -> Unit)? = null,
) {
    val morph = LocalPlayerMorph.current
    val density = LocalDensity.current
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current ?: return
    var origin by remember { mutableStateOf(Offset.Zero) }
    // The window's size until it is laid out (the whole screen): its first frame had none, so it
    // drew neither the mini's texts nor its cover over the mini (the audit, 13-nov: an empty box).
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    var size by remember { mutableStateOf(androidx.compose.ui.geometry.Size(window.width.toFloat(), window.height.toFloat())) }
    // Where each layout's cover is (in its own coordinates): the side panel's and the whole
    // screen's (on the phone only the whole screen's).
    var artPanel by remember { mutableStateOf<Rect?>(null) }
    var artFull by remember { mutableStateOf<Rect?>(null) }
    // The mini's corners: the old card's 20, the new one's 24 (20 in the folded row).
    val miniRadius = with(density) { if (morph.miniCider) lerpF(BarCard.corner.toPx(), BarCard.foldedCorner.toPx(), morph.miniNarrow) else 20.dp.toPx() }
    val sideRadius = with(density) { 28.dp.toPx() }
    // Where it sits open, in the overlay's coordinates.
    fun target(): Rect {
        val whole = Rect(Offset.Zero, size)
        val side = panel?.invoke()?.translate(-origin) ?: return whole
        return lerpRect(side, whole, full().coerceIn(0f, 1f))
    }
    fun box(): Rect {
        val p = morph.progress.value.coerceIn(0f, 1.03f)
        val from = morph.miniBounds?.translate(-origin) ?: Rect(16f, size.height - 160f, size.width - 16f, size.height - 96f)
        return lerpRect(from, target(), p)
    }
    fun sideNow(): Rect? = panel?.invoke()?.translate(-origin)
    // Tablet, from the side panel to the whole screen and back (Rubén, 13-nov: «tablet hay que
    // tomárselo aún más en serio que el móvil»). It was laid out at every size on the way and, at
    // each width where its layout changes, everything jumped (measured: the cover 460 px in a
    // frame as it went from one column to two, then 716 → 1020 px). Now each layout stays as it is
    // at its own size, the panel's where the panel was and the whole screen's where it ends, the
    // window opening over them; the panel's fades out (first 35 %), the other in (the rest), as
    // Material 3's fade through; and the cover flies between its two places.
    val switching: () -> Boolean = { panel != null && full() > 0f && full() < 1f }
    /** The cover on the screen as it is now (root coordinates), between its two places. */
    fun artOnScreen(): Rect? {
        val sd = sideNow()
        val b = artFull?.translate(origin)
        if (sd == null) return b
        val a = artPanel?.translate(sd.topLeft + origin)
        val f = full().coerceIn(0f, 1f)
        return when {
            f <= 0f -> a ?: b
            f >= 1f -> b ?: a
            a != null && b != null -> lerpRect(a, b, f)
            else -> a ?: b
        }
    }
    val openRadius: () -> Float = { if (panel == null) 0f else lerpF(sideRadius, 0f, full().coerceIn(0f, 1f)) }
    // The mini-player's colour (its surface, solid since 8-nov), and the player's own background
    // (MaterialPlayerScreen's gradient): the box goes from one to the other as it opens. Only the
    // mini's, it showed as a lighter window while the tablet's player went from the side panel to
    // the whole screen (Rubén's video of 13-nov, 01:43: «esa ventana más clara porque sale?»).
    // The mini-player in the song's colours again (Rubén, 15-dic, PlayingColours): the box starts in them.
    val miniColour = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest
    // (3.15.5: the player's own ground, stop for stop: any other showed as a box while the tablet's
    // player went to the whole screen.)
    val plain = androidx.compose.material3.MaterialTheme.colorScheme
    val ground = remember(plain) { plain.playerGround() }
    // How far the finger travels for the whole way: from the mini-player's cover to the big one's.
    // (Read in the effect, not as its keys: the cover flying to the queue's top changes it every frame.)
    LaunchedEffect(morph, origin, size, panel != null) {
        androidx.compose.runtime.snapshotFlow { artOnScreen() to morph.miniArt }.collect { (a, m) ->
            if (a == null || m == null) return@collect
            morph.travelPx = max(with(density) { 200.dp.toPx() }, m.top - a.top)
            morph.fullArt = FullArtTarget(a, with(density) { 36.dp.toPx() }, vinyl = false)
        }
    }
    val artHidden: () -> Boolean = { morph.progress.value < 1f || morph.progress.isRunning || switching() }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot(); size = androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()) },
    ) {
        Box(
            Modifier
                // Laid out at the size it has open (the panel, or the screen), then scaled into the box.
                .layout { m, c ->
                    val t = if (size.width > 0f) target() else Rect(0f, 0f, c.maxWidth.toFloat(), c.maxHeight.toFloat())
                    val w = t.width.roundToInt().coerceAtLeast(1)
                    val h = t.height.roundToInt().coerceAtLeast(1)
                    val placed = m.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                    layout(c.maxWidth, c.maxHeight) { placed.place(0, 0) }
                }
                .graphicsLayer {
                    val p = morph.progress.value
                    if (size.width <= 0f) return@graphicsLayer
                    val t = target()
                    val r = box()
                    val s = r.width / t.width.coerceAtLeast(1f)
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    translationX = r.left
                    translationY = r.top
                    scaleX = s
                    scaleY = s
                    val radius = lerpF(miniRadius, openRadius(), p.coerceIn(0f, 1f))
                    shape = RoundRectShape(Rect(0f, 0f, t.width, r.height / s), radius / s)
                    clip = true
                }
                // The mini-player itself growing (Jorge, 9-nov: «el reproductor aparece desde la barra
                // de ventanas y debería ser que el minirreproductor se expanda»): the box is solid in
                // the mini's colour from the first frame (it was invisible until 15 % and then the
                // player's top half faded in high on the screen), and the player comes in over it.
                .drawBehind {
                    val q = morph.progress.value.coerceIn(0f, 1f)
                    fun way(c: Color) = androidx.compose.ui.graphics.lerp(miniColour, c, q)
                    drawRect(Brush.verticalGradient(0f to way(ground.top), 0.55f to way(ground.middle), 1f to way(ground.foot)))
                }
                // Nothing behind reacts while it is open.
                .pointerInput(Unit) { detectTapGestures { } },
        ) {
            // The player comes in from 8 % to 45 % (it was 20 % to 60 %: a dark box with only the
            // small cover in it for a while, Jorge's video of 24-nov, tablet).
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = ((morph.progress.value - PLAYER_IN_FROM) / (PLAYER_IN_TO - PLAYER_IN_FROM)).coerceIn(0f, 1f) }) {
                val showPanel by remember(panel) { androidx.compose.runtime.derivedStateOf { panel != null && full() < 1f } }
                val showFull by remember(panel) { androidx.compose.runtime.derivedStateOf { panel == null || full() > 0f } }
                // The side panel's layout, where the panel is.
                if (showPanel) androidx.compose.runtime.key("panel") {
                    Box(
                        Modifier
                            .layout { m, c ->
                                val t = target()
                                val sd = sideNow() ?: t
                                val placed = m.measure(androidx.compose.ui.unit.Constraints.fixed(sd.width.roundToInt().coerceAtLeast(1), sd.height.roundToInt().coerceAtLeast(1)))
                                layout(c.maxWidth, c.maxHeight) { placed.place((sd.left - t.left).roundToInt(), (sd.top - t.top).roundToInt()) }
                            }
                            .graphicsLayer { alpha = 1f - androidx.compose.animation.core.FastOutLinearInEasing.transform((full() / 0.35f).coerceIn(0f, 1f)) },
                    ) {
                        // In the side panel the window already keeps clear of the bars; its sheets
                        // (the queue…) come up in the panel.
                        androidx.compose.runtime.CompositionLocalProvider(LocalSheetAnchor provides { sideNow()?.translate(origin) }) {
                            MaterialPlayerScreen(onCollapse = onCollapse, hideArt = artHidden, onArt = { artPanel = it }, onToggleFull = onToggleFull, isFull = { false }, edgeInsets = false)
                        }
                    }
                }
                // The whole screen's layout, where it ends.
                if (showFull) androidx.compose.runtime.key("full") {
                    Box(
                        Modifier
                            .layout { m, c ->
                                val t = target()
                                val placed = m.measure(androidx.compose.ui.unit.Constraints.fixed(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)))
                                layout(c.maxWidth, c.maxHeight) { placed.place(-t.left.roundToInt(), -t.top.roundToInt()) }
                            }
                            .graphicsLayer { alpha = if (panel == null) 1f else androidx.compose.animation.core.LinearOutSlowInEasing.transform(((full() - 0.35f) / 0.65f).coerceIn(0f, 1f)) },
                    ) {
                        MaterialPlayerScreen(
                            onCollapse = onCollapse, hideArt = artHidden, onArt = { artFull = it }, onToggleFull = onToggleFull, isFull = { true }, edgeInsets = true,
                            unfold = { if (panel == null) 1f else full() },
                            panelCentreX = { sideNow()?.let { it.center.x + origin.x } },
                        )
                    }
                }
            }
        }
        // The mini's own texts and buttons ride at the top of the growing box and fade out by 25 %
        // (and, closing, in from 25 %): Jorge's video of 9-nov (tablet) — the box was empty but for
        // the cover half way, and the mini popped in at the end.
        val mb = morph.miniBounds
        // 3.5.1 (Jorge's video of 24-nov, tablet): by 12 %, before the flying cover crosses the title
        // («ast Emotion» peeked out beside it), the player coming in from 8 % meanwhile.
        val ghostShown by remember { androidx.compose.runtime.derivedStateOf { morph.progress.value < GHOST_GONE } }
        if (mb != null && size.width > 0f && ghostShown) {
            Box(
                Modifier
                    .size(with(density) { mb.width.toDp() }, with(density) { mb.height.toDp() })
                    .graphicsLayer {
                        val p = morph.progress.value
                        val r = box()
                        translationX = r.left
                        translationY = r.top
                        alpha = (1f - p / GHOST_GONE).coerceIn(0f, 1f)
                    },
            ) {
                // In the mini-player's own colours (the song's, PlayingColours), as the real one under it.
                androidx.compose.material3.MaterialTheme(colorScheme = androidx.compose.material3.MaterialTheme.colorScheme, typography = androidx.compose.material3.MaterialTheme.typography, shapes = androidx.compose.material3.MaterialTheme.shapes) {
                    MaterialMiniPlayer(
                        onExpand = {}, ghost = true, cider = morph.miniCider,
                        collapse = { morph.miniCollapse }, contentAlpha = { 1f - morph.miniCollapse },
                        narrow = { morph.miniNarrow },
                    )
                }
            }
        }
        // The flying cover. Always there from the first frame: it waited to be told where the big
        // cover is (after the player's first layout), a frame late, and on the tablet came in at
        // three times the size (the audit, 13-nov: 92 → 268 px). A square as big as the screen's
        // short side, scaled to where it goes; where the big cover is is read while drawing, in
        // the same frame as the player's layout.
        // (Its way from the mini-player; switching panel ⇄ whole screen it needs none.)
        val m = morph.miniArt
        if (m != null || panel != null) {
            // It takes over from the mini's cover once its picture is drawn (before, a frame or
            // two with no cover at all while it loaded at its size).
            // The mini's picture, drawn at once under its own (see PlayerMorph.miniPicture).
            val carried = morph.miniPicture?.takeIf { morph.miniPictureOf == song.artwork }
            var ready by remember { mutableStateOf(carried != null) }
            // (No picture, or one that does not come: its K at once, or after 150 ms.)
            LaunchedEffect(Unit) { if (song.artwork != null) kotlinx.coroutines.delay(150); ready = true }
            androidx.compose.runtime.DisposableEffect(ready) {
                morph.travellerShown = ready
                onDispose { morph.travellerShown = false }
            }
            val squarePx = max(1f, min(size.width, size.height))
            // Where it is now, and how round: the cover's and its shadow's.
            val flight: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {
                        val p = morph.progress.value
                        val showing = ready && ((p > 0f && (p < 1f || morph.progress.isRunning)) || switching())
                        alpha = if (showing) 1f else 0f
                        // (Not known yet: the mini's place.)
                        val big = artOnScreen() ?: m ?: Rect.Zero
                        val r = if (m != null) lerpRect(m, big, p) else big
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        translationX = r.left - origin.x
                        translationY = r.top - origin.y
                        val s = r.width / squarePx
                        scaleX = s
                        scaleY = r.height / squarePx
                        val q = p.coerceIn(0f, 1f)
                        // (From the folded mini, a round cover: its Cookie's circle.)
                        val from = if (morph.miniCider) lerpF(lerpF(BarCard.coverCorner.toPx(), BarCard.foldedCoverCorner.toPx(), morph.miniNarrow), r.width / 2f, morph.miniCollapse) else 12.dp.toPx()
                        shape = RoundedCornerShape(lerpF(from, playerCoverCornerPx(big.width), q) / s)
            }
            val square = Modifier.size(with(density) { squarePx.toDp() })
            Box(square.graphicsLayer(flight).coverShadow(
                strength = { morph.progress.value.coerceIn(0f, 1f) },
                scale = { val m0 = m?.width; val big = artOnScreen()?.width ?: m0 ?: squarePx; (if (m0 != null) lerpF(m0, big, morph.progress.value) else big) / squarePx },
            ))
            Box(square.graphicsLayer { flight(); clip = true }) {
                val bmp = (carried as? android.graphics.drawable.BitmapDrawable)?.bitmap
                if (bmp != null) androidx.compose.foundation.Image(
                    remember(bmp) { androidx.compose.ui.graphics.painter.BitmapPainter(bmp.asImageBitmap()) },
                    contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
                androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalArtSpots provides null) {
                    Artwork(song.artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.XL, shape = RoundedCornerShape(0.dp), iconBehind = !Radio.isRadio(song.id) && bmp == null, onPicture = { ready = true })
                }
            }
        }
    }
}

/** A rounded box inside the layer (its own coordinates). */
private class RoundRectShape(private val box: Rect, private val radius: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density) =
        androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(box, androidx.compose.ui.geometry.CornerRadius(radius)))
}

/**
 * The full player of style Material, exactly the prototype's `buildPlayer`: on a gradient from
 * surface-container-high to the screen's colour (at 70 %); the bar (close, «REPRODUCIENDO DESDE»
 * and where from, ⋮); the cover as big as fits (at most 360) with 36 corners and a deep shadow;
 * the title (headline-m at 24/32) and artist (title-m) with the heart; the wave; the times and the
 * quality badge; the button group; shuffle, Kalena Connect, the queue and repeat; the lyrics card.
 * A station: [MaterialRadioPlayer]'s parts instead.
 */
@Composable
fun MaterialPlayerScreen(
    onCollapse: () -> Unit, hideArt: () -> Boolean, onArt: (Rect) -> Unit, onToggleFull: (() -> Unit)? = null, isFull: () -> Boolean = { true }, edgeInsets: Boolean = true,
    /**
     * Tablet, the whole screen opening from the side panel (0) or going back into it: how far, and
     * where the panel's middle is (root coordinates). As Galaxy's (Jorge, 17-nov: «y el comportamiento
     * al minimizar también»): the cover and the controls travel between the panel and their half, the
     * lyrics leave first and come in last, sliding a little.
     */
    unfold: () -> Float = { 1f },
    panelCentreX: () -> Float? = { null },
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val morph = LocalPlayerMorph.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val raw = state.current ?: return
    val song = Radio.shown(raw, state.liveTitle)
    val radio = Radio.isRadio(raw.id)
    val plain = MaterialTheme.colorScheme
    // The cover's colour behind it all (3.15.5); its sheets (the phone's queue, the quality…) stay in Kalena's greys.
    val ground = remember(plain) { plain.playerGround() }
    val scheme = remember(plain) { plain.onPlayerGround() }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val look by container.settings.settings.collectAsStateWithLifecycle()
    var showActions by remember { mutableStateOf(false) }
    var showQuality by remember { mutableStateOf(false) }
    /** Where it sounds: the card over the controls (3.16.15). */
    var showDevices by remember { mutableStateOf(false) }
    val toOutput = remember { Animatable(0f) }
    var outputArea by remember { mutableStateOf<Rect?>(null) }
    var outputButton by remember { mutableStateOf<Rect?>(null) }
    var outputTop by remember { mutableFloatStateOf(0f) }
    var showTimer by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var lyricsOpen by remember { mutableStateOf(false) }
    // The queue in the player's place (one column: the phone, the tablet's side panel and standing up).
    var queueOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val queueArea = remember { arrayOfNulls<Rect>(1) }
    var queueHere by remember { mutableStateOf(false) }
    var songHeld by remember { mutableStateOf(false) }
    var songLifted by remember { mutableStateOf(false) }
    if (radio && queueOpen) queueOpen = false
    /** The cover's way up to the queue's top: 0 the player, 1 the queue. No bounce (as measured in Rubén's video). */
    val toQueue = remember { Animatable(if (queueOpen) 1f else 0f) }
    val still = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    LaunchedEffect(showDevices) { toOutput.toOutput(showDevices, still) }
    LaunchedEffect(queueOpen) {
        val to = if (queueOpen) 1f else 0f
        if (still) toQueue.snapTo(to) else toQueue.animateTo(to, androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 260f, visibilityThreshold = 0.0005f))
    }
    /** While a song is moved, the queue takes the controls' room too. */
    val room by androidx.compose.animation.core.animateFloatAsState(if (songHeld && queueOpen) 1f else 0f, if (still) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 380f), label = "sitio")
    /** How far the lyrics whole are open (0 … 1), for the card they grow out of. */
    val lyricsShown = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var cardRect by remember { mutableStateOf<Rect?>(null) }
    var fileInfo by remember(song.id) { mutableStateOf<FileAudioInfo?>(null) }
    LaunchedEffect(raw.id) { if (!radio) fileInfo = runCatching { container.library.fileInfo(raw.id) }.getOrNull() }
    if (showQuality) QualitySheet(song, onDismiss = { showQuality = false })
    if (showTimer) SleepTimerDialog(onDismiss = { showTimer = false })
    // 3.0.1: the ⋮ opens the prototype's menu (no more of the old sheet).
    // The timer's entry says how long is left when it is set, as Galaxy's (3.3.0).
    val sleep by container.sleepTimer.state.collectAsStateWithLifecycle()
    // The heart beside the title (Ajustes → Reproductor → Botón de favorito): then «Me gusta» is not in ⋮.
    val heartShown = com.rubengb.kalena.ui.theme.Sonora.visual.favorites && container.settings.settings.collectAsStateWithLifecycle().value.showFavoriteButton
    val songMenu = rememberSongMenu(
        song,
        extra = listOf(
            MenuEntry("bedtime", com.rubengb.kalena.ui.player.sleepTimerLabel(sleep).replace("Temporizador de apagado", "Temporizador"), checked = sleep != null) { showTimer = true },
            // No «Calidad de audio» here (Rubén, 16-dic: «quita lo de Calidad de audio del menú ese»):
            // the quality's tag under the bar opens it.
        ),
    )
    if (!radio) songMenu.dialogs()
    if (showQueue) MaterialQueueSheet(state, onDismiss = { showQueue = false })
    // Android's predictive back (prototype for Leo, 15-dic): while the back swipe is held the player
    // already starts closing, following the finger, the mini-player showing under it, as Google's
    // own apps; let go, it closes; turned back, it opens again where it was.
    val reduceMotion = morph.reduceMotion
    // Gone from the screen mid-gesture (the tablet's panel ⇄ whole screen, the song over): not the
    // user turning back, so the player is not opened again (the review of 17-dic).
    val backOnScreen = remember { booleanArrayOf(true) }
    androidx.compose.runtime.DisposableEffect(Unit) { backOnScreen[0] = true; onDispose { backOnScreen[0] = false } }
    androidx.activity.compose.PredictiveBackHandler(enabled = !lyricsOpen && !queueOpen && !showDevices) { events ->
        try {
            if (!reduceMotion) events.collect { e ->
                morph.progress.snapTo(1f - BACK_PEEK * androidx.compose.animation.core.LinearOutSlowInEasing.transform(e.progress))
            } else events.collect { }
            onCollapse()
        } catch (c: kotlin.coroutines.cancellation.CancellationException) {
            if (backOnScreen[0]) morph.settle(true, 0f)
            throw c
        }
    }

    androidx.activity.compose.BackHandler(enabled = queueOpen && !lyricsOpen) { queueOpen = false }
    androidx.activity.compose.BackHandler(enabled = showDevices) { showDevices = false }

    // Drag down anywhere (not on the buttons, the wave or a sideways swipe of the cover) to close.
    // 3.8.10 (Rubén, 21-dic: «que funcione incluso si lo hago desde la portada»): also from the cover,
    // whose tap takes the touch first: there (only there) a touch already taken still counts, and it
    // is ours once it has gone down past the touch slop more than sideways (sideways is the cover's
    // swipe). Nothing while the whole lyrics are open over the player (their own drag closes them).
    val travel = { morph.travelPx.coerceAtLeast(1f) }
    val coverArea = remember { arrayOfNulls<Rect>(1) }
    // The tablet's lyrics / queue half: a drag there is its list's, also from between two songs (3.15.0).
    val sideArea = remember { arrayOfNulls<Rect>(1) }
    val queueNow by androidx.compose.runtime.rememberUpdatedState(queueOpen && queueHere)
    val dragClose = Modifier.pointerInput(lyricsOpen, showDevices) {
        if (lyricsOpen || showDevices) return@pointerInput
        val tracker = VelocityTracker()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (sideArea[0]?.contains(down.position) == true || queueNow && queueArea[0]?.contains(down.position) == true) return@awaitEachGesture
            val onCover = down.isConsumed
            if (onCover && coverArea[0]?.contains(down.position) != true) return@awaitEachGesture
            tracker.resetTracking()
            var total = 0f
            var sideways = 0f
            var live = false
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) break
                if (c.isConsumed) { if (!live) return@awaitEachGesture }
                val dy = c.position.y - c.previousPosition.y
                val dx = c.position.x - c.previousPosition.x
                tracker.addPosition(c.uptimeMillis, c.position)
                if (!live) {
                    total += dy
                    sideways += dx
                    val ours = if (onCover) total >= viewConfiguration.touchSlop && total > abs(sideways) else total >= 6.dp.toPx() && abs(total) > abs(dx)
                    if (ours) live = true else continue
                }
                c.consume()
                morph.dragByNow(scope, dy)
            }
            if (live) {
                val v = tracker.calculateVelocity().y
                val pulled = (1f - morph.progress.value) * travel()
                val close = pulled > 120.dp.toPx() || v / 1000f > 0.5f * density.density
                morph.settle(!close, -v / travel())
            }
        }
    }

    // The clock over the player's own ground, not over the picture of the page under it.
    val covers by remember { androidx.compose.runtime.derivedStateOf { morph.progress.value > 0.6f } }
    if (edgeInsets && covers) ThemeStatusIcons()

    val rootHolder = remember { RootHolder() }
    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerRoot provides rootHolder) {
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootHolder.coordinates = it }
            .background(ground.brush)
            .then(dragClose),
    ) {
        // (With the card open, a screen reader has only the card.)
        Column(Modifier.then(if (showDevices) Modifier.clearAndSetSemantics { } else Modifier).fillMaxSize().then(if (edgeInsets) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier).padding(top = 8.dp, bottom = 16.dp)) {
            // The bar.
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                // Not on the tablet's whole screen (Jorge, 23-nov: «quita V de pantalla completa»): from
                // there the button beside it goes back to the side panel.
                if (onToggleFull == null || !isFull()) IconButton48("keyboard_arrow_down", "Cerrar el reproductor", onClick = onCollapse)
                // Tablet, as Galaxy's (3.3.5, Jorge, 23-nov): the side panel ⇄ the whole screen on the
                // left, beside «minimise».
                if (onToggleFull != null) IconButton48(if (isFull()) "side_navigation" else "open_in_full", if (isFull()) "Ver como panel lateral" else "Pantalla completa", onClick = onToggleFull)
                val ctx = state.currentContext
                Column(
                    Modifier.weight(1f).clickable(enabled = !radio && ctx?.id != null && !ctx.isAutoplay, role = Role.Button) {
                        val id = ctx?.id ?: return@clickable
                        onCollapse()
                        when (ctx.type) {
                            ContextType.ALBUM -> navigator.openAlbum(id)
                            ContextType.ARTIST -> navigator.openArtist(id)
                            ContextType.PLAYLIST -> navigator.openPlaylist(id)
                            ContextType.SONG -> navigator.openSong(id)
                            // The mixes with an id are an artist's (3.12.5: it opened a song that does not exist).
                            ContextType.MIX -> navigator.openArtist(id)
                            else -> Unit
                        }
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (radio) "RADIO EN DIRECTO" else "REPRODUCIENDO DESDE", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(500), letterSpacing = 0.4.sp), color = scheme.onSurfaceVariant, maxLines = 1)
                    Text(
                        if (radio) raw.title else ctx?.title ?: when (ctx?.type) { ContextType.LIBRARY -> "Tu biblioteca"; ContextType.FAVORITES -> "Favoritas"; ContextType.SEARCH -> "Búsqueda"; ContextType.MIX -> "Mezcla"; else -> "Cola de reproducción" },
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight(700), fontSize = 17.sp, lineHeight = 24.sp),
                        color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                // (The title stays centred: as wide a room on the right as the toggle takes on the left.)
                if (onToggleFull != null && !isFull()) Spacer(Modifier.width(48.dp))
                Box {
                    IconButton48("more_vert", "Más opciones") { if (radio) showTimer = true else showActions = true }
                    if (!radio) MaterialMenu(
                        showActions, { showActions = false },
                        // No «Me gusta» while the heart is beside the title (Rubén, 16-dic: nothing twice).
                        songMenu.entries.filterNot { it.icon == "favorite" && heartShown },
                        look = MenuLook.GROUPED,
                    )
                }
            }
            // Tablet's whole screen (wide): the cover on the left, the rest beside it, as the
            // prototype's `.tablet .player.full`; the side panel and the phone: one above the other.
            // The cover's side playing, for the lyrics' card under it to be as wide (3.3.3, Jorge,
            // 23-nov: «que la foto tenga el mismo ancho que la vista previa de la letra»).
            // Remembered per layout across openings (CoverSideMemo), so the card doesn't come in at
            // another width for a frame before the cover has been measured.
            val sideKey = "m-${com.rubengb.kalena.ui.navigation.LocalLayoutClass.current}-${onToggleFull != null && isFull()}-${androidx.compose.ui.platform.LocalConfiguration.current.orientation}"
            var coverSide by remember(sideKey) { mutableStateOf(com.rubengb.kalena.ui.player.CoverSideMemo[sideKey]) }
            val stageBox: @Composable (Modifier) -> Unit = { m ->
                // The phone: as wide as the card (16 from the sides) and no cap but the room it has.
                val phone = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
                // Jorge, 9-dic («en Material también»): on the phone the cover (and the lyrics' card,
                // which takes its width) as wide as the progress bar (24 dp from the sides), taller
                // room for it with no margin above and below (it was 8 dp each).
                // The tablet's side panel too (same day): its bar's width (the area's, both 24 dp in),
                // not 360 dp at most, and no margin above and below.
                val narrow = phone || onToggleFull != null && !isFull()
                BoxWithConstraints(m.padding(horizontal = if (phone) 16.dp else 24.dp, vertical = if (narrow) 0.dp else 8.dp), contentAlignment = Alignment.Center) {
                    val side = minOf(maxWidth, maxHeight, if (phone) maxWidth - 16.dp else if (maxWidth > 500.dp) 560.dp else if (narrow) maxWidth else 360.dp)
                    androidx.compose.runtime.SideEffect { coverSide = side; com.rubengb.kalena.ui.player.CoverSideMemo[sideKey] = side }
                    if (radio) RadioStage(raw, state.liveTitle, side, hideArt, { coverArea[0] = it; onArt(it) })
                    // Tapping the cover opens its album (or the song), as Galaxy's (3.3.0); the
                    // tablet's side panel stays open beside the page.
                    else CoverCarousel(state, side, hideArt, { if (!queueHere || !queueOpen && toQueue.value == 0f && toOutput.value == 0f) { coverArea[0] = it; onArt(it) } }, onCover = {
                        val now = state.current
                        if (now != null) {
                            if (onToggleFull == null || isFull()) onCollapse()
                            now.albumId?.let { navigator.openAlbum(it) } ?: navigator.openSong(now.id)
                        }
                    })
                }
            }
            // Title and artist (sliding on a song change), the heart (songs) or the pin (stations).
            val title: @Composable () -> Unit = { SongTitle(state, song, radio) }
            val buttons: @Composable () -> Unit = {
                if (radio) {
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp), horizontalArrangement = Arrangement.Center) { LivePill() }
                } else {
                    // Ajustes → Reproductor, as in Galaxy (3.3.0): «Barra de progreso» and
                    // «Información técnica» (the quality tag between the times).
                    if (look.showProgressBar) Wave(state, Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp).fillMaxWidth().height(32.dp))
                    if (look.showProgressBar || look.showTechInfo) Times(state, song, FileAudioInfo.asPlayed(fileInfo, state.playingAudioMime), onQuality = { showQuality = true }, times = look.showProgressBar, tech = look.showTechInfo)
                }
                MaterialTransport(
                    state,
                    onPrevious = { if (radio) container.player.previousSong() else container.player.previous() },
                    onPlayPause = container.player::togglePlayPause,
                    onNext = container.player::next,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp),
                    previousLabel = if (radio) "Emisora anterior" else "Anterior",
                    nextLabel = if (radio) "Emisora siguiente" else "Siguiente",
                    scrub = !radio,
                )
                if (radio) {
                    // No «Compartir» since Jorge's list of 8-nov. Joined, as the songs' row (3.7.0).
                    ConnectedRow(listOf(
                        { seg, m -> ExtraButton("bedtime", com.rubengb.kalena.ui.player.sleepTimerLabel(sleep).replace("Temporizador de apagado", "Temporizador"), sleep != null, onClick = { showTimer = true }, modifier = m, segment = seg) },
                        { seg, m -> ExtraButton("speaker_group", "Kalena Connect", false, onClick = { showDevices = true }, modifier = m.onGloballyPositioned { c -> outputButton = rootHolder.coordinates?.takeIf { it.isAttached }?.localBoundingBoxOf(c, clipBounds = false) }, segment = seg) },
                    ), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
                    // 3.3.0, as Galaxy's radio on a tablet: the stations added, in a row; one touch
                    // and it sounds (the phone keeps its bigger logo, as Galaxy's).
                    if (com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) {
                        MaterialStationStrip(state, Modifier.padding(top = 16.dp))
                    }
                } else {
                    MaterialExtras(
                        state,
                        onShuffle = { container.player.setShuffle(!state.shuffle) },
                        onOutput = { showDevices = true },
                        onOutputPlaced = { c -> outputButton = rootHolder.coordinates?.takeIf { it.isAttached }?.localBoundingBoxOf(c, clipBounds = false) },
                        onQueue = { if (queueHere) queueOpen = !queueOpen else showQueue = true },
                        queueOpen = queueOpen,
                        onRepeat = container.player::cycleRepeat,
                        // 22-dic (Rubén: ajustes que no se pueden usar): «Botones aleatorio y repetir» also here.
                        showShuffleRepeat = look.showShuffleRepeat,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    )
                }
            }
            // What the card is over leaves as it comes (and does not answer meanwhile).
            val under = Modifier.deaf(showDevices).graphicsLayer { alpha = 1f - (toOutput.value / 0.45f).coerceIn(0f, 1f) }
            val controls: @Composable () -> Unit = { Column(under) { title(); buttons() } }
            // (Clear of the system's bar, where the player goes under it.)
            val foot = maxOf(with(density) { 28.dp.toPx() }, androidx.compose.foundation.layout.WindowInsets.navigationBars.getBottom(density) + with(density) { 8.dp.toPx() })
            /** The cover, a little smaller over the card: [b] is it at its place. */
            fun overCard(b: Rect, room: Rect): Rect {
                val gap = with(density) { 24.dp.toPx() }
                val high = (outputTop - room.top - gap).coerceAtLeast(1f)
                val side = minOf(b.width * 0.82f, high * 0.94f).coerceAtLeast(with(density) { 88.dp.toPx() })
                val middle = Offset(b.center.x, room.top + (high + gap * 0.4f) / 2f)
                return Rect(middle, side / 2f)
            }
            /** On a very low screen there is no room for it over the card: it leaves. 1: it stays. */
            fun coverStays(room: Rect, o: Float): Float {
                val fits = with(density) { ((outputTop - room.top - 85.dp.toPx()) / 25.dp.toPx()).coerceIn(0f, 1f) }
                return maxOf(fits, 1f - (o / 0.45f).coerceIn(0f, 1f))
            }
            fun androidx.compose.ui.graphics.GraphicsLayerScope.flyTo(b: Rect, place: Rect, to: Rect) {
                val at = b.topLeft - place.topLeft
                val k = to.width / b.width
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                scaleX = k
                scaleY = k
                translationX = to.left - place.left - at.x * k
                translationY = to.top - place.top - at.y * k
            }
            // The lyrics' preview under the cover (Jorge's list of 8-nov; it was at the bottom,
            // under the extra buttons).
            if (!radio && look.showLyrics) {
                val pos = state.queue.indexOfFirst { it.index == state.currentIndex }
                com.rubengb.kalena.ui.player.PrefetchLyrics(listOfNotNull(state.queue.getOrNull(pos + 1)?.song, state.queue.getOrNull(pos - 1)?.song).filterNot { Radio.isRadio(it.id) })
            }
            val lyricsCard: @Composable () -> Unit = {
                if (!radio && look.showLyrics) {
                    MaterialLyricsCard(
                        song,
                        onOpen = { lyricsOpen = true },
                        // Gone by the time the lyrics whole grow out of it (15 %), back as they go
                        // into it: their window is see-through at first, and its lines and the
                        // card's showed one over the other (the audit, 13-nov, on the tablet).
                        modifier = Modifier.graphicsLayer { alpha = 1f - (lyricsShown.floatValue / 0.15f).coerceIn(0f, 1f) }
                            .fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                            .then(if (coverSide != androidx.compose.ui.unit.Dp.Unspecified) Modifier.width(coverSide) else Modifier.padding(horizontal = 16.dp))
                            .padding(top = 4.dp, bottom = 8.dp).onGloballyPositioned { c -> rootHolder.coordinates?.takeIf { it.isAttached }?.let { cardRect = it.localBoundingBoxOf(c, clipBounds = false) } },
                    )
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // Two columns: the queue is beside the cover, never in its place.
                if (maxWidth > maxHeight && maxWidth >= 640.dp) LaunchedEffect(Unit) { queueOpen = false; toQueue.snapTo(0f) }
                if (maxWidth > maxHeight && maxWidth >= 640.dp && !radio && MaterialPlayerLayout.galaxyLike) {
                    // Jorge, 17-nov: «esta pantalla que tenga la misma distribución que Galaxy»: the
                    // cover and, under it, the song and its controls on one half; the lyrics, moving
                    // with the song, on the other (Galaxy's wide player: FullPlayer's controls + SidePanel).
                    Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        var colX by remember { mutableStateOf(Float.NaN) }
                        Column(
                            Modifier.weight(1f).fillMaxHeight()
                                .onGloballyPositioned { colX = it.positionInRoot().x + it.size.width / 2f }
                                .graphicsLayer {
                                    val from = panelCentreX() ?: return@graphicsLayer
                                    if (colX.isNaN()) return@graphicsLayer
                                    val k = androidx.compose.animation.core.FastOutSlowInEasing.transform(unfold().coerceIn(0f, 1f))
                                    translationX = (from - colX) * (1f - k)
                                },
                        ) {
                            WideStage({ toOutput.value }, { coverSide }, { b, room -> overCard(b, room) }, { room, o -> coverStays(room, o) }, onArea = { outputArea = it }) { m -> stageBox(m) }
                            controls()
                        }
                        Spacer(Modifier.width(24.dp))
                        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { sideArea[0] = null } }
                        MaterialSidePane(
                            state, song, lyrics = look.showLyrics,
                            Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp)
                                .onGloballyPositioned { c -> rootHolder.coordinates?.takeIf { it.isAttached }?.let { sideArea[0] = it.localBoundingBoxOf(c, clipBounds = false) } }
                                .graphicsLayer {
                                val a = ((unfold() - 0.65f) / 0.35f).coerceIn(0f, 1f)
                                alpha = a
                                translationX = (1f - a) * 48.dp.toPx()
                            },
                        )
                    }
                } else if (maxWidth > maxHeight && maxWidth >= 640.dp) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            stageBox(Modifier.weight(1f).fillMaxWidth())
                            lyricsCard()
                        }
                        Column(Modifier.weight(1f).widthIn(max = 520.dp).onGloballyPositioned { c -> rootHolder.coordinates?.takeIf { it.isAttached }?.let { r -> outputArea = Rect(r.localBoundingBoxOf(c, clipBounds = false).let { Offset(it.left, 0f) }, r.localBoundingBoxOf(c, clipBounds = false).let { Offset(it.right, r.size.height - foot) }) } }, verticalArrangement = Arrangement.Center) { controls() }
                    }
                } else {
                    // One column: here the queue opens in the cover's place (3.16.5), and the cover flies to its top.
                    androidx.compose.runtime.DisposableEffect(Unit) { queueHere = true; onDispose { queueHere = false; queueArea[0] = null } }
                    val paneWidth = minOf(maxWidth, 720.dp)
                    val whole = constraints.maxHeight
                    var here by remember { mutableStateOf(Offset.Zero) }
                    var stage by remember { mutableStateOf<Rect?>(null) }
                    val away by remember { androidx.compose.runtime.derivedStateOf { songHeld || room > 0f } }
                    val tallest = maxHeight
                    var buttonsTop by remember { mutableIntStateOf(0) }
                    fun inRoot(c: LayoutCoordinates): Rect? = rootHolder.coordinates?.takeIf { it.isAttached }?.localBoundingBoxOf(c, clipBounds = false)
                    val slotSide = with(density) { QUEUE_COVER.toPx() }
                    val slotAt = with(density) { Offset(((maxWidth - paneWidth) / 2 + QUEUE_COVER_AT).toPx(), QUEUE_COVER_TOP.toPx()) }
                    fun big(): Rect? = stage?.let { s -> coverSide.takeIf { it != androidx.compose.ui.unit.Dp.Unspecified }?.let { Rect(s.center, with(density) { it.toPx() } / 2f) } }
                    fun small(): Rect = Rect(here + slotAt, androidx.compose.ui.geometry.Size(slotSide, slotSide))
                    val room4 = Offset(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
                    fun coverNow(): Rect? = big()?.let { b ->
                        val place = lerpRect(b, small(), toQueue.value)
                        if (toOutput.value <= 0f) place else lerpRect(place, overCard(b, Rect(here, here + room4)), toOutput.value)
                    }
                    // Where the cover is, for the player closing into the mini and for the finger.
                    // (On its way too: the player can close while it flies.)
                    LaunchedEffect(stage, here) {
                        androidx.compose.runtime.snapshotFlow { coverNow() }.collect { now ->
                            val b = big() ?: return@collect
                            coverArea[0] = if (toQueue.value == 0f && toOutput.value == 0f) b else null
                            onArt(now ?: b)
                        }
                    }
                    val leaving = Modifier.layout { m, c ->
                        val it = m.measure(c)
                        // (Out of sight, out of reach too.)
                        layout(it.width, it.height) { if (toQueue.value < 0.35f) it.placeWithLayer(0, 0) { alpha = 1f - (toQueue.value / 0.35f).coerceIn(0f, 1f) } }
                    }
                    val shown by remember { androidx.compose.runtime.derivedStateOf { toQueue.value > 0f } }
                    Box(Modifier.fillMaxSize().onGloballyPositioned { c -> inRoot(c)?.let { here = it.topLeft; outputArea = it } }) {
                        if ((queueOpen || shown) && !radio) MaterialQueuePane(
                            state, song,
                            // (A song in the hand goes over the cover and the controls too.)
                            Modifier.zIndex(if (songLifted) 1f else 0f).align(Alignment.TopCenter).width(paneWidth)
                                .layout { m, c ->
                                    val h = lerpF(buttonsTop.toFloat(), whole.toFloat(), room).roundToInt().coerceIn(0, whole)
                                    val it = m.measure(c.copy(minHeight = h, maxHeight = h))
                                    layout(it.width, it.height) { it.place(0, 0) }
                                }
                                .graphicsLayer {
                                    val a = ((toQueue.value - 0.25f) / 0.6f).coerceIn(0f, 1f)
                                    alpha = a * (1f - (toOutput.value / 0.45f).coerceIn(0f, 1f))
                                    translationY = (1f - a) * 20.dp.toPx()
                                }
                                .deaf(!queueOpen || showDevices),
                            modesBelow = look.showShuffleRepeat, heart = heartShown, sheets = plain, onHeld = { songHeld = it }, onLifted = { songLifted = it }, tallest = tallest, tall = { away },
                            resting = with(density) { buttonsTop.toDp() },
                            // (Without the panel's own slide as it comes in: from its top to the controls.)
                            onList = { c -> queueArea[0] = inRoot(c)?.let { r -> Rect(r.left, r.top - with(density) { 20.dp.toPx() }, r.right, r.bottom) } },
                            arrived = { ((toQueue.value - 0.8f) / 0.2f).coerceIn(0f, 1f) },
                        )
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { c -> inRoot(c)?.let { stage = it } }) {
                                Box(
                                    Modifier.fillMaxSize()
                                        .graphicsLayer {
                                            val q = toQueue.value
                                            val o = toOutput.value
                                            val b = big()
                                            val s = stage
                                            if (q <= 0f && o <= 0f || b == null || s == null) return@graphicsLayer
                                            val at = b.topLeft - s.topLeft
                                            val to = coverNow() ?: b
                                            val k = to.width / b.width
                                            flyTo(b, s, to)
                                            if (o > 0f) alpha = coverStays(Rect(here, here + room4), o)
                                            // From half way, cut to the cover itself: its corners do not shrink with it, and
                                            // small, the next song's comes in within its place, not over the title.
                                            if (q > 0.5f) {
                                                val big = playerCoverCornerPx(b.width) * k
                                                shape = RoundRectShape(Rect(at, b.size), lerpF(big, maxOf(big, 8.dp.toPx()), (q - 0.5f) * 2f) / k)
                                                clip = true
                                            }
                                        }
                                        // A tap on it, small, goes back to the player.
                                        .then(
                                            if (queueOpen) Modifier.clearAndSetSemantics { contentDescription = "Volver al reproductor"; role = Role.Button; onClick { queueOpen = false; true } }.pointerInput(Unit) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                                    down.consume()
                                                    var tap = true
                                                    while (true) {
                                                        val c = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                                                        c.consume()
                                                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) tap = false
                                                        if (!c.pressed) { if (tap) queueOpen = false; break }
                                                    }
                                                }
                                            } else Modifier,
                                        ),
                                                                ) {
                                    androidx.compose.runtime.CompositionLocalProvider(LocalCoverShadow provides { 1f - (toQueue.value * 2f).coerceIn(0f, 1f) }) { stageBox(Modifier.fillMaxSize()) }
                                }
                            }
                            Box(leaving.then(under).deaf(queueOpen)) { lyricsCard() }
                            Box(leaving.then(under).deaf(queueOpen)) { title() }
                            Column(
                                Modifier.onGloballyPositioned { c -> inRoot(c)?.let { buttonsTop = (it.top - here.y).roundToInt() } }
                                    .layout { m, c ->
                                        val it = m.measure(c)
                                        layout(it.width, it.height) { if (room < 1f) it.placeWithLayer(0, 0) { alpha = 1f - (room / 0.7f).coerceIn(0f, 1f); translationY = room * 60.dp.toPx() } }
                                    },
                            ) { Column(under) { buttons() } }
                        }
                    }
                }
            }
        }
        // (The whole lyrics have their own ground, the cover blurred: Kalena's greys over it, as they were.)
        val outputShown by remember { androidx.compose.runtime.derivedStateOf { toOutput.value > 0.004f } }
        if (showDevices || outputShown) OutputCard({ toOutput.value }, showDevices, { outputArea }, { outputButton }, { outputTop = it }, { showDevices = false })
        if (lyricsOpen) MaterialTheme(colorScheme = plain, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) { MaterialLyricsFull(
            song, from = { cardRect }, onClosed = { lyricsOpen = false; lyricsShown.floatValue = 0f }, shown = lyricsShown,
            // 3.3.0, as Galaxy's open lyrics: the bar and the controls stay, and the song's ⋮.
            state = state, menu = songMenu.entries, showBar = look.showProgressBar,
        ) }
    }
    }
    }
}

/** The tablet's whole-screen player as Galaxy's (3.2.1 proposal); the tests draw the earlier one too. */
internal object MaterialPlayerLayout { var galaxyLike = true }

/** How strong the big cover's shadow is (it goes as the cover flies to the queue's top). */
internal val LocalCoverShadow = androidx.compose.runtime.staticCompositionLocalOf<() -> Float> { { 1f } }

/** The cover's place in two columns: it makes room for the output card as the phone's does. */
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.WideStage(shown: () -> Float, side: () -> androidx.compose.ui.unit.Dp, over: (Rect, Rect) -> Rect, stays: (Rect, Float) -> Float, onArea: (Rect) -> Unit, stage: @Composable (Modifier) -> Unit) {
    val root = LocalPlayerRoot.current
    val density = LocalDensity.current
    var place by remember { mutableStateOf<Rect?>(null) }
    var column by remember { mutableStateOf<Rect?>(null) }
    Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { c ->
        val r = root.coordinates?.takeIf { it.isAttached } ?: return@onGloballyPositioned
        place = r.localBoundingBoxOf(c, clipBounds = false)
        c.parentLayoutCoordinates?.let { p -> r.localBoundingBoxOf(p, clipBounds = false).let { column = it; onArea(it) } }
    }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val o = shown(); val s = place; val room = column; val d = side()
            if (o <= 0f || s == null || room == null || d == androidx.compose.ui.unit.Dp.Unspecified) return@graphicsLayer
            val b = Rect(s.center, with(density) { d.toPx() } / 2f)
            val to = lerpRect(b, over(b, room), o)
            alpha = stays(room, o)
            val at = b.topLeft - s.topLeft; val k = to.width / b.width
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            scaleX = k; scaleY = k
            translationX = to.left - s.left - at.x * k
            translationY = to.top - s.top - at.y * k
        }) { stage(Modifier.fillMaxSize()) }
    }
}

/** The player's own coordinates (unscaled while it opens), to measure its parts in. */
internal class RootHolder { var coordinates: LayoutCoordinates? = null }
internal val LocalPlayerRoot = androidx.compose.runtime.staticCompositionLocalOf { RootHolder() }

private fun LayoutCoordinates.boundsInRoot(): Rect = Rect(positionInRoot(), androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))

/**
 * The cover, with the prototype's carousel (`syncPlayer` + the swipe): a new song pushes the old
 * cover out to one side while its own comes in from the other (spatial spring, starting already
 * moving), and swiping the cover sideways moves it with the finger, the neighbouring song's cover
 * peeking in; let go past a quarter of it (or flicked), it changes song; else it springs back.
 */
@Composable
private fun CoverCarousel(state: PlayerUiState, side: androidx.compose.ui.unit.Dp, hideArt: () -> Boolean, onArt: (Rect) -> Unit, onCover: () -> Unit = {}) {
    val container = LocalAppContainer.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val song = state.current ?: return
    val w = with(density) { side.toPx() + 24.dp.toPx() }
    val rootHolder = LocalPlayerRoot.current
    // What is shown: the cover now and, while moving, the one leaving.
    var shownId by remember { mutableStateOf(song.id) }
    var shownArt by remember { mutableStateOf(song.artwork) }
    var leavingArt by remember { mutableStateOf<com.rubengb.kalena.domain.model.ArtworkRef?>(null) }
    var dir by remember { mutableIntStateOf(0) }
    // Its place in the order it plays: with shuffle on, the list's moved it to the wrong side (3.12.5).
    val place = state.playPlace
    var lastIndex by remember { mutableIntStateOf(place) }
    val u = remember { Animatable(1f) }       // 0 → 1: the change
    var drag by remember { mutableFloatStateOf(0f) }
    var fromDx by remember { mutableFloatStateOf(0f) }
    var fromV by remember { mutableFloatStateOf(0f) }
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    // The covers change roles in the same frame as the song, not in an effect a frame later
    // (measured, 12-nov: that frame drew no cover in the middle, the old one at the screen's edge
    // where the next one had been; a flash at every song change). The change then starts from 0.
    var starting by remember { mutableStateOf(false) }
    if (song.id != shownId) {
        // Swiped: where the finger went (also round the end of the queue).
        val d = if (fromDx != 0f) (if (fromDx < 0f) 1 else -1) else if (place >= lastIndex) 1 else -1
        lastIndex = place
        if (reduce) { shownId = song.id; shownArt = song.artwork; leavingArt = null; drag = 0f }
        else {
            leavingArt = shownArt
            shownId = song.id
            shownArt = song.artwork
            dir = d
            drag = 0f
            starting = true
        }
    } else if (lastIndex != place) lastIndex = place // Shuffle switched, the queue moved: the same song, elsewhere.
    LaunchedEffect(shownId) {
        if (!starting) return@LaunchedEffect
        val span = -dir * w - fromDx
        val v0 = if (span != 0f && fromV != 0f) fromV / span else 0f
        u.snapTo(0f)
        starting = false
        u.animateTo(1f, MaterialSprings.spatial(), initialVelocity = max(v0, 3.5f))
        leavingArt = null
        fromDx = 0f; fromV = 0f
    }
    // Neighbours for the swipe's peek.
    val queue = state.queue
    // Only towards a song there is (Jorge, 11-nov: with one song, swiping showed an empty cover
    // with the K); «Repetir todo» goes round the queue.
    val wraps = state.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ALL && queue.size > 1
    // Its place in the order it plays, not in the list (3.12.5: with shuffle on, swiping did nothing at
    // times, and another song's cover showed).
    val pos = queue.indexOfFirst { it.index == state.currentIndex }
    val nextIndex = (pos + 1).let { if (it >= queue.size && wraps) 0 else it }
    val prevIndex = (pos - 1).let { if (it < 0 && wraps) queue.size - 1 else it }
    val hasNext = pos >= 0 && nextIndex in queue.indices && nextIndex != pos
    val hasPrev = pos >= 0 && prevIndex in queue.indices && prevIndex != pos
    val nextArt = if (hasNext) queue[nextIndex].song.artwork else null
    val prevArt = if (hasPrev) queue[prevIndex].song.artwork else null
    // While going back to its place, the side it comes from (−1 next, 1 previous; 0: not settling).
    var settling by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val swipe = Modifier.pointerInput(song.id, hasNext, hasPrev) {
        val tracker = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking() },
            onDragEnd = {
                val vx = tracker.calculateVelocity().x / 1000f   // px per ms
                val dx = drag
                val allowed = if (dx < 0) hasNext else hasPrev
                val far = abs(dx) > (w - 24.dp.toPx()) * 0.25f || (abs(vx) > 0.5f * density.density && kotlin.math.sign(vx) == kotlin.math.sign(dx))
                // Back more than 3 s into the song: it starts again (Galaxy's), and the cover goes
                // back to its place at once — the review of 15-nov: it stayed aside, the song the same.
                val restart = far && dx > 0 && container.player.currentPositionNow() > 3_000L
                if (restart) container.player.seekTo(0L)
                if (!restart && allowed && far) {
                    fromDx = dx; fromV = vx * 1000f
                    if (dx < 0) container.player.next() else container.player.previousSong()
                } else {
                    val start = drag
                    // Back to its place: only the side it comes from shows, or the spring's
                    // overshoot past the middle flashed the other side's cover (Jorge, 11-nov).
                    settling = kotlin.math.sign(start)
                    scope.launch {
                        try { Animatable(start).animateTo(0f, MaterialSprings.spatialFast(), initialVelocity = vx * 1000f) { drag = value } }
                        finally { settling = 0f }
                    }
                }
            },
            onHorizontalDrag = { ch, amount ->
                ch.consume(); tracker.addPosition(ch.uptimeMillis, ch.position)
                // Towards no song: it gives a little and comes back, as at the end of a list.
                val blocked = (drag + amount < 0 && !hasNext) || (drag + amount > 0 && !hasPrev)
                drag += if (blocked) amount * 0.25f else amount
                if (blocked) drag = drag.coerceIn(-32.dp.toPx(), 32.dp.toPx())
            },
        )
    }
    // Nothing of the carousel beyond the gap to the next cover (24 each side; above and below, room
    // for the shadow), and that gap fading out to its edge: on the tablet the title, the bar and
    // the buttons are beside the cover, and the next song's cover was drawn over them while swiping
    // (the audit, 12-nov); cut straight there, a cover came in as a hard line. On the phone that
    // edge is the screen's.
    val gapDp = 24.dp
    Box(
        Modifier
            .layout { m, c ->
                val g = gapDp.roundToPx(); val v = 4 * g; val s = side.roundToPx()
                val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(s + 2 * g, s + 2 * v))
                layout(s, s) { p.place(-g, -v) }
            }
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val f = gapDp.toPx() / size.width
                drawRect(
                    androidx.compose.ui.graphics.Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            }
            .padding(horizontal = gapDp, vertical = gapDp * 4),
    ) {
    Box(
        Modifier.size(side).then(swipe)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = "Ir al álbum", onClick = onCover),
    ) {
        // While changing: the old one leaves by −dir × w (from where the finger left it) and the new comes after it.
        val span = -dir * w - fromDx
        val xo: () -> Float = { if (leavingArt != null) fromDx + span * (if (starting) 0f else u.value) else drag }
        // Each cover keeps its own picture as it changes role (Jorge's video of 9-nov: the next
        // song's, loaded beside, was dropped when it became the shown one, which started again
        // from Kalena's K and faded its picture in): keyed by the cover, Compose moves it.
        // Keys never twice (songs of one album share their cover: the one shown, the next and the
        // one before had the same key, and Compose gave one's loaded picture to another, by place;
        // the audit of 12-nov, and Jorge's video of 13-nov, tablet: the cover flashed beside
        // itself, over the title, at each new lyric line, #328, published in 3.1.13 as one key per
        // role):
        // the cover and how many times it is already here, counted first for the one shown, then
        // the one leaving, then the neighbours, so the one shown keeps its own.
        val counts = HashMap<Any, Int>()
        fun keyOf(art: com.rubengb.kalena.domain.model.ArtworkRef?): String {
            val base = coverKey(art)
            val n = counts[base] ?: 0
            counts[base] = n + 1
            return "$base#$n"
        }
        val shownKey = keyOf(shownArt)
        val leavingKey = leavingArt?.let { keyOf(it) }
        val nextKey = if (hasNext) keyOf(nextArt) else null
        val prevKey = if (hasPrev) keyOf(prevArt) else null
        if (leavingArt != null) androidx.compose.runtime.key(leavingKey) { CoverBox(leavingArt, side, Modifier.graphicsLayer { translationX = xo() }) }
        // The neighbours, always laid out (out of sight until the swipe brings one in), so their
        // covers are loaded before they are seen (Jorge's video of 9-nov: they came in as Kalena's
        // K on grey and the picture a second later).
        // Only a song that is there (no empty cover with the K); settling back, only its own side.
        // How much it shows goes with how far the cover has moved, never all or nothing (Rubén's
        // video of 12-nov, 22:23: let go without changing song, the next cover's edge, in sight
        // 24 dp beside it, went off as the spring passed the middle by 2 px and on again as it
        // came back, measured: off 130 ms, on 450 ms, off; it blinked).
        val fade = with(density) { 24.dp.toPx() }
        if (hasNext) androidx.compose.runtime.key(nextKey) { CoverBox(nextArt, side, Modifier.graphicsLayer { translationX = drag + w; alpha = if (leavingArt == null && settling <= 0f) (-drag / fade).coerceIn(0f, 1f) else 0f }) }
        if (hasPrev) androidx.compose.runtime.key(prevKey) { CoverBox(prevArt, side, Modifier.graphicsLayer { translationX = drag - w; alpha = if (leavingArt == null && settling >= 0f) (drag / fade).coerceIn(0f, 1f) else 0f }) }
        androidx.compose.runtime.key(shownKey) { CoverBox(
            shownArt, side, animate = true, motion = song.takeIf { it.id == shownId },
            modifier = Modifier
                // Its place at rest, in the player's own (unscaled) coordinates.
                .onGloballyPositioned { c -> rootHolder.coordinates?.takeIf { it.isAttached }?.let { onArt(it.localBoundingBoxOf(c, clipBounds = false)) } }
                .graphicsLayer {
                    translationX = if (leavingArt != null) xo() + dir * w else drag
                    alpha = if (hideArt()) 0f else 1f
                },
        ) }
    }
    }
}

private fun coverKey(art: com.rubengb.kalena.domain.model.ArtworkRef?): Any = art?.let { "${it.itemId}|${it.tag}" } ?: "none"

@Composable
private fun CoverBox(art: com.rubengb.kalena.domain.model.ArtworkRef?, side: androidx.compose.ui.unit.Dp, modifier: Modifier, animate: Boolean = false, motion: com.rubengb.kalena.domain.model.Song? = null) {
    Box(
        modifier.size(side).coverShadow(strength = LocalCoverShadow.current)
            .graphicsLayer { shape = com.rubengb.kalena.ui.theme.KalenaShapes.playerArt; clip = true },
    ) {
        // Animated covers move here, as in Galaxy's player (Jorge, 4-nov: in Material they never did).
        Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.XL, shape = com.rubengb.kalena.ui.theme.KalenaShapes.playerArt, animate = animate)
        // Apple Music's moving cover over it, when the album has one (Jorge, 12-nov).
        if (animate && motion != null) androidx.compose.runtime.key(motion.albumId ?: motion.id) {
            com.rubengb.kalena.ui.components.AppleMotionCover(motion, Modifier.fillMaxSize())
        }
    }
}

/**
 * The big cover's soft shadow, drawn by Kalena (3.15.5): Android's own leaves a square hole in it, which
 * showed on the ground's colour (a lighter box at the cover's foot, over the lyrics card).
 */
private fun Modifier.coverShadow(strength: () -> Float = { 1f }, scale: () -> Float = { 1f }): Modifier = dropShadow(com.rubengb.kalena.ui.theme.KalenaShapes.playerArt) {
    val k = scale().coerceAtLeast(0.05f)
    radius = 26.dp.toPx() / k
    offset = Offset(0f, 9.dp.toPx() / k)
    color = Color.Black
    alpha = 0.42f * strength()
}

/** A station's stage (`.player.radio`): its logo, as big as the cover would be. */
@Composable
private fun RadioStage(raw: Song, live: String?, side: androidx.compose.ui.unit.Dp, hideArt: () -> Boolean, onArt: (Rect) -> Unit) {
    val root = LocalPlayerRoot.current
    // The prototype's `.player.radio .stage`: the logo; when the cover of what plays is known, it
    // fades in over it (0.7 s) and the logo goes small to the bottom left (56, 16 corners).
    val cover = rememberRadioCover(live)
    val shown by androidx.compose.animation.core.animateFloatAsState(if (cover != null) 1f else 0f, com.rubengb.kalena.ui.theme.Expressive.slowEffects(), label = "radioCover")
    var lastCover by remember { mutableStateOf<com.rubengb.kalena.domain.model.ArtworkRef?>(null) }
    if (cover != null) lastCover = cover
    Box(
        Modifier.size(side)
            .onGloballyPositioned { c -> root.coordinates?.takeIf { it.isAttached }?.let { onArt(it.localBoundingBoxOf(c, clipBounds = false)) } }
            .graphicsLayer { alpha = if (hideArt()) 0f else 1f }
            .coverShadow()
            .graphicsLayer { shape = com.rubengb.kalena.ui.theme.KalenaShapes.playerArt; clip = true },
    ) {
        Artwork(raw.artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.XL, shape = RoundedCornerShape(0.dp), placeholderIcon = androidx.compose.material.icons.Icons.Rounded.Radio, iconBehind = false)
        lastCover?.let { c ->
            Artwork(c, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = shown }, size = ArtSize.XL, shape = RoundedCornerShape(0.dp), transparentPlaceholder = true)
            Artwork(
                raw.artwork, contentDescription = null,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).size(56.dp)
                    .graphicsLayer { alpha = shown; val k = 0.9f + 0.1f * shown; scaleX = k; scaleY = k; shadowElevation = 6.dp.toPx(); shape = RoundedCornerShape(16.dp); clip = true },
                size = ArtSize.SMALL, shape = RoundedCornerShape(16.dp), placeholderIcon = androidx.compose.material.icons.Icons.Rounded.Radio, iconBehind = false,
            )
        }
    }
}

/** «EN DIRECTO» (`.live-pill`): 30 high on surface-container-highest, the dot pulsing. */
@Composable
internal fun LivePill() {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(15.dp)).background(scheme.surfaceContainerHighest).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LiveDot()
        Text("EN DIRECTO", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(600), letterSpacing = 1.sp), color = scheme.onSurface)
    }
}

/** The red dot of a live station, its ring pulsing out every 1.6 s (`@keyframes live`). */
@Composable
internal fun LiveDot() {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
    val k by t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(tween(1600, easing = androidx.compose.animation.core.LinearEasing)), label = "liveRing")
    Canvas(Modifier.size(8.dp)) {
        val ring = if (k < 0.7f) k / 0.7f else 1f
        val ringAlpha = if (k < 0.7f) 0.5f * (1f - ring) else 0f
        drawCircle(Color(0xFFFF4D4D).copy(alpha = ringAlpha), radius = size.minDimension / 2 + 7.dp.toPx() * ring)
        drawCircle(Color(0xFFFF4D4D))
    }
}

/** Title (headline-m at 24/32) and artist (title-m): the old ones slide out −40 (220 ms) and the new in from 40 (420 ms, 70 later). */
@Composable
private fun SongTitle(state: PlayerUiState, song: Song, radio: Boolean) {
    val favButton = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.showFavoriteButton
    val scheme = MaterialTheme.colorScheme
    val container = LocalAppContainer.current
    val density = LocalDensity.current
    var shown by remember { mutableStateOf(song) }
    var old by remember { mutableStateOf<Song?>(null) }
    // Its place in the order it plays: with shuffle on, the list's moved it to the wrong side (3.12.5).
    val place = state.playPlace
    var lastIndex by remember { mutableIntStateOf(place) }
    var dir by remember { mutableIntStateOf(1) }
    // Material 3's shared axis (X): one 300 ms move of 30 dp for both; the old one gone in its
    // first 30 %, the new one appearing in the rest, so they are never read on top of each other
    // (measured, 12-nov: for 150 ms «Leak It» and «Caught Up» were both there, «LeaCaught Up»).
    // And the change from the same frame as the song's (that frame had no title at all).
    val p = remember { Animatable(1f) }
    // The slide on Material 3 Expressive's spatial spring (Rubén, 17-dic); the fades stay on [p].
    val move = remember { Animatable(1f) }
    var starting by remember { mutableStateOf(false) }
    val reduce = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    if (song.id == shown.id && song.title == shown.title) { if (song != shown) shown = song; if (lastIndex != place) lastIndex = place }
    else {
        val sameSong = song.id == shown.id
        dir = if (place >= lastIndex) 1 else -1
        lastIndex = place
        if (reduce || sameSong) { shown = song; old = null }
        else { old = shown; shown = song; starting = true }
    }
    LaunchedEffect(shown.id, shown.title) {
        if (!starting) return@LaunchedEffect
        p.snapTo(0f)
        move.snapTo(0f)
        starting = false
        launch { move.animateTo(1f, com.rubengb.kalena.ui.theme.Expressive.spatial()) }
        p.animateTo(1f, tween(300, easing = androidx.compose.animation.core.LinearEasing))
        old = null
    }
    val at = { if (starting) 0f else p.value }
    val slide = { if (starting) 0f else move.value }
    val outAlpha = { 1f - androidx.compose.animation.core.FastOutLinearInEasing.transform((at() / 0.3f).coerceIn(0f, 1f)) }
    val inAlpha = { androidx.compose.animation.core.LinearOutSlowInEasing.transform(((at() - 0.3f) / 0.7f).coerceIn(0f, 1f)) }
    val fav = rememberIsFavorite(shown.id, shown.isFavorite)
    val toggleFav = rememberFavoriteToggler()
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) {
            old?.let { o ->
                TitleTexts(o, Modifier.graphicsLayer { translationX = -dir * 30.dp.toPx() * slide(); alpha = outAlpha() })
            }
            TitleTexts(shown, Modifier.graphicsLayer { translationX = dir * 30.dp.toPx() * (1f - slide()); alpha = if (old != null) inAlpha() else 1f })
        }
        if (radio) {
            val stations by container.radio.stations.collectAsStateWithLifecycle()
            val uuid = Radio.uuidOf(state.current?.id ?: "")
            val pinned = stations.any { it.uuid == uuid }
            val messenger = com.rubengb.kalena.ui.navigation.LocalMessenger.current
            IconButton48("push_pin", "Tus emisoras", fill = pinned, checked = pinned, tint = scheme.onSurfaceVariant) {
                val st = container.radio.known(uuid) ?: return@IconButton48
                if (pinned) { container.radio.remove(st.uuid); messenger.show("${st.shownName} quitada de tus emisoras") }
                else { container.radio.add(st); messenger.show("${st.shownName} añadida a tus emisoras") }
            }
        } else if (com.rubengb.kalena.ui.theme.Sonora.visual.favorites && favButton) {
            // Favoritos off, or «Botón de favorito» off in Ajustes → Reproductor: no heart (as Galaxy).
            IconButton48("favorite", if (fav) "Quitar de Me gusta" else "Me gusta", fill = fav, checked = fav, tint = if (fav) scheme.primary else scheme.onSurfaceVariant) { toggleFav(shown.id, fav) }
        }
    }
    @Suppress("UNUSED_VARIABLE") val unused = density
}

@Composable
private fun TitleTexts(song: Song, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    // Title and artists move together (Jorge, 30-dic, both styles).
    com.rubengb.kalena.ui.components.SyncedLines(song.id) {
    Column(modifier) {
        // What does not fit moves, as in Galaxy (Jorge's list of 8-nov).
        com.rubengb.kalena.ui.components.MarqueeText(song.title, MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight(750), fontSize = 27.sp, lineHeight = 34.sp, letterSpacing = (-0.3).sp), scheme.onSurface, Modifier.fillMaxWidth())
        // Jorge, 10-nov: the artist goes to their page (a short list to choose with several); the
        // title does nothing.
        if (com.rubengb.kalena.data.radio.Radio.isRadio(song.id)) com.rubengb.kalena.ui.components.MarqueeText(song.artistLine, MaterialTheme.typography.titleMedium, scheme.onSurfaceVariant, Modifier.fillMaxWidth())
        else com.rubengb.kalena.ui.components.PlayerArtistLine(song.artists, song.artistLine, MaterialTheme.typography.titleMedium, scheme.onSurfaceVariant, Modifier.fillMaxWidth())
    }
    }
}

/**
 * The seek bar: Material 3's wavy progress (`LinearWavyProgressIndicator`, its measures) with the
 * prototype's thumb, a 4 × 24 bar. The played part waves in primary while it plays (flat while
 * paused, near the start and the end, and with «Reducir movimiento»), 4 thick, 3 high and 40 long,
 * one wave a second; a gap of 6 each side of the thumb; the rest a flat line in secondary-container
 * ending in Material's stop dot. Dragging it seeks.
 *
 * Rubén's video of 11-nov, 16:44 (tablet): «se ve a 2 fps y con dientes de sierra, no se ve como la
 * oficial de Material 3». Measured on it: the bar changed once every 123 ms (8 a second) while the
 * screen went at 100; each edge of the wave was a saw. Before, everything was in the prototype's
 * units scaled to the width (on the tablet a thicker, taller line), the wave was straight pieces 2
 * long joined in points (a miter at every piece) and cut square by a clip before the thumb. Now in
 * dp, drawn in curves as Material's own, ending round; it asks the screen for its
 * full rate while it moves (Android lowers it for a small part of the screen that changes: the 8 a
 * second measured); and the place is [PlayerConnection.voicePosition], the same smooth clock as
 * the lyrics (the player's own jumps a little every few seconds).
 */
@Composable
internal fun Wave(state: PlayerUiState, modifier: Modifier) {
    val container = LocalAppContainer.current
    val scheme = MaterialTheme.colorScheme
    val reduceMotion = com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    var t by remember { mutableLongStateOf(0L) }
    var pos by remember { mutableLongStateOf(container.player.currentPositionNow()) }
    var amp by remember { mutableFloatStateOf(0f) }
    var seeking by remember { mutableStateOf<Float?>(null) }
    val playing = state.isPlaying
    val duration = state.durationMs.coerceAtLeast(1)
    LaunchedEffect(playing, duration, reduceMotion) {
        var last = 0L
        while (true) {
            // Paused and flat: nothing moves, no frames; the place read a few times a second (a tap seeks).
            if (!playing && amp == 0f) {
                pos = container.player.currentPositionNow()
                kotlinx.coroutines.delay(150)
                continue
            }
            withFrameNanos { n ->
                val ms = n / 1_000_000
                val dt = if (last == 0L) 16L else (ms - last).coerceIn(0L, 100L)
                last = ms
                pos = container.player.voicePosition(ms)
                val f = pos.toFloat() / duration
                // Material's amplitude: none near the ends; eased in and out (about 300 ms).
                val target = if (playing && !reduceMotion && f > 0.1f && f < 0.95f) 1f else 0f
                amp += (target - amp) * (1f - kotlin.math.exp(-dt / 100f))
                if (playing && !reduceMotion) t += dt
                if (!playing && amp < 0.001f) amp = 0f
            }
        }
    }
    val secondsShown = remember { androidx.compose.runtime.derivedStateOf { pos / 1000L } }
    Canvas(
        modifier
            // The screen at its full rate while the wave moves (see above).
            .then(if (playing) Modifier.preferredFrameRate(androidx.compose.ui.FrameRateCategory.High) else Modifier)
            .pointerInput(duration) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> seeking = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { seeking?.let { container.player.seekTo((it * duration).toLong()) }; seeking = null },
                    onDragCancel = { seeking = null },
                    onHorizontalDrag = { ch, _ -> ch.consume(); seeking = (ch.position.x / size.width).coerceIn(0f, 1f) },
                )
            }
            .pointerInput(duration) { detectTapGestures { o -> container.player.seekTo(((o.x / size.width).coerceIn(0f, 1f) * duration).toLong()) } }
            // In whole seconds: read every frame, it rebuilt the accessibility tree on every frame.
            .semantics { contentDescription = "Posición ${formatDuration(secondsShown.value * 1000L)} de ${formatDuration(duration)}" },
    ) {
        drawSeekWave(
            fraction = seeking ?: (pos.toFloat() / duration).coerceIn(0f, 1f),
            amplitude = amp,
            phase = t / 1000f,
            played = scheme.primary,
            rest = scheme.secondaryContainer,
        )
    }
}

/** Material 3's wavy indicator measures (dp). */
private const val WAVE_STROKE_DP = 4f
private const val WAVE_HEIGHT_DP = 3f
private const val WAVE_LENGTH_DP = 40f
private const val WAVE_GAP_DP = 6f
private const val WAVE_THUMB_W_DP = 4f
private const val WAVE_THUMB_H_DP = 24f
private const val WAVE_STOP_DP = 4f

/**
 * Draws the seek bar at [fraction] (see [Wave]); [amplitude] 0 (flat) … 1; [phase] in waves (one a
 * second). Also for the tests.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSeekWave(fraction: Float, amplitude: Float, phase: Float, played: Color, rest: Color) {
    val stroke = WAVE_STROKE_DP.dp.toPx()
    val half = stroke / 2f
    val mid = size.height / 2f
    val thumbW = WAVE_THUMB_W_DP.dp.toPx()
    val gap = WAVE_GAP_DP.dp.toPx()
    // The thumb never leaves the bar; the lines' round ends stay inside it.
    val x = (half + (size.width - 2f * half) * fraction.coerceIn(0f, 1f)).coerceIn(thumbW / 2f, size.width - thumbW / 2f)
    // The rest, up to Material's stop dot at the end.
    val restFrom = x + thumbW / 2f + gap + half
    val restTo = size.width - half
    if (restFrom < restTo) drawLine(rest, Offset(restFrom, mid), Offset(restTo, mid), strokeWidth = stroke, cap = StrokeCap.Round)
    val stop = WAVE_STOP_DP.dp.toPx()
    if (restTo - restFrom > stop) drawCircle(played, radius = stop / 2f, center = Offset(size.width - half, mid))
    // The played part: from the start to the gap before the thumb.
    val playedTo = x - thumbW / 2f - gap - half
    if (playedTo > half) {
        val a = WAVE_HEIGHT_DP.dp.toPx() * amplitude
        if (a < 0.1f) {
            drawLine(played, Offset(half, mid), Offset(playedTo, mid), strokeWidth = stroke, cap = StrokeCap.Round)
        } else {
            val length = WAVE_LENGTH_DP.dp.toPx()
            // The wave grows over its first half wave (no step at the start).
            fun y(px: Float): Float {
                val ramp = ((px - half) / (length / 2f)).coerceIn(0f, 1f)
                return mid + a * ramp * sin((2.0 * PI * (px / length - phase)).toFloat())
            }
            // Curves, as Material draws its wave (eight to a wave, each matching the sine's slope
            // at both ends): smooth at any width and light for the screen to draw (straight pieces
            // of 2 showed their corners on the tablet, and many tiny ones weigh on every frame).
            fun slope(px: Float): Float { val e = 0.5f; return (y(px + e) - y(px - e)) / (2f * e) }
            val path = Path()
            path.moveTo(half, y(half))
            val step = length / 8f
            var x0 = half
            while (x0 < playedTo) {
                val x1 = min(x0 + step, playedTo)
                val h = (x1 - x0) / 3f
                val y0 = y(x0); val y1 = y(x1)
                path.cubicTo(x0 + h, y0 + h * slope(x0), x1 - h, y1 - h * slope(x1), x1, y1)
                x0 = x1
            }
            drawPath(path, played, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
    val thumbH = WAVE_THUMB_H_DP.dp.toPx()
    drawRoundRect(played, topLeft = Offset(x - thumbW / 2f, mid - thumbH / 2f), size = androidx.compose.ui.geometry.Size(thumbW, thumbH), cornerRadius = androidx.compose.ui.geometry.CornerRadius(thumbW / 2f))
}

/** Position and length (label-m, tabular, at least 40 wide) with the quality badge between them. */
@Composable
internal fun Times(state: PlayerUiState, song: Song, file: FileAudioInfo?, onQuality: () -> Unit, times: Boolean = true, tech: Boolean = true) {
    val container = LocalAppContainer.current
    val scheme = MaterialTheme.colorScheme
    var pos by remember { mutableLongStateOf(container.player.currentPositionNow()) }
    LaunchedEffect(Unit) { while (true) { withFrameNanos { }; pos = container.player.currentPositionNow(); kotlinx.coroutines.delay(200) } }
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(500), fontFeatureSettings = "tnum")
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        if (times) Text(formatDuration(pos), style = style, color = scheme.onSurfaceVariant, modifier = Modifier.widthIn(min = 40.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            // Changing with the song as Apple Music's (Jorge's video, 8-dic).
            if (tech) com.rubengb.kalena.ui.components.QualitySwap(AudioQualityFormatter.tagText(file, state.delivery), file to state) { (f, st) -> QualityBadge(f, st, onQuality) }
        }
        if (times) Text(formatDuration(state.durationMs.takeIf { it > 0 } ?: song.durationMs), style = style, color = scheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 40.dp))
    }
}

/**
 * `.qbadge`: 26 high, 8 corners, outlined. Dolby Atmos and Hi-Res with their official logos
 * (Rubén, 3-nov), as Galaxy's tag: the Dolby Atmos logo alone; the Hi-Res Audio logo with the
 * resolution («24 Bit / 96 kHz»); other lossless files the prototype's «Lossless»; the rest, the
 * format.
 */
@Composable
internal fun QualityBadge(file: FileAudioInfo?, state: PlayerUiState, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tag = AudioQualityFormatter.tagText(file, state.delivery) ?: return
    val atmos = file?.spatial == SpatialFormat.DOLBY_ATMOS
    // 360 Reality Audio (Jorge, 8-dic): its rings and its name; transcoded, the AAC as the others.
    val r360 = tag == AudioQualityFormatter.REALITY_360
    val hiRes = !atmos && !r360 && AudioQualityFormatter.tagIsHiRes(file, state.delivery)
    val lossless = !atmos && !r360 && !hiRes && AudioQualityFormatter.tagChip(file, state.delivery) == null
    val label = when { atmos -> "Dolby Atmos"; r360 -> tag; hiRes -> tag; lossless -> "Lossless"; else -> tag }
    // 3.8.0 (Rubén, 17-dic: «estilo Material pero manteniendo los logos»): a tonal pill of Material
    // 3 Expressive, no outline, the logos and words in its colour, the words in Google Sans Flex
    // (no fixed-width digits); pressed, it squeezes and its corners tighten.
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val press = pressAmount(source)
    val ink = scheme.onSecondaryContainer
    Row(
        Modifier.padding(top = 2.dp).height(28.dp).squeeze(press, 0.94f).clip(RoundedCornerShape(14.dp - 6.dp * press)).background(scheme.secondaryContainer)
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), role = Role.Button, onClickLabel = "Calidad de audio", onClick = onClick).padding(start = if (atmos) 12.dp else 9.dp, end = 12.dp)
            .semantics { contentDescription = "Calidad: " + (if (hiRes) "Hi-Res Audio, " else "") + label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when {
            atmos -> androidx.compose.material3.Icon(
                androidx.compose.ui.res.painterResource(com.rubengb.kalena.R.drawable.ic_dolby_atmos), contentDescription = null, tint = ink,
                // Centred on its letters: the tail of the «y» hangs below them (as Galaxy's tag).
                modifier = Modifier.offset(y = 12.dp * (124f / 537f) / 2).height(12.dp).width(12.dp * (3778f / 537f)),
            )
            r360 -> androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.rubengb.kalena.R.drawable.ic_360_reality_audio), contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
            hiRes -> androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(com.rubengb.kalena.R.drawable.ic_hires_audio), contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
            lossless -> MSym("graphic_eq", size = 18.dp, tint = ink)
            else -> Unit
        }
        if (!atmos) Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(600)), color = ink, maxLines = 1)
    }
}

/**
 * The stations added (Ajustes → Radio), in a row under the radio player's buttons on a tablet
 * (3.3.0, Galaxy's `StationRow` in Material's look): round logos of 56, the one sounding ringed in
 * primary; one touch and it sounds. Not shown with fewer than two.
 */
@Composable
private fun MaterialStationStrip(state: PlayerUiState, modifier: Modifier = Modifier) {
    val container = LocalAppContainer.current
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    if (stations.size < 2) return
    val scheme = MaterialTheme.colorScheme
    val here = stations.indexOfFirst { Radio.PREFIX + it.uuid == state.current?.id }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(here) { if (here >= 0) list.animateScrollToItem((here - 1).coerceAtLeast(0)) }
    androidx.compose.foundation.lazy.LazyRow(
        state = list,
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        items(stations.size, key = { "strip" + stations[it].uuid }) { i ->
            val s = stations[i]
            val current = i == here
            Box(
                Modifier.size(64.dp).clip(CircleShape)
                    .border(2.dp, if (current) scheme.primary else Color.Transparent, CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Escuchar ${s.shownName}") { if (!current) container.player.playRadio(stations, i) }
                    .padding(4.dp)
                    .semantics { contentDescription = s.shownName + if (current) ", sonando" else "" },
            ) {
                Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (current) 1f else 0.75f }, size = ArtSize.SMALL, shape = CircleShape, placeholderIcon = androidx.compose.material.icons.Icons.Rounded.Radio, iconBehind = false)
            }
        }
    }
}


/**
 * The tablet's whole screen, beside the cover (3.3.5, Jorge, 23-nov: «como Galaxy»): «Letra» and
 * «Cola» on top, as Galaxy's (FullPlayer's SidePanel), in Material's look — the chosen one on a
 * secondary-container pill; the lyrics or the queue under them.
 */
@Composable
private fun MaterialSidePane(state: PlayerUiState, song: com.rubengb.kalena.domain.model.Song, lyrics: Boolean, modifier: Modifier) {
    var chosen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    // «Letra» off in Ajustes: only the queue, with no tabs (as Galaxy's QueuePanel).
    val tab = if (lyrics) chosen else 1
    val scheme = MaterialTheme.colorScheme
    Column(modifier) {
        // 3.8.5 (Rubén, 17-dic, the review): Material 3 Expressive's connected toggle buttons, each
        // with its symbol, the chosen one filled and shaped as the official group does.
        if (lyrics) Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.Center) {
            Row(Modifier.width(280.dp), horizontalArrangement = Arrangement.spacedBy(androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween)) {
                listOf("Letra" to "lyrics", "Cola" to "queue_music").forEachIndexed { i, (label, symbol) ->
                    val sel = tab == i
                    androidx.compose.material3.ToggleButton(
                        checked = sel,
                        onCheckedChange = { chosen = i },
                        shapes = if (i == 0) androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes() else androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        modifier = Modifier.weight(1f).semantics { role = Role.Tab },
                    ) {
                        MSym(symbol, tint = androidx.compose.material3.LocalContentColor.current, size = 18.dp)
                        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        Text(label)
                    }
                }
            }
        }
        if (tab == 0) MaterialLyricsPane(song, Modifier.weight(1f).fillMaxWidth())
        // Jorge, 11-dic («no me gusta, más similar al de móvil», chose «como el móvil»): the phone's
        // sheet in place — its colour (the rows on it no longer show as dark boxes), 28 corners and,
        // with no «Letra»/«Cola» tabs over it, its «Cola» title.
        else MaterialQueueSheet(
            state, onDismiss = {},
            inline = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainerLow).padding(horizontal = 20.dp, vertical = 20.dp),
            inlineTitle = !lyrics,
        )
    }
}

/** The mini's texts in the growing box are gone by this much of the way (3.5.1). */
private const val GHOST_GONE = 0.12f
/** The player's content comes in over the growing box between these (3.5.1). */
private const val PLAYER_IN_FROM = 0.08f
private const val PLAYER_IN_TO = 0.45f

/** How far the player closes while Android's back swipe is held (of the whole mini ⇄ full way). */
private const val BACK_PEEK = 0.22f
