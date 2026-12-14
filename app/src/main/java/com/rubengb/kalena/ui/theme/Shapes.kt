package com.rubengb.kalena.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Rounded rectangle whose corner radius follows the size of what it clips: a fraction of the
 * shortest side, kept between [min] and [max]. Covers therefore look equally rounded whether
 * they are a 44 dp thumbnail or the full-screen player artwork.
 */
@Immutable
class AdaptiveRoundedShape(
    private val fraction: Float,
    private val min: Dp,
    private val max: Dp,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { (size.minDimension * fraction).coerceIn(min.toPx(), max.toPx()) }
        return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(r)))
    }

    override fun equals(other: Any?): Boolean =
        other is AdaptiveRoundedShape && other.fraction == fraction && other.min == min && other.max == max

    override fun hashCode(): Int = (fraction.hashCode() * 31 + min.hashCode()) * 31 + max.hashCode()
}

/** [KalenaShapes.art]'s corner, in px, for a cover [sidePx] wide (for what draws a cover's corner by hand). */
fun Density.coverCornerPx(sidePx: Float): Float =
    (sidePx * KalenaShapes.COVER_CORNER).coerceIn(2.dp.toPx(), 40.dp.toPx())

/**
 * A square cover being pressed (Material's cards): [KalenaShapes.art]'s corner at rest, [pressed]
 * fully pressed ([t] from 0 to 1), so the cover keeps its 2 % corner and still answers the finger.
 */
@Immutable
class CoverPressShape(private val t: Float, private val pressed: Dp = 16.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rest = density.coverCornerPx(size.minDimension)
        val r = rest + (with(density) { pressed.toPx() } - rest) * t
        return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(r)))
    }

    override fun equals(other: Any?): Boolean = other is CoverPressShape && other.t == t && other.pressed == pressed
    override fun hashCode(): Int = t.hashCode() * 31 + pressed.hashCode()
}

/**
 * Kalena's shape system (rounded, pill-like surfaces in the spirit of modern Android skins).
 * Every screen takes its radii from here so cards, covers and panels stay consistent.
 */
object KalenaShapes {
    /**
     * Square covers of any size (albums, songs, playlists, mixes, stations, player), in Galaxy and
     * Material: corners of 2 % of their side, as Apple Music's (Jorge, 14-dic: «las carátulas con las
     * esquinas más cuadradas», measured on his capture: 21 px on a 1050 px cover); never under 2 dp.
     * They were 12 % (8–28 dp) in Galaxy and 10–36 dp in Material.
     */
    val art: Shape = AdaptiveRoundedShape(fraction = COVER_CORNER, min = 2.dp, max = 40.dp)

    /** [art]'s fraction, for what draws a cover's corner by hand (the travelling cover of a transition). */
    const val COVER_CORNER = 0.02f

    /** Coche keeps its covers as they were (it is not touched unless asked). */
    val carArt: Shape = AdaptiveRoundedShape(fraction = 0.12f, min = 8.dp, max = 28.dp)

    /** Large grouped containers (settings groups, profile panels, info cards). */
    val CONTAINER_RADIUS = 28.dp
    val container = RoundedCornerShape(CONTAINER_RADIUS)

    /** Medium tiles (grid cards with a background, quick shortcuts, mood tiles). */
    val tile = RoundedCornerShape(22.dp)

    /** Capsules: tab bar, mini-player, buttons, chips. */
    val pill = RoundedCornerShape(50)

    /** Material components (dialogs, sheets, menus, text fields). */
    val material = Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(14.dp),
        medium = RoundedCornerShape(20.dp),
        large = RoundedCornerShape(26.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )
}
