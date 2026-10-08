package com.rubengb.kalena.domain.model

import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import java.util.Locale

enum class SpatialFormat { NONE, DOLBY_ATMOS, DTS_X }

/**
 * Technical properties of the *file* as analysed by Jellyfin (ffprobe) — source:
 * `MediaSources[0].MediaStreams[type=Audio]`. Null means "not reported", never "zero".
 */
data class FileAudioInfo(
    val codec: String?,
    val container: String?,
    val profile: String?,
    val bitrate: Int?,
    val bitDepth: Int?,
    val sampleRate: Int?,
    val channels: Int?,
    val channelLayout: String?,
    val spatial: SpatialFormat,
    val sizeBytes: Long?,
) {
    companion object {
        fun from(item: BaseItemDto): FileAudioInfo? {
            val source = item.mediaSources?.firstOrNull()
            val streams = source?.mediaStreams ?: item.mediaStreams ?: return null
            val audio = streams.firstOrNull { it.type.equals("Audio", ignoreCase = true) } ?: return null
            val spatial = when (audio.audioSpatialFormat) {
                "DolbyAtmos" -> SpatialFormat.DOLBY_ATMOS
                "DTSX" -> SpatialFormat.DTS_X
                else -> SpatialFormat.NONE
            }
            return FileAudioInfo(
                codec = audio.codec?.lowercase(Locale.ROOT),
                container = (source?.container ?: item.container)?.lowercase(Locale.ROOT),
                profile = audio.profile,
                bitrate = audio.bitRate ?: source?.bitrate,
                bitDepth = audio.bitDepth?.takeIf { it > 0 },
                sampleRate = audio.sampleRate?.takeIf { it > 0 },
                channels = audio.channels?.takeIf { it > 0 },
                channelLayout = audio.channelLayout,
                spatial = spatial,
                sizeBytes = source?.size,
            )
        }
    }
}

enum class DeliveryMethod { ORIGINAL, TRANSCODED }

/** What the app requested from Jellyfin for the current song. */
data class StreamDelivery(val method: DeliveryMethod, val transcodeBitrate: Int? = null, val reason: String? = null)

object AudioQualityFormatter {

    /** The compact label of a Dolby Atmos song ([com.rubengb.kalena.ui.components.QualityBadge] draws the logo). */
    const val DOLBY_ATMOS = "Dolby Atmos"

    private val losslessCodecs = setOf("flac", "alac", "wavpack", "ape", "tta", "truehd", "mlp")
    private val lossyCodecs = setOf("mp3", "aac", "opus", "vorbis", "ac3", "eac3", "dts", "mp2", "wmav2", "wma")

    fun codecName(codec: String?, container: String? = null): String? {
        val c = codec?.lowercase(Locale.ROOT) ?: return null
        return when {
            c == "flac" -> "FLAC"
            c == "alac" -> "ALAC"
            c.startsWith("pcm_") -> when (container) {
                "wav" -> "WAV"
                "aiff", "aif" -> "AIFF"
                else -> "PCM"
            }
            c.startsWith("dsd_") -> "DSD"
            c == "wavpack" -> "WavPack"
            c == "ape" -> "Monkey's Audio"
            c == "mp3" -> "MP3"
            c == "aac" -> "AAC"
            c == "opus" -> "Opus"
            c == "vorbis" -> "Vorbis"
            c == "eac3" -> "Dolby Digital Plus"
            c == "ac3" -> "Dolby Digital"
            c == "truehd" -> "Dolby TrueHD"
            c == "dts" -> "DTS"
            else -> c.uppercase(Locale.ROOT)
        }
    }

    /** true/false when the codec is known to be lossless/lossy, null when we cannot tell. */
    fun isLossless(codec: String?): Boolean? {
        val c = codec?.lowercase(Locale.ROOT) ?: return null
        return when {
            c in losslessCodecs || c.startsWith("pcm_") || c.startsWith("dsd_") -> true
            c in lossyCodecs -> false
            else -> null
        }
    }

    /**
     * Hi-Res only when the codec is lossless AND the reported resolution exceeds CD quality
     * (≥ 24-bit or > 48 kHz). Unknown bit depth/sample rate never produce a Hi-Res claim.
     */
    fun isHiRes(info: FileAudioInfo): Boolean {
        if (isLossless(info.codec) != true) return false
        val depth = info.bitDepth
        val rate = info.sampleRate
        return (depth != null && depth >= 24) || (rate != null && rate > 48_000)
    }

    fun formatSampleRate(hz: Int): String {
        val khz = hz / 1000.0
        return if (hz % 1000 == 0) "${hz / 1000} kHz" else String.format(Locale.US, "%.1f kHz", khz)
    }

    fun formatBitrate(bps: Int): String = "${(bps + 500) / 1000} kbps"

    fun resolution(info: FileAudioInfo): String? {
        val depth = info.bitDepth
        val rate = info.sampleRate
        return when {
            depth != null && rate != null -> "$depth-bit/${formatSampleRate(rate)}"
            rate != null -> formatSampleRate(rate)
            depth != null -> "$depth-bit"
            else -> null
        }
    }

    /**
     * Compact indicator shown under the progress bar. Reflects what is actually being played:
     * the original file when streamed untouched, or the transcode otherwise.
     */
    fun compactLabel(file: FileAudioInfo?, delivery: StreamDelivery?): String? {
        if (delivery?.method == DeliveryMethod.TRANSCODED) {
            val bitrate = delivery.transcodeBitrate
            return listOfNotNull("AAC", bitrate?.let(::formatBitrate), "Transcodificado").joinToString(" • ")
        }
        file ?: return null
        val name = codecName(file.codec, file.container) ?: return null
        // Atmos is shown as its logo alone: the codec (Dolby Digital Plus…) is in the details.
        if (file.spatial == SpatialFormat.DOLBY_ATMOS) return DOLBY_ATMOS
        if (file.spatial == SpatialFormat.DTS_X) return "DTS:X • $name"
        return when (isLossless(file.codec)) {
            true -> listOfNotNull(name, resolution(file), if (isHiRes(file)) "Hi-Res" else "Lossless").joinToString(" • ")
            false -> listOfNotNull(name, file.bitrate?.let(::formatBitrate)).joinToString(" • ")
            null -> name
        }
    }

    // ---------------------------------------------------- In plain words (the quality panel)

    /** One sentence saying what is being heard, for people who are not audio experts. */
    fun plainSummary(file: FileAudioInfo?, delivery: StreamDelivery?): String? {
        if (delivery?.method == DeliveryMethod.TRANSCODED) {
            val kbps = delivery.transcodeBitrate?.let { " (${formatBitrate(it)})" }.orEmpty()
            return "Estás escuchando una versión comprimida de la canción$kbps, no el archivo original."
        }
        file ?: return null
        val quality = when {
            file.spatial == SpatialFormat.DOLBY_ATMOS -> "en Dolby Atmos"
            file.spatial == SpatialFormat.DTS_X -> "en DTS:X"
            isHiRes(file) -> "en alta resolución, sin pérdida de calidad"
            isLossless(file.codec) == true -> "sin pérdida de calidad"
            isLossless(file.codec) == false -> "en un formato comprimido"
            else -> null
        }
        val start = if (delivery?.method == DeliveryMethod.ORIGINAL) "Estás escuchando el archivo original" else "La canción está"
        return when {
            quality != null -> "$start $quality."
            delivery?.method == DeliveryMethod.ORIGINAL -> "$start, sin cambios."
            else -> null
        }
    }

    /** «FLAC, sin pérdida», «AAC, comprimido»… */
    fun plainFormat(file: FileAudioInfo): String? {
        val name = codecName(file.codec, file.container) ?: return null
        return when (isLossless(file.codec)) {
            true -> "$name, sin pérdida"
            false -> "$name, comprimido"
            null -> name
        }
    }

    /** «24 bits · 96 kHz (alta resolución)» for lossless files, «256 kbps» for compressed ones. */
    fun plainResolution(file: FileAudioInfo): String? = when (isLossless(file.codec)) {
        false -> file.bitrate?.let(::formatBitrate)
        else -> {
            val parts = listOfNotNull(file.bitDepth?.let { "$it bits" }, file.sampleRate?.let(::formatSampleRate))
            if (parts.isEmpty()) null else parts.joinToString(" · ") + if (isHiRes(file)) " (alta resolución)" else ""
        }
    }

    /** «Estéreo», «5.1 envolvente», «Dolby Atmos»… */
    fun plainSound(file: FileAudioInfo): String? = when (file.spatial) {
        SpatialFormat.DOLBY_ATMOS -> "Dolby Atmos"
        SpatialFormat.DTS_X -> "DTS:X"
        SpatialFormat.NONE -> when (val c = file.channels) {
            null -> null
            1 -> "Mono"
            2 -> "Estéreo"
            else -> (channelsLabel(c, null) ?: "$c canales") + " envolvente"
        }
    }

    fun channelsLabel(channels: Int?, layout: String?): String? {
        channels ?: return null
        val base = when (channels) {
            1 -> "Mono"
            2 -> "Estéreo"
            6 -> "5.1"
            8 -> "7.1"
            else -> "$channels canales"
        }
        return if (!layout.isNullOrBlank() && channels > 2) "$base ($layout)" else base
    }
}
