package com.rubengb.kalena.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.settings.AppSettings
import com.rubengb.kalena.data.settings.DownloadQuality
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.offline.formatBytes
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CacheLimits = listOf(512, 1024, 2048, 4096, 8192, 16384)

private fun mbLabel(mb: Int) = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"

/** "Caché y descargas": automatic cache, preload and manual downloads. */
@Composable
fun CacheSettings(s: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val scope = rememberCoroutineScope()
    val offlineSongs by container.offline.songs.collectAsStateWithLifecycle()
    var autoUsage by remember { mutableLongStateOf(0L) }
    var offlineUsage by remember { mutableLongStateOf(0L) }
    var refreshTick by remember { mutableStateOf(0) }
    var dialog by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(refreshTick, offlineSongs.size) {
        withContext(Dispatchers.IO) {
            autoUsage = container.mediaCaches.autoUsageBytes()
            offlineUsage = container.mediaCaches.offlineUsageBytes()
        }
    }

    SettingSwitch(
        "Caché automática",
        "Guarda en el móvil lo que escuchas para volver a ponerlo sin gastar datos. Ocupa ahora ${formatBytes(autoUsage)}.",
        s.autoCacheEnabled,
        { v -> update { it.copy(autoCacheEnabled = v) } },
    )
    HorizontalDivider(color = Sonora.colors.divider)
    SettingClick(
        "Límite de la caché",
        mbLabel(s.autoCacheLimitMb),
        onClick = { dialog = "limit" },
        subtitle = "Al llenarse se borra lo escuchado hace más tiempo. Nunca borra tus descargas.",
        enabled = s.autoCacheEnabled,
    )
    HorizontalDivider(color = Sonora.colors.divider)
    SettingSwitch(
        "Precargar la siguiente canción",
        "Mientras suena una canción se descarga la siguiente de la cola, para que empiece al instante.",
        s.preloadNext,
        { v -> update { it.copy(preloadNext = v) } },
        enabled = s.autoCacheEnabled,
    )
    HorizontalDivider(color = Sonora.colors.divider)
    SettingSwitch(
        "Precargar también con datos móviles",
        "Si lo desactivas, la precarga solo se hace con Wi-Fi.",
        s.preloadOnMobile,
        { v -> update { it.copy(preloadOnMobile = v) } },
        enabled = s.autoCacheEnabled && s.preloadNext,
    )
    HorizontalDivider(color = Sonora.colors.divider)
    SettingClick("Vaciar caché automática", formatBytes(autoUsage), onClick = {
        scope.launch {
            container.mediaCaches.clearAuto()
            refreshTick++
            messenger.show("Caché de canciones vaciada")
        }
    })
    HorizontalDivider(color = Sonora.colors.divider)
    // Jorge's note of 19-oct, point 1: by hand, everything shown read again from Jellyfin.
    SettingClick(
        "Borrar caché",
        "Portadas, fotos y datos guardados se vuelven a pedir a Jellyfin. No toca tus descargas ni las canciones guardadas.",
        onClick = {
            scope.launch {
                // A file that can't be deleted never closes Kalena.
                val done = withContext(Dispatchers.IO) { runCatching { container.clearShownCache() }.isSuccess }
                messenger.show(if (done) "Caché borrada: todo se vuelve a pedir a Jellyfin" else "No se ha podido borrar toda la caché")
            }
        },
    )
    HorizontalDivider(color = Sonora.colors.divider)
    SettingClick(
        "Calidad de descarga",
        s.downloadQuality.label,
        onClick = { dialog = "quality" },
        subtitle = "Por debajo de «Original» la conversión la hace Jellyfin (MP3). Se aplica a las descargas nuevas.",
    )
    HorizontalDivider(color = Sonora.colors.divider)
    SettingSwitch(
        "Descargar solo mediante Wi-Fi",
        "Las descargas esperan a una red Wi-Fi y no usan datos móviles.",
        s.downloadWifiOnly,
        { v -> update { it.copy(downloadWifiOnly = v) } },
    )
    HorizontalDivider(color = Sonora.colors.divider)
    val downloaded = offlineSongs.values.count { it.completed }
    SettingClick(
        "Eliminar todas las descargas",
        "${com.rubengb.kalena.core.pluralEs(downloaded, "canción", "canciones")} · ${formatBytes(offlineUsage)}",
        onClick = { dialog = "remove_all" },
        enabled = offlineSongs.isNotEmpty(),
    )

    when (dialog) {
        "limit" -> ChoiceDialog(
            "Límite de la caché", CacheLimits, s.autoCacheLimitMb.let { cur -> CacheLimits.minByOrNull { kotlin.math.abs(it - cur) } ?: 2048 },
            { mbLabel(it) },
            onSelect = { mb -> update { it.copy(autoCacheLimitMb = mb) } },
            onDismiss = { dialog = null },
        )
        "quality" -> ChoiceDialog(
            "Calidad de descarga", DownloadQuality.entries, s.downloadQuality, { it.label },
            description = { if (it == DownloadQuality.ORIGINAL) "El archivo tal cual está en tu servidor (FLAC, MP3…)." else null },
            onSelect = { q -> update { it.copy(downloadQuality = q) } },
            onDismiss = { dialog = null },
        )
        "remove_all" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Eliminar todas las descargas?") },
            text = { Text("Se borran del móvil las canciones descargadas. Tu música sigue en Jellyfin.") },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    scope.launch {
                        container.offline.removeAll()
                        messenger.show("Descargas eliminadas")
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancelar") } },
        )
    }
}
