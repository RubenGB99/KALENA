package com.rubengb.kalena.ui.material

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rubengb.kalena.data.artwork.SongFacts
import com.rubengb.kalena.data.recognition.IdentifyHistory
import com.rubengb.kalena.data.recognition.LibraryMatch
import com.rubengb.kalena.data.recognition.RecognizedSong
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.ui.identify.PreviewPlayer
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.Expressive
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.rememberKnownUrlColors
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What Apple Music says of the songs opened, kept while Kalena is open (null: it does not have it). */
private val songFacts = mutableStateMapOf<String, SongFacts?>()

/**
 * An identified song's window (3.13.5; Rubén, 24-dic: «al darle se abre una ventana y ves
 * información sobre la canción… mostrar de una manera más estética la vista previa, más de app
 * música premium», and of three designs «A»): its cover fills the top and dissolves into the
 * window, which takes its colour; the preview is a wave that lights up as it sounds, to touch or
 * drag; album, day, genre and length (what is not known is not shown), and «Reproducir completa» when
 * it is in the library. On a phone it comes up from below; on a tablet, in the middle. No Spotify.
 */
@Composable
fun MaterialSongWindow(
    item: IdentifyHistory.Item, preview: PreviewPlayer, yoursNow: Song?,
    onPlay: (Song) -> Unit, onAlbum: (String) -> Unit, onDismiss: () -> Unit, from: GrowFrom? = null,
) {
    val container = LocalAppContainer.current
    val key = item.title + "|" + item.artist
    LaunchedEffect(key) {
        if (key !in libraryMatches) {
            val wanted = RecognizedSong(item.title, item.artist, album = item.album)
            runCatching { container.library.songsTitled(LibraryMatch.searchTerm(wanted)) }.getOrNull()?.let { libraryMatches[key] = LibraryMatch.best(wanted, it) }
        }
    }
    // Apple's answer: a failure (no connection) is not kept, only «it does not have it».
    var asked by remember(key) { mutableStateOf(key in songFacts) }
    LaunchedEffect(key) {
        if (!asked) {
            runCatching { container.appleLooks.songFacts(item.title, item.artist, item.album) }.onSuccess { songFacts[key] = it }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
            asked = true
        }
    }
    MaterialSongWindow(item, songFacts[key], !asked, preview, libraryMatches[key] ?: yoursNow, onPlay, onAlbum, onDismiss, from)
}

@Composable
internal fun MaterialSongWindow(
    item: IdentifyHistory.Item, facts: SongFacts?, asking: Boolean, preview: PreviewPlayer, yours: Song?,
    onPlay: (Song) -> Unit, onAlbum: (String) -> Unit, onDismiss: () -> Unit, from: GrowFrom? = null,
) {
    val still = Sonora.visual.reduceMotion
    val shown = remember { Animatable(0f) } // 0 = not there, 1 = in its place.
    // Growing from where it was touched (0) to its place (1), its cover first and then its texts.
    val origin = remember { from.takeIf { !still && it != null && it.rect.width > 0f } }
    val grow = remember { Animatable(if (origin == null) 1f else 0f) }
    val place = remember { arrayOf(Offset.Zero) }
    val scrim = remember { Animatable(0f) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> Unit = { then ->
        if (!closing) {
            closing = true
            preview.softStop()
            scope.launch {
                if (!still) {
                    launch { scrim.animateTo(0f, Expressive.effects()) }
                    shown.animateTo(0f, MaterialSprings.spatialFast())
                }
                onDismiss(); then()
            }
        }
    }
    LaunchedEffect(Unit) {
        if (still) { scrim.snapTo(1f); shown.snapTo(1f) } else if (origin != null) { shown.snapTo(1f); launch { scrim.animateTo(1f, tween(320)) }; grow.animateTo(1f, tween(GROW_MS, easing = GrowEasing)) }
        else { launch { scrim.animateTo(1f, Expressive.effects()) }; shown.animateTo(1f, MaterialSprings.spatial()) }
    }
    // The window's colour: the cover's, dark enough for white text on any cover.
    val known = rememberKnownUrlColors(item.artworkUrl)
    val tone by animateColorAsState(known?.let { windowTone(it.vibrant, it.dominant) } ?: INK, if (still) snap() else tween(500), label = "songWindowTone")
    val url = item.previewUrl ?: facts?.previewUrl
    val far = with(androidx.compose.ui.platform.LocalDensity.current) { 100.dp.toPx() }
    // Another song's window takes its place, or the screen goes: its preview does not sound with nothing to stop it.
    DisposableEffect(Unit) { onDispose { preview.stop() } }

    Dialog(onDismissRequest = { close {} }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val phone = minOf(maxWidth, maxHeight) < 600.dp
            val side = maxWidth > maxHeight && maxWidth >= 640.dp // Cover and texts side by side.
            val sheet = phone && !side
            val most = maxHeight * if (sheet) 0.94f else 0.9f
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = scrim.value }.background(Color.Black.copy(alpha = 0.66f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClickLabel = "Cerrar") { close {} }
                    .semantics { contentDescription = "Cerrar" },
            )
            val shape = if (sheet) RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp) else RoundedCornerShape(32.dp)
            Box(
                (if (sheet) Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = maxHeight * 0.94f)
                else if (side) Modifier.align(Alignment.Center).safeDrawingPadding().padding(12.dp).size(minOf(maxWidth * 0.86f, 940.dp), minOf(maxHeight * 0.9f, 540.dp))
                else Modifier.align(Alignment.Center).width(480.dp).heightIn(max = maxHeight * 0.9f))
                    .onGloballyPositioned { place[0] = it.positionInRoot() }
                    .graphicsLayer {
                        val g = grow.value
                        if (origin != null && g < 1f) {
                            val o = origin.rect
                            val wide = if (side) size.width * COVER_SHARE else size.width
                            val q = if (side) minOf(wide, size.height) else minOf(size.width, size.height * 0.5f)
                            val first = Rect(Offset(wide / 2f - q / 2f, if (side) size.height / 2f - q / 2f else 0f), Size(q, q))
                            val seen = androidx.compose.ui.geometry.lerp(first, Rect(Offset.Zero, size), g)
                            val s = androidx.compose.ui.util.lerp(o.width / q, 1f, g)
                            val at = androidx.compose.ui.geometry.lerp(o.center, place[0] + Offset(size.width / 2f, size.height / 2f), g)
                            transformOrigin = TransformOrigin(0f, 0f); scaleX = s; scaleY = s
                            translationX = at.x - place[0].x - seen.center.x * s; translationY = at.y - place[0].y - seen.center.y * s
                            val c = androidx.compose.ui.util.lerp(q * origin.corner, 32.dp.toPx(), g); val foot = if (sheet) androidx.compose.ui.util.lerp(q * origin.corner, 0f, g) else c
                            clip = true; this.shape = SeenShape(seen, c, foot)
                            alpha = (g * 14f).coerceIn(0f, 1f)
                            return@graphicsLayer
                        }
                        // (Never past its place: the bounce left a gap at the foot.)
                        if (sheet) translationY = (1f - shown.value).coerceAtLeast(0f) * size.height + drag.value
                        else { val s = 0.9f + 0.1f * shown.value; scaleX = s; scaleY = s; alpha = shown.value.coerceIn(0f, 1f); translationY = drag.value }
                    }
                    .clip(shape).background(tone)
                    // Its texts scroll when they do not fit; at their top, pulling down moves the window (review: the
                    // scroll kept the gesture even with nothing to scroll).
                    .nestedScroll(remember {
                        object : NestedScrollConnection {
                            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                if (available.y >= 0f || drag.value <= 0f) return Offset.Zero
                                val back = maxOf(available.y, -drag.value)
                                scope.launch { drag.snapTo((drag.value + back).coerceAtLeast(0f)) }
                                return Offset(0f, back)
                            }
                            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                                if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                                scope.launch { drag.snapTo(drag.value + available.y) }
                                return Offset(0f, available.y)
                            }
                            override suspend fun onPreFling(available: Velocity): Velocity {
                                if (drag.value <= 0f) return Velocity.Zero
                                if (drag.value > far || available.y > 1800f) close {} else scope.launch { drag.animateTo(0f, MaterialSprings.spatialFast()) }
                                return available
                            }
                        }
                    })
                    .pointerInput(Unit) { detectTapGestures {} } // Touched, it does not close.
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { if (drag.value > 100.dp.toPx()) close {} else scope.launch { drag.animateTo(0f, MaterialSprings.spatialFast()) } },
                            onDragCancel = { scope.launch { drag.animateTo(0f, MaterialSprings.spatialFast()) } },
                            onVerticalDrag = { ch, dy -> ch.consume(); scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } },
                        )
                    },
            ) {
                val late = Modifier.graphicsLayer { alpha = ((grow.value - 0.55f) / 0.45f).coerceIn(0f, 1f) }
                val veil = { (grow.value * 3f).coerceIn(0f, 1f) } // Early: the cover never ends in a hard line.
                val body: @Composable ColumnScope.() -> Unit = {
                    Texts(item)
                    if (OwnIdeas.which == 1) OwnLine(yours != null, Modifier.padding(top = 10.dp))
                    if (url != null) { Spacer(Modifier.height(20.dp)); Preview(url, preview, still) }
                    Facts(yours?.album?.takeIf { it.isNotBlank() } ?: item.album?.takeIf { it.isNotBlank() } ?: facts?.album, item.releaseDate, facts, asking, yours?.albumId?.let { id -> { close { onAlbum(id) } } })
                    if (OwnIdeas.which == 2 && yours == null) OwnPlace()
                    AnimatedVisibility(yours != null, enter = fadeIn(tween(220)) + expandVertically(tween(260)), exit = fadeOut(tween(120)) + shrinkVertically(tween(200))) {
                        Box(
                            Modifier.padding(top = 22.dp).fillMaxWidth().height(58.dp).clip(CircleShape).background(Color.White)
                                .clickable(role = Role.Button) { yours?.let { s -> close { onPlay(s) } } },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                MSym("play_arrow", fill = true, tint = INK); Spacer(Modifier.width(8.dp))
                                Text("Reproducir completa", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = INK)
                            }
                        }
                    }
                }
                if (side) Row(Modifier.fillMaxSize()) {
                    CoverInto(item, facts, tone, preview, url, still, true, veil, Modifier.fillMaxHeight().weight(1.15f))
                    Column(late.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(end = 36.dp, top = 24.dp, bottom = 24.dp), verticalArrangement = Arrangement.Center, content = body)
                } else {
                    // The cover takes what the texts leave, so «Reproducir completa» is seen without scrolling.
                    androidx.compose.ui.layout.Layout(
                        content = {
                            CoverInto(item, facts, tone, preview, url, still, false, veil, Modifier)
                            Column(late.padding(start = 24.dp, end = 24.dp, bottom = 24.dp).then(if (sheet) Modifier.navigationBarsPadding() else Modifier), content = body)
                        },
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                    ) { m, c ->
                        val over = 76.dp.roundToPx()
                        val texts = m[1].measure(c.copy(minHeight = 0))
                        val room = most.roundToPx() - texts.height + over
                        val cover = room.coerceIn((most * 0.34f).roundToPx(), maxOf((c.maxWidth * 0.98f).toInt(), (most * 0.34f).roundToPx()))
                        val picture = m[0].measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, cover))
                        layout(c.maxWidth, cover - over + texts.height) { picture.place(0, 0); texts.place(0, cover - over) }
                    }
                    if (OwnIdeas.which == 3) OwnBadge(yours != null, late.align(Alignment.TopEnd).padding(16.dp))
                    if (sheet) Box(late.align(Alignment.TopCenter).padding(top = 10.dp).size(40.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
                }
            }
        }
    }
}

/** PROPUESTA (Rubén, 24-dic: «¿cómo haría ver que la tienes o no?»): 1 a line, 2 the button's place, 3 a badge on the cover. */
object OwnIdeas { var which by mutableIntStateOf(0) }

@Composable
private fun OwnLine(mine: Boolean, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    MSym(if (mine) "check_circle" else "library_music", size = 20.dp, fill = mine, tint = if (mine) MaterialTheme.colorScheme.primary else White70); Spacer(Modifier.width(8.dp))
    Text(if (mine) "En tu biblioteca" else "No la tienes", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = if (mine) Color.White else White70)
}

@Composable
private fun OwnPlace() = Row(
    Modifier.padding(top = 22.dp).fillMaxWidth().height(58.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)),
    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
) { MSym("library_music", size = 22.dp, tint = White70); Spacer(Modifier.width(10.dp)); Text("No está en tu biblioteca", style = MaterialTheme.typography.titleMedium, color = White70) }

@Composable
private fun OwnBadge(mine: Boolean, modifier: Modifier) = Row(
    modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    MSym(if (mine) "check_circle" else "do_not_disturb_on", size = 18.dp, fill = mine, tint = if (mine) MaterialTheme.colorScheme.primary else White70); Spacer(Modifier.width(7.dp))
    Text(if (mine) "La tienes" else "No la tienes", style = MaterialTheme.typography.labelLarge, color = Color.White)
}

private const val GROW_MS = 520
private const val COVER_SHARE = 1.15f / 2.15f
private val GrowEasing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** What is seen of the window while it grows: from the cover alone to all of it. */
private class SeenShape(val seen: Rect, val corner: Float, val foot: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): Outline =
        Outline.Rounded(androidx.compose.ui.geometry.RoundRect(seen, CornerRadius(corner), CornerRadius(corner), CornerRadius(foot), CornerRadius(foot)))
}

private val INK = Color(0xFF121214)
private val White70 = Color.White.copy(alpha = 0.74f)

/** The cover's colour, over near black, never so light that white is hard to read on it. */
internal fun windowTone(vibrant: Color, dominant: Color): Color {
    var k = 0.40f
    // A grey «vivid» colour (So Close To What) says less than the hue of the darkest: that one, lifted.
    val v = vibrant.hsv(); val d = dominant.hsv()
    val base = if (v[1] < 0.15f && d[1] > v[1]) Color.hsv(d[0], (d[1] * 1.3f).coerceAtMost(1f), 0.55f) else lerp(vibrant, dominant, 0.2f)
    var c = lerp(INK, base, k)
    while (c.luminance() > 0.075f && k > 0f) { k -= 0.04f; c = lerp(INK, base, k) }
    return c
}

private fun Color.hsv() = FloatArray(3).also { android.graphics.Color.colorToHSV(toArgb(), it) }

/** Apple's pictures at the size of the window, not of a list. */
internal fun largeArtwork(url: String): String =
    if ("mzstatic.com" in url) url.replace(Regex("""/\d+x\d+([a-z]{0,2}(?:-\d+)?\.(?:jpg|png|webp))$"""), "/1000x1000$1") else url

@Composable
private fun CoverInto(item: IdentifyHistory.Item, facts: SongFacts?, tone: Color, preview: PreviewPlayer, url: String?, still: Boolean, sideways: Boolean, veil: () -> Float, modifier: Modifier) {
    // While it sounds the picture comes a little closer, very slowly.
    val sounding = url != null && preview.playingUrl == url && !preview.paused && !preview.loading
    val near by animateFloatAsState(if (sounding && !still) 1.07f else 1f, tween(if (sounding) 30_000 else 900, easing = if (sounding) LinearEasing else androidx.compose.animation.core.FastOutSlowInEasing), label = "songWindowCover")
    val art = item.artworkUrl ?: facts?.artworkUrl
    Box(modifier.clip(androidx.compose.ui.graphics.RectangleShape)) {
        if (art == null) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.06f)), contentAlignment = Alignment.Center) { MSym("music_note", size = 72.dp, tint = White70) }
        else {
            val m = Modifier.fillMaxSize().graphicsLayer { scaleX = near; scaleY = near }
            // The one already seen in the list first; the big one over it when it comes.
            coil3.compose.AsyncImage(art, "Portada", m, contentScale = ContentScale.Crop)
            val big = largeArtwork(art)
            if (big != art) coil3.compose.AsyncImage(big, null, m, contentScale = ContentScale.Crop)
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = veil() }.background(
                if (sideways) Brush.horizontalGradient(0.55f to tone.copy(alpha = 0f), 1f to tone) else Brush.verticalGradient(0.42f to tone.copy(alpha = 0f), 0.84f to tone.copy(alpha = 0.86f), 1f to tone),
            ),
        )
    }
}

@Composable
private fun Texts(item: IdentifyHistory.Item) {
    Text(
        item.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold), color = Color.White,
        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
    )
    Text(item.artist, style = MaterialTheme.typography.titleLarge, color = White70, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Preview(url: String, preview: PreviewPlayer, still: Boolean) {
    val here = preview.playingUrl == url
    val sounding = here && !preview.paused
    var at by remember(url) { mutableFloatStateOf(0f) }
    var finger by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(here, sounding) {
        if (!here) { at = 0f; return@LaunchedEffect }
        do { withFrameMillis { at = preview.fraction() } } while (sounding)
    }
    val length = if (here && preview.lengthMs > 0) preview.lengthMs else 30_000L
    val lively by animateFloatAsState(if (sounding) 1f else 0.62f, if (still) snap() else Expressive.spatial(), label = "previewWave")
    val seek: (Float) -> Unit = { f -> preview.seekTo(url, f); at = f }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(60.dp).clip(CircleShape).background(Color.White)
                .clickable(role = Role.Button, onClickLabel = if (sounding) "Pausar" else "Escuchar") { preview.playPause(url) }
                .semantics { contentDescription = if (sounding) "Pausar vista previa" else "Escuchar vista previa" },
            contentAlignment = Alignment.Center,
        ) {
            if (here && preview.loading) com.rubengb.kalena.ui.components.Spinner(color = INK, strokeWidth = 3.dp, modifier = Modifier.size(26.dp))
            else MSym(if (sounding) "pause" else "play_arrow", size = 32.dp, fill = true, tint = INK)
        }
        Column(Modifier.padding(start = 16.dp)) {
            val bars = remember(url) { waveOf(url) }
            Canvas(
                Modifier.fillMaxWidth().height(48.dp)
                    .pointerInput(url) { detectTapGestures { o -> seek((o.x / size.width).coerceIn(0f, 1f)) } }
                    .pointerInput(url) {
                        detectHorizontalDragGestures(
                            onDragStart = { o -> finger = (o.x / size.width).coerceIn(0f, 1f) },
                            onDragEnd = { finger?.let(seek); finger = null }, onDragCancel = { finger = null },
                        ) { ch, _ -> ch.consume(); finger = (ch.position.x / size.width).coerceIn(0f, 1f) }
                    }
                    .semantics {
                        contentDescription = "Posición de la vista previa"
                        progressBarRangeInfo = ProgressBarRangeInfo(((at * 30).toInt() / 30f).coerceIn(0f, 1f), 0f..1f) // By seconds: read on every frame it never ended.
                        setProgress { f -> seek(f.coerceIn(0f, 1f)); true }
                    },
            ) {
                val step = size.width / bars.size
                val played = (finger ?: at) * bars.size
                bars.forEachIndexed { i, k ->
                    val lit = (played - i).coerceIn(0f, 1f)
                    val h = size.height * (0.12f + 0.88f * k * lively)
                    drawRoundRect(Color.White.copy(alpha = 0.32f + 0.68f * lit), Offset(step * i + step * 0.24f, (size.height - h) / 2), Size(step * 0.52f, h), CornerRadius(step))
                }
            }
            Row(Modifier.padding(top = 2.dp)) {
                Text(if (preview.failedUrl == url) "No se pudo reproducir" else "Vista previa", Modifier.weight(1f).semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }, style = MaterialTheme.typography.labelMedium, color = White70)
                Text("${clock(((finger ?: at) * length).toLong())} / ${clock(length)}", style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = White70)
            }
        }
    }
}

private fun clock(ms: Long): String = (ms.coerceAtLeast(0) + 500).let { "%d:%02d".format(Locale.ROOT, it / 60_000, it / 1000 % 60) }

/** A wave of its own for each song, always the same: drawn, not measured from the sound. */
internal fun waveOf(url: String, count: Int = 44): FloatArray {
    val r = kotlin.random.Random(url.hashCode())
    val a = r.nextFloat() * 6f; val b = r.nextFloat() * 6f; val f = 0.35f + r.nextFloat() * 0.3f
    return FloatArray(count) { i ->
        val slow = 0.5f + 0.5f * kotlin.math.sin(i * f * 0.45f + a)
        val fast = 0.5f + 0.5f * kotlin.math.sin(i * f * 2.6f + b)
        (0.14f + 0.62f * slow * (0.45f + 0.55f * fast) + 0.26f * r.nextFloat()).coerceIn(0.14f, 1f)
    }
}

/** The day as it is read («24 ene 2025»); only the year when no more is known. */
internal fun releaseDay(text: String?): String? {
    val t = text?.trim().orEmpty()
    if (t.isEmpty()) return null
    val day = runCatching { LocalDate.parse(t.take(10)) }.getOrNull() ?: return Regex("""\b(19|20)\d{2}\b""").find(t)?.value
    return day.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale("es", "ES"))).replace(".", "").replace("sept", "sep")
}

@Composable
private fun Facts(album: String?, released: String?, facts: SongFacts?, asking: Boolean, onAlbum: (() -> Unit)?) {
    val all = listOf(
        "Álbum" to album,
        "Lanzamiento" to releaseDay(facts?.released ?: released),
        "Género" to facts?.genre?.let { com.rubengb.kalena.data.genres.AppleGenres.spanish(it) },
        "Duración" to facts?.durationMs?.takeIf { it > 0 }?.let { "%d:%02d".format(Locale.ROOT, it / 60_000, it / 1000 % 60) },
    )
    // While Apple is asked, the place of each is kept; then only the known ones.
    val list = if (asking) all else all.filter { it.second != null }
    Column(Modifier.animateContentSizeIf(!Sonora.visual.reduceMotion)) {
        list.chunked(2).forEachIndexed { r, pair ->
            Row(Modifier.padding(top = if (r == 0) 22.dp else 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                pair.forEach { (name, value) ->
                    val open = onAlbum.takeIf { name == "Álbum" && value != null }
                    Column(Modifier.weight(if (name == "Álbum" || name == "Género") 1.3f else 1f).then(if (open != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClickLabel = "Ver álbum", onClick = open) else Modifier).semantics(mergeDescendants = true) {}) {
                        Text(name, style = MaterialTheme.typography.labelMedium, color = White70)
                        if (value == null) Box(Modifier.padding(vertical = 5.dp).size(84.dp, 14.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)))
                        else Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(value, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (open != null) MSym("chevron_right", size = 20.dp, tint = White70)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun Modifier.animateContentSizeIf(on: Boolean): Modifier = if (on) this.then(Modifier.animateContentSize()) else this
