package com.rubengb.kalena.watch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.delay

/**
 * The player of Inmersivo on the watch (Rubén's video of 21-oct, Spotify's watch app in Kalena's
 * look): two full screens one above the other in the main screen, with two dots on the right
 * saying which one shows. It opens on the controls; up (crown or finger), the cover; down, the start.
 *  - The controls: over the cover darkened, the time, the title moving when it is long and the
 *    artist in a light tone of the cover's colour; previous, play inside the song's ring and next,
 *    bare; under them where it sounds, the queue and «Añadir a lista». The ring, as Spotify's
 *    (Rubén, 23-oct) but in the cover's colour, with a white dot where the song is; play is on
 *    white only when paused.
 *  - The cover alone: the time big, the title and the artist at the bottom with Kalena's logo.
 *    Paused, or for a moment after a touch, play / pause big with «Toca dos veces para saltar de
 *    canción»; a double touch on the right goes to the next song, on the left to the previous one.
 * The time is always white and every text in ZunekiKalena (Rubén, 21-oct).
 */
@Composable
fun PlayerControls(
    ui: WatchUi,
    state: WearState,
    resume: Boolean,
    modifier: Modifier,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    onSave: () -> Unit,
    onDragging: (Long?) -> Unit,
) {
    Box(modifier) {
        ControlsPage(ui, state, resume, onControl, onSeek, onOutput, onQueue, onSave, onDragging)
        PageDots(shown = 1, Modifier)
    }
}

/** The cover alone, above the controls (see [PlayerControls]). */
@Composable
fun PlayerCover(ui: WatchUi, state: WearState, resume: Boolean, screen: Dp, modifier: Modifier, onControl: (String) -> Unit) {
    Box(modifier) {
        CoverPage(ui, state, resume, screen, onControl)
        PageDots(shown = 0, Modifier)
    }
}

/**
 * Which page shows, as Spotify's three dots at the right (0: the cover, above; 1: the controls;
 * 2: the start, below). Measured on Rubén's video: ~10 px dots, 21 px apart, at x = 468 of 480.
 */
@Composable
private fun PageDots(shown: Int, modifier: Modifier) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = maxWidth / 480f
        Column(
            modifier.offset(x = u * (469 - 240), y = 0.dp).align(Alignment.Center),
            verticalArrangement = Arrangement.spacedBy(u * 9),
        ) {
            repeat(3) { i ->
                Box(
                    Modifier.size(u * 12).clip(CircleShape)
                        .background(Color.White.copy(alpha = if (shown == i) 1f else 0.53f)),
                )
            }
        }
    }
}

/** A light tone of the cover's colour, to read on the darkened cover (the artist, as Spotify's). */
@Composable
private fun artistTone(state: WearState): Color {
    val base = state.artColor?.let { Color(it) } ?: WatchColors.Accent
    val tone by animateColorAsState(lerp(base, Color.White, 0.45f), tween(450), label = "artistTone")
    return tone
}

/**
 * The ring's colour in Inmersivo (Rubén, 23-oct: Spotify's ring, but in the cover's colour): the
 * cover's colour made bright enough to see on the darkened cover; a grey cover gives a light grey.
 */
internal fun coverRing(argb: Int?): Color {
    val c = argb?.let { Color(it) } ?: return WatchColors.Accent
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    if (max < 0.02f || max - min < 0.08f) return Color(0xFFDDDDDD)
    val k = 0.95f / max
    val r = c.red * k
    val g = c.green * k
    val b = c.blue * k
    // A little more colour: away from the grey of the same brightness.
    val grey = (r + g + b) / 3f
    fun s(v: Float) = (grey + (v - grey) * 1.2f).coerceIn(0f, 1f)
    return Color(s(r), s(g), s(b))
}

@Composable
internal fun ringTone(state: WearState): Color {
    val tone by animateColorAsState(coverRing(state.artColor), tween(450), label = "ringTone")
    return tone
}

/**
 * The cover filling the page, darkened by [centre] in the middle and [edge] at the rim (black's
 * alpha), or its colour while it comes.
 */
@Composable
private fun CoverBehind(ui: WatchUi, state: WearState, centre: Float, edge: Float) {
    val art = ui.shownArt
    if (art != null) {
        Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    } else {
        Box(Modifier.fillMaxSize().background(state.artColor?.let { Color(it) } ?: WatchColors.Surface))
    }
    if (centre > 0f || edge > 0f) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(0f to Color.Black.copy(alpha = centre), 0.62f to Color.Black.copy(alpha = centre), 1f to Color.Black.copy(alpha = edge)),
            ),
        )
    }
}

/*
 * Spotify's controls on the watch, measured on Rubén's video of 21-oct (480 × 480 px; every
 * place and size below is in those pixels, scaled to the watch's own screen): the cover a little
 * darker (to about 60 % playing, 50 % paused), the time at y 24, the title at 91 and the artist
 * at 135; previous and next 71 px tall at x 90 and 392; in the middle, over the cover itself (no
 * disc behind, Rubén 24-oct), the song's ring (r 68, 8 px, its dot 19 px) and pause 71 px tall, or
 * play on a white disc of 136;
 * below, where it sounds (49 × 71 at 119, 364, its small speaker at 85, 328), the queue (59 px
 * wide at 241, 406) and «Añadir a lista» (60 px at 364, 364).
 */
@Composable
private fun ControlsPage(
    ui: WatchUi,
    state: WearState,
    resume: Boolean,
    onControl: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onOutput: () -> Unit,
    onQueue: () -> Unit,
    onSave: () -> Unit,
    onDragging: (Long?) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = maxWidth / 480f
        // Places measured in Spotify's 480 px, as offsets from the screen's centre.
        fun Modifier.at(x: Float, y: Float) = this.align(Alignment.Center).offset(u * (x - 240f), u * (y - 240f))
        CoverBehind(ui, state, centre = if (state.isPlaying) 0.4f else 0.5f, edge = if (state.isPlaying) 0.5f else 0.58f)
        CoverClock(Modifier.at(240f, 26f), size = (u * 28.5f).asSp())
        MovingText(state.title.orEmpty(), kalenaStyle((u * 37f).asSp()), Color.White, Modifier.at(240f, 92f).width(u * 350f))
        MovingText(state.artist.orEmpty(), kalenaStyle((u * 28f).asSp()), artistTone(state), Modifier.at(240f, 136f).width(u * 280f))
        BareButton(Glyph.PREVIOUS, "Anterior", enabled = !resume, u = u, modifier = Modifier.at(90f, 241f)) { onControl(WearAction.PREVIOUS) }
        BareButton(Glyph.NEXT, "Siguiente", enabled = !resume, u = u, modifier = Modifier.at(392f, 241f)) { onControl(WearAction.NEXT) }
        SeekRing(
            state = state,
            stateAt = ui.stateAt,
            canSeek = !resume,
            onSeek = onSeek,
            modifier = Modifier.at(240f, 240f).size(u * 172f),
            ring = u * 144f,
            touch = u * 172f,
            stroke = u * 8f,
            onDragging = onDragging,
            // Paused, as Spotify's: only the white disc, no ring.
            accent = if (state.isPlaying) ringTone(state) else Color.Transparent,
            headDot = state.isPlaying,
            trackAlpha = if (state.isPlaying) 0.2f else 0f,
        ) {
            val label = if (state.isPlaying) "Pausar" else if (resume) "Seguir con la última canción" else "Reproducir"
            Box(
                Modifier.size(u * 136f).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = label) { onControl(if (resume) WearAction.RESUME else WearAction.TOGGLE) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                if (state.isPlaying) PlayerGlyph(Glyph.PAUSE, u, Color.White) else PlayDisc(Glyph.PLAY, u)
            }
        }
        // Where it sounds: the device big, its volume small at its top left.
        Box(
            Modifier.at(110f, 352f).size(u * 96f).clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = "Elegir dónde suena", onClick = onOutput)
                .semantics { contentDescription = "Suena en ${outputName(ui.state)}" },
        ) {
            Icon(outputIcon(outputOf(ui.state)), contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.Center).offset(u * 9f, u * 12f).size(u * 86f))
            Icon(volumeIcon(ui.state), contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.Center).offset(u * -25f, u * -24f).size(u * 38f))
        }
        Box(
            Modifier.at(241f, 406f).size(u * 76f).clip(CircleShape).alpha(if (resume) DIMMED else 1f)
                .clickable(enabled = !resume, role = Role.Button, onClickLabel = "Cola y opciones", onClick = onQueue)
                .semantics { contentDescription = "Cola y opciones" },
            contentAlignment = Alignment.Center,
        ) { QueueGlyph(u) }
        SavedMark(state, enabled = !resume, tone = ringTone(state), u = u, modifier = Modifier.at(364f, 364f), onClick = onSave)
    }
}

/** The queue as Spotify draws it: a rounded box above two bars (59 × 56 px of 480). */
@Composable
private fun QueueGlyph(u: Dp) {
    androidx.compose.foundation.Canvas(Modifier.size(u * 56f, u * 53f)) {
        val k = size.width / 59f
        val line = 4f * k
        drawRoundRect(
            Color.White, topLeft = androidx.compose.ui.geometry.Offset(line / 2, line / 2),
            size = androidx.compose.ui.geometry.Size(59f * k - line, 23f * k - line),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(11.5f * k - line / 2),
            style = androidx.compose.ui.graphics.drawscope.Stroke(line),
        )
        for (y in listOf(34f, 51f)) {
            drawRoundRect(
                Color.White, topLeft = androidx.compose.ui.geometry.Offset(3f * k, (y - 3.5f) * k),
                size = androidx.compose.ui.geometry.Size(53f * k, 7f * k), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.5f * k),
            )
        }
    }
}

/**
 * «Añadir a lista» as Spotify's: «⊕» when the song is in no list, a filled circle with a tick
 * when it is saved (in the cover's colour, as the ring, not Spotify's green).
 */
@Composable
private fun SavedMark(state: WearState, enabled: Boolean, tone: Color, u: Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(u * 76f).clip(CircleShape).alpha(if (enabled) 1f else DIMMED)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "Añadir a lista", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (state.favorite) {
            Box(Modifier.size(u * 60f).clip(CircleShape).background(tone), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = "Guardada. Añadir a lista", tint = Color.Black, modifier = Modifier.size(u * 40f))
            }
        } else {
            Icon(Icons.Rounded.AddCircleOutline, contentDescription = "Añadir a lista", tint = Color.White, modifier = Modifier.size(u * 72f))
        }
    }
}

/** Previous or next with no circle: only the symbol, over the cover ([u]: one of Spotify's 480 px). */
@Composable
private fun BareButton(glyph: Glyph, label: String, enabled: Boolean, u: Dp, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(u * 100f).clip(CircleShape).alpha(if (enabled) 1f else DIMMED)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { PlayerGlyph(glyph, u, Color.White) }
}

internal enum class Glyph { PREVIOUS, NEXT, PLAY, PAUSE }

/**
 * The player's symbols drawn as in Rubén's video of Spotify's watch app (480 px): previous / next
 * 65 × 71 (a 13 px bar with the triangle's point on it), pause two 19 × 71 bars 19 apart, play a
 * 48 × 52 triangle; the corners a little rounded.
 */
@Composable
internal fun PlayerGlyph(glyph: Glyph, u: Dp, color: Color) {
    val (w, h) = glyphSize(glyph)
    // Previous and next drawn a hair smaller: their round corners add to the measured size.
    val fit = if (glyph == Glyph.PREVIOUS || glyph == Glyph.NEXT) 0.95f else 1f
    androidx.compose.foundation.Canvas(Modifier.size(u * w * fit, u * h * fit)) { drawGlyph(glyph, size.width / w, color) }
}

/**
 * Play (or pause) as Spotify draws it on the watch: a white disc of 136 px (of 480) with the
 * symbol cut out of it, so the cover shows through the symbol (Rubén, 24-oct; measured on his
 * videos with light covers: the triangle has the cover's colour).
 */
@Composable
internal fun PlayDisc(glyph: Glyph, u: Dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.Canvas(modifier.size(u * 136f)) {
        val (w, h) = glyphSize(glyph)
        val k = size.width / 136f
        // The triangle a little right of centre, as Spotify's (it looks centred so).
        val dx = (size.width - w * k) / 2f + if (glyph == Glyph.PLAY) 6f * k else 0f
        val dy = (size.height - h * k) / 2f
        val disc = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset.Zero, size)) }
        val hole = glyphPath(glyph, k).apply { translate(Offset(dx, dy)) }
        // The disc with the symbol taken out of it: what is behind (the cover) shows through.
        drawPath(androidx.compose.ui.graphics.Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, disc, hole), Color.White)
    }
}

/** The symbol as one shape (corners rounded by [r] px of 480), for cutting it out of the disc. */
private fun glyphPath(glyph: Glyph, k: Float, r: Float = 2.5f): androidx.compose.ui.graphics.Path {
    val (w, h) = glyphSize(glyph)
    val path = androidx.compose.ui.graphics.Path()
    fun rounded(pts: List<Offset>) {
        // Each corner cut by r along its two sides and joined by a curve through the corner.
        val n = pts.size
        for (i in 0 until n) {
            val p = pts[i]; val prev = pts[(i + n - 1) % n]; val next = pts[(i + 1) % n]
            val a = p + (prev - p) * (r * k / (prev - p).getDistance())
            val b = p + (next - p) * (r * k / (next - p).getDistance())
            if (i == 0) path.moveTo(a.x, a.y) else path.lineTo(a.x, a.y)
            path.quadraticTo(p.x, p.y, b.x, b.y)
        }
        path.close()
    }
    fun o(x: Float, y: Float) = Offset(x * k, y * k)
    when (glyph) {
        Glyph.PLAY -> rounded(listOf(o(w, h / 2), o(0f, 0f), o(0f, h)))
        Glyph.PAUSE -> { rounded(listOf(o(0f, 0f), o(19f, 0f), o(19f, h), o(0f, h))); rounded(listOf(o(38f, 0f), o(57f, 0f), o(57f, h), o(38f, h))) }
        Glyph.PREVIOUS -> { rounded(listOf(o(0f, 0f), o(13f, 0f), o(13f, h), o(0f, h))); rounded(listOf(o(13f, h / 2), o(w, 0f), o(w, h))) }
        Glyph.NEXT -> { rounded(listOf(o(w - 13f, 0f), o(w, 0f), o(w, h), o(w - 13f, h))); rounded(listOf(o(w - 13f, h / 2), o(0f, h), o(0f, 0f))) }
    }
    return path
}

private fun glyphSize(glyph: Glyph): Pair<Float, Float> = when (glyph) {
    Glyph.PREVIOUS, Glyph.NEXT -> 65f to 71f
    Glyph.PAUSE -> 57f to 71f
    Glyph.PLAY -> 48f to 52f
}

/** One of the player's symbols at scale [k] (pixels of 480), in [color] or cutting out ([blend] Clear). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlyph(
    glyph: Glyph, k: Float, color: Color, blend: androidx.compose.ui.graphics.BlendMode = androidx.compose.ui.graphics.drawscope.DrawScope.DefaultBlendMode,
) {
    val (w, h) = glyphSize(glyph)
    val r = 2.5f * k
    val round = androidx.compose.ui.graphics.drawscope.Stroke(width = 2 * r, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    fun tri(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float) {
        val path = androidx.compose.ui.graphics.Path().apply { moveTo(ax * k, ay * k); lineTo(bx * k, by * k); lineTo(cx * k, cy * k); close() }
        drawPath(path, color, blendMode = blend)
        drawPath(path, color, style = round, blendMode = blend)
    }
    fun bar(x: Float, bw: Float) = drawRoundRect(
        color, topLeft = androidx.compose.ui.geometry.Offset(x * k + r / 2, r / 2), size = androidx.compose.ui.geometry.Size(bw * k - r, h * k - r),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r), blendMode = blend,
    )
    val e = r / k
    when (glyph) {
        Glyph.PREVIOUS -> { bar(0f, 13f); tri(13f, h / 2, w - e, e, w - e, h - e) }
        Glyph.NEXT -> { bar(w - 13f, 13f); tri(w - 13f, h / 2, e, e, e, h - e) }
        Glyph.PAUSE -> { bar(0f, 19f); bar(38f, 19f) }
        Glyph.PLAY -> tri(w - e, h / 2, e, e, e, h - e)
    }
}

@Composable
private fun CoverPage(ui: WatchUi, state: WearState, resume: Boolean, screen: Dp, onControl: (String) -> Unit) {
    val context = LocalContext.current
    val still = remember { reduceMotion(context) }
    // A touch shows play / pause for a moment; each touch starts the moment again.
    var shownAt by remember { mutableIntStateOf(0) }
    var showPlay by remember { mutableStateOf(false) }
    LaunchedEffect(shownAt) {
        if (shownAt == 0) return@LaunchedEffect
        showPlay = true
        delay(COVER_PLAY_MS)
        showPlay = false
    }
    Box(
        Modifier.fillMaxSize().pointerInput(resume) {
            detectTapGestures(
                onTap = { shownAt++ },
                onDoubleTap = { at ->
                    if (resume) return@detectTapGestures
                    onControl(if (at.x > size.width / 2f) WearAction.NEXT else WearAction.PREVIOUS)
                },
            )
        }.semantics { contentDescription = "Carátula. Toca dos veces para saltar de canción" },
    ) {
        // Measured on Rubén's video (480 px): the cover as it is while it plays; with play / pause
        // showing, darkened to about 40 %. The time at y 31, «Toca dos veces…» at 103, play (136 px)
        // in the middle, the title at 347 and the artist with the logo at 396; the texts with a
        // soft shadow instead of a dark band.
        val shade by androidx.compose.animation.core.animateFloatAsState(
            if (showPlay || !state.isPlaying) 0.6f else 0f, tween(if (still) 0 else 220), label = "coverShade",
        )
        CoverBehind(ui, state, centre = shade, edge = shade)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val u = maxWidth / 480f
            fun Modifier.at(x: Float, y: Float) = this.align(Alignment.Center).offset(u * (x - 240f), u * (y - 240f))
            val soft = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset.Zero, 8f)
            CoverClock(Modifier.at(240f, 31f), size = (u * 41f).asSp())
            AnimatedVisibility(
                // Paused: always, as in Rubén's video; playing: for a moment after a touch.
                visible = showPlay || !state.isPlaying,
                enter = fadeIn(tween(if (still) 0 else 180)),
                exit = fadeOut(tween(if (still) 0 else 260)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(Modifier.fillMaxSize()) {
                    FitText(
                        "Toca dos veces para saltar de canción",
                        style = kalenaStyle((u * 21f).asSp()).copy(shadow = soft),
                        color = Color.White,
                        modifier = Modifier.at(240f, 104f).width(u * 392f),
                        minSize = 9.sp,
                        textAlign = TextAlign.Center,
                    )
                    PlayDisc(
                        if (state.isPlaying) Glyph.PAUSE else Glyph.PLAY, u,
                        Modifier.at(240f, 240f).clip(CircleShape)
                            .clickable(role = Role.Button, onClickLabel = if (state.isPlaying) "Pausar" else "Reproducir") {
                                shownAt++
                                onControl(if (resume) WearAction.RESUME else WearAction.TOGGLE)
                            },
                    )
                }
            }
            // With play showing, the title and the artist dimmed too (to about 68 %, as Spotify's).
            val textAlpha = 1f - shade * 0.58f
            FitText(
                state.title.orEmpty(), style = kalenaStyle((u * 37f).asSp()).copy(shadow = soft), color = Color.White, maxLines = 1,
                minSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.at(240f, 347f).width(u * 340f).alpha(textAlpha),
            )
            Row(Modifier.at(240f, 396f).alpha(textAlpha), verticalAlignment = Alignment.CenterVertically) {
                KalenaLogo(height = u * 38f, tint = artistTone(state))
                Spacer(Modifier.width(u * 10f))
                MovingText(state.artist.orEmpty(), kalenaStyle((u * 28f).asSp()).copy(shadow = soft), artistTone(state), Modifier.widthIn(max = u * 220f))
            }
        }
    }
}

/** A size measured in the screen's pixels, as text size (so the texts scale with the screen). */
@Composable
private fun Dp.asSp(): androidx.compose.ui.unit.TextUnit = with(androidx.compose.ui.platform.LocalDensity.current) { this@asSp.toSp() }

/** How long play / pause shows on the cover after a touch. */
private const val COVER_PLAY_MS = 2_500L
