package com.rubengb.kalena.ui

import com.rubengb.kalena.domain.model.KaraokeWord
import com.rubengb.kalena.ui.player.wholeWords
import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeGlowTest {
    @Test
    fun syllablesGlowAsTheirWhole() {
        val text = "A never-ending midnight sun"
        val pieces = listOf(
            KaraokeWord(0, 1, 0, 300),
            KaraokeWord(2, 8, 300, 700),
            KaraokeWord(8, 14, 700, 1_100),
            KaraokeWord(15, 18, 1_100, 1_400),
            KaraokeWord(18, 23, 1_400, 1_900),
            KaraokeWord(24, 27, 1_900, 3_400),
        )
        val words = wholeWords(text, pieces)
        assertEquals(listOf("A", "never-ending", "midnight", "sun"), words.map { text.substring(it.startChar, it.endChar) })
        assertEquals(1_100L, words[2].startMs)
        assertEquals(1_900L, words[2].endMs)
    }
}
