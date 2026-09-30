package com.rubengb.sonora.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.sonora.data.settings.AppSettings
import com.rubengb.sonora.player.audio.EqualizerCapabilities
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalNavigator
import com.rubengb.sonora.ui.theme.Sonora
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Android system equalizer. Band count, frequencies, level range and presets come from the
 * device; if the device reports no equalizer, the screen says so instead of showing fake controls.
 */
@Composable
fun EqualizerScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val s by container.settings.settings.collectAsStateWithLifecycle()
    val live by container.playerState.equalizer.collectAsStateWithLifecycle()
    val caps: EqualizerCapabilities? = live ?: s.equalizerCapabilitiesJson?.let {
        try {
            container.json.decodeFromString(EqualizerCapabilities.serializer(), it)
        } catch (_: Exception) {
            null
        }
    }
    fun update(t: (AppSettings) -> AppSettings) = scope.launch { container.settings.update(t) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navigator::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás") }
            Text("Ecualizador", style = MaterialTheme.typography.headlineMedium, color = Sonora.colors.textPrimary)
        }
        if (caps == null) {
            SettingsGroup("Estado") {
                SettingNote(
                    "Todavía no se ha detectado el ecualizador de tu dispositivo. Empieza a reproducir una canción y vuelve aquí. " +
                        "Si sigue sin aparecer, tu dispositivo no ofrece un ecualizador del sistema a las apps."
                )
            }
            return@Column
        }
        SettingsGroup("General") {
            SettingSwitch(
                "Activar ecualizador",
                if (s.bitPerfect) "Desactivado porque el modo bit-perfect está activo" else "${caps.bandCenters.size} bandas reportadas por tu dispositivo",
                s.eqEnabled && !s.bitPerfect,
                { v -> update { it.copy(eqEnabled = v) } },
                enabled = !s.bitPerfect,
            )
        }
        if (caps.presets.isNotEmpty()) {
            SettingsGroup("Presets del dispositivo") {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Sonora.colors.accent.copy(alpha = 0.25f))
                    FilterChip(
                        selected = s.eqPreset < 0,
                        onClick = { update { it.copy(eqPreset = -1) } },
                        label = { Text("Personalizado") },
                        colors = colors,
                        enabled = s.eqEnabled,
                    )
                    caps.presets.forEachIndexed { i, name ->
                        FilterChip(
                            selected = s.eqPreset == i,
                            onClick = { update { it.copy(eqPreset = i) } },
                            label = { Text(name) },
                            colors = colors,
                            enabled = s.eqEnabled,
                        )
                    }
                }
            }
        }
        SettingsGroup("Bandas") {
            caps.bandCenters.forEachIndexed { i, hz ->
                if (i > 0) HorizontalDivider(color = Sonora.colors.divider)
                val level = s.eqBandLevels.getOrNull(i) ?: 0
                SettingSlider(
                    title = if (hz >= 1000) String.format(Locale.US, "%.1f kHz", hz / 1000f).replace(".0 ", " ") else "$hz Hz",
                    valueLabel = String.format(Locale.US, "%+.1f dB", level / 100f),
                    value = level.toFloat(),
                    range = caps.minLevel.toFloat()..caps.maxLevel.toFloat(),
                    steps = 0,
                    enabled = s.eqEnabled && s.eqPreset < 0,
                    onChange = { v ->
                        update { st ->
                            val levels = MutableList(caps.bandCenters.size) { idx -> st.eqBandLevels.getOrNull(idx) ?: 0 }
                            levels[i] = v.toInt()
                            st.copy(eqBandLevels = levels, eqPreset = -1)
                        }
                    },
                )
            }
            SettingNote("Para editar las bandas elige «Personalizado». El ecualizador lo aplica Android; con él activo la salida no es bit-perfect.")
        }
        Spacer(Modifier.height(16.dp))
    }
}
