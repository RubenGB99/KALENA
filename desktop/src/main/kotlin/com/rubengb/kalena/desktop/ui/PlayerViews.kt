package com.rubengb.kalena.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.data.LyricLine
import com.rubengb.kalena.desktop.data.Song
import com.rubengb.kalena.desktop.data.clock
import com.rubengb.kalena.desktop.player.PlayerState
import com.rubengb.kalena.desktop.player.Repeat
import kotlin.math.roundToInt

/** What the panel and the full player show at the top: «REPRODUCIENDO DESDE» and where from. */
@Composable
fun PlayingFrom(state: PlayerState, small: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("REPRODUCIENDO DESDE", color = Color.White.copy(alpha = 0.78f), fontSize = if (small) 10.sp else 11.sp, letterSpacing = 0.6.sp)
        Text(state.context?.title ?: "Tu biblioteca", color = Color.White, fontSize = if (small) 13.sp else 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The background of the panel and of the full player: glows (Galaxy) or Material's tonal surfaces. */
@Composable
fun PlayerBackdrop(app: AppState, song: Song?, accent: Color, full: Boolean) {
    val look = LocalLook.current
    // Clipped: the blurred cover never spills over the window's bar.
    Box(Modifier.fillMaxSize().clipToBounds().background(if (full) look.background else look.panel)) {
        if (look.galaxy) {
            if (full) Glows(accent, Glow(0.25f, 0.2f, 0.62f, 0.5f), Glow(0.55f, 0.85f, 0.45f, 0.25f), Glow(0.85f, 0.05f, 0.4f, 0.35f))
            else Glows(accent, Glow(0.4f, 0.28f, 0.75f, 0.48f), Glow(0.75f, 0.68f, 0.5f, 0.2f))
        } else {
            // Material: its tonal surfaces, the cover's colours (no blurred picture): the panel a
            // container, the full player the surface with primary-container coming down from the top.
            val scheme = look.scheme
            if (scheme != null) {
                Box(Modifier.fillMaxSize().background(if (full) scheme.surface else scheme.surfaceContainer))
                if (full) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to scheme.primaryContainer.copy(alpha = 0.55f), 0.6f to Color.Transparent)))
            }
        }
    }
}

/** Shuffle, previous, play / pause, next, repeat (the sizes of the panel or the full player). */
@Composable
fun Transport(app: AppState, state: PlayerState, side: Dp, main: Dp, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val p = app.player ?: return
    val scheme = look.scheme
    if (scheme != null) {
        // Material: the phone's button group between shuffle and repeat.
        Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            MaterialExtraButton(scheme, Icons.Rounded.Shuffle, if (state.shuffle) "Desactivar aleatorio" else "Aleatorio", state.shuffle, p::toggleShuffle, size = 44.dp)
            MaterialButtonGroup(scheme, state.playing, state.current != null, p::previous, p::togglePause, p::next, scale = main.value / 98f)
            MaterialExtraButton(scheme, if (state.repeat == Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                when (state.repeat) { Repeat.OFF -> "Repetir"; Repeat.ALL -> "Repetir una"; Repeat.ONE -> "No repetir" }, state.repeat != Repeat.OFF, p::cycleRepeat, size = 44.dp)
        }
        return
    }
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.Rounded.Shuffle, if (state.shuffle) "Desactivar aleatorio" else "Aleatorio", p::toggleShuffle, background = Color.Transparent,
            tint = if (state.shuffle) Color.White else Color.White.copy(alpha = 0.55f), size = 48.dp, iconSize = 22.dp)
        RoundButton(Icons.Rounded.SkipPrevious, "Anterior", p::previous, size = side, iconSize = side * 0.42f, background = look.sideButton)
        RoundButton(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.playing) "Pausa" else "Reproducir", p::togglePause,
            size = main, iconSize = main * 0.42f, background = look.playBackground, tint = look.playIcon, enabled = state.current != null)
        RoundButton(Icons.Rounded.SkipNext, "Siguiente", p::next, size = side, iconSize = side * 0.42f, background = look.sideButton)
        RoundButton(if (state.repeat == Repeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
            when (state.repeat) { Repeat.OFF -> "Repetir"; Repeat.ALL -> "Repetir una"; Repeat.ONE -> "No repetir" }, p::cycleRepeat,
            background = Color.Transparent, tint = if (state.repeat != Repeat.OFF) Color.White else Color.White.copy(alpha = 0.55f), size = 48.dp, iconSize = 22.dp)
    }
}

/** «Este equipo» with the volume beside it. */
@Composable
fun OutputRow(app: AppState, state: PlayerState, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // «Reproducir en» (Kalena Connect): the other devices, to send the music there or bring it here.
        var devicesOpen by remember { mutableStateOf(false) }
        Box {
            Row(
                Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                    .clickable(onClickLabel = "Reproducir en") { devicesOpen = true }
                    .pointerHoverIcon(androidx.compose.ui.input.pointer.PointerIcon.Hand)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val there = app.connect.controlled
                androidx.compose.material3.Icon(if (there != null) Icons.Rounded.Devices else Icons.Rounded.DesktopWindows, null,
                    tint = if (there != null) Fluent.accent else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                Text(there?.let { "Sonando en «${it.name}»" } ?: "Este equipo", color = if (there != null) Fluent.accent else Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
            }
            DropdownMenu(devicesOpen, onDismissRequest = { devicesOpen = false }, containerColor = Color(0xFF2C2C2C)) {
                ConnectItems(app, Fluent.accent) { devicesOpen = false }
            }
        }
        Box {
            val icon = when {
                state.volume == 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                state.volume < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
                else -> Icons.AutoMirrored.Rounded.VolumeUp
            }
            RoundButton(icon, "Volumen ${state.volume} %", { open = true }, size = 36.dp, iconSize = 18.dp, background = Color.Transparent, tint = Color.White.copy(alpha = 0.85f))
            DropdownMenu(open, onDismissRequest = { open = false }) {
                Row(Modifier.width(240.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = state.volume / 100f,
                        onValueChange = { app.player?.setVolume((it * 100).roundToInt()) },
                        onValueChangeFinished = { app.saveVolume(app.player?.state?.value?.volume ?: 100) },
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
                    )
                    Text("${state.volume}", color = Color.White, fontSize = 13.sp, modifier = Modifier.width(36.dp), textAlign = TextAlign.End)
                }
            }
        }
    }
}

/**
 * The panel at the right of the window (design «Ventana principal»): the cover, title, the bar,
 * the controls and «Este equipo». In Material, «Letra» and «Cola» open the full player there.
 */
@Composable
fun NowPlayingPanel(app: AppState, onFull: (tab: Int) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val state = LocalPlayerState.current
    val song = state.current
    val accent = look.accent(coverColour(app.images, song?.art))
    Box(modifier.clip(RoundedCornerShape(24.dp))) {
        PlayerBackdrop(app, song, accent, full = false)
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 14.dp)) {
            val cover = minOf(maxWidth - 68.dp, maxHeight - 420.dp, 300.dp).coerceAtLeast(120.dp)
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RoundButton(Icons.Rounded.ChevronRight, "Ocultar reproductor", { app.panelShown = false }, background = Color.Black.copy(alpha = 0.2f))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (song != null) PlayingFrom(state, small = true) }
                    RoundButton(Icons.Rounded.OpenInFull, "Pantalla completa", { onFull(0) }, iconSize = 18.dp, background = Color.Black.copy(alpha = 0.2f), enabled = song != null)
                }
                Spacer(Modifier.weight(0.4f))
                if (song == null) {
                    Text(app.playerProblem ?: "Elige una canción para empezar", color = look.textSecondary, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp))
                    Spacer(Modifier.weight(1f))
                    return@Column
                }
                Cover(app.images, song.art, 600, Modifier.size(cover).then(if (look.galaxy) Modifier.shadow(20.dp, RoundedCornerShape(18.dp)) else Modifier),
                    shape = RoundedCornerShape(if (look.galaxy) 18.dp else 28.dp), description = "Carátula de ${song.album ?: song.title}")
                Spacer(Modifier.weight(0.3f))
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Text(song.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artistLine, color = Color.White.copy(alpha = 0.72f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(10.dp))
                    SeekBar(state.positionMs, state.durationMs, state.playing, accent, look.galaxy, { app.player?.seek(it) }, still = look.reduceMotion)
                    Row(Modifier.fillMaxWidth()) {
                        Text(clock(state.positionMs), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text("-" + clock((state.durationMs - state.positionMs).coerceAtLeast(0)), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Transport(app, state, side = 58.dp, main = 78.dp, modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (!look.galaxy) {
                        RoundButton(Icons.Rounded.FormatQuote, "Letra", { onFull(0) }, background = Color.Transparent, modifier = Modifier.align(Alignment.CenterStart))
                        RoundButton(Icons.AutoMirrored.Rounded.QueueMusic, "Cola", { onFull(1) }, background = Color.Transparent, modifier = Modifier.align(Alignment.CenterEnd))
                    }
                    OutputRow(app, state)
                }
            }
        }
    }
}

/**
 * The player over the whole window (design «Reproductor completo»): the cover big at the left
 * with everything under it, and «Letra» / «Cola» at the right.
 */
@Composable
fun FullPlayer(app: AppState, startTab: Int) {
    val look = LocalLook.current
    val state = LocalPlayerState.current
    val song = state.current ?: run { app.fullPlayer = false; return }
    val accent = look.accent(coverColour(app.images, song.art))
    var tab by remember(startTab) { mutableIntStateOf(startTab) }
    Box(Modifier.fillMaxSize()) {
        PlayerBackdrop(app, song, accent, full = true)
        Row(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.width(720.dp).fillMaxHeight().padding(start = 24.dp, top = 16.dp, bottom = 16.dp)) {
                val cover = minOf(420.dp, maxHeight - 400.dp).coerceAtLeast(160.dp)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        RoundButton(Icons.Rounded.KeyboardArrowDown, "Cerrar reproductor", { app.fullPlayer = false }, background = Color.White.copy(alpha = 0.1f))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PlayingFrom(state, small = false) }
                        Box { SongMenu(app, song) }
                    }
                    Spacer(Modifier.weight(0.3f))
                    Cover(app.images, song.art, 900, Modifier.size(cover).then(if (look.galaxy) Modifier.shadow(30.dp, RoundedCornerShape(22.dp)) else Modifier),
                        shape = RoundedCornerShape(if (look.galaxy) 22.dp else 28.dp))
                    Spacer(Modifier.weight(0.25f))
                    Column(Modifier.width(560.dp)) {
                        Text(song.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artistLine, color = Color.White.copy(alpha = 0.72f), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(12.dp))
                        SeekBar(state.positionMs, state.durationMs, state.playing, accent, look.galaxy, { app.player?.seek(it) }, thickness = 7.dp, still = look.reduceMotion)
                        Row(Modifier.fillMaxWidth()) {
                            Text(clock(state.positionMs), color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
                            Spacer(Modifier.weight(1f))
                            Text("-" + clock((state.durationMs - state.positionMs).coerceAtLeast(0)), color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Transport(app, state, side = 66.dp, main = 90.dp, modifier = Modifier.width(500.dp))
                    Spacer(Modifier.weight(0.5f))
                    OutputRow(app, state)
                }
            }
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 40.dp, end = 40.dp, top = 24.dp, bottom = 24.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    listOf("Letra", "Cola").forEachIndexed { i, label ->
                        Column(Modifier.clickable { tab = i }.pointerHoverIcon(PointerIcon.Hand)) {
                            Text(label, color = if (tab == i) Color.White else Color.White.copy(alpha = 0.65f), fontSize = 16.sp,
                                fontWeight = if (tab == i) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.padding(vertical = 10.dp))
                            Box(Modifier.width(if (tab == i) (label.length * 9).dp else 0.dp).height(3.dp)
                                .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)).background(accent))
                        }
                    }
                }
                AnimatedContent(tab, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }) { t ->
                    if (t == 0) LyricsView(app, song, state, accent) else QueueView(app, state)
                }
            }
        }
    }
}

/** The lyrics of the song; synced ones follow the song (the line being sung bright) and a click jumps there. */
@Composable
fun LyricsView(
    app: AppState,
    song: Song,
    state: PlayerState,
    accent: Color,
    /** Galaxy on Windows (Windows list 2, G5): aligned to the right, as Amazon Music, in Windows' letters. */
    alignEnd: Boolean = false,
) {
    // A radio station (Windows list 3, point 9): no lyrics, and nothing asked of Jellyfin.
    if (com.rubengb.kalena.desktop.data.Radio.isRadio(song.id)) {
        Text("La radio en directo no tiene letra.", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, modifier = Modifier.padding(top = 24.dp))
        return
    }
    val lines by produceState<List<LyricLine>?>(null, song.id) { value = runCatching { app.jellyfin.lyrics(song.id) }.getOrDefault(emptyList()) }
    val l = lines
    when {
        l == null -> Text("Cargando la letra…", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, modifier = Modifier.padding(top = 24.dp))
        l.isEmpty() -> Text("Esta canción no tiene letra en Jellyfin.", color = Color.White.copy(alpha = 0.6f), fontSize = 15.sp, modifier = Modifier.padding(top = 24.dp))
        else -> {
            val synced = l.any { it.startMs != null }
            val current = if (synced) l.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= state.positionMs + 250 } else -1
            val list = rememberLazyListState()
            LaunchedEffect(current) { if (current >= 0) list.animateScrollToItem((current - 2).coerceAtLeast(0)) }
            ScrollList(app, Modifier.fillMaxSize().padding(top = 16.dp), state = list, keys = false) {
                itemsIndexed(l) { i, line ->
                    val bright = !synced || i == current
                    Text(
                        line.text.ifBlank { "♪" },
                        color = Color.White.copy(alpha = if (bright) 1f else if (i < current) 0.45f else 0.35f),
                        fontSize = if (alignEnd) 34.sp else 28.sp,
                        fontWeight = if (alignEnd) FontWeight.SemiBold else FontWeight.Bold,
                        fontFamily = if (alignEnd) Fluent.font else null,
                        lineHeight = if (alignEnd) 44.sp else 36.sp,
                        textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
                        modifier = (if (alignEnd) Modifier.fillMaxWidth() else Modifier).padding(vertical = 10.dp)
                            .then(if (synced && line.startMs != null) Modifier.clickable { app.player?.seek(line.startMs) }.pointerHoverIcon(PointerIcon.Hand) else Modifier),
                    )
                }
            }
        }
    }
}

/** «A CONTINUACIÓN»: the songs after this one; a click plays one, the handle moves it. */
@Composable
fun QueueView(app: AppState, state: PlayerState) {
    val look = LocalLook.current
    val upcoming = state.upcoming
    Column(Modifier.fillMaxSize()) {
        Text(
            "A CONTINUACIÓN" + (state.context?.title?.let { " · DE ${it.uppercase()}" } ?: ""),
            color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, letterSpacing = 0.5.sp, modifier = Modifier.padding(top = 24.dp, bottom = 8.dp),
        )
        if (upcoming.isEmpty()) {
            Text("No hay más canciones en la cola.", color = look.textSecondary, fontSize = 15.sp)
            return
        }
        var dragging by remember { mutableIntStateOf(-1) }
        var dragY by remember { mutableFloatStateOf(0f) }
        val rowPx = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }
        ScrollList(app, Modifier.fillMaxSize(), keys = false) {
            itemsIndexed(upcoming, key = { i, s -> "${state.index + 1 + i}:${s.id}" }) { i, s ->
                val absolute = state.index + 1 + i
                Row(
                    Modifier.fillMaxWidth().height(72.dp)
                        .then(if (dragging == i) Modifier.offset { IntOffset(0, dragY.roundToInt()) }.background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(10.dp)) else Modifier)
                        .clickable { app.player?.skipTo(absolute) }.pointerHoverIcon(PointerIcon.Hand),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Cover(app.images, s.art, 104, Modifier.size(52.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title, color = Color.White, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artistLine, color = Color.White.copy(alpha = 0.68f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(clock(s.durationMs), color = Color.White.copy(alpha = 0.68f), fontSize = 13.sp)
                    Box(
                        Modifier.size(width = 40.dp, height = 44.dp).pointerHoverIcon(PointerIcon.Hand).pointerInput(absolute) {
                            detectDragGestures(
                                onDragStart = { dragging = i; dragY = 0f },
                                onDragEnd = {
                                    val steps = (dragY / rowPx).roundToInt()
                                    val to = (absolute + steps).coerceIn(state.index + 1, state.queue.lastIndex)
                                    if (to != absolute) app.player?.move(absolute, to)
                                    dragging = -1; dragY = 0f
                                },
                                onDragCancel = { dragging = -1; dragY = 0f },
                            ) { change, amount -> change.consume(); dragY += amount.y }
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(Icons.Rounded.DragHandle, "Mover ${s.title}", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/**
 * The small player always on top (design «Minirreproductor flotante»): cover, title, artist,
 * previous / play / next, the bar, «Abrir Kalena» and close.
 */
@Composable
fun MiniPlayer(app: AppState, onOpen: () -> Unit, onClose: () -> Unit) {
    val look = LocalLook.current
    val state = LocalPlayerState.current
    val song = state.current
    val accent = look.accent(coverColour(app.images, song?.art))
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)).background(Color(0xFF121318))) {
        if (look.galaxy) Glows(accent, Glow(0.1f, 0.15f, 1.1f, 0.5f))
        else if (song != null) {
            Cover(app.images, song.art, 300, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.4f; scaleY = 2.2f }.blur(40.dp), shape = RoundedCornerShape(0.dp))
            Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0C).copy(alpha = 0.45f)))
        }
        if (song != null) {
            Cover(app.images, song.art, 200, Modifier.offset(18.dp, 18.dp).size(92.dp).shadow(8.dp, RoundedCornerShape(14.dp)), shape = RoundedCornerShape(14.dp))
            Column(Modifier.offset(126.dp, 16.dp).width(190.dp)) {
                Text(song.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artistLine, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.offset(120.dp, 60.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val p = app.player
                RoundButton(Icons.Rounded.SkipPrevious, "Anterior", { p?.previous() }, size = 40.dp, iconSize = 16.dp, background = look.sideButton)
                RoundButton(if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.playing) "Pausa" else "Reproducir", { p?.togglePause() },
                    size = 48.dp, iconSize = 20.dp, background = look.playBackground, tint = look.playIcon)
                RoundButton(Icons.Rounded.SkipNext, "Siguiente", { p?.next() }, size = 40.dp, iconSize = 16.dp, background = look.sideButton)
            }
            val f = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
            Box(Modifier.offset(126.dp, 116.dp).width(256.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(if (look.galaxy) accent else Color.White))
            }
        } else {
            Text("Nada sonando", color = look.textSecondary, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
        }
        Row(Modifier.align(Alignment.TopEnd).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            RoundButton(Icons.Rounded.OpenInFull, "Abrir Kalena", onOpen, size = 32.dp, iconSize = 14.dp, background = Color.Transparent, tint = Color.White.copy(alpha = 0.75f))
            RoundButton(Icons.Rounded.Close, "Cerrar minirreproductor", onClose, size = 32.dp, iconSize = 14.dp, background = Color.Transparent, tint = Color.White.copy(alpha = 0.75f))
        }
    }
}
