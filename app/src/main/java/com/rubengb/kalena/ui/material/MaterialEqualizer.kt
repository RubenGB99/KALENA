package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.player.audio.EqualizerCapabilities
import java.util.Locale

/**
 * The prototype's «Ecualizador» (`PAGES['Ecualizador']`): the switch in a group; then, dimmed
 * while it is off, the presets as filter chips and the bands as vertical sliders (16 wide track,
 * a 40 × 4 thumb) in a 24-corner card on surface-container with each frequency under its band.
 * The bands, levels and presets are the device's, as Android reports them.
 */
@Composable
fun MaterialEqualizer(caps: EqualizerCapabilities?, s: AppSettings, contentPadding: PaddingValues, onBack: () -> Unit, update: ((AppSettings) -> AppSettings) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    MaterialSettingsPage("Ecualizador", contentPadding, onBack) {
        if (caps == null) {
            // Material 3 Expressive (17-dic): a picture and the explanation in a card, not a lone text.
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(28.dp)).background(scheme.surfaceContainer).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.popIn().size(88.dp).clip(CookieShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
                    MSym("graphic_eq", tint = scheme.onPrimaryContainer, size = 40.dp)
                }
                Spacer(Modifier.size(16.dp))
                Text("Pon una canción", style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                Spacer(Modifier.size(8.dp))
                Text(
                    "El ecualizador de tu móvil aparece cuando suena algo. Si sigue sin salir, tu móvil no lo ofrece a las apps.",
                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            return@MaterialSettingsPage
        }
        val on = s.eqEnabled && !s.bitPerfect
        MaterialSettingsGroup {
            MaterialSwitchRow(
                "Ecualizador",
                if (s.bitPerfect) "Desactivado por el modo bit-perfect" else if (on) "Activado" else "Desactivado",
                on, icon = "equalizer", enabled = !s.bitPerfect,
            ) { v -> update { it.copy(eqEnabled = v) } }
        }
        Column(Modifier.padding(top = 12.dp).graphicsLayer { alpha = if (on) 1f else 0.38f }) {
            if (caps.presets.isNotEmpty()) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip("Personalizado", on = s.eqPreset < 0) { if (on) update { it.copy(eqPreset = -1) } }
                    caps.presets.forEachIndexed { i, name -> FilterChip(name, on = s.eqPreset == i) { if (on) update { it.copy(eqPreset = i) } } }
                }
            }
            Row(
                Modifier.padding(top = 18.dp).fillMaxWidth().height(260.dp).clip(RoundedCornerShape(24.dp)).background(scheme.surfaceContainer).padding(horizontal = 8.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                caps.bandCenters.forEachIndexed { i, hz ->
                    val level = s.eqBandLevels.getOrNull(i) ?: 0
                    val label = if (hz >= 1000) String.format(Locale.US, "%.1fk", hz / 1000f).replace(".0k", "k").replace('.', ',') else "$hz"
                    Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        VerticalBand(
                            level.toFloat(), caps.minLevel.toFloat()..caps.maxLevel.toFloat(), enabled = on && s.eqPreset < 0,
                            label = "$label Hz", modifier = Modifier.weight(1f),
                        ) { v ->
                            update { st ->
                                val levels = MutableList(caps.bandCenters.size) { idx -> st.eqBandLevels.getOrNull(idx) ?: 0 }
                                levels[i] = v.toInt()
                                st.copy(eqBandLevels = levels, eqPreset = -1)
                            }
                        }
                        Text(label, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
            MaterialSettingsNote("Para mover las bandas elige «Personalizado». El ecualizador lo aplica Android; con él activo la salida no es bit-perfect.")
        }
    }
}

/**
 * A band: 3.8.5 (Rubén, 17-dic: «lo que pueda llevar Material le pones el Material nuevo»), Material 3
 * Expressive's own vertical slider, its track filled from the middle (CenteredTrack), the bar of a
 * handle narrowing while held.
 */
@Composable
private fun VerticalBand(value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean, label: String, modifier: Modifier, onChange: (Float) -> Unit) {
    val state = androidx.compose.runtime.remember(range) { androidx.compose.material3.SliderState(value.coerceIn(range.start, range.endInclusive), 0, range) }
    androidx.compose.runtime.LaunchedEffect(value) { if (state.value != value) state.value = value.coerceIn(range.start, range.endInclusive) }
    androidx.compose.material3.VerticalSlider(
        state,
        { v -> state.value = v; onChange(v) },
        modifier.width(48.dp)
            .semantics { contentDescription = label; stateDescription = String.format(Locale.US, "%+.1f dB", value / 100f) },
        enabled,
        {},
        // Not reversed: in Material's vertical slider the top already is the highest level.
        false,
        // Off or on a preset, the bands keep their colours (the column is dimmed when it is off), as before.
        colors = androidx.compose.material3.SliderDefaults.colors().let { c ->
            c.copy(
                disabledThumbColor = c.thumbColor, disabledActiveTrackColor = c.activeTrackColor, disabledInactiveTrackColor = c.inactiveTrackColor,
                disabledActiveTickColor = c.activeTickColor, disabledInactiveTickColor = c.inactiveTickColor,
            )
        },
        track = { androidx.compose.material3.SliderDefaults.CenteredTrack(it, Modifier.width(16.dp), enabled = true) },
    )
}
