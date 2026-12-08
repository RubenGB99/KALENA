package com.rubengb.kalena.ui.car

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioLive
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.theme.GalaxyBlack
import com.rubengb.kalena.ui.theme.Sonora

/**
 * Radio in the car (Jorge, 8-dic, «dos columnas»): on the left the station sounding (or the last
 * heard) big — its picture, what is on and the buttons; on the right «Tus emisoras» as big logos
 * (the one on air ringed; hold one to take it away) and, below, «Descubre más» with «+» to add.
 * The same stations, player and memory of the last one as the phone's Radio.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CarRadioScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val messenger = LocalMessenger.current
    val context = LocalContext.current
    val galaxy = Sonora.visual.galaxy
    val colors = Sonora.colors
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    val kalena by container.radio.kalena.collectAsStateWithLifecycle()
    val player by container.player.localState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { runCatching { container.radio.refresh() } }
    // The last one heard, kept where the phone's Radio keeps it.
    val prefs = remember { context.getSharedPreferences("material_radio", android.content.Context.MODE_PRIVATE) }
    val playingUuid = player.current?.id?.takeIf { Radio.isRadio(it) }?.let(Radio::uuidOf)
    var lastUuid by remember { mutableStateOf(prefs.getString("last", null)) }
    LaunchedEffect(playingUuid) {
        if (playingUuid != null && playingUuid != lastUuid) {
            lastUuid = playingUuid
            prefs.edit().putString("last", playingUuid).apply()
        }
    }
    val hero = (stations + kalena).firstOrNull { it.uuid == (playingUuid ?: lastUuid) } ?: stations.firstOrNull()
    val heroOn = playingUuid != null && playingUuid == hero?.uuid
    val play: (RadioStation) -> Unit = { s ->
        val list = if (stations.any { it.uuid == s.uuid }) stations else listOf(s)
        container.player.playRadio(list, list.indexOfFirst { it.uuid == s.uuid }.coerceAtLeast(0))
    }
    val discover = kalena.filter { k -> stations.none { it.uuid == k.uuid } }
    val bottom = contentPadding.calculateBottomPadding()

    Row(Modifier.fillMaxSize().background(if (galaxy) GalaxyBlack else colors.background)) {
        // Left: the station, big.
        Column(
            Modifier.weight(0.42f).fillMaxHeight().statusBarsPadding().padding(start = SIDE, end = 12.dp, top = 16.dp, bottom = bottom + 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (hero == null) {
                Text("Añade emisoras de «Descubre más» con el +.", style = MaterialTheme.typography.titleMedium, color = colors.textSecondary, textAlign = TextAlign.Center)
            } else {
                val live = if (heroOn) player.liveTitle?.let(RadioLive::split) else null
                // The song's cover once it is found, else the station's logo (as the phone's).
                val cover by produceState<ArtworkRef?>(null, live) {
                    value = null
                    value = live?.let { (artist, title) -> runCatching { container.liveCovers.find(artist, title) }.getOrNull() }
                }
                Artwork(
                    cover ?: Radio.song(hero).artwork,
                    contentDescription = null,
                    modifier = Modifier.weight(1f, fill = false).widthIn(max = 320.dp).aspectRatio(1f),
                    size = ArtSize.LARGE,
                    shape = RoundedCornerShape(28.dp),
                    placeholderIcon = Icons.Rounded.Radio,
                )
                Spacer(Modifier.height(18.dp))
                val style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                val title = live?.second ?: hero.shownName
                Text(
                    title,
                    style = if (galaxy) com.rubengb.kalena.ui.theme.headerStyle(style, title) else style,
                    color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                Text(
                    live?.let { listOfNotNull(it.first, hero.shownName).joinToString(" · ") } ?: if (heroOn) "En directo" else "Escuchada recientemente",
                    style = MaterialTheme.typography.titleMedium, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    CarIconButton(Icons.Rounded.SkipPrevious, "Emisora anterior", BIG * 0.8f, enabled = heroOn, primary = true) { container.player.previousSong() }
                    CarPlayButton(heroOn && player.isPlaying, PLAY * 0.85f) { if (heroOn) container.player.togglePlayPause() else play(hero) }
                    CarIconButton(Icons.Rounded.SkipNext, "Emisora siguiente", BIG * 0.8f, enabled = heroOn, primary = true) { container.player.next() }
                }
            }
        }
        // Right: the stations.
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.weight(0.58f).fillMaxHeight(),
            contentPadding = PaddingValues(start = 12.dp, end = SIDE, bottom = bottom + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
                val style = MaterialTheme.typography.headlineMedium
                Text(
                    "Radio",
                    style = if (galaxy) com.rubengb.kalena.ui.theme.headerStyle(style, "Radio") else style.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.statusBarsPadding().padding(top = 12.dp),
                )
            }
            item(key = "mine", span = { GridItemSpan(maxLineSpan) }) { Head("Tus emisoras") }
            if (stations.isEmpty()) {
                item(key = "mine_empty", span = { GridItemSpan(maxLineSpan) }) {
                    Text("Todavía no tienes emisoras: añádelas de «Descubre más» con el +.", style = MaterialTheme.typography.titleMedium, color = colors.textSecondary)
                }
            } else {
                items(stations, key = { "m" + it.uuid }) { s ->
                    Logo(
                        s, on = s.uuid == playingUuid,
                        modifier = Modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(
                            role = Role.Button,
                            onClickLabel = "Escuchar",
                            onLongClickLabel = "Quitar de tus emisoras",
                            onLongClick = {
                                container.radio.remove(s.uuid)
                                messenger.show("${s.shownName} quitada de tus emisoras")
                            },
                            onClick = { play(s) },
                        ),
                    )
                }
            }
            if (discover.isNotEmpty()) {
                item(key = "more", span = { GridItemSpan(maxLineSpan) }) { Head("Descubre más") }
                items(discover, key = { "d" + it.uuid }) { s ->
                    Box {
                        Logo(s, on = s.uuid == playingUuid, modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = "Escuchar") { play(s) })
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-6).dp)
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (galaxy) Color.White else colors.accent)
                                .clickable(role = Role.Button) {
                                    container.radio.add(s)
                                    messenger.show("${s.shownName} añadida a tus emisoras")
                                }
                                .semantics { contentDescription = "Añadir ${s.shownName} a tus emisoras" },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, null, tint = if (galaxy) GalaxyBlack else Color.White, modifier = Modifier.size(28.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Head(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        color = Sonora.colors.textPrimary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** A station's logo, big, with its name; the one on air ringed. */
@Composable
private fun Logo(station: RadioStation, on: Boolean, modifier: Modifier) {
    val colors = Sonora.colors
    val galaxy = Sonora.visual.galaxy
    val shape = RoundedCornerShape(26.dp)
    Column(modifier.clip(RoundedCornerShape(16.dp)), horizontalAlignment = Alignment.CenterHorizontally) {
        Artwork(
            Radio.song(station).artwork,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .then(if (on) Modifier.border(4.dp, if (galaxy) Color.White else colors.accent, shape) else Modifier),
            size = ArtSize.MEDIUM,
            shape = shape,
            placeholderIcon = Icons.Rounded.Radio,
        )
        Text(
            station.shownName,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
