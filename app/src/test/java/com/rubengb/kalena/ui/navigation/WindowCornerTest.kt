package com.rubengb.kalena.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Jorge's video of 25-nov, «Las esquinas del gesto de volver»: the page shrinking under the back
 * gesture had square corners, round only near the card. Its window's corner now goes from the
 * card's cover's to the screen's, straight only when it is the page itself.
 */
class WindowCornerTest {
    private val cover = 40f
    private val screen = 100f

    @Test fun theCardsCornerOnTheCard() = assertEquals(cover, windowRadius(cover, screen, 0f), 0.01f)

    @Test fun straightWhenItIsThePage() = assertEquals(0f, windowRadius(cover, screen, 1f), 0.01f)

    @Test fun roundAsSoonAsThePageStartsShrinking() {
        // The first steps of the gesture (the page 5–10 % smaller): nearly the screen's corner.
        assertTrue(windowRadius(cover, screen, 0.95f) > 0.9f * screen)
        assertTrue(windowRadius(cover, screen, 0.9f) > 0.9f * screen)
        // Before, cover × (1 − open): 2 and 4 px, square to the eye.
        assertTrue(windowRadius(cover, screen, 0.5f) >= cover)
    }

    @Test fun noJumps() {
        var last = windowRadius(cover, screen, 0f)
        for (i in 1..1000) {
            val r = windowRadius(cover, screen, i / 1000f)
            // At most the screen's corner over the last 3 % of the way, in 30 steps.
            assertTrue("step $i: $last → $r", kotlin.math.abs(r - last) <= screen / 25f)
            last = r
        }
    }
}
