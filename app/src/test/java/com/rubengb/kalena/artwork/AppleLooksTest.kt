package com.rubengb.kalena.artwork

import androidx.compose.ui.graphics.Color
import com.rubengb.kalena.data.artwork.AppleArt
import com.rubengb.kalena.data.artwork.AppleLooks
import com.rubengb.kalena.domain.model.LyricCue
import com.rubengb.kalena.domain.model.LyricLine
import com.rubengb.kalena.domain.model.Lyrics
import com.rubengb.kalena.domain.model.LyricsSync
import com.rubengb.kalena.ui.artist.keyTone
import com.rubengb.kalena.ui.artist.pageTone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.17.0: artist and album pages as Apple Music, and background vocals in the karaoke. */
class AppleLooksTest {

    private val json = Json { ignoreUnknownKeys = true }

    /** An Apple Music artist page, made up and cut down to what Kalena reads. */
    private val artistPage = """
        <html><head><script type="application/json" id="serialized-server-data">
        {"data":[{"data":{"sections":[
          {"itemKind":"trackLockup","items":[]},
          {"itemKind":"artistDetailHeader","items":[{
            "keyColor":"bbe4ff",
            "artwork":{"dictionary":{"url":"https://example.com/a/{w}x{h}{c}.{f}","width":2400,"height":2400,"bgColor":"1a2b3c","textColor1":"ffffff"},"cropStyle":"cc"},
            "artistLogo":{"dictionary":{"url":"https://example.com/logo/{w}x{h}{c}.{f}","width":3200,"height":800}},
            "wideArtwork":{"dictionary":{"url":"https://example.com/w/{w}x{h}{c}.{f}","width":4320,"height":1080}}
          }]}
        ]}}]}
        </script></head><body></body></html>
    """.trimIndent()

    @Test
    fun readsTheArtistHeaderFromThePage() {
        val header = AppleLooks.headerFrom(artistPage, "artistDetailHeader", json)
        assertNotNull(header)
        assertEquals(JsonPrimitive("bbe4ff"), header!!["keyColor"])
        with(AppleLooks) {
            val photo = header.art("artwork")!!
            assertEquals("1a2b3c", photo.bgColor)
            assertEquals("ffffff", photo.textColor)
            assertEquals("cc", photo.crop)
            val logo = header.art("artistLogo")!!
            assertEquals("bb", logo.crop)
            assertNull(header.art("colorBackdropArtwork"))
        }
        assertNull(AppleLooks.headerFrom(artistPage, "containerDetailHeaderLockup", json))
        assertNull(AppleLooks.headerFrom("<html>nothing</html>", "artistDetailHeader", json))
    }

    @Test
    fun readsTheWideMovingPicture() {
        val header = json.parseToJsonElement(
            """{"wideVideoArtwork":{"dictionary":{
                "motionArtistFullscreen16x9":{"previewFrame":{"url":"https://example.com/f/{w}x{h}{c}.{f}","width":3840,"height":2160,"bgColor":"c9b79f"},"video":"https://example.com/full.m3u8"},
                "motionArtistWide16x9":{"previewFrame":{"url":"https://example.com/p/{w}x{h}{c}.{f}","width":3840,"height":2160,"bgColor":"c9b79f"},"video":"https://example.com/wide.m3u8"}}},
               "videoArtwork":{"dictionary":{"motionArtistSquare1x1":{"previewFrame":{"url":"https://example.com/s.png","width":10,"height":10},"video":"http://example.com/plain.m3u8"}}}}""",
        ) as kotlinx.serialization.json.JsonObject
        with(AppleLooks) {
            // The header's own (wide) first, else the full-screen one.
            val wide = header.video("wideVideoArtwork", "motionArtistWide16x9", "motionArtistFullscreen16x9")!!
            assertEquals("https://example.com/wide.m3u8", wide.url)
            assertEquals(3840, wide.preview.width)
            assertEquals("c9b79f", wide.preview.bgColor)
            assertEquals("https://example.com/full.m3u8", header.video("wideVideoArtwork", "motionArtistFullscreen16x9")!!.url)
            // Only a secure address; none at all when the artist has no moving picture.
            assertNull(header.video("videoArtwork", "motionArtistSquare1x1"))
            assertNull(header.video("missing", "motionArtistWide16x9"))
        }
    }

    @Test
    fun picturesKeepTheirShapeAndNeverGrow() {
        val logo = AppleArt("https://example.com/{w}x{h}{c}.{f}", width = 3200, height = 800)
        assertEquals("https://example.com/1600x400bb.png", logo.url(1600, png = true))
        assertEquals("https://example.com/3200x800bb.jpg", logo.url(5000))
    }

    @Test
    fun namesMatchWithoutAccentsOrCase() {
        assertTrue(AppleLooks.same("ADÉLA", "Adela"))
        assertTrue(AppleLooks.same("Beyoncé", "beyonce"))
        assertFalse(AppleLooks.same("Adele", "Adele & Friends"))
        assertTrue(AppleLooks.same("Adele & Friends", "Adele", loose = true))
        // Short names never by containment: «21» is not «1».
        assertFalse(AppleLooks.same("21", "1", loose = true))
        assertFalse(AppleLooks.same(null, "Adele"))
    }

    @Test
    fun pageColourIsDarkWithTheSameHue() {
        val page = pageTone(Color(0xFFBBE4FF))
        val luminance = 0.2126f * page.red + 0.7152f * page.green + 0.0722f * page.blue
        assertTrue("dark enough for white text", luminance < 0.35f)
        assertTrue("not near-black", luminance > 0.15f)
        assertTrue("still blue", page.blue > page.red)
    }

    @Test
    fun buttonsOnlyWithABrightEnoughColour() {
        assertNotNull(keyTone("bbe4ff"))
        assertNull(keyTone("101010"))
        assertNull(keyTone(null))
    }

    @Test
    fun backgroundVocalsHaveTheirOwnWords() {
        val back = LyricLine(
            "(every day)", 5_600,
            listOf(LyricCue(0, 7, 5_600, 6_000), LyricCue(7, 11, 6_000, null)),
        )
        val lyrics = Lyrics(
            listOf(
                LyricLine("Every day", 4_000, listOf(LyricCue(0, 6, 4_000, 4_400), LyricCue(6, 9, 4_500, 5_300)), background = back),
                LyricLine("Next", 8_000, listOf(LyricCue(0, 4, 8_000, 8_500))),
            ),
            LyricsSync.WORD, "Apple",
        )
        val words = lyrics.backgroundWords(0)
        assertEquals(2, words.size)
        assertEquals(5_600L, words[0].startMs)
        assertEquals(6_000L, words[0].endMs)
        assertEquals(11, words[1].endChar)
        assertEquals(6_600L, words[1].endMs)
        assertTrue(lyrics.backgroundWords(1).isEmpty())
    }
}
