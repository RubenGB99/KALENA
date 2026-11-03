package com.rubengb.kalena.desktop.ui

import androidx.compose.foundation.background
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
    Column(Modifier.fillMaxSize().padding(start = 48.dp, end = 48.dp, top = 16.dp)) {
        if (!LocalLook.current.galaxy) ScreenTitle("Radio", Modifier.padding(bottom = 12.dp))
        when {
            stations.isEmpty() && seeding -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Fluent.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            stations.isEmpty() -> Column(Modifier.fillMaxWidth().padding(top = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Radio, null, tint = Fluent.textSecondary, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("Sin emisoras", style = Fluent.style(20, FontWeight.SemiBold))
                Text("Añade emisoras desde Ajustes → Radio.", style = Fluent.style(14, color = Fluent.textSecondary))
                Spacer(Modifier.height(16.dp))
                FluentButton("Ir a Ajustes → Radio", { app.go(Route.Settings) }, accent = true)
            }
            else -> ScrollGrid(app, GridCells.Adaptive(180.dp), Modifier.fillMaxSize(), spacing = 16.dp) {
                itemsIndexed(stations, key = { _, s -> s.uuid }) { i, s ->
                    val current = playing.current?.id == Radio.PREFIX + s.uuid
                    StationCard(app, s, current, current && playing.playing) { app.playRadio(i) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Emisoras de Radio Browser. Anterior y siguiente cambian de emisora.", style = Fluent.style(12, color = Fluent.textTertiary),
                        modifier = Modifier.padding(top = 8.dp, bottom = 32.dp))
                }
            }
        }
    }
}

@Composable
private fun StationCard(app: AppState, station: RadioStation, current: Boolean, sounding: Boolean, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Escuchar ${station.name}", onClick = onClick).pointerHoverIcon(PointerIcon.Hand).padding(6.dp)) {
        Box {
            StationLogo(app, station, Modifier.fillMaxWidth().aspectRatio(1f)
                .then(if (current) Modifier.border(3.dp, Fluent.accent, RoundedCornerShape(12.dp)) else Modifier))
            if (sounding) Icon(Icons.Rounded.GraphicEq, "Sonando", tint = Fluent.accent, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).size(24.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(station.name, style = Fluent.style(14, FontWeight.SemiBold, if (current) Fluent.accent else Fluent.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/** Countries to look in (Radio Browser's codes); «Todos los países» looks everywhere. */
private val COUNTRIES = listOf(
    "ES" to "España", null to "Todos los países", "MX" to "México", "AR" to "Argentina", "CO" to "Colombia",
    "PT" to "Portugal", "FR" to "Francia", "IT" to "Italia", "DE" to "Alemania", "GB" to "Reino Unido", "US" to "Estados Unidos",
)

/**
 * Ajustes → Radio (Windows list 3, point 9, as on the phone): the stations added (drag them to
 * order them, ✕ to remove one) and the search in Radio Browser by name and country to add more.
 */
@Composable
fun RadioSettings(app: AppState) {
    val saved = app.stations
    val drag = remember { DragOrder(saved.map { it.uuid }) }
    LaunchedEffect(saved) { drag.reset(saved.map { it.uuid }) }
    val byId = saved.associateBy { it.uuid }
    var query by remember { mutableStateOf("") }
    var country by remember { mutableStateOf<String?>("ES") }
    var countryMenu by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<RadioStation>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    // «Emisoras de Kalena» up to date, as on the phone (review of Windows 1.5.0).
    LaunchedEffect(Unit) { app.seedStations() }
    LaunchedEffect(query, country, attempt) {
        // A moment after the last letter, so typing does not ask for every one.
        if (query.isNotBlank()) delay(450)
        searching = true
        failed = false
        results = try {
            app.radioBrowser.search(query, country)
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            failed = true
            null
        }
        searching = false
    }
    Column(Modifier.widthIn(max = 1000.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Radio", style = Fluent.style(20, FontWeight.SemiBold), modifier = Modifier.padding(top = 32.dp, bottom = 8.dp))
        Text("Tus emisoras", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
        if (saved.isEmpty()) Text("Todavía no hay ninguna. Búscalas abajo y añádelas.", style = Fluent.style(13, color = Fluent.textSecondary))
        drag.items.mapNotNull(byId::get).forEach { s ->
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
        }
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
                        enabled = !added, size = 36.dp, iconSize = 18.dp, tint = if (added) Fluent.accent else Fluent.text,
                    )
                }
            }
        }
        Text("Añadir emisoras", style = Fluent.style(14, FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(4.dp)).background(Fluent.control)
                    .border(1.dp, Fluent.controlStroke, RoundedCornerShape(4.dp)).padding(start = 10.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Nombre de la emisora", style = Fluent.style(14, color = Fluent.textTertiary))
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = Fluent.style(14), cursorBrush = SolidColor(Fluent.text),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Nombre de la emisora" })
                }
                Icon(Icons.Rounded.Search, null, tint = Fluent.textSecondary, modifier = Modifier.size(16.dp))
            }
            Box {
                FluentButton(COUNTRIES.first { it.first == country }.second, { countryMenu = true })
                DropdownMenu(countryMenu, onDismissRequest = { countryMenu = false }, containerColor = Color(0xFF2C2C2C)) {
                    COUNTRIES.forEach { (code, label) ->
                        DropdownMenuItem(text = { Text(label, style = Fluent.style(14)) }, onClick = { country = code; countryMenu = false })
                    }
                }
            }
            if (searching) CircularProgressIndicator(color = Fluent.accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        }
        when {
            failed -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("No se puede conectar con Radio Browser. Comprueba la conexión.", style = Fluent.style(13, color = Fluent.critical))
                FluentButton("Reintentar", { attempt++ })
            }
            results?.isEmpty() == true -> Text("No hay emisoras con ese nombre${if (country != null) " en ese país" else ""}.",
                style = Fluent.style(13, color = Fluent.textSecondary), modifier = Modifier.padding(top = 8.dp))
            else -> results.orEmpty().forEach { s ->
                val added = saved.any { it.uuid == s.uuid }
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    StationLogo(app, s, Modifier.size(40.dp))
                    Spacer(Modifier.width(12.dp))
                    StationText(s, Modifier.weight(1f))
                    SubtleButton(
                        if (added) Icons.Rounded.Check else Icons.Rounded.Add,
                        if (added) "Ya está en Radio" else "Añadir ${s.name}",
                        { app.addStation(s); app.say("«${s.name}» añadida a Radio") },
                        enabled = !added, size = 36.dp, iconSize = 18.dp, tint = if (added) Fluent.accent else Fluent.text,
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
