package com.rubengb.kalena.ui.player

import com.rubengb.kalena.ui.theme.playerCoverCornerPx
import com.rubengb.kalena.ui.theme.LocalPlayerHaze
import com.rubengb.kalena.ui.theme.liquidGlass
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewSidebar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.domain.model.Song
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.components.DropdownMenuItem
import com.rubengb.kalena.ui.components.IconButton
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Galaxy's own player for the radio (Jorge's review of 2.46.0, point 2): the players were made
 * for songs, a live station wants a quieter one. Its logo, its name, what it says is on and
 * «● EN DIRECTO»; ⏮ ■ ⏭ (■ stops: back, it goes to the live, never to where it was left); below,
 * the stations added, one touch away. The sleep timer and the audio output are in «⋯». On a
 * tablet it takes the whole player (no lyrics, no queue: a station has neither).
 */
@Composable
internal fun RadioPlayer(
    state: PlayerUiState,
    /** The station as Kalena knows it (its name, its logo), not what it says is on. */
    station: Song,
    onCollapse: () -> Unit,
    /** Swiping down closes it, as the song player. */
    dragModifier: Modifier,
    onTimer: () -> Unit,
    onOutput: () -> Unit,
    /** Tablet: between the full-screen player and the side panel. */
    onToggleView: (() -> Unit)?,
    toPanel: Boolean,
    /** Docked on a tablet: the logo is the panel's, not the full player's. */
    docked: DockedPanel?,
) {
    val container = LocalAppContainer.current
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    val live = state.liveTitle?.takeIf { it.isNotBlank() }
    // The phone (Jorge's list of 8-nov): no strip of stations, a bigger logo, texts and controls,
    // and the timer and the devices as buttons under them.
    val phone = com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val logoSide = if (phone) minOf(maxWidth * 0.84f, maxHeight * 0.48f, 420.dp) else minOf(maxWidth * 0.62f, maxHeight * 0.40f, 340.dp)
        Column(
            Modifier.fillMaxSize().widthIn(max = 560.dp).align(Alignment.TopCenter).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            RadioTopBar(onCollapse, onTimer, onOutput, onToggleView, toPanel, dragModifier.dockedBlock(0))
            Box(Modifier.weight(1f).fillMaxWidth().then(dragModifier), contentAlignment = Alignment.Center) {
                StationLogoBig(station, state.isPlaying, logoSide, docked, live)
            }
            // Name, what is on (it changes softly) and «EN DIRECTO».
            Column(Modifier.fillMaxWidth().dockedBlock(1), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    station.title,
                    style = (if (phone) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall).copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                AnimatedContent(
                    targetState = live,
                    transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(250)) },
                    label = "radioLive",
                ) { now ->
                    Text(
                        now?.let(::nowLine) ?: " ",
                        style = if (phone) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LiveBadge(Modifier.dockedBlock(2), state.isPlaying)
            Spacer(Modifier.height(12.dp))
            RadioTransport(state, Modifier.dockedBlock(3), big = phone)
            Spacer(Modifier.height(20.dp))
            if (phone) RadioExtras(onTimer, onOutput, Modifier.dockedBlock(4))
            else StationRow(stations, state, Modifier.dockedBlock(4))
            Spacer(Modifier.height(if (phone) 20.dp else 12.dp))
        }
    }
}

@Composable
private fun RadioTopBar(
    onCollapse: () -> Unit,
    onTimer: () -> Unit,
    onOutput: () -> Unit,
    onToggleView: (() -> Unit)?,
    toPanel: Boolean,
    modifier: Modifier,
) {
    val container = LocalAppContainer.current
    val timer by container.sleepTimer.state.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCollapse) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Minimizar reproductor", tint = Color.White, modifier = Modifier.size(32.dp))
        }
        if (onToggleView != null) {
            IconButton(onClick = onToggleView) {
                Icon(
                    if (toPanel) Icons.Rounded.ViewSidebar else Icons.Rounded.OpenInFull,
                    contentDescription = if (toPanel) "Ver como panel lateral" else "Ver a pantalla completa",
                    tint = Color.White,
                    modifier = Modifier.size(if (toPanel) 24.dp else 22.dp),
                )
            }
        }
        Text(
            "RADIO",
            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = androidx.compose.ui.unit.TextUnit(1.6f, androidx.compose.ui.unit.TextUnitType.Sp)),
            color = Color.White.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        if (onToggleView != null) Spacer(Modifier.size(48.dp))
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Rounded.MoreHoriz, contentDescription = "Más opciones", tint = Color.White)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text(sleepTimerLabel(timer)) },
                    leadingIcon = { Icon(Icons.Rounded.Timer, contentDescription = null) },
                    onClick = { menu = false; onTimer() },
                )
                DropdownMenuItem(
                    text = { Text("Salida de audio") },
                    leadingIcon = { Icon(Icons.Rounded.Speaker, contentDescription = null) },
                    onClick = { menu = false; onOutput() },
                )
            }
        }
    }
}

/**
 * The station's logo, big. It tells the mini-player's cover where to travel to when the player
 * opens (and hides while it travels), as the song player's cover does. Stopped, it rests a little
 * smaller and dimmer.
 */
@Composable
private fun StationLogoBig(station: Song, playing: Boolean, side: androidx.compose.ui.unit.Dp, docked: DockedPanel?, live: String?) {
    val morph = LocalPlayerMorph.current
    val density = LocalDensity.current
    val calm = Sonora.visual.reduceMotion
    val rest by animateFloatAsState(if (playing || calm) 1f else 0.9f, tween(500), label = "radioLogoRest")
    LaunchedEffect(docked) {
        if (docked != null) return@LaunchedEffect
        // No vinyl turn or «Encoger al pausar» here: the travelling copy is the logo as it is.
        morph.fullArtScale = 1f
        morph.fullArtShadow = 1f
    }
    val away: () -> Boolean = {
        if (docked != null) morph.progress.value > 0f || docked.coverHidden()
        else morph.progress.value < 1f && !(morph.sheet && morph.reform && morph.reduceMotion)
    }
    // What is on, when its cover is known (Jorge's list of 8-nov: Material showed it, Galaxy only
    // the logo): it fades in over the logo (0.7 s), and the logo goes small to the bottom left.
    val cover = com.rubengb.kalena.ui.material.rememberRadioCover(live)
    val coverShown by animateFloatAsState(if (cover != null) 1f else 0f, tween(700), label = "radioCover")
    var lastCover by remember { mutableStateOf<com.rubengb.kalena.domain.model.ArtworkRef?>(null) }
    if (cover != null) lastCover = cover
    Box(
        modifier = Modifier
            .size(side)
            .onGloballyPositioned { c ->
                val r = if (docked == null) morph.restRectOf(c) else c.rectInRoot()
                val corner = with(density) { playerCoverCornerPx(r.width) }
                if (docked != null) {
                    morph.panelArt = r
                    morph.panelArtCornerPx = corner
                } else {
                    morph.fullArt = FullArtTarget(r, corner, vinyl = false, shadowPx = 0f)
                }
            }
            .graphicsLayer {
                alpha = if (away()) 0f else 0.75f + 0.25f * ((rest - 0.9f) / 0.1f)
                scaleX = rest
                scaleY = rest
            }.clip(KalenaShapes.playerArt),
    ) {
        Artwork(
            ref = station.artwork,
            contentDescription = station.title,
            size = ArtSize.LARGE,
            shape = KalenaShapes.playerArt,
            placeholderIcon = Icons.Rounded.Radio,
            modifier = Modifier.fillMaxSize(),
        )
        lastCover?.let { c ->
            Artwork(c, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { alpha = coverShown }, size = ArtSize.XL, shape = KalenaShapes.art, transparentPlaceholder = true)
            Artwork(
                station.artwork, contentDescription = null,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp).size(56.dp)
                    .graphicsLayer { alpha = coverShown; val k = 0.9f + 0.1f * coverShown; scaleX = k; scaleY = k; shadowElevation = 6.dp.toPx(); shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp); clip = true },
                size = ArtSize.SMALL, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), placeholderIcon = Icons.Rounded.Radio,
            )
        }
    }
}

/** ⏮ ■ ⏭: the previous and the next station, and stop (▶ back to the live). */
@Composable
private fun RadioTransport(state: PlayerUiState, modifier: Modifier, big: Boolean = false) {
    val button = if (big) 72.dp else 64.dp
    val icon = if (big) 48.dp else 40.dp
    val play = if (big) 92.dp else 76.dp
    val player = LocalAppContainer.current.player
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = player::previousSong, modifier = Modifier.size(button)) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Emisora anterior", tint = Color.White, modifier = Modifier.size(icon))
        }
        Box(
            Modifier
                .size(play)
                // Frosted glass, as the music player's buttons (Jorge, 11-nov).
                .liquidGlass(CircleShape, state = LocalPlayerHaze.current)
                .clickable(role = Role.Button, onClickLabel = if (state.isPlaying) "Detener" else "Escuchar en directo", onClick = player::togglePlayPause)
                .semantics { contentDescription = if (state.isPlaying) "Detener" else "Escuchar en directo" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (state.isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(icon))
        }
        IconButton(onClick = player::next, modifier = Modifier.size(button)) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Emisora siguiente", tint = Color.White, modifier = Modifier.size(icon))
        }
    }
}

/** The phone's timer and devices (Jorge's list of 8-nov), as Material's radio player has them. */
@Composable
private fun RadioExtras(onTimer: () -> Unit, onOutput: () -> Unit, modifier: Modifier) {
    val timer by LocalAppContainer.current.sleepTimer.state.collectAsStateWithLifecycle()
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RadioExtra(Icons.Rounded.Timer, sleepTimerLabel(timer), onTimer)
        RadioExtra(Icons.Rounded.Speaker, "Dispositivos", onOutput)
    }
}

@Composable
private fun RadioExtra(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(
        Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(52.dp).liquidGlass(CircleShape, state = LocalPlayerHaze.current), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The stations added (Ajustes → Radio), their logos in a row: one touch and it sounds. */
@Composable
private fun StationRow(stations: List<com.rubengb.kalena.data.radio.RadioStation>, state: PlayerUiState, modifier: Modifier) {
    if (stations.size < 2) return
    val player = LocalAppContainer.current.player
    val currentId = state.current?.id
    val listState = rememberLazyListState()
    val here = stations.indexOfFirst { Radio.PREFIX + it.uuid == currentId }
    LaunchedEffect(here) { if (here >= 0) listState.animateScrollToItem((here - 1).coerceAtLeast(0)) }
    LazyRow(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(stations, key = { _, s -> s.uuid }) { index, s ->
            val current = index == here
            val ring = if (current) Color.White else Color.Transparent
            Box(
                Modifier
                    .size(56.dp)
                    .border(2.dp, ring, KalenaShapes.art)
                    .padding(4.dp)
                    .clickable(role = Role.Button, onClickLabel = "Escuchar ${s.shownName}") {
                        if (!current) player.playRadio(stations, index)
                    }
                    .graphicsLayer { alpha = if (current) 1f else 0.7f }
                    .semantics { contentDescription = s.shownName },
            ) {
                Artwork(
                    ref = Radio.song(s).artwork,
                    contentDescription = null,
                    size = ArtSize.SMALL,
                    shape = KalenaShapes.art,
                    placeholderIcon = Icons.Rounded.Radio,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/** What a station says is on, as read in the radio player: «Canción · Artista». */
internal fun nowLine(live: String): String {
    val (artist, song) = com.rubengb.kalena.data.radio.RadioLive.split(live)
    return if (artist.isNullOrBlank()) song else "$song · $artist"
}
