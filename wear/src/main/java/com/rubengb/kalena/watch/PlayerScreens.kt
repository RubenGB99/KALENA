package com.rubengb.kalena.watch

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.PositionIndicator
import androidx.wear.compose.material.Scaffold
import androidx.wear.compose.material.Text
import com.rubengb.kalena.wearlink.WearAction
import com.rubengb.kalena.wearlink.WearState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** «Sonando»: the cover dimmed behind, title and artist, previous / pause / next, the queue and the heart. */
@Composable
fun NowPlayingScreen(ui: WatchUi, onControl: (String) -> Unit, onQueue: () -> Unit, onBrowse: () -> Unit) {
    val state = ui.state
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        ui.art?.let {
            Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)))
        }
        if (state?.songId == null) {
            Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Hint(ui.problem ?: "No está sonando nada.")
                Pill(onClick = onBrowse) { Text("Elegir música") }
            }
            return@Box
        }
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 10.dp, start = 18.dp, end = 18.dp)) {
                Text(state.title.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                Text(state.artist.orEmpty(), color = WatchColors.TextSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RoundButton(Icons.Rounded.SkipPrevious, "Anterior", 48.dp, Color.White.copy(alpha = 0.18f), Color.White) { onControl(WearAction.PREVIOUS) }
                RoundButton(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (state.isPlaying) "Pausar" else "Reproducir",
                    62.dp, Color.White, Color.Black,
                ) { onControl(WearAction.TOGGLE) }
                RoundButton(Icons.Rounded.SkipNext, "Siguiente", 48.dp, Color.White.copy(alpha = 0.18f), Color.White) { onControl(WearAction.NEXT) }
            }
            // Phase 1: no «Reproducir en» (it arrives with the watch playing by itself).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(48.dp))
                RoundButton(Icons.AutoMirrored.Rounded.QueueMusic, "Cola y opciones", 48.dp, Color.Transparent, Color.White) { onQueue() }
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = if (state.favorite) "Quitar de favoritos" else "Añadir a favoritos") { onControl(WearAction.FAVORITE) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(if (state.favorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border),
                        contentDescription = if (state.favorite) "En favoritos" else "No está en favoritos",
                        tint = if (state.favorite) WatchColors.Accent else Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, size: Dp, background: Color, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(background).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** «Cola y opciones»: what is playing from, shuffle, repeat and the sleep timer. */
@Composable
fun QueueScreen(ui: WatchUi, onControl: (String) -> Unit, onTimer: () -> Unit) {
    val state = ui.state
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Cola", fontFamily = HeaderFont, fontSize = 24.sp)
        Text("Reproduciendo", color = WatchColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        Text(
            state?.contextTitle ?: "Cola de reproducción",
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Toggle(Icons.Rounded.Shuffle, "Aleatorio", active = state?.shuffle == true) { onControl(WearAction.SHUFFLE) }
            Toggle(
                if (state?.repeat == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                when (state?.repeat) { 1 -> "Repetir la canción"; 2 -> "Repetir todo"; else -> "Repetir" },
                active = (state?.repeat ?: 0) != 0,
            ) { onControl(WearAction.REPEAT) }
            val timerOn = state?.sleepMinutesLeft != null || state?.sleepEndOfSong == true
            Toggle(Icons.Rounded.Timer, "Temporizador", active = timerOn, below = state?.sleepMinutesLeft?.let { "$it min" }) { onTimer() }
        }
    }
}

/** An option: in Kalena's green with a dot under it when on (not only the colour says it). */
@Composable
private fun Toggle(icon: ImageVector, label: String, active: Boolean, below: String? = null, onClick: () -> Unit) {
    Column(
        Modifier.size(width = 56.dp, height = 72.dp).clip(CircleShape)
            .clickable(role = Role.Switch, onClickLabel = label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon,
            contentDescription = "$label, ${if (active) "activado" else "desactivado"}",
            tint = if (active) WatchColors.Accent else Color.White,
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.height(4.dp))
        if (below != null) {
            Text(below, fontSize = 11.sp, color = WatchColors.Accent)
        } else if (active) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(WatchColors.Accent))
        }
    }
}

/** «Temporizador de apagado»: some minutes, the end of the song, or off (the same timer as the phone's). */
@Composable
fun TimerScreen(ui: WatchUi, onChoose: (action: String, minutes: Int?) -> Unit) {
    val list = rememberScalingLazyListState()
    val on = ui.state?.sleepMinutesLeft != null || ui.state?.sleepEndOfSong == true
    Scaffold(positionIndicator = { PositionIndicator(scalingLazyListState = list) }) {
        ScalingLazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
            item { Text("Temporizador", fontFamily = HeaderFont, fontSize = 20.sp) }
            listOf(15, 30, 45, 60, 90).forEach { minutes ->
                item { Option("$minutes minutos") { onChoose(WearAction.SLEEP_MINUTES, minutes) } }
            }
            item { Option("Al acabar la canción") { onChoose(WearAction.SLEEP_END_OF_SONG, null) } }
            if (on) item { Option("Apagar el temporizador", color = Color(0xFFFF8A80)) { onChoose(WearAction.SLEEP_OFF, null) } }
        }
    }
}

@Composable
private fun Option(label: String, color: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(CircleShape).background(WatchColors.Surface)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
    ) { Text(label, color = color, fontSize = 15.sp) }
}

/**
 * «En reposo» (ambient): the time, what is playing and Kalena's logo, on black and with
 * outlines only (the screen stays dimly on; nothing bright or moving).
 */
@Composable
fun AmbientScreen(state: WearState?, now: Long) {
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now))
    Column(
        Modifier.fillMaxSize().background(Color.Black).padding(horizontal = 24.dp, vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(time, fontFamily = HeaderFont, fontSize = 30.sp, color = Color.White)
        if (state?.songId != null) {
            Box(Modifier.size(56.dp).border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(28.dp),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(state.title.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KalenaLogo(height = 14.dp, tint = Color.White.copy(alpha = 0.6f))
                    Spacer(Modifier.width(6.dp))
                    Text(state.artist.orEmpty(), fontSize = 14.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } else {
            KalenaLogo(height = 28.dp, tint = Color.White.copy(alpha = 0.6f))
            Spacer(Modifier.height(1.dp))
        }
    }
}
