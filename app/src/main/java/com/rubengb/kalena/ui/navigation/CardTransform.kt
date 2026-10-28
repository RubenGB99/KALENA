package com.rubengb.kalena.ui.navigation

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.theme.Sonora

/*
 * Album, artist and playlist pages opening out of the card that was tapped (Rubén's follow-up of
 * the reform of Inmersivo, 26-oct, point B), as a container transform: the page grows from the
 * card's picture to the whole screen, its corners going from the card's to straight, the picture
 * travelling to the page's header, the page's content fading in over the second half and the
 * screen behind dimming a little without moving; going back (button, gesture, predictive back
 * following the finger) it shrinks into the same card.
 *
 * Kalena's own, not Compose's shared elements: SharedTransitionLayout made the app crash now and
 * then (2.38.2, «Placement happened before lookahead»). Every cover inside the pages says where it
 * is ([LocalArtSpots]); the page opening finds, among the covers of the page it opens from, the one
 * of the album, artist or playlist under the finger.
 *
 * Inmersivo only (not Galaxy, not Coche), never with «Reducir movimiento».
 */

/** Opening and going back (Rubén: ≈ 350-400 ms and 300-350 ms, without bounce). */
internal const val CARD_OPEN_MS = 380
internal const val CARD_CLOSE_MS = 320
/** How much the screen behind dims while a page opens over it. */
internal const val CARD_UNDER_ALPHA = 0.82f
/** The card's picture dissolves into the page over this first part of the opening (Material's container transform: ≈ 35 %). */
private const val PICTURE_UNTIL = 0.35f
/** How far (dp) from the finger a cover may be to count as the one tapped, and how long ago. */
private const val TAP_REACH_DP = 96f
private const val TAP_FRESH_MS = 800L
/** A tap this far (dp) above or below a cover still counts as on its row, however far to the side. */
private const val TAP_ROW_SLACK_DP = 8f

/**
 * Material's standard curve both ways (0.2, 0, 0, 1). The emphasized-decelerate one used before
 * (0.05, 0.7, 0.1, 1) covers 40 % of the way in the first 10 % of the time, so the page's first
 * frame drawn (it takes a frame or two to compose) was already 40 % open: a jump out of the card
 * (measured frame by frame in CardTransformRenderTest, 27-oct).
 */
private val OpenEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/**
 * Going back, the curve the other detail transitions use (0.3, 0.3, 0.5, 1): almost straight at
 * first, so the predictive back gesture (Android plays the transition by its progress) moves the
 * page as much as the finger, and soft at the end.
 */
private val CloseEasing = CubicBezierEasing(0.3f, 0.3f, 0.5f, 1f)

/** The covers inside the pages, while the transformation is on (null otherwise: nothing is kept). */
val LocalArtSpots = staticCompositionLocalOf<CardTransform?> { null }

/** The page (back stack entry) a cover is in. */
val LocalEntryId = staticCompositionLocalOf<String?> { null }

/** A cover on screen: where it is, its picture and its shape. */
internal class ArtSpot(
    val entryId: String,
    val ref: ArtworkRef,
    val localPath: String?,
    val size: ArtSize,
    val shape: Shape,
) {
    var coordinates: LayoutCoordinates? = null

    /** Its whole box (not clipped by a list it is half out of: a clipped one squashed the picture). */
    fun rect(): Rect? = coordinates?.takeIf { it.isAttached }
        ?.let { Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        ?.takeIf { it.width > 0f && it.height > 0f }
}

/** Where a page opened from: the card's picture (root coordinates) and how it is rounded. */
internal data class CardOrigin(
    val fromEntry: String,
    val itemId: String,
    val rect: Rect,
    val radiusPx: Float,
    val ref: ArtworkRef,
    val localPath: String?,
    val size: ArtSize,
)

@Stable
class CardTransform {
    private val spots = LinkedHashMap<Any, ArtSpot>()
    /** Each detail page that opened out of a card, by its back stack entry. */
    internal val origins = HashMap<String, CardOrigin>()
    /** Pages already open (going back to them from a page over them does not open them again). */
    private val opened = HashSet<String>()
    private var tap = Offset.Unspecified
    private var tapAt = 0L
    internal var density = 1f

    internal fun put(key: Any, spot: ArtSpot) { spots[key] = spot }
    internal fun remove(key: Any) { spots.remove(key) }

    internal fun tapped(at: Offset) {
        tap = at
        tapAt = System.currentTimeMillis()
    }

    internal fun markOpened(entryId: String) { opened += entryId }
    internal fun isOpened(entryId: String) = entryId in opened
    internal fun openedIds(): Set<String> = opened

    /** The id of the album, artist or playlist [entry] shows; null for any other page. */
    private fun itemOf(entry: NavBackStackEntry): String? {
        val d = entry.destination
        return when {
            d.hasRoute(AlbumRoute::class) -> entry.toRoute<AlbumRoute>().id
            d.hasRoute(ArtistRoute::class) -> entry.toRoute<ArtistRoute>().id
            d.hasRoute(PlaylistRoute::class) -> entry.toRoute<PlaylistRoute>().id
            else -> null
        }
    }

    /**
     * Whether [target] opens out of a card of [initial] (and remembers which): the cover of that
     * album, artist or playlist on [initial] nearest the finger that has just tapped.
     */
    internal fun opensFromCard(initial: NavBackStackEntry, target: NavBackStackEntry): Boolean {
        if (origins.containsKey(target.id)) return true
        if (target.id in opened) return false
        val item = itemOf(target) ?: return false
        if (tap == Offset.Unspecified || System.currentTimeMillis() - tapAt > TAP_FRESH_MS) return false
        val reach = TAP_REACH_DP * density
        val band = TAP_ROW_SLACK_DP * density
        val found = spots.values
            .filter { it.entryId == initial.id && it.ref.itemId == item }
            .mapNotNull { s -> s.rect()?.let { s to it } }
            .map { (s, r) -> Triple(s, r, distance(r, tap)) }
            // Near the cover, or anywhere along its row: a chip or a list row has its cover at one
            // end and is tapped as often on its title, far from it (Rubén's tablet video, 27-oct:
            // «Romance» tapped on its name slid in from the side instead of opening out of it).
            .filter { (_, r, d) -> d <= reach || tap.y in (r.top - band)..(r.bottom + band) }
            .minByOrNull { it.third } ?: return false
        val (spot, rect) = found
        origins[target.id] = CardOrigin(initial.id, item, rect, radiusOf(spot.shape, rect.size), spot.ref, spot.localPath, spot.size)
        return true
    }

    /**
     * The cover under [point] (root coordinates) on screen now, with its corner radius: a card
     * long-pressed, which its menu grows out of (Rubén, 27-oct). The smallest, if several overlap.
     */
    internal fun coverAt(point: Offset): Pair<Rect, Float>? = spots.values
        .mapNotNull { s -> s.rect()?.takeIf { it.contains(point) }?.let { r -> Triple(s, r, r.width * r.height) } }
        .minByOrNull { it.third }
        ?.let { (s, r, _) -> r to radiusOf(s.shape, r.size) }

    /** The card [origin] came from, where it is now (it may have moved, e.g. on rotating). */
    internal fun liveOrigin(origin: CardOrigin): Rect? = spots.values
        .filter { it.entryId == origin.fromEntry && it.ref.itemId == origin.itemId }
        .mapNotNull { it.rect() }
        .minByOrNull { distance(it, origin.rect.center) }

    /**
     * Where to go back into: the card where it is now; where it was when the page opened while
     * the page behind is not laid out yet; null if that page is there but the card is not (it was
     * scrolled away): then the page fades towards the middle instead.
     */
    internal fun returnRect(origin: CardOrigin): Rect? {
        liveOrigin(origin)?.let { return it }
        val pageBehindShown = spots.values.any { it.entryId == origin.fromEntry && it.rect() != null }
        return if (pageBehindShown) null else origin.rect
    }

    internal fun forget(entryId: String) {
        origins.remove(entryId)
        opened.remove(entryId)
    }

    private fun radiusOf(shape: Shape, size: Size): Float =
        when (val o = shape.createOutline(size, LayoutDirection.Ltr, Density(density))) {
            is Outline.Rounded -> o.roundRect.topLeftCornerRadius.x
            else -> 0f
        }

    private fun distance(r: Rect, p: Offset): Float {
        val dx = maxOf(r.left - p.x, 0f, p.x - r.right)
        val dy = maxOf(r.top - p.y, 0f, p.y - r.bottom)
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}

/** A cover says where it is, for a page to open out of it (only while the transformation is on). */
@Composable
internal fun Modifier.artSpot(ref: ArtworkRef?, localPath: String?, size: ArtSize, shape: Shape): Modifier {
    val transform = LocalArtSpots.current ?: return this
    val entry = LocalEntryId.current ?: return this
    if (ref == null) return this
    val key = remember { Any() }
    val spot = remember(entry, ref, localPath, size, shape) { ArtSpot(entry, ref, localPath, size, shape) }
    DisposableEffect(transform, spot) {
        transform.put(key, spot)
        onDispose { transform.remove(key) }
    }
    return onGloballyPositioned { if (spot.coordinates !== it) spot.coordinates = it }
}

/** Where the finger goes down inside the pages (it picks the card a page opens from). */
@Composable
internal fun Modifier.cardTaps(transform: CardTransform?): Modifier {
    if (transform == null) return this
    transform.density = LocalDensity.current.density
    val holder = remember { PageBounds() }
    return onGloballyPositioned { holder.coordinates = it }.pointerInput(transform) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.firstOrNull { it.changedToDown() } ?: continue
                val c = holder.coordinates?.takeIf { it.isAttached } ?: continue
                transform.tapped(c.localToRoot(down.position))
            }
        }
    }
}

/**
 * A detail page (album, artist, playlist) that may open out of a card, as iOS's zoom transition
 * (Music opens albums this way since iOS 18): the whole page, laid out as always, is scaled down
 * into the card's place and grows from there to the screen, its corners going from the card's to
 * straight; the card's own picture covers it at first and dissolves into it, so the start is
 * exactly the card. Everything moves as one: nothing is revealed through a moving window and no
 * picture travels on its own. Going back (button, gesture, predictive back following the finger)
 * it shrinks into the same card, and the picture comes back over it as it lands.
 */
@Composable
internal fun AnimatedContentScope.CardPage(
    entry: NavBackStackEntry,
    nav: NavHostController,
    transform: CardTransform?,
    /** The card's picture (the cover itself; a test draws its own). */
    picture: @Composable (CardOrigin) -> Unit = { CardPicture(it) },
    content: @Composable () -> Unit,
) {
    // Which card it opens from, known in its very first composition: the NavHost only asks (in its
    // transitions) once the page is already composed, and a page composed without it drew itself
    // whole on its first frames instead of opening out of the card.
    val origin = transform?.let { tr ->
        tr.origins[entry.id] ?: nav.previousBackStackEntry?.takeIf { entry.id !in tr.openedIds() }?.let { below ->
            if (tr.opensFromCard(below, entry)) tr.origins[entry.id] else null
        }
    }
    val p by transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) tween(CARD_OPEN_MS, easing = OpenEasing)
            else tween(CARD_CLOSE_MS, easing = CloseEasing)
        },
        label = "cardPage",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val stack by nav.currentBackStack.collectAsState()
    // Opening: the first time it comes in. Going back: leaving while it is the page on top (the
    // predictive gesture) or no longer in the back stack; not when another page goes over it.
    val leaving = transition.targetState == EnterExitState.PostExit
    val onTop = stack.lastOrNull()?.id == entry.id
    val inStack = stack.any { it.id == entry.id }
    // Going back means back to the page it opened from (not, e.g., a tab switch taking it away).
    val closing = origin != null && leaving && (onTop || (!inStack && stack.lastOrNull()?.id == origin.fromEntry))
    // Opening: only the first time it comes in (coming back to it from a page over it, it does not
    // open again). Once it has started going back (the predictive gesture) it keeps the card's
    // shape until it is all the way open or gone, also if the gesture is cancelled halfway: the
    // page grows back instead of jumping to the whole screen.
    var opened by remember { mutableStateOf(transform == null || origin == null || transform.isOpened(entry.id)) }
    var wentBack by remember { mutableStateOf(false) }
    LaunchedEffect(closing) { if (closing) wentBack = true }
    LaunchedEffect(transition.currentState, transition.isRunning) {
        if (transition.currentState == EnterExitState.Visible && !transition.isRunning) {
            transform?.markOpened(entry.id)
            opened = true
            wentBack = false
        }
    }
    // Always the same layout, with or without the card (switching it on or off keeps the page).
    val active = transform != null && origin != null && (closing || (!leaving && (!opened || wentBack)))
    DisposableEffect(entry.id) {
        onDispose { if (nav.currentBackStack.value.none { it.id == entry.id }) transform?.forget(entry.id) }
    }
    val holder = remember { PageBounds() }
    // Where the card is for this frame (read while drawing): null when it is not on screen.
    val card: () -> Rect? = {
        if (!active || transform == null || origin == null) null
        else holder.bounds()?.let { page -> transform.returnRect(origin)?.takeIf { it.overlaps(page) } }
    }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { holder.coordinates = it }
            .graphicsLayer {
                // Read before anything that may return early: a layer only redraws for the states it
                // read, and one that returned before reading the progress stayed as it was for the
                // whole opening (invisible, then the page whole at the end).
                val p = p
                if (!active) return@graphicsLayer
                val page = holder.bounds()
                if (page == null) {
                    // Its very first frame, before it knows where it is: unseen (the card still shows)
                    // rather than whole for an instant.
                    alpha = 0f
                    return@graphicsLayer
                }
                val from = card()
                if (from == null) {
                    // The card is no longer on screen: a soft fade towards the middle instead.
                    alpha = p
                    val s = 0.9f + 0.1f * p
                    scaleX = s
                    scaleY = s
                    return@graphicsLayer
                }
                val frame = cardFrame(from.translate(-page.topLeft), size, p)
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = frame.scale
                scaleY = frame.scale
                // The part of the page that shows (frame.window) lands on the box.
                translationX = frame.box.left - frame.window.left * frame.scale
                translationY = frame.box.top - frame.window.top * frame.scale
                // Clipped to the growing box (in the page's own, unscaled size), rounded as the card.
                shape = BoxShape(frame.window, origin!!.radiusPx * (1f - p) / frame.scale)
                clip = true
            },
    ) {
        Box(Modifier.fillMaxSize().background(Sonora.colors.background)) { content() }
        // The card's picture over the page at first, filling the box: the opening starts exactly as
        // the card and dissolves into the page; going back it comes over the page as it lands.
        if (active && origin != null) {
            val start = origin.rect
            Box(
                Modifier
                    // Laid out at the size it covers (not scaled by a layer): a square as big as the
                    // box's longer side in the page's own size, centred across it, as the card's
                    // picture covers its place.
                    .layout { measurable, constraints ->
                        val frame = holder.bounds()?.let { page -> card()?.let { cardFrame(it.translate(-page.topLeft), holder.size(), p) } }
                        // Its very first frame (the page not placed yet): the window it will have at the
                        // start, the card's shape across the page, never the card's own size in pixels
                        // (laid out that small first, the picture stayed drawn that small while the page
                        // opened: CardTransformRenderTest, 27-oct).
                        val window = frame?.window ?: cardFrame(
                            start.translate(-start.topLeft),
                            Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
                            0f,
                        ).let { Rect(it.window.left, 0f, it.window.right, it.window.height) }
                        val side = maxOf(window.width, window.height).toInt().coerceAtLeast(1)
                        val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(side, side))
                        // Its own size is the page's: a child reporting more than its constraints is
                        // re-centred by Compose, which on a page wider than tall moved the picture up
                        // (Rubén's tablet videos, 27-oct). Centred on the window, as Artwork crops.
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(
                                (window.left + (window.width - side) / 2f).toInt(),
                                (window.top + (window.height - side) / 2f).toInt(),
                            )
                        }
                    }
                    .graphicsLayer {
                        // (The progress first, for the same reason as the page's.)
                        val p = p
                        alpha = if (card() == null) 0f else 1f - smoothstep(p / PICTURE_UNTIL)
                    },
            ) { picture(origin) }
        }
    }
}

/** The card's cover, as it was on the card (not a cover of the page: it must not be taken for its header). */
@Composable
private fun CardPicture(origin: CardOrigin) {
    androidx.compose.runtime.CompositionLocalProvider(LocalArtSpots provides null) {
        Artwork(
            origin.ref,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            size = origin.size,
            shape = RectangleShape,
            localPath = origin.localPath,
        )
    }
}

/**
 * Where the page is at [p] (0: in the card [from], 1: the whole page of [size]): its box on screen,
 * its scale, and [window], the part of the page (in its own, unscaled size) that shows in the box.
 */
internal class CardFrame(val box: Rect, val scale: Float, val window: Rect)

/**
 * The page's box at [p], from the card [from] to the whole page, and the page's scale in it: the
 * page covers the box (as iOS's zoom), keeping its proportions; from its top, and centred across
 * when it is wider than the box. On a phone upright that is the box's width, as before. On a page
 * wider than tall (a tablet sideways) fitting the width left the page shorter than the box near
 * the card, its bottom cut straight and the card showing under it (Rubén's videos, 27-oct).
 */
internal fun cardFrame(from: Rect, size: Size, p: Float): CardFrame {
    val box = lerpRect(from, Rect(Offset.Zero, size), p)
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val scale = maxOf(box.width / w, box.height / h).coerceIn(0.01f, 1f)
    val windowWidth = (box.width / scale).coerceAtMost(w)
    val windowHeight = (box.height / scale).coerceAtMost(h)
    val left = (w - windowWidth) / 2f
    return CardFrame(box, scale, Rect(left, 0f, left + windowWidth, windowHeight))
}

private fun smoothstep(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private class PageBounds {
    var coordinates: LayoutCoordinates? = null
    fun bounds(): Rect? = coordinates?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
    fun size(): Size = coordinates?.takeIf { it.isAttached }?.let { Size(it.size.width.toFloat(), it.size.height.toFloat()) } ?: Size(1f, 1f)
}

/** A rounded box inside the page (local coordinates). */
private class BoxShape(private val box: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(box, CornerRadius(radius)))
}

private fun lerpRect(a: Rect, b: Rect, t: Float) = Rect(
    a.left + (b.left - a.left) * t,
    a.top + (b.top - a.top) * t,
    a.right + (b.right - a.right) * t,
    a.bottom + (b.bottom - a.bottom) * t,
)
