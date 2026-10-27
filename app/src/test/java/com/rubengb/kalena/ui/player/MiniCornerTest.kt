package com.rubengb.kalena.ui.player

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The cover travelling from the mini-player to the player starts with exactly the mini cover's
 * corners (reform of 27-oct, §9: «la transición mini ⇄ reproductor debe seguir siendo exacta»):
 * Inmersivo's rounded square, or the round one of Galaxy and Coche.
 */
class MiniCornerTest {
    @Test fun roundedSquareScalesWithTheCover() {
        val morph = PlayerMorph()
        morph.miniArt = Rect(0f, 0f, 90f, 90f) // 30 dp at 3×
        morph.miniArtCornerPx = 15f // 5 dp at 3×
        // Drawn at the big cover's size (300 px) and scaled down to 90: 15 × 300 / 90.
        assertEquals(50f, morph.miniCornerAt(300f), 0.001f)
    }

    @Test fun roundStaysRound() {
        val morph = PlayerMorph()
        morph.miniArt = Rect(0f, 0f, 144f, 144f)
        morph.miniArtCornerPx = 72f
        assertEquals(500f, morph.miniCornerAt(1000f), 0.001f)
    }

    @Test fun beforeTheMiniIsMeasuredItIsRound() {
        assertEquals(400f, PlayerMorph().miniCornerAt(800f), 0.001f)
    }
}
