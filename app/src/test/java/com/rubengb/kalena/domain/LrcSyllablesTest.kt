package com.rubengb.kalena.domain

import com.rubengb.kalena.data.repository.LrcParser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** An .lrc timed by syllables glows like the syllable lyrics found online (Rubén, 16-oct). */
class LrcSyllablesTest {
    @Test
    fun syllablesInAWordMakeItSyllableLyrics() {
        val lrc = "[00:10.00]<00:10.00>Ca<00:10.40>ri<00:10.80>ño <00:11.20>mí<00:11.60>o<00:13.50>"
        assertTrue(LrcParser.parse(lrc, "Jellyfin")!!.syllables)
    }

    @Test
    fun wholeWordsAreNot() {
        val lrc = "[00:10.00]<00:10.00>Cariño <00:11.20>mío<00:13.50>"
        assertFalse(LrcParser.parse(lrc, "Jellyfin")!!.syllables)
        assertFalse(LrcParser.parse("[00:10.00]Cariño mío", "Jellyfin")!!.syllables)
    }
}
