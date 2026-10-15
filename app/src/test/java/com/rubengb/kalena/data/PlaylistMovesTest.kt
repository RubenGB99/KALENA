package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.PlaylistMoves
import com.rubengb.kalena.data.repository.PlaylistMoves.Model
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class PlaylistMovesTest {
    private val list = listOf("A", "B", "C", "D")

    @Test
    fun laterTenTenGetsSomeMovesWrong() {
        // What Rubén saw: asked to go to the top, it stays; asked one place down, it goes two.
        assertEquals(list, PlaylistMoves.simulate(Model.PRIOR_PLUS_ONE, list, "B", 0))
        assertEquals(listOf("A", "C", "D", "B"), PlaylistMoves.simulate(Model.PRIOR_PLUS_ONE, list, "B", 2))
        // The current and the plain ways do what is asked.
        assertEquals(listOf("B", "A", "C", "D"), PlaylistMoves.simulate(Model.CURRENT, list, "B", 0))
        assertEquals(listOf("A", "C", "B", "D"), PlaylistMoves.simulate(Model.PLAIN, list, "B", 2))
    }

    @Test
    fun everyArrowMoveHasAWayUnderEveryModel() {
        for (model in Model.entries) {
            for (i in list.indices) {
                for (to in listOf(i - 1, i + 1).filter { it in list.indices }) {
                    val wanted = list.toMutableList().apply { add(to, removeAt(i)) }
                    val moves = PlaylistMoves.movesFor(model, list, wanted)
                    assertNotNull("$model: ${list[i]} to $to", moves)
                    val result = moves!!.fold(list) { l, (entry, index) -> PlaylistMoves.simulate(model, l, entry, index)!! }
                    assertEquals(wanted, result)
                }
            }
        }
    }

    @Test
    fun theServerVersionPicksTheLikeliestWay() {
        assertEquals(Model.PRIOR_PLUS_ONE, PlaylistMoves.modelsFor("10.10.7").first())
        assertEquals(Model.CURRENT, PlaylistMoves.modelsFor("10.11.2").first())
        assertEquals(Model.PLAIN, PlaylistMoves.modelsFor("10.9.11").first())
        assertEquals(3, PlaylistMoves.modelsFor(null).size)
    }
}
