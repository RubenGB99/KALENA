package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.desktop.AppState
import com.rubengb.kalena.desktop.Route
import com.rubengb.kalena.desktop.data.Radio
import com.rubengb.kalena.desktop.data.RadioStation
import kotlinx.coroutines.delay

/**
 * Radio (Windows list 3, point 9, as on the phone): only the stations added in Ajustes → Radio,
 * logo and name, in their order; a click and it sounds. The first time, the «Emisoras de Kalena»
 * marked as of the start are added (review of Windows 1.5.0, as on the phone). No stations: a word
 * and the way to Ajustes.
 */
@Composable
fun RadioScreen(app: AppState) {
    val stations = app.stations
    var seeding by remember { mutableStateOf(stations.isEmpty() && !app.prefs.radioSeeded) }
    LaunchedEffect(Unit) {
        app.seedStations()
        seeding = false
    }
    val playing = LocalPlayerState.current
    // Galaxy: the tablet's Radio (Jorge's list of 8-nov, «misma distribución que en Tablet»).
    if (true && stations.isNotEmpty()) { GalaxyRadio(app); return }
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 16.dp)) {
        if (!true) ScreenTitle("Radio", Modifier.padding(bottom = 12.dp))
        when {
            stations.isEmpty() && seeding -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = LocalLook.current.highlight, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            stations.isEmpty() -> Column(Modifier.fillMaxWidth().padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Radio, null, tint = Fluent.textSecondary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("Sin emisoras", style = Fluent.style(20, FontWeight.SemiBold))
                Text("Añade emisoras desde Ajustes → Radio.", style = Fluent.style(14, color = Fluent.textSecondary))
                Spacer(Modifier.height(16.dp))
                FluentButton("Ir a Ajustes → Radio", { app.settingsSection = com.rubengb.kalena.desktop.SettingsSection.RADIO; app.go(Route.Settings) }, accent = true)
            }
            else -> ScrollGrid(app, GridCells.Adaptive(180.dp), Modifier.fillMaxSize(), spacing = 16.dp) {
                itemsIndexed(stations, key = { _, s -> s.uuid }) { i, s ->
                    val current = playing.current?.id == Radio.PREFIX + s.uuid
                    StationCard(app, s, current, current && playing.playing) { app.playRadio(i) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Emisoras en directo. Anterior y siguiente cambian de emisora.", style = Fluent.style(12, color = Fluent.textTertiary),
                        modifier = Modifier.padding(top = 8.dp, bottom = 32.dp))
                }
            }
        }
    }
}

/**
 * Galaxy's Radio as the tablet's (Jorge's list of 8-nov, and «en la página Radio (Windows) como en
 * Android Tablet», 12-nov): the station sounding (else the one heard last, else the first) in a
 * big card fixed at the top, under «Ahora suena», «En pausa» or «Escuchada recientemente» — its
 * colour glowing behind, «● EN DIRECTO», what is on (moving when it does not fit), the logo big on
 * the right and the controls in glass —; under it, scrolling beneath the card with a soft cut,
 * «Tus emisoras» as a grid of logos (the one on air ringed, with its equaliser) and «Descubre más»,
 * the other «Emisoras de Kalena», with ＋ to add them and their names.
 */
@Composable
private fun GalaxyRadio(app: AppState) {
    val stations = app.stations
    val state = LocalPlayerState.current
    val onAir = state.current?.id?.takeIf { Radio.isRadio(it) }
    LaunchedEffect(onAir) { onAir?.removePrefix(Radio.PREFIX)?.let(app::heardRadio) }
    val heroIndex = stations.indexOfFirst { Radio.PREFIX + it.uuid == onAir }.takeIf { it >= 0 }
        ?: stations.indexOfFirst { it.uuid == app.prefs.lastRadio }.takeIf { it >= 0 }
        ?: 0
    val hero = stations[heroIndex]
    val heroOn = onAir == Radio.PREFIX + hero.uuid
    val discover = app.kalenaStations.filter { k -> stations.none { it.uuid == k.uuid } }
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 16.dp)) {
        RadioHead(if (heroOn && state.playing) "Ahora suena" else if (heroOn) "En pausa" else "Escuchada recientemente")
        RadioHero(app, hero, heroOn, heroOn && state.playing, state.liveTitle) { if (heroOn) app.player?.togglePause() else app.playRadio(heroIndex) }
        Spacer(Modifier.height(12.dp))
        ScrollGrid(
            app, GridCells.Adaptive(132.dp),
            Modifier.fillMaxWidth().weight(1f)
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = 28.dp.toPx()), blendMode = BlendMode.DstIn)
                },
            spacing = 16.dp,
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { RadioHead("Tus emisoras", Modifier.padding(top = 16.dp)) }
            itemsIndexed(stations, key = { _, s -> s.uuid }) { i, s ->
                val current = onAir == Radio.PREFIX + s.uuid
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f)
                        .then(if (current) Modifier.border(3.dp, Color.White, RoundedCornerShape(26.dp)).padding(6.dp) else Modifier)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClickLabel = "Escuchar ${s.name}") { if (!current) app.playRadio(i) }
                        .pointerHoverIcon(PointerIcon.Hand)
                        .semantics { contentDescription = s.name },
                ) {
                    StationLogo(app, s, Modifier.fillMaxSize())
                    if (current && state.playing) Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(6.dp)) {
                        Icon(Icons.Rounded.GraphicEq, "Sonando", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (discover.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { RadioHead("Descubre más", Modifier.padding(top = 28.dp)) }
                itemsIndexed(discover, key = { _, s -> "k" + s.uuid }) { _, s ->
                    Column(Modifier.fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp))) {
                            StationLogo(app, s, Modifier.fillMaxSize())
                            RoundButton(Icons.Rounded.Add, "Añadir ${s.name}", { app.addStation(s); app.say("«${s.name}» añadida a Radio") },
                                Modifier.align(Alignment.BottomEnd).padding(8.dp).glassRing(), size = 36.dp, iconSize = 20.dp, background = GLASS)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(s.name, style = Fluent.style(14, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(32.dp)) }
        }
    }
}

/** The see-through fill of Radio's glass buttons and pill (as the tablet's). */
private val GLASS = Color.White.copy(alpha = 0.16f)

/** The thin light edge of the glass. */
private fun Modifier.glassRing(): Modifier = border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)

@Composable
private fun RadioHead(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Fluent.style(22, FontWeight.Bold), modifier = modifier.padding(bottom = 12.dp))
}

/** The big card of [RadioScreen] in Galaxy (the tablet's «Ahora suena»). */
@Composable
private fun RadioHero(app: AppState, station: RadioStation, on: Boolean, sounding: Boolean, live: String?, onPlay: () -> Unit) {
    val logo = Radio.logo(station)
    val glow = coverColour(app.images, logo) ?: Color(0xFF3A3F55)
    val shown = if (on) Radio.shown(Radio.song(station), live) else null
    val title = shown?.title?.takeIf { it.isNotBlank() && it != station.name } ?: station.name
    val subtitle = shown?.artists?.firstOrNull()?.takeIf { title != station.name } ?: station.name.takeIf { title != station.name }
    Box(
        Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(32.dp)).background(Color(0xFF101014))
            .drawBehind {
                drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.75f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width * 0.78f, size.height * 0.3f), radius = size.height * 1.6f), radius = size.height * 1.6f, center = androidx.compose.ui.geometry.Offset(size.width * 0.78f, size.height * 0.3f))
                drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.35f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height), radius = size.height * 1.3f), radius = size.height * 1.3f, center = androidx.compose.ui.geometry.Offset(size.width * 0.15f, size.height))
                drawRect(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.7f to Color.Transparent))
            },
    ) {
        Row(
            Modifier.padding(start = 24.dp, top = 24.dp).glassRing().clip(CircleShape).background(GLASS).padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF4D4D)))
            Spacer(Modifier.width(6.dp))
            Text("EN DIRECTO", style = Fluent.style(11, FontWeight.Bold))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 20.dp, end = 24.dp).size(240.dp)) {
            StationLogo(app, station, Modifier.fillMaxSize())
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 24.dp, end = 288.dp, bottom = 20.dp)) {
            Text(title, style = Fluent.style(24, FontWeight.Bold), maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2500))
            if (subtitle != null) Text(subtitle, style = Fluent.style(15, color = Color.White.copy(alpha = 0.85f)), maxLines = 1, modifier = Modifier.basicMarquee(initialDelayMillis = 2500))
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                RoundButton(Icons.Rounded.SkipPrevious, "Emisora anterior", { if (on) app.player?.previous() else onPlay() }, Modifier.glassRing(), size = 48.dp, iconSize = 28.dp, background = GLASS)
                RoundButton(if (sounding) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, if (sounding) "Detener" else "Escuchar", onPlay, Modifier.glassRing(), size = 64.dp, iconSize = 34.dp, background = GLASS)
                RoundButton(Icons.Rounded.SkipNext, "Emisora siguiente", { if (on) app.player?.next() else onPlay() }, Modifier.glassRing(), size = 48.dp, iconSize = 28.dp, background = GLASS)
            }
        }
    }
}

@Composable
private fun StationCard(app: AppState, station: RadioStation, current: Boolean, sounding: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Escuchar ${station.name}", onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(6.dp)) {
        Box {
            StationLogo(app, station, Modifier.fillMaxWidth().aspectRatio(1f)
                .then(if (current) Modifier.border(3.dp, LocalLook.current.highlight, RoundedCornerShape(12.dp)) else Modifier))
            if (sounding) Icon(Icons.Rounded.GraphicEq, "Sonando", tint = LocalLook.current.highlight, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(24.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(station.name, style = Fluent.style(14, FontWeight.SemiBold, if (current) LocalLook.current.highlight else Fluent.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (current) Text(Radio.LIVE, style = Fluent.style(12, color = Fluent.textSecondary), maxLines = 1)
    }
}

/** A station's logo, or a radio on a dark square when it has none. */
@Composable
fun StationLogo(app: AppState, station: RadioStation, modifier: Modifier) {
    val logo = Radio.logo(station)
    if (logo != null) Cover(app.images, logo, 400, modifier, shape = RoundedCornerShape(12.dp), description = "Logo de ${station.name}")
    else Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF2B2B2B)), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.Radio, null, tint = Fluent.textSecondary, modifier = Modifier.size(40.dp))
    }
}

/**
 * Ajustes → Radio (Windows list 3, point 9, as on the phone): the stations added (drag them to
 * order them, ✕ to remove one) and «Emisoras de Kalena» to add (no Radio Browser any more,
 * Jorge's review of 2.57.0).
 */
@Composable
fun RadioSettings(app: AppState) {
    val saved = app.stations
    val drag = remember { DragOrder(saved.map { it.uuid }) }
    LaunchedEffect(saved) { drag.reset(saved.map { it.uuid }) }
    val byId = saved.associateBy { it.uuid }
    // «Emisoras de Kalena» up to date, as on the phone (review of Windows 1.5.0).
    LaunchedEffect(Unit) { app.seedStations() }
    Column(Modifier.widthIn(max = 1000.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // (Material's page already has its title over it.)
        if (app.look.galaxy) Text("Radio", style = Fluent.style(20, FontWeight.SemiBold), modifier = Modifier.padding(top = 32.dp, bottom = 8.dp))
        Text("Tus emisoras", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        if (saved.isEmpty()) Text("Todavía no hay ninguna. Añádelas abajo con ＋.", style = Fluent.style(13, color = Fluent.textSecondary))
        // (Each one with its own name: without it, on crossing another the row dragged became that other and let go at once.)
        drag.items.mapNotNull(byId::get).forEach { s -> androidx.compose.runtime.key(s.uuid) {
            Box(Modifier.dragToOrder(drag, s.uuid, enabled = true) { order -> app.orderStations(order) }) {
                SettingsCard {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DragIndicator, "Arrastra para mover ${s.name}", tint = Fluent.textTertiary, modifier = Modifier.size(20.dp).pointerHoverIcon(PointerIcon.Hand))
                        Spacer(Modifier.width(10.dp))
                        StationLogo(app, s, Modifier.size(40.dp))
                        Spacer(Modifier.width(12.dp))
                        StationText(s, Modifier.weight(1f))
                        SubtleButton(Icons.Rounded.Close, "Quitar ${s.name}", {
                            app.removeStation(s.uuid)
                            app.say("«${s.name}» quitada")
                        }, size = 36.dp, iconSize = 16.dp, tint = Fluent.textSecondary)
                    }
                }
            }
        } }
        // «Emisoras de Kalena»: official addresses and good logos, kept by Rubén and Jorge (the phone's list).
        val kalena = app.kalenaStations
        if (kalena.isNotEmpty()) {
            Text("Emisoras de Kalena", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
            kalena.forEach { s ->
                val added = saved.any { it.uuid == s.uuid }
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    StationLogo(app, s, Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    StationText(s, Modifier.weight(1f))
                    SubtleButton(
                        if (added) Icons.Rounded.Check else Icons.Rounded.Add,
                        if (added) "Ya está en Radio" else "Añadir ${s.name}",
                        { app.addStation(s); app.say("«${s.name}» añadida a Radio") },
                        enabled = !added, size = 36.dp, iconSize = 18.dp, tint = if (added) LocalLook.current.highlight else Fluent.text,
                    )
                }
            }
        }
    }
}

@Composable
private fun StationText(s: RadioStation, modifier: Modifier) {
    Column(modifier) {
        Text(s.name, style = Fluent.style(14), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val detail = listOfNotNull(
            s.country,
            s.tags?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(3)?.joinToString(", ")?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
        if (detail.isNotEmpty()) Text(detail, style = Fluent.style(12, color = Fluent.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A radio station's «bar» (no length, nothing to seek): a red dot and «EN DIRECTO». */
@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).padding(horizontal = 12.dp, vertical = 3.dp)
                .semantics { contentDescription = "En directo" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF4D4D)))
            Spacer(Modifier.width(8.dp))
            Text("EN DIRECTO", style = Fluent.style(12, FontWeight.SemiBold))
        }
    }
}
