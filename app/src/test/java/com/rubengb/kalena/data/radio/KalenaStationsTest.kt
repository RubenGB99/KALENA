package com.rubengb.kalena.data.radio

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KalenaStationsTest {
    private val list = """
        {"version": 1, "stations": [
          {"id": "los40", "name": "LOS40", "url": "https://x.example/LOS40.mp3", "logo": "los40.png", "default": true, "aka": ["Los 40 Principales"]},
          {"id": "melodia-fm", "name": "Melodía FM", "url": "https://x.example/melodia.m3u8", "logo": "https://img.example/m.png", "extra": 1},
          {"id": "los40", "name": "LOS40 otra vez", "url": "https://x.example/dup.mp3"},
          {"id": "../mal", "name": "Mala", "url": "https://x.example/a.mp3"},
          {"id": "ftp", "name": "Sin web", "url": "ftp://x.example/a.mp3"},
          {"id": "logo-raro", "name": "Logo raro", "url": "https://x.example/b.mp3", "logo": "../secreto.png"}
        ]}
    """.trimIndent()

    @Test
    fun theListGivesItsGoodStationsWithTheirLogosInTheRelease() {
        val parsed = KalenaStations.parse(list)!!
        assertEquals(listOf("kalena.los40", "kalena.melodia-fm", "kalena.logo-raro"), parsed.stations.map { it.uuid })
        assertEquals(KalenaStations.RELEASE + "los40.png", parsed.stations[0].favicon)
        assertEquals("https://img.example/m.png", parsed.stations[1].favicon)
        // A name that is not a file of the release is never made into an address.
        assertNull(parsed.stations[2].favicon)
        assertEquals(listOf("kalena.los40"), parsed.defaults)
    }

    @Test
    fun aBrokenListIsNoList() {
        assertNull(KalenaStations.parse("no es json"))
        assertNull(KalenaStations.parse("""{"stations": []}"""))
    }

    @Test
    fun namesAreComparedWithoutAccentsOrSigns() {
        assertEquals(KalenaStations.key("Melodía FM"), KalenaStations.key("MELODIA-FM"))
        assertEquals(KalenaStations.key("LOS 40"), KalenaStations.key("los40"))
    }

    @Test
    fun withoutRadioBrowserOnlyKalenasAndTheOnesByAddressStay() {
        // Jorge's review of 2.57.0: Radio Browser is gone.
        val parsed = KalenaStations.parse(list)!!
        val saved = listOf(
            RadioStation("rb-1", "Melodia FM", "https://relay.example/old.mp3", customName = "Melo"),
            RadioStation("rb-3", "Otra", "https://relay.example/otra.mp3"),
            RadioStation("kalena-mine", "Mi radio", "https://mine.example/radio.mp3", byAddress = true),
        )
        val kept = KalenaStations.onlyKalena(saved, parsed)
        assertEquals(listOf("kalena.melodia-fm", "kalena-mine"), kept.map { it.uuid })
        assertEquals("Melo", kept[0].customName)
    }

    @Test
    fun radioBrowsersStationIsChangedOnceKeepingItsPlaceAndWhatWasGiven() {
        val parsed = KalenaStations.parse(list)!!
        val saved = listOf(
            RadioStation("rb-1", "Melodia FM", "https://relay.example/old.mp3", customName = "Melo"),
            RadioStation("rb-2", "Los 40 Principales", "https://relay.example/40.mp3", customLogo = "/data/logo.png"),
            RadioStation("rb-3", "Otra", "https://relay.example/otra.mp3"),
            RadioStation("kalena-mine", "LOS40", "https://mine.example/40.mp3", byAddress = true),
        )
        val merged = KalenaStations.merge(saved, parsed, migrate = true)
        assertEquals(listOf("kalena.melodia-fm", "kalena.los40", "rb-3", "kalena-mine"), merged.map { it.uuid })
        assertEquals("https://x.example/melodia.m3u8", merged[0].url)
        assertEquals("Melo", merged[0].customName)
        assertEquals("/data/logo.png", merged[1].customLogo)
        // Without migrating (after the first time), Radio Browser's stay as they are.
        assertEquals(saved, KalenaStations.merge(saved, parsed, migrate = false))
    }

    @Test
    fun anAddedKalenaStationTakesTheListsNewAddress() {
        val parsed = KalenaStations.parse(list)!!
        val old = RadioStation("kalena.los40", "LOS40", "https://x.example/viejo.mp3", customName = "Los Cuarenta")
        val merged = KalenaStations.merge(listOf(old), parsed, migrate = false)
        assertEquals("https://x.example/LOS40.mp3", merged.single().url)
        assertEquals("Los Cuarenta", merged.single().shownName)
    }

    @Test
    fun twoStationsBecomingTheSameOneStayOnce() {
        val parsed = KalenaStations.parse(list)!!
        val saved = listOf(
            RadioStation("kalena.los40", "LOS40", "https://x.example/LOS40.mp3"),
            RadioStation("rb-2", "Los 40 Principales", "https://relay.example/40.mp3"),
        )
        assertEquals(listOf("kalena.los40"), KalenaStations.merge(saved, parsed, migrate = true).map { it.uuid })
    }

    @Test
    fun theListInsideTheAppIsGood() {
        val file = File("src/main/assets/${KalenaStations.FILE}")
        val parsed = KalenaStations.parse(file.readText())
        assertNotNull(parsed)
        val count = Regex("\"id\"").findAll(file.readText()).count()
        assertEquals("every entry usable", count, parsed!!.stations.size)
        assertTrue(parsed.defaults.isNotEmpty())
        assertTrue(parsed.stations.all { it.url.startsWith("https://") })
    }

    @Test
    fun theListsLogosAreInsideTheApp() {
        // Jorge, 3-nov: his phone could not reach GitHub's downloads; every logo of the list is in docs/radio,
        // which the build copies to assets/radio, and is read from there first.
        val parsed = KalenaStations.parse(File("src/main/assets/kalena-radio.json").readText())!!
        val bundled = File("../docs/radio").listFiles().orEmpty().map { it.name }.toSet()
        parsed.stations.forEach { s ->
            val name = Radio.bundledLogoName(s.favicon)
            assertNotNull("${s.name}: its logo comes from the release", name)
            assertTrue("${s.name}: $name is in docs/radio", name in bundled)
        }
        assertEquals("file:///android_asset/radio/los40.png", Radio.bundledLogoUri(com.rubengb.kalena.domain.model.ArtworkRef("radio:x", KalenaStations.RELEASE + "los40.png", Radio.URL_PICTURE)))
        assertNull(Radio.bundledLogoName("https://example.com/logo.png"))
        assertNull(Radio.bundledLogoName(KalenaStations.RELEASE + "../secret"))
    }
}
