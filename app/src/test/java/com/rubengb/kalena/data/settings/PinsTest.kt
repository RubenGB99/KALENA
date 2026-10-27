package com.rubengb.kalena.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Biblioteca's pins (Inmersivo): any mix and any number, each once, in the order pinned. */
class PinsTest {
    private val a = Pin(Pin.Kind.PLAYLIST, "1", "Lista 1")
    private val b = Pin(Pin.Kind.PLAYLIST, "2", "Lista 2")
    private val c = Pin(Pin.Kind.ARTIST, "3", "Artista")
    /** Same id as a playlist, but an album: another pin. */
    private val d = Pin(Pin.Kind.ALBUM, "1", "Álbum")

    @Test fun anyMixInTheOrderPinned() {
        val pins = listOf(a, b, c, d).fold(emptyList<Pin>(), Pins::toggled)
        assertEquals(listOf(a, b, c, d), pins)
        assertTrue(Pins.has(pins, Pin.Kind.ALBUM, "1"))
        assertTrue(Pins.has(pins, Pin.Kind.PLAYLIST, "1"))
    }

    @Test fun togglingTwiceUnpins() {
        val pins = Pins.toggled(Pins.toggled(listOf(a, b), c), c)
        assertEquals(listOf(a, b), pins)
        assertEquals(listOf(b), Pins.toggled(listOf(a, b), a.copy(title = "Otro nombre")))
    }

    @Test fun removedOnlyThatKind() {
        assertEquals(listOf(b, d), Pins.removed(listOf(a, b, d), Pin.Kind.PLAYLIST, "1"))
    }

    @Test fun refreshedKeepsItsPlaceAndNeverAdds() {
        val renamed = b.copy(title = "Nuevo nombre")
        assertEquals(listOf(a, renamed, c), Pins.refreshed(listOf(a, b, c), renamed))
        assertEquals(listOf(a), Pins.refreshed(listOf(a), renamed))
    }

    @Test fun moved() {
        assertEquals(listOf(b, a, c), Pins.moved(listOf(a, b, c), 0, 1))
        assertEquals(listOf(a, c, b), Pins.moved(listOf(a, b, c), 2, 1))
        assertEquals(listOf(a, b), Pins.moved(listOf(a, b), 1, 5))
    }

    @Test fun encodedAndReadBack() {
        val pins = listOf(a, c, d)
        assertEquals(pins, Pins.decode(Pins.encode(pins)))
        assertEquals(emptyList<Pin>(), Pins.decode(null))
        assertEquals(emptyList<Pin>(), Pins.decode("{roto"))
        assertFalse(Pins.has(Pins.decode(null), Pin.Kind.ALBUM, "1"))
    }

    @Test fun columnsAsApple() {
        val m = com.rubengb.kalena.ui.theme.ImmersiveLibrary
        val h = com.rubengb.kalena.ui.theme.ImmersiveHome
        assertEquals(3, m.columns(androidx.compose.ui.unit.Dp(393f), m.PIN_MIN, m.PIN_GAP, 3))
        assertEquals(3, m.columns(androidx.compose.ui.unit.Dp(360f), m.PIN_MIN, m.PIN_GAP, 3))
        assertEquals(6, m.columns(androidx.compose.ui.unit.Dp(840f), m.PIN_MIN, m.PIN_GAP, 3))
        assertEquals(2, m.columns(androidx.compose.ui.unit.Dp(393f), m.RECENT_MIN, h.SHELF_GAP, 2))
        assertEquals(4, m.columns(androidx.compose.ui.unit.Dp(840f), m.RECENT_MIN, h.SHELF_GAP, 2))
    }
}
