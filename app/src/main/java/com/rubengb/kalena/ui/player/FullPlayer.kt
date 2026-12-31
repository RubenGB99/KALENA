package com.rubengb.kalena.ui.player

import com.rubengb.kalena.ui.theme.playerCoverCornerPx
import dev.chrisbanes.haze.hazeSource
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.unit.isSpecified
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.coroutineScope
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
import com.rubengb.kalena.ui.components.pillEntrance
import com.rubengb.kalena.ui.theme.KalenaShapes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.ImmersiveMotion
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.PushPin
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
import com.rubengb.kalena.ui.theme.liquidGlass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.rubengb.kalena.data.radio.isRadio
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
    // A radio station: what it says is on, as title and artist (Jorge's list of 26-oct).
    val song = state.current?.let { com.rubengb.kalena.data.radio.Radio.shown(it, state.liveTitle) }
    // Android's predictive back, as Material's player (3.7.0; Jorge, 21-dic, «la única diferencia es el
    // aspecto»): held, the player already starts closing with the finger, the mini-player under it; let
    // go, it closes; turned back, it opens again where it was. The tablet's side panel keeps a plain back.
    if (docked == null) {
        if (Sonora.visual.galaxyNew) GalaxyPredictiveBack(onCollapse)
        else androidx.activity.compose.BackHandler(onBack = onCollapse)
    }
    if (song == null) {
        LaunchedEffect(Unit) { onCollapse() }
        return
    }
    val colors = rememberArtworkColors(song.artwork)
    val look = playerLook()
    // Opened for its queue (the car's «Cola», Jorge 6-dic): on it from the first frame.
    var panel by rememberSaveable { mutableStateOf(PlayerOpening.take() ?: PlayerPanel.NONE) }
    // Galaxy as Material (Jorge, 21-dic): back with the lyrics or the queue open closes them, not the player
    // (registered after the player's own back, so it goes first). Phone only: on the tablet's halves the lyrics
    // or the queue are always beside the cover.
    androidx.activity.compose.BackHandler(enabled = docked == null && Sonora.visual.galaxyNew && panel != PlayerPanel.NONE && LocalLayoutClass.current == LayoutClass.COMPACT && !androidx.compose.ui.platform.LocalConfiguration.current.let { it.screenWidthDp > it.screenHeightDp && it.screenWidthDp >= 600 }) { panel = PlayerPanel.NONE }
    // The cover's side playing (Galaxy's phone), for the lyrics' bar under it to be as wide (3.3.3).
    // Remembered per layout across openings (CoverSideMemo): no frame of the lyrics bar at another width.
    val sideKey = "g-${androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp}x${androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp}"
    var coverSide by remember(sideKey) { mutableStateOf(CoverSideMemo[sideKey]) }
    if (!look.showLyrics && panel == PlayerPanel.LYRICS) panel = PlayerPanel.NONE
    // Lyrics shown under the cover (kept while the next song's ones load).
    val previewLyrics = if (look.showLyrics) rememberPreviewLyrics(song) else null
    var showQuality by remember { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val morph = LocalPlayerMorph.current

    var fileInfo by remember(song.id) { mutableStateOf<FileAudioInfo?>(null) }
    LaunchedEffect(song.id) {
        if (song.isRadio) return@LaunchedEffect // not a file of Jellyfin's
        fileInfo = try {
            container.library.fileInfo(song.id)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
        }
    }
    // As heard: a file with two sounds shows the one playing (Jorge's Housewife, 3.6.51).
    val heardFile = FileAudioInfo.asPlayed(fileInfo, state.playingAudioMime)
    var showDevices by remember { mutableStateOf(false) }
    if (showQuality) QualitySheet(song, onDismiss = { showQuality = false })
    if (showDevices) DevicePickerSheet(onDismiss = { showDevices = false })
    var showTimer by remember { mutableStateOf(false) }
    // Galaxy (Jorge's note of 22-oct, G8): the audio quality is in the menu's header, not under the bar.
    val menuQuality = if (look.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY && look.showTechInfo) {
        com.rubengb.kalena.domain.model.AudioQualityFormatter.menuLine(heardFile, state.delivery)
    } else null
    // A station has nothing of Jellyfin's to do with it: «⋮» has the sleep timer and, since 3.3.0
    // (as Material's pin), adding it to or taking it from «Tus emisoras».
    if (showActions && song.isRadio) RadioActionsSheet(song, onDismiss = { showActions = false }, onTimer = { showActions = false; showTimer = true })
    else if (showActions) SongActionsSheet(
        song, onDismiss = { showActions = false },
        // No «Calidad de audio» here since 3.7.0 (Rubén, 16-dic, «quita lo de Calidad de audio del menú
        // ese»; in both styles, Jorge's rule of 18-nov): the quality in the header and under the title open it.
        extraActions = sleepTimerActions { showTimer = true },
        quality = menuQuality,
    )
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
    // Inmersivo's card carries everything from the start (as BitChord); the panel shows its texts
    // and controls in the second half.
    val appear: () -> Float = docked?.contentAlpha ?: { if (morph.sheet) 1f else ((morph.progress.value - 0.45f) / 0.55f).coerceIn(0f, 1f) }
    // «Estilo del reproductor» (Jorge's note of 14-oct): Galaxia puts the cover in its card on a dark
    // background of slowly moving glows of its colours. Also in Coche since Jorge's review of 2.57.0
    // (laid out as on the tablet, with Coche's sizes), except the radio, which keeps Coche's player.
    val carMode = look.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
        com.rubengb.kalena.data.settings.ScreenMode.CAR
    val galaxy = look.playerStyle == com.rubengb.kalena.data.settings.PlayerStyle.GALAXY && !(carMode && song.isRadio)
    // Inmersivo's card fades in as a whole (MainScaffold's PlayerOverlay, ≈ p²). Coche, as before
    // (BitChord's video, 23-oct): only its background, ≈ p^1.6.
    val backdropAlpha: () -> Float = {
        if (morph.sheet && !morph.reform && docked == null) Math.pow(morph.progress.value.coerceIn(0f, 1f).toDouble(), 1.6).toFloat() else 1f
    }
    // The reform of Inmersivo as Apple Music (26-oct, 2.41.0) is switched off: Rubén left Apple Music
    // behind on 28-oct («no me convence») for a new design, Material Galaxy. Its code stays only
    // because Galaxy's carousel (Jorge's G1) was built on top of it.
    val reform = false
    val playerHaze = remember { dev.chrisbanes.haze.HazeState() }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalGalaxyPlayer provides galaxy,
        com.rubengb.kalena.ui.theme.LocalPlayerHaze provides playerHaze.takeIf { galaxy },
        LocalReform provides reform,
        LocalPlayerAccent provides colors.signature.takeIf { reform },
        LocalCoverSignature provides colors.signature,
        com.rubengb.kalena.ui.components.LocalGlassPills provides reform,
    ) {
    Box(modifier.fillMaxSize()) {
        // Docked on a tablet: exactly Móvil's player (Rubén, 15-oct), whatever the screen.
    val wide = docked == null && LocalLayoutClass.current == LayoutClass.EXPANDED
        // Changing the style with the player open fades from one background to the other.
        // Galaxy: the source of the frosted controls' blur (Jorge, 10-nov).
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = backdropAlpha() }.then(if (galaxy) Modifier.hazeSource(playerHaze) else Modifier)) {
        androidx.compose.animation.Crossfade(galaxy, animationSpec = tween(KalenaMotion.LONG), label = "playerStyle") { isGalaxy ->
            if (isGalaxy) {
                // The aurora C (Jorge, 30-dic): the cover itself, blurred and turning. Coche as it was.
                if (!carMode) com.rubengb.kalena.ui.theme.CoverAurora(song.artwork)
                // Coche is landscape on a phone: the glows laid out as on the tablet.
                else com.rubengb.kalena.ui.theme.GalaxyBackdrop(
                    colors.glows,
                    if (wide || carMode) com.rubengb.kalena.ui.theme.GalaxyLayout.TABLET else com.rubengb.kalena.ui.theme.GalaxyLayout.PHONE,
                    motion = !Sonora.visual.reduceMotion,
                    // The whole screen an aurora (Jorge, 29-dic); Coche as it was.
                    full = !carMode,
                )
            } else if (Sonora.visual.material) {
                // Material (prototype): the scheme's surfaces, a little lighter at the top.
                val sc = MaterialTheme.colorScheme
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(0f to sc.surfaceContainerHigh, 0.7f to sc.surface, 1f to sc.surface)))
            } else {
                when (look.playerBackground) {
                    PlayerBackground.BLURRED -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, blur = (16 + 64 * look.backgroundBlur).dp)
                    PlayerBackground.GRADIENT -> ArtworkBackdrop(song.artwork, colors, fadeTo = colors.dark, showImage = false)
                    PlayerBackground.SOLID -> Box(Modifier.fillMaxSize().background(colors.dark))
                }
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
        // Móvil: behind the cover, as in Apple Music, the same background as the lyrics (Rubén,
        // 15-oct): the cover itself very blurred, its colours moving slowly. Since 2.33.0 also
        // with an animated cover: it stays square and moves in its place, like every other one
        // (Rubén's note of 19-oct, point 2: no more cover over the whole player).
        val stillCover = !galaxy && phoneMode && !wide && portrait && song.artwork != null
        // Tablet, full screen: the same moving background behind its cover (Rubén, 15-oct).
        val tabletFull = !galaxy && docked == null && look.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
            com.rubengb.kalena.data.settings.ScreenMode.TABLET && song.artwork != null
        // The lyrics screen as in Apple Music: the cover itself, blurred, alive and drifting.
        // Inmersivo (reform of 27-oct, §2): behind the whole player, in every layout, braking on
        // pause and fading into the next song's.
        val liveCover = stillCover || tabletFull || (reform && song.artwork != null)
        androidx.compose.animation.AnimatedVisibility(
            // Material: only behind the lyrics (the player itself is on the scheme's surfaces).
            visible = !galaxy && (panel == PlayerPanel.LYRICS || (liveCover && !Sonora.visual.material)) && look.playerBackground == PlayerBackground.BLURRED && Sonora.visual.dynamicBackground,
            enter = fadeIn(KalenaMotion.enter(KalenaMotion.LONG)),
            exit = fadeOut(KalenaMotion.exit(KalenaMotion.MEDIUM)),
            label = "lyricsBackdrop",
            modifier = Modifier.graphicsLayer { alpha = backdropAlpha() },
        ) {
            LyricsBackdrop(
                song.artwork,
                colors,
                motion = !Sonora.visual.reduceMotion,
                speed = if (liveCover) PLAYER_SPEED else 1f,
                playing = !reform || state.isPlaying,
                fadeChange = reform,
            )
        }
        // …and its vignette, over whichever background is chosen.
        if (reform) Box(Modifier.fillMaxSize().graphicsLayer { alpha = backdropAlpha() }.immersiveVignette())
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                // Texts and controls appear in the second half of the opening (and leave first when closing).
                .graphicsLayer { alpha = appear() }
                .then(if (docked != null) Modifier else Modifier.statusBarsPadding())
                .navigationBarsPadding()
        ) {
            val landscape = maxWidth > maxHeight && maxWidth >= 600.dp
            if (galaxy && song.isRadio) {
                // Galaxy: the radio has its own, quieter player (Jorge's review of 2.46.0, point 2),
                // the whole player also on a tablet.
                RadioPlayer(
                    state = state,
                    station = state.current ?: song,
                    onCollapse = onCollapse,
                    dragModifier = dragModifier,
                    onTimer = { showTimer = true },
                    onOutput = { showDevices = true },
                    onToggleView = if (docked != null) docked.onFullScreen else onShowAsPanel,
                    toPanel = docked == null,
                    docked = docked,
                )
            } else if (wide || landscape) {
                // Tablet, Inmersivo (Rubén's reform, 26-oct): unfolding from the integrated view, the
                // cover and the controls travel from the panel to their half, and the lyrics or the
                // queue come in last, sliding in a little.
                val unfolding = reform && morph.fromPanel && docked == null && !galaxy
                var controlsX by remember { mutableFloatStateOf(Float.NaN) }
                val travelIn = Modifier
                    .onGloballyPositioned { controlsX = it.positionInRoot().x + it.size.width / 2f }
                    .graphicsLayer {
                        if (!unfolding) return@graphicsLayer
                        val from = morph.panelBounds?.center?.x ?: return@graphicsLayer
                        if (controlsX.isNaN()) return@graphicsLayer
                        translationX = (from - controlsX) * (1f - unfoldAcross(morph.progress.value))
                    }
                val sideIn = Modifier.graphicsLayer {
                    if (!unfolding) return@graphicsLayer
                    val a = ((morph.progress.value - 0.65f) / 0.35f).coerceIn(0f, 1f)
                    alpha = a
                    translationX = (1f - a) * 48.dp.toPx() * (if (look.lyricsPosition == LyricsPosition.LEFT) -1f else 1f)
                }
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 12.dp)) {
                    val controls: @Composable (Modifier) -> Unit = { m ->
                        Column(m.fillMaxSize().then(travelIn).then(dragModifier), horizontalAlignment = Alignment.CenterHorizontally) {
                            TopBar(state, onCollapse, onMore = { showActions = true }, onToggleView = onShowAsPanel, toPanel = true)
                            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                                // Fit the square cover inside the free space, leaving air around it.
                                // Inmersivo (reform of 27-oct, §1): in proportion to its column on any
                                // tablet, in both orientations (no fixed cap that leaves it small on a big one).
                                val side = minOf(maxWidth * 0.78f, maxHeight * 0.9f, if (reform) maxWidth else 420.dp) * look.artworkSize.factor
                                ArtworkView(song, state.isPlaying, Modifier.size(side), animate = !tabletFull)
                            }
                            GalaxyControlsCard { NowPlayingInfo(state, song, heardFile, onQuality = { showQuality = true }) }
                            Spacer(Modifier.height(8.dp))
                            BottomActions(panel = PlayerPanel.NONE, onPanel = {}, onQuality = { showDevices = true }, showPanelToggles = false)
                        }
                    }
                    val side: @Composable (Modifier) -> Unit = { m -> SidePanel(state, song, m.fillMaxSize().then(sideIn), look.showLyrics) }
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
                // Galaxy (Jorge's note of 22-oct, G5): the controls never step aside.
                val lyricsImmersive = !galaxy && panel == PlayerPanel.LYRICS && previewLyrics?.first == song.id
                // Galaxy on a tablet (G6): no lyrics in the side panel, only in the full-screen player.
                // Jorge, 10-nov: Galaxy's panel beside the app on a tablet, as the phone's — the lyrics
                // bar and the lyrics and queue buttons (G6 had left the lyrics out of it).
                val panelLyrics = true
                if (!panelLyrics && panel == PlayerPanel.LYRICS) panel = PlayerPanel.NONE
                if (song.isRadio && panel == PlayerPanel.LYRICS) panel = PlayerPanel.NONE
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
                // Galaxy (Jorge's note of 16-oct, G2): more air between the cover, the title, the bar,
                // the controls and the bottom row, in proportion to the screen's height (on a short
                // phone the cover gives way first, so everything still fits).
                // Inmersivo (reform of 27-oct, §1): the same gaps in proportion to the height, smaller
                // than Galaxy's, so each phone has its own fixed measures.
                val baseGap = if (galaxy) maxHeight * GALAXY_GAP else if (reform) maxHeight * com.rubengb.kalena.ui.theme.ImmersiveLayout.GAP else 0.dp
                // Galaxy on a phone (Jorge, 9-dic: the cover and the lyrics' card as wide as the
                // progress bar, «carátula más grande»): the gaps give up what the cover needs to reach
                // the bar's width, down to [GALAXY_MIN_GAP]. Measured by the cover's area below and
                // remembered per screen size (no jump on the next openings).
                // Also the tablet's side panel (Jorge, 9-dic, «en el panel lateral de tablet también»).
                val phoneGalaxy = galaxy && (docked != null || androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600)
                val squeezeKey = sideKey + if (docked != null) "-panel" else ""
                var squeeze by remember(squeezeKey) { mutableStateOf(GapSqueezeMemo[squeezeKey]) }
                val gap = if (phoneGalaxy) (baseGap - squeeze).coerceAtLeast(minOf(baseGap, GALAXY_MIN_GAP)) else baseGap
                androidx.compose.runtime.CompositionLocalProvider(LocalPlayerGap provides gap) {
                Column(Modifier.fillMaxSize().then(watchTouches).padding(horizontal = 24.dp)) {
                    // With the lyrics open, no top bar: the header above the lyrics has what it needs
                    // (as in Apple Music); swiping down still closes the player. It folds with the
                    // cover's own time and curve: on its own timing the small cover's row kept
                    // moving after the cover had landed, a little «tic» (Rubén, 20-oct).
                    androidx.compose.animation.AnimatedVisibility(
                        visible = panel != PlayerPanel.LYRICS,
                        enter = expandVertically(tween(PANEL_MS, easing = PANEL_EASING), expandFrom = Alignment.Top) + fadeIn(tween(PANEL_MS / 2, delayMillis = PANEL_MS / 2)),
                        exit = shrinkVertically(tween(PANEL_MS, easing = PANEL_EASING), shrinkTowards = Alignment.Top) + fadeOut(tween(PANEL_MS / 3)),
                        label = "topBar",
                    ) {
                        if (docked != null) {
                            TopBar(state, onCollapse, onMore = { showActions = true }, onToggleView = docked.onFullScreen, toPanel = false, modifier = Modifier.dockedBlock(0))
                        } else {
                            TopBar(state, onCollapse, onMore = { showActions = true }, modifier = dragModifier)
                        }
                    }
                    // The cover travels between its place and the small one over the lyrics or the
                    // queue (Rubén's note of 19-oct, point 1, as Apple Music), with Kalena's own
                    // travel (2.38.4): Compose's shared element crashed the app now and then
                    // («Placement happened before lookahead», Rubén's report of 2.38.2).
                    val travel = remember { PanelCoverTravel() }
                    val travels = !Sonora.visual.reduceMotion && !galaxy
                    var lastPanel by remember { mutableStateOf(panel) }
                    LaunchedEffect(panel, travels) {
                        val toSmall = panel != PlayerPanel.NONE
                        val fromSmall = lastPanel != PlayerPanel.NONE
                        lastPanel = panel
                        if (!travels || toSmall == fromSmall) {
                            travel.active = false
                            travel.progress.snapTo(if (toSmall) 1f else 0f)
                            return@LaunchedEffect
                        }
                        travel.active = true
                        try {
                            travel.progress.animateTo(if (toSmall) 1f else 0f, tween(PANEL_MS, easing = PANEL_EASING))
                        } finally {
                            travel.active = false
                        }
                    }
                    // Inmersivo's card: with the lyrics or the queue, the small header travels from the
                    // mini-player instead of the big cover (Rubén, 26-oct).
                    if (docked == null) androidx.compose.runtime.SideEffect { morph.smallHeader = panel != PlayerPanel.NONE }
                    Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { travel.origin = it.positionInRoot() }) {
                    AnimatedContent(
                        targetState = panel,
                        // No clipping, so the lyrics can run down to the bottom edge of the screen.
                        transitionSpec = { (fadeIn(KalenaMotion.enter(PANEL_MS)) togetherWith fadeOut(KalenaMotion.exit(PANEL_MS / 2))).using(androidx.compose.animation.SizeTransform(clip = false)) },
                        modifier = Modifier.fillMaxSize(),
                        label = "panel",
                    ) { current ->
                        androidx.compose.runtime.CompositionLocalProvider(LocalPanelTravel provides travel.takeIf { travels }) {
                        when (current) {
                            PlayerPanel.NONE -> BoxWithConstraints(Modifier.fillMaxSize().then(dragModifier)) {
                                // The cover always keeps its full size. With lyrics it moves up to
                                // the top of its area and the preview uses the free space that was
                                // left between the cover and the title; without lyrics the cover
                                // stays centred as always. The change is animated.
                                // Galaxy: no lyrics line under the cover (Jorge's note of 16-oct, G1);
                                // the lyrics stay in their button.
                                // Inmersivo (reform of 27-oct, §1): the line's room is always kept (with
                                // the lyrics on in Ajustes), so nothing moves when the lyrics load, the
                                // song changes or the line shows or hides; it only fades in its place.
                                // Material: the lyrics have their card under the controls (prototype), none here.
                                val withPreview by animateFloatAsState(
                                    if (Sonora.visual.material) 0f else if (reform) (if (look.showLyrics) 1f else 0f) else if (previewLyrics != null && !galaxy) 1f else 0f,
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
                                val roomH = (maxHeight - margin * 2 - (previewSlot + 14.dp) * withPreview).coerceAtLeast(0.dp)
                                // Galaxy, phone and side panel (9-dic): the size chosen («Tamaño de
                                // carátula») of the bar's width, as long as the height allows.
                                val wanted = minOf(maxWidth, 460.dp) * look.artworkSize.factor
                                val side = if (phoneGalaxy) minOf(wanted, roomH)
                                else minOf(maxWidth, roomH, 460.dp) * look.artworkSize.factor
                                // The gaps give what is missing, or take back what is left over (more
                                // than 1 dp either way, so it settles): worked out from what is measured
                                // now, never piling up (the review of 9-dic: a smaller cover, the lyrics
                                // off or a bigger font gave the gaps nothing back).
                                if (phoneGalaxy) {
                                    val most = (baseGap - GALAXY_MIN_GAP).coerceAtLeast(0.dp)
                                    val next = (squeeze + (wanted - roomH) / GALAXY_GAP_SHARES).coerceIn(0.dp, most)
                                    if (kotlin.math.abs((next - squeeze).value) > 1f) {
                                        androidx.compose.runtime.SideEffect {
                                            squeeze = next
                                            GapSqueezeMemo[squeezeKey] = next
                                        }
                                    }
                                }
                                // The lyrics' bar under it as wide (3.3.3, Jorge, 23-nov).
                                androidx.compose.runtime.SideEffect { coverSide = side; CoverSideMemo[sideKey] = side }
                                // Cover and lyrics line form one compact block, centred in the free
                                // space (no big empty gaps between the cover, the line and the title).
                                Column(
                                    Modifier
                                        .fillMaxSize()
                                        .padding(vertical = margin),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Spacer(Modifier.weight(1f))
                                    ArtworkView(song, state.isPlaying, Modifier.size(side), animate = !tabletFull)
                                    Box(
                                        Modifier
                                            // Back from the lyrics or the queue: it shows once everything
                                            // is in its place (before, it showed while the top bar came
                                            // back and pushed it down, a little «tic»: Rubén, 20-oct); on
                                            // opening them it goes at once.
                                            .animateEnterExit(
                                                enter = fadeIn(tween(220, delayMillis = PANEL_MS - 60)),
                                                exit = fadeOut(tween(90)),
                                            )
                                            .fillMaxWidth()
                                            .padding(top = 14.dp * withPreview)
                                            .height(previewSlot * withPreview)
                                            .graphicsLayer { alpha = withPreview },
                                        contentAlignment = Alignment.TopCenter,
                                    ) {
                                        val p = previewLyrics
                                        // Nothing from the previous song while the new lyrics load. The
                                        // two lines may use the area's margins if the gap is tight.
                                        val ready = p?.takeIf { it.first == song.id && !galaxy }
                                        if (reform) {
                                            // Inmersivo: the line fades out and the next song's fades in, in its place.
                                            Crossfade(
                                                targetState = ready,
                                                animationSpec = tween(if (Sonora.visual.reduceMotion) ImmersiveMotion.CALM_FADE_MS else ImmersiveMotion.TEXT_IN_MS, easing = ImmersiveMotion.EaseInOut),
                                                label = "previewLine",
                                                modifier = Modifier.fillMaxWidth(),
                                            ) { shown ->
                                                if (shown != null) LyricsPreview(
                                                    shown.second,
                                                    onOpen = { panel = PlayerPanel.LYRICS },
                                                    modifier = Modifier.wrapContentHeight(unbounded = true),
                                                )
                                            }
                                        } else if (ready != null) {
                                            LyricsPreview(
                                                ready.second,
                                                onOpen = { panel = PlayerPanel.LYRICS },
                                                modifier = Modifier.wrapContentHeight(unbounded = true),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                            PlayerPanel.LYRICS -> Column {
                                MiniHeader(song, modifier = dragModifier.padding(top = 8.dp), onMore = { showActions = true }, onCover = { panel = PlayerPanel.NONE })
                                LyricsPanel(
                                    song,
                                    Modifier.weight(1f).then(
                                        if (galaxy) Modifier
                                        else Modifier.extendLyricsBelow(WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                                    ),
                                )
                            }
                            PlayerPanel.QUEUE -> Column {
                                MiniHeader(song, onCover = { panel = PlayerPanel.NONE })
                                // Galaxy (Jorge, 31-dic: the queue loose on the aurora, faint and cut sharp): in its own
                                // dark glass block.
                                QueuePanel(
                                    state,
                                    Modifier.weight(1f).then(
                                        if (galaxy && Sonora.visual.galaxyNew) Modifier.padding(top = 6.dp).liquidGlassOver(RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp))
                                        else Modifier,
                                    ),
                                )
                            }
                        }
                        }
                    }
                    if (travels && travel.active) TravellingCover(travel, song)
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showControls,
                        enter = expandVertically(KalenaMotion.enter(KalenaMotion.LONG), expandFrom = Alignment.Top) + fadeIn(KalenaMotion.enter(KalenaMotion.LONG)),
                        exit = shrinkVertically(KalenaMotion.exit(KalenaMotion.MEDIUM), shrinkTowards = Alignment.Top) + fadeOut(KalenaMotion.exit(KalenaMotion.SHORT)),
                        label = "playbackControls",
                    ) {
                        Column {
                            // Galaxy (Jorge, 10-nov): a bar in the controls' style with the lyrics'
                            // preview, between the cover and the title; a tap opens them. Its room is
                            // kept (lyrics on, not a station), so nothing moves as they load.
                            // Jorge, 10-nov (3.1.1): as wide as the progress bar, less tall, and the
                            // title and bar a little lower (closer to the controls); the cover takes
                            // the room that frees.
                            val lyricsBar = galaxy && !Sonora.visual.material && panel == PlayerPanel.NONE && look.showLyrics && panelLyrics && !song.isRadio
                            if (lyricsBar) {
                                com.rubengb.kalena.ui.material.MaterialLyricsCard(
                                    song,
                                    onOpen = { panel = PlayerPanel.LYRICS },
                                    // A little lower, phone and tablet (Jorge, 10-nov): the cover gives the room.
                                    // As wide as the cover playing (3.3.3, Jorge, 23-nov).
                                    modifier = Modifier.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally)
                                        .then(if (coverSide != androidx.compose.ui.unit.Dp.Unspecified) Modifier.width(coverSide) else Modifier)
                                        .padding(top = 10.dp, bottom = 4.dp),
                                    look = if (Sonora.visual.galaxyNew) com.rubengb.kalena.ui.material.GalaxyLyricsBareLook else com.rubengb.kalena.ui.material.GalaxyLyricsCardLook,
                                )
                            }
                            GalaxyControlsCard {
                                if (panel == PlayerPanel.NONE) {
                                    NowPlayingInfo(state, song, heardFile, onQuality = { showQuality = true }, tight = lyricsBar)
                                } else {
                                    // (With the queue open its own row has shuffle and repeat: not twice, and no hollow.)
                                    PlaybackBlock(state, song, heardFile, onQuality = { showQuality = true }, tight = Sonora.visual.galaxyNew, modes = !(Sonora.visual.galaxyNew && panel == PlayerPanel.QUEUE))
                                }
                            }
                            BottomActions(
                                panel = panel,
                                onPanel = { panel = if (panel == it) PlayerPanel.NONE else it },
                                onQuality = { showDevices = true },
                                // Docked on a tablet: no queue in the panel (Rubén, 15-oct).
                                showQueue = docked == null || galaxy,
                                showLyricsButton = panelLyrics && !song.isRadio,
                            )
                            // Material (prototype): the lyrics' card at the bottom; it opens them whole.
                            // Its room is always kept (lyrics on, not a station), so nothing moves when
                            // they load, the song changes or a song has none.
                            if (Sonora.visual.material && panel == PlayerPanel.NONE && look.showLyrics && panelLyrics && !song.isRadio) {
                                com.rubengb.kalena.ui.material.MaterialLyricsCard(
                                    song,
                                    onOpen = { panel = PlayerPanel.LYRICS },
                                    modifier = Modifier.padding(top = 12.dp),
                                )
                            }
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


/** Material: how much the button group shrinks (the tablet's panel and short phones). */
internal val LocalMaterialControlsScale = androidx.compose.runtime.staticCompositionLocalOf { 1f }

/** Galaxy: the extra room between the player's parts (G2), 0 elsewhere. */
internal val LocalPlayerGap = androidx.compose.runtime.staticCompositionLocalOf { 0.dp }

/** Galaxy: each extra gap, as a share of the player's height (about 25 dp on a 844 dp phone). */
private const val GALAXY_GAP = 0.03f

/** Galaxy on a phone: the least each gap keeps when the cover takes their room (9-dic). */
private val GALAXY_MIN_GAP = 12.dp

/** How many whole gaps there are below the cover (3.1 with the lyrics' card, 3.7 without), to share a shortfall. */
private const val GALAXY_GAP_SHARES = 3.3f

/** What the gaps gave the cover for each player layout (9-dic), so it opens at its size. */
internal object GapSqueezeMemo {
    private val squeezes = HashMap<String, androidx.compose.ui.unit.Dp>()
    operator fun get(key: String): androidx.compose.ui.unit.Dp = squeezes[key] ?: 0.dp
    operator fun set(key: String, d: androidx.compose.ui.unit.Dp) { squeezes[key] = d }
}

/** The cover's way between its place and the small one over the lyrics or the queue, in ms. */
private const val PANEL_MS = 420

/** …and its curve (the top bar folds with the same one, so they move as one). */
private val PANEL_EASING = androidx.compose.animation.core.CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/**
 * The cover's travel between its place and the small one over the lyrics or the queue (Rubén's
 * note of 19-oct, point 1, as Apple Music), done by Kalena itself since 2.38.4: both covers say
 * where they are; while it travels they hide and one cover goes from one place to the other,
 * growing or shrinking, in [PANEL_MS] with [PANEL_EASING] (as the shared element did).
 */
@androidx.compose.runtime.Stable
internal class PanelCoverTravel {
    var big by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var small by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    var bigCorner by mutableStateOf(0f)
    var smallCorner by mutableStateOf(0f)
    var origin by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    /** 0: in its place; 1: small over the lyrics or the queue. */
    val progress = Animatable(0f)
    var active by mutableStateOf(false)
}

private val LocalPanelTravel = androidx.compose.runtime.compositionLocalOf<PanelCoverTravel?> { null }

/**
 * Where this cover is, for the travel ([small]: the one over the lyrics or the queue), and hidden
 * while the travelling one is shown. Nothing travels with «Reducir movimiento», nor in Galaxy.
 */
@Composable
private fun Modifier.sharedCover(shape: androidx.compose.ui.graphics.Shape, small: Boolean): Modifier {
    val travel = LocalPanelTravel.current ?: return this
    val density = LocalDensity.current
    return this
        .onGloballyPositioned { c ->
            val r = c.rectInRoot()
            val corner = (shape as? androidx.compose.foundation.shape.CornerBasedShape)
                ?.topStart?.toPx(r.size, density) ?: 0f
            if (small) { travel.small = r; travel.smallCorner = corner } else { travel.big = r; travel.bigCorner = corner }
        }
        .graphicsLayer { if (travel.active) alpha = 0f }
}

/** The one cover going between the two places while [PanelCoverTravel.active]. */
@Composable
private fun TravellingCover(travel: PanelCoverTravel, song: Song) {
    val big = travel.big ?: return
    val small = travel.small ?: return
    val density = LocalDensity.current
    val w = with(density) { big.width.toDp() }
    val h = with(density) { big.height.toDp() }
    Box(
        Modifier
            .size(w, h)
            .graphicsLayer {
                val p = travel.progress.value
                val s = lerpF(1f, small.width / big.width.coerceAtLeast(1f), p)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                scaleX = s
                scaleY = s
                translationX = lerpF(big.left, small.left, p) - travel.origin.x
                translationY = lerpF(big.top, small.top, p) - travel.origin.y
                // The corners as the cover being left and the one being reached (in the big size's scale).
                shape = androidx.compose.foundation.shape.RoundedCornerShape(lerpF(travel.bigCorner, travel.smallCorner / s.coerceAtLeast(0.01f), p))
                clip = true
            },
    ) {
        Artwork(ref = song.artwork, contentDescription = null, size = ArtSize.XL, shape = androidx.compose.ui.graphics.RectangleShape, modifier = Modifier.fillMaxSize())
    }
}

/** Rubén's reform of Inmersivo (26-oct): true in Inmersivo's player in Móvil and Tablet (not Coche). */
internal val LocalReform = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Inmersivo: the cover's colour for the controls and the bar, or null (white, as before; the setting off). */
internal val LocalPlayerAccent = androidx.compose.runtime.compositionLocalOf<Color?> { null }

/** The cover's most characteristic colour (the favourite's ring, the bar's glow). */
internal val LocalCoverSignature = androidx.compose.runtime.compositionLocalOf { Color.White }

/** Galaxy's player (Jorge's note of 16-oct): what only it has (the bar with waves…) reads this. */
internal val LocalGalaxyPlayer = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Docked on a tablet: how far down a swipe closes the panel. */
private val DOCKED_CLOSE_DRAG = 96.dp
/** Tablet's top bar: half a button, how far its title is moved left to sit in the middle. */
private val TITLE_SHIFT = 24.dp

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
    // Material (prototype): the scheme's colours; where it plays from in bold 17.
    val material = Sonora.visual.material
    val ink = if (material) MaterialTheme.colorScheme.onSurface else Color.White
    val inkSoft = if (material) MaterialTheme.colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.6f)
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // The tablet's whole screen has no ∨ (Jorge, 23-nov: «quita V de pantalla completa»): it goes
        // back to the side panel with its own button; its room is kept so nothing else moves.
        if (toPanel && onToggleView != null) Spacer(Modifier.size(48.dp))
        else IconButton(onClick = onCollapse) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimizar reproductor", tint = ink, modifier = Modifier.size(32.dp))
        }
        if (onToggleView != null) {
            val toggleSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
            // Above the title, which may reach under it (see below): a tap here is always the button's.
            androidx.compose.material3.IconButton(onClick = onToggleView, modifier = Modifier.zIndex(1f).pressScale(toggleSource), interactionSource = toggleSource) {
                Icon(
                    if (toPanel) Icons.Rounded.ViewSidebar else Icons.Rounded.OpenInFull,
                    contentDescription = if (toPanel) "Ver como panel lateral" else "Ver a pantalla completa",
                    tint = ink,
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
                .clickable(enabled = ctx?.id != null && !ctx.isAutoplay, role = Role.Button) {
                    val id = ctx?.id ?: return@clickable
                    // The docked side panel stays open while the page opens next to it.
                    if (onToggleView == null || toPanel) onCollapse()
                    when (ctx.type) {
                        ContextType.ALBUM -> navigator.openAlbum(id)
                        ContextType.ARTIST -> navigator.openArtist(id)
                        ContextType.PLAYLIST -> navigator.openPlaylist(id)
                        ContextType.SONG -> navigator.openSong(id)
                        // The mixes with an id are an artist's (3.12.5).
                        ContextType.MIX -> navigator.openArtist(id)
                        else -> Unit
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("REPRODUCIENDO DESDE", style = MaterialTheme.typography.labelSmall, color = inkSoft, maxLines = 1, softWrap = false)
            Text(
                ctx?.title ?: contextLabel(ctx?.type),
                style = if (material) MaterialTheme.typography.labelLarge.copy(fontWeight = androidx.compose.ui.text.font.FontWeight(700), fontSize = 17.sp, lineHeight = 24.sp) else MaterialTheme.typography.labelLarge,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (onToggleView != null) Modifier.padding(horizontal = TITLE_SHIFT) else Modifier,
            )
        }
        IconButton(onClick = onMore) {
            Icon(if (material) Icons.Rounded.MoreVert else Icons.Rounded.MoreHoriz, contentDescription = "Más opciones", tint = ink)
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
    /** Moving covers move; the tablet's full-screen player shows them still, as always (Rubén, 15-oct). */
    animate: Boolean = true,
) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val look = playerLook()
    val reduceMotion = Sonora.visual.reduceMotion
    val pulse = look.artworkMotion == ArtworkMotion.PULSE
    // Inmersivo (reform of 27-oct, §3): the cover changes with a dissolve and sinks on pause.
    val reform = LocalReform.current && look.artworkMotion != ArtworkMotion.SPIN
    // Galaxy (Jorge's list of 26-oct, G1, as Samsung Music): a flat carousel; while the cover is
    // dragged, the next or previous song's comes in from the side right next to it and follows the
    // finger, and is left in the middle when let go far enough. The songs either side are those of
    // the queue in playing order (with shuffle on, the one that will really play).
    val carousel = LocalGalaxyPlayer.current && !reform && look.artworkMotion != ArtworkMotion.SPIN
    // Paused: Inmersivo's cover sinks a little and almost loses its shadow («Hundirse»); elsewhere,
    // «Encoger al pausar» as always.
    // Galaxy (Jorge's review of 2.46.0, point 9): only a pause of yours sinks it, not the moment
    // between two songs while the next one loads (it showed as a small shrink on every change).
    val wanted = container.player.state.collectAsStateWithLifecycle().value.playWhenReady
    val sunk = pulse && !(if (carousel) wanted else isPlaying) && !reduceMotion
    val scaleState = animateFloatAsState(
        if (!sunk) 1f else if (reform) ImmersiveMotion.PAUSED_SCALE else 0.86f,
        if (reform) ImmersiveMotion.smooth() else spring(dampingRatio = 0.7f),
        label = "artScale",
    )
    val shadowState = animateFloatAsState(if (reform && sunk) ImmersiveMotion.PAUSED_SHADOW else 1f, ImmersiveMotion.smooth(), label = "artShadow")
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
    // At 2 % in Galaxy and Material (Jorge, 14-dic); the travelling cover is told the same below,
    // so opening and closing land on exactly this shape.
    val shape = when (look.artworkShape) {
        ArtworkShape.SQUARE -> RoundedCornerShape(4.dp)
        ArtworkShape.ROUNDED -> KalenaShapes.playerArt
        ArtworkShape.CIRCLE -> CircleShape
    }
    val swipe = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val swap = remember { CoverSwap() }
    val state by container.player.state.collectAsStateWithLifecycle()
    val pos = state.queue.indexOfFirst { it.index == state.currentIndex }
    val nextSong = state.queue.getOrNull(pos + 1)?.song
        ?: state.queue.firstOrNull()?.song?.takeIf { state.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ALL && pos == state.queue.lastIndex }
    val prevSong = state.queue.getOrNull(pos - 1)?.song
    androidx.compose.runtime.SideEffect {
        swap.next = nextSong
        swap.prev = prevSong
    }
    // A new song: the cover being left dissolves where it is (also halfway through a swipe) while
    // the new one comes in from a little smaller in the middle. Noted here, in the very composition
    // the song changes in, so not a single frame shows the new cover whole before it comes in.
    val lastSong = remember { arrayOf(song) }
    if (lastSong[0].id != song.id) {
        val before = lastSong[0]
        lastSong[0] = song
        if (reform) {
            // Halfway through another change, the one that was coming in leaves from how it looked.
            // (Read without subscribing: this composition is about to write them.)
            val (t, wasLeaving, x) = androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation {
                Triple(swap.progress, swap.leaving != null, swipe.value)
            }
            swap.leavingFrom = if (wasLeaving && t < 1f) swap.inAlpha(t, reduceMotion) to swap.inScale(t, reduceMotion) else 1f to 1f
            swap.leaving = before
            swap.leavingX = x
            swap.leavingV = swap.releaseVelocity
            swap.releaseVelocity = 0f
            swap.progress = 0f
            swap.generation++
        }
    }
    LaunchedEffect(swap.generation) {
        // The song swiped to has come: the new cover stands in the middle (it was drawn there already).
        swipe.snapTo(0f)
        swap.landing = null
        if (swap.progress >= 1f) return@LaunchedEffect
        animate(0f, 1f, animationSpec = tween(if (reduceMotion) ImmersiveMotion.CALM_FADE_MS else ImmersiveMotion.COVER_CHANGE_MS, easing = ImmersiveMotion.EaseInOut)) { v, _ ->
            swap.progress = v
        }
        swap.leaving = null
    }
    // Galaxy's carousel: the song swiped to has come; it was already in the middle.
    LaunchedEffect(song.id, carousel) {
        if (!carousel) return@LaunchedEffect
        swipe.snapTo(0f)
        swap.landing = null
    }
    val settle = ImmersiveMotion.smooth<Float>()
    // Galaxy's carousel (Jorge's review of 2.46.0, point 10): while the cover is dragged, the song
    // playing goes down with the finger (to 20 % a whole width away) and comes back when let go;
    // the next one comes in rising. About 20 times a second, and every second while held still
    // (the player puts it back by itself if it hears nothing: Kalena closed mid-drag).
    val carouselWidth = remember { floatArrayOf(0f) }
    LaunchedEffect(carousel) {
        if (!carousel) return@LaunchedEffect
        var sent = 1f
        try {
            coroutineScope {
                launch {
                    while (true) {
                        delay(1_000)
                        if (sent < 1f) container.player.dipVolume(sent)
                    }
                }
                snapshotFlow { com.rubengb.kalena.player.audio.CarouselDip.level(swipe.value, carouselWidth[0]) }
                    .collect { level ->
                        if (kotlin.math.abs(level - sent) >= 0.02f || (level == 1f && sent != 1f)) {
                            container.player.dipVolume(level)
                            sent = level
                            delay(com.rubengb.kalena.player.audio.CarouselDip.SEND_EVERY_MS)
                        }
                    }
            }
        } finally {
            if (sent < 1f) container.player.dipVolume(1f)
        }
    }
    val carouselGesture = Modifier.pointerInput(Unit) {
        val velocity = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = {
                velocity.resetTracking()
                carouselWidth[0] = size.width.toFloat()
            },
            onDragEnd = {
                val w = size.width.toFloat()
                val v = velocity.calculateVelocity().x
                val off = swipe.value
                val goNext = (off < -w * SWAP_THRESHOLD || v < -SWAP_FLING) && swap.next != null
                val goPrev = (off > w * SWAP_THRESHOLD || v > SWAP_FLING) && swap.prev != null
                scope.launch {
                    if (goNext || goPrev) {
                        // The neighbour slides into the middle and stays there until the song changes.
                        swap.landing = if (goNext) swap.next?.id else swap.prev?.id
                        val travel = w * (1f + CAROUSEL_GAP)
                        // A short slide (the soft spring took long to settle, and the song is asked for after it).
                        swipe.animateTo(if (goNext) -travel else travel, tween(240, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        if (goNext) container.player.next() else container.player.previousSong()
                        // If it never comes (an error, the end of the queue), back to its place; the
                        // player can take a while to change, so not too soon (it went back at 1.5 s).
                        delay(3_000)
                        if (swap.landing != null) {
                            swap.landing = null
                            swipe.animateTo(0f, settle)
                        }
                    } else {
                        swipe.animateTo(0f, settle, initialVelocity = v)
                    }
                }
            },
            onDragCancel = { scope.launch { swipe.animateTo(0f, settle) } },
            onHorizontalDrag = { change, dx ->
                change.consume()
                velocity.addPointerInputChange(change)
                val w = size.width.toFloat()
                val min = if (swap.next != null) -w else -w * 0.12f
                val max = if (swap.prev != null) w else w * 0.12f
                scope.launch { swipe.snapTo((swipe.value + dx).coerceIn(min, max)) }
            },
        )
    }
    val swapGesture = Modifier.pointerInput(Unit) {
        val velocity = VelocityTracker()
        detectHorizontalDragGestures(
            onDragStart = { velocity.resetTracking() },
            onDragEnd = {
                val w = size.width.toFloat()
                val v = velocity.calculateVelocity().x
                val off = swipe.value
                val goNext = (off < -w * SWAP_THRESHOLD || v < -SWAP_FLING) && swap.next != null
                val goPrev = (off > w * SWAP_THRESHOLD || v > SWAP_FLING) && swap.prev != null
                scope.launch {
                    if (goNext || goPrev) {
                        // It stays where it was let go until the song changes, and dissolves from there.
                        swap.landing = if (goNext) swap.next?.id else swap.prev?.id
                        swap.releaseVelocity = v
                        if (goNext) container.player.next() else container.player.previousSong()
                        // If it never comes (an error, the end of the queue), back to its place.
                        delay(1_500)
                        if (swap.landing != null) {
                            swap.landing = null
                            swap.releaseVelocity = 0f
                            swipe.animateTo(0f, settle)
                        }
                    } else {
                        // Not far enough: back with a soft spring, as fast as the finger left it.
                        swipe.animateTo(0f, settle, initialVelocity = v)
                    }
                }
            },
            onDragCancel = { scope.launch { swipe.animateTo(0f, settle) } },
            onHorizontalDrag = { change, dx ->
                change.consume()
                velocity.addPointerInputChange(change)
                val w = size.width.toFloat()
                // Only as far as there is a song that way (a little give otherwise).
                val min = if (swap.next != null) -w else -w * 0.12f
                val max = if (swap.prev != null) w else w * 0.12f
                scope.launch { swipe.snapTo((swipe.value + dx).coerceIn(min, max)) }
            },
        )
    }
    val gestures = Modifier
        .clickable(role = Role.Button, onClickLabel = "Ir al álbum") {
            song.albumId?.let { navigator.openAlbum(it) } ?: navigator.openSong(song.id)
        }
        .then(if (reform) swapGesture else if (carousel) carouselGesture else Modifier.pointerInput(Unit) {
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
        })
    // Horizontal drag: the cover follows the finger (and fades a little, outside Inmersivo). While the
    // player is opening/closing the travelling copy drawn by the morph stands in for it.
    val morph = LocalPlayerMorph.current
    val docked = LocalDockedPanel.current
    // Docked: hidden while the full player opens or closes, or while the cover travels to it.
    // Inmersivo's card with «Reducir movimiento»: nothing travels, the card brings its own cover.
    val away: () -> Boolean = {
        if (docked != null) morph.progress.value > 0f || docked.coverHidden()
        else morph.progress.value < 1f && !(morph.sheet && morph.reform && morph.reduceMotion)
    }
    val swipeLayer = Modifier.graphicsLayer {
        translationX = swipe.value
        alpha = if (away()) 0f else 1f - (kotlin.math.abs(swipe.value) / 900f)
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val vinyl = look.artworkMotion == ArtworkMotion.SPIN
    // The travelling copy mirrors the live scale, shadow and turn of this cover (read as they move,
    // without recomposing this cover).
    LaunchedEffect(docked, vinyl) {
        if (docked != null) return@LaunchedEffect
        morph.vinylRotation = { rotation.value }
        snapshotFlow { (if (vinyl) 1f else scaleState.value) to shadowState.value }.collect { (k, s) ->
            morph.fullArtScale = k
            morph.fullArtShadow = s
        }
    }
    val report = Modifier.onGloballyPositioned { c ->
        // Where it is with the player all the way up (Inmersivo's card may be on its way).
        val r = if (docked == null) morph.restRectOf(c) else c.rectInRoot()
        val corner = when {
            vinyl || look.artworkShape == ArtworkShape.CIRCLE -> r.width / 2f
            look.artworkShape == ArtworkShape.SQUARE -> with(density) { 4.dp.toPx() }
            else -> with(density) { playerCoverCornerPx(r.width) }
        }
        val shadow = if (!look.artworkShadow) 0f else with(density) { (if (vinyl) 28.dp else ART_SHADOW).toPx() }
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
    val description = "Portada de ${song.album ?: song.title}. Pulsa para ir al álbum; desliza para cambiar de canción"
    if (carousel) {
        // Galaxy's carousel: the cover and, beside it while dragged, the next or the previous one.
        Box(
            modifier
                .aspectRatio(1f)
                .sharedCover(shape, small = false)
                .then(report)
                .graphicsLayer { alpha = if (away()) 0f else 1f }
                .semantics { contentDescription = description }
                .then(gestures),
        ) {
            val shadowPx = with(density) { if (look.artworkShadow) ART_SHADOW.toPx() else 0f }
            fun Modifier.at(side: Int) = graphicsLayer {
                val w = size.width
                // The song swiped to has come: in the middle at once (no frame of it to the side).
                val o = if (swap.landing != null && swap.landing == song.id) 0f else swipe.value
                translationX = o + side * w * (1f + CAROUSEL_GAP)
                // A neighbour only shows on its own side, while it is coming in; and each one fades as
                // it goes out to a side (Jorge's video of 9-nov: the cover just left stayed as a strip at
                // the screen's edge, beside the margin, until the song really changed).
                val travel = w * (1f + CAROUSEL_GAP)
                val at = o + side * travel
                val gone = (kotlin.math.abs(at) / travel - 0.55f).coerceIn(0f, 0.45f) / 0.45f
                alpha = if (side == 0 || (side > 0 && o < 0f) || (side < 0 && o > 0f)) 1f - gone else 0f
                scaleX = scaleState.value
                scaleY = scaleState.value
                shadowElevation = shadowPx
                this.shape = shape
                clip = true
            }
            // Each cover keyed by its song, not by its place (Jorge's review of 2.46.0, point 9): the
            // one coming in from the side is the same piece that then stands in the middle, its
            // picture already there. Keyed by place, it was made again in the middle, blank for a
            // moment (Kalena's grey mark showed between the two covers).
            val pieces = listOfNotNull(song to 0, swap.prev?.let { it to -1 }, swap.next?.let { it to 1 })
                .distinctBy { it.first.id }
            for ((s, side) in pieces) {
                androidx.compose.runtime.key(s.id) {
                    Box(Modifier.fillMaxSize().at(side)) {
                        Artwork(ref = s.artwork, contentDescription = null, size = ArtSize.XL, shape = shape, modifier = Modifier.fillMaxSize(), animate = animate && side == 0)
                    }
                }
            }
        }
        return
    }
    if (!reform) {
        Box(
            modifier
                .aspectRatio(1f)
                .sharedCover(shape, small = false)
                .then(report)
                .graphicsLayer {
                    scaleX = scaleState.value
                    scaleY = scaleState.value
                }
                .then(swipeLayer)
                .then(if (look.artworkShadow) Modifier.shadow(ART_SHADOW, shape) else Modifier)
                .clip(shape)
                .semantics { contentDescription = description }
                .then(gestures),
        ) {
            // The new cover dissolves over the previous one instead of popping in.
            Crossfade(targetState = song.artwork, animationSpec = KalenaMotion.change(KalenaMotion.LONG), label = "cover") { ref ->
                Artwork(ref = ref, contentDescription = null, size = ArtSize.XL, shape = shape, modifier = Modifier.fillMaxSize(), animate = animate)
            }
        }
        return
    }
    val shadowPx = with(density) { if (look.artworkShadow) ART_SHADOW.toPx() else 0f }
    // The song's cover: in the middle, following the finger; coming in, from a little smaller.
    val coming: Modifier = Modifier.graphicsLayer {
        val t = swap.progress
        val k = swap.inScale(t, reduceMotion) * scaleState.value
        scaleX = k
        scaleY = k
        alpha = swap.inAlpha(t, reduceMotion)
        // The song swiped to has come: in the middle at once.
        translationX = if (swap.landing != null && swap.landing == song.id) 0f else swipe.value
        shadowElevation = shadowPx * shadowState.value
        this.shape = shape
        clip = true
    }
    Box(
        modifier
            .aspectRatio(1f)
            .sharedCover(shape, small = false)
            .then(report)
            .graphicsLayer { alpha = if (away()) 0f else 1f }
            .semantics { contentDescription = description }
            .then(gestures),
    ) {
        // The songs either side, never seen: composed so their covers are loaded before a swipe or
        // a skip, and the new cover is there at once (nothing appears blank).
        for (n in listOfNotNull(swap.next, swap.prev)) {
            androidx.compose.runtime.key(n.id) {
                Artwork(ref = n.artwork, contentDescription = null, size = ArtSize.XL, shape = shape, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0f }, animate = false)
            }
        }
        Box(Modifier.fillMaxSize().then(coming)) {
            Artwork(ref = song.artwork, contentDescription = null, size = ArtSize.XL, shape = shape, modifier = Modifier.fillMaxSize(), animate = animate)
            // Apple Music's moving cover over it, when the album has one (Jorge, 12-nov).
            if (animate) androidx.compose.runtime.key(song.albumId ?: song.id) {
                com.rubengb.kalena.ui.components.AppleMotionCover(song, Modifier.matchParentSize().clip(shape))
            }
        }
        // The cover being left, on top: it grows a little and fades where it was let go, carried on
        // for a moment by the swipe's speed.
        swap.leaving?.let { gone ->
            androidx.compose.runtime.key(gone.id) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val t = swap.progress
                        val e = ImmersiveMotion.EaseOut.transform(t)
                        val (a0, s0) = swap.leavingFrom
                        val k = (if (reduceMotion) 1f else lerpF(s0, ImmersiveMotion.COVER_OUT_SCALE, e)) * scaleState.value
                        scaleX = k
                        scaleY = k
                        alpha = a0 * (1f - t)
                        val secs = t * ImmersiveMotion.COVER_CHANGE_MS / 1000f
                        translationX = swap.leavingX + if (reduceMotion) 0f else swap.leavingV * CARRY_S * (1f - kotlin.math.exp(-secs / CARRY_S))
                        shadowElevation = shadowPx * shadowState.value
                        this.shape = shape
                        clip = true
                    },
                ) {
                    Artwork(ref = gone.artwork, contentDescription = null, size = ArtSize.XL, shape = shape, modifier = Modifier.fillMaxSize(), animate = false)
                }
            }
        }
    }
}

/** The big cover's shadow (the travelling copy ends with the same). */
private val ART_SHADOW = 32.dp

/**
 * Inmersivo's change of cover (reform of 27-oct, §3): the songs either side (preloaded), the one a
 * swipe went to, and the cover leaving with how it looked when it started to leave.
 */
@androidx.compose.runtime.Stable
private class CoverSwap {
    var next by mutableStateOf<Song?>(null)
    var prev by mutableStateOf<Song?>(null)
    /** The song swiped to, until it is the current one. */
    var landing by mutableStateOf<String?>(null)
    /** The swipe's speed when let go (px/s), handed to the cover leaving. */
    var releaseVelocity = 0f
    /** The cover leaving, where it was, its speed and (alpha, scale) when it started to leave. */
    var leaving by mutableStateOf<Song?>(null)
    var leavingX = 0f
    var leavingV = 0f
    var leavingFrom = 1f to 1f
    /** 0 → 1 while the covers swap (1: nothing changing); read only while drawing. */
    var progress by mutableFloatStateOf(1f)
    /** One more each change of song. */
    var generation by mutableIntStateOf(0)

    /** The cover coming in: opaque by [ImmersiveMotion.COVER_IN_OPAQUE_AT] of the way… */
    fun inAlpha(t: Float, calm: Boolean): Float =
        if (calm) t else ImmersiveMotion.EaseOut.transform((t / ImmersiveMotion.COVER_IN_OPAQUE_AT).coerceIn(0f, 1f))

    /** …and growing from [ImmersiveMotion.COVER_IN_SCALE] to its size (never with «Reducir movimiento»). */
    fun inScale(t: Float, calm: Boolean): Float =
        if (calm) 1f else lerpF(ImmersiveMotion.COVER_IN_SCALE, 1f, ImmersiveMotion.EaseInOut.transform(t))
}

/** How far (share of the cover) or how fast (px/s) a swipe has to go to change the song. */
private const val SWAP_THRESHOLD = 0.28f
private const val SWAP_FLING = 1400f
/** Galaxy's carousel: the gap between two covers, as a share of the cover (Jorge, 26-oct: «pegada»). */
private const val CAROUSEL_GAP = 0.04f
/** How long (s) the cover leaving keeps the swipe's speed: it goes on ≈ speed × this, and stops softly. */
private const val CARRY_S = 0.12f

@Composable
private fun MiniHeader(song: Song, modifier: Modifier = Modifier, onMore: (() -> Unit)? = null, onCover: (() -> Unit)? = null) {
    val morph = LocalPlayerMorph.current
    val docked = LocalDockedPanel.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        Artwork(
            song.artwork,
            contentDescription = null,
            modifier = Modifier
                .size(56.dp)
                .sharedCover(KalenaShapes.art, small = true)
                .then(if (onCover != null && !LocalGalaxyPlayer.current) Modifier.clip(KalenaShapes.art).clickable(role = Role.Button, onClickLabel = "Volver a la portada", onClick = onCover) else Modifier)
                .onGloballyPositioned { c ->
                    if (docked != null) return@onGloballyPositioned
                    morph.fullArtScale = 1f
                    morph.fullArtShadow = 1f
                    // Where it is with the player all the way up (Inmersivo's card may be on its way).
                    morph.fullArt = FullArtTarget(morph.restRectOf(c), with(density) { 8.dp.toPx() }, vinyl = false)
                }
                // Hidden while the travelling copy is on its way («Reducir movimiento»: none, it fades with the card).
                .graphicsLayer { alpha = if (docked == null && morph.progress.value < 1f && !(morph.sheet && morph.reform && morph.reduceMotion)) 0f else 1f },
            size = ArtSize.SMALL,
            shape = KalenaShapes.art,
        )
        Spacer(Modifier.width(12.dp))
        // Jorge, 10-nov: the title does nothing; the artist goes to their page.
        Column(Modifier.weight(1f)) {
            Text(song.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (song.isRadio) Text(song.artistLine, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            else com.rubengb.kalena.ui.components.PlayerArtistLine(song.artists, song.artistLine, MaterialTheme.typography.bodySmall, Color.White.copy(alpha = 0.7f), marquee = false)
        }
        // Over the lyrics (as in Apple Music): favourite and the player's options, in round buttons.
        if (onMore != null) {
            // No «Traducir» since Jorge's list of 8-nov («Quitar las traducciones de las letras»).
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
    modifier: Modifier = Modifier,
    /** With Galaxy's lyrics bar above: less room under the bar, so it and the title sit lower. */
    tight: Boolean = false,
) {
    val navigator = LocalNavigator.current
    val isFavorite = rememberIsFavorite(song.id, song.isFavorite)
    val toggleFavorite = rememberFavoriteToggler()
    val showFavorite = LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle().value.showFavoriteButton && Sonora.visual.favorites && !song.isRadio
    // The title does nothing and the artist goes to their page (Jorge, 10-nov); a station has neither.
    // Material (prototype): the scheme's text colours; the title bigger and bold (24, 750).
    val material = Sonora.visual.material
    val onText = if (material) MaterialTheme.colorScheme.onSurface else Color.White
    val onTextSoft = if (material) MaterialTheme.colorScheme.onSurfaceVariant else Color.White.copy(alpha = 0.75f)
    val titleStyle = if (material) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineSmall
    Column(modifier.fillMaxWidth().padding(top = 16.dp + LocalPlayerGap.current)) {
        Row(Modifier.dockedBlock(1), verticalAlignment = Alignment.CenterVertically) {
            // Inmersivo (reform of 27-oct, §4): a fade, to match the cover's. The old texts fade out
            // in place while the new title fades in, and the artist a moment after it.
            val reform = LocalReform.current
            val galaxyText = LocalGalaxyPlayer.current
            val calm = Sonora.visual.reduceMotion
            AnimatedContent(
                targetState = song,
                contentKey = { it.id },
                transitionSpec = {
                    if (material) {
                        // Material (prototype; ChangeShots, 3-nov): the old title leaves to the left and
                        // only then the new one comes in from the right, never the two over each other.
                        val d = 1
                        (fadeIn(tween(300, delayMillis = 130, easing = KalenaMotion.Decelerate)) + slideInHorizontally(tween(380, delayMillis = 130, easing = KalenaMotion.Decelerate)) { it / 8 * d }) togetherWith
                            (fadeOut(tween(130, easing = KalenaMotion.Accelerate)) + slideOutHorizontally(tween(130, easing = KalenaMotion.Accelerate)) { -it / 8 * d })
                    } else if (reform || galaxyText) {
                        // Galaxy (Jorge's review of 2.46.0, point 9): the new title at once, as Samsung
                        // Music, never both texts on top of each other while the cover lands.
                        (EnterTransition.None togetherWith ExitTransition.None).using(androidx.compose.animation.SizeTransform(clip = true))
                    } else {
                        (fadeIn(KalenaMotion.enter(KalenaMotion.MEDIUM, 60)) + slideInVertically(KalenaMotion.enter()) { it / 3 }) togetherWith
                            fadeOut(KalenaMotion.exit(140))
                    }
                },
                modifier = Modifier.weight(1f),
                label = "nowPlayingText",
            ) { s ->
                // Each line fades on its own ([delay]: the artist's, after the title's).
                fun Modifier.fade(delay: Int): Modifier = if (!reform) this else animateEnterExit(
                    enter = if (calm) fadeIn(tween(ImmersiveMotion.CALM_FADE_MS)) else fadeIn(tween(ImmersiveMotion.TEXT_IN_MS, ImmersiveMotion.TEXT_IN_DELAY + delay, ImmersiveMotion.EaseInOut)),
                    exit = if (calm) fadeOut(tween(ImmersiveMotion.CALM_FADE_MS)) else fadeOut(tween(ImmersiveMotion.TEXT_OUT_MS, easing = ImmersiveMotion.EaseInOut)),
                )
                // Galaxy: title and artists move together, one copy at a time (Jorge, 11-nov).
                androidx.compose.runtime.CompositionLocalProvider(
                    com.rubengb.kalena.ui.components.LocalMarqueeSync provides
                        (if (LocalGalaxyPlayer.current) com.rubengb.kalena.ui.components.rememberMarqueeSync(s.title + s.artistLine) else null),
                ) {
                Column {
                    // Galaxy (Jorge's note of 22-oct, G8): long texts move to the left in a loop, faded at the edges.
                    if (LocalGalaxyPlayer.current) com.rubengb.kalena.ui.components.MarqueeText(
                        s.title,
                        MaterialTheme.typography.headlineSmall,
                        Color.White,
                    ) else Text(
                        s.title,
                        style = titleStyle,
                        color = onText,
                        maxLines = 1,
                        modifier = Modifier
                            .fade(0)
                            .basicMarquee(),
                    )
                    // Jorge, 10-nov: the title does nothing; the artist goes to their page (a short
                    // list to choose with several).
                    com.rubengb.kalena.ui.components.PlayerArtistLine(
                        artists = s.artists,
                        fallback = s.artistLine,
                        style = MaterialTheme.typography.titleMedium,
                        color = onTextSoft,
                        marquee = LocalGalaxyPlayer.current,
                        modifier = Modifier.fade(ImmersiveMotion.ARTIST_DELAY),
                    )
                }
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
                    tint = onText,
                    activeTint = if (material) MaterialTheme.colorScheme.primary else Sonora.colors.accent,
                    burst = if (LocalReform.current) LocalCoverSignature.current else null,
                )
            }
        }
        PlaybackBlock(state, song, file, onQuality, tight = tight)
    }
}

@Composable
private fun PlaybackBlock(
    state: PlayerUiState,
    song: Song,
    file: FileAudioInfo?,
    onQuality: () -> Unit,
    modifier: Modifier = Modifier,
    tight: Boolean = false,
    /** Shuffle and repeat beside the controls (not when the queue above already has them). */
    modes: Boolean = true,
) {
    val container = LocalAppContainer.current
    val position by container.player.position.collectAsStateWithLifecycle()
    val look = playerLook()
    val gap = LocalPlayerGap.current
    val material = Sonora.visual.material
    Column(modifier.fillMaxWidth()) {
        Spacer(Modifier.height(if (tight && Sonora.visual.galaxyNew) 12.dp else 8.dp + gap * 0.7f))
        val badge: @Composable () -> Unit = {
            // Changing with the song as Apple Music's (Jorge's video, 8-dic): the old tag goes and
            // the new one comes (this replaces Inmersivo's entrance of this pill, not to move twice).
            com.rubengb.kalena.ui.components.QualitySwap(com.rubengb.kalena.domain.model.AudioQualityFormatter.tagText(file, state.delivery), file to state.delivery) { (f, d) ->
                com.rubengb.kalena.ui.components.QualityTag(
                    f,
                    d,
                    onClick = onQuality,
                    // Material (prototype): the badge in the scheme's quiet text colour, framed.
                    content = if (material) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
                )
            }
        }
        if (song.isRadio) {
            // A live broadcast has no length: «EN DIRECTO» where the bar goes.
            LiveBadge(Modifier.dockedBlock(2), state.isPlaying)
        } else if (look.showProgressBar) {
            SeekBar(
                modifier = Modifier.dockedBlock(2),
                positionMs = position,
                durationMs = state.durationMs.takeIf { it > 0 } ?: song.durationMs,
                onSeek = container.player::seekTo,
                center = if (look.showTechInfo && !LocalGalaxyPlayer.current) badge else null,
                // Material (prototype): always the wave, in the cover's primary colour.
                style = if (material) com.rubengb.kalena.data.settings.ProgressStyle.WAVE else look.progressStyle,
                color = if (material) MaterialTheme.colorScheme.primary else Color.White,
                playing = state.isPlaying,
                galaxy = if (LocalGalaxyPlayer.current) rememberArtworkColors(song.artwork).bars else null,
                // Inmersivo: one bar only (reform of 26-oct), in the cover's colour (white with the setting off).
                fadedTip = if (LocalReform.current) LocalPlayerAccent.current ?: Color.White else null,
                // Inmersivo: the row of times as tall as the quality pills even before they come, so
                // the controls below never move when they do (reform of 27-oct, §1).
                timesMinHeight = if (LocalReform.current && look.showTechInfo) com.rubengb.kalena.ui.components.QUALITY_PILL_HEIGHT else 0.dp,
            )
        } else if (look.showTechInfo && !LocalGalaxyPlayer.current) {
            Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) { badge() }
        }
        // With Galaxy's lyrics bar: closer to the controls (Jorge, 10-nov).
        Spacer(Modifier.height(if (tight) 6.dp + gap * 0.4f else 14.dp + gap))
        if (material) {
            com.rubengb.kalena.ui.material.MaterialTransport(
                state = state,
                onPrevious = if (song.isRadio) container.player::previousSong else container.player::previous,
                onPlayPause = container.player::togglePlayPause,
                onNext = container.player::next,
                modifier = Modifier.dockedBlock(3),
                scale = look.controlsSize.factor * LocalMaterialControlsScale.current,
                scrub = !song.isRadio,
            )
            return@Column
        }
        TransportControls(
            modifier = Modifier.dockedBlock(3),
            scale = look.controlsSize.factor,
            showShuffleRepeat = modes && look.showShuffleRepeat && !song.isRadio,
            state = state,
            onShuffle = { container.player.setShuffle(!state.shuffle) },
            onPrevious = if (song.isRadio) container.player::previousSong else container.player::previous,
            onPlayPause = container.player::togglePlayPause,
            onNext = container.player::next,
            onRepeat = container.player::cycleRepeat,
            accent = LocalPlayerAccent.current,
            // Not a station, not in the car (Coche is not touched).
            scrub = !song.isRadio && look.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) != com.rubengb.kalena.data.settings.ScreenMode.CAR,
        )
    }
}

/**
 * Galaxy's player (Jorge, 30-dic, option A): the title, the bar and the controls in one glass card over the
 * aurora. Elsewhere, as they were.
 */
/** Frosted glass over the full player's background (its own blur source), as the tab bar's. */
@Composable
private fun Modifier.liquidGlassOver(shape: androidx.compose.ui.graphics.Shape): Modifier =
    // Dark glass in both themes: the player's text is white over its aurora (the light theme's white glass hid it).
    liquidGlass(shape, state = com.rubengb.kalena.ui.theme.LocalPlayerHaze.current, tint = Color(0xFF26262B))

@Composable
private fun GalaxyControlsCard(content: @Composable () -> Unit) {
    if (!LocalGalaxyPlayer.current || !Sonora.visual.galaxyNew) { content(); return }
    val shape = RoundedCornerShape(28.dp)
    // (Docked: it comes in with its blocks, never an empty glass first.)
    Box(Modifier.fillMaxWidth().dockedBlock(2).padding(top = 8.dp).liquidGlassOver(shape).padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { content() }
}

@Composable
private fun BottomActions(
    panel: PlayerPanel,
    onPanel: (PlayerPanel) -> Unit,
    onQuality: () -> Unit,
    showPanelToggles: Boolean = true,
    /** The queue button (not in the tablet's side panel, Rubén 15-oct). */
    showQueue: Boolean = showPanelToggles,
    showLyricsButton: Boolean = true,
) {
    val container = LocalAppContainer.current
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val look = playerLook()
    if (Sonora.visual.material) {
        // Material (prototype): shuffle, where it sounds, the queue and repeat under the group; the
        // lyrics open from their card.
        val st by container.player.state.collectAsStateWithLifecycle()
        val radio = st.current?.let { com.rubengb.kalena.data.radio.Radio.isRadio(it.id) } == true
        com.rubengb.kalena.ui.material.MaterialExtras(
            state = st,
            onShuffle = { container.player.setShuffle(!st.shuffle) },
            onOutput = onQuality,
            onQueue = if (showQueue) ({ onPanel(PlayerPanel.QUEUE) }) else null,
            onRepeat = container.player::cycleRepeat,
            showShuffleRepeat = look.showShuffleRepeat && !radio,
            modifier = Modifier.dockedBlock(4).padding(top = 16.dp),
        )
        return
    }
    if (LocalGalaxyPlayer.current && Sonora.visual.galaxyNew) {
        GalaxyActionsPill(panel, onPanel, onQuality, showLyrics = showPanelToggles && showLyricsButton && look.showLyrics, showQueue = showPanelToggles && showQueue)
        return
    }
    Row(
        Modifier.fillMaxWidth().dockedBlock(4).padding(top = 12.dp + LocalPlayerGap.current),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showPanelToggles && showLyricsButton && look.showLyrics) {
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
        val reform = LocalReform.current
        if ((look.showOutputChip || controlling != null) && reform) {
            OutputPill(
                icon = icon,
                label = label,
                color = if (controlling != null) Sonora.colors.accent else Color.White,
                kind = if (controlling != null) null else device?.kind,
                remote = controlling != null,
                songKey = LocalAppContainer.current.player.state.collectAsStateWithLifecycle().value.current?.id,
                onClick = onQuality,
                modifier = Modifier.weight(1f, fill = false),
            )
        } else if (look.showOutputChip || controlling != null) Row(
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

/** Galaxy's player (option A): «Letra», where it sounds and «Cola» in one glass pill, centred. */
@Composable
private fun GalaxyActionsPill(panel: PlayerPanel, onPanel: (PlayerPanel) -> Unit, onOutput: () -> Unit, showLyrics: Boolean, showQueue: Boolean) {
    val container = LocalAppContainer.current
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val controlling by container.connect.controlling.collectAsStateWithLifecycle()
    val device = diagnostics.device
    val (icon, label) = controlling?.let { connectDeviceIcon(it) to it.name } ?: outputChip(device?.kind, device?.name)
    // «Mostrar salida de audio» off: no output (unless it sounds on another device); nothing at all, no pill.
    val output = playerLook().showOutputChip || controlling != null
    if (!showLyrics && !showQueue && !output) return
    // As wide as the card above it (Jorge, 31-dic); «Letra» and «Cola» always whole, the device's name in the
    // room left, looping when long (it pushed «Cola» out: «C…»).
    Row(
        Modifier.fillMaxWidth().dockedBlock(4).padding(top = 12.dp + LocalPlayerGap.current * 0.6f).height(46.dp)
            // Dark under the glass card of the controls (the balance of 31-dic: never two of a kind in a row).
            .clip(RoundedCornerShape(50)).background(Color(0xE01C1C20)).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable
        fun Item(i: ImageVector, text: String, on: Boolean, desc: String, m: Modifier, onClick: () -> Unit) {
            val tint = if (on) Sonora.colors.accent else Color.White.copy(alpha = 0.9f)
            Row(
                m.height(44.dp).clip(RoundedCornerShape(50)).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Icon(i, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                com.rubengb.kalena.ui.components.MarqueeText(text, MaterialTheme.typography.labelLarge, tint, Modifier.weight(1f, fill = false))
            }
        }
        if (showLyrics) Item(Icons.Rounded.FormatQuote, "Letra", panel == PlayerPanel.LYRICS, if (panel == PlayerPanel.LYRICS) "Ocultar letra" else "Mostrar letra", Modifier) { onPanel(PlayerPanel.LYRICS) }
        if (output) Item(icon, label, controlling != null, if (controlling != null) "Sonando en $label" else "Elegir dispositivo de salida: $label", Modifier.weight(1f), onOutput)
        else Spacer(Modifier.weight(1f))
        if (showQueue) Item(Icons.AutoMirrored.Rounded.QueueMusic, "Cola", panel == PlayerPanel.QUEUE, if (panel == PlayerPanel.QUEUE) "Ocultar cola" else "Mostrar cola", Modifier) { onPanel(PlayerPanel.QUEUE) }
    }
}

/**
 * Inmersivo's audio output (Rubén's reform, 26-oct): a glass pill (white ≈ 20 %, no edge). A new
 * output turns its icon into the new one while the text changes; plugging in headphones or a
 * Bluetooth device makes it beat once and let go a soft wave. It comes in after the quality pill
 * when the song changes.
 */
@Composable
private fun OutputPill(
    icon: ImageVector,
    label: String,
    color: Color,
    kind: OutputKind?,
    remote: Boolean,
    songKey: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val calm = Sonora.visual.reduceMotion
    val beat = remember { Animatable(1f) }
    var lastKind by remember { mutableStateOf(kind) }
    LaunchedEffect(kind) {
        val before = lastKind
        lastKind = kind
        val plugged = kind == OutputKind.WIRED || kind == OutputKind.BLUETOOTH || kind == OutputKind.USB
        if (calm || before == kind || !plugged) return@LaunchedEffect
        beat.snapTo(0f)
        beat.animateTo(1f, tween(700, easing = androidx.compose.animation.core.LinearEasing))
    }
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .pillEntrance(songKey, 1)
            .drawBehind {
                // The soft wave: the pill's outline growing and fading.
                val t = beat.value
                if (t < 1f) {
                    val grow = 14.dp.toPx() * t
                    drawRoundRect(
                        color.copy(alpha = 0.45f * (1f - t)),
                        topLeft = androidx.compose.ui.geometry.Offset(-grow, -grow),
                        size = androidx.compose.ui.geometry.Size(size.width + grow * 2, size.height + grow * 2),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2 + grow),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
                    )
                }
            }
            .graphicsLayer {
                // One beat: up to 1.1 and back in the first third.
                val t = beat.value
                val k = if (t < 0.3f) 1f + 0.1f * kotlin.math.sin(t / 0.3f * Math.PI.toFloat()) else 1f
                scaleX = k
                scaleY = k
            }
            .clip(shape)
            .background(Color.White.copy(alpha = com.rubengb.kalena.ui.components.GLASS_FILL))
            .clickable(role = Role.Button, onClickLabel = "Elegir dispositivo de salida", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.rubengb.kalena.ui.components.SwapIcon(icon, tint = color, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        AnimatedContent(
            targetState = label,
            transitionSpec = { if (calm) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "outputLabel",
        ) { text ->
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { contentDescription = if (remote) "Sonando en $text" else text },
            )
        }
    }
}

/** Where it sounds, in words (Galaxy's chip, and Material's line under its buttons). */
internal fun outputLabel(kind: OutputKind?, name: String?): String = outputChip(kind, name).second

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
        QueuePanel(state, modifier, showCurrent = true)
        return
    }
    val reform = LocalReform.current
    val calm = Sonora.visual.reduceMotion
    Column(modifier) {
        TabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
            contentColor = Color.White,
            divider = {},
            indicator = { positions ->
                if (reform && !calm) {
                    // Inmersivo (Rubén's reform, 26-oct): the indicator slides to the new tab with a small bounce.
                    val target = positions[tab]
                    val left by androidx.compose.animation.core.animateDpAsState(
                        target.left + (target.width - 32.dp) / 2,
                        spring(dampingRatio = 0.55f, stiffness = 420f),
                        label = "tabIndicator",
                    )
                    Box(Modifier.fillMaxWidth().wrapContentWidth(Alignment.Start).offset(x = left)) {
                        TabRowDefaults.PrimaryIndicator(color = Sonora.colors.accent, width = 32.dp)
                    }
                } else {
                    TabRowDefaults.PrimaryIndicator(Modifier.tabIndicatorOffset(positions[tab]), color = Sonora.colors.accent, width = 32.dp)
                }
            },
        ) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Letra") }, selectedContentColor = Color.White, unselectedContentColor = Color.White.copy(alpha = 0.5f))
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Cola") }, selectedContentColor = Color.White, unselectedContentColor = Color.White.copy(alpha = 0.5f))
        }
        val content: @Composable (Int) -> Unit = { t ->
            if (t == 0) {
                // Down to the bottom edge of the screen (below the margin and the navigation bar).
                LyricsPanel(
                    song,
                    Modifier.fillMaxSize().extendLyricsBelow(
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp,
                    ),
                    PaddingValues(0.dp),
                )
            } else QueuePanel(state, Modifier.fillMaxSize(), showCurrent = true)
        }
        if (reform) {
            // Inmersivo: the old page leaves to one side and the new one comes from the other, the
            // way of the change (≈ 380 ms).
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    if (calm) fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                    else (androidx.compose.animation.slideInHorizontally(tween(TAB_MS, easing = KalenaMotion.Decelerate)) { w -> dir * w / 3 } + fadeIn(tween(TAB_MS))) togetherWith
                        (androidx.compose.animation.slideOutHorizontally(tween(TAB_MS, easing = KalenaMotion.Decelerate)) { w -> -dir * w / 3 } + fadeOut(tween(TAB_MS * 2 / 3, delayMillis = TAB_MS / 3)))
                },
                modifier = Modifier.weight(1f),
                label = "sideTab",
            ) { t -> content(t) }
        } else Box(Modifier.weight(1f)) { content(tab) }
    }
}

/** Inmersivo's tabs Letra / Cola: how long the change of page takes. */
private const val TAB_MS = 380

/** Tablet: what the side panel gives the player ([FullPlayer] with [FullPlayer]'s `docked`). */
class DockedPanel(
    /** Null: no full-screen view (the radio on a tablet, Jorge, 4-nov). */
    val onFullScreen: (() -> Unit)?,
    /** While it grows out of the mini-player, its texts and controls fade in. */
    val contentAlpha: () -> Float,
    /** While the cover travels from the mini-player, the panel's own cover is hidden. */
    val coverHidden: () -> Boolean,
    /** Inmersivo: each block (0 top bar, 1 title, 2 bar, 3 controls, 4 bottom row) comes in on its own. */
    val blockAlpha: ((Int) -> Float)? = null,
)

/** The docked panel's block [i] fading in on its own as the panel unfolds (Inmersivo); nothing elsewhere. */
@Composable
internal fun Modifier.dockedBlock(i: Int): Modifier {
    val block = LocalDockedPanel.current?.blockAlpha ?: return this
    return this.graphicsLayer {
        val a = block(i)
        alpha = a
        translationY = (1f - a) * 10.dp.toPx()
    }
}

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
    onFullScreen: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** While it grows out of the mini-player, its texts and controls fade in. */
    contentAlpha: () -> Float = { 1f },
    /** While the cover travels from the mini-player, the panel's own cover is hidden. */
    coverHidden: () -> Boolean = { false },
    /** Inmersivo: its blocks come in one after the other (see [DockedPanel.blockAlpha]). */
    blockAlpha: ((Int) -> Float)? = null,
) {
    val morph = LocalPlayerMorph.current
    val docked = remember(onFullScreen, contentAlpha, coverHidden, blockAlpha) { DockedPanel(onFullScreen, contentAlpha, coverHidden, blockAlpha) }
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

/**
 * A radio station's «bar» (Jorge's list of 26-oct): no length and nothing to seek, so a red dot
 * and «EN DIRECTO», the dot beating while it sounds.
 */
@Composable
internal fun LiveBadge(modifier: Modifier, playing: Boolean) {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "live")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = if (playing && !Sonora.visual.reduceMotion) 0.3f else 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "liveDot",
    )
    Box(modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 6.dp)
                .semantics(mergeDescendants = true) { contentDescription = "En directo" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).graphicsLayer { this.alpha = alpha }.clip(CircleShape).background(Color(0xFFFF4D4D)))
            Spacer(Modifier.width(8.dp))
            Text("EN DIRECTO", style = MaterialTheme.typography.labelMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, letterSpacing = androidx.compose.ui.unit.TextUnit(1.2f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Color.White)
        }
    }
}

/** A station's ⋮ in Galaxy (3.3.0): the sleep timer, and «Tus emisoras» (add or take away). */
@Composable
private fun RadioActionsSheet(song: Song, onDismiss: () -> Unit, onTimer: () -> Unit) {
    val container = com.rubengb.kalena.ui.navigation.LocalAppContainer.current
    val messenger = com.rubengb.kalena.ui.navigation.LocalMessenger.current
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    val kalena by container.radio.kalena.collectAsStateWithLifecycle()
    val timer by container.sleepTimer.state.collectAsStateWithLifecycle()
    val uuid = com.rubengb.kalena.data.radio.Radio.uuidOf(song.id)
    val pinned = stations.any { it.uuid == uuid }
    val station = remember(stations, kalena, uuid) { container.radio.known(uuid) }
    com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, com.rubengb.kalena.ui.components.SheetHeader.Picture(song.artwork, song.title, "Radio en directo")) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            com.rubengb.kalena.ui.components.SheetAction(androidx.compose.material.icons.Icons.Rounded.Timer, sleepTimerLabel(timer), onTimer)
            if (station != null) com.rubengb.kalena.ui.components.SheetAction(
                androidx.compose.material.icons.Icons.Rounded.PushPin,
                if (pinned) "Quitar de Tus emisoras" else "Añadir a Tus emisoras",
            ) {
                if (pinned) { container.radio.remove(station.uuid); messenger.show("${station.shownName} quitada de tus emisoras") }
                else { container.radio.add(station); messenger.show("${station.shownName} añadida a tus emisoras") }
                onDismiss()
            }
        }
    }
}

/**
 * The playing cover's side last measured for each player layout (3.3.5): the lyrics' card under
 * it takes that width from its first frame instead of jumping when the cover is measured.
 */
internal object CoverSideMemo {
    private val sides = HashMap<String, androidx.compose.ui.unit.Dp>()
    operator fun get(key: String): androidx.compose.ui.unit.Dp = sides[key] ?: androidx.compose.ui.unit.Dp.Unspecified
    operator fun set(key: String, side: androidx.compose.ui.unit.Dp) { sides[key] = side }
}

/**
 * The settings as the player uses them: in Coche, never lyrics (Jorge, 6-dic: «quitar Letra» in the
 * car; the panel, the line under the cover and its button), whatever «Mostrar letras» says.
 */
@Composable
private fun playerLook(): com.rubengb.kalena.data.settings.AppSettings {
    val saved by LocalAppContainer.current.settings.settings.collectAsStateWithLifecycle()
    val car = saved.effectiveScreenMode(androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600) ==
        com.rubengb.kalena.data.settings.ScreenMode.CAR
    return if (car && saved.showLyrics) saved.copy(showLyrics = false) else saved
}

/** A panel to open the player on, asked for once by whoever opens it (the car's «Cola»). */
object PlayerOpening {
    @Volatile private var next: PlayerPanel? = null
    fun ask(panel: PlayerPanel) { next = panel }
    fun take(): PlayerPanel? = next.also { next = null }
}

/** How far the player shrinks while the back swipe is held (Material's `BACK_PEEK`, 3.7.0). */
private const val GALAXY_BACK_PEEK = 0.22f

/**
 * The full player's predictive back (Galaxy and Kalena; Material has its own in `MaterialPlayer`).
 * Gone from the screen mid-gesture (panel ⇄ whole screen, the song over): not the user turning back,
 * so the player is not opened again.
 */
@Composable
private fun GalaxyPredictiveBack(onCollapse: () -> Unit) {
    val morph = LocalPlayerMorph.current
    val onScreen = remember { booleanArrayOf(true) }
    androidx.compose.runtime.DisposableEffect(Unit) { onScreen[0] = true; onDispose { onScreen[0] = false } }
    // Only while open and staying open: a second back while it closes would lift it again and leave it
    // stopped part way (review of 21-dic).
    androidx.activity.compose.PredictiveBackHandler(enabled = morph.progress.targetValue == 1f) { events ->
        try {
            if (!morph.reduceMotion) events.collect { e ->
                morph.progress.snapTo(1f - GALAXY_BACK_PEEK * androidx.compose.animation.core.LinearOutSlowInEasing.transform(e.progress))
            } else events.collect { }
            onCollapse()
        } catch (c: kotlin.coroutines.cancellation.CancellationException) {
            if (onScreen[0]) morph.settle(true, 0f)
            throw c
        }
    }
}
