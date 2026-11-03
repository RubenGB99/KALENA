package com.rubengb.kalena.ui.material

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Radio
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioLive
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalMessenger
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.settings.SettingsCategory

/**
 * Radio in style Material (prototype, 2-nov), Kalena's own and apart from Galaxy's (Rubén: the
 * changes Jorge makes in Galaxy's Radio do not touch his): the station heard last in a big card
 * under its heading («Escuchada recientemente», «Ahora suena» or «En pausa») with what is on, its
 * logo and play; «Tus emisoras» as a grid of logos (hold one to take it away); «Descubre más»,
 * Kalena's other stations, with «+» to add them. The stations and the player are the app's.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MaterialRadioScreen(contentPadding: PaddingValues) {
    val container = LocalAppContainer.current
    val navigator = LocalNavigator.current
    val messenger = LocalMessenger.current
    val context = LocalContext.current
    val stations by container.radio.stations.collectAsStateWithLifecycle()
    val kalena by container.radio.kalena.collectAsStateWithLifecycle()
    val player by container.player.localState.collectAsStateWithLifecycle()
    val tablet = LocalLayoutClass.current != LayoutClass.COMPACT
    LaunchedEffect(Unit) { runCatching { container.radio.refresh() } }
    val scheme = MaterialTheme.colorScheme

    // The station sounding now, else the last one heard (kept on the device).
    val prefs = remember { context.getSharedPreferences("material_radio", android.content.Context.MODE_PRIVATE) }
    val playingUuid = player.current?.id?.takeIf { Radio.isRadio(it) }?.let(Radio::uuidOf)
    var lastUuid by remember { mutableStateOf(prefs.getString("last", null)) }
    LaunchedEffect(playingUuid) {
        if (playingUuid != null && playingUuid != lastUuid) {
            lastUuid = playingUuid
            prefs.edit().putString("last", playingUuid).apply()
        }
    }
    val heroStation = (stations + kalena).firstOrNull { it.uuid == (playingUuid ?: lastUuid) } ?: stations.firstOrNull()
    val heroPlaying = playingUuid != null && playingUuid == heroStation?.uuid
    val playStation: (RadioStation) -> Unit = { s ->
        val list = if (stations.any { it.uuid == s.uuid }) stations else listOf(s)
        container.player.playRadio(list, list.indexOfFirst { it.uuid == s.uuid }.coerceAtLeast(0))
    }
    val discover = kalena.filter { k -> stations.none { it.uuid == k.uuid } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "title") {
            Row(Modifier.statusBarsPadding().fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Radio", style = MaterialTitles.screen(tablet), color = scheme.onSurface, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { navigator.openSettings(SettingsCategory.RADIO.name) }
                        .semantics { contentDescription = "Editar emisoras" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Edit, contentDescription = null, tint = scheme.onSurfaceVariant) }
            }
        }
        if (heroStation != null) {
            item(key = "hero") {
                val heading = when {
                    heroPlaying && player.isPlaying -> "Ahora suena"
                    heroPlaying -> "En pausa"
                    else -> "Escuchada recientemente"
                }
                Column {
                    Text(heading, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 10.dp))
                    val live = if (heroPlaying) player.liveTitle?.let(RadioLive::split) else null
                    Hero(
                        station = heroStation,
                        title = live?.second ?: heroStation.shownName,
                        // What is on: the song, then «artist · station»; else just the station's name.
                        subtitle = live?.let { listOfNotNull(it.first, heroStation.shownName).joinToString(" · ") },
                        playing = heroPlaying && player.isPlaying,
                        tablet = tablet,
                        onPlay = { if (heroPlaying) container.player.togglePlayPause() else playStation(heroStation) },
                    )
                }
            }
        }
        item(key = "mine_head") {
            Text("Tus emisoras", style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 10.dp))
        }
        if (stations.isEmpty()) {
            item(key = "mine_empty") {
                Text("Añade emisoras de «Descubre más» con el +, o desde el lápiz de arriba.", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp))
            }
        } else {
            // A grid of logos: 4 a row on the phone (as the prototype), more on a tablet.
            val perRow = if (tablet) 7 else 4
            stations.chunked(perRow).forEachIndexed { r, row ->
                item(key = "mine_$r") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { s ->
                            val on = s.uuid == playingUuid
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                                    .then(if (on) Modifier.border(3.dp, scheme.primary, RoundedCornerShape(16.dp)) else Modifier)
                                    .combinedClickable(
                                        role = Role.Button,
                                        onClickLabel = "Escuchar",
                                        onClick = { playStation(s) },
                                        onLongClickLabel = "Quitar de tus emisoras",
                                        onLongClick = {
                                            container.radio.remove(s.uuid)
                                            messenger.show("${s.shownName} quitada de tus emisoras")
                                        },
                                    )
                                    .semantics { contentDescription = s.shownName },
                            ) {
                                Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.MEDIUM, shape = RoundedCornerShape(16.dp), placeholderIcon = Icons.Rounded.Radio)
                                if (on) Icon(
                                    androidx.compose.material.icons.Icons.Rounded.GraphicEq,
                                    contentDescription = if (player.isPlaying) "Sonando" else "En pausa",
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(scheme.primary).padding(4.dp),
                                )
                            }
                        }
                        repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (discover.isNotEmpty()) {
            item(key = "more") {
                Column {
                    Text("Descubre más", style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 10.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(discover, key = { it.uuid }) { s ->
                            Column(Modifier.width(76.dp).clickable(role = Role.Button) { playStation(s) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(64.dp).padding(top = 6.dp, end = 6.dp)) {
                                    Artwork(Radio.song(s).artwork, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.SMALL, shape = RoundedCornerShape(14.dp), placeholderIcon = Icons.Rounded.Radio)
                                    Box(
                                        Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).size(24.dp).clip(CircleShape).background(scheme.primary)
                                            .clickable(role = Role.Button) {
                                                container.radio.add(s)
                                                messenger.show("${s.shownName} añadida a tus emisoras")
                                            }
                                            .semantics { contentDescription = "Añadir ${s.shownName} a tus emisoras" },
                                        contentAlignment = Alignment.Center,
                                    ) { Icon(Icons.Rounded.Add, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(16.dp)) }
                                }
                                Text(s.shownName, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(24.dp)) }
    }
}

/**
 * The big card: the station's logo blurred behind (its colours), the logo small with «EN
 * DIRECTO», what is on and play — 48 dp on the phone at the right; on the tablet the logo big
 * before it, their centres aligned (prototype).
 */
@Composable
private fun Hero(station: RadioStation, title: String, subtitle: String?, playing: Boolean, tablet: Boolean, onPlay: () -> Unit) {
    val art = Radio.song(station).artwork
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(if (tablet) 260.dp else 196.dp).clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(role = Role.Button, onClick = onPlay),
    ) {
        Artwork(art, contentDescription = null, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.4f; scaleY = 1.4f }.blur(40.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(0.dp), placeholderIcon = Icons.Rounded.Radio)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 1f to Color.Black.copy(alpha = 0.6f))))
        Row(Modifier.align(Alignment.TopStart).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(art, contentDescription = null, modifier = Modifier.size(36.dp), size = ArtSize.SMALL, shape = RoundedCornerShape(8.dp), placeholderIcon = Icons.Rounded.Radio)
            Row(
                Modifier.padding(start = 10.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFFF5449)))
                Text("EN DIRECTO", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(start = 6.dp))
            }
        }
        if (tablet) Artwork(
            art,
            contentDescription = null,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 104.dp).size(168.dp),
            size = ArtSize.MEDIUM,
            shape = RoundedCornerShape(20.dp),
            placeholderIcon = Icons.Rounded.Radio,
        )
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 80.dp, bottom = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.align(if (tablet) Alignment.CenterEnd else Alignment.BottomEnd).padding(16.dp).size(if (tablet) 64.dp else 48.dp).clip(CircleShape).background(Color.White)
                .clickable(role = Role.Button, onClick = onPlay).semantics { contentDescription = if (playing) "Pausar" else "Escuchar" },
            contentAlignment = Alignment.Center,
        ) {
            com.rubengb.kalena.ui.components.PlayPauseIcon(isPlaying = playing, tint = Color(0xFF111111), modifier = Modifier.size(if (tablet) 36.dp else 28.dp))
        }
    }
}
