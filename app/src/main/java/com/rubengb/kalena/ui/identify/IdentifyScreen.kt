package com.rubengb.kalena.ui.identify

import com.rubengb.kalena.ui.home.oneUiGlass
import android.Manifest
import kotlinx.coroutines.sync.withPermit
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.rubengb.kalena.domain.model.Song
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SearchOff
import com.rubengb.kalena.ui.components.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import com.rubengb.kalena.ui.components.DropdownMenuItem
import androidx.compose.material3.Icon
import com.rubengb.kalena.ui.components.IconButton
import androidx.compose.material3.MaterialTheme
import com.rubengb.kalena.ui.components.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.recognition.RecognitionError
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.data.recognition.SpotifyCheck
import com.rubengb.kalena.ui.components.ConfirmDialog
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.KalenaMotion
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.launch
import androidx.lifecycle.repeatOnLifecycle

/**
 * "Identificar canción": on the user's request, listens about 10 seconds with the microphone
 * and shows the identified song, with its Spotify link when the provider returned a valid one
 * for that song. Built from Kalena's own pieces (top bar, frosted glass, theme colours,
 * motion). On a wide screen (Tablet) the listening area and the result sit side by side.
 * It never starts listening by itself (not even when Android restores the screen), and
 * leaving it stops the microphone and the request.
 */
@Composable
fun IdentifyScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val vm: IdentifyViewModel = viewModel {
        IdentifyViewModel(
            container.songRecognition,
            container.auddTokens,
            container.recognitionTrialLog,
            container.identifyHistory,
            syncHistory = { container.appScope.launch { container.identifyHistorySync.sync() } },
            findInLibrary = { song ->
                com.rubengb.kalena.data.recognition.LibraryMatch.best(
                    song,
                    container.library.songsTitled(com.rubengb.kalena.data.recognition.LibraryMatch.searchTerm(song)),
                )
            },
        )
    }
    val rawState by vm.state.collectAsStateWithLifecycle()
    val configured by vm.configured.collectAsStateWithLifecycle()
    val trialCount by vm.trialCount.collectAsStateWithLifecycle()
    val history by vm.historyItems.collectAsStateWithLifecycle()
    val tokenSaveFailed by vm.tokenSaveFailed.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Without a token there is nothing to start: the screen asks for it.
    val state = if (configured == false && (rawState is IdentifyUiState.Idle || rawState is IdentifyUiState.NotConfigured)) {
        IdentifyUiState.NotConfigured
    } else {
        rawState
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val activity = context.findActivity()
        val permanentlyDenied = !granted && activity != null &&
            !activity.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
        vm.onPermissionResult(granted, permanentlyDenied)
    }
    // Leaving the screen stops listening at once (and any preview).
    DisposableEffect(Unit) { onDispose { vm.cancel() } }
    val screenMessenger = LocalMessenger.current
    // (In Material the song's window says it, over this screen.)
    val saysIt = com.rubengb.kalena.ui.theme.Sonora.visual.material
    val preview = remember { PreviewPlayer(context) { if (!saysIt) screenMessenger.show("No se pudo reproducir la vista previa") } }
    DisposableEffect(Unit) { onDispose { preview.release() } }
    // A preview never keeps sounding when Kalena goes to the background.
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) preview.stop()
            // Back on screen: bring in what the other devices identified meanwhile.
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) vm.refreshHistory()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // While the screen is on view, a song identified on the other device shows up within half a minute.
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                kotlinx.coroutines.delay(HISTORY_REFRESH_MS)
                vm.refreshHistory()
            }
        }
    }

    /** The user's explicit action: asks for the microphone first if needed, then listens. */
    val startListening: () -> Unit = {
        // The microphone must not hear a preview.
        preview.stop()
        val s = state
        when {
            s is IdentifyUiState.NeedsPermission && s.permanentlyDenied -> context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
                permission.launch(Manifest.permission.RECORD_AUDIO)
            else -> vm.start()
        }
    }
    // The system's back gesture leaves the screen as always; while listening it also stops the microphone.
    androidx.activity.compose.BackHandler(enabled = state.isBusy()) {
        vm.cancel()
        navigator.back()
    }

    // The content scrolls under the floating bottom bar and mini-player, like every other screen:
    // the bottom space goes inside the scroll, not around it.
    val bottomSpace = contentPadding.calculateBottomPadding() + 12.dp
    val found = state as? IdentifyUiState.Found
    val mine = MineActions(
        // The preview stops: the song itself takes over.
        play = { song ->
            preview.stop()
            container.player.play(listOf(song), 0, com.rubengb.kalena.domain.model.PlaybackContext(com.rubengb.kalena.domain.model.ContextType.SONG, song.id, song.title))
        },
        openAlbum = { id -> preview.stop(); navigator.openAlbum(id) },
    )
    // Galaxy (3.6.25, Jorge, 4-dic): Galaxia's glows behind the button instead of the green waves.
    val galaxy = com.rubengb.kalena.ui.theme.Sonora.visual.galaxy && !com.rubengb.kalena.ui.theme.Sonora.visual.material
    val anchor = remember { GlowAnchor() }
    // Material (3.13.5, Rubén, 24-dic): a song found, or touched in the list, opens in its window;
    // the search stays behind as it was, ready for another. Galaxy too since 3.13.10 (Jorge, 24-dic:
    // «Cristal»), the same window with its own look.
    val windows = com.rubengb.kalena.ui.theme.Sonora.visual.material || galaxy
    var opened by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = androidx.compose.runtime.saveable.Saver<IdentifyHistory.Item?, String>(
        save = { it?.let { i -> kotlinx.serialization.json.Json.encodeToString(IdentifyHistory.Item.serializer(), i) } ?: "" },
        restore = { t -> t.takeIf { it.isNotEmpty() }?.let { kotlinx.serialization.json.Json.decodeFromString(IdentifyHistory.Item.serializer(), it) } },
    )) { mutableStateOf<IdentifyHistory.Item?>(null) }
    // Where the window grows from: the button that heard it, or the cover touched.
    val orbAt = remember { arrayOfNulls<androidx.compose.ui.geometry.Rect>(1) }
    var rowFrom by remember { mutableStateOf<com.rubengb.kalena.ui.material.GrowFrom?>(null) }
    val toShow = if (!windows) null else found?.song?.let { IdentifyHistory.Item(0, it.title, it.artist, it.album, it.releaseDate, it.artworkUrl, it.isrc, null, it.previewUrl) } ?: opened
    if (toShow != null) androidx.compose.runtime.key(toShow.title, toShow.artist) {
        if (galaxy) GalaxySongWindow(toShow, preview, found?.inLibrary, onPlay = mine.play, onAlbum = mine.openAlbum, onDismiss = { opened = null; vm.seen() })
        else com.rubengb.kalena.ui.material.MaterialSongWindow(toShow, preview, found?.inLibrary, onPlay = mine.play, onAlbum = mine.openAlbum, onDismiss = { opened = null; vm.seen() },
            from = if (found != null) orbAt[0]?.let { com.rubengb.kalena.ui.material.GrowFrom(it, 0.5f) } else rowFrom)
    }
    if (windows) {
        // Kalena's own music stops while the microphone listens, not to identify itself, and goes on after.
        val busy = state.isBusy()
        DisposableEffect(busy) {
            if (busy) container.player.hushWhileListening()
            onDispose { if (busy) container.player.endHush() }
        }
    }
    val main: @Composable (Boolean) -> Unit = { wide ->
        Main(
            if (windows && state is IdentifyUiState.Found) IdentifyUiState.Idle else state, wide, onStart = startListening, onCancel = vm::cancel, onSaveToken = vm::saveToken, tokenSaveFailed = tokenSaveFailed, preview = preview,
            mine = mine, anchor = anchor.takeIf { galaxy }, orbAt = orbAt,
        )
    }
    // Tablet (Jorge, 11-nov): the history stays beside while listening (on the phone it would push
    // the button away, so there it still steps aside).
    val lists: @Composable (Boolean) -> Unit = { wide ->
        if (history.isNotEmpty() && (wide || !state.isBusy())) {
            // (Opened while it listens: it stops, not to hear the preview.)
            if (windows && !galaxy) com.rubengb.kalena.ui.material.MaterialIdentified(
                history, onOpen = { item, from -> vm.cancel(); preview.stop(); rowFrom = from; opened = item },
                onPlay = mine.play, onAlbum = mine.openAlbum, onRemove = vm::removeFromHistory, onClear = vm::clearHistory,
            ) else HistorySection(history, preview, highlighted = found?.song, mine = mine, onRemove = vm::removeFromHistory, onClear = vm::clearHistory,
                onOpen = if (windows) { item -> vm.cancel(); preview.stop(); opened = item } else null)
        }
        if (configured == true && vm.trialPhase && !state.isBusy()) {
            Spacer(Modifier.height(24.dp))
            TrialSection(trialCount, export = vm::exportTrialLog, onClear = vm::clearTrialLog, onForgetToken = vm::forgetToken)
        }
    }
    // The glows over the whole screen (under the status bar too): never cut at a column's edge.
    // Galaxy's new look: dark in both themes, as Ajustes (the aurora and its white waves are for a dark page).
    val darkPage = galaxy && Sonora.visual.galaxyNew
    androidx.compose.runtime.CompositionLocalProvider(
        com.rubengb.kalena.ui.theme.LocalSonoraColors provides if (darkPage) com.rubengb.kalena.ui.theme.DarkSonoraColors.copy(accent = Sonora.colors.accent) else Sonora.colors,
    ) {
    Box(Modifier.fillMaxSize()) {
    // Galaxy's new look (option A, Jorge 31-dic): the aurora of what plays behind, as the other pages; the
    // button over it in glass with its waves. The old Galaxy keeps its glows.
    if (galaxy && Sonora.visual.galaxyNew) {
        val playing by container.player.state.collectAsStateWithLifecycle()
        com.rubengb.kalena.ui.theme.CoverAurora(playing.current?.artwork, paused = com.rubengb.kalena.ui.theme.coverAuroraPaused())
    } else if (galaxy) GalaxyGlowLayer(state, found?.song?.artworkUrl, anchor)
    BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding()) {
        val wide = maxWidth >= 700.dp && maxWidth > maxHeight
        // Nothing to put on the right (no history yet): the button in the middle, not in the left
        // half beside an empty one (Material's audit, 13-nov). Galaxy as it was.
        // Not by whether it is listening (independent review, 15-nov): the trial block steps aside
        // while listening, and the button jumped from the left half to the middle on «Escuchar».
        val nothingBeside = com.rubengb.kalena.ui.theme.Sonora.visual.material && history.isEmpty() &&
            !(configured == true && vm.trialPhase)
        if (wide && nothingBeside) {
            Column(Modifier.fillMaxSize()) {
                TopRow(Modifier.padding(horizontal = 20.dp))
                Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = bottomSpace), contentAlignment = Alignment.Center) {
                    Column(Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        main(true)
                    }
                }
            }
        } else if (wide) {
            // Tablet: the button (or the song found) on the left, the history on the right.
            Column(Modifier.fillMaxSize()) {
                TopRow(Modifier.padding(horizontal = 20.dp))
                Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 40.dp), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight().padding(bottom = bottomSpace), contentAlignment = Alignment.Center) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                            main(true)
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = bottomSpace)) {
                        lists(true)
                    }
                }
            }
        } else {
            // Móvil: the same, one under the other.
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = bottomSpace),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TopRow()
                Spacer(Modifier.height(8.dp))
                main(false)
                Spacer(Modifier.height(28.dp))
                lists(false)
            }
        }
    }
    }
    }
}

/**
 * Galaxy's glows behind the whole screen, on their own (3.6.25): what changes on every frame (the
 * button's place while scrolling, the glide to the result) is read only while drawing.
 */
@Composable
private fun GalaxyGlowLayer(state: IdentifyUiState, artworkUrl: String?, anchor: GlowAnchor) {
    val origin = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val reduceMotion = Sonora.visual.reduceMotion
    val mood = when (state) {
        is IdentifyUiState.Listening -> GlowMood.LISTENING
        is IdentifyUiState.Preparing, is IdentifyUiState.Identifying -> GlowMood.WORKING
        is IdentifyUiState.Found -> GlowMood.FOUND
        else -> GlowMood.REST
    }
    val cover = com.rubengb.kalena.ui.theme.rememberKnownUrlColors(artworkUrl)
    // From the button to the result (and back) gliding, never a jump; with «Reducir movimiento», at once.
    val toResult = androidx.compose.animation.core.animateFloatAsState(
        if (mood == GlowMood.FOUND) 1f else 0f,
        if (reduceMotion) androidx.compose.animation.core.snap() else tween(GalaxyGlows.COLOUR_MS, easing = FastOutSlowInEasing),
        label = "idGlowToResult",
    )
    // Back on the screen with a song found, the button was never drawn: its size on this screen.
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val spare = with(density) {
        val wide = config.screenWidthDp >= 700 && config.screenWidthDp > config.screenHeightDp
        ((if (wide) 230.dp else 150.dp) * GalaxyGlows.BUTTON / 2).toPx()
    }
    GalaxyIdentifyGlows(
        mood = mood,
        level = (state as? IdentifyUiState.Listening)?.level ?: 0f,
        found = cover?.glows,
        centre = {
            val button = anchor.button?.center
            val result = anchor.result?.center
            val t = toResult.value
            val c = when {
                result == null || t == 0f -> button
                button == null -> result
                else -> androidx.compose.ui.geometry.lerp(button, result, t)
            }
            c?.minus(origin.value)
        },
        // The glows' size goes with the button's (bigger on a tablet).
        radius = { anchor.button?.width?.takeIf { it > 0f }?.div(2f) ?: spare },
        reduceMotion = reduceMotion,
        modifier = Modifier.fillMaxSize().glowOrigin { origin.value = it },
    )
}

private fun IdentifyUiState.isBusy() =
    this is IdentifyUiState.Preparing || this is IdentifyUiState.Listening || this is IdentifyUiState.Identifying

/**
 * The screen's title, the size of the other screens' titles («Buscar», «Biblioteca»; Jorge, 12
 * October). It is opened from the bottom bar, so there is no back arrow: the bar and the
 * system's back gesture leave it. In a narrow phone or with a big system font it shrinks just
 * enough to fit on one line, never cut or split.
 */
@Composable
private fun TopRow(modifier: Modifier = Modifier) {
    // Style Material (3.1.3): its screens' title, as «Biblioteca» or «Perfil»; Galaxy: ZunekiKalena.
    val base = if (Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialTitles.screen(com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT)
        else com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, TITLE)
    var scale by remember { mutableFloatStateOf(1f) }
    var fits by remember { mutableStateOf(false) }
    Text(
        TITLE,
        style = base.copy(fontSize = base.fontSize * scale),
        color = Sonora.colors.textPrimary,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { layout ->
            if (layout.didOverflowWidth && scale > MIN_TITLE_SCALE) scale = (scale - 0.04f).coerceAtLeast(MIN_TITLE_SCALE) else fits = true
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 8.dp)
            .drawWithContent { if (fits) drawContent() }
            .semantics { heading() },
    )
}

private const val TITLE = "Identificar canción"
private const val MIN_TITLE_SCALE = 0.6f

/** The button with its waves and what is happening under it, or the song found. */
@Composable
private fun Main(
    state: IdentifyUiState,
    wide: Boolean,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onSaveToken: (String) -> Unit,
    tokenSaveFailed: Boolean,
    preview: PreviewPlayer,
    mine: MineActions,
    /** Galaxy: where its glows are centred (the button, or the result); null in the other styles. */
    anchor: GlowAnchor? = null,
    /** Material: where the button is, for the song's window to grow from. */
    orbAt: Array<androidx.compose.ui.geometry.Rect?>? = null,
) {
    val springy = Sonora.visual.material && !Sonora.visual.reduceMotion
    // The library's answer arrives a moment after the result: the card takes it in place (its row
    // unfolds), never as a new state to animate to.
    val inLibrary = (state as? IdentifyUiState.Found)?.inLibrary
    AnimatedContent(
        targetState = (state as? IdentifyUiState.Found)?.copy(inLibrary = null) ?: state,
        contentKey = { if (it is IdentifyUiState.Found) "found" else if (it is IdentifyUiState.NotConfigured) "token" else "orb" },
        transitionSpec = {
            // Material (Jorge, 17-nov): the result grows out of where the button was, on a spring;
            // the button goes first, a little bigger, so the two are never read over each other.
            if (springy) {
                (fadeIn(tween(220, delayMillis = 90)) + androidx.compose.animation.scaleIn(androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 380f), initialScale = 0.82f)) togetherWith
                    (fadeOut(tween(90)) + androidx.compose.animation.scaleOut(tween(160), targetScale = 1.08f))
            } else fadeIn(KalenaMotion.enter()) togetherWith fadeOut(KalenaMotion.exit())
        },
        modifier = Modifier.fillMaxWidth(),
        label = "identifyMain",
    ) { s ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            when (s) {
                is IdentifyUiState.Found -> Box(Modifier.fillMaxWidth().onGloballyPositioned { anchor?.result = it.unclippedBounds() }) {
                    // Gone, the card is forgotten: the next song's glows never head for where it was.
                    if (anchor != null) DisposableEffect(anchor) { onDispose { anchor.result = null } }
                    FoundCard(s.song, s.spotify, wide, onRetry = onStart, preview = preview, inLibrary = inLibrary.takeIf { s.song == (state as? IdentifyUiState.Found)?.song }, mine = mine, ownGlow = anchor == null) }
                IdentifyUiState.NotConfigured -> TokenSetup(onSaveToken, tokenSaveFailed)
                else -> {
                    if (Sonora.visual.material) {
                        com.rubengb.kalena.ui.material.MaterialIdentifyOrb(
                            listening = s is IdentifyUiState.Listening,
                            working = s is IdentifyUiState.Identifying || s is IdentifyUiState.Preparing,
                            level = (s as? IdentifyUiState.Listening)?.level ?: 0f,
                            canStart = s is IdentifyUiState.Idle || s is IdentifyUiState.NoMatch || s is IdentifyUiState.Failed || s is IdentifyUiState.NeedsPermission,
                            reduceMotion = Sonora.visual.reduceMotion,
                            orbSize = if (wide) 210.dp else 140.dp,
                            icon = IdentifyIcon, iconActive = IdentifyIconFilled,
                            onTap = onStart, onPlace = { orbAt?.set(0, it) },
                        )
                    } else if (anchor != null) {
                        GalaxyIdentifyButton(
                            active = s is IdentifyUiState.Listening || s is IdentifyUiState.Identifying || s is IdentifyUiState.Preparing,
                            canStart = s is IdentifyUiState.Idle || s is IdentifyUiState.NoMatch || s is IdentifyUiState.Failed || s is IdentifyUiState.NeedsPermission,
                            level = (s as? IdentifyUiState.Listening)?.level ?: 0f,
                            orbSize = if (wide) 230.dp else 150.dp,
                            anchor = anchor,
                            onTap = onStart,
                        )
                    } else IdentifyOrb(s, if (wide) 230.dp else 150.dp, onTap = onStart)
                    Spacer(Modifier.height(if (wide) 28.dp else 20.dp))
                    StateText(s, wide, onStart = onStart, onCancel = onCancel)
                }
            }
        }
    }
}

/**
 * The round button with green waves leaving it to each side. At rest nothing moves: Kalena never
 * listens by itself, so nothing moves as if it were hearing. While it listens, each side sends out
 * arcs at a fixed rhythm (its own: 2,2 s and 2,5 s to cross); every arc keeps its size and
 * thickness and travels straight outwards at a constant speed, fading in quickly and out slowly.
 * Each arc's length is drawn at random over how loud the microphone hears, never close to the one
 * before it. The button breathes, with a soft green glow beating with it. With «Reducir
 * movimiento» the waves stay still and so does the button.
 */
@Composable
private fun IdentifyOrb(state: IdentifyUiState, orbSize: Dp, onTap: () -> Unit) {
    val colors = Sonora.colors
    val listening = state as? IdentifyUiState.Listening
    val active = listening != null || state is IdentifyUiState.Identifying || state is IdentifyUiState.Preparing
    val canStart = state is IdentifyUiState.Idle || state is IdentifyUiState.NoMatch ||
        state is IdentifyUiState.Failed || state is IdentifyUiState.NeedsPermission
    val reduceMotion = Sonora.visual.reduceMotion
    val animate = listening != null && !reduceMotion
    val level by rememberUpdatedState(listening?.level ?: 0f)
    val left = remember { WaveSide(OrbWaves.LEFT_MS, kotlin.random.Random(11)) }
    val right = remember { WaveSide(OrbWaves.RIGHT_MS, kotlin.random.Random(29)) }
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        val begin = withFrameMillis { it }
        left.reset()
        right.reset()
        while (true) {
            withFrameMillis { frame ->
                now = frame - begin
                left.emit(now, level)
                right.emit(now, level)
            }
        }
    }
    val breath = if (animate) {
        val pulse = rememberInfiniteTransition(label = "identifyBreath")
        pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(OrbWaves.BREATH_MS / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "identifyBreathValue").value
    } else 0f
    val accent = colors.accent
    // At rest (Jorge's note of 16-oct, point 8): the button bigger, using the waves' room, and no
    // waves; they come in softly when it starts listening and fade out when it ends.
    val waves by androidx.compose.animation.core.animateFloatAsState(
        if (active) 1f else 0f,
        tween(if (active) 420 else 360, easing = FastOutSlowInEasing),
        label = "identifyWaves",
    )
    val restSize = 1f + (OrbWaves.REST_GROWTH - 1f) * (1f - waves)
    Box(Modifier.size(orbSize * 1.7f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = orbSize.toPx() / 2f
            val glowR = r * (1.5f + 0.15f * breath)
            val glowAlpha = when {
                animate -> 0.16f + 0.14f * breath
                active -> 0.22f
                else -> 0.12f
            }
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = glowAlpha), Color.Transparent), center, glowR), glowR)
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            val start = r * OrbWaves.START
            val travel = r * OrbWaves.TRAVEL
            fun wave(side: Int, progress: Float, length: Float, alpha: Float) {
                val radius = r * OrbWaves.RADIUS
                val sweep = OrbWaves.MAX_SWEEP * length
                // The arc's own circle slides sideways; the arc itself never grows.
                val cx = center.x + side * (start + travel * progress - radius)
                val topLeft = Offset(cx - radius, center.y - radius)
                val startAngle = (if (side > 0) 0f else 180f) - sweep / 2
                drawArc(accent.copy(alpha = alpha * waves), startAngle, sweep, false, topLeft, Size(radius * 2, radius * 2), style = stroke)
            }
            if (animate) {
                for ((side, waves) in listOf(-1 to left, 1 to right)) {
                    waves.forEachVisible(now) { progress, length ->
                        wave(side, progress, length, OrbWaves.alpha(progress))
                    }
                }
            } else if (waves > 0f) {
                // Still («Reducir movimiento», or getting ready): a few arcs where moving ones would be.
                val strength = 0.9f
                OrbWaves.STILL.forEachIndexed { i, (progress, length) ->
                    wave(-1, progress, length, strength * OrbWaves.alpha(progress))
                    wave(1, progress, OrbWaves.STILL[(i + 1) % OrbWaves.STILL.size].second, strength * OrbWaves.alpha(progress))
                }
            }
        }
        Box(
            Modifier
                .size(orbSize)
                .graphicsLayer {
                    val scale = (1f + OrbWaves.BREATH_SCALE * breath) * restSize
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(colors.backgroundElevated)
                .border(1.dp, if (active) accent.copy(alpha = 0.45f) else colors.textPrimary.copy(alpha = 0.12f), CircleShape)
                .clickable(enabled = canStart, role = Role.Button, onClickLabel = "Identificar canción", onClick = onTap)
                .semantics { contentDescription = "Empezar a identificar" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (active) IdentifyIconFilled else IdentifyIcon,
                contentDescription = null,
                tint = if (active) accent else colors.textPrimary.copy(alpha = 0.85f),
                // The note (77 % of the icon's height) a bit over half the circle's height, the
                // same in every state; the bar's icon keeps its size.
                modifier = Modifier.size(orbSize * 0.73f),
            )
        }
    }
}

/** The values of the approved sketch. */
private object OrbWaves {
    const val LEFT_MS = 2_200L
    const val RIGHT_MS = 2_500L
    /** Arcs on screen at once on each side. */
    const val PER_SIDE = 4
    /** Longest arc (degrees) and the shortest, as a part of it. */
    const val MAX_SWEEP = 116f
    const val MIN_LENGTH = 0.25f
    /** Two arcs in a row are never closer than this (part of the longest). */
    const val MIN_STEP = 0.25f
    /** Where an arc is born and how far it goes, in button radii; the radius of its curve. */
    const val START = 1.08f
    const val TRAVEL = 1.05f
    const val RADIUS = 1.15f
    const val BREATH_MS = 900
    const val BREATH_SCALE = 0.06f
    /** At rest, without waves, the button is this much bigger (point 8: 15-20 %). */
    const val REST_GROWTH = 1.18f
    /** Quick fade in, slow fade out until the end of the way. */
    fun alpha(progress: Float): Float = (progress / 0.08f).coerceAtMost(1f) * (1f - progress).coerceIn(0f, 1f)
    /** Arcs standing still (position on the way, length). */
    val STILL = listOf(0.12f to 0.6f, 0.45f to 1f, 0.78f to 0.4f)
}

/** One side's arcs: one leaves every [crossMs] / 4, so they never catch each other up. */
private class WaveSide(private val crossMs: Long, private val random: kotlin.random.Random) {
    private val interval = crossMs / OrbWaves.PER_SIDE
    private val born = ArrayDeque<Pair<Long, Float>>()
    private var next = 0L
    private var lastDraw = -1f

    fun reset() {
        born.clear()
        next = 0L
        lastDraw = -1f
    }

    /** Sends out the arcs due by [now], each as long as chance and the [level] heard say. */
    fun emit(now: Long, level: Float) {
        while (next <= now) {
            var draw: Float
            do {
                draw = random.nextFloat()
            } while (lastDraw >= 0f && kotlin.math.abs(draw - lastDraw) < OrbWaves.MIN_STEP / (1f - OrbWaves.MIN_LENGTH))
            lastDraw = draw
            // Loud music: long arcs; silence: short ones. Chance works on top of that.
            val loudness = 0.35f + 0.65f * level.coerceIn(0f, 1f)
            val length = (OrbWaves.MIN_LENGTH + (1f - OrbWaves.MIN_LENGTH) * draw) * loudness
            born.addLast(next to length.coerceAtLeast(OrbWaves.MIN_LENGTH * 0.6f))
            next += interval
        }
        while (born.isNotEmpty() && now - born.first().first >= crossMs) born.removeFirst()
    }

    fun forEachVisible(now: Long, draw: (progress: Float, length: Float) -> Unit) {
        for ((at, length) in born) {
            val progress = (now - at).toFloat() / crossMs
            if (progress in 0f..1f) draw(progress, length)
        }
    }
}

/** What is happening, under the button: one message of its own for each case. */
@Composable
private fun StateText(state: IdentifyUiState, wide: Boolean, onStart: () -> Unit, onCancel: () -> Unit) {
    val device = if (wide) "la tablet" else "el móvil"
    Column(
        Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (state) {
            IdentifyUiState.Idle -> {
                Status("Toca para identificar", if (Sonora.visual.material) "El audio no se guarda" else "Kalena escuchará unos 10 segundos con el micrófono. El audio no se guarda.", big = wide)
            }
            IdentifyUiState.Preparing -> Status("Preparando…", "Un momento", action = "Cancelar", onAction = onCancel, outlined = true, big = wide)
            is IdentifyUiState.Listening -> {
                Status("Escuchando…", if (Sonora.visual.material) "Acerca $device a la música" else "Acerca $device a la música. El audio no se guarda.", big = wide)
                Spacer(Modifier.height(18.dp))
                val progress by animateFloatAsState(
                    if (state.totalMs > 0) 1f - state.remainingMs.toFloat() / state.totalMs else 0f,
                    tween(150, easing = LinearEasing),
                    label = "listenProgress",
                )
                com.rubengb.kalena.ui.components.LineProgress(
                    progress = { progress },
                    modifier = Modifier.width(220.dp).then(if (com.rubengb.kalena.ui.theme.Sonora.visual.material) Modifier else Modifier.height(5.dp).clip(KalenaShapes.pill)),
                    color = Sonora.colors.accent,
                    trackColor = Sonora.colors.divider,
                    stopDot = false,
                )
                Spacer(Modifier.height(22.dp))
                CancelButton(onCancel)
            }
            IdentifyUiState.Identifying -> {
                Status("Identificando…", "Un momento", big = wide)
                Spacer(Modifier.height(18.dp))
                com.rubengb.kalena.ui.components.LineProgress(
                    progress = null,
                    modifier = Modifier.width(220.dp).then(if (com.rubengb.kalena.ui.theme.Sonora.visual.material) Modifier else Modifier.height(5.dp).clip(KalenaShapes.pill)),
                    color = Sonora.colors.accent,
                    trackColor = Sonora.colors.divider,
                )
                Spacer(Modifier.height(22.dp))
                CancelButton(onCancel)
            }
            IdentifyUiState.NoMatch -> Status(
                "No se ha encontrado la canción.",
                "Prueba con la música más cerca o con menos ruido de fondo.",
                icon = Icons.Rounded.SearchOff,
                action = "Volver a intentar",
                onAction = onStart,
                big = wide,
            )
            is IdentifyUiState.NeedsPermission -> Status(
                "Kalena necesita el micrófono",
                "Kalena escucha unos segundos con el micrófono. El audio no se guarda.",
                icon = Icons.Rounded.MicOff,
                action = if (state.permanentlyDenied) "Abrir ajustes" else "Permitir micrófono",
                onAction = onStart,
                big = wide,
            )
            is IdentifyUiState.Failed -> Status(
                errorTitle(state.error),
                errorMessage(state.error),
                icon = if (state.error == RecognitionError.NO_INTERNET) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
                // With no requests left nothing more is sent: no retry button.
                action = if (state.error == RecognitionError.QUOTA_EXHAUSTED) null else "Volver a intentar",
                onAction = onStart,
                big = wide,
            )
            IdentifyUiState.NotConfigured, is IdentifyUiState.Found -> Unit
        }
    }
}

@Composable
private fun CancelButton(onCancel: () -> Unit) {
    OutlinedButton(
        onClick = onCancel,
        shape = KalenaShapes.pill,
        border = BorderStroke(1.dp, Sonora.colors.textSecondary.copy(alpha = 0.4f)),
    ) { Text("Cancelar", color = Sonora.colors.textPrimary) }
}

private fun errorTitle(error: RecognitionError): String = when (error) {
    RecognitionError.NO_INTERNET -> "Sin conexión"
    RecognitionError.TIMEOUT -> "El servicio tarda demasiado"
    RecognitionError.MICROPHONE_UNAVAILABLE -> "Micrófono no disponible"
    RecognitionError.AUTHENTICATION -> "Token de AudD no válido"
    RecognitionError.QUOTA_EXHAUSTED -> "Identificaciones agotadas"
    RecognitionError.RATE_LIMITED -> "Demasiadas identificaciones seguidas"
    RecognitionError.AUDIO_REJECTED -> "No se pudo usar la grabación"
    RecognitionError.INVALID_RESPONSE, RecognitionError.SERVICE -> "No se pudo identificar"
    RecognitionError.NOT_CONFIGURED -> "Identificador no configurado"
    RecognitionError.PERMISSION_DENIED -> "Kalena necesita el micrófono"
}

private fun errorMessage(error: RecognitionError): String = when (error) {
    RecognitionError.NO_INTERNET -> "Para identificar canciones necesitas conexión a Internet."
    RecognitionError.TIMEOUT -> "No ha llegado la respuesta a tiempo. Inténtalo de nuevo."
    RecognitionError.MICROPHONE_UNAVAILABLE -> "Otra app puede estar usando el micrófono. Ciérrala e inténtalo de nuevo."
    RecognitionError.AUTHENTICATION -> "AudD no acepta el token guardado. Revísalo en «Cambiar token»."
    RecognitionError.QUOTA_EXHAUSTED -> "Se han gastado las identificaciones disponibles en AudD. No se enviarán más hasta que cambies el token."
    RecognitionError.RATE_LIMITED -> "Espera un momento antes de volver a intentarlo."
    RecognitionError.AUDIO_REJECTED -> "El servicio no ha podido analizar el audio. Inténtalo de nuevo con la música más cerca."
    RecognitionError.INVALID_RESPONSE, RecognitionError.SERVICE -> "Ha habido un problema con el servicio de reconocimiento. Inténtalo de nuevo más tarde."
    RecognitionError.NOT_CONFIGURED -> "Falta el token de AudD."
    RecognitionError.PERMISSION_DENIED -> "Permite el acceso al micrófono para identificar canciones."
}

@Composable
private fun Status(
    title: String,
    message: String,
    icon: ImageVector? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    outlined: Boolean = false,
    /** Tablet: a larger title. */
    big: Boolean = false,
) {
    val colors = Sonora.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(32.dp))
            Spacer(Modifier.height(12.dp))
        }
        Text(
            title,
            style = (if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall).copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            if (outlined) {
                OutlinedButton(
                    onClick = onAction,
                    shape = KalenaShapes.pill,
                    border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
                ) { Text(action, color = colors.textPrimary) }
            } else {
                Button(
                    onClick = onAction,
                    shape = KalenaShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = onAccent()),
                ) { Text(action) }
            }
        }
    }
}

/** Test phase: the AudD token is typed here once and kept encrypted on this device only. */
@Composable
private fun TokenSetup(onSave: (String) -> Unit, saveFailed: Boolean) {
    val colors = Sonora.colors
    var token by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Rounded.Key, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(12.dp))
        Text("Identificador no configurado", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "Fase de prueba: escribe el token de tu cuenta de AudD (dashboard.audd.io). Se guarda cifrado solo en este dispositivo.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = token,
            onValueChange = { token = it.trim() },
            singleLine = true,
            label = { Text("Token de AudD") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        if (saveFailed) {
            Spacer(Modifier.height(8.dp))
            Text("No se pudo guardar el token. Inténtalo de nuevo.", style = MaterialTheme.typography.bodySmall, color = colors.danger, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onSave(token); token = "" },
            enabled = token.isNotBlank(),
            shape = KalenaShapes.pill,
            colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = onAccent()),
        ) { Text("Guardar") }
    }
}

/**
 * The identified song: big cover on a background tinted with its colour, title and artist, and
 * «Escuchar 30 s», «Abrir en Spotify» (only with a link that checks out) and «Identificar otra
 * canción». Only the data the provider gave.
 */
@Composable
private fun FoundCard(
    song: RecognizedSong,
    spotify: SpotifyCheck,
    wide: Boolean,
    onRetry: () -> Unit,
    preview: PreviewPlayer,
    inLibrary: Song? = null,
    mine: MineActions = MineActions(),
    /** Its own tint behind; not in Galaxy, where the screen's glows take the cover's colours. */
    ownGlow: Boolean = true,
) {
    val colors = Sonora.colors
    val context = LocalContext.current
    val tint = com.rubengb.kalena.ui.theme.rememberUrlColors(song.artworkUrl).vibrant
    val glow by androidx.compose.animation.animateColorAsState(tint, tween(500), label = "foundGlow")
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.container)
            .then(if (ownGlow) Modifier.background(Brush.radialGradient(listOf(glow.copy(alpha = 0.32f), Color.Transparent))) else Modifier)
            .padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val coverSize = if (wide) 230.dp else 200.dp
        Box(
            Modifier.size(coverSize).clip(KalenaShapes.art).background(colors.divider).border(1.dp, Color.White.copy(alpha = 0.1f), KalenaShapes.art),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(56.dp))
            if (song.artworkUrl != null) {
                coil3.compose.AsyncImage(model = song.artworkUrl, contentDescription = "Portada", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            song.title,
            style = (if (wide) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall).copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            listOfNotNull(song.artist, song.album?.takeIf { it.isNotBlank() }).joinToString(" · "),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // Test phase: the date and ISRC help to check the exact version.
        val extra = listOfNotNull(song.releaseDate?.takeIf { it.isNotBlank() }, song.isrc?.let { "ISRC $it" })
        if (extra.isNotEmpty()) {
            Text(extra.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = colors.textTertiary, textAlign = TextAlign.Center)
        }
        // 3.6.12: the user's own copy, when the library has it (it arrives a moment after the result).
        androidx.compose.animation.AnimatedVisibility(
            visible = inLibrary != null,
            enter = fadeIn(tween(220)) + androidx.compose.animation.expandVertically(tween(260)),
            exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkVertically(tween(200)),
        ) {
            inLibrary?.let { InLibraryRow(it, mine) }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
            val previewUrl = song.previewUrl
            if (previewUrl != null) {
                val playing = preview.playingUrl == previewUrl
                Button(
                    onClick = { preview.toggle(previewUrl) },
                    shape = KalenaShapes.pill,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = onAccent()),
                ) {
                    PreviewIcon(playing, playing && preview.loading, tint = onAccent(), described = false)
                    Spacer(Modifier.width(6.dp))
                    Text(if (playing) "Detener" else "Escuchar 30 s")
                }
            }
            val url = spotify.offeredUrl
            if (url != null) {
                OutlinedButton(
                    onClick = { SongLinkActions.open(context, url) },
                    shape = KalenaShapes.pill,
                    border = BorderStroke(1.dp, colors.textSecondary.copy(alpha = 0.4f)),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir en Spotify", color = colors.textPrimary)
                }
            }
        }
        if (spotify.offeredUrl == null) {
            val note = when (spotify) {
                is SpotifyCheck.Mismatch, SpotifyCheck.InvalidUrl -> "El enlace de Spotify recibido no corresponde a esta canción, así que no se muestra."
                else -> "No disponible en Spotify."
            }
            Spacer(Modifier.height(10.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onRetry) { Text("Identificar otra canción", color = colors.textSecondary) }
    }
}

/** What the «Ya la tienes» row does with the user's own copy (3.6.12). */
class MineActions(
    val play: (Song) -> Unit = {},
    val openAlbum: (String) -> Unit = {},
)

/**
 * «Ya la tienes en tu biblioteca» (3.6.12): a band tinted with the accent under the song's name,
 * with the album it is on, «Ver álbum» and «Reproducir», which plays the user's own copy. The same in every style, each with its own colours.
 */
@Composable
private fun InLibraryRow(song: Song, mine: MineActions) {
    val colors = Sonora.colors
    // Text and button one under the other: side by side, on a phone the album was left with a
    // dozen letters (the review); the album is what tells which copy it is, so it is read whole.
    Column(
        Modifier
            .padding(top = 14.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.accent.copy(alpha = 0.14f))
            .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 10.dp),
    ) {
        val albumId = song.albumId
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Ya la tienes en tu biblioteca", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary)
                val where = listOfNotNull(song.album?.takeIf { it.isNotBlank() }, song.year?.toString()).joinToString(" · ")
                if (where.isNotEmpty()) {
                    Text(where, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            if (albumId != null) {
                TextButton(onClick = { mine.openAlbum(albumId) }) { Text("Ver álbum", color = colors.textPrimary) }
            }
            Button(
                onClick = { mine.play(song) },
                shape = KalenaShapes.pill,
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = onAccent()),
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = onAccent(), modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reproducir")
            }
        }
    }
}

/** Play / stop for a preview; a small spinner while it loads. */
@Composable
private fun PreviewIcon(playing: Boolean, loading: Boolean, tint: Color = Sonora.colors.accent, described: Boolean = true) {
    when {
        loading -> com.rubengb.kalena.ui.components.Spinner(color = tint, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        playing -> Icon(Icons.Rounded.Stop, contentDescription = if (described) "Detener vista previa" else null, tint = tint)
        else -> Icon(Icons.Rounded.PlayArrow, contentDescription = if (described) "Escuchar vista previa" else null, tint = tint)
    }
}

/**
 * Songs already identified, seen again without sending anything to the service; grouped by
 * date («Hoy», «Ayer», «Esta semana»…). The song just found is highlighted at the top.
 */
@Composable
private fun HistorySection(
    items: List<IdentifyHistory.Item>,
    preview: PreviewPlayer,
    highlighted: RecognizedSong?,
    mine: MineActions,
    onRemove: (IdentifyHistory.Item) -> Unit,
    onClear: () -> Unit,
    /** Galaxy with its window (3.13.10): a touch opens the song in it, as in Material; no Spotify, no preview in the row. */
    onOpen: ((IdentifyHistory.Item) -> Unit)? = null,
) {
    val colors = Sonora.colors
    var confirmClear by remember { mutableStateOf(false) }
    val today = remember { java.time.LocalDate.now() }
    if (Sonora.visual.galaxyNew && !Sonora.visual.material) {
        // Option A (Jorge, 31-dic): one block per day, glass and colour taking turns (never two alike in a row).
        val checkSlot = items.withIndex().any { (i, it) ->
            val justFound = i == 0 && highlighted != null && it.title.equals(highlighted.title, ignoreCase = true) && it.artist.equals(highlighted.artist, ignoreCase = true)
            !justFound && com.rubengb.kalena.ui.material.libraryMatches[it.title + "|" + it.artist] != null
        }
        val days = remember(items, today) { items.withIndex().groupBy { dayGroup(it.value.time, today) }.toList() }
        val accent = colors.accent
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            days.forEachIndexed { b, (day, rows) ->
                val shape = RoundedCornerShape(24.dp)
                val ground = if (b % 2 == 0) Modifier.oneUiGlass(shape).clip(shape)
                    else Modifier.clip(shape).background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(
                        androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.62f), androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.4f))))
                androidx.compose.runtime.CompositionLocalProvider(
                    com.rubengb.kalena.ui.theme.LocalSonoraColors provides com.rubengb.kalena.ui.theme.DarkSonoraColors.copy(accent = if (b % 2 == 0) accent else Color.White),
                ) {
                    Column(Modifier.fillMaxWidth().then(ground).padding(8.dp)) {
                        Row(Modifier.fillMaxWidth().padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(day, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, modifier = Modifier.weight(1f).semantics { heading() })
                            if (b == 0) TextButton(onClick = { confirmClear = true }) { Text("Borrar", color = Color.White.copy(alpha = 0.75f)) }
                            else Spacer(Modifier.height(40.dp))
                        }
                        rows.forEach { (i, item) ->
                            val isNew = i == 0 && highlighted != null && item.title.equals(highlighted.title, ignoreCase = true) && item.artist.equals(highlighted.artist, ignoreCase = true)
                            HistoryRow(item, preview, isNew, mine, onRemove, checkSlot, onOpen)
                        }
                    }
                }
            }
        }
        if (confirmClear) ConfirmDialog(
            title = "Borrar historial",
            message = "Se borrarán todas las canciones identificadas de este dispositivo.",
            confirmLabel = "Borrar",
            onConfirm = onClear,
            onDismiss = { confirmClear = false },
        )
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Canciones identificadas",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { confirmClear = true }) { Text("Borrar", color = colors.textSecondary) }
        }
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(KalenaShapes.container)
                .background(colors.backgroundElevated)
                .padding(8.dp),
        ) {
            var group: String? = null
            // The ✓ goes left of the cover (Jorge, 8-dic: on the right it ate the title): a slot for
            // it in every row once one is yours, so the covers stay in a column.
            // (Not the row just found: its ✓ is in the card above.)
            val checkSlot = items.withIndex().any { (i, it) ->
                val justFound = i == 0 && highlighted != null && it.title.equals(highlighted.title, ignoreCase = true) && it.artist.equals(highlighted.artist, ignoreCase = true)
                !justFound && com.rubengb.kalena.ui.material.libraryMatches[it.title + "|" + it.artist] != null
            }
            items.forEachIndexed { i, item ->
                val g = dayGroup(item.time, today)
                if (g != group) {
                    group = g
                    Text(
                        g,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(start = 10.dp, top = if (i == 0) 6.dp else 12.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
                val isNew = i == 0 && highlighted != null && item.title.equals(highlighted.title, ignoreCase = true) &&
                    item.artist.equals(highlighted.artist, ignoreCase = true)
                HistoryRow(item, preview, isNew, mine, onRemove, checkSlot, onOpen)
            }
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Borrar historial",
            message = "Se borrarán todas las canciones identificadas de este dispositivo.",
            confirmLabel = "Borrar",
            onConfirm = onClear,
            onDismiss = { confirmClear = false },
        )
    }
}

internal fun dayGroup(time: Long, today: java.time.LocalDate): String {
    val day = java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(day, today)
    return when {
        days <= 0L -> "Hoy"
        days == 1L -> "Ayer"
        days < 7L -> "Esta semana"
        day.year == today.year && day.month == today.month -> "Este mes"
        else -> "Antes"
    }
}

/** Library lookups of the history rows (3.6.15): a few at a time, not one per song at once. */
internal val historyLookups = kotlinx.coroutines.sync.Semaphore(3)

@Composable
private fun HistoryRow(item: IdentifyHistory.Item, preview: PreviewPlayer, isNew: Boolean, mine: MineActions, onRemove: (IdentifyHistory.Item) -> Unit, checkSlot: Boolean = false, onOpen: ((IdentifyHistory.Item) -> Unit)? = null) {
    val colors = Sonora.colors
    val context = LocalContext.current
    val messenger = LocalMessenger.current
    var menu by remember { mutableStateOf(false) }
    // 3.6.15 (Jorge, 5-dic: «estaría bien que el indicador también saliera en la lista de
    // identificadas»): yours or not, by the same rule and the same cache as Buscar, so the two
    // lists and «Ya la tienes» never disagree. A failed search (no connection) marks nothing.
    val container = LocalAppContainer.current
    val key = item.title + "|" + item.artist
    val matches = com.rubengb.kalena.ui.material.libraryMatches
    val yours = matches[key]
    LaunchedEffect(key) {
        if (key in matches) return@LaunchedEffect
        // The history holds up to 200 songs, all composed at once: three questions to Jellyfin at a time.
        historyLookups.withPermit {
            if (key in matches) return@withPermit
            val wanted = RecognizedSong(item.title, item.artist, album = item.album)
            val songs = runCatching { container.library.songsTitled(com.rubengb.kalena.data.recognition.LibraryMatch.searchTerm(wanted)) }.getOrNull() ?: return@withPermit
            matches[key] = com.rubengb.kalena.data.recognition.LibraryMatch.best(wanted, songs)
        }
    }
    // On a phone the title has little room beside three buttons: «Abrir en Spotify» goes into the
    // menu and the title may take two lines. The tablet keeps the button.
    val phone = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp < 600
    Row(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.tile)
            .background(if (isNew) colors.accent.copy(alpha = 0.16f) else Color.Transparent)
            // Yours: a touch plays your copy, as in Buscar.
            .then(
                if (onOpen != null) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button, onClickLabel = "Ver canción") { onOpen(item) }
                else if (yours != null && !isNew) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Button) { mine.play(yours) } else Modifier,
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // ✓ when it is yours, each style with Buscar's own: Galaxy the accent tick, Material the
        // filled primary circle (left of the cover since 3.6.55, Jorge's drawing).
        if (checkSlot) {
            Box(Modifier.width(30.dp), contentAlignment = Alignment.CenterStart) {
                if (yours != null && !isNew) {
                    if (Sonora.visual.material) {
                        val scheme = MaterialTheme.colorScheme
                        Box(Modifier.size(24.dp).clip(CircleShape).background(scheme.primary), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, contentDescription = "En tu biblioteca", tint = scheme.onPrimary, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "En tu biblioteca", tint = colors.accent, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
        Box(Modifier.size(56.dp).clip(KalenaShapes.art).background(colors.divider), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = colors.textTertiary, modifier = Modifier.size(24.dp))
            if (item.artworkUrl != null) {
                coil3.compose.AsyncImage(model = item.artworkUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = colors.textPrimary, maxLines = if (phone) 2 else 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(item.artist, item.album?.takeIf { it.isNotBlank() }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // With the window (Galaxy, 3.13.10) no Spotify, as in Material.
        val url = item.spotifyUrl.takeIf { onOpen == null }
        if (isNew) {
            // Just found: its preview and link are in the card above.
            Text(
                "Nueva",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary,
                modifier = Modifier
                    .border(1.dp, colors.textSecondary.copy(alpha = 0.5f), KalenaShapes.pill)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
            )
        } else {
            val previewUrl = item.previewUrl
            if (previewUrl != null && onOpen == null) {
                val playing = preview.playingUrl == previewUrl
                IconButton(onClick = { preview.toggle(previewUrl) }) {
                    PreviewIcon(playing, playing && preview.loading)
                }
            }
            if (url != null && !phone) {
                IconButton(onClick = { SongLinkActions.open(context, url) }) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Abrir en Spotify", tint = colors.textSecondary)
                }
            }
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = colors.textSecondary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (yours != null && !isNew) {
                    DropdownMenuItem(
                        text = { Text("Reproducir") },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                        onClick = {
                            menu = false
                            mine.play(yours)
                        },
                    )
                    yours.albumId?.let { album ->
                        DropdownMenuItem(
                            text = { Text("Ver álbum") },
                            leadingIcon = { Icon(Icons.Rounded.Album, contentDescription = null) },
                            onClick = {
                                menu = false
                                mine.openAlbum(album)
                            },
                        )
                    }
                }
                if (url != null && phone && !isNew) {
                    DropdownMenuItem(
                        text = { Text("Abrir en Spotify") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null) },
                        onClick = {
                            menu = false
                            SongLinkActions.open(context, url)
                        },
                    )
                }
                if (url != null) {
                    DropdownMenuItem(
                        text = { Text("Copiar enlace de Spotify") },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        onClick = {
                            menu = false
                            SongLinkActions.copy(context, url)
                            messenger.show("Enlace de Spotify copiado")
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Quitar del historial") },
                    leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                    onClick = {
                        menu = false
                        onRemove(item)
                    },
                )
            }
        }
    }
}

/** Test phase: the record of attempts (to copy and analyse) and the token. */
@Composable
private fun TrialSection(count: Int, export: suspend () -> String?, onClear: () -> Unit, onForgetToken: () -> Unit) {
    val colors = Sonora.colors
    val context = LocalContext.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    var confirmClear by remember { mutableStateOf(false) }
    var confirmToken by remember { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(KalenaShapes.container)
            .background(colors.backgroundElevated)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Fase de prueba · AudD", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
        Text(
            if (count == 1) "1 identificación registrada" else "$count identificaciones registradas",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            TextButton(
                enabled = count > 0,
                onClick = {
                    scope.launch {
                        val text = export()
                        if (text == null) {
                            messenger.show("No se pudo leer el registro")
                        } else {
                            context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Registro de identificaciones", text))
                            messenger.show("Registro copiado")
                        }
                    }
                },
            ) { Text("Copiar registro", color = colors.accent) }
            TextButton(enabled = count > 0, onClick = { confirmClear = true }) { Text("Borrar registro", color = colors.textSecondary) }
        }
        TextButton(onClick = { confirmToken = true }) { Text("Cambiar token", color = colors.textSecondary) }
    }
    if (confirmClear) {
        ConfirmDialog(
            title = "Borrar registro",
            message = "Se borrarán los datos de todas las identificaciones de prueba.",
            confirmLabel = "Borrar",
            onConfirm = onClear,
            onDismiss = { confirmClear = false },
        )
    }
    if (confirmToken) {
        ConfirmDialog(
            title = "Cambiar token",
            message = "Se borrará el token guardado y podrás escribir otro.",
            confirmLabel = "Borrar token",
            onConfirm = onForgetToken,
            onDismiss = { confirmToken = false },
        )
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** How often the history is brought up to date with the other devices while the screen is shown. */
private const val HISTORY_REFRESH_MS = 30_000L

/** What goes on the accent: white in Galaxy; in style Material, the scheme's on-primary (3.1.3). */
@Composable
private fun onAccent(): Color = if (Sonora.visual.material) MaterialTheme.colorScheme.onPrimary else Color.White

