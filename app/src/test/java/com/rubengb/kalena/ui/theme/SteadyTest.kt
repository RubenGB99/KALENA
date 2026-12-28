package com.rubengb.kalena.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SteadyTest {
    private fun line() = TargetBasedAnimation(steady(tween<Float>(300, easing = LinearEasing)), Float.VectorConverter, 0f, 300f)
    private fun ms(v: Int) = v * 1_000_000L

    @Test fun smoothFramesAreUntouched() {
        val a = line()
        for (t in 0..300 step 8) assertEquals(t.toFloat(), a.getValueFromNanos(ms(t)), 0.5f)
        assertEquals(300f, a.getValueFromNanos(ms(420)), 0f)
    }

    /** The page takes 90 ms to build in its first frame: the next one shows the start, not a third of the way. */
    @Test fun aLongFirstFrameDoesNotSkipTheStart() {
        val a = line()
        a.getValueFromNanos(0)
        assertEquals(16f, a.getValueFromNanos(ms(90)), 0.5f)
        assertEquals(24f, a.getValueFromNanos(ms(98)), 0.5f)
        // Asked twice in a frame, the same; with its velocity in between too.
        a.getVelocityVectorFromNanos(ms(98)); assertEquals(24f, a.getValueFromNanos(ms(98)), 0.5f)
        // And it is there by its (longer) end, never a jump.
        var before = 24f
        for (t in 106..420 step 8) { val v = a.getValueFromNanos(ms(t)); assertTrue(v >= before && v - before < 9f); before = v }
        assertEquals(300f, before, 0.01f)
    }

    @Test fun steadySlowFramesAreNotHeldBack() {
        val a = line(); a.getValueFromNanos(0)
        for (t in 33..300 step 33) assertEquals(t.toFloat(), a.getValueFromNanos(ms(t)), 0.5f)
    }

    @Test fun aSpringEndsAtItsTarget() {
        val a = TargetBasedAnimation(steady(spring(0.8f, 380f, 0.002f)), Float.VectorConverter, 0f, 1f, 2f)
        a.getValueFromNanos(0); a.getValueFromNanos(ms(100))
        assertEquals(1f, a.getValueFromNanos(a.durationNanos), 0f)
        assertEquals(1f, a.getValueFromNanos(a.durationNanos - ms(1)), 0.01f)
    }
}
