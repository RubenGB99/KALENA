package com.rubengb.kalena.ui.album

import com.rubengb.kalena.data.artwork.AppleLooks
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** The end of an album as Apple Music's (Rubén, 23-oct). */
class AlbumFooterTest {
    @Test
    fun theDayInSpanish() {
        assertEquals("21 de enero de 2011", albumDateText("2011-01-21T00:00:00.0000000Z", null, 2011))
    }

    @Test
    fun aDayMadeUpFromTheYearGivesWayToApples() {
        assertEquals("21 de enero de 2011", albumDateText("2011-01-01T00:00:00.0000000Z", "2011-01-21T08:00:00Z", 2011))
        // Apple's of another year (a reissue) is not taken.
        assertEquals("1 de enero de 2011", albumDateText("2011-01-01T00:00:00Z", "2016-03-04T08:00:00Z", 2011))
        assertEquals("2011", albumDateText(null, null, 2011))
    }

    @Test
    fun lengthAsAppleMusic() {
        assertEquals("51 minutos", albumLengthText(51 * 60_000L + 10_000))
        assertEquals("1 hora y 5 minutos", albumLengthText(65 * 60_000L))
        assertEquals("2 horas", albumLengthText(120 * 60_000L))
    }

    @Test
    fun theLabelFromTheFooter() {
        val footer = Json.parseToJsonElement(
            """{"description":"21 de enero de 2011","linkSection":{"title":"DISCOGRÁFICA","link":{"title":"XL Recordings"}}}""",
        ).jsonObject
        assertEquals("XL Recordings", AppleLooks.footerLabel(footer))
        assertEquals(null, AppleLooks.footerLabel(null))
    }
}
