package com.rubengb.kalena.domain

import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.domain.model.StreamDelivery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The player's quality tag (Rubén, 15-oct: «Hi-Res AUDIO 24 Bit / 44.1 kHz»). */
class QualityTagTest {
    private fun file(codec: String, depth: Int?, rate: Int?, bitrate: Int? = null, spatial: SpatialFormat = SpatialFormat.NONE) =
        FileAudioInfo(codec, "flac", null, bitrate, depth, rate, 2, "stereo", spatial, null)

    @Test
    fun aFileWithTwoSoundsShowsTheOnePlaying() {
        // Jorge's Housewife (8-dic): 360 Reality Audio first, Dolby Atmos too; his tablet plays Atmos.
        val both = FileAudioInfo("mpegh_3d_audio", "mp4", null, 1_603_000, null, 48_000, 6, null, SpatialFormat.REALITY_360, null, audioStreams = 2)
        assertEquals(AudioQualityFormatter.DOLBY_ATMOS, AudioQualityFormatter.tagText(FileAudioInfo.asPlayed(both, "audio/eac3-joc"), null))
        assertEquals(AudioQualityFormatter.REALITY_360, AudioQualityFormatter.tagText(FileAudioInfo.asPlayed(both, "audio/mhm1"), null))
        assertEquals(AudioQualityFormatter.REALITY_360, AudioQualityFormatter.tagText(FileAudioInfo.asPlayed(both, null), null))
        // One sound only: what Jellyfin says, whatever is left from the song before.
        val flac = file("flac", 16, 44_100)
        assertEquals(flac, FileAudioInfo.asPlayed(flac, "audio/eac3-joc"))
    }

    @Test
    fun reality360IsItsNameAndNeverHiRes() {
        // Jorge, 8-dic: Jellyfin says «mpegh_3d_audio» for a 360 Reality Audio song and marks nothing.
        assertTrue(FileAudioInfo.isMpegH("mpegh_3d_audio"))
        assertTrue(FileAudioInfo.isMpegH("MHA1"))
        assertTrue(!FileAudioInfo.isMpegH("aac"))
        val f = file("mpegh_3d_audio", null, 48_000, 1_603_000, SpatialFormat.REALITY_360)
        assertEquals(AudioQualityFormatter.REALITY_360, AudioQualityFormatter.tagText(f, null))
        assertEquals(AudioQualityFormatter.REALITY_360, AudioQualityFormatter.compactLabel(f, null))
        assertEquals("MPEG-H 3D Audio", AudioQualityFormatter.codecName("mpegh_3d_audio"))
        assertTrue(!AudioQualityFormatter.tagIsHiRes(f, null))
    }

    @Test
    fun hiResFlacIsTheLogoAndItsResolution() {
        val f = file("flac", 24, 44_100)
        assertEquals("24 Bit / 44.1 kHz", AudioQualityFormatter.tagText(f, null))
        assertTrue(AudioQualityFormatter.tagIsHiRes(f, null))
    }

    @Test
    fun cdQualityHasItsResolutionButNoLogo() {
        val f = file("flac", 16, 44_100)
        assertEquals("16 Bit / 44.1 kHz", AudioQualityFormatter.tagText(f, null))
        assertFalse(AudioQualityFormatter.tagIsHiRes(f, null))
    }

    @Test
    fun lossyAndTranscodedAreShort() {
        assertEquals("AAC", AudioQualityFormatter.tagText(file("aac", null, 44_100, 256_000), null))
        assertEquals("AAC", AudioQualityFormatter.tagChip(file("aac", null, 44_100, 256_000), null))
        assertEquals("MP3", AudioQualityFormatter.tagChip(file("mp3", null, 44_100, 320_000), null))
        assertEquals(null, AudioQualityFormatter.tagChip(file("flac", 16, 44_100), null))
        val hiRes = file("flac", 24, 96_000)
        val transcoded = StreamDelivery(DeliveryMethod.TRANSCODED, 320_000)
        assertEquals("AAC · 320 kbps", AudioQualityFormatter.tagText(hiRes, transcoded))
        assertFalse(AudioQualityFormatter.tagIsHiRes(hiRes, transcoded))
    }

    @Test
    fun atmosStaysItsLogo() {
        val f = file("eac3", null, 48_000, spatial = SpatialFormat.DOLBY_ATMOS)
        assertEquals(AudioQualityFormatter.DOLBY_ATMOS, AudioQualityFormatter.tagText(f, null))
    }

    @Test
    fun galaxyMenuLineNamesTheFormatOnce() {
        // 22-oct, G8: «FLAC · 16 Bit / 44.1 kHz» in the header of the player's menu.
        assertEquals("FLAC · 16 Bit / 44.1 kHz", AudioQualityFormatter.menuLine(file("flac", 16, 44_100), null))
        assertEquals("MP3", AudioQualityFormatter.menuLine(file("mp3", null, 44_100, 320_000), null))
        val transcoded = StreamDelivery(DeliveryMethod.TRANSCODED, 320_000)
        assertEquals("AAC · 320 kbps", AudioQualityFormatter.menuLine(file("flac", 24, 96_000), transcoded))
    }
}
