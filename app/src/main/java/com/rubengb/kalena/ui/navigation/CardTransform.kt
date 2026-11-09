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
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.layout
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
/** The page's own content comes in over the second half (and leaves over the first going back). */
private const val CONTENT_FROM = 0.45f
/** The travelling picture hands over to the page's own header over the last part. */
private const val HANDOVER_FROM = 0.7f
/** How far (dp) from the finger a cover may be to count as the one tapped, and how long ago. */
private const val TAP_REACH_DP = 96f
private const val TAP_FRESH_MS = 800L

/** Material's emphasized curves: decelerating into the page, and into the card going back. */
private val OpenEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val CloseEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
/** Going back in Material: nearly one to one with the finger, ending softly. */
internal val FollowEasing = CubicBezierEasing(0.3f, 0.3f, 0.5f, 1f)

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
    /** Initials shown when there is no picture (artists): the travelling picture shows the same. */
    val monogram: String? = null,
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
    val monogram: String? = null,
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
        val candidates = spots.values
            .filter { it.entryId == initial.id && it.ref.itemId == item }
            .mapNotNull { s -> s.rect()?.let { s to it } }
            .map { (s, r) -> Triple(s, r, distance(r, tap)) }
        // The nearest within reach; else, when that album, artist or playlist has only one cover on
        // the page, that one (Jorge's video of 9-nov: a touch on the name of a tile of «accesos
        // rápidos», far from its small cover, opened the page with a plain fade, and back it faded
        // over Inicio instead of going into its tile).
        val found = candidates.filter { it.third <= reach }.minByOrNull { it.third }
            ?: candidates.singleOrNull()?.takeIf { it.third <= reach * 3 }
            ?: return false
        val (spot, rect) = found
        origins[target.id] = CardOrigin(initial.id, item, rect, radiusOf(spot.shape, rect.size), spot.ref, spot.localPath, spot.size, spot.monogram)
        return true
    }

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

    /**
     * [returnRect] in the coordinates of [page] (the page going back, as it is drawn): measured
     * from the card itself, so whatever moves or scales the page on the way (the back gesture
     * shrinking it) is taken into account. Jorge's video of 4-nov: measured from the screen and
     * then placed inside the shrunk page, the page landed a row above its card, and stayed there
     * over another cover while its spring settled.
     */
    internal fun returnRectIn(origin: CardOrigin, page: LayoutCoordinates): Rect? {
        if (!page.isAttached) return null
        val live = spots.values
            .filter { it.entryId == origin.fromEntry && it.ref.itemId == origin.itemId }
            .mapNotNull { s -> s.coordinates?.takeIf { it.isAttached && it.size.width > 0 && it.size.height > 0 } }
            .minByOrNull { c -> distance(Rect(c.positionInRoot(), Size(c.size.width.toFloat(), c.size.height.toFloat())), origin.rect.center) }
        if (live != null) return page.localBoundingBoxOf(live, clipBounds = false)
        val pageBehindShown = spots.values.any { it.entryId == origin.fromEntry && it.rect() != null }
        return if (pageBehindShown) null else origin.rect.translate(-page.positionInRoot())
    }

    /** The page's own header picture of [itemId] (its biggest cover of it), if laid out. */
    internal fun heroOf(entryId: String, itemId: String): Pair<Rect, Float>? = spots.values
        .filter { it.entryId == entryId && it.ref.itemId == itemId }
        .mapNotNull { s -> s.rect()?.let { it to radiusOf(s.shape, it.size) } }
        .maxByOrNull { it.first.width * it.first.height }

    internal fun forget(entryId: String) {
        origins.remove(entryId)
        opened.remove(entryId)
    }

    private fun radiusOf(shape: Shape, size: Size): Float =
        when (val o = shape.createOutline(size, LayoutDirection.Ltr, Density(density))) {
            is Outline.Rounded -> o.roundRect.topLeftCornerRadius.x
            // A shape with no corners (the cookie of «Artista del día»): the prototype's 16
            // (`parseFloat(borderRadius) || 16`).
            is Outline.Generic -> 16f * density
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
internal fun Modifier.artSpot(ref: ArtworkRef?, localPath: String?, size: ArtSize, shape: Shape, monogram: String? = null): Modifier {
    val transform = LocalArtSpots.current ?: return this
    val entry = LocalEntryId.current ?: return this
    if (ref == null) return this
    val key = remember { Any() }
    val spot = remember(entry, ref, localPath, size, shape, monogram) { ArtSpot(entry, ref, localPath, size, shape, monogram) }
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
 * A detail page (album, artist, playlist) that may open out of a card: while it opens or goes
 * back it is clipped to a box growing from the card's picture to the whole page (or shrinking into
 * it), its content fading, and the card's picture travels to its header.
 */
@Composable
internal fun AnimatedContentScope.CardPage(
    entry: NavBackStackEntry,
    nav: NavHostController,
    transform: CardTransform?,
    content: @Composable () -> Unit,
) {
    val origin = transform?.origins?.get(entry.id)
    // Style Material: the prototype's container transform (`makeMorph`) on its spatial spring.
    val material = Sonora.visual.material
    val p by transition.animateFloat(
        transitionSpec = {
            // Going back follows the finger (the back gesture plays this by its progress): a spring
            // does 90 % of its way in the first quarter of its time, so with 30 % of the gesture the
            // page was already gone (Rubén's video of 4-nov, measured in CardBackShots). Opening, and
            // coming back when the gesture is let go halfway, keep the prototype's spring.
            if (material && targetState == EnterExitState.Visible) androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 380f, visibilityThreshold = 0.0005f)
            else if (material) tween(CARD_CLOSE_MS, easing = FollowEasing)
            else if (targetState == EnterExitState.Visible) tween(CARD_OPEN_MS, easing = OpenEasing)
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
    if (material) {
        MaterialCardPage(active, transform, origin, holder, { p }, content)
        return
    }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { holder.coordinates = it }
            .graphicsLayer {
                if (!active || transform == null || origin == null) return@graphicsLayer
                val page = holder.bounds() ?: return@graphicsLayer
                val from = transform.returnRect(origin)?.takeIf { it.overlaps(page) }
                if (from == null) {
                    // The card is no longer on screen: a soft fade towards the middle instead.
                    alpha = p
                    val s = 0.9f + 0.1f * p
                    scaleX = s
                    scaleY = s
                    return@graphicsLayer
                }
                val box = lerpRect(from.translate(-page.topLeft), Rect(Offset.Zero, size), p)
                shape = BoxShape(box, origin.radiusPx * (1f - p))
                clip = true
            }
            // The card's surface growing (the page's content fades in over it).
            .then(if (active) Modifier.background(Sonora.colors.background) else Modifier),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Sonora.colors.background)
                .graphicsLayer { if (active) alpha = ((p - CONTENT_FROM) / (1f - CONTENT_FROM)).coerceIn(0f, 1f) },
        ) { content() }
        if (active && transform != null && origin != null) TravellingPicture(transform, entry.id, origin, holder) { p }
    }
}

/** The card's picture on its way to the page's header (or back), handing over to the header at the end. */
@Composable
private fun TravellingPicture(
    transform: CardTransform,
    entryId: String,
    origin: CardOrigin,
    page: PageBounds,
    progress: () -> Float,
) {
    val density = LocalDensity.current
    val start = origin.rect
    Box(
        Modifier
            .size(with(density) { start.width.toDp() }, with(density) { start.height.toDp() })
            .graphicsLayer {
                val p = progress()
                val bounds = page.bounds() ?: return@graphicsLayer
                val from = transform.returnRect(origin)?.takeIf { it.overlaps(bounds) }
                if (from == null) {
                    alpha = 0f
                    return@graphicsLayer
                }
                // The page's header if it is laid out already, else where a header picture
                // usually is (the whole width at the top), handing over softly in that case.
                val hero = transform.heroOf(entryId, origin.itemId)
                // Jorge's video of 9-nov: back from an artist's page scrolled down, its header (off
                // the top) flew down onto the grid as a big square. A header mostly out of sight
                // has no picture to fly: the page shrinks into the card, whose own picture shows.
                // (Scrolled far enough, the header is not laid out at all: none, on a page that had
                // opened all the way.)
                val heroGone = hero == null && transform.isOpened(entryId)
                if (heroGone || (hero != null && hero.first.bottom < bounds.top + hero.first.height * 0.3f)) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val to = hero?.first ?: Rect(bounds.left, bounds.top, bounds.right, bounds.top + bounds.width)
                val toRadius = hero?.second ?: 0f
                val r = lerpRect(from, to, p)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = r.left - bounds.left
                translationY = r.top - bounds.top
                scaleX = r.width / start.width
                scaleY = r.height / start.height
                val radius = origin.radiusPx + (toRadius * start.width / to.width.coerceAtLeast(1f) - origin.radiusPx) * p
                shape = RoundedCornerShape(radius.coerceAtLeast(0f))
                clip = true
                alpha = 1f - ((p - HANDOVER_FROM) / (1f - HANDOVER_FROM)).coerceIn(0f, 1f)
            },
    ) {
        // Not a cover of the page (it must not be taken for its header).
        androidx.compose.runtime.CompositionLocalProvider(LocalArtSpots provides null) {
            Artwork(
                origin.ref,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                size = origin.size,
                shape = RectangleShape,
                localPath = origin.localPath,
                monogram = origin.monogram,
            )
        }
    }
}

private class PageBounds {
    var coordinates: LayoutCoordinates? = null
    fun bounds(): Rect? = coordinates?.takeIf { it.isAttached }?.let { Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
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

/**
 * Style Material's opening out of a card, exactly the prototype's `makeMorph`: a box grows from the
 * card's picture to the whole page (its corners from the card's to straight) and the page, laid
 * out at its full size, is scaled into it from its top-left corner (`scale(w / W)`); the page's
 * content fades in between 12 % and 57 % of the way, while the card's picture, filling the box,
 * fades out over the first 35 %. It runs on the spatial spring (stiffness 380, damping 0.8: a
 * touch past the end, up to 103 %), and back the same way into the card.
 */
@Composable
private fun MaterialCardPage(
    active: Boolean,
    transform: CardTransform?,
    origin: CardOrigin?,
    holder: PageBounds,
    progress: () -> Float,
    content: @Composable () -> Unit,
) {
    val surface = androidx.compose.material3.MaterialTheme.colorScheme.surface
    // Where the box is now, in the page's coordinates (null: no card to grow from).
    fun box(): Pair<Rect, Float>? {
        if (!active || transform == null || origin == null) return null
        val coords = holder.coordinates?.takeIf { it.isAttached } ?: return null
        val full = Rect(Offset.Zero, Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
        val from = transform.returnRectIn(origin, coords)?.takeIf { it.overlaps(full) } ?: return null
        val q = progress().coerceIn(0f, 1.03f)
        return lerpRect(from, full, q) to origin.radiusPx * (1f - progress().coerceIn(0f, 1f))
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { holder.coordinates = it }) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val b = box()
                    if (b == null) {
                        // No card on screen (scrolled away): a soft fade towards the middle.
                        if (active) { alpha = progress().coerceIn(0f, 1f); val s = 0.9f + 0.1f * progress().coerceIn(0f, 1f); scaleX = s; scaleY = s }
                        return@graphicsLayer
                    }
                    val (r, radius) = b
                    val scale = r.width / size.width
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = r.left
                    translationY = r.top
                    scaleX = scale
                    scaleY = scale
                    // The box is as tall as it is (not the page scaled): clip the page to it.
                    shape = BoxShape(Rect(0f, 0f, size.width, r.height / scale), radius / scale)
                    clip = true
                }
                .background(surface),
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { if (active && box() != null) alpha = ((progress() - 0.12f) / 0.45f).coerceIn(0f, 1f) }) { content() }
            // The card's picture, filling the box, fading out over the first 35 %.
            if (active && origin != null) {
                Box(
                    Modifier
                        // As tall as the box's part of the page, so the picture is cropped to it (object-fit: cover).
                        .layout { m, c ->
                            val b = box()
                            val h = if (b == null || c.maxWidth == 0) 1 else (b.first.height * c.maxWidth / b.first.width).toInt().coerceIn(1, c.maxHeight.coerceAtLeast(1) * 2)
                            val placed = m.measure(androidx.compose.ui.unit.Constraints.fixed(c.maxWidth, h))
                            layout(c.maxWidth, c.maxHeight) { placed.place(0, 0) }
                        }
                        .graphicsLayer {
                            // It stays a little longer (Jorge's video of 9-nov, tablet: past a third of
                            // the way the box was the page not drawn yet, a big black square).
                            alpha = if (box() == null) 0f else 1f - ((progress() - 0.2f) / 0.4f).coerceIn(0f, 1f)
                        },
                ) {
                    androidx.compose.runtime.CompositionLocalProvider(LocalArtSpots provides null) {
                        Artwork(origin.ref, contentDescription = null, modifier = Modifier.fillMaxSize(), size = origin.size, shape = RectangleShape, localPath = origin.localPath, monogram = origin.monogram)
                    }
                }
            }
        }
    }
}
