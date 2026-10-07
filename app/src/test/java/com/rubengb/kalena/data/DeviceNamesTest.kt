package com.rubengb.kalena.data

import com.rubengb.kalena.data.jellyfin.DeviceNames
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceNamesTest {

    @Test
    fun devicesCarryTheirOwnersName() {
        assertEquals("Tab S10 FE de Rubén", DeviceNames.withOwner("Galaxy Tab S10 FE", "Rubén"))
        assertEquals("S26 Ultra de Rubén", DeviceNames.withOwner("Samsung Galaxy S26 Ultra", "Rubén García"))
        assertEquals("Buds4 de Rubén", DeviceNames.withOwner("Galaxy Buds4", "Rubén"))
        // Already named after its owner, or nobody known yet.
        assertEquals("Móvil de Rubén", DeviceNames.withOwner("Móvil de Rubén", "Rubén"))
        assertEquals("Pixel 9", DeviceNames.withOwner("Pixel 9", null))
        // Named in Android after someone else's first name: shown as it is (no «de JorgeLion»).
        assertEquals("S26 Ultra de Jorge", DeviceNames.withOwner("S26 Ultra de Jorge", "JorgeLion"))
        assertEquals("Galaxy S26 Ultra de Jorge", DeviceNames.withOwner("Galaxy S26 Ultra de Jorge", "JorgeLion"))
        assertEquals("Jorge's S26", DeviceNames.withOwner("Jorge's S26", "JorgeLion"))
        assertEquals("Pixel 9", DeviceNames.withOwner("Pixel 9", "  "))
    }
}
