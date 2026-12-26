package com.rubengb.kalena.ui.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import kotlin.math.abs

/** Trials of Perfil's new page (26-dic), for captures only. */
internal class ProfileTrialData(val name: String, val user: String, val server: String, val figures: List<Pair<String, String>>, val covers: List<ArtworkRef>, val version: String)

@Composable private fun Themed(s: ColorScheme, c: @Composable () -> Unit) = MaterialTheme(colorScheme = s, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = c)
@Composable private fun Head(tablet: Boolean) = Text("Perfil", Modifier.fillMaxWidth().padding(start = if (tablet) 24.dp else 16.dp, top = 16.dp, bottom = 4.dp), style = MaterialTitles.screen(tablet), color = MaterialTheme.colorScheme.onSurface)
@Composable private fun Face(name: String, side: Dp) = Box(contentAlignment = Alignment.BottomEnd) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.size(side).clip(CookieShape).background(c.primary), contentAlignment = Alignment.Center) { Text(name.take(1), style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight(800)), color = c.onPrimary) }
    Box(Modifier.size(side * 0.27f).clip(CircleShape).background(c.onSurface), contentAlignment = Alignment.Center) { MSym("photo_camera", size = side * 0.15f, fill = true, tint = c.surface) }
}
@Composable private fun Name(d: ProfileTrialData, align: Alignment.Horizontal) = Column(horizontalAlignment = align) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(d.name, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight(800)), color = c.onSurface); MSym("verified", size = 24.dp, fill = true, tint = c.primary) }
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF6DD58C))); Text("${d.user} · ${d.server}", style = MaterialTheme.typography.titleMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
@Composable private fun Figures(l: List<Pair<String, String>>, m: Modifier = Modifier) = Row(m.fillMaxWidth()) {
    val c = MaterialTheme.colorScheme
    l.forEach { (n, t) -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { androidx.compose.foundation.text.BasicText(n, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(800), color = c.onSurface), maxLines = 1, softWrap = false, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.titleLarge.fontSize, stepSize = 0.5.sp), modifier = Modifier.height(30.dp).wrapContentHeight(Alignment.Bottom)); Text(t, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1) } }
}
@Composable private fun Line(icon: String, title: String, under: String?) = Row(Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    val c = MaterialTheme.colorScheme
    MSym(icon, size = 26.dp, tint = c.onSurface)
    Column(Modifier.weight(1f).padding(horizontal = 18.dp)) { Text(title, style = MaterialTheme.typography.titleMedium, color = c.onSurface); if (under != null) Text(under, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant) }
    MSym("chevron_right", size = 22.dp, tint = c.onSurfaceVariant)
}
@Composable private fun Options(d: ProfileTrialData, side: Dp) = Column(Modifier.padding(horizontal = side)) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(c.surfaceContainer).padding(vertical = 6.dp)) {
        Line("settings", "Ajustes", null); Line("system_update", "Actualizaciones", "Tienes la última versión"); Line("edit", "Cambiar nombre visible", null); Line("info", "Acerca de Kalena", "Versión ${d.version}")
    }
    Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(c.surfaceContainer), contentAlignment = Alignment.Center) { Text("Cerrar sesión", style = MaterialTheme.typography.titleMedium, color = c.error) }
}
private fun Modifier.soft(corner: Dp) = dropShadow(RoundedCornerShape(corner), Shadow(radius = 20.dp, color = Color.Black, alpha = 0.4f, offset = DpOffset(0.dp, 7.dp)))

/** 1: you, in the colour of your photo, as the player. */
@Composable internal fun ProfileStageTrial(d: ProfileTrialData, tablet: Boolean) {
    val s = MaterialTheme.colorScheme; val g = remember(s) { s.playerGround() }; val t = remember(s) { s.onPlayerGround() }
    @Composable fun You(m: Modifier, face: Dp) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) { Face(d.name, face); Spacer(Modifier.height(18.dp)); Name(d, Alignment.CenterHorizontally); Figures(d.figures, Modifier.padding(top = 26.dp, start = 12.dp, end = 12.dp)) }
    if (tablet) Row(Modifier.fillMaxSize().background(s.surface)) {
        Box(Modifier.weight(0.46f).fillMaxHeight().background(g.brush)) { Themed(t) { Column { Head(true); You(Modifier.fillMaxWidth().padding(top = 60.dp, start = 24.dp, end = 24.dp), 200.dp) } } }
        Column(Modifier.weight(0.54f).fillMaxHeight(), verticalArrangement = Arrangement.Center) { Options(d, 32.dp) }
    } else Column(Modifier.fillMaxSize().background(s.surface).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to g.top, 0.62f to g.middle, 1f to s.surface))) { Themed(t) { Column { Head(false); You(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 34.dp), 152.dp) } } }
        Options(d, 16.dp)
    }
}

/** 2: your music: the covers you hear the most this month, and you under them. */
@Composable internal fun ProfileMusicTrial(d: ProfileTrialData, tablet: Boolean) {
    val s = MaterialTheme.colorScheme; val ctx = LocalContext.current; val dark = LocalMaterialDark.current
    val seed by produceState<Int?>(null, d.covers) { value = CoverScheme.seedOf(ctx, d.covers[0]) }
    val p = remember(seed, dark) { CoverScheme.colorScheme(seed, dark = dark, picture = true) }; val g = remember(p) { p.playerGround() }; val t = remember(p) { p.onPlayerGround() }
    @Composable fun Fan(side: Dp) = Box(Modifier.fillMaxWidth().height(side * 1.3f), contentAlignment = Alignment.TopCenter) {
        listOf(-2, 2, -1, 1, 0).forEach { k -> val i = listOf(0, 1, -1, 2, -2).indexOf(k); val far = abs(k)
            Box(Modifier.offset(x = side * 0.56f * k, y = side * (0.05f * far * far + 0.02f)).graphicsLayer { rotationZ = 7f * k; val f = 1f - 0.12f * far; scaleX = f; scaleY = f }.size(side).soft(20.dp)) { Artwork(d.covers[i], contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(20.dp)) } }
    }
    @Composable fun Top(side: Dp) { Fan(side)
        Text(d.figures[0].first, style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight(850)), color = t.onSurface); Text("de música este mes", style = MaterialTheme.typography.titleMedium, color = t.onSurfaceVariant) }
    @Composable fun Me() = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Face(d.name, 84.dp); Box(Modifier.padding(start = 16.dp)) { Name(d, Alignment.Start) } }
    if (tablet) Row(Modifier.fillMaxSize().background(s.surface)) {
        Box(Modifier.weight(0.5f).fillMaxHeight().clip(androidx.compose.ui.graphics.RectangleShape).background(g.brush)) { Themed(t) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Head(true); Spacer(Modifier.height(48.dp)); Top(188.dp); Figures(d.figures.drop(1), Modifier.padding(top = 32.dp, start = 40.dp, end = 40.dp)) } } }
        Column(Modifier.weight(0.5f).fillMaxHeight(), verticalArrangement = Arrangement.Center) { Box(Modifier.padding(horizontal = 32.dp, vertical = 20.dp)) { Me() }; Options(d, 32.dp) }
    } else Column(Modifier.fillMaxSize().background(s.surface).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to g.top, 0.62f to g.middle, 1f to s.surface))) { Themed(t) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Head(false); Spacer(Modifier.height(10.dp)); Top(164.dp); Figures(d.figures.drop(1), Modifier.padding(top = 18.dp, bottom = 26.dp, start = 20.dp, end = 20.dp)) } } }
        Box(Modifier.padding(horizontal = 16.dp).padding(bottom = 18.dp)) { Me() }; Options(d, 16.dp)
    }
}

/** 3: your card, and the options as tiles. */
@Composable internal fun ProfileCardTrial(d: ProfileTrialData, tablet: Boolean) {
    val s = MaterialTheme.colorScheme; val g = remember(s) { s.playerGround() }; val t = remember(s) { s.onPlayerGround() }
    @Composable fun Card(m: Modifier) = Themed(t) { Box(m.soft(36.dp).clip(RoundedCornerShape(36.dp)).background(Brush.linearGradient(listOf(g.top, g.middle)))) {
        Column(Modifier.padding(24.dp)) {
            Row { Face(d.name, 108.dp); Spacer(Modifier.weight(1f)); Text("Kalena", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight(850)), color = t.onSurface) }
            Spacer(Modifier.height(22.dp)); Name(d, Alignment.Start)
            Canvas(Modifier.fillMaxWidth().padding(vertical = 22.dp).height(2.dp)) { drawLine(t.onSurface.copy(alpha = 0.35f), Offset(0f, 0f), Offset(size.width, 0f), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx()))) }
            Figures(d.figures)
        }
    } }
    @Composable fun Tile(icon: String, title: String, under: String, m: Modifier) = Column(m.height(128.dp).clip(RoundedCornerShape(28.dp)).background(s.surfaceContainer).padding(18.dp)) { MSym(icon, size = 28.dp, tint = s.onSurface); Spacer(Modifier.weight(1f)); Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onSurface, maxLines = 1); Text(under, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    @Composable fun Tiles() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tile("settings", "Ajustes", "A tu gusto", Modifier.weight(1f)); Tile("system_update", "Actualizaciones", "Todo al día", Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tile("edit", "Nombre visible", d.name, Modifier.weight(1f)); Tile("info", "Acerca de", "Versión ${d.version}", Modifier.weight(1f)) }
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(s.surfaceContainer), contentAlignment = Alignment.Center) { Text("Cerrar sesión", style = MaterialTheme.typography.titleMedium, color = s.error) }
    }
    Column(Modifier.fillMaxSize().background(s.surface).verticalScroll(rememberScrollState())) {
        Head(tablet)
        if (tablet) Row(Modifier.padding(horizontal = 24.dp, vertical = 40.dp), horizontalArrangement = Arrangement.spacedBy(32.dp), verticalAlignment = Alignment.CenterVertically) { Card(Modifier.weight(1f)); Box(Modifier.weight(1f)) { Tiles() } }
        else { Card(Modifier.padding(16.dp).fillMaxWidth()); Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Tiles() } }
    }
}

/** 3 with your music (Rubén, 26-dic: «siento que falta algo»). [inside]: this month's covers in the card; else a row of them under it. */
@Composable internal fun ProfileCardMusicTrial(d: ProfileTrialData, tablet: Boolean, inside: Boolean, row: Boolean) {
    val s = MaterialTheme.colorScheme; val ctx = LocalContext.current; val dark = LocalMaterialDark.current
    val seed by produceState<Int?>(null, d.covers) { value = CoverScheme.seedOf(ctx, d.covers[0]) }
    val p = remember(seed, dark, inside) { if (inside) CoverScheme.colorScheme(seed, dark = dark, picture = true) else s }; val g = remember(p) { p.playerGround() }; val t = remember(p) { p.onPlayerGround() }
    @Composable fun Card(m: Modifier) = Themed(t) { Box(m.soft(36.dp).clip(RoundedCornerShape(36.dp)).background(Brush.linearGradient(listOf(g.top, g.middle)))) {
        if (inside) {
            val c = if (tablet) 168.dp else 136.dp
            Box(Modifier.align(Alignment.TopEnd).offset(x = 22.dp, y = (-14).dp)) {
                listOf(Triple(2, -0.98f, -16f), Triple(1, -0.52f, -5f), Triple(0, 0f, 8f)).forEach { (i, x, r) ->
                    Box(Modifier.offset(x = c * x, y = c * (0.16f - 0.10f * x * x)).graphicsLayer { rotationZ = r; val f = 1f - 0.10f * i; scaleX = f; scaleY = f }.size(c).soft(18.dp)) { Artwork(d.covers[i], contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(18.dp)) } }
            }
        }
        Column(Modifier.padding(24.dp)) {
            if (inside) Spacer(Modifier.height(if (tablet) 150.dp else 112.dp))
            Row(verticalAlignment = Alignment.CenterVertically) { Face(d.name, if (inside) 84.dp else 96.dp); Spacer(Modifier.width(16.dp)); Name(d, Alignment.Start) }
            Canvas(Modifier.fillMaxWidth().padding(vertical = 20.dp).height(2.dp)) { drawLine(t.onSurface.copy(alpha = 0.35f), Offset(0f, 0f), Offset(size.width, 0f), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 7.dp.toPx()))) }
            Figures(d.figures)
        }
    } }
    @Composable fun Month(side: Dp) = Column {
        Text("Tu música este mes", Modifier.padding(start = side, bottom = 12.dp), style = MaterialTheme.typography.titleLarge, color = s.onSurface)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp)) { d.covers.forEach { Artwork(it, contentDescription = null, modifier = Modifier.requiredSize(if (tablet) 104.dp else 112.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(18.dp)) } }
    }
    @Composable fun Tile(icon: String, title: String, under: String, m: Modifier) = Column(m.height(if (tablet) 128.dp else 112.dp).clip(RoundedCornerShape(28.dp)).background(s.surfaceContainer).padding(18.dp)) { MSym(icon, size = 28.dp, tint = s.onSurface); Spacer(Modifier.weight(1f)); Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = s.onSurface, maxLines = 1); Text(under, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    @Composable fun Tiles() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tile("settings", "Ajustes", "Sonido, letras, radio…", Modifier.weight(1f)); Tile("system_update", "Actualizaciones", "Al día", Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Tile("edit", "Nombre visible", d.name, Modifier.weight(1f)); Tile("info", "Acerca de", "Versión ${d.version}", Modifier.weight(1f)) }
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(28.dp)).background(s.surfaceContainer), contentAlignment = Alignment.Center) { Text("Cerrar sesión", style = MaterialTheme.typography.titleMedium, color = s.error) }
    }
    Column(Modifier.fillMaxSize().background(s.surface).verticalScroll(rememberScrollState())) {
        Head(tablet)
        if (tablet) Row(Modifier.padding(horizontal = 24.dp, vertical = 36.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(1f)) { Card(Modifier.fillMaxWidth()); if (row) { Spacer(Modifier.height(30.dp)); Month(0.dp) } }
            Box(Modifier.weight(1f)) { Tiles() }
        } else { Card(Modifier.padding(16.dp).fillMaxWidth()); if (row) { Spacer(Modifier.height(10.dp)); Month(16.dp); Spacer(Modifier.height(14.dp)) }; Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { Tiles() } }
    }
}
