package com.rubengb.kalena.ui.identify

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rubengb.kalena.data.artwork.SongFacts
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.settings.ProgressStyle
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.player.ProgressTrack
import com.rubengb.kalena.ui.theme.GalaxyBackdrop
import com.rubengb.kalena.ui.theme.GalaxyLayout
import com.rubengb.kalena.ui.theme.Sonora
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Shape
import com.rubengb.kalena.ui.theme.rememberKnownUrlColors
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Galaxy's window of an identified song (3.13.10, Jorge, 24-dic: «Cristal», of the two proposed): a
 * glass window over an aurora in the cover's colours, the cover glowing, the 30-second preview in a
 * glass capsule with Galaxy's wave, the facts in glass pills. What it holds and does is Material's
 * (3.13.5, [com.rubengb.kalena.ui.material.MaterialSongWindow]): only the look differs; no Spotify.
 */
@Composable
fun GalaxySongWindow(
    item: IdentifyHistory.Item, preview: PreviewPlayer, yoursNow: Song?,
    onPlay: (Song) -> Unit, onAlbum: (String) -> Unit, onDismiss: () -> Unit,
) {
    val container = LocalAppContainer.current
    val key = item.title + "|" + item.artist
    val facts = com.rubengb.kalena.ui.material.songFacts
    val matches = com.rubengb.kalena.ui.material.libraryMatches
    LaunchedEffect(key, yoursNow?.id) { if (yoursNow != null) matches[key] = yoursNow else com.rubengb.kalena.ui.material.askLibrary(container, item.title, item.artist, item.album) }
    var asked by remember(key) { mutableStateOf(key in facts) }
    LaunchedEffect(key) {
        if (!asked) {
            runCatching { container.appleLooks.songFacts(item.title, item.artist, item.album) }.onSuccess { facts[key] = it }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            asked = true
        }
    }
    GalaxySongWindow(item, facts[key], !asked, preview, matches[key] ?: yoursNow, onPlay, onAlbum, onDismiss,
        missing = yoursNow == null && key in matches && matches[key] == null)
}

@Composable
internal fun GalaxySongWindow(
    item: IdentifyHistory.Item, facts: SongFacts?, asking: Boolean, preview: PreviewPlayer, yours: Song?,
    onPlay: (Song) -> Unit, onAlbum: (String) -> Unit, onDismiss: () -> Unit, missing: Boolean = false,
) {
    val still = Sonora.visual.reduceMotion
    val shown = remember { Animatable(if (still) 1f else 0f) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> Unit = { then ->
        if (!closing) {
            closing = true; preview.softStop()
            scope.launch { if (!still) shown.animateTo(0f, tween(220)); onDismiss(); then() }
        }
    }
    LaunchedEffect(Unit) { if (!still) shown.animateTo(1f, tween(380, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
    DisposableEffect(Unit) { onDispose { preview.stop() } }
    val far = with(androidx.compose.ui.platform.LocalDensity.current) { 100.dp.toPx() }
    val known = rememberKnownUrlColors(item.artworkUrl ?: facts?.artworkUrl)
    val glows = known?.glows ?: com.rubengb.kalena.ui.theme.GalaxyNeutral
    val bars = known?.bars
    val accent = Sonora.colors.accent
    val url = item.previewUrl ?: facts?.previewUrl
    val art = item.artworkUrl ?: facts?.artworkUrl

    Dialog(onDismissRequest = { close {} }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val sheet = minOf(maxWidth, maxHeight) < 600.dp && maxHeight > maxWidth
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(Color.Black.copy(alpha = 0.6f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = "Cerrar") { close {} }
                    .semantics { contentDescription = "Cerrar" },
            )
            // The cover takes what the rest leaves, so «Reproducir completa» shows without scrolling (as in Material).
            val side = ((if (sheet) maxHeight * 0.94f else maxHeight * 0.92f - 32.dp) - 500.dp).coerceIn(120.dp, 236.dp)
            val shape = if (sheet) RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp) else RoundedCornerShape(32.dp)
            Box(
                (if (sheet) Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = maxHeight * 0.94f)
                else Modifier.align(Alignment.Center).safeDrawingPadding().padding(16.dp).width(460.dp).heightIn(max = maxHeight * 0.92f))
                    .graphicsLayer {
                        if (sheet) translationY = (1f - shown.value) * size.height + drag.value
                        else { val s = 0.92f + 0.08f * shown.value; scaleX = s; scaleY = s; alpha = shown.value; translationY = drag.value }
                    }
                    .clip(shape)
                    .background(Color(0xFF0B0B12))
                    // Its texts scroll when they do not fit; at their top, pulling down moves the window (as
                    // Material's: the scroll kept the gesture even with nothing to scroll).
                    .nestedScroll(remember {
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                if (available.y >= 0f || drag.value <= 0f) return Offset.Zero
                                val back = maxOf(available.y, -drag.value)
                                scope.launch { drag.snapTo((drag.value + back).coerceAtLeast(0f)) }
                                return Offset(0f, back)
                            }
                            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                if (shown.value < 1f || available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                                scope.launch { drag.snapTo(drag.value + available.y) }
                                return Offset(0f, available.y)
                            }
                            override suspend fun onPreFling(available: Velocity): Velocity {
                                if (drag.value <= 0f) return Velocity.Zero
                                if (drag.value > far || available.y > 1800f) close {} else scope.launch { drag.animateTo(0f, tween(220)) }
                                return available
                            }
                        }
                    })
                    .pointerInput(Unit) { detectTapGestures {} }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (drag.value > far) close {} else scope.launch { drag.animateTo(0f, tween(220)) } },
                            onDragCancel = { scope.launch { drag.animateTo(0f, tween(220)) } },
                            onVerticalDrag = { ch, dy -> ch.consume(); scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } },
                        )
                    },
            ) {
                // Behind: Galaxy's aurora in the cover's colours, as in its player.
                GalaxyBackdrop(glows, if (sheet) GalaxyLayout.PHONE else GalaxyLayout.TABLET, motion = !still, modifier = Modifier.matchParentSize())
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f))))
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 14.dp, bottom = 24.dp)
                        .then(if (sheet) Modifier.navigationBarsPadding() else Modifier),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (sheet) Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
                    Spacer(Modifier.height(22.dp))
                    Cover(art, side, glows.firstOrNull() ?: accent, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(22.dp))
                    Text(
                        item.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Color.White,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(item.artist, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    if (url != null) { Spacer(Modifier.height(20.dp)); PreviewBar(url, preview, bars, accent) }
                    FactsOf(yours, item, facts, asking) { id -> close { onAlbum(id) } }
                    if (missing && yours == null) {
                        Row(
                            Modifier.padding(top = 20.dp).fillMaxWidth().height(56.dp).winGlass(CircleShape).semantics(mergeDescendants = true) {},
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, null, tint = Color.White.copy(alpha = 0.72f)); Spacer(Modifier.width(10.dp))
                            Text("No está en tu biblioteca", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f))
                        }
                    }
                    // Option A (Jorge, 31-dic): «Reproducir» white and «Ver álbum» in glass side by side, and under
                    // them, on a dark card, that it is in your library (and in which album).
                    AnimatedVisibility(yours != null, enter = fadeIn(tween(220)) + expandVertically(tween(260)), exit = fadeOut(tween(120)) + shrinkVertically(tween(200))) {
                        Column(Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(top = 20.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                                Row(
                                    Modifier.height(48.dp).clip(CircleShape).background(Color.White)
                                        .clickable(role = Role.Button) { yours?.let { s -> close { onPlay(s) } } }.padding(horizontal = 22.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black); Spacer(Modifier.width(6.dp))
                                    Text("Reproducir", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.Black)
                                }
                                yours?.albumId?.let { id ->
                                    Box(
                                        Modifier.height(48.dp).winGlass(CircleShape).clickable(role = Role.Button) { close { onAlbum(id) } }.padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("Ver álbum", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
                                }
                            }
                            Row(
                                Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xE6141418)).padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp))
                                Column {
                                    Text("Está en tu biblioteca", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                                    yours?.album?.takeIf { it.isNotBlank() }?.let { Text("En «$it»", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cover(art: String?, side: Dp, glow: Color, modifier: Modifier) {
    Box(modifier.size(side + 40.dp), contentAlignment = Alignment.Center) {
        // The cover glows in its colour, as Galaxy's lights.
        Box(Modifier.size(side + 40.dp).background(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent))))
        Box(Modifier.size(side).clip(RoundedCornerShape(side * 0.12f)).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
            if (art == null) Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(64.dp))
            else {
                coil3.compose.AsyncImage(art, "Portada", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                val big = com.rubengb.kalena.ui.material.largeArtwork(art)
                if (big != art) coil3.compose.AsyncImage(big, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
private fun PreviewBar(url: String, preview: PreviewPlayer, bars: List<Color>?, accent: Color) {
    val here = preview.playingUrl == url
    val sounding = here && !preview.paused
    var at by remember(url) { mutableFloatStateOf(0f) }
    var finger by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(here, sounding) {
        if (!here) { at = 0f; return@LaunchedEffect }
        do { withFrameMillis { at = preview.fraction() } } while (sounding)
    }
    val length = if (here && preview.lengthMs > 0) preview.lengthMs else 30_000L
    val seek: (Float) -> Unit = { f -> preview.seekTo(url, f); at = f }
    val play = @Composable {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(accent)
                .clickable(role = Role.Button, onClickLabel = if (sounding) "Pausar" else "Escuchar") { preview.playPause(url) }
                .semantics { contentDescription = if (sounding) "Pausar vista previa" else "Escuchar vista previa" },
            contentAlignment = Alignment.Center,
        ) {
            if (here && preview.loading) com.rubengb.kalena.ui.components.Spinner(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            else Icon(if (sounding) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(30.dp))
        }
    }
    val bar = @Composable { m: Modifier ->
        Box(
            m.height(36.dp)
                .pointerInput(url) { detectTapGestures { o -> seek((o.x / size.width).coerceIn(0f, 1f)) } }
                .pointerInput(url) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> finger = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = { finger?.let(seek); finger = null }, onDragCancel = { finger = null },
                    ) { ch, _ -> ch.consume(); finger = (ch.position.x / size.width).coerceIn(0f, 1f) }
                }
                .semantics {
                    contentDescription = "Posición de la vista previa"
                    progressBarRangeInfo = ProgressBarRangeInfo(((at * 30).toInt() / 30f).coerceIn(0f, 1f), 0f..1f)
                    setProgress { f -> seek(f.coerceIn(0f, 1f)); true }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Galaxy's own wave bar, the player's, in the cover's colours.
            ProgressTrack(ProgressStyle.WAVE, finger ?: at, bars?.firstOrNull() ?: Color.White, dragging = finger != null, playing = sounding, modifier = Modifier.fillMaxWidth().height(36.dp), galaxy = bars)
        }
    }
    val times = @Composable {
        Row(Modifier.fillMaxWidth()) {
            val failed = preview.failedUrl == url
            Text(if (failed) "No se pudo reproducir" else "Vista previa · ${clock(((finger ?: at) * length).toLong())}",
                Modifier.weight(1f).then(if (failed) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
            Text(clock(length), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
        }
    }
    Row(Modifier.fillMaxWidth().winGlass(RoundedCornerShape(28.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        play()
        Column(Modifier.padding(start = 12.dp, end = 6.dp)) { bar(Modifier.fillMaxWidth()); times() }
    }
}

private fun clock(ms: Long): String = (ms.coerceAtLeast(0) + 500).let { "%d:%02d".format(Locale.ROOT, it / 60_000, it / 1000 % 60) }

@Composable
private fun FactsOf(yours: Song?, item: IdentifyHistory.Item, facts: SongFacts?, asking: Boolean, onAlbum: (String) -> Unit) {
    val album = yours?.album?.takeIf { it.isNotBlank() } ?: item.album?.takeIf { it.isNotBlank() } ?: facts?.album
    val known = listOf(
        "Álbum" to album,
        "Lanzamiento" to com.rubengb.kalena.ui.material.releaseDay(facts?.released ?: item.releaseDate),
        "Género" to facts?.genre?.let { com.rubengb.kalena.data.genres.AppleGenres.spanish(it) },
        "Duración" to facts?.durationMs?.takeIf { it > 0 }?.let { "%d:%02d".format(Locale.ROOT, it / 60_000, it / 1000 % 60) },
    ).mapNotNull { (name, v) -> v?.let { name to it } }
    if (known.isEmpty() && !asking) return
    val openAlbum = yours?.albumId
    run {
        // Glass pills, the album first (it opens it when it is yours).
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (asking && known.isEmpty()) listOf("Cargando" to "· · ·") else known).forEach { (name, t) ->
                val opens = name == "Álbum" && openAlbum != null
                Text(
                    t, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.winGlass(CircleShape).semantics { contentDescription = "$name, $t" }
                        .then(if (opens && openAlbum != null) Modifier.clickable(role = Role.Button, onClickLabel = "Ver álbum") { onAlbum(openAlbum) } else Modifier)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Galaxy's glass, always over this dark window (the app's own turns white in the light theme). */
private fun Modifier.winGlass(shape: Shape): Modifier =
    clip(shape).background(Color.White.copy(alpha = 0.10f)).border(1.dp, Color.White.copy(alpha = 0.16f), shape)
