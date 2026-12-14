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

/** [KalenaShapes.playerArt]'s corner, in px, for a cover [sidePx] wide. */
fun Density.playerCoverCornerPx(sidePx: Float): Float =
    (sidePx * KalenaShapes.PLAYER_COVER_CORNER).coerceIn(2.dp.toPx(), 40.dp.toPx())

/**
 * Kalena's shape system (rounded, pill-like surfaces in the spirit of modern Android skins).
 * Every screen takes its radii from here so cards, covers and panels stay consistent.
 */
object KalenaShapes {
    /** Covers of any size (albums, songs, playlists, mixes, player). */
    val art: Shape = AdaptiveRoundedShape(fraction = 0.12f, min = 8.dp, max = 28.dp)

    /**
     * The player's big cover (and a station's logo there), in Galaxy and Material: corners of 2 % of
     * its side, as Apple Music's (Jorge, 14-dic: «las carátulas con las esquinas más cuadradas», then
     * «solo en el reproductor»; measured on his capture: 21 px on a 1050 px cover). It was 12 %
     * (8–28 dp) in Galaxy and 36 dp in Material.
     */
    val playerArt: Shape = AdaptiveRoundedShape(fraction = PLAYER_COVER_CORNER, min = 2.dp, max = 40.dp)

    /** [playerArt]'s fraction, for the travelling cover of a transition (see [playerCoverCornerPx]). */
    const val PLAYER_COVER_CORNER = 0.02f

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
