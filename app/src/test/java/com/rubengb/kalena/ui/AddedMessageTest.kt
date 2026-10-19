package com.rubengb.kalena.ui

import com.rubengb.kalena.data.repository.PlaylistRepository.Added
import com.rubengb.kalena.ui.components.addedMessage
import org.junit.Assert.assertEquals
import org.junit.Test

/** Jorge's note of 16-oct, point 10: no song twice in a playlist, and saying so. */
class AddedMessageTest {
    @Test
    fun saysWhatHappened() {
        assertEquals("Ya está en «ClassicFest»", addedMessage(Added(0, 1), "ClassicFest"))
        assertEquals("Añadida a «ClassicFest»", addedMessage(Added(1, 0), "ClassicFest"))
        assertEquals("Se añadieron 10 a «ClassicFest»", addedMessage(Added(10, 0), "ClassicFest"))
        assertEquals("Se añadieron 8, 2 ya estaban", addedMessage(Added(8, 2), "ClassicFest"))
    }
}
