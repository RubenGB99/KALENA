package com.rubengb.kalena.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The translation of each line goes under that line (Rubén, 16-oct). */
class TranslationAlignTest {
    private val lines = listOf("I only wanted to have fun", "", "♪", "Hello", "Hello from the other side")

    @Test
    fun eachTranslationGoesUnderItsLine() {
        val t = LyricsTranslator.align(lines, listOf("Solo quería divertirme", "Hola", "Hola desde el otro lado"), "EN")
        assertEquals(listOf("Solo quería divertirme", null, null, "Hola", "Hola desde el otro lado"), t.lines)
    }

    @Test
    fun aLineLeftAsItWasShowsNothing() {
        val t = LyricsTranslator.align(lines, listOf("Solo quería divertirme", "hello", "Hola desde el otro lado"), "EN")
        assertEquals(null, t.lines[3])
    }

    @Test
    fun spanishLyricsAreNotTranslated() {
        val t = LyricsTranslator.align(listOf("Te quiero"), listOf("Te quiero"), "ES")
        assertTrue(t.alreadySpanish)
        assertEquals(3, LyricsTranslator.sungLines(lines).size)
    }

    @Test
    fun googlesWaitIsReadFromTheError() {
        val body = """{"error":{"code":429,"details":[{"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay": "17s"}]}}"""
        assertEquals(17_000L, LyricsTranslator.retryAfterMs(body))
        assertEquals(1_500L, LyricsTranslator.retryAfterMs("\"retryDelay\":\"1.5s\""))
        assertEquals(null, LyricsTranslator.retryAfterMs("{}"))
    }

    @Test
    fun theSameLinesWrittenAnotherWayKeepTheirTranslation() {
        assertEquals(LyricsTranslator.normalized("Hello, it's me!"), LyricsTranslator.normalized("hello  its me"))
        assertTrue(LyricsTranslator.normalized("Hello") != LyricsTranslator.normalized("Hola"))
    }
}
