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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.MoreVert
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
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.audio.OutputKind
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.ArtworkBackdrop
import com.rubengb.kalena.ui.components.QualityBadge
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
) {
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current
    BackHandler(onBack = onCollapse)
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
    val dragModifier = Modifier.pointerInput(Unit) {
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

    Box(Modifier.fillMaxSize()) {
        when (look.playerBackground) {
            PlayerBackground.BLURRED -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, blur = (16 + 64 * look.backgroundBlur).dp)
            PlayerBackground.GRADIENT -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, showImage = false)
            PlayerBackground.SOLID -> Box(Modifier.fillMaxSize().background(colors.dark))
        }
        // The lyrics screen as in Apple Music: the cover itself, blurred, alive and drifting.
        androidx.compose.animation.AnimatedVisibility(
            visible = panel == PlayerPanel.LYRICS && look.playerBackground == PlayerBackground.BLURRED && Sonora.visual.dynamicBackground,
            enter = fadeIn(KalenaMotion.enter(KalenaMotion.LONG)),
            exit = fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)),
            label = "lyricsBackdrop",
        ) {
            LyricsBackdrop(song.artwork, colors, motion = !Sonora.visual.reduceMotion)
        }
        val wide = LocalLayoutClass.current == LayoutClass.EXPANDED
        // Móvil: the cover fills the whole player behind the controls (as in Apple Music, Rubén's
        // video of 12-oct); its square stays as an invisible place to tap and swipe. First only the
        // animated ones; since 2.25.0 the still ones too (Rubén, 13-oct), except with the vinyl
        // (a turning record is its own look) or with no cover at all.
        val portrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation !=
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        // Asked always (not only with the panel closed): asked only then, the answer was forgotten
        // with the lyrics open and the small cover flashed back for a moment on closing them.
        val moving = com.rubengb.kalena.ui.components.rememberAnimatedCoverUrl(song.artwork) != null
        val fullCover = !wide && portrait && panel == PlayerPanel.NONE && song.artwork != null &&
            (moving || look.artworkMotion != ArtworkMotion.SPIN)
        androidx.compose.animation.AnimatedVisibility(
            visible = fullCover,
            enter = fadeIn(KalenaMotion.enter(KalenaMotion.LONG)),
            exit = fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)),
            label = "fullCover",
        ) {
            // Under it, the colour of the cover's own lower edge, continuing it downwards (Apple
            // Music: blue under a blue floor, near black under dark grass, pink under pink).
            FullScreenCover(
                song,
                fallback = colors.dark,
                modifier = Modifier.graphicsLayer { alpha = ((morph.progress.value - 0.45f) / 0.55f).coerceIn(0f, 1f) },
            )
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                // Texts and controls appear in the second half of the opening (and leave first when closing).
                .graphicsLayer { alpha = ((morph.progress.value - 0.45f) / 0.55f).coerceIn(0f, 1f) }
                .statusBarsPadding()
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
                                ArtworkView(song, state.isPlaying, Modifier.size(side))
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
                val titleSpace = with(density) {
                    val statusTop = WindowInsets.statusBars.getTop(density)
                    val fullHeight = constraints.maxHeight + statusTop + WindowInsets.navigationBars.getBottom(density)
                    val coverPx = minOf(constraints.maxWidth * FULL_COVER_RATIO, fullHeight * FULL_COVER_SHARE)
                    (coverPx * FULL_COVER_TITLE_AT - statusTop - topBarPx).coerceAtLeast(0f).toDp()
                }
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
                        TopBar(state, onCollapse, onMore = { showActions = true }, modifier = dragModifier)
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
                                val withPreview by animateFloatAsState(
                                    if (previewLyrics != null) 1f else 0f,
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
                                    ArtworkView(song, state.isPlaying, Modifier.size(side), hidden = fullCover)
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
                                        if (p != null && p.first == song.id && !fullCover) {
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
                                NowPlayingInfo(state, song, fileInfo, onQuality = { showQuality = true }, spread = true, modifier = Modifier.weight(1f))
                            } else if (panel == PlayerPanel.NONE) {
                                NowPlayingInfo(state, song, fileInfo, onQuality = { showQuality = true })
                            } else {
                                PlaybackBlock(state, song, fileInfo, onQuality = { showQuality = true })
                            }
                            BottomActions(
                                panel = panel,
                                onPanel = { panel = if (panel == it) PlayerPanel.NONE else it },
                                onQuality = { showDevices = true },
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The cover over the whole player, as Apple Music (Rubén's videos and Jorge's note of 13-oct):
 * across the whole width at the top, 3:4 like Apple's moving covers, sharp down to just above the
 * title. From there it does not end: the picture carries on down behind the title, more and more
 * out of focus (its colours still there, soft, nothing recognisable), and from the progress bar
 * down it melts into a solid colour taken from the cover. With a moving cover the blur moves with
 * it and the colour follows it gently; with «Reducir movimiento» the colour stays still.
 */
@Composable
private fun FullScreenCover(song: Song, fallback: Color, modifier: Modifier = Modifier) {
    // The lower edge's colour: from the still picture, and once a moving cover plays, read again
    // from its frames a few times a second, each change faded in. Only the centre of the cover's
    // width shows, so only that part counts.
    var moving by remember(song.id) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    val reduceMotion = Sonora.visual.reduceMotion
    val still = com.rubengb.kalena.ui.theme.rememberBottomEdgeColor(song.artwork, centreShare = 1f / FULL_COVER_RATIO)
    val movingUrl = com.rubengb.kalena.ui.components.rememberAnimatedCoverUrl(song.artwork)
    val live = com.rubengb.kalena.ui.theme.rememberLiveBottomEdgeColor(
        if (reduceMotion) null else movingUrl,
        startedWith = moving,
        centreShare = 1f / FULL_COVER_RATIO,
    )
    val target = appleTone(live.value ?: still ?: fallback)
    val shown by androidx.compose.animation.animateColorAsState(
        target,
        tween(if (live.value != null) com.rubengb.kalena.ui.theme.LIVE_EVERY_MS.toInt() * 2 else 600),
        label = "coverEdge",
    )
    // A light lower edge (white, pale yellow…): a soft shade behind the title, only then.
    val lightEdge = com.rubengb.kalena.ui.theme.isLightBottomEdge(song.artwork, centreShare = 1f / FULL_COVER_RATIO)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier.fillMaxSize().drawBehind { drawRect(shown) },
    ) {
        val coverHeight = minOf(maxWidth * FULL_COVER_RATIO, maxHeight * FULL_COVER_SHARE)
        val cover: @Composable (Modifier) -> Unit = { m ->
            com.rubengb.kalena.ui.components.Artwork(
                song.artwork,
                contentDescription = null,
                modifier = m,
                size = com.rubengb.kalena.ui.components.ArtSize.XL,
                shape = androidx.compose.ui.graphics.RectangleShape,
                transparentPlaceholder = true,
                animate = true,
                onAnimated = { moving = it },
            )
        }
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val picture = androidx.compose.ui.graphics.rememberGraphicsLayer()
            val blurs = List(FULL_COVER_BLURS.size) { androidx.compose.ui.graphics.rememberGraphicsLayer() }
            Box(
                Modifier
                    .fillMaxSize()
                    .drawWithContent { drawMeltingCover(picture, blurs, coverHeight.toPx(), shown, lightEdge) },
            ) {
                cover(Modifier.fillMaxWidth().height(coverHeight))
            }
        } else {
            // Android 11 and older have no good blur: the cover fades into the colour instead,
            // from a little above the title.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(coverHeight)
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            androidx.compose.ui.graphics.Brush.verticalGradient(*smoothStops(Color.Black, Color.Transparent), startY = size.height * FULL_COVER_FADE_FROM),
                            blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                        )
                        drawTopShade()
                    },
            ) {
                cover(Modifier.fillMaxSize())
            }
            if (lightEdge) Box(Modifier.fillMaxSize().drawBehind { drawTitleShade(coverHeight.toPx()) })
        }
    }
}

/**
 * The cover ([drawContent], [coverPx] tall) carried on below itself by its own reflection (so the
 * picture goes on, with no seam or stripes) and blurred more and more towards the bottom, in steps
 * that melt into each other ([FULL_COVER_BLURS]); from the progress bar down it melts into
 * [background]. The picture is recorded once and the blurs are made from a small copy of it
 * ([BLUR_SCALE]: much less work for the phone), so a moving cover moves in every step.
 */
private fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.drawMeltingCover(
    picture: androidx.compose.ui.graphics.layer.GraphicsLayer,
    blurs: List<androidx.compose.ui.graphics.layer.GraphicsLayer>,
    coverPx: Float,
    background: Color,
    lightEdge: Boolean,
) {
    val w = size.width
    if (w <= 0f || coverPx <= 0f) return
    val reflection = coverPx * FULL_COVER_REFLECTION
    val fullHeight = coverPx + reflection
    val content = this
    picture.record(androidx.compose.ui.unit.IntSize(w.toInt(), fullHeight.toInt())) {
        content.drawContent()
        // Below the cover, its lower part upside down: the picture seems to go on.
        clipRect(top = coverPx, bottom = fullHeight) {
            scale(1f, -1f, pivot = androidx.compose.ui.geometry.Offset(0f, coverPx)) { content.drawContent() }
        }
    }
    drawLayer(picture)
    FULL_COVER_BLURS.forEachIndexed { i, (radius, from) ->
        val layer = blurs[i]
        val r = w * radius
        val top = coverPx * from
        // Only from a little above where this step starts, and at [BLUR_SCALE] of the size.
        val bandTop = (top - 3f * r).coerceAtLeast(0f)
        val bandHeight = fullHeight - bandTop
        layer.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        layer.renderEffect = androidx.compose.ui.graphics.BlurEffect(r * BLUR_SCALE, r * BLUR_SCALE, androidx.compose.ui.graphics.TileMode.Clamp)
        layer.record(androidx.compose.ui.unit.IntSize((w * BLUR_SCALE).toInt().coerceAtLeast(1), (bandHeight * BLUR_SCALE).toInt().coerceAtLeast(1))) {
            scale(BLUR_SCALE, BLUR_SCALE, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                translate(top = -bandTop) {
                    drawLayer(picture)
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            *smoothStops(Color.Transparent, Color.Black),
                            startY = top,
                            endY = top + coverPx * FULL_COVER_BLUR_RAMP,
                        ),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, bandTop),
                        size = androidx.compose.ui.geometry.Size(w, bandHeight),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                }
            }
        }
        translate(top = bandTop) {
            scale(1f / BLUR_SCALE, 1f / BLUR_SCALE, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawLayer(layer) }
        }
    }
    if (lightEdge) drawTitleShade(coverPx)
    // From the progress bar down, the solid colour.
    val fadeTop = coverPx * (1f + FULL_COVER_FADE_START)
    drawRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(*smoothStops(background.copy(alpha = 0f), background), startY = fadeTop, endY = fullHeight),
        topLeft = androidx.compose.ui.geometry.Offset(0f, fadeTop),
        size = androidx.compose.ui.geometry.Size(w, fullHeight - fadeTop + 1f),
    )
    drawTopShade(coverPx)
}

/** A soft shade behind the title over a light cover, so the white text reads. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTitleShade(coverPx: Float) {
    val top = coverPx * (FULL_COVER_TITLE_AT - 0.08f)
    val bottom = coverPx * (1f + FULL_COVER_FADE_START)
    drawRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to Color.Transparent,
            0.4f to Color.Black.copy(alpha = TITLE_SHADE),
            1f to Color.Black.copy(alpha = TITLE_SHADE * 0.6f),
            startY = top,
            endY = bottom,
        ),
        topLeft = androidx.compose.ui.geometry.Offset(0f, top),
        size = androidx.compose.ui.geometry.Size(size.width, bottom - top),
    )
}

/** A gradient from [from] to [to] that starts and ends gently (smoothstep), as colour stops. */
private fun smoothStops(from: Color, to: Color): Array<Pair<Float, Color>> = Array(SMOOTH_STEPS + 1) { i ->
    val f = i.toFloat() / SMOOTH_STEPS
    f to androidx.compose.ui.graphics.lerp(from, to, f * f * (3f - 2f * f))
}

/**
 * The background under the cover as Apple Music has it (Rubén's videos of 13-oct): the colour of
 * the cover's lower edge ([com.rubengb.kalena.ui.theme.dominantMix]), kept deep and muted like
 * Apple's (its El Baifo teal, 63 88 94) so the white text reads on it and the picture shows.
 */
internal fun appleTone(color: Color): Color {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceAtMost(BACKGROUND_MAX_SATURATION)
    hsl[2] = hsl[2].coerceAtMost(BACKGROUND_MAX_LIGHTNESS)
    return Color(androidx.core.graphics.ColorUtils.HSLToColor(hsl))
}

private const val BACKGROUND_MAX_SATURATION = 0.3f
private const val BACKGROUND_MAX_LIGHTNESS = 0.34f

/** A little shade at the top of the cover, under the top bar. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawTopShade(coverPx: Float = size.height) {
    drawRect(
        androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.3f), 1f to Color.Transparent, endY = coverPx * 0.18f),
        size = androidx.compose.ui.geometry.Size(size.width, coverPx * 0.18f),
    )
}

/** Full-screen cover: at most this many times the width tall, and this share of the screen. */
// Measured on Apple Music (Rubén's videos of 13-oct): its moving covers are 3:4 (a square one is
// shown as much of it as fits that, cut at the sides), across the whole width.
private const val FULL_COVER_RATIO = 4f / 3f
private const val FULL_COVER_SHARE = 0.62f
/** Where the title starts, as a share of the cover's height: right where it stops being sharp. */
private const val FULL_COVER_TITLE_AT = 0.95f
/** Android 11 and older (no blur): the cover fades into the colour from here. */
private const val FULL_COVER_FADE_FROM = 0.82f
/**
 * Android 12 and later: the out-of-focus steps, each (blur radius as a share of the width, where
 * it starts as a share of the cover's height), each coming in over [FULL_COVER_BLUR_RAMP]: from
 * the title down, stronger and stronger (Jorge's note of 13-oct: «el desenfoque empieza a la
 * altura del título»).
 */
private val FULL_COVER_BLURS = listOf(0.012f to 0.92f, 0.03f to 0.97f, 0.06f to 1.02f, 0.09f to 1.08f)
private const val FULL_COVER_BLUR_RAMP = 0.07f
/** The blurs are made on a copy this many times the size (a quarter: the same look, far less work). */
private const val BLUR_SCALE = 0.25f
/** How far the picture carries on below the cover (its reflection), as a share of its height. */
private const val FULL_COVER_REFLECTION = 0.32f
/** Where, below the cover, it starts melting into the solid colour: about the progress bar. */
private const val FULL_COVER_FADE_START = 0.12f
/** How dark the shade behind the title is over a light cover. */
private const val TITLE_SHADE = 0.28f
private const val SMOOTH_STEPS = 10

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
            androidx.compose.material3.IconButton(onClick = onToggleView, modifier = Modifier.pressScale(toggleSource), interactionSource = toggleSource) {
                Icon(
                    if (toPanel) Icons.Rounded.ViewSidebar else Icons.Rounded.OpenInFull,
                    contentDescription = if (toPanel) "Ver como panel lateral" else "Ver a pantalla completa",
                    tint = Color.White,
                    modifier = Modifier.size(if (toPanel) 24.dp else 22.dp),
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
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
            Text("REPRODUCIENDO DESDE", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.6f))
            Text(
                ctx?.title ?: contextLabel(ctx?.type),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
    val swipeLayer = Modifier.graphicsLayer {
        translationX = swipe.value
        alpha = if (hidden || morph.progress.value < 1f) 0f else 1f - (kotlin.math.abs(swipe.value) / 900f)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val vinyl = look.artworkMotion == ArtworkMotion.SPIN
    // The travelling copy mirrors the live scale and turn of this cover.
    androidx.compose.runtime.SideEffect {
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
        morph.fullArt = FullArtTarget(r, corner, vinyl, shadow)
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
            Artwork(ref = ref, contentDescription = null, size = ArtSize.XL, shape = shape, modifier = Modifier.fillMaxSize(), animate = true)
        }
    }
}

@Composable
private fun MiniHeader(song: Song, modifier: Modifier = Modifier, onMore: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val morph = LocalPlayerMorph.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        Artwork(
            song.artwork,
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .onGloballyPositioned { c ->
                    morph.fullArtScale = 1f
                    morph.fullArtFades = false
                    morph.fullArt = FullArtTarget(c.rectInRoot(), with(density) { 8.dp.toPx() }, vinyl = false)
                }
                .graphicsLayer { alpha = if (morph.progress.value < 1f) 0f else 1f },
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
            val isFavorite = rememberIsFavorite(song.id, song.isFavorite)
            val toggleFavorite = rememberFavoriteToggler()
            val showFavorite = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.showFavoriteButton && Sonora.visual.favorites
            if (showFavorite) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))
                        .clickable(role = Role.Button, onClickLabel = if (isFavorite) "Quitar de favoritos" else "Añadir a favoritos") { toggleFavorite(song.id, isFavorite) },
                    contentAlignment = Alignment.Center,
                ) {
                    FavoriteIcon(
                        isFavorite = isFavorite,
                        contentDescription = if (isFavorite) "En favoritos" else "No está en favoritos",
                        tint = Color.White,
                        activeTint = Sonora.colors.accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
            }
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
    modifier: Modifier = Modifier,
) {
    val navigator = LocalNavigator.current
    val isFavorite = rememberIsFavorite(song.id, song.isFavorite)
    val toggleFavorite = rememberFavoriteToggler()
    val showFavorite = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.showFavoriteButton && Sonora.visual.favorites
    // The title opens «Ir al artista» / «Ir al álbum» (as in Apple Music).
    var showGoTo by remember { mutableStateOf(false) }
    if (showGoTo) GoToSheet(song, onDismiss = { showGoTo = false })
    Column(modifier.fillMaxWidth().padding(top = if (spread) 0.dp else 16.dp)) {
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
        PlaybackBlock(state, song, file, onQuality, spread, if (spread) Modifier.weight(1f) else Modifier)
    }
}

@Composable
private fun PlaybackBlock(
    state: PlayerUiState,
    song: Song,
    file: FileAudioInfo?,
    onQuality: () -> Unit,
    spread: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val position by container.player.position.collectAsStateWithLifecycle()
    val look by container.settings.settings.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth()) {
        Spacer(Modifier.height(8.dp))
        val label = AudioQualityFormatter.compactLabel(file, state.delivery)
        val badge: @Composable () -> Unit = {
            if (label != null) QualityBadge(label, onClick = onQuality, tint = if (label.contains("Hi-Res") || label.contains("Atmos")) Sonora.colors.hiRes else Color.White.copy(alpha = 0.75f))
        }
        if (look.showProgressBar) {
            SeekBar(
                positionMs = position,
                durationMs = state.durationMs.takeIf { it > 0 } ?: song.durationMs,
                onSeek = container.player::seekTo,
                center = if (look.showTechInfo) badge else null,
                style = look.progressStyle,
                playing = state.isPlaying,
            )
        } else if (look.showTechInfo) {
            Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) { badge() }
        }
        // Spread: the controls centred in the room left down to the bottom row (it grows and
        // shrinks with the screen's height).
        if (spread) Spacer(Modifier.weight(1f)) else Spacer(Modifier.height(14.dp))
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
        if (spread) Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun BottomActions(panel: PlayerPanel, onPanel: (PlayerPanel) -> Unit, onQuality: () -> Unit, showPanelToggles: Boolean = true) {
    val container = LocalAppContainer.current
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val look by container.settings.settings.collectAsStateWithLifecycle()
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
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
        if (showPanelToggles) {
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

/**
 * Tablet, "panel lateral" view of the player: docked on the right while the rest of Kalena stays
 * usable on the left. Same cover, lyrics preview, information and controls as the full-screen
 * player; the button next to the arrow switches back to the full-screen view.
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
    val container = LocalAppContainer.current
    val state by container.player.state.collectAsStateWithLifecycle()
    val song = state.current ?: return
    val colors = rememberArtworkColors(song.artwork)
    val look by container.settings.settings.collectAsStateWithLifecycle()
    val previewLyrics = if (look.showLyrics) rememberPreviewLyrics(song) else null
    var showQuality by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    var showDevices by remember { mutableStateOf(false) }
    var fileInfo by remember(song.id) { mutableStateOf<FileAudioInfo?>(null) }
    LaunchedEffect(song.id) {
        fileInfo = try {
            container.library.fileInfo(song.id)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }
    if (showQuality) QualitySheet(song, onDismiss = { showQuality = false })
    if (showDevices) DevicePickerSheet(onDismiss = { showDevices = false })
    var showTimer by remember { mutableStateOf(false) }
    if (showActions) SongActionsSheet(song, onDismiss = { showActions = false }, extraActions = sleepTimerActions { showTimer = true })
    if (showTimer) SleepTimerDialog(onDismiss = { showTimer = false })

    val morph = LocalPlayerMorph.current
    val density = LocalDensity.current
    Box(
        modifier
            // The full player grows out of this panel (and shrinks back into it).
            .onGloballyPositioned { morph.panelBounds = it.rectInRoot() }
            // Framed like the content window next to it (all corners rounded).
            .clip(com.rubengb.kalena.ui.navigation.TabletWindowShape)
            .background(colors.dark),
    ) {
        when (look.playerBackground) {
            PlayerBackground.BLURRED -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, blur = (16 + 64 * look.backgroundBlur).dp)
            PlayerBackground.GRADIENT -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, showImage = false)
            PlayerBackground.SOLID -> Unit
        }
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha() }
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                // The panel reaches the bottom edge: its last controls stay above the system bar.
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TopBar(state, onCollapse = onClose, onMore = { showActions = true }, onToggleView = onFullScreen, toPanel = false)
            Spacer(Modifier.height(8.dp))
            Crossfade(
                targetState = song,
                animationSpec = KalenaMotion.change(),
                label = "panelCover",
                modifier = Modifier
                    .onGloballyPositioned {
                        val r = it.rectInRoot()
                        morph.panelArt = r
                        // Same radius as KalenaShapes.art at this size (12 %, 8–28 dp).
                        morph.panelArtCornerPx = with(density) { (r.width * 0.12f).coerceIn(8.dp.toPx(), 28.dp.toPx()) }
                    }
                    // While the full player opens or closes, the travelling cover is drawn by the morph.
                    .graphicsLayer { alpha = if (morph.progress.value > 0f || coverHidden()) 0f else 1f },
            ) { s ->
                com.rubengb.kalena.ui.components.Artwork(
                    s.artwork,
                    contentDescription = "Portada de ${s.title}",
                    modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    size = com.rubengb.kalena.ui.components.ArtSize.XL,
                    shape = KalenaShapes.art,
                    animate = true,
                )
            }
            val p = previewLyrics
            if (p != null && p.first == song.id) {
                Spacer(Modifier.height(14.dp))
                LyricsPreview(p.second, onOpen = onFullScreen)
            }
            Spacer(Modifier.height(14.dp))
            NowPlayingInfo(state, song, fileInfo, onQuality = { showQuality = true })
            BottomActions(panel = PlayerPanel.NONE, onPanel = {}, onQuality = { showDevices = true }, showPanelToggles = false)
            Spacer(Modifier.height(8.dp))
        }
    }
}
