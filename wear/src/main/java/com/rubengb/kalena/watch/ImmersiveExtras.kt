package com.rubengb.kalena.watch

import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.Tablet
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearItem
import com.rubengb.kalena.wearlink.WearKind
import com.rubengb.kalena.wearlink.WearState
import kotlinx.coroutines.delay

/*
 * Inmersivo on the watch, 1.8.0 (Rubén, 21-oct, from Spotify's watch app, in Kalena's look):
 *  - moving in the song with a big ring over the whole screen;
 *  - the button of where it sounds (its icon changes with the device) and the list of outputs;
 *  - «Añadir a lista»: the song in favourites and playlists, ticked, and «Hecho»;
 *  - the start by sections, with «Buscar» and «Biblioteca» on top.
 */

// ----------------------------------------------------------------------------- Big ring

/**
 * While the ring around play is dragged (Inmersivo, 1.8.0): a big ring over the whole screen,
 * the cover blurred and darkened behind, the song's progress in the cover's colour with a white dot
 * where it will jump to, and in the middle only that time, big. It
 * grows in softly (at once with «Reducir movimiento»).
 */
@Composable
fun BigSeekRing(ui: WatchUi, targetMs: Long, durationMs: Long, tone: Color = WatchColors.Accent) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val still = remember { reduceMotion(context) }
    val grow = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(BIG_RING_IN_MS, easing = FastOutSlowInEasing)) }
    val progress = if (durationMs > 0) (targetMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { alpha = grow.value }
            .semantics { stateDescription = "${clock(targetMs)} de ${clock(durationMs)}" },
        contentAlignment = Alignment.Center,
    ) {
        Backdrop(ui)
        val stroke = 10.dp
        Canvas(
            Modifier.fillMaxSize().padding(10.dp).graphicsLayer {
                val s = 0.82f + 0.18f * grow.value
                scaleX = s
                scaleY = s
            },
        ) {
            val s = stroke.toPx()
            val d = size.minDimension - s
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            drawArc(Color.White.copy(alpha = 0.55f), 0f, 360f, false, topLeft, Size(d, d), style = Stroke(s))
            if (progress > 0.001f) {
                drawArc(tone, -90f, 360f * progress, false, topLeft, Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
            }
            // No white dot at the end (Jorge, 10-nov).
        }
        // Only the time it will jump to, big (Rubén, 21-oct: not the song's length under it).
        Text(clock(targetMs), style = kalenaStyle(44.sp), color = Color.White)
    }
}

private const val BIG_RING_IN_MS = 180

/** The cover blurred and darkened (or its colour), behind a screen of its own. */
@Composable
private fun Backdrop(ui: WatchUi, dark: Float = 0.74f) {
    // Material: the cover's own colour, as the phone's player, not a blur.
    if (WatchLook.material) {
        val t = WatchLook.tones
        return Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(t.ground, t.deep))))
    }
    val art = ui.shownArt
    if (art != null) {
        Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().blur(24.dp))
    } else {
        Box(Modifier.fillMaxSize().background(ui.state?.artColor?.let { Color(it) } ?: WatchColors.Surface))
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dark)))
}

// ----------------------------------------------------------------------------- Outputs

/** Where the music sounds now, as one of [Output]. */
enum class Output { PHONE, HEADPHONES, SPEAKER, WATCH, TABLET, TV, COMPUTER, OTHER }

/**
 * The device the music comes out of (1.8.0): the watch's speaker, a Bluetooth speaker or
 * headphones of the phone (by their name: a speaker when it says so), or the phone itself.
 */
internal fun outputOf(state: WearState?): Output {
    // Another device controlled from the phone (Kalena Connect, 21-oct, 2B).
    if (state?.device != null) return kindOutput(state.deviceKind)
    val name = state?.output ?: return Output.PHONE
    if (name == WatchSpeaker.ON_WATCH) return Output.WATCH
    // By whole words: «car» is not in «Oscar's Buds».
    val words = name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).toSet()
    return if (SPEAKER_WORDS.any { it in words }) Output.SPEAKER else Output.HEADPHONES
}

private val SPEAKER_WORDS = listOf("speaker", "altavoz", "echo", "soundbar", "barra", "jbl", "boom", "flip", "charge", "sonos", "home", "tv", "car", "coche")

/** A device of [WearDevice.kind] as one of [Output] (its icon). */
internal fun kindOutput(kind: String?): Output = when (kind) {
    "phone" -> Output.PHONE
    "tablet" -> Output.TABLET
    "tv" -> Output.TV
    "computer" -> Output.COMPUTER
    "speaker" -> Output.SPEAKER
    else -> Output.OTHER
}

internal fun outputIcon(output: Output): ImageVector = when (output) {
    Output.WATCH -> Icons.Rounded.Watch
    Output.HEADPHONES -> Icons.Rounded.Headphones
    Output.SPEAKER -> Icons.Rounded.Speaker
    Output.PHONE -> Icons.Rounded.PhoneAndroid
    Output.TABLET -> Icons.Rounded.Tablet
    Output.TV -> Icons.Rounded.Tv
    Output.COMPUTER -> Icons.Rounded.Computer
    Output.OTHER -> Icons.Rounded.Cast
}

/** «Este móvil», «Este reloj», the other device's name or the Bluetooth device's. */
internal fun outputName(state: WearState?): String = when {
    state?.device != null -> state.device!!
    outputOf(state) == Output.WATCH -> "Este reloj"
    outputOf(state) == Output.PHONE -> "Este móvil"
    else -> state?.output ?: "Este móvil"
}

/**
 * The button of where it sounds on the controls (Inmersivo, 1.8.0, Rubén: «un icono diferente
 * según el dispositivo»): the device, with the volume's small wave in a corner.
 */
@Composable
fun OutputButton(state: WearState?, size: Dp, background: Color = WatchColors.Surface, tint: Color? = null, onClick: () -> Unit) {
    val output = outputOf(state)
    Box(
        Modifier.size(size).clip(CircleShape).background(background)
            .clickable(role = Role.Button, onClickLabel = "Elegir dónde suena") { onClick() }
            .semantics { contentDescription = "Suena en ${outputName(state)}" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(outputIcon(output), contentDescription = null, tint = tint ?: if (output == Output.PHONE) Color.White else WatchColors.Accent, modifier = Modifier.size(size * 0.48f))
        Icon(
            volumeIcon(state),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.align(Alignment.TopStart).padding(start = size * 0.1f, top = size * 0.1f).size(size * 0.22f),
        )
    }
}

/**
 * «Dónde suena» (Inmersivo, 1.8.0): on top, the device it sounds on now, with its volume (a
 * bar, «–» and «+», and the bezel); under it the outputs, «Este móvil» and «Este reloj», the one
 * in use in Kalena's green with a tick. Touching the other one takes the music there, from the
 * same song and moment.
 */
@Composable
fun OutputScreen(
    ui: WatchUi,
    onSet: (Int) -> Unit,
    /** The music to the watch's own speaker. */
    onWatch: () -> Unit,
    /**
     * «Reproducir en…» (21-oct, 2B): the music to the device [id] of [WatchUi.devices] (the phone
     * itself is [com.rubengb.kalena.wearlink.WearDevice.PHONE]), from the same point.
     */
    onPlayOn: (id: String) -> Unit,
) {
    val state = ui.state
    val max = state?.volumeMax?.takeIf { it > 0 } ?: 15
    var step by remember { mutableIntStateOf(state?.volumeStep ?: ((state?.volume ?: 0.5f) * max).toInt()) }
    var sent by remember { mutableIntStateOf(step) }
    var lastTouch by remember { mutableLongStateOf(0L) }
    LaunchedEffect(state?.volumeStep, state?.volume, state?.output, state?.volumeMax, state?.device) {
        val s = state ?: return@LaunchedEffect
        val now = s.volumeStep ?: s.volume?.let { (it * max).toInt() } ?: return@LaunchedEffect
        if (System.currentTimeMillis() - lastTouch > 700) {
            step = now
            sent = now
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(OUTPUT_SEND_MS)
            if (step != sent) {
                sent = step
                onSet(step)
            }
        }
    }
    val latest by rememberUpdatedState(step)
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { if (latest != sent) onSet(latest) } }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun set(next: Int) {
        val clamped = next.coerceIn(0, max)
        lastTouch = System.currentTimeMillis()
        if (clamped == step) return
        step = clamped
        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    var turned by remember { mutableFloatStateOf(0f) }
    val output = outputOf(state)
    // Galaxy (Jorge's list of 24-oct, G3): no volume panel on top (the volume is changed from its
    // own button on the controls); a small «Reproducir en», the devices in readable rows with the
    // one in use ticked in the cover's colour, and «Conectar un dispositivo» at the end.
    val galaxy = ui.galaxy
    val mark = if (!galaxy) WatchColors.Accent else
        ui.clock?.vivid?.takeIf { ui.art != null && ui.artKey == state?.artKey }?.let { androidx.compose.ui.graphics.lerp(Color(it), Color.White, 0.25f) }
            ?: state?.artColor?.let { androidx.compose.ui.graphics.lerp(Color(it), Color.White, 0.35f) } ?: WatchColors.Accent
    // Opens on the device's card, whole (not on the list under it, which cut its top off).
    val list = rememberScalingLazyListState(initialCenterItemIndex = 0)
    Box(Modifier.fillMaxSize()) {
        Backdrop(ui, dark = 0.8f)
        Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
            ScalingLazyColumn(
                state = list,
                // Galaxy, as Samsung's «Salida de audio» (Jorge, 11-nov): the devices in one card.
                verticalArrangement = Arrangement.spacedBy(if (galaxy) 0.dp else 4.dp),
                modifier = Modifier.fillMaxSize()
                    .onRotaryScrollEvent {
                        // Galaxy: the bezel scrolls the list (no volume here).
                        if (galaxy) return@onRotaryScrollEvent false
                        turned += it.verticalScrollPixels
                        if (kotlin.math.abs(turned) >= OUTPUT_ROTARY_PX) {
                            set(step + if (turned > 0) 1 else -1)
                            turned = 0f
                        }
                        true
                    }
                    .focusRequester(focus)
                    .focusable(),
            ) {
                if (galaxy) item {
                    Text("Reproducir en", style = kalenaStyle(18.sp), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 10.dp))
                }
                if (!galaxy) item {
                    // A dome at the top of the round screen, in Kalena's green (Rubén's video of 21-oct).
                    // Material: only the pieces, on the cover's colour.
                    val plain = WatchLook.material
                    val dome = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomStartPercent = 22, bottomEndPercent = 22)
                    Column(
                        Modifier.fillMaxWidth().then(if (plain) Modifier else Modifier.clip(dome)
                            .background(Brush.verticalGradient(listOf(WatchColors.Accent.copy(alpha = 0.32f), WatchColors.Accent.copy(alpha = 0.16f))))
                            .border(1.dp, WatchColors.Accent.copy(alpha = 0.3f), dome))
                            .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp)
                            .semantics { stateDescription = "Volumen al ${step * 100 / max} %" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(outputIcon(output), contentDescription = null, tint = WatchColors.Accent, modifier = Modifier.size(20.dp))
                        Text(
                            outputName(state),
                            style = kalenaStyle(15.sp),
                            color = WatchColors.Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(8.dp))
                        VolumeBar(step.toFloat() / max)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StepButton(Icons.Rounded.Remove, "Bajar el volumen") { set(step - 1) }
                            StepButton(Icons.Rounded.Add, "Subir el volumen") { set(step + 1) }
                        }
                    }
                }
                // Bluetooth headphones paired with the watch (Jorge's note of 21-oct, 2A): the watch's own settings.
                // Galaxy: at the end of the list (G3 of 24-oct).
                val connect: androidx.wear.compose.foundation.lazy.ScalingLazyListScope.() -> Unit = { item {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Row(
                        Modifier.then(if (galaxy) Modifier.padding(top = 14.dp).fillMaxWidth(0.82f) else Modifier.fillMaxWidth().fitRound())
                            .heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp))
                            .background(if (galaxy) Color(0xFF4A4A4E) else if (WatchLook.material) Color.White.copy(alpha = 0.12f) else WatchColors.Surface)
                            .clickable(role = Role.Button, onClickLabel = "Conectar unos auriculares al reloj") {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (!galaxy) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            if (galaxy) "Emparejar nuevo dispositivo" else "Conectar un dispositivo",
                            style = kalenaStyle(14.sp),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                        )
                    }
                } }
                if (!galaxy) connect()
                // The phone and the other devices of Kalena Connect, then the watch (21-oct, 2B).
                val onWatchNow = output == Output.WATCH
                val devices = ui.devices ?: listOf(com.rubengb.kalena.wearlink.WearDevice(com.rubengb.kalena.wearlink.WearDevice.PHONE, "Este móvil", "phone", active = state?.device == null))
                val rows = devices.size + 1
                fun place(i: Int) = if (!galaxy) null else when {
                    rows == 1 -> RowPlace.ONLY
                    i == 0 -> RowPlace.FIRST
                    i == rows - 1 -> RowPlace.LAST
                    else -> RowPlace.MIDDLE
                }
                items(devices.size, key = { "d:${devices[it].id}" }) { i ->
                    val d = devices[i]
                    val phone = d.id == com.rubengb.kalena.wearlink.WearDevice.PHONE
                    val active = d.active && !onWatchNow
                    OutputRow(
                        if (phone) Icons.Rounded.PhoneAndroid else outputIcon(kindOutput(d.kind)),
                        d.name,
                        // The phone's Bluetooth headphones or speaker, under it.
                        if (phone) state?.output?.takeIf { state.device == null && (output == Output.HEADPHONES || output == Output.SPEAKER) } else null,
                        active = active,
                        activeColor = mark,
                        place = place(i),
                    ) { if (!active) onPlayOn(d.id) }
                }
                if (ui.devices == null && !galaxy) item { Hint("Buscando dispositivos…") }
                item {
                    OutputRow(Icons.Rounded.Watch, "Este reloj", "Su altavoz", active = onWatchNow, activeColor = mark, place = place(rows - 1)) {
                        if (!onWatchNow) onWatch()
                    }
                }
                if (ui.devices == null && galaxy) item { Hint("Buscando dispositivos…") }
                if (galaxy) connect()
            }
        }
    }
}

private const val OUTPUT_SEND_MS = 250L
private const val OUTPUT_ROTARY_PX = 40f

@Composable
private fun VolumeBar(level: Float) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val still = remember { reduceMotion(context) }
    val shown by androidx.compose.animation.core.animateFloatAsState(
        level,
        if (still) androidx.compose.animation.core.snap() else tween(160),
        label = "volumeBar",
    )
    Box(Modifier.fillMaxWidth(0.82f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.2f))) {
        Box(Modifier.fillMaxWidth(shown.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(3.dp)).background(WatchColors.Accent))
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 60.dp, height = 40.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.12f))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** Where a row sits in Galaxy's card of devices (null: a row on its own, Inmersivo). */
private enum class RowPlace { FIRST, MIDDLE, LAST, ONLY }

private fun RowPlace.shape(): RoundedCornerShape {
    val r = 26.dp
    return when (this) {
        RowPlace.FIRST -> RoundedCornerShape(topStart = r, topEnd = r)
        RowPlace.MIDDLE -> RoundedCornerShape(0.dp)
        RowPlace.LAST -> RoundedCornerShape(bottomStart = r, bottomEnd = r)
        RowPlace.ONLY -> RoundedCornerShape(r)
    }
}

@Composable
private fun OutputRow(icon: ImageVector, name: String, below: String?, active: Boolean, activeColor: Color = WatchColors.Accent, place: RowPlace? = null, onClick: () -> Unit) {
    val shape = place?.shape() ?: RoundedCornerShape(26.dp)
    Row(
        // The card keeps one width (not narrowed to the round screen row by row).
        Modifier.fillMaxWidth().then(if (place != null) Modifier else Modifier.fitRound()).heightIn(min = if (place != null) 58.dp else 52.dp).clip(shape)
            .then(if (place != null) Modifier.background(Color(0xFF262628)) else if (WatchLook.material) Modifier.background(if (active) activeColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)) else Modifier)
            .drawBehind {
                // A fine line between the card's rows, as Samsung's.
                if (place == RowPlace.MIDDLE || place == RowPlace.LAST) {
                    drawLine(Color.White.copy(alpha = 0.14f), Offset(18.dp.toPx(), 0f), Offset(size.width - 18.dp.toPx(), 0f), strokeWidth = 1.dp.toPx())
                }
            }
            .clickable(role = Role.RadioButton, onClickLabel = if (active) null else "Pasar la música aquí", onClick = onClick)
            .padding(horizontal = if (place != null) 18.dp else 12.dp, vertical = 6.dp)
            .semantics { stateDescription = if (active) "Suena aquí" else "" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (active) activeColor else Color.White, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = kalenaStyle(16.sp), color = if (active) activeColor else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            below?.let { Text(it, fontSize = 12.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        if (active) Icon(Icons.Rounded.Check, contentDescription = null, tint = activeColor, modifier = Modifier.size(20.dp))
    }
}

// ----------------------------------------------------------------------------- Añadir a lista

/**
 * «Añadir a lista» (1.8.0): favourites first (a heart in Kalena's green), then the playlists in
 * the phone's order with their covers; each with a circle that fills with a tick when the song is
 * there. Nothing changes until «Hecho».
 */
@Composable
fun SaveScreen(ui: WatchUi, onToggle: (playlistId: String?) -> Unit, onDone: () -> Unit) {
    val sheet = ui.saving
    val list = rememberScalingLazyListState()
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { Text("Añadir a lista", style = kalenaStyle(20.sp)) }
            sheet?.title?.let { title ->
                item { Text(title, fontSize = 13.sp, color = WatchColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            val saved = sheet?.saved
            if (saved == null) {
                items(4) { SkeletonRow() }
            } else {
                if (saved.favoritesOn) {
                    item(key = "fav") {
                        SaveRow(
                            tile = {
                                Box(
                                    Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                        .background(if (WatchLook.material) androidx.compose.ui.graphics.SolidColor(WatchColors.Accent) else Brush.linearGradient(listOf(WatchColors.Logo, WatchColors.Accent))),
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Favorite, contentDescription = null, tint = if (WatchLook.material) WatchColors.OnAccent else Color.White, modifier = Modifier.size(22.dp)) }
                            },
                            name = "Favoritos",
                            checked = sheet.favorite,
                        ) { onToggle(null) }
                    }
                }
                items(saved.playlists, key = { "s:${it.id}" }) { p ->
                    SaveRow(tile = { ItemTile(WearKind.PLAYLIST, p.id, size = 44.dp) }, name = p.name, checked = p.id in sheet.inside) { onToggle(p.id) }
                }
            }
            item {
                Box(
                    Modifier.padding(top = 6.dp).clip(RoundedCornerShape(24.dp)).background(if (WatchLook.material) WatchColors.Accent else Color.White)
                        .alpha(if (saved == null || sheet.busy) DIMMED else 1f)
                        .clickable(enabled = saved != null && !sheet.busy, role = Role.Button, onClick = onDone)
                        .padding(horizontal = 28.dp, vertical = 10.dp),
                ) { Text("Hecho", color = WatchColors.OnAccent, fontSize = 16.sp) }
            }
        }
    }
}

@Composable
private fun SaveRow(tile: @Composable () -> Unit, name: String, checked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fitRound().heightIn(min = 54.dp)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics { stateDescription = if (checked) "Está" else "No está" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tile()
        Spacer(Modifier.width(10.dp))
        FitText(name, style = kalenaStyle(16.sp), color = Color.White, minSize = 13.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(6.dp))
        CheckCircle(checked)
    }
}

/** A circle that fills with Kalena's green and a tick (a short pop, none with «Reducir movimiento»). */
@Composable
private fun CheckCircle(checked: Boolean) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val still = remember { reduceMotion(context) }
    val pop = remember { Animatable(1f) }
    var first by remember { androidx.compose.runtime.mutableStateOf(true) }
    LaunchedEffect(checked) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (still) return@LaunchedEffect
        pop.snapTo(0.7f)
        pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 600f))
    }
    Box(
        Modifier.size(26.dp).graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        }.clip(CircleShape)
            .then(if (checked) Modifier.background(WatchColors.Accent) else Modifier.border(2.dp, Color.White.copy(alpha = 0.55f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = WatchColors.OnAccent, modifier = Modifier.size(18.dp))
    }
}

// ----------------------------------------------------------------------------- Start by sections

/** «Buscar» and «Biblioteca», side by side at the top of the start (1.8.0). */
@Composable
fun StartShortcuts(onSearch: () -> Unit, onLibrary: () -> Unit) {
    Row(Modifier.padding(top = 6.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Shortcut(Icons.Rounded.Search, "Buscar", onSearch)
        Shortcut(Icons.Rounded.LibraryMusic, "Biblioteca", onLibrary)
    }
}

@Composable
private fun Shortcut(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 64.dp, height = 48.dp).clip(RoundedCornerShape(24.dp)).background(WatchColors.Surface)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(24.dp)) }
}

/** A section's title on the start, in Kalena's font, centred. */
@Composable
fun SectionTitle(title: String) {
    Text(
        title,
        style = kalenaStyle(17.sp),
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 2.dp),
    )
}

/**
 * «Tu biblioteca» (Rubén's video of 21-oct): Descargas, Listas, Artistas and Álbumes, each with
 * its icon; each opens its own list.
 */
@Composable
fun LibraryScreen(ui: WatchUi, onDownloads: () -> Unit, onPlaylists: () -> Unit, onArtists: () -> Unit, onAlbums: () -> Unit) {
    val list = rememberScalingLazyListState()
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { Icon(Icons.Rounded.LibraryMusic, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp)) }
            item { Text("Tu biblioteca", style = kalenaStyle(20.sp)) }
            item { MenuRow(Icons.Rounded.DownloadForOffline, "Descargas", ui.downloads.lists.size.takeIf { it > 0 }?.toString(), onDownloads) }
            item { MenuRow(Icons.Rounded.MusicNote, "Listas", null, onPlaylists) }
            item { MenuRow(Icons.Rounded.Person, "Artistas", null, onArtists) }
            item { MenuRow(Icons.Rounded.Album, "Álbumes", null, onAlbums) }
        }
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, count: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().fitRound().heightIn(min = 54.dp).clip(RoundedCornerShape(if (WatchLook.material) 20.dp else 27.dp))
            .then(if (WatchLook.material) Modifier.background(WatchColors.Surface) else Modifier)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        FitText(label, style = kalenaStyle(18.sp), color = Color.White, minSize = 13.sp, modifier = Modifier.weight(1f))
        count?.let { Text(it, fontSize = 13.sp, color = WatchColors.TextSecondary) }
    }
}

/** A list of the library with its icon and title on top ([header]). */
@Composable
private fun ListHeader(icon: ImageVector, title: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(title, style = kalenaStyle(20.sp))
    }
}

/** «Listas»: every playlist, in the phone's order. */
@Composable
fun PlaylistsScreen(ui: WatchUi, onOpen: (WearItem) -> Unit, onRetry: () -> Unit) {
    val list = rememberScalingLazyListState()
    val state = ui.state
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { ListHeader(Icons.Rounded.MusicNote, "Listas") }
            val playlists = ui.playlists
            when {
                ui.problem != null && playlists == null -> item { Problem(ui.problem, onRetry) }
                playlists == null -> items(4) { SkeletonRow() }
                playlists.isEmpty() -> item { Hint("No tienes playlists todavía.") }
                else -> items(playlists, key = { "l:${it.id}" }) { p ->
                    val item = WearItem(WearKind.PLAYLIST, p.id, p.name, p.songCount?.let(::songsLabel))
                    val here = state?.contextKind == WearKind.PLAYLIST && state.contextId == p.id
                    ItemRow(item = item, playing = here, downloaded = ui.downloads.isDownloaded(item.kind, item.id), onClick = { onOpen(item) })
                }
            }
        }
    }
}

/** «Descargas»: the playlists and albums kept on the watch. */
@Composable
fun DownloadsScreen(ui: WatchUi, onOpen: (WearItem) -> Unit) {
    val list = rememberScalingLazyListState()
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { ListHeader(Icons.Rounded.DownloadForOffline, "Descargas") }
            val kept = ui.downloads.asItems()
            if (kept.isEmpty()) item { Hint("Nada descargado. Abre una playlist o un álbum y pulsa «Descargar».") }
            else items(kept, key = { "k:${it.kind}:${it.id}" }) { item -> ItemRow(item = item, playing = false, onClick = { onOpen(item) }) }
        }
    }
}

/** «Artistas» or «Álbumes» of the library, A–Z, page by page as the list goes down. */
@Composable
fun LibraryListScreen(ui: WatchUi, artists: Boolean, onOpen: (WearItem) -> Unit, onMore: () -> Unit) {
    val list = rememberScalingLazyListState()
    val content = ui.libraryList
    val nearEnd by remember {
        androidx.compose.runtime.derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index >= list.layoutInfo.totalItemsCount - 5 } == true }
    }
    LaunchedEffect(nearEnd, content?.items?.size) { if (nearEnd) onMore() }
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { ListHeader(if (artists) Icons.Rounded.Person else Icons.Rounded.Album, if (artists) "Artistas" else "Álbumes") }
            val items = content?.items.orEmpty()
            items(items, key = { "b:${it.kind}:${it.id}" }) { item ->
                ItemRow(item = item, playing = false, downloaded = ui.downloads.isDownloaded(item.kind, item.id), onClick = { onOpen(item) })
            }
            if (content == null || content.loading) items(if (items.isEmpty()) 4 else 2) { SkeletonRow() }
            else if (content.total == 0) item { Hint(if (artists) "No hay artistas." else "No hay álbumes.") }
        }
    }
}
