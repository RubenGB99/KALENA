package com.rubengb.kalena.wear

import org.junit.Assert.assertEquals
import org.junit.Test

/** «Reproducir en…» from the watch (Jorge's note of 21-oct, 2B): each device with its icon. */
class DeviceKindTest {
    @Test
    fun kinds() {
        assertEquals("tablet", WearStates.deviceKind("Galaxy Tab S9", "Kalena"))
        assertEquals("tv", WearStates.deviceKind("Salón", "Jellyfin Android TV"))
        assertEquals("computer", WearStates.deviceKind("Firefox", "Jellyfin Web"))
        assertEquals("computer", WearStates.deviceKind("PC-Rubén", "Jellyfin Media Player"))
        assertEquals("speaker", WearStates.deviceKind("Chromecast Salón", "Jellyfin Cast"))
        assertEquals("phone", WearStates.deviceKind("Pixel 8", "Kalena"))
        assertEquals("other", WearStates.deviceKind("Algo", null))
    }
}
