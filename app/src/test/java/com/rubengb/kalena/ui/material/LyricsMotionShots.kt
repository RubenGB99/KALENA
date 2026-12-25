package com.rubengb.kalena.ui.material

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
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

    private fun inject(repo: LyricsRepository, id: String, lyrics: Lyrics = lyrics()) {
        val entry = Class.forName("com.rubengb.kalena.data.repository.LyricsRepository\$Entry").getDeclaredConstructor(LyricsResult::class.java, Long::class.javaPrimitiveType).apply { isAccessible = true }
            .newInstance(LyricsResult.Found(lyrics), System.currentTimeMillis())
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

    /**
     * Rubén, 25-dic: the long lines «no aparecen en la vista previa». Lines of 75 to 220 letters, in
     * a phone's card and a narrow one, in both styles' looks: the one being sung is always there (lit
     * as it goes), up to its last word.
     */
    @Test fun longLinesShow() {
        val s = song("SUPERESTRELLA", "Aitana"); playing(s); position(0); compose.mainClock.autoAdvance = false
        val base = "tú y yo sabemos que esta noche no se acaba nunca y que mañana volveremos a bailar como si nada hubiera pasado entre nosotros dos aunque digan lo contrario todos los que nunca nos han visto reír juntos bajo la lluvia"
        val lengths = listOf(75, 100, 140, 210)
        val lines = lengths.mapIndexed { i, n ->
            val t = base.take(n).substringBeforeLast(' '); val start = i * 10_000L; val w = Regex("\\S+").findAll(t).toList(); val per = 9_000L / w.size
            LyricLine(t, start, w.mapIndexed { k, m -> LyricCue(m.range.first, m.range.last + 1, start + k * per, start + (k + 1) * per) })
        }
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, Lyrics(lines, LyricsSync.WORD, "Prueba")); 0 }
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().padding(16.dp)) { MaterialLyricsCard(s, onOpen = {}) }
                Box(Modifier.padding(16.dp).then(Modifier.width(250.dp))) { MaterialLyricsCard(s, onOpen = {}) }
                Box(Modifier.fillMaxWidth().padding(16.dp)) { MaterialLyricsCard(s, onOpen = {}, look = GalaxyLyricsCardLook) }
            }
        }
        repeat(40) { compose.mainClock.advanceTimeBy(16) }
        val d = compose.density.density
        val cards = listOf(16f to 88f, 120f to 192f, 224f to 296f)
        val empty = ArrayList<String>()
        for (i in lengths.indices) for (at in listOf(600L, 4_500L, 8_700L)) {
            position(i * 10_000L + at); repeat(70) { compose.mainClock.advanceTimeBy(16) }
            compose.onRoot().captureToImage().asAndroidBitmap().recycle()
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            for ((k, c) in cards.withIndex()) {
                var lit = 0
                for (y in ((c.first + 8) * d).toInt() until ((c.second - 4) * d).toInt() step 2) for (x in (32 * d).toInt() until (240 * d).toInt() step 2) { val p = bmp.getPixel(x, y); if ((((p shr 16) and 0xFF) * 3 + ((p shr 8) and 0xFF) * 6 + (p and 0xFF)) / 10 > (if (at == 4_500L) 95 else 205)) lit++ }
                // (Half-way a row may be just starting: its text there, not lit yet.)
                if (lit <= 40) empty += "line of ${lines[i].text.length}, card $k, at $at: $lit"
            }
            bmp.recycle()
            if (System.getProperty("shots") != null) shot("larga_${lengths[i]}_$at")
        }
        assertTrue("$empty", empty.isEmpty())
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

    /**
     * Rubén, 10-nov (a capture of «I Drove All Night»): the lines going up were cut sharp under the
     * header. Scrolled into the song, the brightest text of each row of pixels from the header down:
     * at the list's top edge it must fade in, not start at full strength.
     */
    @Test fun topEdgeFades() {
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        position(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id); 0 }
            Box(Modifier.fillMaxSize()) { MaterialLyricsFull(s, from = { null }, onClosed = {}) }
        }
        repeat(40) { compose.mainClock.advanceTimeBy(16) }
        position(4 * lineMs + 600)
        repeat(120) { compose.mainClock.advanceTimeBy(16) }
        compose.onRoot().captureToImage() // (the first capture after the clock moves can miss content)
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        if (System.getProperty("shots") != null) shot("lyrics_top_fade")
        // The header ends where its row of pixels is followed by the list: the list's text is the
        // big one; the brightest pixel of each row from 10 % to 45 % of the height.
        val rows = ((bmp.height * 0.05f).toInt() until (bmp.height * 0.45f).toInt()).map { y ->
            // How much the text stands out of the background in this row: brightest minus the middle.
            val l = (0 until bmp.width step 2).map { x -> val c = bmp.getPixel(x, y); (((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10 }.sorted()
            y to (l.last() - l[l.size / 2])
        }
        java.io.File(out, "lyrics_top_fade.txt").writeText(rows.joinToString("\n") { "${it.first} ${it.second}" })
        val density = bmp.width / 400f
        // The list's top edge.
        val top = compose.onNodeWithTag("lyricsList", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top.toInt()
        println("bands of 4 dp from the list's top: " + (0 until 30).map { k -> rows.filter { it.first in top + (k * 4 * density).toInt() until top + ((k + 1) * 4 * density).toInt() }.maxOfOrNull { it.second } ?: -1 })
        // The lines already sung are all as dim as each other: cut by the top edge (12–20 dp
        // from it) one must stand out much less than one further down (28–52 dp). Without the
        // fade: 55 against 56; with it, 19 against 51.
        fun band(from: Int, to: Int) = rows.filter { it.first in top + (from * density).toInt() until top + (to * density).toInt() }.maxOfOrNull { it.second } ?: 0
        val edge = band(12, 20)
        val inside = band(28, 52)
        println("list top at $top px: text standing out 12–20 dp from it $edge, 28–52 dp $inside")
        bmp.recycle()
        assertTrue("the top edge fades: $edge vs $inside", edge < inside * 0.5f)
    }

    /**
     * Rubén, 10-nov, 15:30: «¿por qué no salen los coros?… como en Apple Music, que aparece cuando le
     * toca y al acabar desaparece». The second line has background vocals: they must be there while
     * it is sung, and not before nor after.
     */
    @Test fun backgroundVocalsOnlyWhileTheirLineIsSung() {
        val base = lyrics()
        val withBack = base.copy(lines = base.lines.mapIndexed { i, l ->
            if (i != 1) l else {
                val t = "(ooh, baby)"
                l.copy(background = LyricLine(t, l.startMs!! + 1_000, listOf(LyricCue(1, 4, l.startMs!! + 1_000, l.startMs!! + 1_600), LyricCue(6, 10, l.startMs!! + 1_600, l.startMs!! + 2_400))))
            }
        })
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        position(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, withBack); 0 }
            Box(Modifier.fillMaxSize()) { MaterialLyricsFull(s, from = { null }, onClosed = {}) }
        }
        fun at(ms: Long): Int {
            position(ms)
            repeat(50) { compose.mainClock.advanceTimeBy(16) }
            return compose.onAllNodesWithText("ooh, baby", substring = true).fetchSemanticsNodes().size
        }
        val before = at(500)
        val during = at(lineMs + 1_500)
        if (System.getProperty("shots") != null) shot("lyrics_coros")
        val after = at(2 * lineMs + 800)
        println("background vocals: before their line $before, while it is sung $during, after $after")
        assertTrue("not before: $before", before == 0)
        assertTrue("while it is sung: $during", during > 0)
        assertTrue("not after: $after", after == 0)
    }

    /**
     * A held word grows while it is sung (Apple Music): its fill must still follow the voice on the
     * screen, never run ahead of it and jump back at the next word (15-dic review: the fill grew
     * with the word, up to a tenth of its width ahead). Frame by frame, the right edge of the lit
     * text never goes back.
     */
    @Test fun heldWordFillNeverJumpsBack() = heldWordFill(galaxy = false)

    /** The same in Galaxy's lyrics, where held words grow (glow, «Kalena» sync by words). */
    @Test fun heldWordFillNeverJumpsBackGalaxy() = heldWordFill(galaxy = true)

    private fun heldWordFill(galaxy: Boolean) {
        val t = "Hooooold on to me tonight"
        val held = Lyrics(
            listOf(
                LyricLine(t, 0L, listOf(LyricCue(0, 8, 0, 2_400), LyricCue(9, 11, 2_400, 2_700), LyricCue(12, 14, 2_700, 3_000), LyricCue(15, 17, 3_000, 3_300), LyricCue(18, 25, 3_300, 4_000))),
                LyricLine("And never let me go", 5_000L, listOf(LyricCue(0, 3, 5_000, 5_400), LyricCue(4, 9, 5_400, 5_800), LyricCue(10, 13, 5_800, 6_200), LyricCue(14, 16, 6_200, 6_500), LyricCue(17, 19, 6_500, 7_000))),
            ),
            LyricsSync.WORD, "Prueba",
        )
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        position(0)
        compose.mainClock.autoAdvance = false
        if (galaxy) setGalaxy {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, held); 0 }
            Box(Modifier.fillMaxSize()) { com.rubengb.kalena.ui.player.LyricsPanel(s) }
        } else setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, held); 0 }
            Box(Modifier.fillMaxSize()) { MaterialLyricsFull(s, from = { null }, onClosed = {}) }
        }
        val tag = if (galaxy) "_galaxy" else ""
        repeat(60) { compose.mainClock.advanceTimeBy(16) }
        val edges = ArrayList<Pair<Long, Int>>()
        var ms = 600L
        while (ms <= 3_200L) {
            position(ms)
            compose.mainClock.advanceTimeBy(16)
            if ((ms / 16) % 2 == 0L) {
                val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
                var right = -1
                for (y in (bmp.height * 0.08f).toInt() until (bmp.height * 0.6f).toInt() step 2) for (x in bmp.width - 1 downTo right + 1) {
                    val c = bmp.getPixel(x, y)
                    if ((((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10 > 225) { right = x; break }
                }
                bmp.recycle()
                edges += ms to right
                if (System.getProperty("shots") != null && (ms / 16) % 10 == 0L) shot("lyrics_held$tag" + "_%05d".format(ms))
            }
            if ((ms / 16) % 30 == 0L) System.gc()
            ms += 16
        }
        java.io.File(out, "lyrics_held$tag.txt").writeText(edges.joinToString("\n") { "${it.first} ${it.second}" })
        val back = edges.zipWithNext().filter { (a, b) -> b.second < a.second - 4 }
        assertTrue("the lit edge goes back: $back", back.isEmpty())
    }

    /**
     * Empty lines and pauses in Material's whole lyrics (15-dic review): on an empty line the line
     * just sung stays lit (it went dim, with nothing lit, and the view went to a blank row); in a
     * real pause nothing is lit and the line coming waits dim.
     */
    @Test fun emptyLinesAndPauses() {
        fun words(t: String, start: Long, end: Long): List<LyricCue> {
            val ws = Regex("\\S+").findAll(t).toList()
            val per = (end - start) / ws.size
            return ws.mapIndexed { k, m -> LyricCue(m.range.first, m.range.last + 1, start + k * per, start + (k + 1) * per) }
        }
        val l = Lyrics(
            listOf(
                LyricLine("City lights are fading out", 0L, words("City lights are fading out", 0, 2_800)),
                LyricLine("", 3_000L, emptyList()),
                LyricLine("But I still hear your voice", 3_600L, words("But I still hear your voice", 3_600, 6_400)),
                LyricLine("", 6_600L, emptyList()),
                LyricLine("Every road I take tonight", 16_000L, words("Every road I take tonight", 16_000, 18_800)),
            ),
            LyricsSync.WORD, "Prueba",
        )
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        position(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) { MaterialLyricsFull(s, from = { null }, onClosed = {}) }
        }
        // The song moving as it plays up to [ms] (3.8.15: the lines go by the words' clock, which moves
        // with the frames while playing; a player stuck at one place while «playing» is not real).
        fun at(ms: Long): Pair<Int, Int> {
            position(ms - 80 * 16)
            compose.mainClock.advanceTimeBy(16)
            for (k in 1..80) { position(ms - 80 * 16 + k * 16); compose.mainClock.advanceTimeBy(16) }
            compose.onRoot().captureToImage()
            return measure(0.08f, 0.6f)
        }
        val onEmpty = at(3_300)
        if (System.getProperty("shots") != null) shot("lyrics_linea_vacia")
        val inPause = at(10_000)
        if (System.getProperty("shots") != null) shot("lyrics_pausa")
        println("on an empty line (lit, dim) $onEmpty; in a pause $inPause")
        assertTrue("on an empty line the line sung stays lit: $onEmpty", onEmpty.first > 200)
        // (Since 17-dic the «•••» fill in the pause: a few hundred lit pixels, never a line's thousands.)
        assertTrue("in a pause no line is lit and the coming line waits: $inPause", inPause.first < onEmpty.first / 10 && inPause.second > 200)
    }

    /**
     * A real lyric (a lrc.red TTML on this machine, never in the repository: env KALENA_REAL_TTML,
     * with KALENA_REAL_FROM / KALENA_REAL_TO in ms), filmed in the card and the whole lyrics every
     * 160 ms of the song. Skipped without it.
     */
    @Test fun realLyricsCard() = realLyrics(full = false)
    @Test fun realLyricsFull() = realLyrics(full = true)

    private fun realLyrics(full: Boolean) {
        val path = System.getenv("KALENA_REAL_TTML")
        org.junit.Assume.assumeTrue(path != null)
        val l = com.rubengb.kalena.data.repository.OnlineLyrics.parseTtml(java.io.File(path!!).readText(), com.rubengb.kalena.data.repository.OnlineLyrics.LRC_RED)!!.cleaned()
        val from = System.getenv("KALENA_REAL_FROM")!!.toLong()
        val to = System.getenv("KALENA_REAL_TO")!!.toLong()
        val s = song("Real", "Harry Styles")
        playing(s)
        position(from - 600)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) {
                if (full) MaterialLyricsFull(s, from = { null }, onClosed = {})
                else Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 200.dp)) { MaterialLyricsCard(s, onOpen = {}) }
            }
        }
        val name = if (full) "real_letra" else "real_tarjeta"
        val step = System.getenv("KALENA_REAL_STEP")?.toLong() ?: 160L
        var k = 0
        var ms = from
        while (ms <= to) {
            position(ms)
            repeat(if (k == 0) 80 else (step / 16).toInt()) { compose.mainClock.advanceTimeBy(16) }
            compose.onRoot().captureToImage()
            if (System.getProperty("shots") != null) shot("%s_%03d".format(name, k))
            k++; ms += step
        }
    }

    /**
     * Two lines sung at once (Rubén, 17-dic, Apple Music's «Treat People With Kindness»): the held
     * line and the new one both lit and filling in the whole lyrics (3.8.6: the card goes to the new
     * line, as on any change of line, Rubén 18-dic); when the held
     * one ends only the new one stays. Frames every 160 ms of the song.
     */
    @Test fun twoLinesAtOnceCard() = twoLines(full = false)
    @Test fun twoLinesAtOnceFull() = twoLines(full = true)

    /**
     * Rubén, 17-dic, «Treat People With Kindness»: «Maybe…» goes on under «All together, now»,
     * which ends before «One more time» starts; «Maybe…» keeps filling (it was left half filled).
     */
    @Test fun heldPastAnEndedLineCard() = heldPastEnded(full = false)
    @Test fun heldPastAnEndedLineFull() = heldPastEnded(full = true)

    private fun heldPastEnded(full: Boolean) {
        fun words(t: String, start: Long, end: Long): List<LyricCue> {
            val ws = Regex("\\S+").findAll(t).toList()
            val per = (end - start) / ws.size
            return ws.mapIndexed { k, m -> LyricCue(m.range.first, m.range.last + 1, start + k * per, start + (k + 1) * per) }
        }
        val l = Lyrics(
            listOf(
                LyricLine("All we ever want is auto all of the time", 0L, words("All we ever want is auto all of the time", 0, 2_000)),
                LyricLine("Maybe we can find a place to feel good", 2_200L, words("Maybe we can find a place to feel good", 2_200, 9_000)),
                LyricLine("All together, now", 4_000L, words("All together, now", 4_000, 6_000)),
                LyricLine("One more time, oh, yeah", 7_000L, words("One more time, oh, yeah", 7_000, 9_800)),
                LyricLine("And we can treat people with kindness", 10_000L, words("And we can treat people with kindness", 10_000, 12_000)),
            ),
            LyricsSync.WORD, "Prueba",
        )
        val s = song("Treat People With Kindness", "Harry Styles")
        playing(s)
        position(3_000)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) {
                if (full) MaterialLyricsFull(s, from = { null }, onClosed = {})
                else Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 200.dp)) { MaterialLyricsCard(s, onOpen = {}) }
            }
        }
        val name = if (full) "sigue_letra" else "sigue_tarjeta"
        // KALENA_CARD_STEP (ms): smaller steps to film it as a video (3.8.6).
        val step = System.getenv("KALENA_CARD_STEP")?.toLong() ?: 200L
        var k = 0
        var ms = 3_000L
        while (ms <= 10_400L) {
            position(ms)
            repeat(if (k == 0) 80 else (step / 16).toInt().coerceAtLeast(1)) { compose.mainClock.advanceTimeBy(16) }
            compose.onRoot().captureToImage()
            if (System.getProperty("shots") != null) shot("%s_%03d".format(name, k))
            k++; ms += step
        }
    }

    private fun twoLines(full: Boolean) {
        fun words(t: String, start: Long, end: Long): List<LyricCue> {
            val ws = Regex("\\S+").findAll(t).toList()
            val per = (end - start) / ws.size
            return ws.mapIndexed { k, m -> LyricCue(m.range.first, m.range.last + 1, start + k * per, start + (k + 1) * per) }
        }
        // «kindness» held until 7,2 s while the choir's line starts at 5,0 s.
        val a = "Maybe we can find a place to feel good"
        val l = Lyrics(
            listOf(
                LyricLine("Treat people with kindness", 0L, words("Treat people with kindness", 0, 900)),
                LyricLine(a, 1_000L, words(a.dropLast(5), 1_000, 4_000) + LyricCue(a.length - 4, a.length, 4_000, 7_200)),
                LyricLine("And we can treat people with kindness", 5_000L, words("And we can treat people with kindness", 5_000, 8_400)),
                LyricLine("Treat people with kindness", 8_600L, words("Treat people with kindness", 8_600, 10_400)),
            ),
            LyricsSync.WORD, "Prueba",
        )
        val s = song("Treat People With Kindness", "Harry Styles")
        playing(s)
        position(3_000)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) {
                if (full) MaterialLyricsFull(s, from = { null }, onClosed = {})
                else Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 200.dp)) { MaterialLyricsCard(s, onOpen = {}) }
            }
        }
        val name = if (full) "dos_letra" else "dos_tarjeta"
        var k = 0
        var ms = 3_600L
        while (ms <= 9_200L) {
            position(ms)
            repeat(if (k == 0) 80 else 10) { compose.mainClock.advanceTimeBy(16) }
            compose.onRoot().captureToImage()
            if (System.getProperty("shots") != null) shot("%s_%02d".format(name, k))
            k++; ms += 160
        }
    }

    /**
     * Material's «•••» in an instrumental pause (Rubén, 17-dic): in the card and in the whole lyrics,
     * filling over the pause, gone when the next line is sung. Frames every 400 ms of the song.
     */
    @Test fun pauseDotsCard() = pauseDots(full = false)
    @Test fun pauseDotsFull() = pauseDots(full = true)

    private fun pauseDots(full: Boolean) {
        fun words(t: String, start: Long, end: Long): List<LyricCue> {
            val ws = Regex("\\S+").findAll(t).toList()
            val per = (end - start) / ws.size
            return ws.mapIndexed { k, m -> LyricCue(m.range.first, m.range.last + 1, start + k * per, start + (k + 1) * per) }
        }
        val l = Lyrics(
            listOf(
                LyricLine("City lights are fading out", 0L, words("City lights are fading out", 0, 2_800)),
                LyricLine("But I still hear your voice", 3_000L, words("But I still hear your voice", 3_000, 6_400)),
                LyricLine("", 6_600L, emptyList()),
                LyricLine("Every road I take tonight", 16_000L, words("Every road I take tonight", 16_000, 18_800)),
                LyricLine("Leads me back to you", 19_000L, words("Leads me back to you", 19_000, 21_000)),
            ),
            LyricsSync.WORD, "Prueba",
        )
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        position(5_000)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) {
                if (full) MaterialLyricsFull(s, from = { null }, onClosed = {})
                else Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 200.dp)) { MaterialLyricsCard(s, onOpen = {}) }
            }
        }
        val name = if (full) "pausa_letra" else "pausa_tarjeta"
        // Into the pause and out of it, frame by frame: nothing blinks, no line twice (review, 17-dic).
        if (!full) {
            val audit = com.rubengb.kalena.ui.FrameAudit(24)
            for ((tag, at) in listOf("entra" to 6_700L, "sale" to 16_050L)) {
                position(at - 300)
                repeat(40) { compose.mainClock.advanceTimeBy(16) }
                position(at)
                for (f in 0 until 36) {
                    compose.mainClock.advanceTimeBy(16)
                    compose.onRoot().captureToImage().asAndroidBitmap().let { audit.add(it); it.recycle() }
                    if (System.getProperty("shots") != null) shot("%s_%s_%02d".format(name, tag, f))
                }
            }
            val b = audit.blinks()
            assertTrue("card into / out of a pause: blinks $b", b.isEmpty())
            position(5_600)
            repeat(40) { compose.mainClock.advanceTimeBy(16) }
        }
        var k = 0
        var ms = 5_600L
        while (ms <= 17_200L) {
            position(ms)
            repeat(if (k == 0) 80 else 6) { compose.mainClock.advanceTimeBy(16) }
            compose.onRoot().captureToImage()
            if (System.getProperty("shots") != null) shot("%s_%02d".format(name, k))
            k++; ms += 400
        }
    }

    /**
     * Duets (3.6.95, Rubén, 15-dic): the second voice's lines on the right, as Apple Music, in
     * Material's whole lyrics and in Galaxy's. Real «Señorita» lines (Camila, then Shawn Mendes).
     */
    /** «Aspecto de la letra» (Jorge, 21-dic): Apple Music's and Spotify's, in Galaxy and Material. */
    @Test fun lookAppleGalaxy() = look(galaxy = true, spotify = false)
    @Test fun lookSpotifyGalaxy() = look(galaxy = true, spotify = true)
    @Test fun lookAppleMaterial() = look(galaxy = false, spotify = false)
    @Test fun lookSpotifyMaterial() = look(galaxy = false, spotify = true)

    private fun look(galaxy: Boolean, spotify: Boolean) {
        val texts = listOf("I'll be damned if I say it out loud", "It's closing in by the minute", "And we don't wanna admit it",
            "Can't get high on a love we burnt out", "Oh, we're far from where we started", "I can see it in your eyes",
            "All your pain, I wish I could take it all", "Take it, take it all away, my love", "Go easy while you can", "It's only getting harder")
        val l = Lyrics(texts.mapIndexed { i, t -> LyricLine(t, i * 3_000L, emptyList()) }, LyricsSync.LINE, "Prueba", edited = true)
        val s = song("Go Easy", "Dua Lipa")
        playing(s)
        position(15_500)
        kotlinx.coroutines.runBlocking {
            container.settings.update { it.copy(lyricsLook = if (spotify) com.rubengb.kalena.data.settings.LyricsLook.SPOTIFY else com.rubengb.kalena.data.settings.LyricsLook.APPLE) }
        }
        compose.mainClock.autoAdvance = false
        if (galaxy) setGalaxy {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) { com.rubengb.kalena.ui.player.LyricsPanel(s) }
        } else setMaterial(0xFFB0485C.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) { MaterialLyricsFull(s, from = { null }, onClosed = {}) }
        }
        repeat(120) { compose.mainClock.advanceTimeBy(16) }
        assertTrue(compose.onAllNodesWithText("I can see it in your eyes").fetchSemanticsNodes().isNotEmpty())
        if (System.getProperty("shots") != null) shot("letra_${if (spotify) "spotify" else "apple"}_${if (galaxy) "galaxy" else "material"}")
        // The setting back to its default, for the tests after this one.
        kotlinx.coroutines.runBlocking { container.settings.update { it.copy(lyricsLook = com.rubengb.kalena.data.settings.LyricsLook.APPLE) } }
    }

    @Test fun duetMaterial() = duet(galaxy = false)
    @Test fun duetGalaxy() = duet(galaxy = true)

    private fun duet(galaxy: Boolean) {
        fun words(t: String, start: Long, end: Long): List<LyricCue> {
            val ws = Regex("\\S+").findAll(t).toList()
            val per = (end - start) / ws.size
            return ws.mapIndexed { k, m -> LyricCue(m.range.first, m.range.last + 1, start + k * per, start + (k + 1) * per) }
        }
        val texts = listOf(
            Triple("I love it when you call me señorita", 0L, 1),
            Triple("I wish I could pretend I didn't need ya", 3_000L, 1),
            Triple("Land in Miami, the air was hot from summer rain", 6_000L, 2),
            Triple("Sweat dripping off me", 9_000L, 2),
            Triple("Before I even knew her name, la-la-la", 11_000L, 2),
            Triple("I love it when you call me señorita", 14_000L, 1),
        )
        val l = Lyrics(texts.map { (t, at, v) -> LyricLine(t, at, words(t, at, at + 2_600), voice = v) }, LyricsSync.WORD, "Prueba", edited = true) // edited: never replaced by the real ones from the internet
        val s = song("Señorita", "Shawn Mendes, Camila Cabello")
        playing(s)
        position(7_200)
        compose.mainClock.autoAdvance = false
        if (galaxy) setGalaxy {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) { com.rubengb.kalena.ui.player.LyricsPanel(s) }
        } else setMaterial(0xFFB0485C.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, l); 0 }
            Box(Modifier.fillMaxSize()) { MaterialLyricsFull(s, from = { null }, onClosed = {}) }
        }
        repeat(120) { compose.mainClock.advanceTimeBy(16) }
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        if (System.getProperty("shots") != null) shot(if (galaxy) "lyrics_duo_galaxy" else "lyrics_duo")
        // The lit line (Shawn's) is on the right: its lit pixels end near the right edge and start
        // well after the left one.
        var minX = bmp.width; var maxX = -1
        for (y in (bmp.height * 0.1f).toInt() until (bmp.height * 0.7f).toInt() step 2) for (x in 0 until bmp.width step 2) {
            val c = bmp.getPixel(x, y)
            if ((((c shr 16) and 0xFF) * 3 + ((c shr 8) and 0xFF) * 6 + (c and 0xFF)) / 10 > 225) { minX = minOf(minX, x); maxX = maxOf(maxX, x) }
        }
        println("duet lit from $minX to $maxX of ${bmp.width}")
        assertTrue("the second voice is on the right: $minX..$maxX of ${bmp.width}", maxX > bmp.width * 0.85f && minX > bmp.width * 0.08f) // main lines start at 6 %
    }

    /**
     * 3.8.15 (Rubén, 21-dic: «permite desplazarse manualmente sin que el desplazamiento automático
     * interfiera… reanuda el seguimiento automático de forma controlada»). The lyrics moved by hand
     * while the song goes on: they stay where the finger left them (before, every new line pulled
     * them back mid-read); 3 s after letting go they glide back to the line sung; a tap on a verse
     * brings them back at once.
     */
    @Test fun readingByHandIsNotFought() {
        val many = (0 until 18).map { "Verso número ${it + 1} de la canción" }
        val lyrics = Lyrics(many.mapIndexed { i, t -> LyricLine(t, i * lineMs, emptyList()) }, LyricsSync.LINE, "Prueba")
        val s = song("SUPERESTRELLA", "Aitana")
        playing(s)
        position(2 * lineMs + 500)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            val c = LocalAppContainer.current
            remember { inject(c.lyrics, s.id, lyrics); 0 }
            Box(Modifier.fillMaxSize()) { MaterialLyricsFull(s, from = { null }, onClosed = {}) }
        }
        var t = 2 * lineMs + 500
        fun frames(n: Int) = repeat(n) { t += 16; position(t); compose.mainClock.advanceTimeBy(16) }
        fun topOf(k: Int): Float? = compose.onAllNodesWithText(many[k], useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top
        val listTop = compose.onNodeWithTag("lyricsList", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        frames(80)
        // The finger drags the lyrics up by a third of the screen and lets go.
        compose.onNodeWithTag("lyricsList", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, -listTop.height / 30f)); advanceEventTime(16) }
            up()
        }
        frames(30)
        val left = topOf(6) ?: error("verse 7 on screen after the drag")
        // The song goes on over a new line for the next 2,4 s: the view does not move.
        val seen = ArrayList<Float>()
        val until = t + 2_400
        assertTrue("a new line comes while reading: $t", until > (t / lineMs + 1) * lineMs)
        while (t < until) { frames(1); topOf(6)?.let { seen += it } }
        assertTrue("the view stays where it was left while reading: ${seen.minOrNull()}..${seen.maxOrNull()} vs $left", seen.all { kotlin.math.abs(it - left) < 2f })
        // 3 s after letting go: back to the line sung (the 3rd), where a sung line sits.
        // (The 3 s end ~0,5 s after the reading; the glide back takes some 0,4 s more.)
        frames(30)
        val back = topOf(((t + 500) / lineMs).toInt())
        // Where the view keeps a line sung when it follows on its own (the next line, once it settles).
        fun followedTop(): Float { val n = ((t + 500) / lineMs + 1) * lineMs; while (t < n + 900) frames(1); return topOf(((t + 500) / lineMs).toInt())!! }
        val ref = followedTop()
        assertTrue("back to the line being sung: $back vs $ref", back != null && kotlin.math.abs(back - ref) < 24f)
        if (System.getProperty("shots") != null) shot("lyrics_by_hand_back")
        // Again by hand, then a tap on a verse: followed again at once (no 3 s wait).
        compose.onNodeWithTag("lyricsList", useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, -listTop.height / 30f)); advanceEventTime(16) }
            up()
        }
        frames(40) // the fling over (a tap during it only stops the list, as on the phone)
        // (No player service in the tests: the seek must not try to reach one.)
        com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("future").apply { isAccessible = true }
            .set(container.player, com.google.common.util.concurrent.SettableFuture.create<androidx.media3.session.MediaController>())
        val visible = many.indices.first { topOf(it)?.let { y -> y > listTop.top + 40 && y < listTop.bottom - 80 } == true }
        compose.onAllNodesWithText(many[visible], useUnmergedTree = true)[0].performClick()
        frames(35)
        val after = topOf(((t + 500) / lineMs).toInt())
        assertTrue("a tap brings the view back to the line in about a second: $after vs $ref", after != null && kotlin.math.abs(after - ref) < 24f)
    }
}
