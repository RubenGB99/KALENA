package com.rubengb.kalena.ui.player

import android.Manifest
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.player.audio.OutputKind
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import kotlin.math.roundToInt

/** A place the music can sound: this device's outputs, the user's other devices, the paired Bluetooth ones. */
internal data class OutputPlace(
    val key: String,
    val icon: ImageVector,
    val name: String,
    /** What it is, in a word: «Bluetooth», «Kalena», «Vinculado». */
    val kind: String?,
    val active: Boolean,
    /** Choosing it takes one to Android's own list (only it can connect a paired device). */
    val leaves: Boolean = false,
    /** Another device of the user's (it can be disconnected). */
    val far: Boolean = false,
    val pick: () -> Unit,
)

/** Everything the output card shows and does (3.16.15). The same places as Kalena Connect's sheet, which Galaxy keeps. */
internal class OutputPlaces(
    val places: List<OutputPlace>,
    /** 0–1, of the place that sounds. */
    val volume: Float,
    /** [done]: the finger is up (another device is told only then). */
    val setVolume: (value: Float, done: Boolean) -> Unit,
    /** Stops following another device; null when it sounds here. */
    val disconnect: (() -> Unit)?,
    /** Looks for another one: Android's list. Whether the card closes. */
    val connectOther: () -> Boolean,
    /** False: the other device has not said its volume. */
    val volumeKnown: Boolean = true,
    /** The music is on its way from one device to another. */
    val moving: Boolean = false,
    /** Null: no music. */
    val playing: Boolean? = true,
    /** Said when there is no other device of the user's. */
    val hint: String? = null,
    /** How many levels its volume has; 0: any. */
    val steps: Int = 0,
)

/** Made-up places, for the tests and the pictures. */
internal val LocalOutputPlaces = staticCompositionLocalOf<OutputPlaces?> { null }

@Composable
internal fun rememberOutputPlaces(): OutputPlaces {
    LocalOutputPlaces.current?.let { return it }
    val context = LocalContext.current
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val connect = container.connect
    val diagnostics by container.playerState.diagnostics.collectAsStateWithLifecycle()
    val preferred by container.playerState.preferredOutput.collectAsStateWithLifecycle()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val others by connect.devices.collectAsStateWithLifecycle()
    val remote by connect.controlling.collectAsStateWithLifecycle()
    val moving by connect.moving.collectAsStateWithLifecycle()
    val off by connect.off.collectAsStateWithLifecycle()
    val player by container.player.state.collectAsStateWithLifecycle()
    val owner = settings.localDisplayName ?: container.identity.ownerName
    var refresh by remember { mutableIntStateOf(0) }
    val outputs = remember(refresh) { connectedOutputs(context) }
    var granted by remember { mutableStateOf(hasBluetoothPermission(context)) }
    val bonded = remember(refresh, granted) { if (granted) bondedAudioDevices(context) else emptyList() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        // (Without it too, Android's own list can connect them.)
        if (!ok) { messenger.show("Sin ese permiso Kalena no puede ver tus dispositivos Bluetooth vinculados"); openSystemOutputSwitcher(context) }
    }
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    fun here() = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
    DisposableEffect(Unit) {
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { refresh++ }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { refresh++ }
        }
        audio.registerAudioDeviceCallback(callback, null)
        onDispose { audio.unregisterAudioDeviceCallback(callback) }
    }
    var looked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { while (true) { connect.refresh(); looked = true; kotlinx.coroutines.delay(3_000) } }

    val current = diagnostics.device
    fun isActive(o: OutputOption) = when {
        remote != null -> false
        preferred != null -> preferred == o.id
        current == null -> o.kind == OutputKind.SPEAKER && outputs.none { it.kind != OutputKind.SPEAKER }
        else -> current.kind == o.kind && (o.kind == OutputKind.SPEAKER || current.name == null || current.name.equals(o.name, ignoreCase = true))
    }
    val followed = remote
    // Through something not in the list (hearing aids, a TV…): said too, never no place at all.
    val none = followed == null && outputs.none { isActive(it) }
    val unlisted = current?.takeIf { none && it.kind != OutputKind.SPEAKER && outputs.none { o -> o.kind == it.kind } }
    // Not sure which of them: the one most like what it says.
    val likely = when {
        !none || unlisted != null -> null
        current == null -> outputs.firstOrNull { it.kind != OutputKind.SPEAKER } ?: outputs.firstOrNull()
        else -> outputs.firstOrNull { it.kind == current.kind } ?: outputs.firstOrNull { it.kind == OutputKind.SPEAKER }
    }
    val places = buildList {
        outputs.sortedBy { if (it.kind == OutputKind.SPEAKER) 0 else 1 }.forEach { o ->
            val speaker = o.kind == OutputKind.SPEAKER
            add(OutputPlace(
                "o${o.id}", if (speaker) (if (connect.isTablet) Icons.Rounded.TabletAndroid else Icons.Rounded.PhoneAndroid) else iconFor(o.kind),
                if (speaker) connect.thisDeviceLabel else btName(o.name, o.kind, owner), if (speaker) null else shortLabel(o.kind), isActive(o) || o == likely,
                // (Asked while the music is still leaving for another device: it comes back once there. And the
                // speaker by its name if there is another output, which Android would choose.)
            ) { if (followed != null || connect.moving.value > 0) connect.bringHere(if (speaker && preferred == null && outputs.all { it.kind == OutputKind.SPEAKER }) null else o.id) else container.player.setOutputDevice(o.id) })
        }
        unlisted?.let { add(OutputPlace("now", iconFor(it.kind), it.name ?: shortLabel(it.kind), shortLabel(it.kind), true) {}) }
        if (followed == null && preferred != null) add(OutputPlace("auto", Icons.Rounded.AutoMode, "Automático", "Android", false) { container.player.setOutputDevice(null) })
        // The one followed, even if the list has not brought it yet.
        val rest = others.filterNot { d -> followed != null && (if (followed.deviceId != null && d.deviceId != null) followed.deviceId == d.deviceId else followed.sessionId == d.sessionId) }
        (listOfNotNull(followed) + rest).forEach { d ->
            add(OutputPlace("c${d.deviceId ?: d.sessionId}", connectIcon(d), d.name, if (d !== followed && d.isPlaying && !d.isStale) "En uso" else if (d.isKalena) "Kalena" else d.client ?: "Jellyfin", d === followed, far = true) { connect.moveTo(d) })
        }
        if (followed == null) bonded.filter { n -> outputs.none { it.name.equals(n, ignoreCase = true) } }.forEach { n ->
            add(OutputPlace("b$n", Icons.Rounded.Bluetooth, btName(n, OutputKind.BLUETOOTH, owner), "Vinculado", false, leaves = true) {
                openSystemOutputSwitcher(context)
                messenger.show("Elige «$n» en el selector de Android para conectarlo")
            })
        }
    }
    // The volume as it is (the phone's own keys move it too), unless a finger has it.
    var volume by remember(followed?.sessionId) { mutableStateOf(followed?.let { (it.volume ?: 50) / 100f } ?: here()) }
    var held by remember { mutableStateOf(false) }
    val far by rememberUpdatedState(followed)
    LaunchedEffect(followed?.sessionId) { while (true) { if (!held && far == null) volume = here(); kotlinx.coroutines.delay(400) } }
    // What was just asked of the other device holds until it has had time to say so itself (a reading from before put it back).
    var told by remember(followed?.sessionId) { mutableIntStateOf(0) }
    var settled by remember(followed?.sessionId) { mutableStateOf(true) }
    LaunchedEffect(told) { if (told > 0) { kotlinx.coroutines.delay(5_000); settled = true } }
    LaunchedEffect(followed?.volume, settled, held) { if (!held && settled) followed?.volume?.let { volume = it / 100f } }
    return OutputPlaces(
        places, volume,
        setVolume = { v, done ->
            held = !done
            // (A drag begun on one device never ends on another.)
            if (far?.sessionId != followed?.sessionId) return@OutputPlaces
            // (Here, the level there will really be.)
            volume = if (far == null) (v * max).roundToInt() / max.toFloat() else v
            if (far != null) { settled = false; told++ }
            if (far == null) audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * max).roundToInt(), 0)
            else if (done) connect.setRemoteVolume((v * 100).roundToInt())
        },
        disconnect = followed?.let { { connect.disconnect() } },
        connectOther = {
            if (!granted && Build.VERSION.SDK_INT >= 31) { permission.launch(Manifest.permission.BLUETOOTH_CONNECT); false }
            else { openSystemOutputSwitcher(context); true }
        },
        steps = if (followed == null) max else 0,
        volumeKnown = followed == null || followed.volume != null || told > 0,
        moving = moving > 0,
        playing = if (player.current == null) null else player.isPlaying || player.playWhenReady && player.isBuffering,
        hint = when {
            followed != null || others.isNotEmpty() || !looked -> null
            off -> "Kalena Connect está apagado en el coche: enciéndelo allí para ver tus otros aparatos."
            else -> "Abre Kalena con tu cuenta en otro móvil o tablet y aparecerá aquí."
        },
    )
}
