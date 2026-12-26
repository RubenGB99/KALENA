package com.rubengb.kalena.ui.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radio as RadioIcon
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
import androidx.compose.ui.graphics.StrokeCap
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
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import kotlin.math.abs

/** Trials of Radio's new page (26-dic), for captures only. */
internal class RadioTrialData(val mine: List<RadioStation>, val more: List<RadioStation>, val on: Int, val title: String, val who: String, val cover: ArtworkRef?)

/** The colours a picture gives (a station's logo, a song's cover), as the player's. */
@Composable
private fun schemeOf(ref: ArtworkRef?): ColorScheme {
    val ctx = LocalContext.current; val dark = LocalMaterialDark.current
    val seed by produceState<Int?>(null, ref) { value = ref?.let { CoverScheme.seedOf(ctx, it) } }
    return remember(seed, dark) { CoverScheme.colorScheme(seed, dark = dark, picture = true) }
}
@Composable private fun Logo(s: RadioStation, m: Modifier, corner: Dp) = Artwork(Radio.song(s).artwork, contentDescription = null, modifier = m, size = ArtSize.MEDIUM, shape = RoundedCornerShape(corner), placeholderIcon = Icons.Rounded.RadioIcon, iconBehind = false)
@Composable private fun Themed(s: ColorScheme, c: @Composable () -> Unit) = MaterialTheme(colorScheme = s, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = c)
private fun Modifier.soft(corner: Dp) = dropShadow(RoundedCornerShape(corner), Shadow(radius = 26.dp, color = Color.Black, alpha = 0.42f, offset = DpOffset(0.dp, 9.dp)))

@Composable
private fun Live(name: String?) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    LiveDot(); Text(if (name == null) "En directo" else "En directo · $name", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
@Composable
private fun Round(icon: String, side: Dp, w: Dp = side, ground: Color, ink: Color) = Box(Modifier.size(w, side).clip(CircleShape).background(ground), contentAlignment = Alignment.Center) { MSym(icon, size = side * 0.45f, fill = true, tint = ink) }
@Composable
private fun Buttons(big: Dp = 64.dp, extra: Boolean = true) {
    val s = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (extra) Round("bedtime", 48.dp, ground = Color.Transparent, ink = s.onSurfaceVariant)
        Round("skip_previous", big * 0.86f, ground = s.secondaryContainer, ink = s.onSecondaryContainer)
        Round("pause", big, big * 1.45f, s.primary, s.onPrimary)
        Round("skip_next", big * 0.86f, ground = s.secondaryContainer, ink = s.onSecondaryContainer)
        if (extra) Round("speaker_group", 48.dp, ground = Color.Transparent, ink = s.onSurfaceVariant)
    }
}
@Composable private fun Screen(title: String, tablet: Boolean) = Text(title, Modifier.padding(start = if (tablet) 24.dp else 16.dp, top = 16.dp, bottom = 4.dp), style = MaterialTitles.screen(tablet), color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun Grid(list: List<RadioStation>, cols: Int, on: String?, add: Boolean, side: Dp, accent: Color = MaterialTheme.colorScheme.primary) = Column(Modifier.padding(horizontal = side), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    list.chunked(cols).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        row.forEach { s -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                Logo(s, Modifier.fillMaxSize().then(if (s.uuid == on) Modifier.border(3.dp, accent, RoundedCornerShape(24.dp)) else Modifier), 24.dp)
                if (add) Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface), contentAlignment = Alignment.Center) { MSym("add", size = 18.dp, tint = MaterialTheme.colorScheme.surface) }
            }
            Text(s.shownName, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelMedium, color = if (s.uuid == on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } }
        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
    } }
}

/** 1: the station on is the page's top, in the colour of what is on, as the player. */
@Composable
internal fun RadioStageTrial(d: RadioTrialData, tablet: Boolean) {
    val page = MaterialTheme.colorScheme.surface
    val s = schemeOf(d.cover); val g = remember(s) { s.playerGround() }; val t = remember(s) { s.onPlayerGround() }
    val st = d.mine[d.on]
    @Composable fun Stage(cv: Dp, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
        Artwork(d.cover, contentDescription = null, modifier = Modifier.size(cv).soft(20.dp), size = ArtSize.LARGE, shape = RoundedCornerShape(20.dp))
        Spacer(Modifier.height(18.dp)); Live(st.shownName)
        Text(d.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight(800)), color = t.onSurface, maxLines = 1, textAlign = TextAlign.Center)
        Text(d.who, style = MaterialTheme.typography.titleMedium, color = t.onSurfaceVariant)
        Spacer(Modifier.height(16.dp)); Buttons()
    }
    if (tablet) Row(Modifier.fillMaxSize().background(page)) {
        Box(Modifier.weight(0.46f).fillMaxHeight().background(g.brush)) { Themed(t) { Column { Screen("Radio", true); Stage(300.dp, Modifier.fillMaxWidth().padding(top = 28.dp)) } } }
        Column(Modifier.weight(0.54f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 12.dp)) {
            MaterialShelfHead("Tus emisoras"); Grid(d.mine, 5, st.uuid, false, 16.dp, s.primary); Spacer(Modifier.height(8.dp)); MaterialShelfHead("Descubre más"); Grid(d.more, 5, null, true, 16.dp)
        }
    } else Column(Modifier.fillMaxSize().background(page).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to g.top, 0.62f to g.middle, 1f to page))) { Themed(t) { Column { Screen("Radio", false); Stage(216.dp, Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 28.dp)) } } }
        MaterialShelfHead("Tus emisoras"); Grid(d.mine, 4, st.uuid, false, 16.dp, s.primary); MaterialShelfHead("Descubre más"); Grid(d.more, 4, null, true, 16.dp)
    }
}

/** 2: the dial: your stations side by side, tuned by sliding. */
@Composable
internal fun RadioDialTrial(d: RadioTrialData, tablet: Boolean) {
    val c = MaterialTheme.colorScheme; val st = d.mine[d.on]; val s = schemeOf(d.cover)
    Column(Modifier.fillMaxSize().background(c.surface).verticalScroll(rememberScrollState())) {
        Screen("Radio", tablet)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 12.dp)) {
            val side = if (tablet) 264.dp else 236.dp; val pager = rememberPagerState(d.on) { d.mine.size }
            HorizontalPager(pager, pageSize = PageSize.Fixed(side), contentPadding = PaddingValues(horizontal = (maxWidth - side) / 2), beyondViewportPageCount = 3) { i ->
                val far = abs(pager.currentPage - i + pager.currentPageOffsetFraction)
                Box(Modifier.size(side).graphicsLayer { val k = 1f - 0.2f * far.coerceAtMost(1f); scaleX = k; scaleY = k; alpha = 1f - 0.5f * far.coerceAtMost(1f) }.then(if (i == d.on) Modifier.soft(36.dp) else Modifier)) {
                    Logo(d.mine[i], Modifier.fillMaxSize(), 36.dp)
                    if (i == d.on) Artwork(d.cover, contentDescription = null, modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp).size(64.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(14.dp))
                }
            }
        }
        // The dial: a mark for each station, the needle on the one that sounds.
        Canvas(Modifier.padding(top = 22.dp).height(40.dp).fillMaxWidth()) {
            val step = 11.dp.toPx(); val mid = size.width / 2; val n = (mid / step).toInt()
            for (k in -n..n) {
                val big = k % 6 == 0; val f = 1f - abs(k) / n.toFloat()
                drawLine(c.onSurface.copy(alpha = (if (big) 0.85f else 0.35f) * f), Offset(mid + k * step, size.height), Offset(mid + k * step, size.height - (if (big) 24.dp else 13.dp).toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
            drawLine(s.primary, Offset(mid, 0f), Offset(mid, size.height), 4.dp.toPx(), StrokeCap.Round)
        }
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(st.shownName, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight(800)), color = c.onSurface)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { LiveDot(); Text("${d.title} · ${d.who}", style = MaterialTheme.typography.titleMedium, color = c.onSurfaceVariant) }
            Spacer(Modifier.height(18.dp)); Themed(s) { Buttons() }
        }
        Spacer(Modifier.height(12.dp)); MaterialShelfHead("Descubre más"); Grid(d.more, if (tablet) 10 else 4, null, true, if (tablet) 24.dp else 16.dp)
    }
}

/** 3: a calm list: what is on in a card of its colour, each station a line. */
@Composable
internal fun RadioListTrial(d: RadioTrialData, tablet: Boolean) {
    val c = MaterialTheme.colorScheme; val st = d.mine[d.on]; val s = schemeOf(d.cover); val g = remember(s) { s.playerGround() }; val t = remember(s) { s.onPlayerGround() }
    val side = if (tablet) 24.dp else 16.dp
    @Composable fun Line(x: RadioStation, on: Boolean, add: Boolean, m: Modifier) = Row(m.height(76.dp).clip(RoundedCornerShape(20.dp)).then(if (on) Modifier.background(c.surfaceContainerHigh) else Modifier).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Logo(x, Modifier.size(60.dp), 16.dp)
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(x.shownName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (on) "Sonando ahora" else x.tags.orEmpty().replaceFirstChar { it.uppercase() }.replace(", ", " · "), style = MaterialTheme.typography.bodyMedium, color = if (on) s.primary else c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (add) Box(Modifier.height(36.dp).clip(CircleShape).background(c.surfaceContainerHighest).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) { Text("Añadir", style = MaterialTheme.typography.labelLarge, color = c.onSurface) }
        else MSym(if (on) "pause" else "play_arrow", Modifier.padding(end = 10.dp), size = 28.dp, fill = true, tint = if (on) s.primary else c.onSurfaceVariant)
    }
    @Composable fun Lines(l: List<RadioStation>, add: Boolean) = Column(Modifier.padding(horizontal = side - 8.dp)) { l.chunked(if (tablet) 3 else 1).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { r.forEach { Line(it, it.uuid == st.uuid, add, Modifier.weight(1f)) }; if (tablet) repeat(3 - r.size) { Spacer(Modifier.weight(1f)) } } } }
    Column(Modifier.fillMaxSize().background(c.surface).verticalScroll(rememberScrollState())) {
        Screen("Radio", tablet)
        Themed(t) { Column(Modifier.padding(horizontal = side, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(g.top, g.middle))).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(d.cover, contentDescription = null, modifier = Modifier.size(if (tablet) 148.dp else 108.dp), size = ArtSize.MEDIUM, shape = RoundedCornerShape(16.dp))
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Live(st.shownName); Text(d.title, Modifier.padding(top = 6.dp), style = (if (tablet) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge).copy(fontWeight = FontWeight(800)), color = t.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(d.who, style = MaterialTheme.typography.bodyLarge, color = t.onSurfaceVariant, maxLines = 1)
                }
                if (tablet) Buttons()
            }
            if (!tablet) Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) { Buttons(56.dp) }
        } }
        MaterialShelfHead("Tus emisoras"); Lines(d.mine, false); MaterialShelfHead("Descubre más"); Lines(d.more, true)
    }
}

/**
 * 1 + 2 (Rubén, 26-dic: «¿no se puede hacer un mix del 1 y 2?»): the page's top in the colour of what is on, with
 * its cover, and the stations at its sides, tuned by sliding over the dial; below, all of them at one touch.
 * [slide]: how far towards the next station (a capture half way).
 */
@Composable
internal fun RadioMixTrial(d: RadioTrialData, tablet: Boolean, slide: Float = 0f) {
    val page = MaterialTheme.colorScheme.surface; val st = d.mine[d.on]
    val s0 = schemeOf(d.cover ?: Radio.song(st).artwork); val s1 = schemeOf(Radio.song(d.mine[(d.on + 1) % d.mine.size]).artwork)
    // The colour goes from one station's to the next's with the finger.
    val s = remember(s0, s1, slide) { lerpScheme(s0, s1, slide) }
    val g = remember(s) { s.playerGround() }; val t = remember(s) { s.onPlayerGround() }
    val side = if (tablet) 256.dp else 224.dp
    Column(Modifier.fillMaxSize().background(page).verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to g.top, 0.62f to g.middle, 1f to page))) { Themed(t) { Column {
            Screen("Radio", tablet)
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = if (tablet) 0.dp else 10.dp)) {
                val pager = rememberPagerState(d.on, slide.coerceIn(-0.5f, 0.5f)) { d.mine.size }
                HorizontalPager(pager, pageSize = PageSize.Fixed(side), contentPadding = PaddingValues(horizontal = (maxWidth - side) / 2), beyondViewportPageCount = 3) { i ->
                    val far = abs(pager.currentPage - i + pager.currentPageOffsetFraction)
                    Box(Modifier.size(side).graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha; val k = 1f - 0.26f * far.coerceAtMost(1f); scaleX = k; scaleY = k; alpha = 1f - 0.45f * far.coerceAtMost(1f) }.soft(24.dp)) {
                        if (i == d.on && d.cover != null) {
                            Artwork(d.cover, contentDescription = null, modifier = Modifier.fillMaxSize(), size = ArtSize.LARGE, shape = RoundedCornerShape(24.dp))
                        } else Logo(d.mine[i], Modifier.fillMaxSize(), 24.dp)
                    }
                }
            }
            Canvas(Modifier.padding(top = 26.dp).height(34.dp).fillMaxWidth()) {
                val step = 11.dp.toPx(); val mid = size.width / 2; val n = (mid / step).toInt() + 1; val go = slide * 12 * step
                for (k in -n - 12..n + 12) {
                    val x = mid + k * step - go; val f = (1f - abs(x - mid) / mid).coerceIn(0f, 1f); val big = k % 12 == 0; val half = k % 6 == 0
                    drawLine(t.onSurface.copy(alpha = (if (big) 0.9f else if (half) 0.6f else 0.32f) * f), Offset(x, size.height), Offset(x, size.height - (if (big) 22.dp else if (half) 16.dp else 11.dp).toPx()), 2.dp.toPx(), StrokeCap.Round)
                }
                drawLine(t.primary, Offset(mid, 0f), Offset(mid, size.height), 4.dp.toPx(), StrokeCap.Round)
            }
            Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = if (tablet) 14.dp else 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.graphicsLayer { alpha = 1f - 2f * slide }, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (d.cover != null) Logo(st, Modifier.size(26.dp), 8.dp)
                    Live(if (d.cover != null) st.shownName else null)
                }
                Text(if (d.cover != null) d.title else st.shownName, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight(800)), color = t.onSurface, maxLines = 1)
                Text(if (d.cover != null) d.who else st.tags.orEmpty().replaceFirstChar { it.uppercase() }.replace(", ", " · "), style = MaterialTheme.typography.titleMedium, color = t.onSurfaceVariant)
                }
                Spacer(Modifier.height(16.dp)); Buttons()
            }
        } } }
        val m = if (tablet) 24.dp else 16.dp
        Text("Tus emisoras", Modifier.padding(start = m, top = 16.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Grid(d.mine, if (tablet) 10 else 4, st.uuid, false, m, s.primary)
        Text("Descubre más", Modifier.padding(start = m, top = 24.dp, bottom = 12.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Grid(d.more, if (tablet) 10 else 4, null, true, m); Spacer(Modifier.height(24.dp))
    }
}
