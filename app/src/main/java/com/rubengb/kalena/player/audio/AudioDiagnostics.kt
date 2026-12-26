package com.rubengb.kalena.player.audio

import android.media.AudioFormat
import com.rubengb.kalena.domain.model.StreamDelivery
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What ExoPlayer actually received and decoded (source: the player itself). */
data class StreamFormatInfo(
    val mimeType: String?,
    val codecs: String?,
    val sampleRate: Int?,
    val channels: Int?,
    val bitrate: Int?,
    val decoderName: String?,
)

/** What was handed to Android's audio system (source: AudioTrack configuration). */
data class OutputTrackInfo(
    val encoding: Int,
    val sampleRate: Int,
    val channelMask: Int,
    val offload: Boolean,
) {
    val encodingLabel: String
        get() = when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> "PCM 16-bit"
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> "PCM 24-bit"
            AudioFormat.ENCODING_PCM_32BIT -> "PCM 32-bit"
            AudioFormat.ENCODING_PCM_FLOAT -> "PCM float 32-bit"
            AudioFormat.ENCODING_PCM_8BIT -> "PCM 8-bit"
            AudioFormat.ENCODING_E_AC3 -> "E-AC-3 (passthrough)"
            AudioFormat.ENCODING_E_AC3_JOC -> "E-AC-3 JOC / Atmos (passthrough)"
            AudioFormat.ENCODING_AC3 -> "AC-3 (passthrough)"
            AudioFormat.ENCODING_DOLBY_TRUEHD -> "Dolby TrueHD (passthrough)"
            else -> "Codificación $encoding"
        }

    val channelCount: Int get() = Integer.bitCount(channelMask)
}

enum class OutputKind(val label: String) {
    SPEAKER("Altavoz del dispositivo"),
    WIRED("Auriculares con cable"),
    BLUETOOTH("Bluetooth"),
    USB("USB (DAC / auriculares USB)"),
    HDMI("HDMI"),
    CAST("Dispositivo remoto"),
    OTHER("Otra salida"),
}

data class OutputDevice(val kind: OutputKind, val name: String?, val certain: Boolean)

enum class BitPerfectStatus(val label: String, val explanation: String) {
    NOT_REQUESTED(
        "No activado",
        "Android mezcla y puede remuestrear el audio (normalmente a 48 kHz) antes de enviarlo a la salida.",
    ),
    UNSUPPORTED_ANDROID(
        "No disponible en esta versión de Android",
        "La salida bit-perfect requiere Android 14 o superior y un DAC USB compatible.",
    ),
    NOT_USB(
        "No disponible con esta salida",
        "Solo es posible con DAC/auriculares USB. Por Bluetooth el audio siempre se recodifica (SBC, AAC, LDAC…); por el altavoz o jack interno Android siempre lo procesa.",
    ),
    DAC_UNSUPPORTED(
        "Tu DAC no ofrece modo bit-perfect",
        "Android no reporta ningún modo bit-perfect para este dispositivo USB.",
    ),
    NO_MATCHING_FORMAT(
        "Sin formato compatible",
        "El DAC no ofrece un modo bit-perfect con la frecuencia y formato de esta pista.",
    ),
    PROCESSING_ACTIVE(
        "Desactivado por procesamiento",
        "Normalización, ecualizador, crossfade, transcodificación o un volumen de la app distinto del 100 % modifican las muestras.",
    ),
    REQUESTED(
        "Solicitado, sin confirmar",
        "Se ha pedido a Android el modo bit-perfect pero el formato de salida no coincide exactamente o aún no se ha podido comprobar.",
    ),
    ACTIVE(
        "Bit-perfect verificado",
        "Android confirma el modo bit-perfect para este DAC y el formato de salida coincide con el del mezclador. Ojo: el volumen debe controlarse en el DAC.",
    ),
}

data class AudioDiagnostics(
    val delivery: StreamDelivery? = null,
    val stream: StreamFormatInfo? = null,
    val output: OutputTrackInfo? = null,
    val device: OutputDevice? = null,
    val bitPerfect: BitPerfectStatus = BitPerfectStatus.NOT_REQUESTED,
    val mixerFormat: String? = null,
    val normalizationDb: Float? = null,
    val equalizerActive: Boolean = false,
    val crossfadeActive: Boolean = false,
    val floatOutput: Boolean = false,
) {
    val activeProcessing: List<String>
        get() = buildList {
            normalizationDb?.let { add("Normalización (${String.format(java.util.Locale.US, "%+.1f", it)} dB)") }
            if (equalizerActive) add("Ecualizador")
            if (crossfadeActive) add("Crossfade")
        }
}

data class EqualizerBand(val centerHz: Int, val minLevel: Int, val maxLevel: Int)

@kotlinx.serialization.Serializable
data class EqualizerCapabilities(
    val bandCenters: List<Int>,
    val minLevel: Int,
    val maxLevel: Int,
    val presets: List<String>,
)

/** Messages from the playback service that the UI should show (snackbars). */
data class PlaybackNotice(val message: String)

/**
 * In-process state shared between the playback service and the UI (same process, so no IPC):
 * technical audio diagnostics, equalizer capabilities and user-facing notices.
 */
class PlayerSharedState {
    private val _diagnostics = MutableStateFlow(AudioDiagnostics())
    val diagnostics: StateFlow<AudioDiagnostics> = _diagnostics.asStateFlow()

    private val _equalizer = MutableStateFlow<EqualizerCapabilities?>(null)
    val equalizer: StateFlow<EqualizerCapabilities?> = _equalizer.asStateFlow()

    private val _notices = MutableSharedFlow<PlaybackNotice>(extraBufferCapacity = 8)
    val notices: SharedFlow<PlaybackNotice> = _notices

    fun updateDiagnostics(transform: (AudioDiagnostics) -> AudioDiagnostics) = _diagnostics.update(transform)

    fun setEqualizer(caps: EqualizerCapabilities?) {
        _equalizer.value = caps
    }

    /** A radio station was cut off and is being tried again by itself (Radio's page: «Conectando…», 3.16.0). */
    private val _radioReconnecting = MutableStateFlow(false)
    val radioReconnecting: StateFlow<Boolean> = _radioReconnecting.asStateFlow()

    fun setRadioReconnecting(value: Boolean) {
        _radioReconnecting.value = value
    }

    fun notify(message: String) {
        _notices.tryEmit(PlaybackNotice(message))
    }

    /** Output chosen in the device picker (AudioDeviceInfo id), null = automatic. */
    private val _preferredOutput = MutableStateFlow<Int?>(null)
    val preferredOutput: StateFlow<Int?> = _preferredOutput.asStateFlow()

    fun setPreferredOutput(id: Int?) {
        _preferredOutput.value = id
    }
}
