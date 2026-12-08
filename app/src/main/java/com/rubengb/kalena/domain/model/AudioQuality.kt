package com.rubengb.kalena.domain.model

import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import java.util.Locale

/** REALITY_360: Sony's 360 Reality Audio, an MPEG-H 3D Audio file (Jorge, 8-dic: Jellyfin marks
 * nothing, its codec says «mpegh_3d_audio»). */
enum class SpatialFormat { NONE, DOLBY_ATMOS, DTS_X, REALITY_360 }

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
    /** How many sounds the file brings (Jorge's Housewife: two, 360 Reality Audio and Dolby Atmos). */
    val audioStreams: Int = 1,
) {
    companion object {
        fun from(item: BaseItemDto): FileAudioInfo? {
            val source = item.mediaSources?.firstOrNull()
            val streams = source?.mediaStreams ?: item.mediaStreams ?: return null
            val audios = streams.filter { it.type.equals("Audio", ignoreCase = true) }
            val audio = audios.firstOrNull() ?: return null
            val spatial = when (audio.audioSpatialFormat) {
                "DolbyAtmos" -> SpatialFormat.DOLBY_ATMOS
                "DTSX" -> SpatialFormat.DTS_X
                else -> if (isMpegH(audio.codec)) SpatialFormat.REALITY_360 else SpatialFormat.NONE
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
                audioStreams = audios.size,
            )
        }

        /**
         * As heard: a file with several sounds (Jorge's Housewife brings 360 Reality Audio first and
         * Dolby Atmos too; his tablet cannot decode the first, so it plays the second) shows the one
         * the player chose ([mime], its track's type). Unknown or plain: as Jellyfin describes it.
         */
        fun asPlayed(file: FileAudioInfo?, mime: String?): FileAudioInfo? {
            file ?: return null
            // One sound only: it is what plays (and a mime left from the song before is ignored).
            if (file.audioStreams < 2) return file
            val m = mime?.lowercase(Locale.ROOT) ?: return file
            return when {
                m == "audio/eac3-joc" && file.spatial != SpatialFormat.DOLBY_ATMOS -> file.copy(codec = "eac3", spatial = SpatialFormat.DOLBY_ATMOS, bitDepth = null, bitrate = null, channels = null, channelLayout = null)
                (m == "audio/mhm1" || m == "audio/mha1") && file.spatial != SpatialFormat.REALITY_360 -> file.copy(codec = "mpegh_3d_audio", spatial = SpatialFormat.REALITY_360, bitDepth = null, bitrate = null, channels = null, channelLayout = null)
                // Another sound than the 360 / Atmos Jellyfin saw first: Kalena does not know its details.
                file.spatial == SpatialFormat.REALITY_360 && !m.startsWith("audio/mh") -> file.copy(codec = m.removePrefix("audio/"), spatial = SpatialFormat.NONE, bitDepth = null, bitrate = null, channels = null, channelLayout = null)
                else -> file
            }
        }

        /** MPEG-H 3D Audio, what 360 Reality Audio comes in (ffprobe's «mpegh_3d_audio», or the MP4 tags). */
        fun isMpegH(codec: String?): Boolean {
            val c = codec?.lowercase(Locale.ROOT) ?: return false
            return c.startsWith("mpegh") || c == "mha1" || c == "mhm1"
        }
    }
}

enum class DeliveryMethod { ORIGINAL, TRANSCODED }

/** What the app requested from Jellyfin for the current song. */
data class StreamDelivery(val method: DeliveryMethod, val transcodeBitrate: Int? = null, val reason: String? = null)

object AudioQualityFormatter {

    /** The compact label of a Dolby Atmos song ([com.rubengb.kalena.ui.components.QualityTag] draws the logo). */
    const val DOLBY_ATMOS = "Dolby Atmos"

    /** 360 Reality Audio is shown as its rings and its name, like Atmos (Jorge, 8-dic). */
    const val REALITY_360 = "360 Reality Audio"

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
            FileAudioInfo.isMpegH(c) -> "MPEG-H 3D Audio"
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
        if (file.spatial == SpatialFormat.REALITY_360) return REALITY_360
        if (file.spatial == SpatialFormat.DTS_X) return "DTS:X • $name"
        return when (isLossless(file.codec)) {
            true -> listOfNotNull(name, resolution(file), if (isHiRes(file)) "Hi-Res" else "Lossless").joinToString(" • ")
            false -> listOfNotNull(name, file.bitrate?.let(::formatBitrate)).joinToString(" • ")
            null -> name
        }
    }

    /**
     * What the player's quality tag says (Rubén, 15-oct, after another player's «Hi-Res AUDIO
     * 24 Bit / 44.1 kHz»): for a lossless file its resolution ("24 Bit / 44.1 kHz"), with the Hi-Res
     * Audio logo beside it when it is Hi-Res ([tagIsHiRes]); for the rest, as [compactLabel] but
     * shorter (no "Lossless", "Transcodificado"…). Dolby Atmos is its logo ([DOLBY_ATMOS]).
     */
    /**
     * The quality as one small line for Galaxy's player menu (Jorge's note of 22-oct, G8): the
     * format and then the tag («FLAC · 16 Bit / 44.1 kHz»), without repeating the format.
     */
    fun menuLine(file: FileAudioInfo?, delivery: StreamDelivery?): String? {
        val tag = tagText(file, delivery) ?: return null
        if (delivery?.method == DeliveryMethod.TRANSCODED) return tag
        val name = file?.let { codecName(it.codec, it.container) } ?: return tag
        return if (tag.startsWith(name)) tag else "$name · $tag"
    }

    fun tagText(file: FileAudioInfo?, delivery: StreamDelivery?): String? {
        if (delivery?.method == DeliveryMethod.TRANSCODED) {
            return listOfNotNull("AAC", delivery.transcodeBitrate?.let(::formatBitrate)).joinToString(" · ")
        }
        file ?: return null
        if (file.spatial == SpatialFormat.DOLBY_ATMOS) return DOLBY_ATMOS
        if (file.spatial == SpatialFormat.REALITY_360) return REALITY_360
        val name = codecName(file.codec, file.container) ?: return null
        if (file.spatial == SpatialFormat.DTS_X) return "DTS:X"
        return when (isLossless(file.codec)) {
            true -> {
                val depth = file.bitDepth
                val rate = file.sampleRate?.let(::formatSampleRate)
                when {
                    depth != null && rate != null -> "$depth Bit / $rate"
                    rate != null -> "$name · $rate"
                    else -> name
                }
            }
            // Just the format, as in Rubén's picture of 15-oct («MP3»); the bitrate is in the details.
            false -> name
            null -> name
        }
    }

    /**
     * What goes in the small square at the start of the tag for a file that is neither Hi-Res nor
     * Dolby Atmos: null for a lossless one (it shows a disc), or the format in a few letters.
     */
    fun tagChip(file: FileAudioInfo?, delivery: StreamDelivery?): String? {
        if (delivery?.method == DeliveryMethod.TRANSCODED) return "AAC"
        file ?: return null
        if (isLossless(file.codec) == true) return null
        return when (val c = file.codec?.lowercase(Locale.ROOT)) {
            null -> null
            "vorbis" -> "OGG"
            "eac3" -> "DD+"
            "ac3" -> "DD"
            "wmav2" -> "WMA"
            else -> c.uppercase(Locale.ROOT).take(4)
        }
    }

    /** Whether the tag carries the Hi-Res Audio logo (only for what is really played, untouched). */
    fun tagIsHiRes(file: FileAudioInfo?, delivery: StreamDelivery?): Boolean =
        delivery?.method != DeliveryMethod.TRANSCODED && file != null && file.spatial == SpatialFormat.NONE && isHiRes(file)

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
