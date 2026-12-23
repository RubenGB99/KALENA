package com.rubengb.kalena.library

import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.data.repository.LibraryEntry
import com.rubengb.kalena.ui.material.AllSort
import com.rubengb.kalena.ui.material.letterOf
import com.rubengb.kalena.ui.material.libraryEverything
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** «Todo» in Biblioteca (3.13.0). */
class LibraryEverythingTest {
    private val all = listOf(
        LibraryEntry("album", "a", "Alpha", "Aitana", null, added = 5), LibraryEntry("album", "b", "Ángel", "Otro", null, heard = 50, added = 1),
        LibraryEntry("artist", "c", "Zoe", "2 álbumes", null, heard = 9), LibraryEntry("playlist", "p", "Coche", "8 canciones", null), LibraryEntry("album", "n", "1989", "Taylor Swift", null, added = 40),
    )
    private val fav = LibraryEntry("playlist", "kalena:favoritas", "Favoritas", "3 canciones", null)
    private fun ids(sort: AllSort = AllSort.RECENT, q: String = "", kinds: Set<String> = setOf("album", "artist", "playlist"), pins: List<LibraryPins.Pin> = emptyList(), down: Set<String>? = null, heard: Map<String, Long> = emptyMap(), hidden: Set<String> = emptySet()) =
        libraryEverything(all, kinds, pins, sort, q, down, heard, { it in hidden }, fav)!!.map { it.id }
    private val f = "kalena:favoritas"

    @Test fun theNewestHeardOrAddedFirst_andPlaylistsByWhenTheyWerePlayed() {
        assertEquals(listOf(f, "b", "n", "c", "a", "p"), ids())
        assertEquals(listOf(f, "p", "b", "n", "c", "a"), ids(heard = mapOf("p" to 60L)))
    }
    @Test fun byNameWithoutMindingAccents_numbersLast() = assertEquals(listOf(f, "a", "b", "p", "c", "n"), ids(AllSort.NAME))
    @Test fun thePinnedFirstInTheirOrder_onceAndEvenIfNotReadYet() {
        val pins = listOf(LibraryPins.Pin("artist", "c", "Zoe", null, null), LibraryPins.Pin("album", "new", "Nuevo", null, null), LibraryPins.Pin("playlist", f, "Favoritas", null, null))
        assertEquals(listOf("c", "new", f, "b", "n", "a", "p"), ids(pins = pins))
    }
    @Test fun searchSectionsDownloadsAndHidden() {
        assertEquals(listOf("a"), ids(q = "aitana"))
        assertEquals(listOf(f, "p"), ids(kinds = setOf("playlist")))
        assertEquals(listOf("a"), ids(down = setOf("a")))
        assertEquals(listOf(f, "b", "n", "c", "a"), ids(hidden = setOf("p")))
    }
    @Test fun whatIsPinnedShowsWithItsSectionOff_andNothingTwice() {
        assertEquals(listOf("c", f, "p"), ids(kinds = setOf("playlist"), pins = listOf(LibraryPins.Pin("artist", "c", "Zoe", null, null))))
        assertEquals(1, libraryEverything(all + all, setOf("artist"), emptyList(), AllSort.NAME, "", null, emptyMap(), { false }, null)!!.size)
    }
    @Test fun notReadYet() = assertNull(libraryEverything(null, setOf("album"), emptyList(), AllSort.NAME, "", null, emptyMap(), { false }, null))
    @Test fun letters() = assertEquals(listOf("A", "Ñ", "#", "#", "É".let { "E" }), listOf("Ángel", "Ñu", "2Pac", "¿Y tú?", "Évole").map(::letterOf))
}
