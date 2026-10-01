package com.rubengb.sonora.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween

/**
 * Kalena's motion: short, decelerating transitions (quick start, soft landing) so screens and
 * the player feel fluid without slowing anything down. Durations stay under ~350 ms.
 */
object KalenaMotion {
    /** Things entering the screen. */
    val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** Things leaving the screen. */
    val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** Changes within the screen. */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    const val SHORT = 180
    const val MEDIUM = 280
    const val LONG = 340

    fun <T> enter(duration: Int = MEDIUM, delay: Int = 0): FiniteAnimationSpec<T> = tween(duration, delay, Decelerate)
    fun <T> exit(duration: Int = SHORT): FiniteAnimationSpec<T> = tween(duration, easing = Accelerate)
    fun <T> change(duration: Int = MEDIUM): FiniteAnimationSpec<T> = tween(duration, easing = Standard)
}
