package com.rubengb.kalena.desktop

import com.rubengb.kalena.desktop.data.Art
import com.rubengb.kalena.desktop.data.Artist
import com.rubengb.kalena.desktop.data.Jellyfin
import com.rubengb.kalena.desktop.data.JellyfinException
import com.rubengb.kalena.desktop.ui.failureText
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Jorge's list 1, points 4 and 5. */
class ListOneTest {
    @Test
    fun eachArtistOnceWithThePhoto() {
        val list = listOf(
            Artist("a1", "INNA", null), Artist("a2", "Adele", Art("a2", "t")), Artist("a3", "inna ", Art("a3", "t")),
            Artist("a2", "Adele", Art("a2", "t")), Artist("a4", "Camila Cabello", null),
        )
        val out = Jellyfin.distinctArtists(list)
        assertEquals(listOf("a3", "a2", "a4"), out.map { it.id })
    }

    @Test
    fun noCancellationNorEnglishOnScreen() {
        assertNull(failureText(CancellationException("The coroutine scope left the composition"), "No se ha podido buscar."))
        assertEquals("No se ha podido buscar.", failureText(IllegalStateException("Unexpected JSON token"), "No se ha podido buscar."))
        assertEquals("No encontrado.", failureText(JellyfinException("No encontrado.", 404), "x"))
    }
}
