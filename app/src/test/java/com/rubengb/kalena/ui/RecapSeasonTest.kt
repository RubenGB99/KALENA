package com.rubengb.kalena.ui

import com.rubengb.kalena.ui.recap.RecapSeason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RecapSeasonTest {

    @Test
    fun recapIsOfferedFromDecemberToMidJanuary() {
        assertNull(RecapSeason.yearShown(LocalDate.of(2026, 11, 30)))
        assertEquals(2026, RecapSeason.yearShown(LocalDate.of(2026, 12, 1)))
        assertEquals(2026, RecapSeason.yearShown(LocalDate.of(2026, 12, 31)))
        assertEquals(2026, RecapSeason.yearShown(LocalDate.of(2027, 1, 15)))
        assertNull(RecapSeason.yearShown(LocalDate.of(2027, 1, 16)))
        assertNull(RecapSeason.yearShown(LocalDate.of(2026, 10, 7)))
    }
}
