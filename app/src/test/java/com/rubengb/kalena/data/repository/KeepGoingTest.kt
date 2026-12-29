package com.rubengb.kalena.data.repository

import com.rubengb.kalena.data.repository.KeepGoing.Candidate
import com.rubengb.kalena.data.repository.KeepGoing.Taste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** 3.19.20: what sounds after the queue goes with what was sounding, and is what the user likes. */
class KeepGoingTest {
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L

    /** 20 artists of pop and 20 of metal, ten songs each; the even artists are heard more. */
    private val library = (0 until 40).flatMap { a ->
        (0 until 10).map { s ->
            Candidate("$a-$s", "Canción $a $s", listOf("artist$a"), if (a < 20) "Pop" else "Metal", if (a < 20) 2020 else 1985, if (a % 2 == 0) 20 else 0)
        }
    }
    private val byId = library.associateBy { it.id }

    private fun pick(last: List<String> = listOf("0-0"), not: Set<String> = emptySet(), taste: Taste = Taste(), seed: Int = 1, from: List<Candidate> = library) =
        KeepGoing.pick(from, last, not, taste, now, 25, Random(seed))

    @Test
    fun itGoesOnInTheSameStyleWithWhatIsLiked() {
        val picked = pick().map { byId.getValue(it) }
        assertEquals(25, picked.size)
        assertTrue(picked.all { it.genre == "Pop" })
        assertTrue(picked.count { it.plays > 0 } > 15)
    }

    @Test
    fun neverAnArtistTwiceTogetherNorTheSongsAlreadyThere() {
        repeat(20) { seed ->
            val not = (1 until 10).mapTo(HashSet()) { "2-$it" }
            val picked = pick(not = not, seed = seed)
            val artists = listOf("artist0") + picked.map { byId.getValue(it).artists.first() }
            artists.zipWithNext().forEach { (a, b) -> assertFalse(a == b) }
            assertTrue(artists.drop(1).groupingBy { it }.eachCount().values.all { it <= 3 })
            assertTrue(picked.none { it in not || it == "0-0" })
            assertEquals(picked.size, picked.toSet().size)
        }
    }

    @Test
    fun whatWasJustHeardOrIsAlwaysSkippedStaysOut() {
        val heard = (0 until 10).associate { "2-$it" to now - 2 * hour }
        val skips = (0 until 10).associate { "4-$it" to 3 }
        repeat(20) { seed -> assertTrue(pick(taste = Taste(heard = heard, skips = skips), seed = seed).none { it.startsWith("2-") || it.startsWith("4-") }) }
        // Months ago it is welcome again.
        val long = (0 until 10).associate { "2-$it" to now - 2_000 * hour }
        assertTrue((0 until 20).any { seed -> pick(taste = Taste(heard = long), seed = seed).any { it.startsWith("2-") } })
    }

    @Test
    fun whatSharesAPlaylistGoesWithIt_alsoOfAnotherStyle() {
        val mine = setOf("0-0", "30-1", "32-2", "34-3")
        val picked = (0 until 10).flatMap { pick(taste = Taste(playlists = listOf(mine)), seed = it) }
        assertTrue(picked.count { it in mine } >= 20)
        assertTrue(picked.none { it !in mine && byId.getValue(it).genre == "Metal" })
    }

    @Test
    fun theLastSongsAllCount() {
        val picked = pick(last = listOf("21-0", "22-0", "23-0", "24-0", "0-0")).map { byId.getValue(it).genre }
        assertTrue(picked.count { it == "Metal" } > 5)
    }

    @Test
    fun notTheSameEveryTime() = assertTrue((0 until 5).map { pick(seed = it) }.toSet().size == 5)

    @Test
    fun aLibraryOfOneArtistGoesOnWithThem() {
        val one = library.filter { it.artists == listOf("artist0") }
        assertEquals(9, pick(from = one).size)
    }

    @Test
    fun theSameSongInTwoAlbumsOnlyOnce() {
        val two = library + library.filter { it.artists == listOf("artist2") }.map { Candidate(it.id + "b", it.title + " (Deluxe)", it.artists, it.genre, it.year, it.plays) }
        repeat(20) { seed ->
            val picked = pick(from = two, seed = seed).map { it.removeSuffix("b") }
            assertEquals(picked.size, picked.toSet().size)
        }
    }

    @Test
    fun nothingKnownOfTheSongGivesNothing() = assertTrue(pick(last = listOf("otra")).isEmpty())
}
