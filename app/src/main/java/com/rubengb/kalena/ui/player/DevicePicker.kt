package com.rubengb.kalena.ui.player

import androidx.compose.material.icons.rounded.Speaker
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
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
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
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import com.rubengb.kalena.ui.components.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.player.audio.OutputKind
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.Sonora
import kotlinx.coroutines.delay

/** A connected audio output Sonora can play through right now. */
internal data class OutputOption(val id: Int, val name: String, val kind: OutputKind)

/**
 * Kalena Connect, like Spotify Connect: on top, the device where the music is playing (with the
 * song and, behind the arrow, its volume); below, the other places it can go — this phone or
 * tablet, its connected outputs, the user's other devices with Kalena and the paired Bluetooth
 * ones — and at the bottom, a button to look for Bluetooth devices.
 *
 * Connected outputs (speaker, Bluetooth, USB, wired, HDMI) are switched directly. Paired
 * Bluetooth devices that are not connected can only be connected by Android itself (no public
 * API lets an app do it), so they open the system output switcher, which connects them in one tap.
 */
@Composable
fun DevicePickerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val colors = Sonora.colors
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val preferred by container.playerState.preferredOutput.collectAsStateWithLifecycle()
    val shown by container.player.state.collectAsStateWithLifecycle()
    var refresh by remember { mutableIntStateOf(0) }
    val outputs = remember(refresh) { connectedOutputs(context) }
    var btGranted by remember { mutableStateOf(hasBluetoothPermission(context)) }
    val bonded = remember(refresh, btGranted) { if (btGranted) bondedAudioDevices(context) else emptyList() }
    val notConnected = bonded.filter { name -> outputs.none { it.name.equals(name, ignoreCase = true) } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        btGranted = granted
        // (3.16.15: without it too, Android's own list can connect them; it was asked again and again and never opened.)
        if (!granted) { messenger.show("Sin ese permiso Kalena no puede ver tus dispositivos Bluetooth vinculados"); openSystemOutputSwitcher(context) }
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

    // Kalena Connect: the user's other devices, refreshed while the list is open.
    val connect = container.connect
    val others by connect.devices.collectAsStateWithLifecycle()
    val connectOff by connect.off.collectAsStateWithLifecycle()
    val controlling by connect.controlling.collectAsStateWithLifecycle()
    val owner by container.settings.settings.collectAsStateWithLifecycle()
    val ownerName = owner.localDisplayName ?: container.identity.ownerName
    LaunchedEffect(Unit) {
        while (true) {
            connect.refresh()
            delay(3_000)
        }
    }

    val current = diagnostics.device
    fun isActive(o: OutputOption): Boolean = when {
        preferred != null -> preferred == o.id
        current == null -> o.kind == OutputKind.SPEAKER && outputs.none { it.kind != OutputKind.SPEAKER }
        else -> current.kind == o.kind && (o.kind == OutputKind.SPEAKER || current.name == null || current.name.equals(o.name, ignoreCase = true))
    }
    val thisDevice = connect.thisDeviceLabel
    val thisIcon = if (connect.isTablet) Icons.Rounded.TabletAndroid else Icons.Rounded.PhoneAndroid
    fun outputTitle(o: OutputOption) = if (o.kind == OutputKind.SPEAKER) thisDevice else btName(o.name, o.kind, ownerName)
    fun outputIcon(o: OutputOption) = if (o.kind == OutputKind.SPEAKER) thisIcon else iconFor(o.kind)

    // What the top card shows: the followed device, or the output this device plays through.
    val activeOutput = outputs.firstOrNull { isActive(it) }
    val remote = controlling
    val cardName = remote?.name ?: activeOutput?.let { outputTitle(it) } ?: thisDevice
    val cardIcon = remote?.let { connectIcon(it) } ?: activeOutput?.let { outputIcon(it) } ?: thisIcon
    val cardBadge = remote?.let { if (it.isKalena) "Kalena" else it.client } ?: activeOutput?.kind?.takeIf { it != OutputKind.SPEAKER }?.let { shortLabel(it) }

    // The moves run in Kalena Connect's own scope: closing this list never cuts them.
    fun moveTo(d: com.rubengb.kalena.connect.ConnectDevice) {
        connect.moveTo(d)
        onDismiss()
    }

    fun bringHere(outputId: Int?) {
        connect.bringHere(outputId)
        onDismiss()
    }

    // Material (Rubén, 3-nov: «quitar lo de Kalena Connect, Dónde suena, sobra mucho»): no heading,
    // the device that plays first.
    val material = Sonora.visual.material
    com.rubengb.kalena.ui.components.KalenaSheet(onDismiss, if (material) null else com.rubengb.kalena.ui.components.SheetHeader.Plain(androidx.compose.material.icons.Icons.Rounded.Speaker, "Kalena Connect", "Dónde suena")) {
        // Inmersivo's tinted sheet is always dark: its own colours, read here.
        @Suppress("NAME_SHADOWING") val colors = Sonora.colors
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            if (!material && !com.rubengb.kalena.ui.components.LocalSheetTinted.current) Text(
                "Kalena Connect",
                style = com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.titleLarge, "Kalena Connect"),
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp),
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                CurrentDeviceCard(
                    name = cardName,
                    badge = cardBadge,
                    icon = cardIcon,
                    title = shown.current?.let { song -> listOfNotNull(song.title, song.artistLine.takeIf { it.isNotBlank() }).joinToString(" – ") },
                    playing = shown.isPlaying,
                    remote = remote,
                    onRemoteVolume = connect::setRemoteVolume,
                    onDisconnect = {
                        connect.disconnect()
                        onDismiss()
                    },
                )
                Spacer(Modifier.height(8.dp))
                if (remote != null) {
                    // Following another device: this one (or its headphones…) can take the music.
                    val speaker = outputs.firstOrNull { it.kind == OutputKind.SPEAKER }
                    ConnectRow(thisIcon, thisDevice, null) { bringHere(if (preferred == null && outputs.all { it.kind == OutputKind.SPEAKER }) null else speaker?.id) }
                    outputs.filter { it.kind != OutputKind.SPEAKER }.forEach { o ->
                        ConnectRow(outputIcon(o), outputTitle(o), thisDevice) { bringHere(o.id) }
                    }
                } else {
                    outputs.filter { !isActive(it) }.forEach { o ->
                        ConnectRow(outputIcon(o), outputTitle(o), null) {
                            container.player.setOutputDevice(o.id)
                            onDismiss()
                        }
                    }
                    if (preferred != null) {
                        ConnectRow(Icons.Rounded.AutoMode, "Automático", "Android elige la salida (lo último que se conectó)") {
                            container.player.setOutputDevice(null)
                            onDismiss()
                        }
                    }
                }
                others.filter { d -> remote == null || !(if (remote.deviceId != null && d.deviceId != null) remote.deviceId == d.deviceId else remote.sessionId == d.sessionId) }
                    .forEach { d ->
                        ConnectRow(
                            icon = connectIcon(d),
                            title = d.name,
                            subtitle = when {
                                d.isPlaying && !d.isStale && d.nowPlayingTitle != null -> "Sonando: " + listOfNotNull(d.nowPlayingTitle, d.nowPlayingArtist).joinToString(" – ")
                                d.isKalena -> null
                                else -> d.client ?: "Jellyfin"
                            },
                        ) { moveTo(d) }
                    }
                if (remote == null) {
                    notConnected.forEach { name ->
                        ConnectRow(Icons.Rounded.Bluetooth, btName(name, OutputKind.BLUETOOTH, ownerName), "Vinculado · toca para conectarlo") {
                            openSystemOutputSwitcher(context)
                            messenger.show("Elige «$name» en el selector de Android para conectarlo")
                            onDismiss()
                        }
                    }
                }
                if (others.isEmpty()) {
                    Text(
                        // (3.6.30) Switched off in Coche: said, not an empty list with no reason.
                        if (connectOff) "Kalena Connect está apagado en el coche. Enciéndelo en la barra de la izquierda para ver tus otros aparatos."
                        else "Abre Kalena con tu cuenta en otro móvil o tablet y aparecerá aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            // Bottom: look for Bluetooth devices (Android's own switcher connects or pairs them).
            Column(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.textPrimary.copy(alpha = 0.06f))
                    .clickable(role = Role.Button) {
                        if (!btGranted && Build.VERSION.SDK_INT >= 31) {
                            permission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else {
                            openSystemOutputSwitcher(context)
                            onDismiss()
                        }
                    }
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Rounded.BluetoothSearching, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(4.dp))
                Text("Buscar dispositivos Bluetooth", style = MaterialTheme.typography.labelMedium, color = colors.textPrimary)
            }
        }
    }
}

/**
 * The device the music plays on: its name, a small badge, what plays (with moving bars) and its
 * icon. The arrow opens its volume and, for another device, «Desconectar».
 */
@Composable
private fun CurrentDeviceCard(
    name: String,
    badge: String?,
    icon: ImageVector,
    title: String?,
    playing: Boolean,
    remote: com.rubengb.kalena.connect.ConnectDevice?,
    onRemoteVolume: (Int) -> Unit,
    onDisconnect: () -> Unit,
) {
    val colors = Sonora.colors
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val arrow by animateFloatAsState(if (expanded) 90f else 0f, (if (com.rubengb.kalena.ui.theme.Sonora.visual.material) com.rubengb.kalena.ui.theme.Expressive.fastSpatial() else tween(220)), label = "connectArrow")
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(colors.textPrimary.copy(alpha = 0.07f))
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Ocultar opciones" else "Ver volumen y opciones") { expanded = !expanded }
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .animateContentSize((if (com.rubengb.kalena.ui.theme.Sonora.visual.material) com.rubengb.kalena.ui.theme.Expressive.size() else tween(220))),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    badge?.let {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(colors.textPrimary.copy(alpha = 0.1f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.padding(start = 2.dp).size(24.dp).rotate(arrow),
                    )
                }
                Spacer(Modifier.height(2.dp))
                if (title != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EqualizerBars(playing, colors.accent)
                        Spacer(Modifier.width(6.dp))
                        Text(title, style = MaterialTheme.typography.bodySmall, color = colors.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    Text("Sin música ahora mismo", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Icon(icon, contentDescription = null, tint = colors.accent, modifier = Modifier.size(34.dp))
        }
        if (expanded) {
            if (remote != null) {
                var volume by remember(remote.sessionId) { mutableStateOf((remote.volume ?: 50) / 100f) }
                VolumeRow(volume, onChange = { volume = it }, onDone = { onRemoteVolume((volume * 100).toInt()) }, label = "Volumen de $name")
                TextButton(onClick = onDisconnect, modifier = Modifier.align(Alignment.End)) {
                    Text("Desconectar", color = colors.accent)
                }
            } else {
                val audio = remember { context.getSystemService(AudioManager::class.java) }
                val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
                var volume by remember { mutableStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()) }
                VolumeRow(
                    volume,
                    onChange = {
                        // (The level there will really be, not one in between.)
                        volume = (it * max).roundToInt() / max.toFloat()
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * max).roundToInt(), 0)
                    },
                    onDone = {},
                    label = "Volumen de $name",
                )
            }
        }
    }
}

@Composable
private fun VolumeRow(value: Float, onChange: (Float) -> Unit, onDone: () -> Unit, label: String) {
    val colors = Sonora.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = colors.textSecondary)
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { contentDescription = label },
            colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent),
        )
    }
}

/** Three small bars that move while the music plays (still when paused or with less motion). */
@Composable
private fun EqualizerBars(playing: Boolean, color: Color) {
    val animate = playing && !Sonora.visual.reduceMotion
    val transition = rememberInfiniteTransition(label = "connectBars")
    val heights = listOf(0.55f to 520, 1f to 430, 0.75f to 610).mapIndexed { i, (rest, period) ->
        if (animate) {
            transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(period, delayMillis = i * 60, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "bar$i",
            ).value
        } else rest
    }
    Canvas(Modifier.size(width = 12.dp, height = 11.dp)) {
        val barWidth = size.width / 4.2f
        heights.forEachIndexed { i, h ->
            val x = i * (barWidth * 1.6f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height * (1f - h)),
                size = Size(barWidth, size.height * h),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}

internal fun connectIcon(device: com.rubengb.kalena.connect.ConnectDevice): ImageVector {
    val name = device.name.lowercase()
    return when {
        !device.isKalena && device.client?.contains("web", ignoreCase = true) == true -> Icons.Rounded.Computer
        "tab" in name || "pad" in name -> Icons.Rounded.TabletAndroid
        "tv" in name -> Icons.Rounded.Tv
        device.isKalena -> Icons.Rounded.PhoneAndroid
        else -> Icons.Rounded.Devices
    }
}

/** Icon of a device of the user's for the player's «Sonando en …» chip. */
fun connectDeviceIcon(device: com.rubengb.kalena.connect.ConnectDevice): ImageVector = connectIcon(device)

internal fun shortLabel(kind: OutputKind): String = when (kind) {
    OutputKind.WIRED -> "Cable"
    OutputKind.USB -> "USB"
    else -> kind.label
}

/** Bluetooth headphones and speakers carry whose they are: «Buds4 de Rubén». */
internal fun btName(name: String, kind: OutputKind, owner: String?): String =
    if (kind == OutputKind.BLUETOOTH) com.rubengb.kalena.data.jellyfin.DeviceNames.withOwner(name, owner) else name

/** A place the music can go: a simple row with its icon, as in Spotify Connect. */
@Composable
private fun ConnectRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    val colors = Sonora.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = if (subtitle == null) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

internal fun iconFor(kind: OutputKind): ImageVector = when (kind) {
    OutputKind.SPEAKER -> Icons.Rounded.PhoneAndroid
    OutputKind.WIRED -> Icons.Rounded.Headphones
    OutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
    OutputKind.USB -> Icons.Rounded.Usb
    OutputKind.HDMI -> Icons.Rounded.Tv
    else -> Icons.Rounded.Cable
}

internal fun connectedOutputs(context: Context): List<OutputOption> {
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

internal fun hasBluetoothPermission(context: Context): Boolean =
    Build.VERSION.SDK_INT < 31 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
internal fun bondedAudioDevices(context: Context): List<String> = try {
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
