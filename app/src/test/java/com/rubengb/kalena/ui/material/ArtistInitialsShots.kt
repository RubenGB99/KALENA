package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.artworkRetryDelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 10-nov: «que cargue las imágenes bien por todos lados, que a veces me sale la típica
 * imagen con las iniciales de los artistas». An artist's picture while it is asked for, and once
 * it is known that there is none (here there is no server: every question fails).
 */
class ArtistInitialsShots : MaterialShots() {
    private fun initials() = compose.onAllNodesWithText("CC").fetchSemanticsNodes().size

    @Test fun noInitialsWhileThePhotoIsComingOnlyOnceItFailed() {
        compose.mainClock.autoAdvance = false
        setMaterial(null) {
            Artwork(ArtworkRef("ar-camila", null), contentDescription = null, modifier = Modifier.size(96.dp), size = ArtSize.SMALL, shape = CircleShape, monogram = "Camila Cabello")
        }
        // The first frame: the photo was just asked for. Before, the initials were already there.
        compose.mainClock.advanceTimeBy(16)
        val first = initials()
        println("initials on the first frame: $first")
        assertEquals("no initials while the photo is on its way", 0, first)
        // No server here: everything fails, and then the initials do show.
        var shown = false
        for (i in 0 until 200) {
            compose.mainClock.advanceTimeBy(50)
            Thread.sleep(10)
            if (initials() > 0) { shown = true; println("initials after ${(i + 1) * 50} ms of clock"); break }
        }
        assertTrue("once it failed, the initials", shown)
    }

    @Test fun picturesThatFailAreAskedAgainLessAndLessOften() {
        assertEquals(listOf(4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), (0..5).map { artworkRetryDelay(it) })
    }
}
