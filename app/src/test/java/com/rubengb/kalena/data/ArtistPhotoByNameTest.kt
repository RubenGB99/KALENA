package com.rubengb.kalena.data

import com.rubengb.kalena.data.artwork.ArtistPhotoByName
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.io.IOException

/**
 * Rubén, 10-nov: «a veces me sale la típica imagen con las iniciales de los artistas». A question
 * that failed (no connection yet when Kalena opens, a timeout) was kept as «no photo» until Kalena
 * was closed.
 */
class ArtistPhotoByNameTest {
    private fun dto(tag: String?) = BaseItemDto(id = "ar1", name = "Camila Cabello", imageTags = tag?.let { mapOf("Primary" to it) })

    @Test fun aFailedQuestionIsAskedAgain() = runBlocking {
        var calls = 0
        val photos = ArtistPhotoByName(lookup = { _, _ -> calls++; if (calls == 1) throw IOException("timeout") else dto("t1") }, userId = { "u" })
        assertNull(photos.photo("Camila Cabello"))
        assertFalse(photos.isKnown("Camila Cabello"))
        assertEquals("t1", photos.photo("Camila Cabello")?.tag)
        assertEquals("t1", photos.photo("camila cabello ")?.tag)
        assertEquals(2, calls)
    }

    @Test fun jellyfinsAnswersAreKept() = runBlocking {
        var calls = 0
        val none = ArtistPhotoByName(lookup = { _, _ -> calls++; dto(null) }, userId = { "u" })
        assertNull(none.photo("Nadie"))
        assertNull(none.photo("Nadie"))
        assertEquals(1, calls)
        val missing = ArtistPhotoByName(
            lookup = { _, _ -> calls++; throw retrofit2.HttpException(Response.error<Any>(404, "".toResponseBody())) },
            userId = { "u" },
        )
        assertNull(missing.photo("Nadie"))
        assertTrue(missing.isKnown("Nadie"))
    }

    @Test fun noSessionYetIsNotAnAnswer() = runBlocking {
        var user: String? = null
        val photos = ArtistPhotoByName(lookup = { _, _ -> dto("t2") }, userId = { user })
        assertNull(photos.photo("Aitana"))
        user = "u"
        assertEquals("t2", photos.photo("Aitana")?.tag)
    }
}
