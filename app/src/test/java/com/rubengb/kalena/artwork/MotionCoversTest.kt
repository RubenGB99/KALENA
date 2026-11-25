package com.rubengb.kalena.artwork

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import com.rubengb.kalena.data.artwork.AnimatedCovers
import com.rubengb.kalena.data.artwork.AnimatedWebp
import com.rubengb.kalena.data.artwork.MotionCovers
import com.rubengb.kalena.data.artwork.MotionFrames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/**
 * 3.6.0, «Portadas animadas de Apple Music» in Jellyfin (Jorge, 24-nov): the animated WebP made by
 * hand from still ones, the version of Apple's video taken, and which albums are looked at again.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34])
class MotionCoversTest {

    private fun still(color: Int, side: Int): ByteArray {
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        b.eraseColor(color)
        b.setHasAlpha(false)
        val out = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.WEBP_LOSSY, 80, out)
        return out.toByteArray()
    }

    private fun u32(b: ByteArray, at: Int) =
        (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)

    private fun u24(b: ByteArray, at: Int) = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or ((b[at + 2].toInt() and 0xFF) shl 16)

    @Test fun anAnimatedWebpKalenaSeesAsAnimated() {
        val side = 64
        val webp = AnimatedWebp(side, side)
        val colors = listOf(Color.RED, Color.GREEN, Color.BLUE)
        val durations = AnimatedWebp.durations(colors.size, 24)
        colors.forEachIndexed { i, c -> webp.add(still(c, side), durations[i]) }
        val file = webp.finish()
        // RIFF size is the rest of the file.
        assertEquals(file.size - 8, u32(file, 4))
        assertTrue("animated, as Kalena reads covers", AnimatedCovers.isAnimated(file.copyOf(32)))
        assertEquals(side to side, AnimatedCovers.sizeOf(file.copyOf(32)))
        // Walk the chunks: VP8X, ANIM, then one ANMF per picture, each with its picture data.
        var at = 12
        val names = ArrayList<String>()
        while (at + 8 <= file.size) {
            val name = String(file, at, 4, Charsets.US_ASCII)
            val length = u32(file, at + 4)
            names += name
            if (name == "ANMF") {
                assertEquals(side - 1, u24(file, at + 8 + 6))
                assertEquals(side - 1, u24(file, at + 8 + 9))
                val inner = String(file, at + 8 + 16, 4, Charsets.US_ASCII)
                assertTrue("picture data inside: $inner", inner == "VP8 " || inner == "VP8L" || inner == "ALPH")
            }
            at += 8 + length + (length and 1)
        }
        assertEquals(file.size, at)
        assertEquals(listOf("VP8X", "ANIM", "ANMF", "ANMF", "ANMF"), names)
        // The ANIM chunk: loops forever.
        assertEquals(0, (file[30 + 8 + 4].toInt() and 0xFF) or ((file[30 + 8 + 5].toInt() and 0xFF) shl 8))
        // The first picture is still readable as a picture by Android (its first frame).
        val decoded = android.graphics.BitmapFactory.decodeByteArray(file, 0, file.size)
        if (decoded != null) assertEquals(side, decoded.width)
    }

    @Test fun picturesLastWholeMillisecondsThatAddUp() {
        val d = AnimatedWebp.durations(24 * 8, 24)
        assertEquals(8000, d.sum())
        assertTrue(d.all { it == 41 || it == 42 })
    }

    @Test fun onlyThePictureDataOfAStillWebp() {
        val s = still(Color.MAGENTA, 32)
        val chunks = AnimatedWebp.pictureChunks(s)
        assertTrue(String(chunks, 0, 4, Charsets.US_ASCII) in setOf("VP8 ", "VP8L"))
        // Only the picture: not the VP8X header nor the colour profile Android may write (Robolectric
        // writes one: 632 bytes in all, 70 of picture).
        assertTrue(chunks.size <= s.size - 12)
        val length = (chunks[4].toInt() and 0xFF) or ((chunks[5].toInt() and 0xFF) shl 8) or ((chunks[6].toInt() and 0xFF) shl 16)
        assertEquals(8 + length + (length and 1), chunks.size)
    }

    @Test fun theVersionOfApplesVideoTaken() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=9000000,CODECS="hvc1.2.4.L123.B0",RESOLUTION=2048x2048,VIDEO-RANGE=PQ
            hdr/2048.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,CODECS="hvc1.1.6.L120.90",RESOLUTION=1080x1080,VIDEO-RANGE=SDR
            hevc/1080.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4000000,CODECS="avc1.640028",RESOLUTION=1080x1080,VIDEO-RANGE=SDR
            avc/1080.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2500000,CODECS="avc1.64001f",RESOLUTION=828x828,FRAME-RATE=30.000
            avc/828.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=900000,CODECS="avc1.64001e",RESOLUTION=480x480
            https://other.example/avc/480.m3u8
        """.trimIndent()
        val v = MotionFrames.variants(master, "https://mvod.example/x/y/master.m3u8")
        assertEquals(5, v.size)
        assertTrue(v[0].hdr)
        assertEquals("https://mvod.example/x/y/avc/828.m3u8", MotionFrames.pick(v, 800)?.url)
        assertEquals("https://mvod.example/x/y/avc/1080.m3u8", MotionFrames.pick(v, 1000)?.url)
        assertEquals("https://mvod.example/x/y/avc/1080.m3u8", MotionFrames.pick(v, 4000)?.url)
        assertEquals("https://other.example/avc/480.m3u8", MotionFrames.pick(v, 400)?.url)
    }

    @Test fun whichAlbumsAreLookedAtAgain() {
        val now = 100L * 24 * 60 * 60 * 1000
        fun done(r: MotionCovers.Result, daysAgo: Int, tag: String? = "t1", v: Int? = MotionCovers.VERSION) = MotionCovers.Done(r.name, now - daysAgo * 24L * 60 * 60 * 1000, tag, v)
        val retry = { d: MotionCovers.Done -> MotionCovers.shouldRetry(d, "t1", now) }
        assertFalse(retry(done(MotionCovers.Result.MADE, 400)))
        assertFalse("made: not again even with another cover", retry(done(MotionCovers.Result.MADE, 1, tag = "t0")))
        assertFalse(retry(done(MotionCovers.Result.OTHER_PICTURE, 400)))
        assertTrue("its cover changed since: looked at again", retry(done(MotionCovers.Result.OTHER_PICTURE, 1, tag = "t0")))
        assertFalse(retry(done(MotionCovers.Result.ALREADY_ANIMATED, 400)))
        assertFalse(retry(done(MotionCovers.Result.TOO_SHORT, 400)))
        assertFalse(retry(done(MotionCovers.Result.NO_VIDEO, 10)))
        assertTrue(retry(done(MotionCovers.Result.NO_VIDEO, 40)))
        assertTrue(retry(done(MotionCovers.Result.FAILED, 0)))
        // 3.6.1: what 3.6.0 made (800 px, with a jump) is made again once; what did not fit its 5 MB, tried again.
        assertTrue(retry(done(MotionCovers.Result.MADE, 1, v = null)))
        assertTrue(MotionCovers.madeBefore(done(MotionCovers.Result.MADE, 1, v = null)))
        assertFalse(MotionCovers.madeBefore(done(MotionCovers.Result.MADE, 1)))
        assertFalse(MotionCovers.madeBefore(null))
        assertTrue(retry(done(MotionCovers.Result.TOO_BIG, 1, v = null)))
        assertFalse(retry(done(MotionCovers.Result.TOO_BIG, 1)))
        assertTrue(MotionCovers.isSquare(1000, 1000))
        assertFalse(MotionCovers.isSquare(1000, 1333))
    }

    // ---- 3.6.1: the loop with no jump (Jorge, 25-nov, El Mal Querer «Kalena vs Original»).

    /** A picture of a moment of a movement: a dot going round, [period] pictures a turn. */
    private fun moment(i: Int, period: Int, side: Int): Bitmap {
        val b = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.rgb(40, 60, 90))
        val c = android.graphics.Canvas(b)
        val a = 2 * Math.PI * i / period
        val paint = android.graphics.Paint().apply { color = Color.rgb(230, 200, 80); isAntiAlias = true }
        c.drawCircle((side / 2 + side * 0.3 * Math.cos(a)).toFloat(), (side / 2 + side * 0.3 * Math.sin(a)).toFloat(), side * 0.12f, paint)
        return b
    }

    private fun signs(count: Int, period: Int) = (0 until count).map { i ->
        val b = moment(i, period, 96)
        MotionCovers.signature(b).also { b.recycle() }
    }

    @Test fun aShortVideoIsTakenWholeAsApplesLoop() {
        val (n, k) = MotionCovers.loopCut(signs(200, 200), 24)
        assertEquals(200, n)
        assertEquals(0, k)
    }

    @Test fun aLongVideoIsCutWhereItMeetsItsBeginning() {
        // It turns once every 7.5 s (180 pictures): cut there, at the same moment as the start.
        val all = signs(MotionCovers.FPS * MotionCovers.MAX_LOOP_SECONDS + MotionCovers.BLEND, 180)
        val (n, k) = MotionCovers.loopCut(all, 24)
        assertEquals(180, n)
        assertEquals(MotionCovers.BLEND, k)
        // A movement that never comes back (one turn in 40 s): cut within 6–10 s, faded (where exactly
        // depends on the dot's edges once it no longer overlaps where it started).
        val (n2, k2) = MotionCovers.loopCut(signs(all.size, 960), 24)
        assertTrue("cut at $n2", n2 in 6 * 24..10 * 24)
        assertEquals(MotionCovers.BLEND, k2)
    }

    private fun video(period: Int): suspend (String, Int, Int, Int, suspend (Int, Bitmap) -> Boolean) -> Int = { _, side, _, most, each ->
        var given = 0
        for (i in 0 until most) {
            val b = moment(i, period, side)
            val go = each(i, b)
            b.recycle()
            given = i + 1
            if (!go) break
        }
        given
    }

    /** The [index]th picture of an animated WebP, read as a still one. */
    private fun picture(file: ByteArray, index: Int): Bitmap {
        var at = 12
        var n = 0
        while (at + 8 <= file.size) {
            val name = String(file, at, 4, Charsets.US_ASCII)
            val length = u32(file, at + 4)
            if (name == "ANMF" && n++ == index) {
                val data = file.copyOfRange(at + 8 + 16, at + 8 + length)
                val out = ByteArrayOutputStream()
                out.write("RIFF".toByteArray()); val size = 4 + data.size
                out.write(byteArrayOf(size.toByte(), (size shr 8).toByte(), (size shr 16).toByte(), (size shr 24).toByte()))
                out.write("WEBP".toByteArray()); out.write(data)
                val bytes = out.toByteArray()
                return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)!!
            }
            at += 8 + length + (length and 1)
        }
        error("no picture $index")
    }

    private fun far(a: Bitmap, b: Bitmap): Long {
        val x = MotionCovers.signature(a)
        val y = MotionCovers.signature(b)
        return x.indices.sumOf { kotlin.math.abs((x[it] shr 8 and 0xFF) - (y[it] shr 8 and 0xFF)).toLong() }
    }

    @Test fun theLoopStartsFadedFromAfterTheCut() = kotlinx.coroutines.runBlocking {
        // A movement that never comes back: cut at 6 s (144), and the first picture is mostly the
        // 145th of the video (what follows the last one), not the video's first.
        val made = MotionCovers.encodeCover("video", video(960))
        assertEquals(MotionCovers.Result.MADE, made.result)
        val file = made.file!!
        val first = picture(file, 0)
        val last = picture(file, 143)
        val side = MotionCovers.SIDE
        val after = moment(144, 960, side)
        val start = moment(0, 960, side)
        assertTrue("first like what follows the last", far(first, after) < far(first, start))
        // And the 13th, past the fade, is the video's own 13th.
        assertTrue(far(picture(file, 12), moment(12, 960, side)) < far(picture(file, 12), moment(156, 960, side)))
        assertTrue(far(last, moment(143, 960, side)) < far(last, start))
        // Kalena's own file, known as such to be made again by a later version; another is not.
        assertEquals(true, MotionCovers.madeByKalena(file.copyOf(MotionCovers.HEAD_BYTES)))
        val other = file.copyOf(MotionCovers.HEAD_BYTES).also { it[38] = 0xFF.toByte() } // White background (libwebp's).
        assertEquals(false, MotionCovers.madeByKalena(other))
        assertEquals(null, MotionCovers.madeByKalena(null))
    }

    @Test fun theCoverIsMadeAsALoopOfTheVideo() = kotlinx.coroutines.runBlocking {
        val made = MotionCovers.encodeCover("video", video(180))
        assertEquals(MotionCovers.Result.MADE, made.result)
        val file = made.file!!
        assertTrue(file.size <= MotionCovers.MAX_BYTES)
        assertEquals(MotionCovers.SIDE to MotionCovers.SIDE, AnimatedCovers.sizeOf(file.copyOf(32)))
        // 180 pictures (7.5 s): the turn, so the end meets the start.
        var at = 12
        var frames = 0
        var ms = 0
        while (at + 8 <= file.size) {
            val name = String(file, at, 4, Charsets.US_ASCII)
            val length = u32(file, at + 4)
            if (name == "ANMF") {
                frames++
                ms += u24(file, at + 8 + 12)
            }
            at += 8 + length + (length and 1)
        }
        assertEquals(180, frames)
        assertEquals(7500, ms)
        // The «Miniatura»: the video's very first picture, as a JPEG.
        val first = android.graphics.BitmapFactory.decodeByteArray(made.first!!, 0, made.first!!.size)
        assertEquals(MotionCovers.SIDE, first.width)
    }
}
