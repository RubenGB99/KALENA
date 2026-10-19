package com.rubengb.kalena.ui.player

import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.unit.isSpecified
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import com.rubengb.kalena.ui.components.pressScale
import com.rubengb.kalena.ui.components.FavoriteIcon
import androidx.activity.compose.BackHandler
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.slideInVertically
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import com.rubengb.kalena.ui.theme.KalenaMotion
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.rubengb.kalena.ui.components.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Translate
import com.rubengb.kalena.data.settings.ArtworkMotion
import com.rubengb.kalena.data.settings.ArtworkShape
import com.rubengb.kalena.data.settings.LyricsPosition
import com.rubengb.kalena.data.settings.PlayerBackground
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.audio.OutputKind
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.ArtworkBackdrop
import com.rubengb.kalena.ui.components.SongActionsSheet
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.rememberFavoriteToggler
import com.rubengb.kalena.ui.navigation.rememberIsFavorite
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberArtworkColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PlayerPanel { NONE, LYRICS, QUEUE }

/**
 * Immersive "now playing" screen. Phone: artwork, or lyrics/queue in place of it. Tablet /
 * landscape: controls on one side and lyrics/queue always visible on the other.
 * Swipe down (or back) collapses it; swipe the artwork sideways to change track.
 */
@Composable
fun FullPlayer(
    onCollapse: () -> Unit,
    /** Tablet mode: switches to the player docked as a side panel. */
    onShowAsPanel: (() -> Unit)? = null,
    /** Tablet: this player is the side panel ([PlayerSidePanel]), the same as Móvil's player. */
    docked: DockedPanel? = null,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current
    if (docked == null) BackHandler(onBack = onCollapse)
    if (song == null) {
        LaunchedEffect(Unit) { onCollapse() }
        return
    }
    val colors = rememberArtworkColors(song.artwork)
    val look by container.settings.settings.collectAsStateWithLifecycle()
    var panel by rememberSaveable { mutableStateOf(PlayerPanel.NONE) }
    if (!look.showLyrics && panel == PlayerPanel.LYRICS) panel = PlayerPanel.NONE
    // Lyrics shown under the cover (kept while the next song's ones load).
    val previewLyrics = if (look.showLyrics) rememberPreviewLyrics(song) else null
    var showQuality by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val morph = LocalPlayerMorph.current

    var fileInfo by remember(song.id) { mutableStateOf<FileAudioInfo?>(null) }
    LaunchedEffect(song.id) {
        fileInfo = try {
            container.library.fileInfo(song.id)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }
    var showDevices by remember { mutableStateOf(false) }
    if (showQuality) QualitySheet(song, onDismiss = { showQuality = false })
    if (showDevices) DevicePickerSheet(onDismiss = { showDevices = false })
    var showTimer by remember { mutableStateOf(false) }
    if (showActions) SongActionsSheet(song, onDismiss = { showActions = false }, extraActions = sleepTimerActions { showTimer = true })
    if (showTimer) SleepTimerDialog(onDismiss = { showTimer = false })

    // Swipe down: the player shrinks back into the mini-player while the finger moves
    // (the panel, the travelling cover and the cross-fade all follow [PlayerMorph.progress]).
    // It only starts when the finger moves clearly up or down: sideways movements (even with
    // some vertical wobble) never move the player.
    // Docked: swiping down far enough closes the panel, as pulling it did before.
    val closeDistance = with(LocalDensity.current) { DOCKED_CLOSE_DRAG.toPx() }
    val dragModifier = if (docked != null) Modifier.pointerInput(Unit) {
        var pulled = 0f
        detectVerticalDragGestures(
            onDragStart = { pulled = 0f },
            onDragEnd = { if (pulled > closeDistance) onCollapse() },
            onVerticalDrag = { change, dy -> pulled += dy; change.consume() },
        )
    } else Modifier.pointerInput(Unit) {
        val velocity = VelocityTracker()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            velocity.resetTracking()
            velocity.addPointerInputChange(down)
            val start = awaitTouchSlopOrCancellation(down.id) { change, over ->
                if (kotlin.math.abs(over.y) > kotlin.math.abs(over.x)) change.consume()
            } ?: return@awaitEachGesture
            velocity.addPointerInputChange(start)
            morph.dragByNow(scope, start.positionChange().y)
            verticalDrag(start.id) { change ->
                velocity.addPointerInputChange(change)
                morph.dragByNow(scope, change.positionChange().y)
                change.consume()
            }
            val v = velocity.calculateVelocity().y
            val collapse = morph.progress.value < 0.8f || v > 1500f
            morph.settle(!collapse, -v / morph.travelPx)
        }
    }

    // How much of the texts and controls shows: the second half of the opening (full screen), or
    // the panel's own fade while it grows out of the mini-player (docked).
    val appear: () -> Float = docked?.contentAlpha ?: { ((morph.progress.value - 0.45f) / 0.55f).coerceIn(0f, 1f) }
    // «Estilo del reproductor» (Jorge's note of 14-oct): Galaxia puts the cover in its card on a dark
    // background of slowly moving glows of its colours (Móvil and Tablet; Coche keeps its own).
    val galaxy = look.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY &&
        look.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) != com.rubengb.kalena.data.settings.ScreenMode.CAR
    androidx.compose.runtime.CompositionLocalProvider(LocalGalaxyPlayer provides galaxy) {
    Box(modifier.fillMaxSize()) {
        // Docked on a tablet: exactly Móvil's player (Rubén, 15-oct), whatever the screen.
    val wide = docked == null && LocalLayoutClass.current == LayoutClass.EXPANDED
        // Changing the style with the player open fades from one background to the other.
        androidx.compose.animation.Crossfade(galaxy, animationSpec = tween(KalenaMotion.LONG), label = "playerStyle") { isGalaxy ->
            if (isGalaxy) {
                com.rubengb.kalena.ui.theme.GalaxyBackdrop(
                    colors.glows,
                    if (wide) com.rubengb.kalena.ui.theme.GalaxyLayout.TABLET else com.rubengb.kalena.ui.theme.GalaxyLayout.PHONE,
                    motion = !Sonora.visual.reduceMotion,
                )
            } else {
                when (look.playerBackground) {
                    PlayerBackground.BLURRED -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, blur = (16 + 64 * look.backgroundBlur).dp)
                    PlayerBackground.GRADIENT -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, showImage = false)
                    PlayerBackground.SOLID -> Box(Modifier.fillMaxSize().background(colors.dark))
                }
            }
        }
        // Móvil: a moving cover fills the whole player behind the controls (as in Apple Music,
        // Rubén's video of 12-oct); its square stays as an invisible place to tap and swipe. A
        // still cover keeps the usual player, as before 2.25.0 (Rubén, 13-oct, night).
        val portrait = docked != null || androidx.compose.ui.platform.LocalConfiguration.current.orientation !=
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        // Only in Móvil (Jorge's spec of 13-oct: Tablet and Coche keep their own players).
        val phoneMode = docked != null || look.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
            com.rubengb.kalena.data.settings.ScreenMode.MOBILE
        // The album's vertical animated cover (a tall «Fondo» in Jellyfin), if it has one, goes
        // there instead of the square one (Rubén, 13-oct).
        val tall = if (!galaxy && phoneMode && !wide && portrait) com.rubengb.kalena.ui.components.rememberTallCover(song.albumId) else null
        val tallMoving = com.rubengb.kalena.ui.components.rememberAnimatedCoverUrl(tall) != null
        // Asked always (not only with the panel closed): asked only then, the answer was forgotten
        // with the lyrics open and the small cover flashed back for a moment on closing them.
        val moving = com.rubengb.kalena.ui.components.rememberAnimatedCoverUrl(song.artwork) != null
        // A still cover in Móvil: behind it, as in Apple Music, the same background as the lyrics
        // (Rubén, 15-oct): the cover itself very blurred, its colours moving slowly.
        val stillCover = !galaxy && phoneMode && !wide && portrait && song.artwork != null && !moving && !tallMoving
        // Tablet, full screen: the same moving background behind its cover (Rubén, 15-oct).
        val tabletFull = !galaxy && docked == null && look.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
            com.rubengb.kalena.data.settings.ScreenMode.TABLET && song.artwork != null
        // The lyrics screen as in Apple Music: the cover itself, blurred, alive and drifting.
        androidx.compose.animation.AnimatedVisibility(
            visible = !galaxy && (panel == PlayerPanel.LYRICS || stillCover || tabletFull) && look.playerBackground == PlayerBackground.BLURRED && Sonora.visual.dynamicBackground,
            enter = fadeIn(KalenaMotion.enter(KalenaMotion.LONG)),
            exit = fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)),
            label = "lyricsBackdrop",
        ) {
            LyricsBackdrop(song.artwork, colors, motion = !Sonora.visual.reduceMotion, speed = if (stillCover || tabletFull) PLAYER_SPEED else 1f)
        }
        val fullCover = !galaxy && phoneMode && !wide && portrait && panel == PlayerPanel.NONE && song.artwork != null && (moving || tallMoving)
        androidx.compose.animation.AnimatedVisibility(
            visible = fullCover,
            enter = fadeIn(KalenaMotion.enter(KalenaMotion.LONG)),
            exit = fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)),
            label = "fullCover",
        ) {
            // Under it, the colour of the cover's own lower edge, continuing it downwards (Apple
            // Music: blue under a blue floor, near black under dark grass, pink under pink).
            FullScreenCover(
                if (tallMoving) tall!! else song.artwork!!,
                tall = tallMoving,
                fallback = colors.dark,
                modifier = Modifier.graphicsLayer { alpha = if (docked != null) 1f else appear() },
            )
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                // Texts and controls appear in the second half of the opening (and leave first when closing).
                .graphicsLayer { alpha = appear() }
                .then(if (docked != null) Modifier else Modifier.statusBarsPadding())
                .navigationBarsPadding()
        ) {
            val landscape = maxWidth > maxHeight && maxWidth >= 600.dp
            if (wide || landscape) {
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
                    val controls: @Composable (Modifier) -> Unit = { m ->
                        Column(m.fillMaxSize().then(dragModifier), horizontalAlignment = Alignment.CenterHorizontally) {
                            TopBar(state, onCollapse, onMore = { showActions = true }, onToggleView = onShowAsPanel, toPanel = true)
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                // Fit the square cover inside the free space, leaving air around it.
                                val side = minOf(maxWidth * 0.78f, maxHeight * 0.9f, 420.dp) * look.artworkSize.factor
                                ArtworkView(song, state.isPlaying, Modifier.size(side), animate = !tabletFull)
                            }
                            NowPlayingInfo(state, song, fileInfo, onQuality = { showQuality = true })
                            Spacer(Modifier.height(8.dp))
                            BottomActions(panel = PlayerPanel.NONE, onPanel = {}, onQuality = { showDevices = true }, showPanelToggles = false)
                        }
                    }
                    val side: @Composable (Modifier) -> Unit = { m -> SidePanel(state, song, m.fillMaxSize(), look.showLyrics) }
                    if (look.lyricsPosition == LyricsPosition.LEFT) {
                        side(Modifier.weight(1f))
                        Spacer(Modifier.width(24.dp))
                        controls(Modifier.weight(1f))
                    } else {
                        controls(Modifier.weight(1f))
                        Spacer(Modifier.width(24.dp))
                        side(Modifier.weight(1f))
                    }
                }
            } else {
                // Lyrics screen: the playback controls step aside so the lyrics get the whole
                // screen (swiping up, or 1.5 s without touching the screen) and come back when
                // swiping down.
                val lyricsImmersive = panel == PlayerPanel.LYRICS && previewLyrics?.first == song.id
                var controlsHidden by remember { mutableStateOf(false) }
                var touching by remember { mutableStateOf(false) }
                var lastTouch by remember { mutableIntStateOf(0) }
                LaunchedEffect(lyricsImmersive) { if (!lyricsImmersive) controlsHidden = false }
                LaunchedEffect(lyricsImmersive, controlsHidden, touching, lastTouch) {
                    if (lyricsImmersive && !controlsHidden && !touching) {
                        delay(1_500)
                        controlsHidden = true
                    }
                }
                val swipeThreshold = with(LocalDensity.current) { 24.dp.toPx() }
                val watchTouches = if (!lyricsImmersive) Modifier else Modifier.pointerInput(Unit) {
                    // Only watches the gestures (nothing is consumed): the lyrics still scroll.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        touching = true
                        try {
                            var decided = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                val dy = change.position.y - down.position.y
                                if (!decided && kotlin.math.abs(dy) > swipeThreshold) {
                                    decided = true
                                    controlsHidden = dy < 0
                                }
                                if (!change.pressed) break
                            }
                        } finally {
                            touching = false
                            lastTouch++
                        }
                    }
                }
                val showControls = !(lyricsImmersive && controlsHidden)
                // The cover over the whole player (Jorge's note of 13-oct, as Apple Music): the
                // title starts right where the cover stops being sharp, the progress just under
                // it, the controls centred between the times and the row at the bottom.
                val spread = fullCover && panel == PlayerPanel.NONE
                val density = LocalDensity.current
                var topBarPx by remember { mutableIntStateOf(0) }
                // On a short screen or with big system text the controls might not fit under a
                // title at 60 %: then the title goes up, a step at a time, until the gaps around
                // the controls are at least [MIN_CONTROLS_GAP] (measured, never guessed).
                var lift by remember(constraints.maxHeight, density.fontScale) { mutableIntStateOf(0) }
                val minGap = with(density) { MIN_CONTROLS_GAP.roundToPx() }
                val onGaps: (Int) -> Unit = { gaps -> if (gaps < minGap) lift += with(density) { LIFT_STEP.roundToPx() } }
                val titleSpace = with(density) {
                    // Docked: the panel sits under the status bar, which is not part of it.
                    val statusTop = if (docked != null) 0 else WindowInsets.statusBars.getTop(density)
                    val fullHeight = constraints.maxHeight + statusTop + WindowInsets.navigationBars.getBottom(density)
                    (fullHeight * TITLE_AT - statusTop - topBarPx - lift).coerceAtLeast(0f).toDp()
                }
                // Galaxy (Jorge's note of 16-oct, G2): more air between the cover, the title, the bar,
                // the controls and the bottom row, in proportion to the screen's height (on a short
                // phone the cover gives way first, so everything still fits).
                val gap = if (galaxy && !spread) maxHeight * GALAXY_GAP else 0.dp
                androidx.compose.runtime.CompositionLocalProvider(LocalPlayerGap provides gap) {
                Column(Modifier.fillMaxSize().then(watchTouches).padding(horizontal = 24.dp)) {
                    // With the lyrics open, no top bar: the header above the lyrics has what it needs
                    // (as in Apple Music); swiping down still closes the player.
                    androidx.compose.animation.AnimatedVisibility(
                        visible = panel != PlayerPanel.LYRICS,
                        enter = expandVertically(KalenaMotion.enter(), expandFrom = Alignment.Top) + fadeIn(KalenaMotion.enter()),
                        exit = shrinkVertically(KalenaMotion.exit(), shrinkTowards = Alignment.Top) + fadeOut(KalenaMotion.exit()),
                        label = "topBar",
                        modifier = Modifier.onSizeChanged { topBarPx = it.height },
                    ) {
                        if (docked != null) {
                            TopBar(state, onCollapse, onMore = { showActions = true }, onToggleView = docked.onFullScreen, toPanel = false)
                        } else {
                            TopBar(state, onCollapse, onMore = { showActions = true }, modifier = dragModifier)
                        }
                    }
                    AnimatedContent(
                        targetState = panel,
                        // No clipping, so the lyrics can run down to the bottom edge of the screen.
                        transitionSpec = { (fadeIn() togetherWith fadeOut()).using(androidx.compose.animation.SizeTransform(clip = false)) },
                        modifier = (if (spread) Modifier.height(titleSpace) else Modifier.weight(1f)).fillMaxWidth(),
                        label = "panel",
                    ) { current ->
                        when (current) {
                            PlayerPanel.NONE -> BoxWithConstraints(Modifier.fillMaxSize().then(dragModifier)) {
                                // The cover always keeps its full size. With lyrics it moves up to
                                // the top of its area and the preview uses the free space that was
                                // left between the cover and the title; without lyrics the cover
                                // stays centred as always. The change is animated.
                                // Galaxy: no lyrics line under the cover (Jorge's note of 16-oct, G1);
                                // the lyrics stay in their button.
                                val withPreview by animateFloatAsState(
                                    if (previewLyrics != null && !galaxy) 1f else 0f,
                                    com.rubengb.kalena.ui.theme.KalenaMotion.change(com.rubengb.kalena.ui.theme.KalenaMotion.LONG),
                                    label = "previewSlot",
                                )
                                // Same size as always (area minus its 12 dp margins); with lyrics the
                                // margins give their room to the preview instead.
                                val margin = 12.dp
                                // Room for exactly two lines of the preview (its text style + padding):
                                // one line does not shrink it, two never push the title.
                                val previewStyle = MaterialTheme.typography.titleMedium
                                val previewSlot = with(LocalDensity.current) {
                                    val line = if (previewStyle.lineHeight.isSpecified) previewStyle.lineHeight.toDp() else (previewStyle.fontSize * 1.3f).toDp()
                                    line * 2 + 8.dp
                                }
                                // Full size whenever it fits; only on very short screens it leaves the
                                // lyrics line its room.
                                val side = minOf(maxWidth, (maxHeight - margin * 2 - (previewSlot + 14.dp) * withPreview).coerceAtLeast(0.dp), 460.dp) * look.artworkSize.factor
                                // Cover and lyrics line form one compact block, centred in the free
                                // space (no big empty gaps between the cover, the line and the title).
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(vertical = margin),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Spacer(Modifier.weight(1f))
                                    ArtworkView(song, state.isPlaying, Modifier.size(side), hidden = fullCover, animate = !tabletFull)
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .padding(top = 14.dp * withPreview)
                                            .height(previewSlot * withPreview)
                                            .graphicsLayer { alpha = withPreview },
                                        contentAlignment = Alignment.TopCenter,
                                    ) {
                                        val p = previewLyrics
                                        // Nothing from the previous song while the new lyrics load. The
                                        // two lines may use the area's margins if the gap is tight.
                                        if (p != null && p.first == song.id && !fullCover && !galaxy) {
                                            LyricsPreview(
                                                p.second,
                                                onOpen = { panel = PlayerPanel.LYRICS },
                                                modifier = Modifier.wrapContentHeight(unbounded = true),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            PlayerPanel.LYRICS -> Column {
                                MiniHeader(song, modifier = dragModifier.padding(top = 8.dp), onMore = { showActions = true })
                                LyricsPanel(
                                    song,
                                    Modifier.weight(1f).extendLyricsBelow(
                                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                                    ),
                                )
                            }
                            PlayerPanel.QUEUE -> Column {
                                MiniHeader(song)
                                QueuePanel(state, Modifier.weight(1f))
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showControls,
                        enter = expandVertically(KalenaMotion.enter(KalenaMotion.LONG), expandFrom = Alignment.Top) + fadeIn(KalenaMotion.enter(KalenaMotion.LONG)),
                        exit = shrinkVertically(KalenaMotion.exit(KalenaMotion.MEDIUM), shrinkTowards = Alignment.Top) + fadeOut(KalenaMotion.exit(KalenaMotion.SHORT)),
                        label = "playbackControls",
                        modifier = if (spread) Modifier.weight(1f) else Modifier,
                    ) {
                        Column(if (spread) Modifier.fillMaxSize() else Modifier) {
                            if (spread) {
                                NowPlayingInfo(state, song, fileInfo, onQuality = { showQuality = true }, spread = true, onGaps = onGaps, modifier = Modifier.weight(1f))
                            } else if (panel == PlayerPanel.NONE) {
                                NowPlayingInfo(state, song, fileInfo, onQuality = { showQuality = true })
                            } else {
                                PlaybackBlock(state, song, fileInfo, onQuality = { showQuality = true })
                            }
                            BottomActions(
                                panel = panel,
                                onPanel = { panel = if (panel == it) PlayerPanel.NONE else it },
                                onQuality = { showDevices = true },
                                // Docked on a tablet: no queue in the panel (Rubén, 15-oct).
                                showQueue = docked == null,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
                }
            }
        }
    }
    }
}

/** Galaxy: the extra room between the player's parts (G2), 0 elsewhere. */
internal val LocalPlayerGap = androidx.compose.runtime.staticCompositionLocalOf { 0.dp }

/** Galaxy: each extra gap, as a share of the player's height (about 25 dp on a 844 dp phone). */
private const val GALAXY_GAP = 0.03f

/** Galaxy's player (Jorge's note of 16-oct): what only it has (the bar with waves…) reads this. */
internal val LocalGalaxyPlayer = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * The cover over the whole player, Móvil (Jorge's note of 13-oct, evening, after Samsung Music):
 * one composition in two layers, nothing else.
 * 1. The ambient background: the same cover enlarged to fill the screen, blurred and darkened
 *    just enough for the title and the controls ([com.rubengb.kalena.ui.theme.rememberCoverBackdrop]),
 *    so under them are the cover's own colours, never one fixed colour.
 * 2. The cover, sharp and with its own colours, across the whole width at the top (zoomed only
 *    enough to reach half the screen), fading out over its lower part with a wide, soft
 *    transparency gradient into the ambient background: no band, cut or edge.
 * With the album's vertical cover ([tall]) it is that one, across the whole width, fading as in
 * Apple Music's screens. No card or panel. On a new song (or a moving cover's next frame) the ambient background and its
 * darkening fade from the old to the new; the work is done on a tiny copy, kept per cover.
 */
@Composable
private fun FullScreenCover(ref: com.rubengb.kalena.domain.model.ArtworkRef, tall: Boolean, fallback: Color, modifier: Modifier = Modifier) {
    var moving by remember(ref) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    val movingUrl = com.rubengb.kalena.ui.components.rememberAnimatedCoverUrl(ref)
    val backdrop by com.rubengb.kalena.ui.theme.rememberCoverBackdrop(
        ref,
        animatedUrl = movingUrl,
        startedWith = moving,
        stillOnly = Sonora.visual.reduceMotion,
        everyMs = if (tall) com.rubengb.kalena.ui.theme.TALL_FRAME_EVERY_MS else com.rubengb.kalena.ui.theme.FRAME_EVERY_MS,
    )
    val dim by androidx.compose.animation.core.animateFloatAsState(backdrop?.dim ?: 0.5f, tween(600), label = "ambientDim")
    var previous by remember { mutableStateOf<com.rubengb.kalena.ui.theme.CoverBackdrop?>(null) }
    var current by remember { mutableStateOf<com.rubengb.kalena.ui.theme.CoverBackdrop?>(null) }
    val mix = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(backdrop) {
        val next = backdrop
        if (next == null || next === current) return@LaunchedEffect
        previous = current
        current = next
        mix.snapTo(0f)
        // A vertical cover's colours follow its frames almost at once (Apple's flash with them).
        mix.animateTo(1f, tween(if (tall) TALL_CROSSFADE_MS else 600))
    }
    val aspect = backdrop?.aspect ?: 1f
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().drawBehind { drawRect(fallback) }) {
        val coverWidth = maxOf(maxWidth, maxHeight * SHARP_MIN / aspect)
        val coverHeight = coverWidth * aspect
        // 1. Ambient: the cover filling the screen (cut at the sides), blurred, then darkened.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    fun fill(image: androidx.compose.ui.graphics.ImageBitmap, alpha: Float) {
                        val scale = maxOf(size.width / image.width, size.height / image.height)
                        val w = (image.width * scale).toInt() + 1
                        val h = (image.height * scale).toInt() + 1
                        val at = androidx.compose.ui.unit.IntOffset(((size.width - w) / 2f).toInt(), ((size.height - h) / 2f).toInt())
                        // Smooth scaling of a tiny picture: soft patches of colour, no blocks.
                        drawImage(image, dstOffset = at, dstSize = androidx.compose.ui.unit.IntSize(w, h), alpha = alpha, filterQuality = androidx.compose.ui.graphics.FilterQuality.High)
                    }
                    if (tall) {
                        // A vertical cover, as Apple Music (Rubén's recordings of 14-oct): right
                        // under it each part of its bottom edge continues down, very blurred, and
                        // blends into one colour by [TALL_STRIP_TO] of the screen, flat below;
                        // all of it following the animation.
                        val from = previous?.edge ?: current?.edge ?: fallback
                        val to = current?.edge ?: fallback
                        drawRect(androidx.compose.ui.graphics.lerp(from, to, mix.value))
                        // From where the cover starts fading (the same place as in layer 2).
                        val fadeEnd = minOf(coverHeight.toPx(), size.height * TALL_FADE_TO)
                        val top = minOf(size.height * TALL_SHARP_TO, fadeEnd - size.height * TALL_FADE_MIN).coerceAtLeast(0f)
                        val bottom = size.height * TALL_STRIP_TO
                        if (bottom > top) {
                            fun strip(image: androidx.compose.ui.graphics.ImageBitmap, alpha: Float) = drawImage(
                                image,
                                dstOffset = androidx.compose.ui.unit.IntOffset(0, top.toInt()),
                                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt() + 1, (bottom - top).toInt() + 1),
                                alpha = alpha,
                                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                            )
                            previous?.takeIf { mix.value < 1f }?.let { strip(it.strip, 1f) }
                            current?.let { strip(it.strip, mix.value) }
                        }
                        return@drawBehind
                    }
                    previous?.takeIf { mix.value < 1f }?.let { fill(it.ambient, 1f) }
                    current?.let { fill(it.ambient, mix.value) }
                    drawRect(Color.Black.copy(alpha = dim))
                },
        )
        // 2. The cover, sharp, fading into the ambient background over its lower part.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val end = coverHeight.toPx()
                    // A vertical cover fades as Apple Music's (measured on its screens): whole down
                    // to half the screen, gone by three quarters or by its own bottom edge (Apple's
                    // own are 3:4, which on a phone end at about 62 %), into the blurred background.
                    val to = if (tall) minOf(end, size.height * TALL_FADE_TO) else end
                    val from = if (tall) minOf(size.height * TALL_SHARP_TO, to - size.height * TALL_FADE_MIN).coerceAtLeast(0f) else end * FADE_FROM
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(*smoothStops(Color.Black, Color.Transparent), startY = from, endY = to),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                    drawTopShade(size.height)
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            com.rubengb.kalena.ui.components.Artwork(
                ref,
                contentDescription = null,
                modifier = Modifier.wrapContentWidth(unbounded = true).requiredSize(coverWidth, coverHeight),
                size = com.rubengb.kalena.ui.components.ArtSize.XL,
                shape = androidx.compose.ui.graphics.RectangleShape,
                transparentPlaceholder = true,
                animate = true,
                onAnimated = { moving = it },
            )
        }
    }
}

/** A gradient from [from] to [to] that starts and ends gently (ease-in-out), as colour stops. */
private fun smoothStops(from: Color, to: Color): Array<Pair<Float, Color>> = Array(SMOOTH_STEPS + 1) { i ->
    val f = i.toFloat() / SMOOTH_STEPS
    f to androidx.compose.ui.graphics.lerp(from, to, f * f * (3f - 2f * f))
}

/**
 * Under «Reproduciendo desde», the arrow and «…»: a very soft black from the top (35 %) to
 * nothing at 15 % of the screen [h], with no edge, so they read on any cover.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTopShade(h: Float) {
    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(*smoothStops(Color.Black.copy(alpha = 0.35f), Color.Transparent), startY = 0f, endY = h * 0.15f))
}

/** The sharp cover reaches at least this share of the screen down (zoomed just enough if needed). */
private const val SHARP_MIN = 0.5f
/** The sharp cover is whole down to this share of its height, then fades out to its bottom edge. */
private const val FADE_FROM = 0.55f
/** Docked on a tablet: how far down a swipe closes the panel. */
private val DOCKED_CLOSE_DRAG = 96.dp
/** Tablet's top bar: half a button, how far its title is moved left to sit in the middle. */
private val TITLE_SHIFT = 24.dp
/** A vertical cover: whole down to this share of the screen, gone by [TALL_FADE_TO] (or its own bottom edge). */
private const val TALL_SHARP_TO = 0.5f
private const val TALL_FADE_TO = 0.75f
/** Under a vertical cover, its edge's colours have blended into one by this share of the screen. */
private const val TALL_STRIP_TO = 0.8f
/** A vertical cover's colours change from frame to frame in this long. */
private const val TALL_CROSSFADE_MS = 120
/** The shortest fade of a vertical cover (one ending soon after the middle starts fading a bit earlier). */
private const val TALL_FADE_MIN = 0.12f
/** Where the title starts: on the ambient background, at 60 % of the screen. */
private const val TITLE_AT = 0.60f
/** The least room above and below the controls before the title goes up, and by how much at a time. */
private val MIN_CONTROLS_GAP = 12.dp
private val LIFT_STEP = 16.dp
private const val SMOOTH_STEPS = 12

@Composable
private fun TopBar(
    state: PlayerUiState,
    onCollapse: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    /** Tablet: switch between the full-screen player and the side panel. */
    onToggleView: (() -> Unit)? = null,
    toPanel: Boolean = true,
) {
    val navigator = LocalNavigator.current
    val ctx = state.currentContext
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCollapse) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimizar reproductor", tint = Color.White, modifier = Modifier.size(32.dp))
        }
        if (onToggleView != null) {
            val toggleSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            // Above the title, which may reach under it (see below): a tap here is always the button's.
            androidx.compose.material3.IconButton(onClick = onToggleView, modifier = Modifier.zIndex(1f).pressScale(toggleSource), interactionSource = toggleSource) {
                Icon(
                    if (toPanel) Icons.Rounded.ViewSidebar else Icons.Rounded.OpenInFull,
                    contentDescription = if (toPanel) "Ver como panel lateral" else "Ver a pantalla completa",
                    tint = Color.White,
                    modifier = Modifier.size(if (toPanel) 24.dp else 22.dp),
                )
            }
        }
        // Tablet: two buttons on the left and one on the right. The title keeps all the room
        // between them and is moved half a button to the left, so it sits in the middle (Rubén,
        // 15-oct); the label on one line, a long name ending in «…» clear of the buttons.
        Column(
            Modifier
                .weight(1f)
                .then(if (onToggleView != null) Modifier.offset(x = -TITLE_SHIFT) else Modifier)
                .clickable(enabled = ctx?.id != null, role = Role.Button) {
                    val id = ctx?.id ?: return@clickable
                    // The docked side panel stays open while the page opens next to it.
                    if (onToggleView == null || toPanel) onCollapse()
                    when (ctx.type) {
                        ContextType.ALBUM -> navigator.openAlbum(id)
                        ContextType.ARTIST -> navigator.openArtist(id)
                        ContextType.PLAYLIST -> navigator.openPlaylist(id)
                        ContextType.SONG, ContextType.MIX -> navigator.openSong(id)
                        else -> Unit
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("REPRODUCIENDO DESDE", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f), maxLines = 1, softWrap = false)
            Text(
                ctx?.title ?: contextLabel(ctx?.type),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onToggleView != null) Modifier.padding(horizontal = TITLE_SHIFT) else Modifier,
            )
        }
        IconButton(onClick = onMore) {
            Icon(Icons.Rounded.MoreHoriz, contentDescription = "Más opciones", tint = Color.White)
        }
    }
}

private fun contextLabel(type: ContextType?): String = when (type) {
    ContextType.LIBRARY -> "Tu biblioteca"
    ContextType.FAVORITES -> "Favoritos"
    ContextType.SEARCH -> "Búsqueda"
    ContextType.MIX -> "Mezcla"
    else -> "Cola de reproducción"
}

@Composable
private fun ArtworkView(
    song: Song,
    isPlaying: Boolean,
    modifier: Modifier,
    /** The cover fills the player behind (an animated one): this square stays only to tap and swipe. */
    hidden: Boolean = false,
    /** Moving covers move; the tablet's full-screen player shows them still, as always (Rubén, 15-oct). */
    animate: Boolean = true,
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val look by container.settings.settings.collectAsStateWithLifecycle()
    val reduceMotion = Sonora.visual.reduceMotion
    val pulse = look.artworkMotion == ArtworkMotion.PULSE
    val scale by animateFloatAsState(if (isPlaying || reduceMotion || !pulse) 1f else 0.86f, spring(dampingRatio = 0.7f), label = "artScale")
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(isPlaying, look.artworkMotion, reduceMotion) {
        if (look.artworkMotion != ArtworkMotion.SPIN || reduceMotion) {
            rotation.snapTo(0f)
            return@LaunchedEffect
        }
        while (isPlaying) {
            rotation.snapTo(rotation.value % 360f)
            rotation.animateTo(rotation.value + 360f, tween(9_000, easing = LinearEasing))
        }
    }
    val shape = when (look.artworkShape) {
        ArtworkShape.SQUARE -> RoundedCornerShape(4.dp)
        ArtworkShape.ROUNDED -> KalenaShapes.art
        ArtworkShape.CIRCLE -> CircleShape
    }
    val swipe = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val gestures = Modifier
        .clickable(role = Role.Button, onClickLabel = "Ir al álbum") {
            song.albumId?.let { navigator.openAlbum(it) } ?: navigator.openSong(song.id)
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    when {
                        swipe.value < -120f -> container.player.next()
                        swipe.value > 120f -> container.player.previous()
                    }
                    scope.launch { swipe.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
                },
                onDragCancel = { scope.launch { swipe.animateTo(0f, spring()) } },
                onHorizontalDrag = { change, dx ->
                    change.consume()
                    scope.launch { swipe.snapTo((swipe.value + dx).coerceIn(-300f, 300f)) }
                },
            )
        }
    // Horizontal drag: the cover follows the finger and fades a little. While the player is
    // opening/closing the travelling copy drawn by the morph stands in for it.
    val morph = LocalPlayerMorph.current
    val docked = LocalDockedPanel.current
    val swipeLayer = Modifier.graphicsLayer {
        translationX = swipe.value
        // Docked: hidden while the full player opens or closes, or while the cover travels to it.
        val away = if (docked != null) morph.progress.value > 0f || docked.coverHidden() else morph.progress.value < 1f
        alpha = if (hidden || away) 0f else 1f - (kotlin.math.abs(swipe.value) / 900f)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val vinyl = look.artworkMotion == ArtworkMotion.SPIN
    // The travelling copy mirrors the live scale and turn of this cover.
    androidx.compose.runtime.SideEffect {
        if (docked != null) return@SideEffect
        morph.fullArtFades = hidden
        morph.fullArtScale = if (vinyl) 1f else scale
        morph.vinylRotation = { rotation.value }
    }
    val report = Modifier.onGloballyPositioned { c ->
        val r = c.rectInRoot()
        val corner = when {
            vinyl || look.artworkShape == ArtworkShape.CIRCLE -> r.width / 2f
            look.artworkShape == ArtworkShape.SQUARE -> with(density) { 4.dp.toPx() }
            else -> minOf(r.width * 0.12f, with(density) { 28.dp.toPx() })
        }
        val shadow = if (!look.artworkShadow) 0f else with(density) { (if (vinyl) 28.dp else 32.dp).toPx() }
        if (docked != null) {
            // The cover the mini-player's travels to and from when the panel opens.
            morph.panelArt = r
            morph.panelArtCornerPx = corner
        } else {
            morph.fullArt = FullArtTarget(r, corner, vinyl, shadow)
        }
    }
    if (look.artworkMotion == ArtworkMotion.SPIN) {
        // Vinyl mode: the record turns while playing, stops on pause and resumes where it was.
        val tint = rememberArtworkColors(song.artwork).dominant
        VinylRecord(
            artwork = song.artwork,
            tint = tint,
            rotation = { rotation.value },
            shadow = look.artworkShadow,
            modifier = modifier
                .aspectRatio(1f)
                .then(report)
                .then(swipeLayer)
                .semantics { contentDescription = "Disco de ${song.album ?: song.title}. Pulsa para ir al álbum; desliza para cambiar de canción" }
                .then(gestures),
        )
        return
    }
    Box(
        modifier
            .aspectRatio(1f)
            .then(report)
            .scale(scale)
            .then(swipeLayer)
            .then(if (look.artworkShadow) Modifier.shadow(32.dp, shape) else Modifier)
            .clip(shape)
            .semantics { contentDescription = "Portada de ${song.album ?: song.title}. Pulsa para ir al álbum; desliza para cambiar de canción" }
            .then(gestures),
    ) {
        // The new cover dissolves over the previous one instead of popping in.
        Crossfade(targetState = song.artwork, animationSpec = KalenaMotion.change(KalenaMotion.LONG), label = "cover") { ref ->
            Artwork(ref = ref, contentDescription = null, size = ArtSize.XL, shape = shape, modifier = Modifier.fillMaxSize(), animate = animate)
        }
    }
}

@Composable
private fun MiniHeader(song: Song, modifier: Modifier = Modifier, onMore: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val morph = LocalPlayerMorph.current
        val docked = LocalDockedPanel.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        Artwork(
            song.artwork,
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .onGloballyPositioned { c ->
                    if (docked != null) return@onGloballyPositioned
                    morph.fullArtScale = 1f
                    morph.fullArtFades = false
                    morph.fullArt = FullArtTarget(c.rectInRoot(), with(density) { 8.dp.toPx() }, vinyl = false)
                }
                .graphicsLayer { alpha = if (docked == null && morph.progress.value < 1f) 0f else 1f },
            size = ArtSize.SMALL,
            shape = KalenaShapes.art,
        )
        Spacer(Modifier.width(12.dp))
        var showGoTo by remember { mutableStateOf(false) }
        if (showGoTo) GoToSheet(song, onDismiss = { showGoTo = false })
        Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Ir al artista o al álbum") { showGoTo = true }) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // Over the lyrics (as in Apple Music): favourite and the player's options, in round buttons.
        if (onMore != null) {
            // «Traducir letras» in the place of the heart (Rubén, 16-oct): the Spanish under each line.
            val translator = LocalAppContainer.current.translator
            val translating by translator.enabled.collectAsStateWithLifecycle()
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(if (translating) Color.White else Color.White.copy(alpha = 0.18f))
                    .clickable(role = Role.Button, onClickLabel = if (translating) "Quitar la traducción" else "Traducir la letra") { translator.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Translate,
                    contentDescription = if (translating) "Traducción activada" else "Traducir",
                    tint = if (translating) Color.Black else Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                    .clickable(role = Role.Button, onClickLabel = "Más opciones", onClick = onMore),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Title, artist/album links, favourite, seek bar, quality indicator and transport controls. */
@Composable
private fun NowPlayingInfo(
    state: PlayerUiState,
    song: Song,
    file: FileAudioInfo?,
    onQuality: () -> Unit,
    /** The cover over the whole player: the title at the top, the controls centred below (13-oct). */
    spread: Boolean = false,
    /** Spread: the room left around the controls, in pixels, each time it is laid out. */
    onGaps: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    val isFavorite = rememberIsFavorite(song.id, song.isFavorite)
    val toggleFavorite = rememberFavoriteToggler()
    val showFavorite = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.showFavoriteButton && Sonora.visual.favorites
    // The title opens «Ir al artista» / «Ir al álbum» (as in Apple Music).
    var showGoTo by remember { mutableStateOf(false) }
    if (showGoTo) GoToSheet(song, onDismiss = { showGoTo = false })
    Column(modifier.fillMaxWidth().padding(top = if (spread) 0.dp else 16.dp + LocalPlayerGap.current)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Only title and artists; the change of song slides the new text in softly.
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = {
                    (fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 60)) + slideInVertically(KalenaMotion.enter()) { it / 3 }) togetherWith
                        fadeOut(KalenaMotion.exit(140))
                },
                modifier = Modifier.weight(1f),
                label = "nowPlayingText",
            ) { s ->
                Column {
                    Text(
                        s.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .basicMarquee()
                            .clickable(role = Role.Button, onClickLabel = "Ir al artista o al álbum") { showGoTo = true },
                    )
                    // Each artist's name opens their own page (as in Spotify).
                    com.rubengb.kalena.ui.components.ArtistLinksText(
                        artists = s.artists,
                        fallback = s.artistLine,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.75f),
                        onArtist = { navigator.openArtist(it) },
                    )
                }
            }
            val favSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            if (showFavorite) androidx.compose.material3.IconButton(
                onClick = { toggleFavorite(song.id, isFavorite) },
                modifier = Modifier.pressScale(favSource),
                interactionSource = favSource,
            ) {
                FavoriteIcon(
                    isFavorite = isFavorite,
                    contentDescription = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos",
                    tint = Color.White,
                    activeTint = Sonora.colors.accent,
                )
            }
        }
        PlaybackBlock(state, song, file, onQuality, spread, onGaps, if (spread) Modifier.weight(1f) else Modifier)
    }
}

@Composable
private fun PlaybackBlock(
    state: PlayerUiState,
    song: Song,
    file: FileAudioInfo?,
    onQuality: () -> Unit,
    spread: Boolean = false,
    onGaps: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    var above by remember { mutableIntStateOf(0) }
    val position by container.player.position.collectAsStateWithLifecycle()
    val look by container.settings.settings.collectAsStateWithLifecycle()
    val gap = LocalPlayerGap.current
    Column(modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp + gap * 0.7f))
        val badge: @Composable () -> Unit = {
            com.rubengb.kalena.ui.components.QualityTag(file, state.delivery, onClick = onQuality)
        }
        if (look.showProgressBar) {
            SeekBar(
                positionMs = position,
                durationMs = state.durationMs.takeIf { it > 0 } ?: song.durationMs,
                onSeek = container.player::seekTo,
                center = if (look.showTechInfo) badge else null,
                style = look.progressStyle,
                playing = state.isPlaying,
                galaxy = if (LocalGalaxyPlayer.current) rememberArtworkColors(song.artwork).vibrant else null,
            )
        } else if (look.showTechInfo) {
            Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) { badge() }
        }
        // Spread: the controls centred in the room left down to the bottom row (it grows and
        // shrinks with the screen's height).
        if (spread) Spacer(Modifier.weight(1f).onGloballyPositioned { above = it.size.height }) else Spacer(Modifier.height(14.dp + gap))
        TransportControls(
            scale = look.controlsSize.factor,
            showShuffleRepeat = look.showShuffleRepeat,
            state = state,
            onShuffle = { container.player.setShuffle(!state.shuffle) },
            onPrevious = container.player::previous,
            onPlayPause = container.player::togglePlayPause,
            onNext = container.player::next,
            onRepeat = container.player::cycleRepeat,
        )
        if (spread) Spacer(Modifier.weight(1f).onGloballyPositioned { onGaps(minOf(above, it.size.height)) })
    }
}

@Composable
private fun BottomActions(
    panel: PlayerPanel,
    onPanel: (PlayerPanel) -> Unit,
    onQuality: () -> Unit,
    showPanelToggles: Boolean = true,
    /** The queue button (not in the tablet's side panel, Rubén 15-oct). */
    showQueue: Boolean = showPanelToggles,
) {
    val container = LocalAppContainer.current
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val look by container.settings.settings.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp + LocalPlayerGap.current),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showPanelToggles && look.showLyrics) {
            IconButton(onClick = { onPanel(PlayerPanel.LYRICS) }) {
                Icon(
                    Icons.Rounded.FormatQuote,
                    contentDescription = if (panel == PlayerPanel.LYRICS) "Ocultar letra" else "Mostrar letra",
                    tint = if (panel == PlayerPanel.LYRICS) Sonora.colors.accent else Color.White.copy(alpha = 0.8f),
                )
            }
        } else Spacer(Modifier.size(48.dp))
        val device = diagnostics.device
        // Kalena Connect: while the music plays on another device, the chip says which one
        // in the accent colour (always shown then, as in Spotify Connect).
        val controlling by container.connect.controlling.collectAsStateWithLifecycle()
        val (icon, label) = controlling?.let { connectDeviceIcon(it) to it.name } ?: outputChip(device?.kind, device?.name)
        val chipColor = if (controlling != null) Sonora.colors.accent else Color.White.copy(alpha = 0.8f)
        if (look.showOutputChip || controlling != null) Row(
            Modifier
                .weight(1f, fill = false)
                .clickable(role = Role.Button, onClickLabel = "Elegir dispositivo de salida", onClick = onQuality)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = chipColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = chipColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = if (controlling != null) "Sonando en $label" else label },
            )
        }
        if (showQueue) {
            IconButton(onClick = { onPanel(PlayerPanel.QUEUE) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = if (panel == PlayerPanel.QUEUE) "Ocultar cola" else "Mostrar cola",
                    tint = if (panel == PlayerPanel.QUEUE) Sonora.colors.accent else Color.White.copy(alpha = 0.8f),
                )
            }
        } else Spacer(Modifier.size(48.dp))
    }
}

private fun outputChip(kind: OutputKind?, name: String?): Pair<ImageVector, String> = when (kind) {
    OutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth to (name ?: "Bluetooth")
    OutputKind.USB -> Icons.Rounded.Usb to (name ?: "USB")
    OutputKind.WIRED -> Icons.Rounded.Headphones to (name ?: "Auriculares")
    OutputKind.SPEAKER -> Icons.Rounded.Speaker to "Este dispositivo"
    else -> Icons.Rounded.Speaker to (name ?: "Salida de audio")
}

/** Tablet/landscape: lyrics and queue side by side with the controls. */
@Composable
private fun SidePanel(state: PlayerUiState, song: Song, modifier: Modifier, showLyrics: Boolean = true) {
    var tab by rememberSaveable { mutableStateOf(0) }
    if (!showLyrics) {
        QueuePanel(state, modifier)
        return
    }
    Column(modifier) {
        TabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            divider = {},
            indicator = { positions ->
                TabRowDefaults.PrimaryIndicator(Modifier.tabIndicatorOffset(positions[tab]), color = Sonora.colors.accent, width = 32.dp)
            },
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Letra") }, selectedContentColor = Color.White, unselectedContentColor = Color.White.copy(alpha = 0.5f))
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Cola") }, selectedContentColor = Color.White, unselectedContentColor = Color.White.copy(alpha = 0.5f))
        }
        Box(Modifier.weight(1f)) {
            if (tab == 0) {
                // Down to the bottom edge of the screen (below the margin and the navigation bar).
                LyricsPanel(
                    song,
                    Modifier.fillMaxSize().extendLyricsBelow(
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp,
                    ),
                    PaddingValues(0.dp),
                )
            } else QueuePanel(state, Modifier.fillMaxSize())
        }
    }
}

/** Tablet: what the side panel gives the player ([FullPlayer] with [FullPlayer]'s `docked`). */
class DockedPanel(
    val onFullScreen: () -> Unit,
    /** While it grows out of the mini-player, its texts and controls fade in. */
    val contentAlpha: () -> Float,
    /** While the cover travels from the mini-player, the panel's own cover is hidden. */
    val coverHidden: () -> Boolean,
)

/** Inside the docked player: its covers report to the panel, not to the full-screen player. */
val LocalDockedPanel = androidx.compose.runtime.staticCompositionLocalOf<DockedPanel?> { null }

/**
 * Tablet, "panel lateral" view of the player: docked on the right while the rest of Kalena stays
 * usable on the left. Exactly Móvil's player (Rubén, 15-oct: the same everything: animated and
 * vertical covers over the whole panel, the moving background of still covers, lyrics, queue…);
 * the button next to the arrow switches to the full-screen view.
 */
@Composable
fun PlayerSidePanel(
    onClose: () -> Unit,
    onFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
    /** While it grows out of the mini-player, its texts and controls fade in. */
    contentAlpha: () -> Float = { 1f },
    /** While the cover travels from the mini-player, the panel's own cover is hidden. */
    coverHidden: () -> Boolean = { false },
) {
    val morph = LocalPlayerMorph.current
    val docked = remember(onFullScreen, contentAlpha, coverHidden) { DockedPanel(onFullScreen, contentAlpha, coverHidden) }
    val colors = rememberArtworkColors(LocalAppContainer.current.player.state.collectAsStateWithLifecycle().value.current?.artwork)
    // Inside, a phone's layout (lyrics, queue…), as in Móvil.
    androidx.compose.runtime.CompositionLocalProvider(LocalDockedPanel provides docked, LocalLayoutClass provides LayoutClass.COMPACT) {
        FullPlayer(
            onCollapse = onClose,
            docked = docked,
            modifier = modifier
                // The full player grows out of this panel (and shrinks back into it).
                .onGloballyPositioned { morph.panelBounds = it.rectInRoot() }
                // Framed like the content window next to it (all corners rounded).
                .clip(com.rubengb.kalena.ui.navigation.TabletWindowShape)
                .background(colors.dark),
        )
    }
}
