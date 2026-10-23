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
    var miniArt by mutableStateOf<Rect?>(null)
    var fullArt by mutableStateOf<FullArtTarget?>(null)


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
     * Inmersivo on the phone (Rubén, 22-oct and 23-oct, as BitChord): the player is a solid card
     * the size of the screen that slides up from the bottom edge with everything on it, over the
     * screen behind darkening a little, and goes down following the finger; the cover grows from
     * the mini-player's as the card carries it.
     * Off (Galaxy, Tablet): the panel grows out of the mini-player capsule, as before.
     */
    var sheet by mutableStateOf(false)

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

    fun sheetOffset(p: Float): Float = if (sheet) (1f - p.coerceIn(0f, 1f)) * travelPx else 0f

    /** False in Tablet: swiping the mini-player up opens the integrated view, not the full player. */
    var swipeOpens by mutableStateOf(true)

    /**
     * Live look of the big cover, so the travelling copy ends exactly where and how the real
     * one is drawn (no jump when the swipe crosses the end): its "pulse" scale (smaller while
     * paused) and, in vinyl mode, the current turn of the record.
     */
    var fullArtScale by mutableFloatStateOf(1f)
    var vinylRotation: () -> Float = { 0f }

    /** Distance (px) a full swipe covers: Inmersivo's card the whole screen, so it follows the finger 1:1. */
    private var swipeTravelPx by mutableFloatStateOf(1600f)
    var travelPx: Float
        get() = if (sheet && sheetHeight > 0f) sheetHeight else swipeTravelPx
        set(value) { swipeTravelPx = value }

    /**
     * How it opens ([expand]) and closes: Inmersivo's card as BitChord, measured frame by frame on
     * Rubén's video (23-oct): critically damped, opening a little quicker than closing; the
     * panel of Galaxy and Tablet as before.
     */
    fun specFor(expand: Boolean) = if (!sheet) Spec else if (expand) SheetOpenSpec else SheetCloseSpec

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
         * The card, as BitChord's (measured on Rubén's video, 120 frames a second): opening follows
         * 1 - (1 + ωt)·e^(-ωt) with ω ≈ 15/s (stiffness 225), closing with ω ≈ 12/s (144).
         */
        val SheetOpenSpec = spring<Float>(dampingRatio = 1f, stiffness = 225f, visibilityThreshold = 0.002f)
        val SheetCloseSpec = spring<Float>(dampingRatio = 1f, stiffness = 144f, visibilityThreshold = 0.002f)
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
