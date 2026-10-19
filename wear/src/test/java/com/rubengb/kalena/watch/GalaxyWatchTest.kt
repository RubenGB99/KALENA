package com.rubengb.kalena.watch

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class GalaxyWatchTest {

    @Test
    fun letGoSettlesOnTheNearerStepOrTheNextWithAFlick() {
        assertEquals(0f, settleTarget(0.3f, 0f, 400f))
        assertEquals(1f, settleTarget(0.6f, 0f, 400f))
        // A quick flick up from the cover: the controls, even if hardly moved.
        assertEquals(1f, settleTarget(0.1f, -900f, 400f))
        // Down from the playlists: one step back, never to the cover.
        assertEquals(1f, settleTarget(1.9f, 900f, 400f))
        assertEquals(2f, settleTarget(2f, -900f, 400f))
        assertEquals(0f, settleTarget(0f, 900f, 400f))
    }

    @Test
    fun theVolumeArcRunsFromBottomLeftRoundToBottomRight() {
        // Bottom-left is the start, the top the middle, bottom-right the end.
        assertEquals(0f, arcFraction(Offset(-1f, 1f)), 0.01f)
        assertEquals(0.5f, arcFraction(Offset(0f, -1f)), 0.01f)
        assertEquals(1f, arcFraction(Offset(1f, 1f)), 0.01f)
        // In the opening at the bottom: the nearer end.
        assertEquals(1f, arcFraction(Offset(0.2f, 1f)), 0.01f)
        assertEquals(0f, arcFraction(Offset(-0.2f, 1f)), 0.01f)
    }
}
