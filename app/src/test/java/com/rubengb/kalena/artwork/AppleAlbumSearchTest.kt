package com.rubengb.kalena.artwork

import com.rubengb.kalena.data.artwork.AppleLooks
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Rubén, 13-nov, 20:53: «hay portadas animadas que no salen automáticamente». Apple's search by
 * «artist title» did not give MOTOMAMI among its ten (what it answered that day, cut down: other
 * albums and singles of hers); it is among the artist's albums. And «Short n' Sweet (Deluxe)»: the
 * search gives only the normal edition; the deluxe, with its own cover, is among the artist's.
 */
class AppleAlbumSearchTest {
    private val json = Json { ignoreUnknownKeys = true }
    val asked = ArrayList<String>()

    private fun album(id: Long, artist: String, name: String, artistId: Long) =
        """{"wrapperType":"collection","collectionType":"Album","artistId":$artistId,"collectionId":$id,"artistName":"$artist","collectionName":"$name"}"""

    private fun page(video: String) = """
        <html><script type="application/json" id="serialized-server-data">
        {"data":[{"data":{"sections":[{"itemKind":"containerDetailHeaderLockup","items":[{
          "videoArtwork":{"dictionary":{"motionDetailSquare":{"previewFrame":{"url":"https://example.com/p/{w}x{h}{c}.{f}","width":1000,"height":1000},"video":"$video"}}}
        }]}]}}]}
        </script></html>
    """.trimIndent()

    private fun looks(answer: (String) -> String?): AppleLooks {
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val url = chain.request().url.toString()
            asked += url
            val body = answer(url)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (body == null) 404 else 200).message("")
                .body((body ?: "").toResponseBody("text/html".toMediaType())).build()
        }).build()
        return AppleLooks(client, json, null)
    }

    @Test fun anAlbumNotAmongTheSearchsTenIsFoundAmongTheArtists() = runBlocking {
        val apple = looks { url ->
            when {
                "entity=album" in url && "search" in url -> """{"results":[${album(1, "ROSALÍA", "EL MAL QUERER", 7)},${album(2, "ROSALÍA & Ozuna", "Yo x Ti, Tú x Mí - Single", 8)}]}"""
                "lookup" in url && "id=7" in url -> """{"results":[{"wrapperType":"artist","artistId":7},${album(1, "ROSALÍA", "EL MAL QUERER", 7)},${album(3, "ROSALÍA", "MOTOMAMI", 7)}]}"""
                "musicArtist" in url -> """{"results":[]}"""
                "album/3" in url -> page("https://example.com/motomami.m3u8")
                else -> null
            }
        }
        assertEquals("https://example.com/motomami.m3u8", apple.albumVideo("a1", "MOTOMAMI", "Rosalía")?.url)
    }

    @Test fun theSameEditionAmongTheArtistsBeforeTheSearchsNearest() = runBlocking {
        val apple = looks { url ->
            when {
                "entity=album" in url && "search" in url -> """{"results":[${album(10, "Sabrina Carpenter", "Short n' Sweet", 5)}]}"""
                "lookup" in url && "id=5" in url -> """{"results":[${album(10, "Sabrina Carpenter", "Short n' Sweet", 5)},${album(11, "Sabrina Carpenter", "Short n' Sweet (Deluxe)", 5)}]}"""
                "musicArtist" in url -> """{"results":[]}"""
                "album/10" in url -> page("https://example.com/normal.m3u8")
                "album/11" in url -> page("https://example.com/deluxe.m3u8")
                else -> null
            }
        }
        assertEquals("https://example.com/deluxe.m3u8", apple.albumVideo("a2", "Short n’ Sweet (Deluxe)", "Sabrina Carpenter")?.url)
        // With exactly its name in the search, nothing more is asked.
        asked.clear()
        assertEquals("https://example.com/normal.m3u8", apple.albumVideo("a3", "Short n' Sweet", "Sabrina Carpenter")?.url)
        assertEquals(listOf(false), listOf(asked.any { "lookup" in it }))
    }

    @Test fun anotherArtistsAlbumIsNotTaken() = runBlocking {
        val apple = looks { url ->
            when {
                "search" in url -> """{"results":[${album(20, "Someone Else", "MOTOMAMI", 9)}]}"""
                else -> null
            }
        }
        assertNull(apple.albumVideo("a4", "MOTOMAMI", "Rosalía"))
    }

    // Independent review, 15-nov: each of the album's lookups (moving cover, footer, «Revisar la
    // biblioteca») searched again, up to five questions each.
    @Test fun anAlbumIsSearchedForOnceForEverythingAskedOfIt() = runBlocking {
        val apple = looks { url ->
            when {
                "entity=album" in url && "search" in url -> """{"results":[${album(1, "ROSALÍA", "EL MAL QUERER", 7)}]}"""
                "lookup" in url && "id=7" in url -> """{"results":[${album(3, "ROSALÍA", "MOTOMAMI", 7)}]}"""
                "musicArtist" in url -> """{"results":[]}"""
                "album/3" in url -> page("https://example.com/motomami.m3u8")
                else -> null
            }
        }
        apple.albumMatch("b1", "MOTOMAMI", "Rosalía")
        val searches = asked.count { "itunes.apple.com" in it }
        apple.albumVideo("b1", "MOTOMAMI", "Rosalía")
        apple.albumFooter("b1", "MOTOMAMI", "Rosalía")
        assertEquals(searches, asked.count { "itunes.apple.com" in it })
    }

    // Apple not answering is not «not in Apple Music»: said apart, and not kept.
    @Test fun appleNotAnsweringIsToldApartAndAskedAgain() = runBlocking {
        var down = true
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val url = chain.request().url.toString()
            val body = if (down) null else if ("search" in url) """{"results":[${album(1, "ROSALÍA", "MOTOMAMI", 7)}]}""" else null
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (down) 429 else if (body == null) 404 else 200).message("")
                .body((body ?: "").toResponseBody("text/html".toMediaType())).build()
        }).build()
        val apple = AppleLooks(client, json, null)
        var failed = false
        assertNull(apple.albumMatch("c1", "MOTOMAMI", "Rosalía", failed = { failed = true }))
        assertEquals(true, failed)
        down = false
        failed = false
        assertEquals("MOTOMAMI", apple.albumMatch("c1", "MOTOMAMI", "Rosalía", failed = { failed = true })?.name)
        assertEquals(false, failed)
    }

    @Test fun anAlbumWithoutArtistIsNotSearchedFor() = runBlocking {
        val apple = looks { """{"results":[]}""" }
        assertNull(apple.albumMatch("d1", "Greatest Hits", ""))
        assertEquals(0, asked.size)
    }

    // 3.6.6, Justice: 22 artists of that name in Apple Music, and in Jorge's library only one song
    // of theirs, sung with others, not among the 200 Apple lists for the real one. The song searched
    // with the name says whose it is.
    @Test fun aNamesakeIsToldBySearchingTheirSong() = runBlocking {
        fun artist(id: Long) = """{"wrapperType":"artist","artistType":"Artist","artistId":$id,"artistName":"Justice"}"""
        val header = """
            <html><script type="application/json" id="serialized-server-data">
            {"data":[{"data":{"sections":[{"itemKind":"artistDetailHeader","items":[{
              "artwork":{"dictionary":{"url":"https://example.com/justice/{w}x{h}{c}.{f}","width":1000,"height":1000}}
            }]}]}}]}
            </script></html>
        """.trimIndent()
        val apple = looks { url ->
            when {
                "entity=musicArtist" in url -> """{"results":[${artist(145072812)},${artist(1727741097)},${artist(280767412)}]}"""
                "entity=song" in url && "search" in url && "Flower" in url -> """{"results":[
                    {"wrapperType":"track","artistId":1862725363,"artistName":"Workout Nation","trackName":"Flower In A Hurricane (Gaming Workout)"},
                    {"wrapperType":"track","artistId":145072812,"artistName":"Justice, SZA & Tame Impala","trackName":"Flower In A Hurricane"}]}"""
                "lookup" in url -> """{"results":[]}"""
                "artist/145072812" in url -> header
                else -> null
            }
        }
        val look = apple.artist("j1", "Justice", songs = listOf("Flower In A Hurricane"))
        assertEquals("https://example.com/justice/{w}x{h}{c}.{f}", look?.photo?.template)
        // Without songs, none of the namesakes is taken.
        assertNull(apple.artist("j2", "Justice"))
    }
}
