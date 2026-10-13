package com.rubengb.kalena.watch

import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind
import org.junit.Assert.assertEquals
import org.junit.Test

/** Jorge's note of 13-oct, night: each song once in the lists, and titles ready for ZunekiKalena. */
class WatchListsTest {
    private fun song(id: String, title: String = id) = WearItem(WearKind.SONG, id, title)

    @Test
    fun aPageAskedTwiceIsNotAddedTwice() {
        val first = listOf(song("a"), song("b"))
        val once = mergePage(emptyList(), 0, first)
        val twice = mergePage(once, 0, first)
        assertEquals(listOf("a", "b"), twice.map { it.id })
        // The next page goes after it.
        assertEquals(listOf("a", "b", "c"), mergePage(twice, 2, listOf(song("c"))).map { it.id })
    }

    @Test
    fun eachSongOnceByItsIdNotByItsTitle() {
        // Two versions with the same name stay; the same song twice does not.
        val songs = mergePage(emptyList(), 0, listOf(song("1", "Superestrella"), song("2", "Superestrella"), song("1", "Superestrella")))
        assertEquals(listOf("1", "2"), songs.map { it.id })
    }

    @Test
    fun titlesKeepTheirLettersAndLoseOnlyWhatTheFontCannotDraw() {
        assertEquals("SUPERESTRELLA", forKalenaFont("SUPERESTRELLA"))
        assertEquals("EL BACHATÓN DE LA L", forKalenaFont("EL BACHATÓN DE LA L"))
        // An invisible direction mark, gone.
        assertEquals("YAPAQUE", forKalenaFont("YAPAQUE‎"))
        // Unicode's «styled» letters, the plain ones.
        assertEquals("SUPER", forKalenaFont("𝐒𝐔𝐏𝐄𝐑"))
        assertEquals("SUPER", forKalenaFont("ＳＵＰＥＲ"))
        // The ellipsis the font has stays as it is.
        assertEquals("Ojalá…", forKalenaFont("Ojalá…"))
    }
}
