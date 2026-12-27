package com.rubengb.kalena.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.settings.*
import com.rubengb.kalena.ui.material.MSym
import com.rubengb.kalena.ui.material.MaterialSlider
import com.rubengb.kalena.ui.material.MaterialSwitch

/** Only in the proposal's branch: 0 as today, 1 clean list, 2 tiles, 3 chosen right there, 4 the list with tiles where several things go on and off. */
internal var settingsTrial = 0

private val symbols = mapOf(
    "Con Wi-Fi" to "wifi", "Con datos móviles" to "phone_android", "Igualar volumen" to "volume_up", "Crossfade" to "blur_linear", "Respetar álbumes continuos" to "album",
    "Ecualizador" to "tune", "Bit-perfect USB" to "graphic_eq", "Registro del sonido" to "description", "Fijados" to "push_pin", "Playlists" to "queue_music", "Artistas" to "person", "Álbumes" to "album",
    "Canciones" to "music_note", "Favoritos" to "favorite", "Nombre de las playlists" to "text_fields", "Revisar la biblioteca" to "search", "Reiniciar todas las reproducciones" to "restart_alt",
)

private val LocalTiles = androidx.compose.runtime.compositionLocalOf { false }

/** The explanations that the mix keeps under the name: the ones that change what one would choose. */
private val said = setOf("Respetar álbumes continuos", "Bit-perfect USB", "Favoritos")

/** The tabs in tiles: «Fijados» (the row on top) whole, the others in twos, or in fours on the tablet. */
@Composable
private fun TrialTiles(content: @Composable () -> Unit) = androidx.compose.runtime.CompositionLocalProvider(LocalTiles provides true) {
    Layout(content, Modifier.padding(horizontal = 4.dp)) { all, c ->
        val gap = 8.dp.roundToPx(); val cols = if (c.maxWidth > 600.dp.roundToPx()) 4 else 2
        val order = listOf("Fijados", "Artistas", "Álbumes", "Canciones", "Playlists")
        val m = all.filter { it.layoutId != "no" }.sortedBy { order.indexOf(it.layoutId) }
        val rows = listOf(m.take(1)) + m.drop(1).chunked(cols)
        var y = 0; val put = ArrayList<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>()
        for (r in rows) {
            val each = (c.maxWidth - gap * (r.size - 1)) / r.size.coerceAtLeast(1); val h = r.maxOfOrNull { it.maxIntrinsicHeight(each) } ?: 0
            r.forEachIndexed { i, x -> put += Triple(x.measure(Constraints.fixed(each, h)), i * (each + gap), y) }; y += h + gap
        }
        layout(c.maxWidth, (y - gap).coerceAtLeast(0)) { put.forEach { (p, x, yy) -> p.place(x, yy) } }
    }
}

@Composable
internal fun TrialGroup(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = if (settingsTrial == 2) 16.dp else 12.dp)) {
        if (title.isNotBlank()) Text(title, Modifier.padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = if (settingsTrial == 2) 12.dp else 6.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = androidx.compose.ui.unit.TextUnit(16f, androidx.compose.ui.unit.TextUnitType.Sp), maxFontSize = MaterialTheme.typography.titleLarge.fontSize))
        if (settingsTrial == 4 && title == "Pestañas") TrialTiles(content) else if (settingsTrial != 2) content() else Layout(content) { all, c ->
            val gap = 10.dp.roundToPx(); val cols = if (c.maxWidth > 640.dp.roundToPx()) 3 else 2; val w = (c.maxWidth - gap * (cols - 1)) / cols
            val rows = ArrayList<List<androidx.compose.ui.layout.Measurable>>(); var now = ArrayList<androidx.compose.ui.layout.Measurable>()
            for (m in all.filter { it.layoutId != "no" }) { if (m.layoutId == "full") { if (now.isNotEmpty()) rows += now; now = ArrayList(); rows += listOf(m) } else { now += m; if (now.size == cols) { rows += now; now = ArrayList() } } }
            if (now.isNotEmpty()) rows += now
            var y = 0; val put = ArrayList<Triple<androidx.compose.ui.layout.Placeable, Int, Int>>()
            for (r in rows) {
                // (One alone in its row takes it whole.)
                val each = if (r.size == 1) c.maxWidth else (c.maxWidth - gap * (r.size - 1)) / r.size
                val h = r.maxOf { it.maxIntrinsicHeight(each) }
                r.forEachIndexed { i, m -> put += Triple(m.measure(Constraints.fixed(each, h)), i * (each + gap), y) }; y += h + gap
            }
            layout(c.maxWidth, (y - gap).coerceAtLeast(0)) { put.forEach { (p, x, yy) -> p.place(x, yy) } }
        }
    }
}

/** An option: a line of the clean list, or a tile. */
@Composable
internal fun TrialRow(title: String, under: String?, value: String?, on: Boolean?, enabled: Boolean, onClick: () -> Unit) {
    val s = MaterialTheme.colorScheme
    if (settingsTrial == 2) {
        val ink = if (on == true) s.onPrimary else s.onSurface
        Column(Modifier.layoutId("tile").alpha(if (enabled) 1f else 0.4f).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (on == true) s.primary else s.surfaceContainerHigh).clickable(onClick = onClick).padding(16.dp)) {
            MSym(symbols[title] ?: "tune", size = 26.dp, fill = on == true, tint = if (on == true) ink else s.primary)
            Spacer(Modifier.height(18.dp)); Spacer(Modifier.weight(1f, fill = false))
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = ink)
            Text(value ?: when (on) { true -> "Activado"; false -> "Desactivado"; null -> "Abrir" }, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.75f))
        }
        return
    }
    if (LocalTiles.current && on != null) {
        val ink = if (on) s.onSurface else s.onSurfaceVariant; val shape = RoundedCornerShape(if (on) 24.dp else 16.dp)
        Row(Modifier.layoutId(title).clip(shape).then(if (on) Modifier.background(s.primary.copy(alpha = 0.2f)) else Modifier.border(1.dp, s.outlineVariant, shape)).clickable(onClick = onClick).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            MSym(symbols[title] ?: "tune", size = 24.dp, fill = on, tint = if (on) s.primary else ink); Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = ink, maxLines = 1)
                if (under != null) Text(under, style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.8f))
            }
            if (on) MSym("check", size = 20.dp, tint = s.primary)
        }
        return
    }
    val pick = if (settingsTrial == 3) choices(title) else null
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f).clip(RoundedCornerShape(22.dp)).then(if (pick == null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (settingsTrial == 1 || settingsTrial == 4) { MSym(symbols[title] ?: "tune", size = 26.dp, tint = s.onSurface); Spacer(Modifier.width(18.dp)) }
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onSurface)
                if (under != null && (settingsTrial == 3 && pick == null || settingsTrial == 4 && title in said)) Text(under, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
            }
            if (on != null) MaterialSwitch(on)
            else if (pick == null) {
                if (value != null) Text(value, Modifier.widthIn(max = 150.dp), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, textAlign = TextAlign.End)
                MSym("chevron_right", Modifier.padding(start = 6.dp), size = 22.dp, tint = s.onSurfaceVariant)
            }
        }
        if (pick != null) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pick.forEach { (label, _) ->
                    val chosen = label == value
                    Box(Modifier.height(44.dp).clip(if (chosen) CircleShape else RoundedCornerShape(14.dp)).background(if (chosen) s.primary else s.surfaceContainerHigh).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelLarge, color = if (chosen) s.onPrimary else s.onSurface)
                    }
                }
            }
            pick.firstOrNull { it.first == value }?.second?.let { Text(it, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant) }
        }
    }
}

private fun choices(title: String): List<Pair<String, String?>>? = when (title) {
    "Con Wi-Fi", "Con datos móviles" -> StreamQuality.entries.map { it.label to it.description }
    "Igualar volumen" -> NormalizationMode.entries.map { it.label to it.description }
    "Nombre de las playlists" -> PlaylistNameStyle.entries.map { it.label to it.description }
    else -> null
}

@Composable
internal fun TrialSlider(title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) {
    val s = MaterialTheme.colorScheme
    val tile = settingsTrial == 2
    Column(Modifier.layoutId("full").fillMaxWidth().then(if (tile) Modifier.clip(RoundedCornerShape(28.dp)).background(s.surfaceContainerHigh).padding(16.dp) else Modifier.padding(horizontal = 12.dp, vertical = 10.dp))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (settingsTrial != 3) { MSym(symbols[title] ?: "tune", size = 26.dp, tint = if (tile) s.primary else s.onSurface); Spacer(Modifier.width(if (tile) 12.dp else 18.dp)) }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onSurface)
            Text(valueLabel, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
        }
        MaterialSlider(value, range, steps, onChange, label = title, modifier = Modifier.padding(top = 6.dp, start = if (settingsTrial == 1 || settingsTrial == 4) 44.dp else 0.dp))
    }
}

/** 3: the section said at a glance, on top. */
@Composable
internal fun TrialHero(category: SettingsCategory) {
    if (settingsTrial != 3) return
    val s = MaterialTheme.colorScheme
    val row = settingsHomeGroups().flatMap { it.rows }.firstOrNull { it.category == category } ?: return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(36.dp)).background(s.primaryContainer).padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(s.primary), contentAlignment = Alignment.Center) { MSym(category.symbol, size = 34.dp, fill = true, tint = s.onPrimary) }
        Column(Modifier.padding(start = 18.dp)) {
            Text("Ahora mismo", style = MaterialTheme.typography.labelLarge, color = s.onPrimaryContainer.copy(alpha = 0.7f))
            Text(row.summary, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onPrimaryContainer)
        }
    }
}

@Composable
internal fun TrialGap() = Spacer(Modifier.layoutId("no"))
