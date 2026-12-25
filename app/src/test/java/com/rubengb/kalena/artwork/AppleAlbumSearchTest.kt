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
        return AppleLooks(client, json, null).apply { backgroundGapMs = 1L }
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

    // Measured 25-dic: So Close To What is three times at Apple with its very same name; one of them does not move.
    @Test fun theSameAlbumTwiceAndOnlyOneMoves() = runBlocking {
        val still = """<html><script type="application/json" id="serialized-server-data">{"data":[{"data":{"sections":[{"itemKind":"containerDetailHeaderLockup","items":[{"videoArtwork":null}]}]}}]}</script></html>"""
        val apple = looks { url ->
            when {
                "search" in url -> """{"results":[${album(30, "Tate McRae", "So Close To What", 6)},${album(31, "Tate McRae", "SO CLOSE TO WHAT??? (deluxe)", 6)}]}"""
                // The one that moves is not among the search's ten.
                "lookup" in url && "id=6" in url -> """{"results":[${album(30, "Tate McRae", "So Close To What", 6)},${album(32, "Tate McRae", "So Close To What", 6)}]}"""
                "album/30" in url -> still
                "album/31" in url -> page("https://example.com/deluxe.m3u8")
                "album/32" in url -> page("https://example.com/moves.m3u8")
                else -> null
            }
        }
        val v = apple.albumVideo("d1", "So Close To What", "Tate McRae")
        assertEquals("https://example.com/moves.m3u8", v?.url)
        assertEquals(true, v?.otherEdition)
    }

    // Apple refuses the fourth question in a few seconds: the next try goes on from where it was.
    @Test fun refusedHalfWayItGoesOnFromThere() = runBlocking {
        var left = 1
        val times = HashMap<String, Int>()
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val url = chain.request().url.toString()
            val search = "itunes.apple.com" in url
            val refused = search && left-- <= 0
            if (search && !refused) times.merge(url, 1, Int::plus)
            val body = when {
                refused -> null
                "entity=album" in url && "search" in url -> """{"results":[${album(1, "ROSALÍA", "EL MAL QUERER", 7)}]}"""
                "musicArtist" in url -> """{"results":[]}"""
                "lookup" in url -> """{"results":[${album(3, "ROSALÍA", "MOTOMAMI", 7)}]}"""
                "album/3" in url -> page("https://example.com/motomami.m3u8")
                else -> null
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (refused) 403 else if (body == null) 404 else 200).message("")
                .body((body ?: "").toResponseBody("text/html".toMediaType())).build()
        }).build()
        val apple = AppleLooks(client, json, null).apply { backgroundGapMs = 1L }
        var found: String? = null; var tries = 0
        // One question answered at each try.
        while (found == null && tries < 6) { left = 1; tries++; found = apple.albumVideo("e1", "MOTOMAMI", "Rosalía")?.url }
        assertEquals("https://example.com/motomami.m3u8", found)
        assertEquals("no question asked twice", setOf(1), times.values.toSet())
    }

    // MAÑANA SERÁ BONITO: its video begins with another picture, but it is the album with the user's cover.
    @Test fun theVideoOfTheAlbumWithTheUsersCoverIsItsOwn() = runBlocking {
        fun art(n: String) = com.rubengb.kalena.data.artwork.AppleArt(n, 100, 100)
        val v = com.rubengb.kalena.data.artwork.AppleVideo("https://example.com/v.m3u8", art("first"), cover = art("cover"))
        assertEquals(true, v.isOf { it.template == "cover" })
        assertEquals(true, v.isOf { it.template == "first" })
        assertEquals(false, v.isOf { false })
        assertEquals("not known yet", null, v.isOf { if (it.template == "first") false else null })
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

    private fun artist(id: Long, name: String) = """{"wrapperType":"artist","artistId":$id,"artistName":"$name"}"""

    /** 3.12.5: the albums of several artists: one question per artist, one for all their albums and one for the songs. */
    @Test fun theSongsOfSeveralArtistsAlbumsAreAskedForTogether() = runBlocking {
        fun song(album: Long, n: Int, name: String, genre: String, kind: String = "song") =
            """{"wrapperType":"track","kind":"$kind","collectionId":$album,"discNumber":1,"trackNumber":$n,"trackName":"$name","primaryGenreName":"$genre"}"""
        val apple = looks { url ->
            when {
                "musicArtist" in url && "Dua" in url -> """{"results":[${artist(7, "Dua Lipa")},${artist(8, "Dua")}]}"""
                "musicArtist" in url && "Aitana" in url -> """{"results":[${artist(5, "Aitana")}]}"""
                "musicArtist" in url -> """{"results":[]}"""
                "entity=album" in url -> """{"results":[${artist(7, "Dua Lipa")},${album(1, "Dua Lipa", "Future Nostalgia", 7)},${album(2, "Dua Lipa", "Radical Optimism", 7)},${album(3, "Aitana", "Alpha", 5)}]}"""
                "entity=song" in url -> """{"results":[${song(1, 1, "Levitating", "Pop")},${song(1, 2, "Vídeo", "Pop", "music-video")},${song(3, 1, "Las Babys", "Dance")}]}"""
                else -> null
            }
        }
        val got = apple.artistsAlbumTracks(linkedMapOf("Dua Lipa" to listOf("Future Nostalgia", "Radical Optimism", "No Existe"), "Aitana" to listOf("Alpha"), "Nadie" to listOf("Nada")))
        assertEquals(5, asked.size)
        // «No Existe» is known not to be there; Radical Optimism came without songs and «Nadie» was not found: asked for alone.
        assertEquals(setOf("Dua Lipa" to "Future Nostalgia", "Dua Lipa" to "No Existe", "Aitana" to "Alpha"), got.keys)
        assertEquals(null, got["Dua Lipa" to "No Existe"])
        assertEquals(listOf("Levitating"), got["Dua Lipa" to "Future Nostalgia"]!!.tracks.map { it.name })
        assertEquals("Dance", got["Aitana" to "Alpha"]!!.tracks.single().genre)
    }

    /** With more namesakes than are looked at, an album not found among theirs is not «not in Apple Music». */
    @Test fun withManyNamesakesNotFoundIsNotKnown() = runBlocking {
        val apple = looks { url ->
            when {
                "musicArtist" in url -> """{"results":[${(1L..5L).joinToString(",") { artist(it, "Justice") }}]}"""
                "entity=album" in url -> """{"results":[${album(1, "Justice", "Otro", 1)}]}"""
                else -> null
            }
        }
        assertEquals(emptySet<Any>(), apple.artistsAlbumTracks(mapOf("Justice" to listOf("Cross"))).keys)
    }

    /** 3.12.5: refused half-way (403), only that question is asked again and nothing found is lost. */
    @Test fun aRefusedQuestionIsAskedAgainWithoutLosingTheRest() = runBlocking {
        var refused = false
        val client = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
            val url = chain.request().url.toString(); asked += url
            val no = "Aitana" in url && !refused
            if (no) refused = true
            val body = when {
                "entity=song" in url -> """{"results":[{"wrapperType":"track","kind":"song","collectionId":1,"trackNumber":1,"trackName":"Levitating","primaryGenreName":"Pop"},{"wrapperType":"track","kind":"song","collectionId":3,"trackNumber":1,"trackName":"Las Babys","primaryGenreName":"Dance"}]}"""
                "entity=album" in url -> """{"results":[${album(1, "Dua Lipa", "Future Nostalgia", 7)},${album(3, "Aitana", "Alpha", 5)}]}"""
                "Dua" in url -> """{"results":[${artist(7, "Dua Lipa")}]}"""
                else -> """{"results":[${artist(5, "Aitana")}]}"""
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(if (no) 403 else 200).message("").body((if (no) "" else body).toResponseBody("text/html".toMediaType())).build()
        }).build()
        val apple = AppleLooks(client, json, null).apply { backgroundGapMs = 1L }
        val got = apple.artistsAlbumTracks(linkedMapOf("Dua Lipa" to listOf("Future Nostalgia"), "Aitana" to listOf("Alpha")))
        assertEquals(setOf("Dua Lipa" to "Future Nostalgia", "Aitana" to "Alpha"), got.keys)
        assertEquals("Dua Lipa asked once", 1, asked.count { "Dua" in it })
    }

    /** 3.13.5: a song's window. Its own album first, never another version; what Apple has, one question. */
    @Test fun aSongsFacts() = runBlocking {
        fun t(name: String, artist: String, album: String, day: String, ms: Int) = """{"wrapperType":"track","kind":"song","trackName":"$name","artistName":"$artist","collectionName":"$album","releaseDate":"$day","primaryGenreName":"Pop","trackTimeMillis":$ms,"previewUrl":"https://a/p.m4a"}"""
        val apple = looks { """{"results":[${t("Sports car (Remix)", "Tate McRae", "Remixes", "2026-01-01", 9)},${t("Sports car", "Otra", "X", "2020-01-01", 8)},${t("Sports car", "Tate McRae", "Sports car - Single", "2025-01-24T08:00:00Z", 7)},${t("Sports car", "Tate McRae", "So Close To What", "2025-01-24T08:00:00Z", 165045)}]}""" }
        val f = apple.songFacts("Sports car", "Tate McRae", "So Close To What")!!
        assertEquals("So Close To What", f.album); assertEquals(165045L, f.durationMs); assertEquals("Pop", f.genre); assertEquals(1, asked.size)
        assertEquals("Sports car", apple.songFacts("Sports car", "Tate McRae", null)!!.album)
        assertNull(apple.songFacts("greedy", "Tate McRae", null))
    }
}
