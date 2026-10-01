package com.rubengb.sonora.ui.player

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.sonora.player.audio.OutputKind
import com.rubengb.sonora.ui.navigation.LocalAppContainer
import com.rubengb.sonora.ui.navigation.LocalMessenger
import com.rubengb.sonora.ui.theme.Sonora

/** A connected audio output Sonora can play through right now. */
private data class OutputOption(val id: Int, val name: String, val kind: OutputKind)

/**
 * "Connect"-style device picker. Connected outputs (phone speaker, connected Bluetooth, USB,
 * wired, HDMI) are switched directly. Paired Bluetooth devices that are not connected can only
 * be connected by Android itself (no public API lets an app do it), so they open the system
 * output switcher, which connects them in one tap.
 */
@Composable
fun DevicePickerSheet(onDismiss: () -> Unit, onAudioDetails: () -> Unit) {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val preferred by container.playerState.preferredOutput.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    val outputs = remember(refresh) { connectedOutputs(context) }
    var btGranted by remember { mutableStateOf(hasBluetoothPermission(context)) }
    val bonded = remember(refresh, btGranted) { if (btGranted) bondedAudioDevices(context) else emptyList() }
    val notConnected = bonded.filter { name -> outputs.none { it.name.equals(name, ignoreCase = true) } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        btGranted = granted
        if (!granted) messenger.show("Sin ese permiso KALENA no puede ver tus dispositivos Bluetooth vinculados")
    }

    DisposableEffect(Unit) {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { refresh++ }
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { refresh++ }
        }
        audioManager.registerAudioDeviceCallback(callback, null)
        onDispose { audioManager.unregisterAudioDeviceCallback(callback) }
    }

    val current = diagnostics.device
    fun isActive(o: OutputOption): Boolean = when {
        preferred != null -> preferred == o.id
        current == null -> false
        else -> current.kind == o.kind && (o.kind == OutputKind.SPEAKER || current.name == null || current.name.equals(o.name, ignoreCase = true))
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Sonora.colors.backgroundElevated) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 12.dp)) {
            Text("Conectar a un dispositivo", style = MaterialTheme.typography.titleLarge, color = Sonora.colors.textPrimary, modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                "Escuchando en: " + (current?.let { it.name?.takeIf { n -> it.kind != OutputKind.SPEAKER && n.isNotBlank() } ?: it.kind.label } ?: "—"),
                style = MaterialTheme.typography.bodyMedium,
                color = Sonora.colors.accent,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
            SectionTitle("Disponibles")
            outputs.forEach { o ->
                DeviceRow(
                    icon = iconFor(o.kind),
                    title = if (o.kind == OutputKind.SPEAKER) "Este dispositivo" else o.name,
                    subtitle = o.kind.label,
                    active = isActive(o),
                ) {
                    container.player.setOutputDevice(o.id)
                    onDismiss()
                }
            }
            DeviceRow(Icons.Rounded.AutoMode, "Automático", "Android elige la salida (lo último que se conectó)", active = preferred == null && outputs.none { isActive(it) }) {
                container.player.setOutputDevice(null)
                onDismiss()
            }
            HorizontalDivider(color = Sonora.colors.divider, modifier = Modifier.padding(vertical = 8.dp))
            SectionTitle("Bluetooth vinculados")
            when {
                !btGranted -> DeviceRow(Icons.Rounded.BluetoothSearching, "Mostrar mis dispositivos Bluetooth", "Pide permiso para ver los auriculares y altavoces vinculados") {
                    if (Build.VERSION.SDK_INT >= 31) permission.launch(Manifest.permission.BLUETOOTH_CONNECT) else btGranted = true
                }
                notConnected.isEmpty() -> Text(
                    "No hay otros dispositivos Bluetooth de audio vinculados.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Sonora.colors.textTertiary,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                else -> notConnected.forEach { name ->
                    DeviceRow(Icons.Rounded.Bluetooth, name, "Vinculado · toca para conectarlo") {
                        openSystemOutputSwitcher(context)
                        messenger.show("Elige «$name» en el selector de Android para conectarlo")
                        onDismiss()
                    }
                }
            }
            HorizontalDivider(color = Sonora.colors.divider, modifier = Modifier.padding(vertical = 8.dp))
            DeviceRow(Icons.AutoMirrored.Rounded.OpenInNew, "Selector de salida de Android", "Conecta dispositivos Bluetooth y otros disponibles") {
                openSystemOutputSwitcher(context)
                onDismiss()
            }
            DeviceRow(Icons.Rounded.GraphicEq, "Detalles de audio", "Formato, stream, procesamiento y salida real") {
                onDismiss()
                onAudioDetails()
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textSecondary, modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
}

@Composable
private fun DeviceRow(icon: ImageVector, title: String, subtitle: String?, active: Boolean = false, onClick: () -> Unit) {
    val colors = Sonora.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(if (active) colors.accent.copy(alpha = 0.2f) else colors.divider),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = if (active) colors.accent else colors.textSecondary) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (active) colors.accent else colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
        if (active) Icon(Icons.Rounded.Check, contentDescription = "Activo", tint = colors.accent)
    }
}

private fun iconFor(kind: OutputKind): ImageVector = when (kind) {
    OutputKind.SPEAKER -> Icons.Rounded.PhoneAndroid
    OutputKind.WIRED -> Icons.Rounded.Headphones
    OutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
    OutputKind.USB -> Icons.Rounded.Usb
    OutputKind.HDMI -> Icons.Rounded.Tv
    else -> Icons.Rounded.Cable
}

private fun connectedOutputs(context: Context): List<OutputOption> {
    val audioManager = context.getSystemService(AudioManager::class.java)
    val ble = if (Build.VERSION.SDK_INT >= 31) setOf(AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER) else emptySet()
    return audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).mapNotNull { d ->
        val kind = when (d.type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> OutputKind.SPEAKER
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_LINE_ANALOG -> OutputKind.WIRED
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> OutputKind.BLUETOOTH
            in ble -> OutputKind.BLUETOOTH
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> OutputKind.USB
            AudioDeviceInfo.TYPE_HDMI -> OutputKind.HDMI
            else -> return@mapNotNull null
        }
        OutputOption(d.id, d.productName?.toString()?.takeIf { it.isNotBlank() } ?: kind.label, kind)
    }.distinctBy { it.kind to it.name.lowercase() }
}

private fun hasBluetoothPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 31 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private fun bondedAudioDevices(context: Context): List<String> = try {
    val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    adapter?.bondedDevices.orEmpty()
        .filter { it.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
        .mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
        .distinct()
        .sorted()
} catch (_: SecurityException) {
    emptyList()
}

/** Android's own output switcher (it can connect paired Bluetooth devices), with fallbacks. */
fun openSystemOutputSwitcher(context: Context) {
    if (Build.VERSION.SDK_INT >= 34) {
        try {
            if (android.media.MediaRouter2.getInstance(context).showSystemOutputSwitcher()) return
        } catch (_: Exception) {
            // fall through
        }
    }
    val panel = Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
        .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(panel)
        return
    } catch (_: Exception) {
        // not available on this device
    }
    try {
        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        // nothing else to try
    }
}
