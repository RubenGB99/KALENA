package com.rubengb.kalena.domain

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.LyricDto
import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.domain.model.Lyrics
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

    private fun jellyfin(json: String) = Lyrics.fromJellyfin(JellyfinJson.instance.decodeFromString(LyricDto.serializer(), json))!!

    @Test
    fun syllableLyricsFromJellyfinGlowToo() {
        // «Cariño»: «Ca» + «ri» + «ño», then «mío».
        val json = """{"Metadata":{"IsSynced":true},"Lyrics":[{"Text":"Cariño mío","Start":100000000,"Cues":[
            {"Position":0,"EndPosition":2,"Start":100000000,"End":104000000},
            {"Position":2,"EndPosition":4,"Start":104000000,"End":108000000},
            {"Position":4,"EndPosition":7,"Start":108000000,"End":112000000},
            {"Position":7,"EndPosition":10,"Start":112000000,"End":135000000}]}]}"""
        assertTrue(jellyfin(json).syllables)
    }

    @Test
    fun wordByWordFromJellyfinDoesNot() {
        val json = """{"Metadata":{"IsSynced":true},"Lyrics":[{"Text":"Cariño mío","Start":100000000,"Cues":[
            {"Position":0,"EndPosition":7,"Start":100000000,"End":112000000},
            {"Position":7,"EndPosition":10,"Start":112000000,"End":135000000}]}]}"""
        assertFalse(jellyfin(json).syllables)
    }
}
