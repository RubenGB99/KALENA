package com.rubengb.kalena.data

import com.rubengb.kalena.data.repository.LrcParser
import com.rubengb.kalena.data.repository.LrcWriter
import com.rubengb.kalena.data.repository.OnlineLyrics
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Duets (3.6.95, Rubén, 15-dic, with Apple Music's «Treat People With Kindness»): Apple Music's
 * lyrics say who sings each line (`ttm:agent`), and the second voice's lines go on the right.
 */
class DuetVoicesTest {
    // As lrc.red's «Señorita» (USUG12406246): Camila «v1», Shawn Mendes «v2».
    private val ttml = """
        <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
          <head><metadata>
            <ttm:agent type="person" xml:id="v1"/>
            <ttm:agent type="person" xml:id="v2"/>
            <ttm:agent type="group" xml:id="v1000"/>
          </metadata></head>
          <body><div>
            <p begin="10.000" end="13.000" ttm:agent="v1"><span begin="10.000" end="11.000">I</span> <span begin="11.000" end="12.000">love</span> <span begin="12.000" end="13.000">it</span></p>
            <p begin="20.000" end="23.000" ttm:agent="v2"><span begin="20.000" end="21.000">Land</span> <span begin="21.000" end="22.000">in</span> <span begin="22.000" end="23.000">Miami</span></p>
            <p begin="30.000" end="33.000" ttm:agent="v1000"><span begin="30.000" end="31.000">Ooh</span> <span begin="31.000" end="32.000">la</span> <span begin="32.000" end="33.000">la</span></p>
          </div></body>
        </tt>
    """.trimIndent()

    @Test fun apples_second_voice_goes_right() {
        val l = OnlineLyrics.parseTtml(ttml, OnlineLyrics.LRC_RED)!!
        assertEquals(listOf(1, 2, 1), l.lines.map { it.voice })
    }

    @Test fun one_singer_is_all_main_voice() {
        val solo = ttml.replace("""<ttm:agent type="person" xml:id="v2"/>""", "").replace("ttm:agent=\"v2\"", "ttm:agent=\"v1\"")
        assertEquals(listOf(1, 1, 1), OnlineLyrics.parseTtml(solo, OnlineLyrics.LRC_RED)!!.lines.map { it.voice })
    }

    @Test fun nothing_new_in_jellyfins_file() {
        // Jellyfin's file is as before (no tag other apps might show): the voices come from this device's copy.
        val l = OnlineLyrics.parseTtml(ttml, OnlineLyrics.LRC_RED)!!
        assertEquals(LrcWriter.write(l.copy(lines = l.lines.map { it.copy(voice = 1) })), LrcWriter.write(l))
    }

    @Test fun jellyfins_copy_takes_the_voices_of_the_same_words() {
        val apple = OnlineLyrics.parseTtml(ttml, OnlineLyrics.LRC_RED)!!
        val plain = apple.copy(lines = apple.lines.map { it.copy(voice = 1) })
        assertEquals(listOf(1, 2, 1), Lyrics.withVoicesOf(plain, apple).lines.map { it.voice })
        val other = plain.copy(lines = plain.lines.mapIndexed { i, it -> if (i == 0) it.copy(text = "Something else") else it })
        assertEquals(listOf(1, 1, 1), Lyrics.withVoicesOf(other, apple).lines.map { it.voice })
    }

    @Test fun every_secondary_singer_goes_right() {
        val three = ttml.replace("""<ttm:agent type="group" xml:id="v1000"/>""", """<ttm:agent type="person" xml:id="v3"/><ttm:agent type="group" xml:id="v1000"/>""")
            .replace("ttm:agent=\"v1000\"", "ttm:agent=\"v3\"")
        assertEquals(listOf(1, 2, 2), OnlineLyrics.parseTtml(three, OnlineLyrics.LRC_RED)!!.lines.map { it.voice })
    }

    @Test fun jellyfins_copy_with_background_vocals_takes_the_voices_too() {
        // Jellyfin keeps background vocals as a line of their own, «(ooh)» after theirs (review of 3.6.95).
        val apple = OnlineLyrics.parseTtml(ttml, OnlineLyrics.LRC_RED)!!.let { l ->
            l.copy(lines = l.lines.mapIndexed { i, it -> if (i == 1) it.copy(background = LyricLine("ooh", 22_500L, emptyList())) else it })
        }
        val fromJellyfin = LrcParser.parse(LrcWriter.write(apple), "Jellyfin")!!
        val voiced = Lyrics.withVoicesOf(fromJellyfin, apple).cleaned()
        assertEquals(listOf("I love it" to 1, "Land in Miami" to 2, "Ooh la la" to 1), voiced.lines.map { it.text to it.voice })
        assertEquals("ooh", voiced.lines[1].background?.text?.trim('(', ')'))
    }
}
