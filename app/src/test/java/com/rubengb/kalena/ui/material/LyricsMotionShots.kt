package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import com.rubengb.kalena.data.repository.LyricsRepository
import com.rubengb.kalena.data.repository.LyricsResult
import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The lyrics in motion, frame by frame (16 ms) with the player's clock moving as on the phone
 * (Rubén, 5-nov: «en la vista previa no avanza como karaoke y las animaciones de la letra tienen
 * bugs, en vista previa y pantalla completa»). Lyrics timed word by word; every frame records how
 * much of the screen is lit white (the words sung), how much is dim text, and the frame where
 * each new line shows, against when it is sung.
 */
class LyricsMotionShots : MaterialShots() {
    private val texts = listOf("City lights are fading out", "But I still hear your voice", "Every road I take tonight", "Leads me back to you", "Hold on hold on")
    private val lineMs = 3_000L

    private fun lyrics(): Lyrics = Lyrics(
        texts.mapIndexed { i, t ->
            val start = i * lineMs
            val words = Regex("\\S+").findAll(t).toList()
            val per = (lineMs - 400) / words.size
            LyricLine(t, start, words.mapIndexed { k, m -> LyricCue(m.range.first, m.range.last + 1, start + k * per, start + (k + 1) * per) })
        },
        LyricsSync.WORD, "Prueba",
    )

    private fun inject(repo: LyricsRepository, id: String) {
        val entry = Class.forName("com.rubengb.kalena.data.repository.LyricsRepository\$Entry").getDeclaredConstructor(LyricsResult::class.java, Long::class.javaPrimitiveType).apply { isAccessible = true }
            .newInstance(LyricsResult.Found(lyrics()), System.currentTimeMillis())
        val f = LyricsRepository::class.java.getDeclaredField("memory").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(repo) as android.util.LruCache<String, Any>).put(id, entry)
    }

    private fun position(ms: Long) {
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_position").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<Long>).value = ms
    }

    /** Lit (white) and dim text pixels in the box (fractions of the screen's width and height). */
    private fun measure(top: Float, bottom: Float): Pair<Int, Int> {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        var lit = 0; var dim = 0
        for (y in (bmp.height * top).toInt() until (bmp.height * bottom).toInt() step 2) for (x in 0 until bmp.width step 2) {
            val c = bmp.getPixel(x, y)
            val l = (((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10
            if (l > 215) lit++ else if (l in 95..215) dim++
        }
        bmp.recycle()
        return lit to dim
    }

    /** Frame by frame from [from] to [to] (ms of the song); every second frame measured: (time, lit, dim). */
    private fun run(name: String, full: Boolean, top: Float, bottom: Float, from: Long, to: Long): List<Triple<Long, Int, Int>> {
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        position(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id); 0 }
            Box(Modifier.fillMaxSize()) {
                if (full) MaterialLyricsFull(s, from = { null }, onClosed = {})
                else MaterialLyricsCard(s, onOpen = {})
            }
        }
        repeat(40) { compose.mainClock.advanceTimeBy(16) }
        val rows = ArrayList<Triple<Long, Int, Int>>()
        var t = from
        position(t)
        repeat(20) { compose.mainClock.advanceTimeBy(16) }
        while (t <= to) {
            position(t)
            compose.mainClock.advanceTimeBy(16)
            // (Never two captures in one frame: the second one drew the karaoke line all lit.)
            if ((t / 16) % 2 == 0L) measure(top, bottom).let { (lit, dim) -> rows += Triple(t, lit, dim) }
            else if (System.getProperty("shots") != null && (t / 16) % 6 == 1L) shot("%s_%05d".format(name, t))
            if ((t / 16) % 30 == 0L) System.gc()
            t += 16
        }
        java.io.File(out, "$name.txt").writeText(rows.joinToString("\n") { "${it.first} ${it.second} ${it.third}" })
        return rows
    }

    /** The card: the line fills word by word, and going to the next line the card is never emptied. */
    @Test fun card() {
        val rows = run("lymo_card", false, 0f, 1f, 1_200L, lineMs + 600)
        val lit = rows.filter { it.first < lineMs }.map { it.second }
        assertTrue("the line fills as it is sung: $lit", lit.last() > lit.first() * 1.6f)
        val normal = rows.first().let { it.second + it.third }
        val least = rows.filter { it.first >= lineMs }.minOf { it.second + it.third }
        assertTrue("the card keeps its lines while it goes to the next one: $least of $normal", least > normal * 0.75f)
    }

    /** The lyrics whole: the line changing makes no dip (the new line went darker than the rest for 150 ms). */
    @Test fun full() {
        val rows = run("lymo_full", true, 0.08f, 0.6f, 1_200L, lineMs + 600)
        val lit = rows.filter { it.first < lineMs }.map { it.second }
        assertTrue("the line fills as it is sung: $lit", lit.last() > lit.first() * 1.6f)
        for (k in 1 until rows.size) assertTrue("no dip of the grey text at ${rows[k].first}: ${rows[k - 1].third} → ${rows[k].third}", rows[k].third > rows[k - 1].third * 0.85f)
        // The new line lit within 200 ms of being sung (it was 300).
        val lights = rows.filter { it.first > lineMs + 100 }.first { it.second in 1..3000 }.first
        assertTrue("the new line lights at ${lights - lineMs} ms", lights - lineMs <= 200)
    }
}
