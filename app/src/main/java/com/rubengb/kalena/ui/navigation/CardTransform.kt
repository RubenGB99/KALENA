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
import androidx.compose.foundation.layout.requiredSize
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
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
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
import coil3.compose.asPainter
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

/**
 * How old a tap may be (ms). The tests raise it: on a slow test machine a page sometimes came out
 * more than 800 ms after its tap and opened without the card (measured: 1 run in 3), which is not
 * what a phone does and made the frames measured wrong.
 */
internal var tapFreshMs = TAP_FRESH_MS

/** Material's emphasized curves: decelerating into the page, and into the card going back. */
private val OpenEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
private val CloseEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
/** Material's opening (Rubén, 9-nov): the cover travels, then the page opens out of it. */
internal const val MATERIAL_OPEN_MS = 500
internal const val MATERIAL_CLOSE_MS = 500
/**
 * Opening runs evenly in time; each part (the cover's journey, the window) has its own curve.
 * With one curve for all, the emphasized one did 85 % of the way in the first 37 % of the time and
 * the standard one hardly moved for 90 ms: the journey was barely seen (measured in CardCoverShots).
 */
private val MaterialOpenEasing = androidx.compose.animation.core.LinearEasing
/**
 * Each part's own curve: starting and ending at 60 % of its mean speed, 1,2 times it in the
 * middle (a cubic with those slopes). Material's standard curve starts at none: going back, the
 * page did not move for 160 ms after the press (measured in CardCoverShots). The same both ways,
 * so letting the gesture go halfway changes nothing.
 */
private const val PART_END_SLOPE = 0.6f
/** Going back in Material: nearly one to one with the finger, ending softly. */
internal val FollowEasing = CubicBezierEasing(0.3f, 0.3f, 0.5f, 1f)

/** The covers inside the pages, while the transformation is on (null otherwise: nothing is kept). */
val LocalArtSpots = staticCompositionLocalOf<CardTransform?> { null }

/** How open a page coming out of a card is: 0 only its cover, 1 all of it (always 1 without that opening). Read it while drawing. */
val LocalPageOpen = staticCompositionLocalOf<() -> Float> { { 1f } }

/** The page (back stack entry) a cover is in. */
val LocalEntryId = staticCompositionLocalOf<String?> { null }

/**
 * A page's header cover that its parent rounds (Material's album and playlist cover): its corner
 * (px) for its width (px), for the page to close onto it with the same corners.
 */
val LocalHeroCorner = staticCompositionLocalOf<((Float) -> Float)?> { null }

/**
 * The picture a cover is showing right now ([Artwork]: Jellyfin's, or Apple Music's over it for an
 * artist). The page that opens out of the card carries this same picture (Rubén's video of 11-nov,
 * 15:47: opening an artist, a dark box grew with no photo in it for 200 ms: the travelling copy
 * asked for its picture again, and an artist's Apple photo comes a while later).
 */
internal class ShownPicture {
    var jellyfin by mutableStateOf<coil3.Image?>(null)
    var apple by mutableStateOf<coil3.Image?>(null)
    /** Apple's over Jellyfin's, as drawn. */
    val current: coil3.Image? get() = apple ?: jellyfin
}

/** A cover on screen: where it is, its picture and its shape. */
internal class ArtSpot(
    val entryId: String,
    val ref: ArtworkRef,
    val localPath: String?,
    val size: ArtSize,
    val shape: Shape,
    /** Initials shown when there is no picture (artists): the travelling picture shows the same. */
    val monogram: String? = null,
    /** A page's header cover rounded by its parent: its corner (px) for its width (px). */
    val corner: ((Float) -> Float)? = null,
    /** What it shows. */
    val picture: ShownPicture? = null,
    /**
     * The album, artist or playlist it stands for: its picture's own item unless told otherwise. A
     * pill in Inicio can show a song's own picture for its album (Jorge's video, 18-nov: «Borondo»
     * opened with no animation, its picture being its song's, not its album's).
     */
    val itemId: String = ref.itemId,
    /** A playlist's mark over it (Kalena's frame, K and name): the travelling picture carries it too. */
    val mark: com.rubengb.kalena.ui.components.CoverMark? = null,
) {
    var coordinates: LayoutCoordinates? = null

    /** Where it was last laid out (root coordinates): kept when its page leaves the screen. */
    var lastRect: Rect? = null

    /** Its whole box (not clipped by a list it is half out of: a clipped one squashed the picture). */
    fun rect(): Rect? = coordinates?.takeIf { it.isAttached }
        ?.let { Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        ?.takeIf { it.width > 0f && it.height > 0f }
}

internal enum class PageKind { EXPLORE, ARTIST, ALBUM }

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
    /** The picture the card was showing when tapped: the one that travels. */
    val picture: coil3.Image? = null,
    /** The card's mark (a playlist's frame, K and name), drawn on the travelling picture (3.3.3). */
    val mark: com.rubengb.kalena.ui.components.CoverMark? = null,
    /** The card's cover's shape, for that mark. */
    val markShape: Shape? = null,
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

    /**
     * The card a page is going into or coming out of (its cover travels: the card's own one is
     * not drawn meanwhile, so there are never two).
     */
    internal var travelling by mutableStateOf<CardOrigin?>(null)

    /**
     * Whether [spot] is that card. Only that one: the same album twice on Inicio («Redescubre»
     * and «Sin estrenar»), both hid while one travelled, and it looked like the cover flew out of
     * two places (Rubén's video of 11-nov, 18:54, tablet: «que la portada del álbum solo vuele de
     * donde pulso»). Read when drawing.
     */
    internal fun hides(spot: ArtSpot): Boolean {
        val t = travelling ?: return false
        if (t.fromEntry != spot.entryId || !sameItem(t.itemId, spot.itemId)) return false
        // (In a card carried whole, it goes with it.)
        return liveSpot(t) === spot && spot.rect()?.let { wholeRound(spot.entryId, it) } == null
    }

    /** The card [origin] came from: of the covers of its album on its page, the nearest to where it was. */
    private fun liveSpot(origin: CardOrigin): ArtSpot? = spots.values
        .filter { it.entryId == origin.fromEntry && sameItem(it.itemId, origin.itemId) }
        .mapNotNull { s -> s.rect()?.let { s to it } }
        .minByOrNull { (_, r) -> distance(r, origin.rect.center) }
        ?.first

    /** The cards round covers (Material's CoverCard): drawn by [cardShell], carried on the way (3.3.3). */
    private val shells = LinkedHashMap<Any, CardShell>()

    internal fun putShell(key: Any, shell: CardShell) { shells[key] = shell }
    internal fun removeShell(key: Any) { shells.remove(key) }

    /**
     * The card round [origin]'s cover, if it has one: the one on its page holding the cover's live
     * spot (Jorge, 23-nov: «la tarjeta de alrededor» stayed still while the picture flew).
     */
    internal fun shellOf(origin: CardOrigin): CardShell? {
        val spot = liveSpot(origin)?.rect() ?: return null
        return shells.values.firstOrNull { sh ->
            sh.entryId == origin.fromEntry && sh.rect()?.let { it.contains(spot.center) && it.width >= spot.width - 1f } == true
        }
    }

    /** The card carried whole that holds a cover at [rect], if it is in one. */
    private fun wholeRound(entryId: String, rect: Rect): CardShell? =
        shells.values.firstOrNull { it.whole != null && it.entryId == entryId && it.rect()?.contains(rect.center) == true }

    /** Whether [shell] is the card the travelling page goes into or comes out of (read when drawing). */
    internal fun hidesShell(shell: CardShell): Boolean {
        val t = travelling ?: return false
        if (t.fromEntry != shell.entryId) return false
        return shellOf(t) === shell
    }

    internal fun put(key: Any, spot: ArtSpot) {
        spots[key] = spot
        // Its page is on screen again: its covers are live, the ones kept from before are not needed.
        left.remove(spot.entryId)
    }

    internal fun remove(key: Any) {
        val spot = spots.remove(key) ?: return
        // A page that goes under another leaves the screen (and its covers): kept with where they
        // were, for going back into one of them ([backIntoCard]).
        if (spot.lastRect != null) left.getOrPut(spot.entryId) { ArrayList() }.add(spot)
    }

    /** Covers of pages no longer on screen, by page, as they were when it left. */
    private val left = HashMap<String, MutableList<ArtSpot>>()

    /** The pages' area (root coordinates). */
    internal var area: Rect? = null

    /**
     * Whether [leaving] goes back into a card of [back]. The one it opened out of; else (it opened
     * from the player, a menu, a link) the biggest cover of the same album, artist or playlist on
     * [back] that is on screen (Rubén, 12-nov, 14:07: «quiero que siempre que use el gesto ir hacia
     * atrás haga el vuelo si hay una imagen»), as if it had opened out of it.
     */
    internal fun backIntoCard(leaving: NavBackStackEntry, back: NavBackStackEntry): Boolean {
        origins[leaving.id]?.let { return it.fromEntry == back.id }
        val item = itemOf(leaving) ?: return false
        val screen = area ?: return false
        fun visible(r: Rect): Float {
            val i = r.intersect(screen)
            return if (i.width > 0f && i.height > 0f) i.width * i.height else 0f
        }
        val (spot, rect) = (spots.values + left[back.id].orEmpty())
            .filter { it.entryId == back.id && sameItem(it.itemId, item) }
            .mapNotNull { s -> (s.rect() ?: s.lastRect)?.let { s to it } }
            // Wholly (or mostly) on screen; of those, the biggest.
            .filter { (_, r) -> visible(r) >= 0.6f * r.width * r.height }
            .maxByOrNull { (_, r) -> r.width * r.height }
            ?: return false
        origins[leaving.id] = CardOrigin(back.id, item, rect, wholeRound(spot.entryId, rect)?.whole ?: radiusOf(spot.shape, rect.size), spot.ref, spot.localPath, spot.size, spot.monogram, spot.picture?.current, spot.mark, spot.shape)
        // Open already: going back it closes into the card.
        opened += leaving.id
        return true
    }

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
            d.hasRoute(FavoriteSongsRoute::class) -> com.rubengb.kalena.ui.material.LIBRARY_FAVORITES
            // Buscar's genres and decades (22-dic): their card's picture carries the same key.
            d.hasRoute(ExploreRoute::class) -> entry.toRoute<ExploreRoute>().let { "explore:${it.kind}:${it.id}" }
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
        if (tap == Offset.Unspecified || System.currentTimeMillis() - tapAt > tapFreshMs) return false
        val reach = TAP_REACH_DP * density
        val candidates = spots.values
            .filter { it.entryId == initial.id && sameItem(it.itemId, item) }
            .mapNotNull { s -> s.rect()?.let { s to it } }
            .map { (s, r) -> Triple(s, r, distance(r, tap)) }
        // The nearest within reach; else, when that album, artist or playlist has only one cover on
        // the page, that one (Jorge's video of 9-nov: a touch on the name of a tile of «accesos
        // rápidos», far from its small cover, opened the page with a plain fade, and back it faded
        // over Inicio instead of going into its tile).
        // Rubén's video of 12-nov, 13:30 (Buscar: the artist as the top result and again in
        // «Artistas»): a touch on the top result's name, far from its small picture, faded too, as
        // the artist had two pictures there. The picture in the finger's row is the one: the
        // nearest whose height takes in the finger, along the row (a name, its buttons).
        val found = candidates.filter { it.third <= reach }.minByOrNull { it.third }
            ?: candidates.filter { tap.y in it.second.top..it.second.bottom && it.third <= reach * 4 }.minByOrNull { it.third }
            ?: candidates.singleOrNull()?.takeIf { it.third <= reach * 3 }
            ?: return false
        val (spot, rect) = found
        origins[target.id] = CardOrigin(initial.id, item, rect, wholeRound(spot.entryId, rect)?.whole ?: radiusOf(spot.shape, rect.size), spot.ref, spot.localPath, spot.size, spot.monogram, spot.picture?.current, spot.mark, spot.shape)
        return true
    }

    /** The card [origin] came from, where it is now (it may have moved, e.g. on rotating). */
    internal fun liveOrigin(origin: CardOrigin): Rect? = liveSpot(origin)?.rect()

    /**
     * Where to go back into: the card where it is now; where it was when the page opened while
     * the page behind is not laid out yet; null if that page is there but the card is not (it was
     * scrolled away): then the page fades towards the middle instead.
     */
    internal fun returnRect(origin: CardOrigin): Rect? {
        // Not found now: where it was when the page opened (always into the card, 3.1.4).
        return liveOrigin(origin) ?: origin.rect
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
            .filter { it.entryId == origin.fromEntry && sameItem(it.itemId, origin.itemId) }
            .mapNotNull { s -> s.coordinates?.takeIf { it.isAttached && it.size.width > 0 && it.size.height > 0 } }
            .minByOrNull { c -> distance(Rect(c.positionInRoot(), Size(c.size.width.toFloat(), c.size.height.toFloat())), origin.rect.center) }
        if (live != null) return page.localBoundingBoxOf(live, clipBounds = false)
        // Not found now (Rubén's video of 11-nov, 01:05: every other time the page faded over
        // Inicio instead of going into its card, «solo quiero 1 animación»): where it was when the
        // page opened. Always into the card, never a fade instead.
        return origin.rect.translate(-page.positionInRoot())
    }

    /** The page's own header cover of [itemId] (its biggest), where it is laid out and its corner. */
    internal fun heroSpot(entryId: String, itemId: String): ArtSpot? = spots.values
        .filter { it.entryId == entryId && sameItem(it.itemId, itemId) && it.coordinates?.isAttached == true }
        .maxByOrNull { s -> s.coordinates!!.size.let { it.width.toLong() * it.height } }
        ?.takeIf { s -> s.coordinates!!.size.let { it.width > 0 && it.height > 0 } }

    /** The biggest picture laid out on page [entryId] (an artist's header). */
    internal fun biggestSpot(entryId: String): ArtSpot? = spots.values
        .filter { it.entryId == entryId && it.coordinates?.isAttached == true }
        .maxByOrNull { s -> s.coordinates!!.size.let { it.width.toLong() * it.height } }
        ?.takeIf { s -> s.coordinates!!.size.let { it.width > 0 && it.height > 0 } }

    /** What kind of page [entry] is: its header cover is laid out differently. */
    internal fun kindOf(entry: NavBackStackEntry): PageKind? {
        val d = entry.destination
        return when {
            d.hasRoute(AlbumRoute::class) || d.hasRoute(PlaylistRoute::class) || d.hasRoute(FavoriteSongsRoute::class) -> PageKind.ALBUM
            d.hasRoute(ExploreRoute::class) -> PageKind.EXPLORE
            d.hasRoute(ArtistRoute::class) -> PageKind.ARTIST
            else -> null
        }
    }

    /** The page's own header picture of [itemId] (its biggest cover of it), if laid out. */
    internal fun heroOf(entryId: String, itemId: String): Pair<Rect, Float>? = spots.values
        .filter { it.entryId == entryId && sameItem(it.itemId, itemId) }
        .mapNotNull { s -> s.rect()?.let { it to radiusOf(s.shape, it.size) } }
        .maxByOrNull { it.first.width * it.first.height }

    /** The picture the card [entryId]'s page opened from was showing (its header shows it until its own comes). */
    internal fun cardPicture(entryId: String?): coil3.Image? = entryId?.let { origins[it]?.picture }

    internal fun forget(entryId: String) {
        origins.remove(entryId)
        opened.remove(entryId)
        left.remove(entryId)
    }

    internal fun cornerOf(shape: Shape, size: Size): Float = when (val o = shape.createOutline(size, LayoutDirection.Ltr, Density(density))) {
        is Outline.Rounded -> o.roundRect.topLeftCornerRadius.x
        else -> 0f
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
/** A card round a cover (Material's CoverCard): what it draws is kept to carry with the picture. */
internal class CardShell(
    val entryId: String, val layer: androidx.compose.ui.graphics.layer.GraphicsLayer,
    /** What it draws goes over its picture (Buscar's genres and decades: their shade and name), not round it. */
    val over: Boolean = false,
    /** …with its picture in it (a decade: its four covers, one of them the one that flies): the whole card, with this corner (px), as the page opens; else, gone halfway through the journey. */
    val whole: Float? = null,
) {
    var coordinates: LayoutCoordinates? = null
    fun rect(): Rect? = coordinates?.takeIf { it.isAttached }
        ?.let { Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        ?.takeIf { it.width > 0f && it.height > 0f }
}

/**
 * The card round a cover that pages open out of (3.3.3, Jorge's video of 23-nov: the card stayed
 * still and empty while its picture flew, «que no se mueven con la imagen»). What it draws is
 * recorded every frame; while its page travels the card is not drawn here but carried with the
 * picture ([MaterialCardPage]), so near the card the whole card moves, frame, name and all.
 */
/** [cardShell] as a Modifier of its own (to put in a chain built elsewhere). */
@Composable
internal fun cardShellOrNot(): Modifier = Modifier.cardShell()

@Composable
internal fun Modifier.cardShell(over: Boolean = false, whole: androidx.compose.ui.unit.Dp? = null): Modifier {
    val transform = LocalArtSpots.current ?: return this
    val entry = LocalEntryId.current ?: return this
    val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    val key = remember { Any() }
    val corner = whole?.let { with(LocalDensity.current) { it.toPx() } }
    val shell = remember(entry, layer, corner) { CardShell(entry, layer, over || corner != null, corner) }
    DisposableEffect(transform, shell) {
        transform.putShell(key, shell)
        onDispose { transform.removeShell(key) }
    }
    return onGloballyPositioned { shell.coordinates = it }
        .drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            if (!transform.hidesShell(shell)) drawLayer(layer)
        }
}

@Composable
internal fun Modifier.artSpot(ref: ArtworkRef?, localPath: String?, size: ArtSize, shape: Shape, monogram: String? = null, picture: ShownPicture? = null, spotId: String? = null, mark: com.rubengb.kalena.ui.components.CoverMark? = null): Modifier {
    val transform = LocalArtSpots.current ?: return this
    val entry = LocalEntryId.current ?: return this
    // With no picture, the item it stands for (no tag: nothing is ever asked of Jellyfin for it).
    @Suppress("NAME_SHADOWING")
    val ref = ref ?: spotId?.let { ArtworkRef(it, null) } ?: return this
    val key = remember { Any() }
    val corner = LocalHeroCorner.current
    val spot = remember(entry, ref, localPath, size, shape, monogram, corner, picture, spotId, mark) { ArtSpot(entry, ref, localPath, size, shape, monogram, corner, picture, spotId ?: ref.itemId, mark) }
    DisposableEffect(transform, spot) {
        transform.put(key, spot)
        onDispose { transform.remove(key) }
    }
    return onGloballyPositioned {
        if (spot.coordinates !== it) spot.coordinates = it
        spot.rect()?.let { r -> spot.lastRect = r }
    }
        // Not drawn while its page's cover travels into it or out of it (only read when drawing).
        .drawWithContent { if (!transform.hides(spot)) drawContent() }
}

/** Where the finger goes down inside the pages (it picks the card a page opens from). */
@Composable
internal fun Modifier.cardTaps(transform: CardTransform?): Modifier {
    if (transform == null) return this
    transform.density = LocalDensity.current.density
    val holder = remember { PageBounds() }
    return onGloballyPositioned {
        holder.coordinates = it
        transform.area = Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))
    }.pointerInput(transform) {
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
            // The cover's journey (Rubén, 9-nov) wants time to be seen: the spring did almost all of
            // it in 130 ms (measured in CardCoverShots).
            if (material && targetState == EnterExitState.Visible) tween(MATERIAL_OPEN_MS, easing = MaterialOpenEasing)
            // Going back too evenly in time (the parts have their curves): the back gesture plays it
            // by its progress, so the page follows the finger one to one.
            else if (material) tween(MATERIAL_CLOSE_MS, easing = MaterialOpenEasing)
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
    // Material: what is shown follows the transition, at most 3,5 % of the way a frame (no faster
    // than opening and going back, 3,2 %; a finger at a normal pace neither); the
    // navigation library's own way
    // back when the gesture is let go halfway did (its tween on the gesture's fraction: still for
    // 100 ms, then the cover a quarter of the screen in one frame, measured in CardCoverShots).
    var shown by remember { mutableStateOf(p) }
    val catchingUp = material && kotlin.math.abs(shown - p) > 0.002f
    LaunchedEffect(material) {
        if (!material) return@LaunchedEffect
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                val dt = if (last == 0L) 16f else ((now - last) / 1_000_000f).coerceIn(1f, 64f)
                last = now
                val step = MAX_STEP_PER_16MS * dt / 16f
                shown += (p - shown).coerceIn(-step, step)
            }
        }
    }
    LaunchedEffect(transition.currentState, transition.isRunning, catchingUp) {
        if (transition.currentState == EnterExitState.Visible && !transition.isRunning && !catchingUp) {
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
        MaterialCardPage(active, transform, origin, holder, { shown }, entry.id, transform?.kindOf(entry), content)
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

/** Where everything is at one moment of Material's opening (page coordinates, before moving it). */
private class CoverMorph(
    /** What shows of the page, and its corner. */
    val clip: Rect,
    val radius: Float,
    /** The page carried so the cover lands where it is on its way to the card. */
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
    /** How open the window is (0: only the cover; 1: the whole page). */
    val open: Float,
    /** Where the page's cover is (page coordinates): the card's picture stands there on the way. */
    val stand: Rect,
    val standRadius: Float,
    /** How much of the card's picture shows over the page's cover. */
    val standAlpha: Float,
    /** How far the picture has gone from the card (0: on the card; 1: in the page's header). */
    val travel: Float,
    /** The card's picture (holder coordinates) and where the travelling one is now. */
    val card: Rect,
    val to: Rect,
)

/** A part of the way, on its own curve. */
private fun ease01(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    val m = PART_END_SLOPE
    return ((2f * m - 2f) * x + (3f - 3f * m)) * x * x + m * x
}

/**
 * Style Material's opening out of a card (Rubén, 9-nov, with his video and two mock-ups: «la
 * ventana se va haciendo más pequeña o más grande desde la portada», «sin tener que cambiar la
 * animación en mitad por la imagen de la portada»). Going back, the page does not move or shrink:
 * what shows of it closes onto its own header cover (corners to the cover's), and that cover,
 * the same picture all the way, travels into the card (corners to the card's), lifted (a shadow)
 * and with the screen behind dimmed a little while the window is big. Opening, the other way: the
 * card's cover travels to its place in the page and the page opens out of it. The card's own
 * cover is not drawn meanwhile, so there are never two.
 *
 * The two parts overlap: the cover's journey over the first 60 % of the time (p 0 → 0,6), the
 * window over the last 65 % (p 0,35 → 1), each on its own soft curve ([ease01]). A page still loading has its cover where it always is
 * (album and playlist: 260 wide, centred under the bar; artist: the photo across the top), with
 * the card's picture standing in until its own comes (the same picture). An artist's photo is
 * cropped to the card's shape on the way (its circle).
 *
 * Without the card on screen (scrolled away), the page's cover mostly out of sight (scrolled down)
 * or an unknown page: the earlier way, [boxMorph], the page fading as it shrinks into the card,
 * whose own picture shows (no picture laid over the page: Rubén did not want one on the way).
 */
@Composable
private fun MaterialCardPage(
    active: Boolean,
    transform: CardTransform?,
    origin: CardOrigin?,
    holder: PageBounds,
    progress: () -> Float,
    entryId: String,
    kind: PageKind?,
    content: @Composable () -> Unit,
) {
    val surface = androidx.compose.material3.MaterialTheme.colorScheme.surface
    val density = LocalDensity.current
    val statusTop = pageStatusTop(density)
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    val inside = remember { PageBounds() }
    val view = androidx.compose.ui.platform.LocalView.current
    // The window's corner while it is smaller than the page (Jorge's video of 25-nov, the back
    // gesture: the page shrank with square corners, round only near the card): the screen's own.
    val windowCorner = remember(view, density) { screenCornerPx(view, density) }
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val looks = LocalAppContainer.current.appleLooks

    /** Where the page's header cover is with the page at its top (and its corner), not laid out. */
    fun topHero(w: Float, h: Float): Triple<Rect, Float, Boolean>? {
        if (kind == null) return null
        return with(density) {
            when (kind) {
                // A genre or decade (3.14.5): the first of its four covers, which fill the header as an album's does.
                PageKind.EXPLORE -> com.rubengb.kalena.ui.material.albumCoverRect(w, h, tablet && com.rubengb.kalena.ui.material.splitScreen(configuration)).let {
                    Triple(Rect(it.topLeft, Size(it.width / 2f, it.height / 2f)), 0f, false)
                }
                // An album (3.13.15): its cover from edge to edge, square corners.
                PageKind.ALBUM -> Triple(com.rubengb.kalena.ui.material.albumCoverRect(w, h, tablet && com.rubengb.kalena.ui.material.splitScreen(configuration)), 0f, false)
                // A tablet held sideways (3.14.0): on the left as an album's cover, or whole in the
                // middle of its wide band; upright and on a phone, across the page.
                PageKind.ARTIST -> {
                    val sideways = tablet && com.rubengb.kalena.ui.material.splitScreen(configuration)
                    val beside = com.rubengb.kalena.ui.material.ArtistLayouts.besideFor(origin?.itemId, looks)
                    val band = 420.dp.toPx()
                    Triple(
                        if (sideways && beside) com.rubengb.kalena.ui.material.albumCoverRect(w, h, true)
                        else if (sideways) Rect((w - band) / 2f, 0f, (w + band) / 2f, band)
                        else Rect(0f, 0f, w, if (tablet) minOf(w, h * com.rubengb.kalena.ui.material.ArtistLayouts.TALL) else w),
                        0f, false,
                    )
                }
            }
        }
    }

    /** Where the page's header cover is (page coordinates) and its corner, laid out or not yet. */
    fun hero(page: LayoutCoordinates, w: Float, h: Float): Triple<Rect, Float, Boolean>? {
        if (transform == null || origin == null || kind == null) return null
        // An artist's page whose header goes by another id (one found by name, a photo of another
        // card of theirs): its biggest picture, the header, rather than a small copy at the top.
        (transform.heroSpot(entryId, origin.itemId) ?: if (kind == PageKind.ARTIST) transform.biggestSpot(entryId) else null)?.let { spot ->
            val r = page.localBoundingBoxOf(spot.coordinates!!, clipBounds = false)
            // Its own shape's corner when the page does not round it (the tablet's artist circle:
            // Jorge's video of 18-nov, the picture flew there square and then turned round).
            return Triple(r, spot.corner?.invoke(r.width) ?: transform.cornerOf(spot.shape, r.size), true)
        }
        // Where a page's cover is going to be is only for a page still opening (loading): one
        // that had opened and has none laid out has scrolled it away (Jorge's video of 9-nov):
        // out of sight, see [cover].
        if (transform.isOpened(entryId)) return Triple(Rect(0f, -1f, 0f, 0f), 0f, false)
        return topHero(w, h)
    }

    fun cover(): CoverMorph? {
        // Read first, always: a layer that asks before the page is placed gets null and, having
        // read no state, was never asked again (measured: the card's picture never drawn on the
        // way in, so the page's header, with the name and its shade, flew instead).
        val p = progress().coerceIn(0f, 1f)
        if (!active || transform == null || origin == null) return null
        val outer = holder.coordinates?.takeIf { it.isAttached } ?: return null
        val page = inside.coordinates?.takeIf { it.isAttached } ?: return null
        val full = Rect(Offset.Zero, Size(outer.size.width.toFloat(), outer.size.height.toFloat()))
        // (A card scrolled off the screen too: the page goes towards it, the one way.)
        val card = transform.returnRectIn(origin, outer)?.takeIf { it.width > 0f && it.height > 0f } ?: return null
        var (hero, heroRadius, laidOut) = hero(page, full.width, full.height) ?: return null
        // A cover mostly out of sight (a page scrolled down: an artist's photo gone off the top):
        // its place at the page's top, so the page goes back the one way (Rubén, 11-nov: «solo
        // quiero 1 animación»; before, it shrank into the card another way, or faded).
        val seen = if (hero.overlaps(full)) hero.intersect(full) else Rect.Zero
        if (hero.width < 1f || hero.height < 1f || seen.height < hero.height * 0.3f || seen.width < hero.width * 0.3f) {
            // Not a big picture flying down onto the card (Jorge's video of 9-nov): one the card's
            // size at the top of the page, where its header was.
            hero = Rect(Offset((full.width - card.width) / 2f, statusTop + with(density) { 8.dp.toPx() }), Size(card.width, card.height))
            heroRadius = origin.radiusPx
            laidOut = false
        }
        // The part of the cover with the card's shape (an artist's wide photo: the square with
        // their face, a little above the middle, as the header shows it).
        val ca = card.width / card.height
        val ha = hero.width / hero.height
        val crop = when {
            kotlin.math.abs(ca - ha) < 0.02f -> hero
            ha > ca -> { val cw = hero.height * ca; Rect(hero.center.x - cw / 2f, hero.top, hero.center.x + cw / 2f, hero.bottom) }
            else -> { val ch = hero.width / ca; val top = hero.top + (hero.height - ch) * 0.2f; Rect(hero.left, top, hero.right, top + ch) }
        }
        val open = ease01((p - WINDOW_FROM) / (1f - WINDOW_FROM))
        val travel = ease01(p / TRAVEL_TO)
        // The picture travels with the card's shape to that part (Rubén, 12-nov, 21:26: «una forma
        // más bonita y mejor que vuelen las imágenes y encajen mejor en la tablet, sobre todo
        // artistas»): before, it went to the whole header, on the tablet a band about 3 times as
        // wide as high, so it stretched on the way and came back as a flat strip into the circle
        // (measured). The rest of the page opens round it afterwards.
        // Its size grows by the same factor every step, not by the same pixels (Rubén, 12-nov,
        // 22:03: «como si fueses un cirujano diseñador de animaciones»): on the tablet the
        // artist's photo is 7.5 times the card, and going by pixels it grew 22% in its first frame
        // and 3% in its last (measured), a jump off the card. Its middle goes straight.
        val from = crop                              // in the page
        val grow = kotlin.math.exp(kotlin.math.ln(crop.width / card.width) * travel)
        val mid = androidx.compose.ui.geometry.lerp(card.center, crop.center, travel)
        val to = Rect(mid.x - card.width * grow / 2f, mid.y - card.height * grow / 2f, mid.x + card.width * grow / 2f, mid.y + card.height * grow / 2f)
        val sx = to.width / from.width
        val sy = to.height / from.height
        // Its corner, as a part of its size: a circle stays round until it starts growing.
        // An artist's round photo stays round all the way, also into a wide header (Jorge, 24-nov:
        // «algunas fotos en la transición se ponen cuadradas»: Omega, Keyshia Cole on the tablet);
        // the window then opens out of the circle.
        val roundArtist = kind == PageKind.ARTIST && origin.radiusPx >= card.width / 2f - 1f
        val heroCorner = if (roundArtist) 0.5f else heroRadius / crop.width
        // In its card (a card that travels with it, 3.3.3) it keeps the card's corner until the card
        // round it has faded, as the window opens: going by the journey, it was rounder than the
        // card's hole on the way and the hole's dark showed at its corners (3.6.7, measured).
        val shelled = transform.shellOf(origin) != null
        val corner = origin.radiusPx / card.width + (heroCorner - origin.radiusPx / card.width) * cornerShare(travel, open, shelled)
        val coverRadius = corner * from.width
        return CoverMorph(
            clip = lerpRect(from, Rect(Offset.Zero, Size(page.size.width.toFloat(), page.size.height.toFloat())), open),
            // (The page is drawn scaled by about sx: the screen's corner on screen, not sx of it.)
            radius = windowRadius(coverRadius, windowCorner / ((sx + sy) / 2f).coerceAtLeast(0.05f), open),
            scaleX = sx, scaleY = sy,
            translationX = to.left - from.left * sx,
            translationY = to.top - from.top * sy,
            open = open,
            stand = crop,
            // (A round artist's photo standing in for a header still loading: round, opening with the window.)
            // Otherwise the window's corner while it is closed round the picture, the header's as it
            // opens (Jorge's video of 25-nov, «las esquinas siguen mal»: before, the header's 28 dp
            // all the way; with a card bigger than the header, rounder than the window: the page
            // showed in a crescent at its corners and a playlist's frame lost them).
            standRadius = if (roundArtist) crop.width / 2f * (1f - open) + heroRadius * open else standCorner(coverRadius, heroRadius, open),
            // The card's picture (already loaded) travels: the page's own cover may still be
            // loading (a frame with no cover at all, measured). It gives way to the page's own as
            // the window opens; a page with no cover laid out yet keeps it until it has one.
            standAlpha = if (laidOut) 1f - ease01(open / 0.4f) else 1f,
            travel = travel,
            card = card,
            to = to,
        )
    }

    // The card's own cover is not drawn while this page's travels into it or out of it (its
    // picture is the one travelling: [CoverMorph.stand]); only once that one is drawn: the picture
    // comes a frame after the page (measured: one frame with no cover at all). Without a picture
    // (an artist with none), after 120 ms.
    // The card's picture carried along (what it was showing): drawn at once.
    // (Per card: a page opened without one gets it as it goes back, [CardTransform.backIntoCard],
    // and its picture is ready then, not 120 ms later: measured, 8 frames with no cover.)
    // («Favoritas»' picture is a drawing: nothing to load.)
    val drawn = origin?.itemId == com.rubengb.kalena.ui.material.LIBRARY_FAVORITES
    var standReady by remember(origin) { mutableStateOf(origin?.picture != null || drawn) }
    LaunchedEffect(active) { if (active) { kotlinx.coroutines.delay(120); standReady = true } }
    // Nor before the page knows where it is: its layer is set when it is placed, before it is told
    // where it was placed, so its first frame had no way to go (measured: a frame with nothing).
    var placed by remember { mutableStateOf(false) }
    // Whether the cover travels this time or the page shrinks the earlier way (no cover in sight),
    // decided as the page starts going or coming, not changed on the way.
    var coverWay by remember { mutableStateOf(true) }
    LaunchedEffect(active, placed) { if (active && placed) coverWay = cover() != null }
    val travelling = active && standReady && placed && coverWay && transform != null && origin != null && kind != null
    DisposableEffect(travelling) {
        val key = origin
        if (travelling && transform != null && key != null) transform.travelling = key
        onDispose { if (transform != null && transform.travelling === key) transform.travelling = null }
    }

    /** The card's own drawing, carried with its picture: round it (behind), or over it. */
    fun androidx.compose.ui.graphics.drawscope.DrawScope.shell(over: Boolean) {
        if (!coverWay) return
        val g = cover() ?: return
        val o = origin ?: return
        val shell = transform?.shellOf(o) ?: return
        if (shell.over != over) return
        val sc = shell.coordinates?.takeIf { it.isAttached } ?: return
        val outer = holder.coordinates?.takeIf { it.isAttached } ?: return
        val sr = outer.localBoundingBoxOf(sc, clipBounds = false)
        val k = g.to.width / g.card.width
        // Whole while the page is closed round it, fading only as the page opens out of it
        // (Jorge's video of 24-nov, tablet: holding the back gesture, the picture floated with
        // its card half faded, a ghost of its frame and «74 canciones» under it, or none at
        // all; before, it faded with the journey, gone at a third of it).
        val a = 1f - (if (shell.over && shell.whole == null) ease01(g.travel / 0.5f) else ease01(g.open / SHELL_FADE_TO))
        if (a <= 0f || !k.isFinite()) return
        val left = g.to.left - (g.card.left - sr.left) * k
        val top = g.to.top - (g.card.top - sr.top) * k
        drawContext.canvas.saveLayer(Rect(left, top, left + sr.width * k, top + sr.height * k), androidx.compose.ui.graphics.Paint().apply { alpha = a })
        withTransform({ translate(left, top); scale(k, k, Offset.Zero) }) { drawLayer(shell.layer) }
        drawContext.canvas.restore()
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { holder.coordinates = it }) {
        val ready = standReady && placed
        // The screen behind, dimmed a little while the window is big.
        if (active) Box(Modifier.fillMaxSize().drawBehind { if (coverWay) cover()?.let { drawRect(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.32f * it.open)) } })
        // The card round the picture travels with it, the same size to it (3.3.3), fading as the
        // page opens out of it; near the card, the card itself.
        if (active) Box(Modifier.fillMaxSize().drawBehind { if (ready) shell(over = false) })
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val g = if (coverWay) cover() else null
                    if (g == null) { boxMorph(active, transform, origin, holder, progress, windowCorner); return@graphicsLayer }
                    // Not before the travelling picture is there and the page knows where it is (the
                    // card's own shows meanwhile).
                    alpha = if (ready) 1f else 0f
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = g.translationX
                    translationY = g.translationY
                    scaleX = g.scaleX
                    scaleY = g.scaleY
                    shape = BoxShape(g.clip, g.radius)
                    clip = true
                    // Lifted as it travels on its own.
                    // None on the card itself (3.3.3, Jorge's video of 23-nov: a dark halo round the
                    // picture while the back gesture held it there, gone at once on landing).
                    shadowElevation = 12.dp.toPx() * (1f - g.open) * ((g.scaleX + g.scaleY) / 2f) * (g.travel / 0.25f).coerceIn(0f, 1f)
                    ambientShadowColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)
                    spotShadowColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)
                }
                // Inside the moving layer: the page's own coordinates.
                .onGloballyPositioned { inside.coordinates = it; if (!placed && holder.coordinates?.isAttached == true) placed = true }
                .background(surface),
        ) {
            // How open the page is, for its texts to come in after its cover (and go before it).
            // (One function for good, so that the page is not composed again as the way starts or
            // ends; and worked out from the way alone: every row on screen asks it in every frame.)
            val going by androidx.compose.runtime.rememberUpdatedState(active && transform != null && origin != null && kind != null)
            val way by androidx.compose.runtime.rememberUpdatedState(progress)
            val pageOpen: () -> Float = remember {
                { if (!going || !coverWay) 1f else if (!placed) 0f else ease01((way().coerceIn(0f, 1f) - WINDOW_FROM) / (1f - WINDOW_FROM)) }
            }
            androidx.compose.runtime.CompositionLocalProvider(LocalPageOpen provides pageOpen) { Box(Modifier.fillMaxSize()) { content() } }
            if (active && origin != null) {
                // A page still loading: the card's picture where its cover is going to be.
                Box(
                    Modifier
                        .layout { m, c ->
                            // (Read so that it is asked again once the page is placed: asked before,
                            // it had nothing and was not asked again, measured: a frame with the
                            // page's header, name and all, instead of the card's picture.)
                            val st = if (placed) cover()?.stand else null
                            val pl = m.measure(androidx.compose.ui.unit.Constraints.fixed((st?.width ?: 1f).roundToInt().coerceAtLeast(1), (st?.height ?: 1f).roundToInt().coerceAtLeast(1)))
                            layout(c.maxWidth, c.maxHeight) { pl.place(st?.left?.roundToInt() ?: 0, st?.top?.roundToInt() ?: 0) }
                        }
                        .graphicsLayer {
                            val g = if (coverWay && placed) cover() else null
                            alpha = g?.standAlpha ?: 0f
                            shape = RoundedCornerShape(g?.standRadius ?: 0f)
                            clip = true
                        },
                ) {
                    val carried = origin.picture
                    if (drawn) com.rubengb.kalena.ui.material.FavoritesArt(
                        Modifier.fillMaxSize(), moving = false, place = pageOpen,
                        // Opening, the echoes gather into the heart on the way and go out of it again in the page.
                        echoes = { if (transform?.isOpened(entryId) != false) 1f else 1f - ease01(way() / WINDOW_FROM) },
                    )
                    else if (carried != null) {
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val painter = remember(carried) { carried.asPainter(context) }
                        // The frame's corner follows the picture's clip all the way (3.6.7): drawn
                        // the card's size and scaled, its corner is the clip's over that scale.
                        val frameShape = remember(origin) {
                            LiveCornerShape {
                                val g = if (coverWay && placed) cover() else null
                                if (g == null || g.stand.width < 1f) origin.radiusPx
                                else g.standRadius * origin.rect.width / g.stand.width
                            }
                        }
                        androidx.compose.foundation.Image(painter, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        // A playlist's frame, K and name, as on its card (3.3.3, Jorge's video of
                        // 23-nov: they were missing on the way and popped in as it landed).
                        origin.mark?.let { mark ->
                            // Drawn the card's size and scaled with the picture, so the K, the frame
                            // and the name are the card's own all the way (at the header's size the
                            // K's minimum made it smaller than on the card, and it grew on landing).
                            val cw = with(density) { origin.rect.width.toDp() }
                            val ch = with(density) { origin.rect.height.toDp() }
                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                val k = if (cw.value > 0f) maxWidth / cw else 1f
                                Box(Modifier.requiredSize(cw, ch).graphicsLayer { scaleX = k; scaleY = k }) {
                                    com.rubengb.kalena.ui.material.MaterialPlaylistMark(
                                        origin.ref, origin.localPath ?: com.rubengb.kalena.offline.OfflineArtwork.pathFor(origin.ref), frameShape,
                                        title = mark.title?.takeIf { mark.alwaysName || Sonora.visual.playlistNames.onCover },
                                    )
                                }
                            }
                        }
                    } else androidx.compose.runtime.CompositionLocalProvider(LocalArtSpots provides null) {
                        Artwork(origin.ref.takeIf { it.tag != null || origin.localPath != null }, contentDescription = null, modifier = Modifier.fillMaxSize(), size = origin.size, shape = RectangleShape, localPath = origin.localPath, monogram = origin.monogram, mark = origin.mark, onPicture = { standReady = true })
                    }
                }
            }
        }
        if (active) Box(Modifier.fillMaxSize().drawBehind { if (ready) shell(over = true) })
    }
}

private const val TRAVEL_TO = 0.6f
/** The card round the picture is gone once the page is this open. */
private const val SHELL_FADE_TO = 0.25f
/** How far what is shown may go in a frame (of the whole way), see CardPage. */
private const val MAX_STEP_PER_16MS = 0.035f
private const val WINDOW_FROM = 0.35f

/** Album and playlist pages' header cover (MaterialCollectionPage): its size and how far below the status bar. */
internal const val COLLECTION_COVER_DP = 260
internal const val COLLECTION_COVER_TOP_DP = 60

/**
 * The earlier way (the prototype's `makeMorph`), now only when the card is not on screen: a box
 * grows from the card's picture to the whole page and the page is scaled into it.
 */
private fun boxOf(active: Boolean, transform: CardTransform?, origin: CardOrigin?, holder: PageBounds, progress: () -> Float, windowCorner: Float): Pair<Rect, Float>? {
    if (!active || transform == null || origin == null) return null
    val coords = holder.coordinates?.takeIf { it.isAttached } ?: return null
    val full = Rect(Offset.Zero, Size(coords.size.width.toFloat(), coords.size.height.toFloat()))
    val from = transform.returnRectIn(origin, coords)?.takeIf { it.overlaps(full) } ?: return null
    val q = progress().coerceIn(0f, 1.03f)
    return lerpRect(from, full, q) to windowRadius(origin.radiusPx, windowCorner, progress().coerceIn(0f, 1f))
}

/**
 * The corner of the window the page opens in or goes back through, [open] of the way from the
 * card's cover ([fromRadius]) to the whole page: from the cover's corner to the screen's
 * ([screenCorner]), straight only right at the end, where it is the page itself (Jorge's video of
 * 25-nov, «Las esquinas del gesto de volver»: it went from the cover's corner to straight all the
 * way, so the page shrinking under the finger had square corners, round only near the card).
 */
internal fun windowRadius(fromRadius: Float, screenCorner: Float, open: Float): Float {
    val o = open.coerceIn(0f, 1f)
    val r = fromRadius + (screenCorner - fromRadius) * o
    return r * (1f - ((o - WINDOW_SQUARE_FROM) / (1f - WINDOW_SQUARE_FROM)).coerceIn(0f, 1f))
}

/**
 * A rounded rectangle whose corner (px) is read when its outline is made, so a frame drawn on it
 * (drawn with a cache that is made again when what it reads changes) follows a moving corner.
 */
private class LiveCornerShape(private val radius: () -> Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: Density): androidx.compose.ui.graphics.Outline {
        val r = radius().coerceIn(0f, minOf(size.width, size.height) / 2f)
        return androidx.compose.ui.graphics.Outline.Rounded(androidx.compose.ui.geometry.RoundRect(Rect(Offset.Zero, size), androidx.compose.ui.geometry.CornerRadius(r)))
    }
}

/** How far the travelling picture's corner has gone from the card's to the header's. */
internal fun cornerShare(travel: Float, open: Float, inItsCard: Boolean): Float =
    if (inItsCard) ease01(open / SHELL_FADE_TO) else travel

/** The picture standing in for the header: the window's corner while closed round it, the header's once open. */
internal fun standCorner(windowCorner: Float, heroRadius: Float, open: Float): Float {
    val o = open.coerceIn(0f, 1f)
    return windowCorner + (heroRadius - windowCorner) * o
}

/** The window is the page itself (straight corners) only past this much of the way. */
private const val WINDOW_SQUARE_FROM = 0.97f

/**
 * The screen's corner (px): the display's own rounding where Android says it (12+), else 28 dp
 * (Material's large shape), as Android's own back gesture rounds a shrinking page.
 */
internal fun screenCornerPx(view: android.view.View, density: Density): Float {
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        val r = view.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius
        if (r != null && r > 0) return r.toFloat()
    }
    return with(density) { 28.dp.toPx() }
}

private fun androidx.compose.ui.graphics.GraphicsLayerScope.boxMorph(active: Boolean, transform: CardTransform?, origin: CardOrigin?, holder: PageBounds, progress: () -> Float, windowCorner: Float) {
    val b = boxOf(active, transform, origin, holder, progress, windowCorner)
    if (b == null) {
        // No card on screen (scrolled away): a soft fade towards the middle.
        // Its fade is short (in the middle of the way): faded evenly over the whole way, the page
        // and Inicio could be read over each other for a long while (Jorge's video, 17-nov).
        if (active) { alpha = ((progress() - 0.35f) / 0.3f).coerceIn(0f, 1f); val s = 0.9f + 0.1f * progress().coerceIn(0f, 1f); scaleX = s; scaleY = s }
        return
    }
    val (r, radius) = b
    // The page fades as it shrinks, its background too: the card (not hidden) shows through it
    // (with only its content fading, its background covered the card until the very end).
    alpha = ((progress() - 0.12f) / 0.45f).coerceIn(0f, 1f)
    val scale = r.width / size.width
    transformOrigin = TransformOrigin(0f, 0f)
    translationX = r.left
    translationY = r.top
    scaleX = scale
    scaleY = scale
    shape = BoxShape(Rect(0f, 0f, size.width, r.height / scale), radius / scale)
    clip = true
}

/**
 * The same album, artist or playlist (3.8.0, Rubén's video of 17-dic: Ana Mena from «Artista del
 * día»): Jellyfin writes an id with dashes in some answers and without them in others, so the
 * page's header, read with the other way of writing it, was not found and a small copy of the card's
 * picture stood at the top of the page while holding the back gesture.
 */
internal fun sameItem(a: String?, b: String?): Boolean =
    a == b || (a != null && b != null && a.replace("-", "").equals(b.replace("-", ""), ignoreCase = true))
