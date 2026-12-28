package com.rubengb.kalena.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec

/**
 * [spec] that never skips part of its way (Rubén, 28-dic: «siento que van a 30 fps»). A page that
 * opens is built whole in one frame, the first of its own animation; measured, that frame takes
 * tens of times the others, and by the next one the clock had already run a quarter of the way:
 * the page jumped in instead of moving. Here a gap longer than [GAP] between two frames counts as
 * one ordinary frame: the movement starts when it can be seen and is whole.
 *
 * Only for what plays by itself. What a finger drives (the back gesture) goes by its own progress.
 */
fun <T> steady(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = Steady(spec)

/** As [steady] for a spec that may not end: that one is left as it is. */
fun <T> steadyIfFinite(spec: AnimationSpec<T>): AnimationSpec<T> = if (spec is FiniteAnimationSpec<T>) Steady(spec) else spec

private data class Steady<T>(val spec: FiniteAnimationSpec<T>) : FiniteAnimationSpec<T> {
    override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<T, V>): VectorizedFiniteAnimationSpec<V> = SteadyVectorized(spec.vectorize(converter))
}

private class SteadyVectorized<V : AnimationVector>(private val spec: VectorizedFiniteAnimationSpec<V>) : VectorizedFiniteAnimationSpec<V> {
    /** The time of the last frame, and how much of it was not counted. */
    private var last = 0L
    private var skipped = 0L

    private fun own(playTime: Long, all: Long): Long {
        if (playTime >= all) return playTime
        if (playTime <= 0L) { last = 0L; skipped = 0L; return playTime }
        if (playTime < last) { last = playTime; skipped = minOf(skipped, playTime) }
        else {
            val step = playTime - last
            if (step > GAP) skipped = minOf(skipped + step - FRAME, SPARE)
            last = playTime
        }
        return playTime - skipped
    }

    override fun getValueFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
        spec.getValueFromNanos(own(playTimeNanos, getDurationNanos(initialValue, targetValue, initialVelocity)), initialValue, targetValue, initialVelocity)

    override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V =
        spec.getVelocityFromNanos(own(playTimeNanos, getDurationNanos(initialValue, targetValue, initialVelocity)), initialValue, targetValue, initialVelocity)

    /** Its own and what it may have to give back. */
    override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V): Long =
        spec.getDurationNanos(initialValue, targetValue, initialVelocity) + SPARE

    override fun getEndVelocity(initialValue: V, targetValue: V, initialVelocity: V): V = spec.getEndVelocity(initialValue, targetValue, initialVelocity)
}

/** Longer than two frames of 60 Hz: something took its time. (At a steady 30 fps nothing is held back.) */
internal const val GAP = 40_000_000L
private const val FRAME = 16_000_000L
/** At most this is given back; a longer stop skips the rest, as before. */
internal const val SPARE = 120_000_000L
