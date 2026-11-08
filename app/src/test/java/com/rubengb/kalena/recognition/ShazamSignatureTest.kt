package com.rubengb.kalena.recognition

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.recognition.Fft
import com.rubengb.kalena.data.recognition.ProviderResult
import com.rubengb.kalena.data.recognition.ShazamResponseParser
import com.rubengb.kalena.data.recognition.ShazamSignatureGenerator
import com.rubengb.kalena.data.recognition.resampleTo16k
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class ShazamSignatureTest {

    @Test
    fun fftOfAnImpulseIsFlat() {
        val re = DoubleArray(16).also { it[0] = 1.0 }
        val im = DoubleArray(16)
        Fft.transform(re, im)
        re.forEach { assertEquals(1.0, it, 1e-9) }
        im.forEach { assertEquals(0.0, it, 1e-9) }
    }

    @Test
    fun fftFindsATone() {
        val n = 2048
        val re = DoubleArray(n) { sin(2 * PI * 100 * it / n) }
        val im = DoubleArray(n)
        Fft.transform(re, im)
        val mags = (0..n / 2).map { re[it] * re[it] + im[it] * im[it] }
        assertEquals(100, mags.indexOf(mags.max()))
    }

    @Test
    fun resamplingKeepsLengthAndTone() {
        val from = 44_100
        val pcm = ShortArray(from) { (8000 * sin(2 * PI * 440 * it / from)).toInt().toShort() }
        val out = resampleTo16k(pcm, from)
        assertTrue(abs(out.size - 16_000) <= 1)
        assertTrue(out.drop(100).maxOf { it.toInt() } in 6000..9000)
    }

    @Test
    fun aMelodyGivesAWellFormedSignature() {
        // Notes changing every quarter of a second, as music does: peaks in several bands.
        val rate = 16_000
        val notes = listOf(330.0, 440.0, 660.0, 880.0, 1320.0, 2000.0, 2600.0, 3300.0, 4100.0, 520.0)
        val pcm = ShortArray(rate * 8) { i ->
            val f = notes[(i / (rate / 4)) % notes.size]
            // Plucked: each note loud at its start and fading, so it has one loudest moment.
            val t = (i % (rate / 4)).toDouble() / rate
            val env = kotlin.math.exp(-t * 8)
            (env * (9000 * sin(2 * PI * f * i / rate) + 4000 * sin(2 * PI * f * 1.5 * i / rate))).toInt().toShort()
        }
        val gen = ShazamSignatureGenerator().apply { feed(pcm) }
        assertTrue("peaks: ${gen.peakCount}", gen.peakCount > 5)
        assertEquals(8000L, gen.sampleMs)
        val sig = gen.encode()
        val b = ByteBuffer.wrap(sig).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0xcafe2580.toInt(), b.getInt(0))
        assertEquals(0x94119c00.toInt(), b.getInt(12))
        assertEquals(sig.size - 48, b.getInt(8))
        assertEquals(3 shl 27, b.getInt(28))
        assertEquals(0x40000000, b.getInt(48))
        val crc = CRC32().apply { update(sig, 8, sig.size - 8) }.value.toInt()
        assertEquals(crc, b.getInt(4))
    }

    @Test
    fun readsAShazamMatch() {
        val body = """
            {"matches":[{"id":"1"}],"track":{"key":"123","title":"Hips Don't Lie","subtitle":"Shakira",
             "images":{"coverart":"https://is1-ssl.mzstatic.com/a/400x400cc.jpg","coverarthq":"https://is1-ssl.mzstatic.com/a/400x400cc.jpg"},
             "isrc":"USSM10603618",
             "sections":[{"type":"SONG","metadata":[{"title":"Álbum","text":"Oral Fixation"},{"title":"Sello","text":"Epic"},{"title":"Publicado","text":"2005"}]}],
             "hub":{"actions":[{"type":"uri","uri":"https://audio-ssl.itunes.apple.com/p.m4a"}],
                    "options":[{"actions":[{"type":"applemusicopen","uri":"https://music.apple.com/es/album/x"}]}]}}}
        """.trimIndent()
        val r = ShazamResponseParser.parse(JellyfinJson.instance, body)
        assertTrue(r is ProviderResult.Match)
        val s = (r as ProviderResult.Match).song
        assertEquals("Hips Don't Lie", s.title)
        assertEquals("Shakira", s.artist)
        assertEquals("Oral Fixation", s.album)
        assertEquals("Epic", s.label)
        assertEquals("2005", s.releaseDate)
        assertEquals("https://audio-ssl.itunes.apple.com/p.m4a", s.previewUrl)
        assertEquals("https://music.apple.com/es/album/x", s.appleMusicUrl)
    }

    @Test
    fun noTrackIsNoMatch() {
        assertTrue(ShazamResponseParser.parse(JellyfinJson.instance, """{"matches":[],"tagid":"x"}""") is ProviderResult.NoMatch)
    }
}
