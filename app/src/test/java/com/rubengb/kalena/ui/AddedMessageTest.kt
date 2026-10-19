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

/** Point 13: the watch asks for a cover by its key; the phone reads the key back. */
class WatchArtKeyTest {
    @Test
    fun theKeyGoesBackToItsCover() {
        val ref = com.rubengb.kalena.domain.model.ArtworkRef("abc", "t1", stillTag = "s2")
        val key = com.rubengb.kalena.wear.WearStates.artKey(ref)
        val back = com.rubengb.kalena.wear.WearStates.refForKey(key)!!
        assertEquals("abc", back.itemId)
        assertEquals("t1", back.tag)
        assertEquals("s2", back.stillTag)
        assertEquals(null, com.rubengb.kalena.wear.WearStates.refForKey(""))
        assertEquals(null, com.rubengb.kalena.wear.WearStates.refForKey("abc:null")?.tag)
    }
}
