package com.rubengb.kalena.domain

import com.rubengb.kalena.data.jellyfin.JellyfinJson
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.settings.StreamQuality
import com.rubengb.kalena.domain.model.AudioQualityFormatter
import com.rubengb.kalena.domain.model.DeliveryMethod
import com.rubengb.kalena.domain.model.FileAudioInfo
import com.rubengb.kalena.domain.model.SpatialFormat
import com.rubengb.kalena.domain.model.StreamDelivery
import com.rubengb.kalena.player.StreamDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioQualityTest {
    private fun file(
        codec: String?,
        bitDepth: Int? = null,
        sampleRate: Int? = null,
        bitrate: Int? = null,
        channels: Int? = 2,
        spatial: SpatialFormat = SpatialFormat.NONE,
        container: String? = null,
    ) = FileAudioInfo(codec, container, null, bitrate, bitDepth, sampleRate, channels, null, spatial, null)

    @Test
    fun hiResFlac() {
        assertEquals("FLAC • 24-bit/96 kHz • Hi-Res", AudioQualityFormatter.compactLabel(file("flac", 24, 96_000), null))
    }

    @Test
    fun cdQualityFlacIsLosslessNotHiRes() {
        assertEquals("FLAC • 16-bit/44.1 kHz • Lossless", AudioQualityFormatter.compactLabel(file("flac", 16, 44_100), null))
    }

    @Test
    fun unknownBitDepthNeverClaimsHiRes() {
        val info = file("flac", null, 44_100)
        assertFalse(AudioQualityFormatter.isHiRes(info))
        assertEquals("FLAC • 44.1 kHz • Lossless", AudioQualityFormatter.compactLabel(info, null))
    }

    @Test
    fun lossyShowsBitrateOnly() {
        assertEquals("AAC • 256 kbps", AudioQualityFormatter.compactLabel(file("aac", bitrate = 256_000), null))
        assertEquals("MP3", AudioQualityFormatter.compactLabel(file("mp3"), null))
    }

    @Test
    fun atmosOnlyWhenJellyfinDetectsIt() {
        assertEquals("Dolby Atmos", AudioQualityFormatter.compactLabel(file("eac3", channels = 6, spatial = SpatialFormat.DOLBY_ATMOS), null))
        // Multichannel is NOT Atmos
        val multichannel = AudioQualityFormatter.compactLabel(file("flac", 24, 48_000, channels = 6), null)!!
        assertFalse(multichannel.contains("Atmos"))
    }

    @Test
    fun transcodedStreamIsLabelledAsSuch() {
        val label = AudioQualityFormatter.compactLabel(file("flac", 24, 96_000), StreamDelivery(DeliveryMethod.TRANSCODED, 256_000))
        assertEquals("AAC • 256 kbps • Transcodificado", label)
    }

    @Test
    fun unknownCodecShowsNothing() {
        assertNull(AudioQualityFormatter.compactLabel(file(null), null))
        assertNull(AudioQualityFormatter.compactLabel(null, null))
    }

    @Test
    fun wavIsLossless() {
        assertEquals(true, AudioQualityFormatter.isLossless("pcm_s24le"))
        assertEquals("WAV", AudioQualityFormatter.codecName("pcm_s16le", "wav"))
    }

    @Test
    fun parsesJellyfinMediaStreams() {
        val json = """
            {"Id":"1","Name":"Song","MediaSources":[{"Id":"1","Container":"flac","Size":123,
             "MediaStreams":[{"Type":"Audio","Codec":"flac","BitDepth":24,"SampleRate":192000,"Channels":2,
             "BitRate":4608000,"AudioSpatialFormat":"None"},{"Type":"EmbeddedImage","Codec":"mjpeg"}]}]}
        """.trimIndent()
        val dto = JellyfinJson.instance.decodeFromString(BaseItemDto.serializer(), json)
        val info = FileAudioInfo.from(dto)!!
        assertEquals(24, info.bitDepth)
        assertEquals(192_000, info.sampleRate)
        assertTrue(AudioQualityFormatter.isHiRes(info))
    }

    @Test
    fun streamDecision() {
        val flac = file("flac", 16, 44_100, bitrate = 900_000)
        val mp3 = file("mp3", bitrate = 192_000)
        val mp3High = file("mp3", bitrate = 320_000)
        assertEquals(DeliveryMethod.ORIGINAL, StreamDecision.decide(StreamQuality.ORIGINAL, flac, false).first)
        assertEquals(DeliveryMethod.TRANSCODED, StreamDecision.decide(StreamQuality.AAC_256, flac, false).first)
        assertEquals(DeliveryMethod.ORIGINAL, StreamDecision.decide(StreamQuality.AAC_256, mp3, false).first)
        assertEquals(DeliveryMethod.TRANSCODED, StreamDecision.decide(StreamQuality.AAC_128, mp3High, false).first)
        assertEquals(DeliveryMethod.TRANSCODED, StreamDecision.decide(StreamQuality.ORIGINAL, flac, true).first)
        assertEquals(DeliveryMethod.TRANSCODED, StreamDecision.decide(StreamQuality.AAC_256, null, false).first)
    }

    @Test
    fun plainWords() {
        val hiRes = file("flac", 24, 96_000)
        val original = StreamDelivery(DeliveryMethod.ORIGINAL)
        assertEquals("Estás escuchando el archivo original en alta resolución, sin pérdida de calidad.", AudioQualityFormatter.plainSummary(hiRes, original))
        assertEquals("La canción está sin pérdida de calidad.", AudioQualityFormatter.plainSummary(file("flac", 16, 44_100), null))
        assertEquals(
            "Estás escuchando una versión comprimida de la canción (320 kbps), no el archivo original.",
            AudioQualityFormatter.plainSummary(hiRes, StreamDelivery(DeliveryMethod.TRANSCODED, 320_000)),
        )
        val atmos = file("eac3", bitrate = 768_000, channels = 6, spatial = SpatialFormat.DOLBY_ATMOS)
        assertEquals("Estás escuchando el archivo original en Dolby Atmos.", AudioQualityFormatter.plainSummary(atmos, original))
        assertEquals("FLAC, sin pérdida", AudioQualityFormatter.plainFormat(hiRes))
        assertEquals("Dolby Digital Plus, comprimido", AudioQualityFormatter.plainFormat(atmos))
        assertEquals("24 bits · 96 kHz (alta resolución)", AudioQualityFormatter.plainResolution(hiRes))
        assertEquals("768 kbps", AudioQualityFormatter.plainResolution(atmos))
        assertEquals("Dolby Atmos", AudioQualityFormatter.plainSound(atmos))
        assertEquals("Estéreo", AudioQualityFormatter.plainSound(hiRes))
        assertEquals("5.1 envolvente", AudioQualityFormatter.plainSound(file("ac3", channels = 6)))
        assertNull(AudioQualityFormatter.plainSummary(null, null))
    }
}
