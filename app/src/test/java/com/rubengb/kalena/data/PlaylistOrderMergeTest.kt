package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.PlaylistOrderStore
import org.junit.Assert.assertEquals
import org.junit.Test

/** «Dónde aparece» (3.6.50): moving the visible playlists by hand keeps the hidden ones' places. */
class PlaylistOrderMergeTest {
    @Test
    fun hiddenOnesKeepTheirPlaces() {
        // B is hidden in this mode; A and C are swapped by hand.
        assertEquals(listOf("C", "B", "A"), PlaylistOrderStore.mergeOrder(listOf("A", "B", "C"), listOf("C", "A")))
    }

    @Test
    fun newOnesGoAtTheEndAndNothingTwice() {
        assertEquals(listOf("A", "B", "D"), PlaylistOrderStore.mergeOrder(listOf("A", "B"), listOf("A", "D")))
        assertEquals(listOf("X", "Y"), PlaylistOrderStore.mergeOrder(emptyList(), listOf("X", "Y")))
    }
}
