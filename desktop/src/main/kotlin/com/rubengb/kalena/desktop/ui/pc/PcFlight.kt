package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Art

/*
 * Opening an album or an artist, its picture flies from where it was pressed to its place in the page, and
 * going back it returns to its card (Rubén, 31-dic: «con sus animaciones al abrir y cerrar álbumes y artistas»).
 * Only one picture moves, drawn over the page, which comes in under it.
 */

/** A picture on the page that stands for an album or an artist: what it is, its corners ([round]: a circle). */
internal class Spot(val key: String, val art: Art?, val corner: Dp, val round: Boolean, val what: Any?) {
    var at: LayoutCoordinates? = null
    /** All of it, also what is out of the list's window. */
    fun rect(): Rect? = at?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }
}

internal class Flight(val key: String, val art: Art?, val from: Rect, val fromCorner: Dp, val fromRound: Boolean, val opening: Boolean, val origin: Rect? = null) {
    val p = Animatable(0f)
    var to by mutableStateOf<Spot?>(null)
}

internal class Flights(private val app: AppState) {
    private val cards = HashMap<String, MutableList<Spot>>()
    private val stages = HashMap<String, Spot>()
    var now by mutableStateOf<Flight?>(null)
    /** Where the mouse was pressed last (the window's pixels): which of an album's covers was meant. */
    var pressed: Offset? = null
        set(v) { field = v; pressedAt = System.nanoTime() }
    private var pressedAt = 0L
    /** Where each page of the way back was opened from (by its place in it), to go back to that one. */
    private val origins = HashMap<Int, Rect>()
    /** The album or the artist of the card pressed: its page has something to show from the first picture. */
    val hints = HashMap<String, Any>()

    fun add(s: Spot, stage: Boolean) { if (stage) stages[s.key] = s else cards.getOrPut(s.key) { ArrayList() } += s }
    fun remove(s: Spot, stage: Boolean) { if (stage) { if (stages[s.key] === s) stages.remove(s.key) } else cards[s.key]?.let { it -= s; if (it.isEmpty()) cards.remove(s.key) } }

    fun clear() { now = null; pressed = null; origins.clear(); hints.clear() }

    private fun Route.key() = when (this) { is Route.Album -> "album:$id"; is Route.Artist -> "artist:$id"; else -> null }

    /** Going from one page to another: before the first one goes. [depth]: the place in the way back of the album's or the artist's. */
    fun leave(from: Route, to: Route, back: Boolean, depth: Int) {
        now = null
        if (app.look.reduceMotion || app.look.galaxy || from == to) return
        if (back) {
            val key = from.key() ?: return
            val s = stages[key] ?: return
            val r = s.rect() ?: return
            now = Flight(key, s.art, r, s.corner, s.round, opening = false, origin = origins.remove(depth))
        } else {
            origins.remove(depth)
            val key = to.key() ?: return
            val here = cards[key].orEmpty()
            here.firstNotNullOfOrNull { it.what }?.let { hints[key] = it }
            // The card pressed: on its cover or on what is written by it. (Opened from the search or from a song's text far from it, nothing flies.)
            val at = pressed?.takeIf { System.nanoTime() - pressedAt < 1_500_000_000 } ?: return
            val s = here.minByOrNull { it.rect()?.far(at) ?: Float.MAX_VALUE } ?: return
            val r = s.rect()?.takeIf { it.far(at) < 320f } ?: return
            origins[depth] = r
            now = Flight(key, s.art, r, s.corner, s.round, opening = true)
        }
    }

    fun landing(f: Flight): Spot? = if (f.opening) stages[f.key]?.takeIf { it.rect() != null } else {
        val from = f.origin
        cards[f.key]?.filter { it.rect() != null }?.minByOrNull { c -> if (from == null) 0f else (c.rect()!!.center - from.center).getDistance() }
    }

    /** [s] is the one flying: its place is empty meanwhile. */
    fun flying(s: Spot): Boolean = now?.let { it.to === s || (it.opening && it.key == s.key && stages[s.key] === s) } == true
}

/** This picture is where an album's or an artist's flies from and to; [stage]: the one of its own page. */
@Composable
internal fun Modifier.flies(app: AppState, key: String?, art: Art?, corner: Dp, round: Boolean = false, stage: Boolean = false, what: Any? = null): Modifier {
    if (key == null) return this
    val fl = app.pc.flights
    val s = remember(key, art, stage) { Spot(key, art, corner, round, what) }
    DisposableEffect(s) { fl.add(s, stage); onDispose { fl.remove(s, stage) } }
    return onGloballyPositioned { s.at = it }.graphicsLayer { alpha = if (fl.flying(s)) 0f else 1f }
}

/** The picture on its way, over the page ([area]: the page's own place). */
@Composable
internal fun FlightOver(app: AppState, area: () -> LayoutCoordinates?) {
    val fl = app.pc.flights
    val f = fl.now ?: return
    val gone = remember(f) { Animatable(1f) }
    LaunchedEffect(f) {
        // Its place is there once the page has been laid out; a card out of sight is not flown to.
        for (n in 0 until 8) {
            withFrameNanos { }
            val s = fl.landing(f); val page = area()?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), it.size.toSize()) }
            if (s != null && page != null && s.rect()?.overlaps(page) == true) { f.to = s; break }
        }
        if (f.to == null) gone.animateTo(0f, tween(140)) else f.p.animateTo(1f, tween(if (f.opening) 380 else 340, easing = Arrive))
        if (fl.now === f) fl.now = null
    }
    // (The sharpest there is already: it is not waited for.)
    val picture = remember(f) { f.art?.let { a -> listOf(1200, 800, 400, 128).firstNotNullOfOrNull { app.images.cached(a, it) } } }
    val page = S.surfaceContainerLow
    // The artist's page has a band across it: the photo becomes it, melting into the page as it does.
    val band = f.key.startsWith("artist:")
    val wide = remember(f) { if (band) app.pc.bandOf(f.key.removePrefix("artist:")) else null }
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = gone.value }) {
        val origin = area()?.takeIf { it.isAttached }?.positionInRoot() ?: Offset.Zero
        val t = f.to?.rect() ?: f.from
        val p = f.p.value
        val r = Rect(mix(f.from.left, t.left, p), mix(f.from.top, t.top, p), mix(f.from.right, t.right, p), mix(f.from.bottom, t.bottom, p)).translate(-origin)
        fun corner(round: Boolean, c: Dp, of: Rect) = if (round) of.minDimension / 2 else c.toPx()
        val end = f.to
        val c = mix(corner(f.fromRound, f.fromCorner, f.from), if (end == null) corner(f.fromRound, f.fromCorner, f.from) else corner(end.round, end.corner, t), p).coerceAtMost(r.minDimension / 2)
        val open = if (f.opening) p else 1f - p
        clipPath(Path().apply { addRoundRect(RoundRect(r, CornerRadius(c))) }) {
            drawRect(page, r.topLeft, r.size)
            picture?.let { cropped(it, r, if (band) KEEP_TOP * open else 0f, 1f) }
            if (band) {
                wide?.let { cropped(it, r, KEEP_TOP, open) }
                drawRect(Brush.verticalGradient(0.4f to page.copy(alpha = 0f), 0.8f to page.copy(alpha = 0.62f * open), 1f to page.copy(alpha = open), startY = r.top, endY = r.bottom), r.topLeft, r.size)
            }
        }
    }
}

/** How far [p] is from this place; inside, nothing. */
private fun Rect.far(p: Offset) = Offset(maxOf(left - p.x, 0f, p.x - right), maxOf(top - p.y, 0f, p.y - bottom)).getDistance()

private fun mix(a: Float, b: Float, p: Float) = a + (b - a) * p

/** [b] filling [r], cut where it does not fit as [androidx.compose.ui.BiasAlignment] does with [bias]. */
private fun DrawScope.cropped(b: ImageBitmap, r: Rect, bias: Float, alpha: Float) {
    val k = maxOf(r.width / b.width, r.height / b.height)
    val w = r.width / k; val h = r.height / k
    drawImage(b, IntOffset(((b.width - w) / 2).toInt(), ((b.height - h) / 2 * (1 + bias)).toInt()), IntSize(w.toInt().coerceAtLeast(1), h.toInt().coerceAtLeast(1)),
        IntOffset(r.left.toInt(), r.top.toInt()), IntSize(r.width.toInt() + 1, r.height.toInt() + 1), alpha = alpha.coerceIn(0f, 1f), filterQuality = FilterQuality.Medium)
}

/** How much of what does not fit is cut above (the tablet's): the faces are up there. */
internal const val KEEP_TOP = -0.6f
