package com.rubengb.kalena.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlinx.coroutines.launch
import kotlin.math.pow
import kotlin.math.sqrt

/** Where the big cover of the full player sits (root coordinates) and how it is rounded. */
data class FullArtTarget(val rect: Rect, val cornerPx: Float, val vinyl: Boolean, val shadowPx: Float = 0f)

/**
 * Shared state of the mini-player ⇄ full-player transformation. [progress] goes from 0 (only
 * the mini-player) to 1 (full player). It is driven by an animation when the player is opened
 * or closed, and directly by the finger while swiping, so the transformation always follows
 * the gesture: the player panel grows out of the mini-player capsule, the cover travels and
 * grows from the small round cover to the big one, and texts and controls cross-fade.
 */
@Stable
class PlayerMorph {
    val progress = Animatable(0f)

    /** True while any part of the full player is on screen (read in composition). */
    val isOpen: Boolean by derivedStateOf { progress.value > 0f }

    /** Mini-player capsule and its cover, in root coordinates (last known). */
    var miniBounds by mutableStateOf<Rect?>(null)
    /** The new Material's mini (brief of 15-nov): whether it is the pill, and how far folded into its cover (0 … 1). */
    var miniCider by mutableStateOf(false)
    var miniCollapse by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** The same, how narrow it is in the folded row (its corners, its cover and its texts' place depend on it). */
    var miniNarrow by androidx.compose.runtime.mutableFloatStateOf(0f)
    var miniArt by mutableStateOf<Rect?>(null)
    var fullArt by mutableStateOf<FullArtTarget?>(null)
    /**
     * The travelling cover is in the screen (MorphingCover composed with both ends known). The
     * mini-player's own cover hides only then (Material), in the same frame: hidden earlier, the
     * first frame of opening had no cover at all (OpenShots, 3-nov).
     */
    var travellerShown by mutableStateOf(false)

    /**
     * The picture the mini-player's cover is showing: the travelling cover draws it from its first
     * frame while its own, bigger, loads (the audit, 13-nov: on the tablet it waited, small, and
     * came in at three times the size).
     */
    var miniPicture by mutableStateOf<android.graphics.drawable.Drawable?>(null)

    /** Whose cover [miniPicture] is (a song just changed: not the old one's). */
    var miniPictureOf by mutableStateOf<com.rubengb.kalena.domain.model.ArtworkRef?>(null)

    /** Style Material (set by MainScaffold). */
    var material = false


    /**
     * Tablet: the full player opens from the integrated view (side panel), never straight from
     * the mini-player. Then the transformation starts at the panel and its cover instead.
     */
    var fromPanel by mutableStateOf(false)
    var panelBounds by mutableStateOf<Rect?>(null)
    var panelArt by mutableStateOf<Rect?>(null)
    var panelArtCornerPx by mutableFloatStateOf(0f)

    /** Where the transformation starts: the mini-player, or the panel in Tablet. */
    val startBounds: Rect? get() = if (fromPanel) panelBounds else miniBounds
    val startArt: Rect? get() = if (fromPanel) panelArt else miniArt

    /**
     * Inmersivo on the phone (Rubén's reform of 26-oct, as BitChord): the player is a card the size
     * of the screen that rises from the mini-player's height with everything on it, fading in as it
     * rises (≈ p²), over the screen behind without darkening it, and goes down following the
     * finger; the cover grows at once on the mini-player and then rises with the card.
     * Off (Galaxy, Tablet): the panel grows out of the mini-player capsule, as before.
     */
    var sheet by mutableStateOf(false)

    /**
     * Rubén's reform of Inmersivo (26-oct) applies to Móvil only, not to Coche: there the card is
     * as before (from the bottom edge, its background fading in ≈ p^1.6 over a quarter of dark,
     * BitChord's springs and cover).
     */
    var reform by mutableStateOf(true)

    /** «Reducir movimiento»: the card only fades in its place (no travel, no travelling cover). */
    var reduceMotion by mutableStateOf(false)

    /**
     * Inmersivo with the lyrics or the queue open: there is no big cover, only the small header
     * (cover, title and artist). As BitChord (measured on Rubén's video, 26-oct): the header rides
     * on the card, which comes up from where the header's cover is on the mini-player's cover; the
     * cover alone stays solid and grows from the mini-player's to its own size ([headerCoverGrowth]).
     */
    var smallHeader by mutableStateOf(false)

    /** Height of the screen the card moves over (px). */
    var sheetHeight by mutableFloatStateOf(0f)

    /** The card's own coordinates and where it sits all the way up (root): for the big cover's place. */
    var sheetCoordinates: LayoutCoordinates? = null
    var sheetOrigin = Offset.Zero

    /** [c] (inside the full player) where it is with the player all the way up, in root coordinates. */
    fun restRectOf(c: LayoutCoordinates): Rect {
        val card = sheetCoordinates?.takeIf { sheet && it.isAttached } ?: return c.rectInRoot()
        return card.localBoundingBoxOf(c, clipBounds = false).translate(sheetOrigin)
    }

    /** How far down the card is now (0 when open): it moves exactly as the finger does. */
    val sheetOffsetNow: Float get() = sheetOffset(progress.value)

    fun sheetOffset(p: Float): Float = if (sheet && !(reform && reduceMotion)) (1f - p.coerceIn(0f, 1f)) * travelPx else 0f

    /**
     * The card's fade: see-through at first, solid at the top (Rubén, 26-oct: ≈ progress²). With the
     * small header, BitChord's (measured): nothing until 4 % of the way, then quickly, ≈ √p.
     */
    fun sheetAlpha(p: Float): Float {
        val q = p.coerceIn(0f, 1f)
        return when {
            !reform -> 1f
            // Material: solid from 27 % of the way, so the bar and the mini-player under it are
            // never seen through its texts and buttons (OpenShots, 3-nov).
            // Gone before its top reaches the mini-player: no ghost of its header over the mini's texts.
            material -> ((q - 0.15f) / 0.12f).coerceIn(0f, 1f)
            smallHeader -> sqrt(((q - 0.04f) / 0.96f).coerceIn(0f, 1f))
            else -> q * q
        }
    }

    /**
     * How far the card travels: from the mini-player's top (not the screen's bottom edge) to the
     * top; with the small header, from its cover on the mini-player's cover (BitChord).
     */
    private val sheetTravel: Float
        get() {
            if (!reform) return sheetHeight
            val header = fullArt?.rect?.top
            val mini = miniArt?.top
            if (smallHeader && header != null && mini != null && mini > header) return mini - header
            return miniBounds?.top?.minus(sheetOrigin.y)?.takeIf { it > 0f } ?: sheetHeight
        }

    /** False in Tablet: swiping the mini-player up opens the integrated view, not the full player. */
    var swipeOpens by mutableStateOf(true)

    /**
     * Live look of the big cover, so the travelling copy ends exactly where and how the real
     * one is drawn (no jump when the swipe crosses the end): its "pulse" scale (smaller while
     * paused) and, in vinyl mode, the current turn of the record.
     */
    var fullArtScale by mutableFloatStateOf(1f)
    /** …and how much of its shadow it has (Inmersivo's cover keeps little of it on pause). */
    var fullArtShadow by mutableFloatStateOf(1f)
    var vinylRotation: () -> Float = { 0f }

    /** Distance (px) a full swipe covers: Inmersivo's card the whole screen, so it follows the finger 1:1. */
    private var swipeTravelPx by mutableFloatStateOf(1600f)
    var travelPx: Float
        get() = if (sheet && sheetHeight > 0f) sheetTravel else swipeTravelPx
        set(value) { swipeTravelPx = value }

    /**
     * How it opens ([expand]) and closes: Inmersivo's card quick and without bounce (≈ 300 ms
     * opening, 350 ms closing: Rubén, 26-oct); a short fade with «Reducir movimiento»; the panel of
     * Galaxy and Tablet as before.
     */
    fun specFor(expand: Boolean): androidx.compose.animation.core.AnimationSpec<Float> = when {
        material && sheet && reform && !reduceMotion -> com.rubengb.kalena.ui.theme.Expressive.spatial(0.002f)
        !sheet -> Spec
        !reform -> if (expand) BitChordOpenSpec else BitChordCloseSpec
        reduceMotion -> androidx.compose.animation.core.tween(160)
        expand -> SheetOpenSpec
        else -> SheetCloseSpec
    }

    /** Opens / closes from wherever it is, keeping the release velocity (progress units per second). */
    var settle: (expand: Boolean, velocity: Float) -> Unit = { _, _ -> }

    /** Follows the finger in the same frame (no coroutine dispatch delay between deltas). */
    fun dragByNow(scope: kotlinx.coroutines.CoroutineScope, deltaPx: Float) {
        scope.launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { dragBy(deltaPx) }
    }

    suspend fun dragBy(deltaPx: Float) {
        progress.snapTo((progress.value - deltaPx / travelPx).coerceIn(0f, 1f))
    }

    companion object {
        /** Critically damped: quick, no bounce, continues smoothly from a released swipe. */
        val Spec = spring<Float>(dampingRatio = 1f, stiffness = 320f)

        /**
         * The card, critically damped (no bounce, and it carries on from a released swipe): 95 % of
         * the way in ≈ 210 ms opening (ω ≈ 23/s) and ≈ 245 ms closing (ω ≈ 19.5/s), all done in
         * ≈ 300 and 350 ms. The springs measured on BitChord's video (225 / 144) came from a slow,
         * deliberate swipe and felt sluggish on a tap (Rubén, 26-oct).
         */
        val SheetOpenSpec = spring<Float>(dampingRatio = 1f, stiffness = 540f, visibilityThreshold = 0.002f)
        val SheetCloseSpec = spring<Float>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = 0.002f)

        /**
         * Coche's card, as before: BitChord's, measured on Rubén's video (120 frames a second):
         * opening 1 - (1 + ωt)·e^(-ωt) with ω ≈ 15/s (stiffness 225), closing ω ≈ 12/s (144).
         */
        val BitChordOpenSpec = spring<Float>(dampingRatio = 1f, stiffness = 225f, visibilityThreshold = 0.002f)
        val BitChordCloseSpec = spring<Float>(dampingRatio = 1f, stiffness = 144f, visibilityThreshold = 0.002f)

        /**
         * The small header's cover size, mini-player's → its own (BitChord, measured: ≈ p^0.45). Only
         * its shape against the progress is taken: Rubén swiped slowly so the animation could be
         * seen, so the speed is the card's own (SheetOpenSpec / SheetCloseSpec).
         */
        fun headerCoverGrowth(p: Float): Float = p.coerceIn(0f, 1f).toDouble().pow(0.45).toFloat()

        /** The cover's size while the card opens: very quick at first (ease-out, 1 - (1 - p)³). */
        fun coverGrowth(p: Float): Float { val q = 1f - p.coerceIn(0f, 1f); return 1f - q * q * q }
    }
}

val LocalPlayerMorph = staticCompositionLocalOf { PlayerMorph() }

fun LayoutCoordinates.rectInRoot(): Rect {
    val p = positionInRoot()
    return Rect(p, Size(size.width.toFloat(), size.height.toFloat()))
}

fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

fun lerpRect(a: Rect, b: Rect, t: Float) = Rect(
    lerpF(a.left, b.left, t),
    lerpF(a.top, b.top, t),
    lerpF(a.right, b.right, t),
    lerpF(a.bottom, b.bottom, t),
)

/** The player panel: from the mini-player capsule ([start], local coordinates) to full screen. */
class SheetShape(private val start: Rect?, private val startRadiusPx: Float, private val t: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val full = Rect(Offset.Zero, size)
        val from = start ?: Rect(0f, size.height * 0.86f, size.width, size.height * 0.93f)
        val r = lerpRect(from, full, t)
        val radius = lerpF(startRadiusPx, 0f, t)
        return Outline.Rounded(RoundRect(r, CornerRadius(radius)))
    }

    override fun equals(other: Any?) = other is SheetShape && other.start == start && other.t == t && other.startRadiusPx == startRadiusPx
    override fun hashCode() = (start.hashCode() * 31 + t.hashCode()) * 31 + startRadiusPx.hashCode()
}

/**
 * Tablet, Inmersivo (Rubén's reform, 26-oct): the player unfolds in two steps, so the integrated
 * view and the full player feel of one family. First it stretches across ([start] → [end]'s left
 * and right edges, keeping [start]'s height), then it grows up and down to [end]; its corners go
 * from [startRadiusPx] to [endRadiusPx]. [t] 0..1; [across] is the share of it the first step takes.
 */
class UnfoldShape(
    private val start: Rect?,
    private val end: Rect?,
    private val startRadiusPx: Float,
    private val endRadiusPx: Float,
    private val t: Float,
    private val across: Float = UNFOLD_ACROSS,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val to = end ?: Rect(Offset.Zero, size)
        val from = start ?: Rect(to.left, to.bottom - to.height * 0.08f, to.right, to.bottom)
        val a = unfoldAcross(t, across)
        val b = unfoldUp(t, across)
        val r = Rect(
            lerpF(from.left, to.left, a),
            lerpF(from.top, to.top, b),
            lerpF(from.right, to.right, a),
            lerpF(from.bottom, to.bottom, b),
        )
        return Outline.Rounded(RoundRect(r, CornerRadius(lerpF(startRadiusPx, endRadiusPx, t.coerceIn(0f, 1f)))))
    }

    override fun equals(other: Any?) = other is UnfoldShape && other.start == start && other.end == end && other.t == t &&
        other.startRadiusPx == startRadiusPx && other.endRadiusPx == endRadiusPx && other.across == across
    override fun hashCode() = ((start.hashCode() * 31 + end.hashCode()) * 31 + t.hashCode()) * 31 + startRadiusPx.hashCode()
}

/** The share of the unfolding that stretches across before it grows up and down. */
const val UNFOLD_ACROSS = 0.45f

/** Where (share of [UNFOLD_ACROSS]) growing up and down starts. */
const val UNFOLD_OVERLAP = 0.55f

/** 0..1: how far it has stretched across (eased, done at [across]). */
fun unfoldAcross(t: Float, across: Float = UNFOLD_ACROSS): Float {
    val x = (t / across).coerceIn(0f, 1f)
    return 1f - (1f - x) * (1f - x)
}

/**
 * 0..1: how far it has grown up and down (eased). It starts before stretching across is done
 * (at [UNFOLD_OVERLAP] of [across]), so the two steps blend instead of a stop between them.
 */
fun unfoldUp(t: Float, across: Float = UNFOLD_ACROSS): Float {
    val from = across * UNFOLD_OVERLAP
    val x = ((t - from) / (1f - from)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
