package com.rubengb.sonora.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.sonora.BuildConfig
import com.rubengb.sonora.core.Outcome
import com.rubengb.sonora.data.network.EndpointPolicy
import com.rubengb.sonora.data.network.NetworkMode
import com.rubengb.sonora.data.network.VirtualHost
import com.rubengb.sonora.data.settings.AppSettings
import com.rubengb.sonora.data.settings.HomeSection
import com.rubengb.sonora.data.settings.NormalizationMode
import com.rubengb.sonora.data.settings.StreamQuality
import com.rubengb.sonora.data.settings.ThemeMode
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalMessenger
import com.rubengb.sonora.ui.navigation.LocalNavigator
import com.rubengb.sonora.ui.profile.connectionText
import com.rubengb.sonora.ui.theme.Sonora
import kotlinx.coroutines.launch
import java.io.File

private enum class Dialog { NONE, ENDPOINTS, MODE, WIFI_Q, MOBILE_Q, NORMALIZATION, THEME }

@Composable
fun SettingsScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val s by container.settings.settings.collectAsStateWithLifecycle()
    val session by container.sessionManager.state.collectAsStateWithLifecycle()
    val connection by container.endpoints.state.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf(Dialog.NONE) }
    val active = container.sessionManager.activeSession()
    val lan = active?.lanUrl?.let(VirtualHost::normalizeUserUrl)
    val wan = active?.wanUrl?.let(VirtualHost::normalizeUserUrl)
    fun update(t: (AppSettings) -> AppSettings) = scope.launch { container.settings.update(t) }

    when (dialog) {
        Dialog.ENDPOINTS -> EndpointsDialog(active?.lanUrl.orEmpty(), active?.wanUrl.orEmpty(), onDismiss = { dialog = Dialog.NONE }) { l, w ->
            scope.launch {
                when (val r = container.sessionManager.updateEndpoints(l, w)) {
                    is Outcome.Success -> {
                        messenger.show(r.value ?: "Direcciones guardadas y verificadas")
                        dialog = Dialog.NONE
                    }
                    is Outcome.Failure -> messenger.show(r.error.message)
                }
            }
        }
        Dialog.MODE -> ChoiceDialog(
            title = "Conexión con el servidor",
            options = EndpointPolicy.availableModes(lan, wan),
            selected = EndpointPolicy.effectiveMode(s.networkMode, lan, wan),
            label = { modeLabel(it) },
            description = { modeDescription(it) },
            onSelect = { m -> update { it.copy(networkMode = m) } },
            onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.WIFI_Q -> ChoiceDialog(
            "Calidad con Wi-Fi", StreamQuality.entries, s.wifiQuality, { it.label }, { it.description },
            onSelect = { q -> update { it.copy(wifiQuality = q) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.MOBILE_Q -> ChoiceDialog(
            "Calidad con datos móviles", StreamQuality.entries, s.mobileQuality, { it.label }, { it.description },
            onSelect = { q -> update { it.copy(mobileQuality = q) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.NORMALIZATION -> ChoiceDialog(
            "Normalización de volumen", NormalizationMode.entries, s.normalization, { it.label }, { it.description },
            onSelect = { m -> update { it.copy(normalization = m) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.THEME -> ChoiceDialog(
            "Tema", ThemeMode.entries, s.theme, { it.label },
            onSelect = { t -> update { it.copy(theme = t) } }, onDismiss = { dialog = Dialog.NONE },
        )
        Dialog.NONE -> Unit
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = navigator::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Atrás") }
            Text("Ajustes", style = MaterialTheme.typography.headlineMedium, color = Sonora.colors.textPrimary)
        }

        SettingsGroup("Conexión") {
            SettingClick("Estado", connectionText(connection), onClick = { container.endpoints.refresh() }, subtitle = "Pulsa para volver a comprobar")
            HorizontalDivider(color = Sonora.colors.divider)
            SettingClick(
                "Direcciones del servidor",
                null,
                onClick = { dialog = Dialog.ENDPOINTS },
                subtitle = "Casa: ${active?.lanUrl ?: "—"}\nExterior: ${active?.wanUrl ?: "—"}",
            )
            HorizontalDivider(color = Sonora.colors.divider)
            SettingClick(
                "Elegir dirección",
                modeLabel(EndpointPolicy.effectiveMode(s.networkMode, lan, wan)),
                onClick = { dialog = Dialog.MODE },
                enabled = EndpointPolicy.availableModes(lan, wan).size > 1,
            )
            if (wan != null && !wan.isHttps) {
                SettingNote("⚠ La dirección exterior usa HTTP sin cifrar: tu token de Jellyfin y tu música viajan sin protección por Internet. Se recomienda HTTPS (por ejemplo con un proxy inverso).")
            }
        }

        SettingsGroup("Calidad de streaming") {
            SettingClick("Con Wi-Fi", s.wifiQuality.label, onClick = { dialog = Dialog.WIFI_Q })
            HorizontalDivider(color = Sonora.colors.divider)
            SettingClick("Con datos móviles", s.mobileQuality.label, onClick = { dialog = Dialog.MOBILE_Q })
            SettingNote("La calidad se decide al añadir canciones a la cola. «Original» envía el archivo tal cual, sin pérdida y con gapless.")
        }

        SettingsGroup("Caché y descargas") {
            CacheSettings(s) { t -> update(t) }
        }

        SettingsGroup("Reproducción") {
            SettingClick("Normalización de volumen", s.normalization.label, onClick = { dialog = Dialog.NORMALIZATION })
            SettingNote("Usa la ganancia que Jellyfin calcula o lee de las etiquetas ReplayGain. Solo reduce el volumen (Jellyfin no aporta picos, así que no se amplifica para evitar distorsión). Los archivos no se modifican.")
            HorizontalDivider(color = Sonora.colors.divider)
            SettingSlider(
                title = "Crossfade",
                valueLabel = if (s.crossfadeSeconds == 0) "Desactivado" else "${s.crossfadeSeconds} s",
                value = s.crossfadeSeconds.toFloat(),
                range = 0f..12f,
                steps = 11,
                onChange = { v -> update { it.copy(crossfadeSeconds = v.toInt()) } },
                enabled = !s.bitPerfect,
            )
            SettingSwitch(
                "Respetar álbumes continuos",
                "Sin crossfade entre pistas seguidas del mismo álbum (conciertos, álbumes sin pausas): se reproducen gapless.",
                s.crossfadeSkipContinuousAlbums,
                { v -> update { it.copy(crossfadeSkipContinuousAlbums = v) } },
                enabled = s.crossfadeEnabled,
            )
            HorizontalDivider(color = Sonora.colors.divider)
            SettingSwitch(
                "Continuar con mezcla de Jellyfin",
                "Al reproducir una canción suelta, añade después la «Mezcla instantánea» que genera tu servidor.",
                s.continueWithInstantMix,
                { v -> update { it.copy(continueWithInstantMix = v) } },
            )
            HorizontalDivider(color = Sonora.colors.divider)
            SettingSwitch(
                "Reanudar al reconectar auriculares",
                "Si la música se pausó al desconectar los auriculares, continúa cuando vuelvan a conectarse.",
                s.resumeOnHeadsetReconnect,
                { v -> update { it.copy(resumeOnHeadsetReconnect = v) } },
            )
            SettingNote("La reproducción gapless está siempre activa cuando se usa la calidad «Original».")
        }

        SettingsGroup("Audio avanzado") {
            SettingClick(
                "Ecualizador",
                if (s.eqEnabled) "Activado" else "Desactivado",
                onClick = navigator::openEqualizer,
                enabled = !s.bitPerfect,
                subtitle = if (s.bitPerfect) "No disponible en modo bit-perfect" else "Ecualizador del sistema Android",
            )
            HorizontalDivider(color = Sonora.colors.divider)
            if (Build.VERSION.SDK_INT >= 34) {
                SettingSwitch(
                    "Modo bit-perfect USB (experimental)",
                    "Con un DAC USB compatible, pide a Android que no mezcle ni remuestree. Desactiva normalización, EQ y crossfade. " +
                        "Se aplica al iniciar la próxima reproducción; el estado real se muestra en el panel de calidad.",
                    s.bitPerfect,
                    { v -> update { it.copy(bitPerfect = v) } },
                )
            } else {
                SettingNote("Bit-perfect: requiere Android 14 o superior y un DAC USB. En esta versión de Android el sistema siempre procesa el audio.")
            }
        }

        SettingsGroup("Apariencia") {
            SettingClick("Tema", s.theme.label, onClick = { dialog = Dialog.THEME })
            HorizontalDivider(color = Sonora.colors.divider)
            PaletteSetting(s) { t -> update(t) }
            HorizontalDivider(color = Sonora.colors.divider)
            FontSetting(s) { t -> update(t) }
            HorizontalDivider(color = Sonora.colors.divider)
            SettingSwitch("Fondos a partir de la portada", "Colores y fondos difuminados generados con la carátula.", s.dynamicBackground, { v -> update { it.copy(dynamicBackground = v) } })
            HorizontalDivider(color = Sonora.colors.divider)
            SettingSlider(
                title = "Transparencia del cristal",
                valueLabel = "${(s.glassIntensity * 100).toInt()} %",
                value = s.glassIntensity,
                range = 0f..1f,
                steps = 9,
                onChange = { v -> update { it.copy(glassIntensity = v) } },
            )
            HorizontalDivider(color = Sonora.colors.divider)
            SettingSwitch("Reducir movimiento", "Menos animaciones (también respeta las opciones de accesibilidad).", s.reduceMotion, { v -> update { it.copy(reduceMotion = v) } })
        }

        SettingsGroup("Barra de navegación") {
            NavBarSetting(s) { t -> update(t) }
        }

        SettingsGroup("Secciones de Inicio") {
            HomeSection.entries.forEachIndexed { i, section ->
                if (i > 0) HorizontalDivider(color = Sonora.colors.divider)
                SettingSwitch(section.title, section.description, section in s.homeSections, { on ->
                    update { it.copy(homeSections = if (on) it.homeSections + section else it.homeSections - section) }
                })
            }
        }

        SettingsGroup("Reproductor") {
            PlayerLookSettings(s) { t -> update(t) }
        }

        SettingsGroup("Letras") {
            SettingSwitch(
                "Buscar letras en LRCLIB",
                "Si Jellyfin no tiene la letra, se consulta lrclib.net enviando título, artista, álbum y duración (nunca tus credenciales).",
                s.externalLyrics,
                { v ->
                    update { it.copy(externalLyrics = v) }
                    container.lyrics.invalidate()
                },
            )
            HorizontalDivider(color = Sonora.colors.divider)
            LyricsLookSettings(s) { t -> update(t) }
        }

        SettingsGroup("Almacenamiento") {
            SettingClick("Borrar caché de portadas y datos", null, onClick = {
                scope.launch {
                    container.library.invalidate()
                    container.lyrics.clearCache()
                    container.imageLoader.memoryCache?.clear()
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        container.imageLoader.diskCache?.clear()
                        File(container.cacheDir, "artwork").deleteRecursively()
                    }
                    messenger.show("Caché borrada")
                }
            }, subtitle = "Portadas y datos guardados para cargar más rápido. No afecta a tu música ni a Jellyfin.")
        }

        SettingsGroup("Acerca de") {
            SettingClick("Versión", "${BuildConfig.VERSION_NAME} (compilación ${BuildConfig.VERSION_CODE})", onClick = {})
            SettingClick("Servidor", (session as? com.rubengb.sonora.data.session.SessionState.Active)?.session?.serverName ?: "—", onClick = {})
        }

        Spacer(Modifier.height(16.dp))
    }
}

private fun modeLabel(mode: NetworkMode) = when (mode) {
    NetworkMode.AUTO -> "Automático"
    NetworkMode.FORCE_LAN -> "Siempre casa (LAN)"
    NetworkMode.FORCE_WAN -> "Siempre exterior (WAN)"
}

private fun modeDescription(mode: NetworkMode) = when (mode) {
    NetworkMode.AUTO -> "Con Wi-Fi prueba la dirección de casa y, si no responde, la exterior. Con datos usa la exterior."
    NetworkMode.FORCE_LAN -> "Usa solo la dirección de casa (útil con VPN hacia tu red)."
    NetworkMode.FORCE_WAN -> "Usa solo la dirección exterior, también en casa."
}

@Composable
private fun EndpointsDialog(lan: String, wan: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var l by remember { mutableStateOf(lan) }
    var w by remember { mutableStateOf(wan) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Direcciones del servidor") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = l, onValueChange = { l = it }, singleLine = true,
                    label = { Text("Casa (Wi-Fi / LAN)") },
                    placeholder = { Text("http://192.168.1.100:8096") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = w, onValueChange = { w = it }, singleLine = true,
                    label = { Text("Exterior (datos / WAN)") },
                    placeholder = { Text("https://midominio.example/jellyfin") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Se comprueba que ambas direcciones pertenezcan al mismo servidor Jellyfin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textSecondary,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(l, w) }, enabled = l.isNotBlank() || w.isNotBlank()) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
