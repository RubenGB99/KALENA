package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.ui.settings.SettingsCategory as C

/** Trials of «Ajustes»' first page (26-dic), for captures only. */
private class Opt(val c: C, val value: String)
private val MUSIC = listOf(Opt(C.SOUND, "Original"), Opt(C.PLAYBACK, "Automática"), Opt(C.LYRICS, "Apple Music"), Opt(C.CACHE, "2 GB"), Opt(C.RADIO, "6 emisoras"))
private val LOOK = listOf(Opt(C.APPEARANCE, "Oscuro"), Opt(C.PLAYER, "A tu gusto"), Opt(C.HOME, "11 secciones"), Opt(C.LIBRARY, "7 pestañas"))
private val ACCOUNT = listOf(Opt(C.CONNECTION, "Conectado"), Opt(C.ABOUT, "3.16.0"))
private val GROUPS = listOf("Música" to MUSIC, "Aspecto" to LOOK, "Cuenta" to ACCOUNT)

@Composable private fun Top(tablet: Boolean, side: Dp) = Column(Modifier.padding(horizontal = side)) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.padding(top = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) { MSym("arrow_back", size = 26.dp, tint = c.onSurface); Text("Ajustes", Modifier.padding(start = 14.dp), style = MaterialTitles.screen(tablet), color = c.onSurface) }
    Row(Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(c.surfaceContainerHigh).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) { MSym("search", tint = c.onSurface); Text("Buscar en Ajustes", Modifier.padding(start = 14.dp), style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant) }
}
@Composable private fun Group(t: String, m: Modifier = Modifier) = Text(t, m.padding(top = 24.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
@Composable private fun Fit(t: String, st: androidx.compose.ui.text.TextStyle) = androidx.compose.foundation.text.BasicText(t, style = st, maxLines = 1, softWrap = false, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = st.fontSize, stepSize = 0.25.sp))
@Composable private fun Name(t: String) = Fit(t, MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700), color = MaterialTheme.colorScheme.onSurface))
@Composable private fun Value(t: String) = Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)

/** 1: tiles, as Perfil's. */
@Composable internal fun SettingsTilesTrial(tablet: Boolean) {
    val c = MaterialTheme.colorScheme; val side = if (tablet) 24.dp else 16.dp; val cols = if (tablet) 5 else 2
    Column(Modifier.fillMaxSize().background(c.surface).verticalScroll(rememberScrollState())) {
        Top(tablet, side)
        GROUPS.forEach { (t, l) -> Column(Modifier.padding(horizontal = side)) {
            Group(t)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { l.chunked(cols).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                r.forEach { o -> Column(Modifier.weight(1f).height(112.dp).clip(RoundedCornerShape(28.dp)).background(c.surfaceContainer).padding(18.dp)) { MSym(o.c.symbol, size = 28.dp, tint = c.onSurface); Spacer(Modifier.weight(1f)); Name(o.c.title); Value(o.value) } }
                if (tablet || r.size == 1 && l.size == 1) repeat(cols - r.size) { Spacer(Modifier.weight(1f)) }
            } } }
        } }
        Spacer(Modifier.height(30.dp))
    }
}

/** 2: what is changed the most, at one touch, in a card of the app's colour; the rest, a clean list. */
@Composable internal fun SettingsQuickTrial(tablet: Boolean) {
    val c = MaterialTheme.colorScheme; val side = if (tablet) 24.dp else 16.dp; val g = remember(c) { c.playerGround() }; val t = remember(c) { c.onPlayerGround() }
    @Composable fun Quick(icon: String, title: String, value: String, on: Boolean, m: Modifier) = Row(m.height(72.dp).clip(RoundedCornerShape(24.dp)).background(if (on) t.primary else t.secondaryContainer).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        val ink = if (on) t.onPrimary else t.onSecondaryContainer
        MSym(icon, size = 26.dp, fill = on, tint = ink)
        Column(Modifier.padding(start = 12.dp)) { Fit(title, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight(700), color = ink)); Text(value, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.8f), maxLines = 1) }
    }
    val q = listOf<@Composable (Modifier) -> Unit>({ Quick("high_quality", "Calidad", "Original", true, it) }, { Quick("graphic_eq", "Ecualizador", "No", false, it) }, { Quick("volume_up", "Igualar volumen", "Sí", true, it) }, { Quick("lyrics", "Letras", "Sí", true, it) }, { Quick("palette", "Tema", "Oscuro", false, it) }, { Quick("sync", "Crossfade", "No", false, it) })
    @Composable fun Card(m: Modifier) = Column(m.clip(RoundedCornerShape(36.dp)).background(Brush.linearGradient(listOf(g.top, g.middle))).padding(20.dp)) {
        Text("A mano", Modifier.padding(start = 4.dp, bottom = 14.dp), style = MaterialTheme.typography.titleLarge, color = t.onSurface)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { q.chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { it(Modifier.weight(1f)) } } } }
    }
    @Composable fun Lines(l: List<Opt>) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.surfaceContainer).padding(vertical = 6.dp)) { l.forEach { o -> Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) { MSym(o.c.symbol, size = 26.dp, tint = c.onSurface); Box(Modifier.weight(1f).padding(start = 18.dp)) { Text(o.c.title, style = MaterialTheme.typography.titleMedium, color = c.onSurface) }; MSym("chevron_right", size = 22.dp, tint = c.onSurfaceVariant) } } }
    Column(Modifier.fillMaxSize().background(c.surface).verticalScroll(rememberScrollState())) {
        Top(tablet, side)
        if (tablet) Row(Modifier.padding(horizontal = side).padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.weight(1f)) { Card(Modifier.fillMaxWidth()); Group("Cuenta"); Lines(ACCOUNT) }
            Column(Modifier.weight(1f)) { Text("Música", Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge, color = c.onSurface); Lines(MUSIC); Group("Aspecto"); Lines(LOOK) }
        } else { Card(Modifier.padding(horizontal = side).padding(top = 18.dp).fillMaxWidth()); GROUPS.forEach { (n, l) -> Column(Modifier.padding(horizontal = side)) { Group(n); Lines(l) } } }
        Spacer(Modifier.height(30.dp))
    }
}

/** 3: a line each, with its value at the end; on the tablet the section opens beside the list. */
@Composable internal fun SettingsLinesTrial(tablet: Boolean, section: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme; val side = if (tablet) 24.dp else 16.dp
    @Composable fun List(m: Modifier) = Column(m.fillMaxHeight().verticalScroll(rememberScrollState())) {
        Top(tablet, side)
        GROUPS.forEach { (n, l) -> Group(n, Modifier.padding(start = side + 4.dp)); Column(Modifier.padding(horizontal = side - 4.dp)) { l.forEach { o -> val on = tablet && o.c == C.SOUND
            Row(Modifier.fillMaxWidth().height(if (tablet) 56.dp else 60.dp).clip(RoundedCornerShape(22.dp)).background(if (on) c.surfaceContainerHighest else Color.Transparent).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                MSym(o.c.symbol, size = 26.dp, fill = on, tint = if (on) c.primary else c.onSurface); Box(Modifier.weight(1f).padding(start = 18.dp)) { Name(o.c.title) }; Value(o.value)
                if (!tablet) MSym("chevron_right", Modifier.padding(start = 6.dp), size = 22.dp, tint = c.onSurfaceVariant)
            } } } }
        Spacer(Modifier.height(30.dp))
    }
    if (tablet) Row(Modifier.fillMaxSize().background(c.surface)) { List(Modifier.width(420.dp)); Box(Modifier.weight(1f).padding(top = 16.dp, end = 24.dp).clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(c.surfaceContainerLow)) { MaterialTheme(colorScheme = c.copy(surface = c.surfaceContainerLow), typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) { section() } } }
    else List(Modifier.fillMaxWidth().background(c.surface))
}
