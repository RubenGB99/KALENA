package com.rubengb.kalena.player.audio

import android.media.audiofx.Equalizer
import com.rubengb.kalena.data.settings.AppSettings

/**
 * Android's system equalizer (`android.media.audiofx.Equalizer`) attached to the player's audio
 * session. Bands, level range and presets are whatever the device reports — nothing is
 * simulated. If the device offers no equalizer the feature is reported as unavailable.
 * Any active EQ means the output is not bit-perfect.
 */
class EqualizerController(private val shared: PlayerSharedState) {

    private var equalizer: Equalizer? = null
    private var sessionId: Int = 0
    var isActive: Boolean = false
        private set

    fun attach(audioSessionId: Int, settings: AppSettings) {
        if (audioSessionId == sessionId && equalizer != null) {
            apply(settings)
            return
        }
        release()
        sessionId = audioSessionId
        if (audioSessionId == 0) return
        equalizer = try {
            Equalizer(0, audioSessionId)
        } catch (_: Throwable) {
            null // Not supported on this device / session
        }
        publishCapabilities()
        apply(settings)
    }

    private fun publishCapabilities() {
        val eq = equalizer
        if (eq == null) {
            shared.setEqualizer(null)
            return
        }
        try {
            val range = eq.bandLevelRange
            val bands = (0 until eq.numberOfBands.toInt()).map { eq.getCenterFreq(it.toShort()) / 1000 }
            val presets = (0 until eq.numberOfPresets.toInt()).map { eq.getPresetName(it.toShort()) }
            shared.setEqualizer(EqualizerCapabilities(bands, range[0].toInt(), range[1].toInt(), presets))
        } catch (_: Throwable) {
            shared.setEqualizer(null)
        }
    }

    fun apply(settings: AppSettings) {
        val eq = equalizer ?: run {
            isActive = false
            return
        }
        try {
            if (!settings.eqEnabled || settings.bitPerfect) {
                eq.setEnabled(false)
                isActive = false
                return
            }
            val bands = eq.numberOfBands.toInt()
            if (settings.eqPreset >= 0 && settings.eqPreset < eq.numberOfPresets) {
                eq.usePreset(settings.eqPreset.toShort())
            } else {
                val range = eq.bandLevelRange
                for (i in 0 until bands) {
                    val level = settings.eqBandLevels.getOrNull(i) ?: 0
                    eq.setBandLevel(i.toShort(), level.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                }
            }
            eq.setEnabled(true)
            isActive = true
        } catch (_: Throwable) {
            isActive = false
        }
    }

    fun release() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        isActive = false
    }
}
