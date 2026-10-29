package com.rubengb.kalena.player.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class CarouselDipTest {
    @Test
    fun stillItSoundsAsAlways() = assertEquals(1f, CarouselDip.level(0f, 1000f), 0.0001f)

    @Test
    fun itGoesDownWithTheFingerEitherWay() {
        assertEquals(0.6f, CarouselDip.level(-500f, 1000f), 0.0001f)
        assertEquals(0.6f, CarouselDip.level(500f, 1000f), 0.0001f)
    }

    @Test
    fun neverBelowTwentyPerCent() {
        assertEquals(CarouselDip.FLOOR, CarouselDip.level(-1000f, 1000f), 0.0001f)
        // Landing travels a little more than a width: it stays at the floor.
        assertEquals(CarouselDip.FLOOR, CarouselDip.level(-1040f, 1000f), 0.0001f)
    }

    @Test
    fun withoutAWidthNothingChanges() = assertEquals(1f, CarouselDip.level(-300f, 0f), 0.0001f)
}
