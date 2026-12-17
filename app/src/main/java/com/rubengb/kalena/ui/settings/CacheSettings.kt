package com.rubengb.kalena.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.ui.unit.dp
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

/** "Descargas y espacio": downloads, the automatic cache of songs and the cache of covers and data. */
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

    val downloaded = offlineSongs.values.count { it.completed }
    SettingsGroup("Descargas") {
        SettingClick(
            "Calidad de descarga",
            s.downloadQuality.label,
            onClick = { dialog = "quality" },
            subtitle = "Para las canciones que descargues a partir de ahora.",
        )
        HorizontalDivider(color = Sonora.colors.divider)
        SettingSwitch(
            "Descargar solo con Wi-Fi",
            "Las descargas esperan al Wi-Fi para no gastar datos.",
            s.downloadWifiOnly,
            { v -> update { it.copy(downloadWifiOnly = v) } },
        )
        HorizontalDivider(color = Sonora.colors.divider)
        SettingClick(
            "Eliminar todas las descargas",
            "${com.rubengb.kalena.core.pluralEs(downloaded, "canción", "canciones")} · ${formatBytes(offlineUsage)}",
            onClick = { dialog = "remove_all" },
            subtitle = "Las borra del móvil; siguen en Jellyfin.",
            enabled = offlineSongs.isNotEmpty(),
        )
    }
    SettingsGroup("Caché de canciones") {
        SettingSwitch(
            "Caché automática",
            "Guarda lo que escuchas para no volver a gastar datos. Ocupa ${formatBytes(autoUsage)}.",
            s.autoCacheEnabled,
            { v -> update { it.copy(autoCacheEnabled = v) } },
        )
        HorizontalDivider(color = Sonora.colors.divider)
        SettingClick(
            "Límite de la caché",
            mbLabel(s.autoCacheLimitMb),
            onClick = { dialog = "limit" },
            subtitle = "Al llenarse borra lo más antiguo; nunca tus descargas.",
            enabled = s.autoCacheEnabled,
        )
        HorizontalDivider(color = Sonora.colors.divider)
        SettingSwitch(
            "Precargar la siguiente canción",
            "Descarga la siguiente de la cola para que empiece al instante.",
            s.preloadNext,
            { v -> update { it.copy(preloadNext = v) } },
            enabled = s.autoCacheEnabled,
        )
        HorizontalDivider(color = Sonora.colors.divider)
        SettingSwitch(
            "Precargar también con datos",
            "Apagado, la precarga solo se hace con Wi-Fi.",
            s.preloadOnMobile,
            { v -> update { it.copy(preloadOnMobile = v) } },
            enabled = s.autoCacheEnabled && s.preloadNext,
        )
        HorizontalDivider(color = Sonora.colors.divider)
        SettingClick("Vaciar caché de canciones", formatBytes(autoUsage), onClick = {
            scope.launch {
                container.mediaCaches.clearAuto()
                refreshTick++
                messenger.show("Caché de canciones vaciada")
            }
        }, subtitle = "Borra las canciones guardadas solas; no tus descargas.")
    }
    // One «Borrar caché» (2.35.0): there were two, «Borrar caché de portadas y datos» and the one
    // of Jorge's note of 19-oct, point 1. Everything shown is read again from Jellyfin.
    SettingsGroup("Portadas y datos") {
        SettingClick(
            "Borrar caché",
            null,
            onClick = {
                scope.launch {
                    // A file that can't be deleted never closes Kalena.
                    val done = withContext(Dispatchers.IO) {
                        runCatching {
                            container.clearShownCache()
                            java.io.File(container.cacheDir, "artwork").deleteRecursively()
                        }.isSuccess
                    }
                    messenger.show(if (done) "Caché borrada: todo se vuelve a pedir a Jellyfin" else "No se ha podido borrar toda la caché")
                }
            },
            subtitle = "Vuelve a pedir portadas, fotos y datos a Jellyfin. No toca descargas ni letras.",
        )
    }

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
            // Material 3 Expressive (Rubén, 17-dic): a red picture, what stays in a card, a red «Eliminar».
            icon = if (com.rubengb.kalena.ui.theme.Sonora.visual.material) { { com.rubengb.kalena.ui.material.MaterialDialogIcon("delete_sweep", danger = true) } } else null,
            title = { com.rubengb.kalena.ui.theme.FrostedBackdrop(); Text("¿Eliminar todas las descargas?") },
            text = {
                if (com.rubengb.kalena.ui.theme.Sonora.visual.material) {
                    androidx.compose.foundation.layout.Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                        Text("Se borran del móvil las canciones descargadas.", style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                        com.rubengb.kalena.ui.material.MaterialDialogNote("Tu música sigue en Jellyfin.")
                    }
                } else Text("Se borran del móvil las canciones descargadas. Tu música sigue en Jellyfin.")
            },
            confirmButton = {
                val remove = {
                    dialog = null
                    scope.launch {
                        container.offline.removeAll()
                        messenger.show("Descargas eliminadas")
                    }
                    Unit
                }
                if (com.rubengb.kalena.ui.theme.Sonora.visual.material) com.rubengb.kalena.ui.material.MaterialDialogButton("Eliminar", remove, danger = true)
                else TextButton(onClick = remove) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancelar") } },
        )
    }
}
