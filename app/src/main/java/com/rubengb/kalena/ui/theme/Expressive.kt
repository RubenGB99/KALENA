package com.rubengb.kalena.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Rubén, 16-dic: «quiero toda la experiencia Material nueva, hasta las animaciones de todo». The
 * six springs of Material 3 Expressive ([androidx.compose.material3.MotionScheme.expressive],
 * values read from material3 1.5.0) for every motion of style Material that is not a timeline (a
 * song's progress, the karaoke, pulses that repeat). Spatial = things that move, grow or change
 * shape (they may overshoot a little, on purpose); effects = colour and opacity (never overshoot).
 * Galaxy and Kalena keep their own motion.
 */
object Expressive {
    /** Small things: a button's shape, a chip, a menu growing (0.6, 800). */
    fun <T> fastSpatial(threshold: T? = null): SpringSpec<T> = spring(0.6f, 800f, threshold)
    /** Most things: a card, a page, the player (0.8, 380). */
    fun <T> spatial(threshold: T? = null): SpringSpec<T> = spring(0.8f, 380f, threshold)
    /** Big, slow things: a whole sheet settling (0.8, 200). */
    fun <T> slowSpatial(threshold: T? = null): SpringSpec<T> = spring(0.8f, 200f, threshold)
    /** Quick fades and colour of small things (1, 3800). */
    fun <T> fastEffects(threshold: T? = null): SpringSpec<T> = spring(1f, 3800f, threshold)
    /** Colour and fades (1, 1600). */
    fun <T> effects(threshold: T? = null): SpringSpec<T> = spring(1f, 1600f, threshold)
    /** Slow fades: a picture coming in (1, 800). */
    fun <T> slowEffects(threshold: T? = null): SpringSpec<T> = spring(1f, 800f, threshold)

    /** For slides of whole pages (pixel offsets). */
    fun offset(): SpringSpec<IntOffset> = spatial(IntOffset(1, 1))
    fun offsetFast(): SpringSpec<IntOffset> = fastSpatial(IntOffset(1, 1))
    fun size(): SpringSpec<IntSize> = spatial(IntSize(1, 1))
}
