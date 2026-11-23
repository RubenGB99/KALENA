package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.LyricLine
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.player.PlayerState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/*
 * Galaxy's full player on Windows (Jorge's review of Windows 1.4.0, «Nueva distribución», his
 * canvas «Kalena Windows · Biblioteca»): the aurora of the cover's colours over the whole window
 * (the bar at the top too), the cover (430) with the title (40) and the artist (21) under it, and
 * at the right «Letra» centred or «Cola».
 */

/**
 * The full player (under the bar at the top, over the window's aurora, see [FullPlayerAurora]).
 * [tab] 0: Letra, 1: Cola.
 */
@Composable
fun GalaxyFullPlayerContent(app: AppState, state: PlayerState, song: Song, tab: Int, onTab: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 36.dp, bottom = 36.dp)) {
        // The cover as the design's when it fits with its texts under it; a little smaller since
        // Jorge's review of Windows 1.5.0 (380 at most, was 430), with bigger texts under it. Their
        // column is a little wider than the cover, so the bigger title does not wrap so soon.
        val cover = minOf(380.dp, maxHeight - 190.dp, maxWidth * 0.36f).coerceAtLeast(200.dp)
        Row(Modifier.fillMaxSize()) {
            // Jorge, 13-nov: «bajar un poco la carátula y el texto» — centred in the height, level
            // with the lyrics' line being sung, instead of stuck to the top.
            Column(Modifier.width(cover * 1.2f).fillMaxHeight(), verticalArrangement = Arrangement.Center) {
                Cover(
                    app.images, song.art, 900,
                    Modifier.shadow(18.dp, coverCorner(10.dp, 28.dp), ambientColor = Color.Black.copy(alpha = 0.35f), spotColor = Color.Black.copy(alpha = 0.35f)).size(cover),
                    shape = coverCorner(10.dp, 28.dp), description = "Carátula de ${song.album ?: song.title}",
                )
                Text(
                    song.title, style = Fluent.style(48, FontWeight.SemiBold, Color.White).copy(lineHeight = 54.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 34.dp),
                )
                val sub = listOfNotNull(song.artistLine.ifBlank { null }, song.album?.ifBlank { null }).joinToString(" · ")
                Text(
                    sub, style = Fluent.style(26, color = Color(0xFFD8D2CC)), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp).then(
                        song.albumId?.let { id -> Modifier.clickable(onClickLabel = "Abrir el álbum") { app.go(Route.Album(id)) }.pointerHoverIcon(PointerIcon.Hand) } ?: Modifier,
                    ),
                )
            }
            Spacer(Modifier.width(56.dp))
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                    FullTab("Letra", tab == 0) { onTab(0) }
                    FullTab("Cola", tab == 1) { onTab(1) }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (tab == 0) CentredLyrics(app, song, state) else QueueView(app, state)
                }
            }
        }
    }
}

/** «Letra» / «Cola»: the open one on a light glass. */
@Composable
private fun FullTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(6.dp))
            .background(if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick).pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, style = Fluent.style(14, FontWeight.SemiBold, if (selected) GalaxyText else GalaxyTextSecondary))
    }
}

/**
 * The lyrics in the middle (the design's): the line being sung white and bigger (36), the others
 * smaller (31) and fainter the further they are; two before it and four after it. A click on a
 * line takes the song there. Lyrics without times: all of them, centred, to scroll.
 */
@Composable
private fun CentredLyrics(app: AppState, song: Song, state: PlayerState) {
    val lines by produceState<List<LyricLine>?>(null, song.id) { value = runCatching { app.jellyfin.lyrics(song.id) }.getOrDefault(emptyList()) }
    val l = lines
    val quiet = Fluent.style(22, color = Color.White.copy(alpha = 0.5f))
    when {
        l == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Cargando la letra…", style = quiet) }
        l.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Esta canción no tiene letra en Jellyfin.", style = quiet) }
        l.none { it.startMs != null } -> ScrollList(app, Modifier.fillMaxSize(), keys = false) {
            itemsIndexed(l) { _, line ->
                Text(
                    line.text.ifBlank { "• • •" }, style = Fluent.style(31, FontWeight.SemiBold, Color.White.copy(alpha = 0.8f)).copy(lineHeight = 38.sp),
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 13.dp),
                )
            }
        }
        else -> {
            val current = l.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= state.positionMs + 250 }.coerceAtLeast(0)
            Column(
                Modifier.fillMaxSize().padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (d in -2..4) {
                    val k = current + d
                    if (k !in l.indices) continue
                    // Keyed by the line, so a line moving up keeps its own colour and size changing softly.
                    androidx.compose.runtime.key(k) { LyricRow(app, l[k], d) }
                }
            }
        }
    }
}

@Composable
private fun LyricRow(app: AppState, line: LyricLine, distance: Int) {
    val reduce = LocalLook.current.reduceMotion
    val now = distance == 0
    val alpha by animateFloatAsState(if (now) 1f else maxOf(0.12f, 0.42f - kotlin.math.abs(distance) * 0.07f), tween(if (reduce) 0 else 350), label = "lyricAlpha")
    val size by animateFloatAsState(if (now) 36f else 31f, tween(if (reduce) 0 else 350), label = "lyricSize")
    val text = line.text.ifBlank { "• • •" }
    val dots = text.startsWith("•")
    Text(
        text,
        style = Fluent.style(31, FontWeight.SemiBold, Color.White.copy(alpha = alpha)).copy(
            fontSize = size.sp, lineHeight = (size * 1.22f).sp, letterSpacing = if (dots) 6.sp else 0.sp,
        ),
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(max = 640.dp).then(
            line.startMs?.let { ms -> Modifier.clickable(onClickLabel = "Ir a esta línea") { app.player?.seek(ms) }.pointerHoverIcon(PointerIcon.Hand) } ?: Modifier,
        ),
    )
}

// ------------------------------------------------------------------------------- Aurora

/** The ease of each glow's move (the design's). */
private val WANDER = CubicBezierEasing(0.45f, 0.05f, 0.55f, 0.95f)

/** One of the three glows: where it is (a share of the window) and how big. */
private class Wanderer(x: Float, y: Float) {
    val x = Animatable(x)
    val y = Animatable(y)
    val s = Animatable(1f)
}

/**
 * Behind the whole window while the full player is open (the bar at the top too): three glows of
 * the cover's colours wandering at random all over the window at Samsung Music's pace (every 0.7 s
 * one of them goes somewhere new, in 2.1 s), over Galaxy's black and a little darkened. With
 * «reducir movimiento» they stay still.
 */
@Composable
fun FullPlayerAurora(app: AppState, song: Song?) {
    // Material (23-nov): its aura, stronger, instead of Galaxy's wandering glows.
    LocalLook.current.scheme?.let { s -> MaterialAura(s, strength = 0.75f); return }
    val colour = coverColour(app.images, song?.art) ?: Color(0xFF555555)
    val target = remember(colour) { Triple(galaxyTone(colour, 0f, 1f), galaxyTone(colour, 14f, 0.9f), galaxyTone(colour, -12f, 1.08f)) }
    val c1 by animateColorAsState(target.first, tween(1200), label = "aurora1")
    val c2 by animateColorAsState(target.second, tween(1200), label = "aurora2")
    val c3 by animateColorAsState(target.third, tween(1200), label = "aurora3")
    val reduce = LocalLook.current.reduceMotion
    // Where the design starts them (on its 1440 × 842 window).
    val glows = remember { listOf(Wanderer(150f / 1440f, 200f / 842f), Wanderer(1150f / 1440f, 500f / 842f), Wanderer(600f / 1440f, 800f / 842f)) }
    LaunchedEffect(reduce) {
        if (reduce) return@LaunchedEffect
        var turn = 0
        coroutineScope {
            while (true) {
                delay(700)
                val g = glows[turn % 3]
                turn++
                val spec = tween<Float>(2100, easing = WANDER)
                launch { g.x.animateTo(Random.nextFloat(), spec) }
                launch { g.y.animateTo(Random.nextFloat(), spec) }
                launch { g.s.animateTo(0.85f + Random.nextFloat() * 0.35f, spec) }
            }
        }
    }
    Canvas(Modifier.fillMaxSize().background(GalaxyBlack)) {
        val diameters = listOf(1150.dp.toPx(), 1250.dp.toPx(), 1050.dp.toPx())
        val colours = listOf(c1 to 0.85f, c2 to 0.8f, c3 to 0.7f)
        glows.forEachIndexed { i, g ->
            val r = diameters[i] / 2f * g.s.value
            val centre = Offset(g.x.value * size.width, g.y.value * size.height)
            val (c, a) = colours[i]
            drawCircle(
                Brush.radialGradient(
                    0f to c.copy(alpha = a),
                    0.35f to c.copy(alpha = a * 0.75f),
                    0.68f to c.copy(alpha = a * 0.22f),
                    1f to Color.Transparent,
                    center = centre,
                    radius = r,
                ),
                radius = r,
                center = centre,
            )
        }
        drawRect(Color(0xFF0B0C0F).copy(alpha = 0.22f))
    }
}
