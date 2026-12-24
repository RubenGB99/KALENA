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
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
 * The two looks proposed for Galaxy's window of an identified song (Jorge, 24-dic: Rubén's A, B and C
 * «están bien pero ninguna pega con el aspecto de Galaxy»; «Las dos», to choose from captures). What it
 * holds and does is Material's (3.13.5): the cover, the 30-second preview to touch or drag, album, day,
 * genre and length, and «Reproducir completa» when it is in the library; no Spotify.
 */
enum class GalaxyWindowLook {
    /** A glass window over an aurora in the cover's colours: the cover glowing, facts in glass pills. */
    GLASS,
    /** As Galaxy's player: the cover blurred behind, the cover big, the player's wave bar, a round play. */
    PLAYER,
}

@Composable
fun GalaxySongWindow(
    item: IdentifyHistory.Item, preview: PreviewPlayer, yoursNow: Song?, look: GalaxyWindowLook,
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
    GalaxySongWindow(item, facts[key], !asked, preview, matches[key] ?: yoursNow, look, onPlay, onAlbum, onDismiss,
        missing = yoursNow == null && key in matches && matches[key] == null)
}

@Composable
internal fun GalaxySongWindow(
    item: IdentifyHistory.Item, facts: SongFacts?, asking: Boolean, preview: PreviewPlayer, yours: Song?, look: GalaxyWindowLook,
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
                    .pointerInput(Unit) { detectTapGestures {} }
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (drag.value > 100.dp.toPx()) close {} else scope.launch { drag.animateTo(0f, tween(220)) } },
                            onDragCancel = { scope.launch { drag.animateTo(0f, tween(220)) } },
                            onVerticalDrag = { ch, dy -> ch.consume(); scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } },
                        )
                    },
            ) {
                // Behind: the aurora in the cover's colours (both looks); the player's look adds its cover, blurred.
                if (look == GalaxyWindowLook.PLAYER && art != null) {
                    coil3.compose.AsyncImage(art, null, Modifier.matchParentSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.blur(60.dp), contentScale = ContentScale.Crop)
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.55f)))
                }
                GalaxyBackdrop(glows, if (sheet) GalaxyLayout.PHONE else GalaxyLayout.TABLET, motion = !still, modifier = Modifier.matchParentSize())
                if (look == GalaxyWindowLook.GLASS) Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.35f))))
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 14.dp, bottom = 24.dp)
                        .then(if (sheet) Modifier.navigationBarsPadding() else Modifier),
                    horizontalAlignment = if (look == GalaxyWindowLook.GLASS) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    if (sheet) Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))
                    Spacer(Modifier.height(if (look == GalaxyWindowLook.GLASS) 22.dp else 18.dp))
                    Cover(art, look, glows.firstOrNull() ?: accent, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(22.dp))
                    Text(
                        item.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Color.White,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (look == GalaxyWindowLook.GLASS) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(item.artist, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (url != null) { Spacer(Modifier.height(20.dp)); PreviewBar(url, preview, look, bars, accent) }
                    FactsOf(yours, item, facts, asking, look) { id -> close { onAlbum(id) } }
                    if (missing && yours == null) {
                        Row(
                            Modifier.padding(top = 20.dp).fillMaxWidth().height(56.dp).winGlass(CircleShape).semantics(mergeDescendants = true) {},
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.LibraryMusic, null, tint = Color.White.copy(alpha = 0.72f)); Spacer(Modifier.width(10.dp))
                            Text("No está en tu biblioteca", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f))
                        }
                    }
                    AnimatedVisibility(yours != null, enter = fadeIn(tween(220)) + expandVertically(tween(260)), exit = fadeOut(tween(120)) + shrinkVertically(tween(200))) {
                        Row(
                            Modifier.padding(top = 20.dp).fillMaxWidth().height(56.dp).clip(CircleShape).background(accent)
                                .clickable(role = Role.Button) { yours?.let { s -> close { onPlay(s) } } },
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White); Spacer(Modifier.width(8.dp))
                            Text("Reproducir completa", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Cover(art: String?, look: GalaxyWindowLook, glow: Color, modifier: Modifier) {
    val glass = look == GalaxyWindowLook.GLASS
    val side = if (glass) 236.dp else 320.dp
    Box(modifier.then(if (look == GalaxyWindowLook.PLAYER) Modifier.widthIn(max = side).fillMaxWidth().aspectRatio(1f) else Modifier.size(side + 40.dp)), contentAlignment = Alignment.Center) {
        // The glass look's cover glows in its colour, as Galaxy's lights.
        if (glass) Box(Modifier.size(side + 40.dp).background(Brush.radialGradient(listOf(glow.copy(alpha = 0.55f), Color.Transparent))))
        Box(Modifier.then(if (glass) Modifier.size(side) else Modifier.fillMaxSize()).clip(RoundedCornerShape(if (glass) 28.dp else 20.dp)).background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) {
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
private fun PreviewBar(url: String, preview: PreviewPlayer, look: GalaxyWindowLook, bars: List<Color>?, accent: Color) {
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
    val play = @Composable { big: Boolean ->
        Box(
            Modifier.size(if (big) 72.dp else 56.dp).then(if (big) Modifier.winGlass(CircleShape) else Modifier.clip(CircleShape).background(accent))
                .clickable(role = Role.Button) { preview.playPause(url) }
                .semantics { contentDescription = if (sounding) "Pausar vista previa" else "Escuchar vista previa" },
            contentAlignment = Alignment.Center,
        ) {
            if (here && preview.loading) com.rubengb.kalena.ui.components.Spinner(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(24.dp))
            else Icon(if (sounding) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(if (big) 38.dp else 30.dp))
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
            Text(if (preview.failedUrl == url) "No se pudo reproducir" else "Vista previa · ${clock(((finger ?: at) * length).toLong())}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
            Text(clock(length), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
        }
    }
    if (look == GalaxyWindowLook.PLAYER) Column(Modifier.fillMaxWidth()) {
        bar(Modifier.fillMaxWidth()); times()
        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) { play(true) }
    } else Row(Modifier.fillMaxWidth().winGlass(RoundedCornerShape(28.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        play(false)
        Column(Modifier.padding(start = 12.dp, end = 6.dp)) { bar(Modifier.fillMaxWidth()); times() }
    }
}

private fun clock(ms: Long): String = (ms.coerceAtLeast(0) + 500).let { "%d:%02d".format(Locale.ROOT, it / 60_000, it / 1000 % 60) }

@Composable
private fun FactsOf(yours: Song?, item: IdentifyHistory.Item, facts: SongFacts?, asking: Boolean, look: GalaxyWindowLook, onAlbum: (String) -> Unit) {
    val album = yours?.album?.takeIf { it.isNotBlank() } ?: item.album?.takeIf { it.isNotBlank() } ?: facts?.album
    val all = listOf(
        album,
        com.rubengb.kalena.ui.material.releaseDay(facts?.released ?: item.releaseDate),
        facts?.genre?.let { com.rubengb.kalena.data.genres.AppleGenres.spanish(it) },
        facts?.durationMs?.takeIf { it > 0 }?.let { "%d:%02d".format(Locale.ROOT, it / 60_000, it / 1000 % 60) },
    )
    val known = all.filterNotNull()
    if (known.isEmpty() && !asking) return
    val openAlbum = yours?.albumId
    if (look == GalaxyWindowLook.PLAYER) {
        // One glass line: «So Close To What · 24 ene 2025 · Pop · 2:45».
        Box(
            Modifier.padding(top = 18.dp).fillMaxWidth().winGlass(RoundedCornerShape(20.dp))
                .then(if (openAlbum != null) Modifier.clickable(role = Role.Button, onClickLabel = "Ver álbum") { onAlbum(openAlbum) } else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) { Text(if (known.isEmpty()) "…" else known.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis) }
    } else {
        // Glass pills, the album first (it opens it when it is yours).
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (if (asking && known.isEmpty()) listOf("· · ·") else known).forEachIndexed { i, t ->
                Text(
                    t, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.winGlass(CircleShape).then(if (i == 0 && t == album && openAlbum != null) Modifier.clickable(role = Role.Button, onClickLabel = "Ver álbum") { onAlbum(openAlbum) } else Modifier)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** Galaxy's glass, always over this dark window (the app's own turns white in the light theme). */
private fun Modifier.winGlass(shape: Shape): Modifier =
    clip(shape).background(Color.White.copy(alpha = 0.10f)).border(1.dp, Color.White.copy(alpha = 0.16f), shape)
