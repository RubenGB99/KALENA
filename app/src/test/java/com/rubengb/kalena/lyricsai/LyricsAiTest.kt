package com.rubengb.kalena.lyricsai

import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln
import kotlin.random.Random

class LyricsAiTest {
    private val letters = "abcdefghijklmnopqrstuvwxyz'"
    private val classes = letters.length + 1
    private val ids: (String) -> IntArray = { t -> t.filter { it in letters }.map { letters.indexOf(it) + 1 }.toIntArray() }

    /** Fake emissions: each letter «sounds» for 2 frames (of 20 ms) from the given frame; the rest is silence. */
    private fun synthetic(script: List<Pair<Int, String>>, frames: Int, seed: Int = 0): FloatArray {
        val rnd = Random(seed)
        val noise = 0.02 / classes
        val p = Array(frames) { DoubleArray(classes) { noise } }
        for (row in p) row[0] = 1.0
        for ((start, word) in script) {
            var f = start
            for (ch in word) {
                for (k in 0 until 2) {
                    p[f + k].fill(noise)
                    p[f + k][letters.indexOf(ch) + 1] = 1.0
                }
                f += 3
            }
        }
        val out = FloatArray(frames * classes)
        for (t in 0 until frames) {
            val row = p[t]
            for (c in 0 until classes) row[c] += rnd.nextDouble() * noise
            val sum = row.sum()
            for (c in 0 until classes) out[t * classes + c] = ln(row[c] / sum).toFloat()
        }
        return out
    }

    private fun voice(name: String, em: FloatArray) = Voice(name, em, classes, 20.0, DoubleArray(1000) { -60.0 })

    @Test
    fun tokensAndBackingWords() {
        val words = splitWords("¿Qué pasa? (oh, oh) Canción I’m Ñandú 2")
        assertEquals(listOf("que", "pasa", "oh", "oh", "cancion", "i'm", "nandu", "dos"), words.map { it.tokens })
        assertEquals(listOf(false, false, true, true, false, false, false, false), words.map { it.backing })
    }

    @Test
    fun numbersAreSaidAsTheyAreSung() {
        assertEquals("dos mil veinte", Numbers.spanish(2020))
        assertEquals("mil novecientos noventa y nueve", Numbers.spanish(1999))
        assertEquals("cien", Numbers.spanish(100))
        assertEquals("ciento uno", Numbers.spanish(101))
        assertEquals("veintiun mil", Numbers.spanish(21_000))
        assertEquals("un millon doscientos mil", Numbers.spanish(1_200_000))
        assertEquals("dosmilveinte", toTokens("2020"))
        assertEquals("twentytwenty", toTokens("2020", english = true))
        assertEquals("nineteenninetynine", toTokens("1999", english = true))
        assertEquals("twothousandfive", toTokens("2005", english = true))
        assertEquals("cien", toTokens("100"))
        assertEquals("dosxdos", toTokens("2x2"))
        assertTrue(Numbers.isEnglish(listOf("I love you baby", "and the night is mine")))
        assertFalse(Numbers.isEnglish(listOf("Te quiero con todo mi amor", "y no me importa nada")))
    }

    @Test
    fun skipSilenceMovesAnEarlyStartToTheVoice() {
        // Silence (−80 dB) until 1,6 s, voice (−10 dB) until 2,4 s; 10 ms per value.
        val e = DoubleArray(300) { i -> if (i in 160 until 240) -10.0 else -80.0 }
        assertEquals(1_600, Ctc.skipSilence(1_000, 2_300, e))
        // The voice already sounds where the AI put it: unchanged.
        assertEquals(1_650, Ctc.skipSilence(1_650, 2_300, e))
        // Continuous voice: unchanged.
        assertEquals(1_000, Ctc.skipSilence(1_000, 2_300, DoubleArray(300) { -10.0 }))
        // Never leaves the word without room: at most 60 ms before its end.
        assertEquals(1_560, Ctc.skipSilence(1_000, 1_620, e))
    }

    @Test
    fun viterbiFindsEachWord() {
        val em = synthetic(listOf(10 to "hola", 40 to "mundo"), 80)
        val al = Ctc.viterbi(em, classes, 0, 80, ids("holamundo"))!!
        val t = Ctc.wordTimings(al, intArrayOf(4, 5), 20.0, 0.0)
        assertEquals(200, t[0].startMs)
        assertEquals(800, t[1].startMs)
        assertNull(Ctc.viterbi(em, classes, 0, 3, ids("holamundo")))
    }

    @Test
    fun linesGetWordTimesAndBackingVocalsTheirOwn() {
        val lead = voice("principal", synthetic(listOf(50 to "hola", 75 to "mundo", 200 to "otra", 225 to "vez"), 350, 1))
        val backing = voice("coros", synthetic(listOf(260 to "oh"), 350, 2))
        val lines = listOf(AiLine("Hola mundo", 1000), AiLine("Otra vez (oh)", 4000))
        val report = Timing.timeLines(lines, lead, backing, { null }, ids, synced = true)
        assertEquals(2, report.timed)
        val starts = lines.flatMap { it.words }.map { it.startMs }
        val truth = listOf(1000, 1500, 4000, 4500, 5200)
        starts.zip(truth).forEach { (got, want) -> assertTrue("$got vs $want", abs(got!! - want) <= 20) }
    }

    @Test
    fun withoutLineTimesTheWholeSongIsAlignedFirst() {
        val lead = voice("principal", synthetic(listOf(50 to "hola", 75 to "mundo", 200 to "otra", 225 to "vez"), 350, 3))
        val lines = listOf(AiLine("Hola mundo", null), AiLine("Otra vez", null))
        Timing.timeLines(lines, lead, null, { null }, ids, synced = false)
        assertTrue(lines.all { it.timed })
        assertTrue(abs(lines[1].words[0].startMs!! - 4000) <= 20)
    }

    @Test
    fun linesTheAiIsNotSureOfStayAsTheyWere() {
        val original = listOf(
            LyricLine("Hola mundo", 1000, emptyList()),
            LyricLine("Otra vez", 4000, listOf(LyricCue(0, 5, 4000, 4500), LyricCue(5, 8, 4500, 4700))),
        )
        val ai = AiLyricLines.toAiLines(original)
        assertTrue(ai[1].hadWordTimes)
        ai[0].timed = true
        ai[0].words[0].startMs = 990; ai[0].words[0].endMs = 1220
        ai[0].words[1].startMs = 1500; ai[0].words[1].endMs = 1780
        val out = AiLyricLines.toLyricLines(original, ai)
        assertEquals(990L, out[0].startMs)
        assertEquals(listOf(LyricCue(0, 5, 990, 1500), LyricCue(5, 10, 1500, 1780)), out[0].cues)
        assertEquals(original[1], out[1])
    }

    @Test
    fun stftRoundTripAndResampling() {
        val x = FloatArray(441 * 800) { (Math.sin(it * 0.01) * 0.5 + Math.sin(it * 0.37) * 0.2).toFloat() }
        val st = Dsp.Stft(2048, 441, Dsp.hann(2048))
        val frames = st.frames(x.size)
        assertEquals(801, frames)
        val re = DoubleArray(frames * st.bins)
        val im = DoubleArray(frames * st.bins)
        st.forward(x, 0, x.size, re, im)
        val y = FloatArray(x.size)
        st.inverseAdd(re, im, frames, y, 0, DoubleArray(x.size) { 1.0 }, x.size)
        for (i in x.indices) assertEquals(x[i], y[i], 1e-5f)
        val tone = FloatArray(44_100) { Math.sin(2 * Math.PI * 440 * it / 44_100.0).toFloat() }
        val r = Dsp.resample(tone, 44_100, 16_000)
        assertEquals(16_000, r.size)
        for (j in 200 until r.size - 200) assertEquals(Math.sin(2 * Math.PI * 440 * j / 16_000.0).toFloat(), r[j], 1e-3f)
    }

    @Test
    fun piecesAreCutAndPutBack() {
        val layout = Pieces.layout(listOf(1000.0 to 2000.0, 1500.0 to 3000.0, 8000.0 to 9000.0), 10_000.0)
        assertEquals(listOf(Piece(1000.0, 3000.0, 0.0), Piece(8000.0, 9000.0, 3000.0)), layout)
        val x = FloatArray(1000) { it.toFloat() }
        val parts = Pieces.cut(x, 100, layout)
        assertEquals((200 + 100) + (100 + 100), parts.size)
        val back = Pieces.scatter(parts, 100, layout, x.size)
        for (i in 100 until 300) assertEquals(x[i], back[i])
        assertEquals(0f, back[500])
    }

    @Test
    fun demixWithAnIdentityMaskGivesTheMixBack() {
        val spec = SeparationSpec(44_100, 2, 2048, 441, 2048, 441 * 800, 801, 8.0, listOf("Vocals"), secondaryIsRest = true)
        val n = 44_100 * 20
        val mix = Array(2) { c -> FloatArray(n) { (Math.sin(it * (0.01 + c * 0.003)) * 0.5).toFloat() } }
        val out = demix(spec, { stft -> FloatArray(stft.size) { if (it % 2 == 0) 1f else 0f } }, mix)
        assertEquals(1, out.size)
        for (c in 0 until 2) for (i in 0 until n step 997) assertEquals(mix[c][i], out[0][c][i], 1e-4f)
    }
}
