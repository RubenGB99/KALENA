package com.rubengb.kalena.desktop

import com.rubengb.kalena.desktop.data.KalenaStations
import com.rubengb.kalena.desktop.data.RadioStation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** «Emisoras de Kalena» on Windows (review of Windows 1.5.0): the phone's list, inside the app too. */
class KalenaStationsTest {
    @Test
    fun theAppCarriesThePhonesList() {
        val list = KalenaStations.bundled()
        assertNotNull(list)
        list!!
        assertTrue(list.stations.size >= 10)
        assertTrue(list.stations.all { it.uuid.startsWith(KalenaStations.PREFIX) })
        assertTrue(list.defaults.isNotEmpty())
    }

    @Test
    fun radioBrowsersFourBecomeKalenasOnceInTheirPlace() {
        val list = KalenaStations.bundled()!!
        val old = listOf(
            RadioStation("rb-1", "Mi emisora", "https://example.com/a.mp3"),
            RadioStation("rb-2", "Los 40", "https://old.example.com/los40.mp3"),
        )
        val merged = KalenaStations.merge(old, list, migrate = true)
        assertEquals("rb-1", merged[0].uuid)
        assertEquals("kalena.los40", merged[1].uuid)
        // Without migrating, a station from Radio Browser stays as it is.
        assertEquals("rb-2", KalenaStations.merge(old, list, migrate = false)[1].uuid)
    }
}
