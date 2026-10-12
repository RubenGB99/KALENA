package com.rubengb.kalena.data.repository

import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

/** An artist with one card per library: the person's own card is used (Rubén, 2.18.1). */
class OpenableArtistTest {

    private fun http(code: Int) = HttpException(Response.error<Any>(code, "".toResponseBody(null)))
    private fun card(id: String, name: String) = BaseItemDto(id = id, name = name)

    private val cards = listOf(card("a", "Aitana"), card("b", "Aitana"), card("c", "Aitana Echeverría"))

    private suspend fun openable(id: String, canOpen: Set<String>, nameOf: String? = "Aitana") = openableArtist(
        id,
        open = { if (it in canOpen) cards.first { c -> c.id == it } else throw http(404) },
        nameOf = { nameOf },
        named = { name -> cards.filter { it.name!!.contains(name) } },
    )

    @Test
    fun `its own card opens as always`() = runTest {
        assertEquals("a", openable("a", canOpen = setOf("a")).id)
    }

    @Test
    fun `a card of another library leads to the person's card with the same name`() = runTest {
        assertEquals("b", openable("a", canOpen = setOf("b")).id)
    }

    @Test
    fun `a different artist whose name only contains it is not taken`() = runTest {
        try {
            openable("a", canOpen = setOf("c"))
            fail("expected «not found»")
        } catch (e: HttpException) {
            assertEquals(404, e.code())
        }
    }

    @Test
    fun `without a name the original not found stays`() = runTest {
        try {
            openable("a", canOpen = setOf("b"), nameOf = null)
            fail("expected «not found»")
        } catch (e: HttpException) {
            assertEquals(404, e.code())
        }
    }

    @Test
    fun `other server errors are not hidden`() = runTest {
        try {
            openableArtist("a", open = { throw http(500) }, nameOf = { "Aitana" }, named = { cards })
            fail("expected the server error")
        } catch (e: HttpException) {
            assertEquals(500, e.code())
        }
    }
}
