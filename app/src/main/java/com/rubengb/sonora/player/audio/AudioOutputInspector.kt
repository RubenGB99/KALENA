package com.rubengb.sonora.player.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import androidx.media3.common.Format
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import com.rubengb.sonora.domain.model.DeliveryMethod
import com.rubengb.sonora.domain.model.FileAudioInfo

/**
 * Collects *verified* information about the audio path from three independent sources:
 * ExoPlayer (stream format and decoder), the AudioTrack configuration (what is handed to
 * Android) and AudioManager (output device and, on Android 14+, the USB bit-perfect mixer).
 * It also drives the optional bit-perfect mode for USB DACs.
 */
class AudioOutputInspector(
    context: Context,
    private val shared: PlayerSharedState,
) : AnalyticsListener {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Called whenever the output device changes (for headset-reconnect handling). */
    var onDevicesChanged: ((added: List<AudioDeviceInfo>) -> Unit)? = null

    var bitPerfectRequested: Boolean = false
        set(value) {
            field = value
            refreshBitPerfect()
        }

    /** Set by the service: true when normalisation/EQ/crossfade/transcoding modify samples. */
    var processingActive: Boolean = false
        set(value) {
            field = value
            refreshBitPerfect()
        }

    var currentFile: FileAudioInfo? = null
        set(value) {
            field = value
            refreshBitPerfect()
        }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            updateDevice()
            onDevicesChanged?.invoke(addedDevices.toList())
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            updateDevice()
        }
    }

    fun start() {
        audioManager.registerAudioDeviceCallback(deviceCallback, mainHandler)
        updateDevice()
    }

    fun stop() {
        audioManager.unregisterAudioDeviceCallback(deviceCallback)
        clearBitPerfect()
    }

    // ---------------------------------------------------------------- ExoPlayer analytics

    override fun onAudioInputFormatChanged(
        eventTime: AnalyticsListener.EventTime,
        format: Format,
        decoderReuseEvaluation: DecoderReuseEvaluation?,
    ) {
        shared.updateDiagnostics { d ->
            d.copy(
                stream = StreamFormatInfo(
                    mimeType = format.sampleMimeType,
                    codecs = format.codecs,
                    sampleRate = format.sampleRate.takeIf { it > 0 },
                    channels = format.channelCount.takeIf { it > 0 },
                    bitrate = (if (format.averageBitrate > 0) format.averageBitrate else format.bitrate).takeIf { it > 0 },
                    decoderName = d.stream?.decoderName,
                )
            )
        }
    }

    override fun onAudioDecoderInitialized(
        eventTime: AnalyticsListener.EventTime,
        decoderName: String,
        initializedTimestampMs: Long,
        initializationDurationMs: Long,
    ) {
        shared.updateDiagnostics { d ->
            d.copy(stream = (d.stream ?: StreamFormatInfo(null, null, null, null, null, null)).copy(decoderName = decoderName))
        }
    }

    override fun onAudioTrackInitialized(eventTime: AnalyticsListener.EventTime, audioTrackConfig: AudioSink.AudioTrackConfig) {
        shared.updateDiagnostics {
            it.copy(
                output = OutputTrackInfo(
                    encoding = audioTrackConfig.encoding,
                    sampleRate = audioTrackConfig.sampleRate,
                    channelMask = audioTrackConfig.channelConfig,
                    offload = audioTrackConfig.offload,
                )
            )
        }
        refreshBitPerfect()
    }

    // ---------------------------------------------------------------- Output device

    private fun mediaAttributes(): android.media.AudioAttributes = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private fun currentDevice(): Pair<AudioDeviceInfo?, Boolean> {
        if (Build.VERSION.SDK_INT >= 33) {
            val routed = try {
                audioManager.getAudioDevicesForAttributes(mediaAttributes()).firstOrNull()
            } catch (_: Throwable) {
                null
            }
            if (routed != null) return routed to true
        }
        // Older Android: infer from connected outputs using Android's default media routing priority.
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val priority = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_HDMI,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        )
        for (type in priority) outputs.firstOrNull { it.type == type }?.let { return it to false }
        return null to false
    }

    private fun kindOf(device: AudioDeviceInfo): OutputKind = when (device.type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> OutputKind.SPEAKER
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG -> OutputKind.WIRED
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> OutputKind.BLUETOOTH
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> OutputKind.USB
        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> OutputKind.HDMI
        else -> if (Build.VERSION.SDK_INT >= 31 && (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET || device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) {
            OutputKind.BLUETOOTH
        } else OutputKind.OTHER
    }

    private fun updateDevice() {
        val (device, certain) = currentDevice()
        shared.updateDiagnostics {
            it.copy(device = device?.let { d -> OutputDevice(kindOf(d), d.productName?.toString()?.takeIf { n -> n.isNotBlank() }, certain) })
        }
        refreshBitPerfect()
    }

    // ---------------------------------------------------------------- Bit-perfect (Android 14+, USB)

    private fun refreshBitPerfect() {
        if (!bitPerfectRequested) {
            clearBitPerfect()
            shared.updateDiagnostics { it.copy(bitPerfect = BitPerfectStatus.NOT_REQUESTED, mixerFormat = null) }
            return
        }
        if (Build.VERSION.SDK_INT < 34) {
            shared.updateDiagnostics { it.copy(bitPerfect = BitPerfectStatus.UNSUPPORTED_ANDROID) }
            return
        }
        refreshBitPerfectV34()
    }

    @RequiresApi(34)
    private fun refreshBitPerfectV34() {
        val (device, _) = currentDevice()
        if (device == null || kindOf(device) != OutputKind.USB) {
            shared.updateDiagnostics { it.copy(bitPerfect = BitPerfectStatus.NOT_USB, mixerFormat = null) }
            return
        }
        if (processingActive) {
            clearBitPerfect()
            shared.updateDiagnostics { it.copy(bitPerfect = BitPerfectStatus.PROCESSING_ACTIVE, mixerFormat = null) }
            return
        }
        val attributes = mediaAttributes()
        val candidates = try {
            audioManager.getSupportedMixerAttributes(device)
                .filter { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT }
        } catch (_: Throwable) {
            emptyList()
        }
        if (candidates.isEmpty()) {
            shared.updateDiagnostics { it.copy(bitPerfect = BitPerfectStatus.DAC_UNSUPPORTED, mixerFormat = null) }
            return
        }
        val output = shared.diagnostics.value.output
        val wantedRate = output?.sampleRate ?: currentFile?.sampleRate
        val match = candidates.firstOrNull { c ->
            c.format.sampleRate == wantedRate && (output == null || c.format.encoding == output.encoding)
        } ?: candidates.firstOrNull { it.format.sampleRate == wantedRate }
        if (match == null) {
            clearBitPerfect()
            shared.updateDiagnostics { it.copy(bitPerfect = BitPerfectStatus.NO_MATCHING_FORMAT, mixerFormat = null) }
            return
        }
        val applied = try {
            audioManager.setPreferredMixerAttributes(attributes, device, match)
        } catch (_: Throwable) {
            false
        }
        if (applied) lastBitPerfectDevice = device
        val preferred = try {
            audioManager.getPreferredMixerAttributes(attributes, device)
        } catch (_: Throwable) {
            null
        }
        val verified = applied && preferred != null &&
            preferred.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT &&
            output != null && preferred.format.sampleRate == output.sampleRate && preferred.format.encoding == output.encoding &&
            currentFile?.sampleRate.let { it == null || it == output.sampleRate }
        val mixerLabel = preferred?.let {
            "${OutputTrackInfo(it.format.encoding, it.format.sampleRate, it.format.channelMask, false).encodingLabel} · ${it.format.sampleRate} Hz"
        }
        shared.updateDiagnostics {
            it.copy(bitPerfect = if (verified) BitPerfectStatus.ACTIVE else BitPerfectStatus.REQUESTED, mixerFormat = mixerLabel)
        }
    }

    private var lastBitPerfectDevice: AudioDeviceInfo? = null

    private fun clearBitPerfect() {
        if (Build.VERSION.SDK_INT < 34) return
        val (device, _) = currentDevice()
        val target = device ?: lastBitPerfectDevice ?: return
        try {
            audioManager.clearPreferredMixerAttributes(mediaAttributes(), target)
        } catch (_: Throwable) {
        }
    }

    fun onDeliveryChanged(method: DeliveryMethod?) {
        // Transcoded streams are decoded AAC: never the original samples.
        if (method == DeliveryMethod.TRANSCODED && bitPerfectRequested) {
            shared.updateDiagnostics { it.copy(bitPerfect = BitPerfectStatus.PROCESSING_ACTIVE) }
        }
    }
}
