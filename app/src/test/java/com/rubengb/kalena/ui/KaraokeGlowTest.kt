package com.rubengb.kalena.ui

import com.rubengb.kalena.domain.model.KaraokeWord
import com.rubengb.kalena.ui.player.wholeWords
import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeGlowTest {
    @Test
    fun syllablesGlowAsTheirWhole() {
        val text = "In my imagination"
        val pieces = listOf(
            KaraokeWord(0, 2, 0, 260),
            KaraokeWord(3, 5, 260, 1_020),
            KaraokeWord(6, 9, 1_020, 1_400),
            KaraokeWord(9, 12, 1_400, 1_900),
            KaraokeWord(12, 17, 1_900, 2_650),
        )
        val words = wholeWords(text, pieces)
        assertEquals(listOf("In", "my", "imagination"), words.map { text.substring(it.startChar, it.endChar) })
        assertEquals(1_020L, words[2].startMs)
        assertEquals(2_650L, words[2].endMs)
    }
}
