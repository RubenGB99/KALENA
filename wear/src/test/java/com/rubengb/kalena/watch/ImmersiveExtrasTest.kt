package com.rubengb.kalena.watch

import com.rubengb.kalena.wearlink.WearSaved
import com.rubengb.kalena.wearlink.WearSavedIn
import com.rubengb.kalena.wearlink.WearState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Inmersivo on the watch, 1.8.0 (Rubén, 21-oct). */
class ImmersiveExtrasTest {
    private val saved = WearSaved(
        songId = "s",
        favorite = false,
        playlists = listOf(WearSavedIn("a", "A", inside = true), WearSavedIn("b", "B"), WearSavedIn("c", "C")),
    )

    @Test
    fun nothingTickedNothingSent() {
        val sheet = SaveSheet("s", "Canción", saved, favorite = false, inside = setOf("a"))
        assertNull(sheet.changes())
    }

    @Test
    fun onlyWhatChangedIsSent() {
        val sheet = SaveSheet("s", "Canción", saved, favorite = true, inside = setOf("b"))
        val save = sheet.changes()!!
        assertEquals(true, save.favorite)
        assertEquals(listOf("b"), save.add)
        assertEquals(listOf("a"), save.remove)
    }

    @Test
    fun favouriteUnchangedIsNotSent() {
        val sheet = SaveSheet("s", "Canción", saved, favorite = false, inside = setOf("a", "c"))
        val save = sheet.changes()!!
        assertNull(save.favorite)
        assertEquals(listOf("c"), save.add)
    }

    @Test
    fun theIconFollowsTheDevice() {
        assertEquals(Output.PHONE, outputOf(WearState()))
        assertEquals(Output.PHONE, outputOf(null))
        assertEquals(Output.WATCH, outputOf(WearState(output = WatchSpeaker.ON_WATCH)))
        assertEquals(Output.HEADPHONES, outputOf(WearState(output = "Galaxy Buds2 Pro")))
        assertEquals(Output.SPEAKER, outputOf(WearState(output = "JBL Flip 6")))
        assertEquals(Output.SPEAKER, outputOf(WearState(output = "Echo Spot")))
        assertEquals(Output.HEADPHONES, outputOf(WearState(output = "Oscar's Buds")))
    }

    @Test
    fun theNamesSaySo() {
        assertEquals("Este móvil", outputName(WearState()))
        assertEquals("Este reloj", outputName(WearState(output = WatchSpeaker.ON_WATCH)))
        assertEquals("Galaxy Buds2 Pro", outputName(WearState(output = "Galaxy Buds2 Pro")))
    }
}

class PlayOnTest {
    @Test
    fun anotherDeviceShowsItsOwnIconAndName() {
        val s = WearState(device = "Salón", deviceKind = "tv", output = null)
        assertEquals(Output.TV, outputOf(s))
        assertEquals("Salón", outputName(s))
        assertEquals(Output.TABLET, outputOf(WearState(device = "Galaxy Tab", deviceKind = "tablet")))
        assertEquals(Output.OTHER, outputOf(WearState(device = "Algo", deviceKind = null)))
    }
}
