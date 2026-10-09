package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.PlaylistOrder
import com.rubengb.kalena.data.repository.PlaylistSort
import com.rubengb.kalena.domain.model.Playlist
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistOrderTest {
    private fun p(id: String, name: String, songs: Int, created: String) =
        Playlist(id = id, name = name, songCount = songs, durationMs = null, artwork = null, dateCreated = created)

    private val all = listOf(
        p("a", "verano", 10, "2025-06-01T00:00:00.0000000Z"),
        p("b", "Coche", 40, "2024-01-01T00:00:00.0000000Z"),
        p("c", "Ánimo", 5, "2026-02-01T00:00:00.0000000Z"),
    )

    private fun ids(order: PlaylistOrder) = order.apply(all).map { it.id }

    @Test
    fun eachCriterion() {
        // By name as a person would: «Ánimo», «Coche», «verano».
        assertEquals(listOf("c", "b", "a"), ids(PlaylistOrder()))
        assertEquals(listOf("a", "b", "c"), ids(PlaylistOrder(sort = PlaylistSort.NAME_DESC)))
        assertEquals(listOf("b", "a", "c"), ids(PlaylistOrder(sort = PlaylistSort.SONGS)))
        assertEquals(listOf("c", "a", "b"), ids(PlaylistOrder(sort = PlaylistSort.CREATED)))
        assertEquals(listOf("a", "c", "b"), ids(PlaylistOrder(sort = PlaylistSort.LAST_PLAYED, lastPlayed = mapOf("a" to 50L, "c" to 10L))))
    }

    @Test
    fun customKeepsTheHandOrderAndNewOnesGoLast() {
        assertEquals(listOf("c", "a", "b"), ids(PlaylistOrder(sort = PlaylistSort.CUSTOM, custom = listOf("c", "a"))))
    }
}
