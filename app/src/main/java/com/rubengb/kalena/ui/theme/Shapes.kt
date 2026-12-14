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

/**
 * Kalena's shape system (rounded, pill-like surfaces in the spirit of modern Android skins).
 * Every screen takes its radii from here so cards, covers and panels stay consistent.
 */
object KalenaShapes {
    /** Covers of any size (albums, songs, playlists, mixes, player). */
    val art: Shape = AdaptiveRoundedShape(fraction = 0.12f, min = 8.dp, max = 28.dp)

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
