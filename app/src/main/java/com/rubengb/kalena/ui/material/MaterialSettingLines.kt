package com.rubengb.kalena.ui.material

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.ui.theme.Expressive

/*
 * The sections of «Ajustes» in style Material (Rubén, 27-dic: the mix of «Lista limpia» and
 * «Mosaico»): the same line as the list outside (its symbol, its name, what it is set to at its
 * end), no boxes nor hairlines; and tiles only where several switches go one after another. The
 * colours are the theme's, so what is on follows the cover that plays.
 */

/** From the edge of a line to its symbol, and from there to its name: what is under a name starts there. */
internal val SettingLineText = 56.dp

/** A group of a section: its heading, as the list outside, and its lines. */
@Composable
internal fun MaterialSettingsSection(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        if (title.isNotBlank()) BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 24.dp, bottom = 8.dp)) {
            // On one line when it goes in with slightly smaller letters; whole on two if not.
            val base = MaterialTheme.typography.titleLarge
            val measurer = rememberTextMeasurer()
            val style = remember(title, base, constraints.maxWidth, measurer) {
                generateSequence(base.fontSize.value) { it - 0.5f }.takeWhile { it >= 18f }.map { base.copy(fontSize = it.sp) }
                    .firstOrNull { measurer.measure(title, it, maxLines = 1, softWrap = false).size.width <= constraints.maxWidth } ?: base
            }
            Text(title, Modifier.semantics { heading() }, style = style, color = MaterialTheme.colorScheme.onSurface)
        }
        else androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        content()
    }
}

@Composable
private fun lineTitle() = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700))

/**
 * [title], with [value] at its end when both go in on one line and under it when not (never a name
 * broken in half by its value); [under], the explanation, below.
 */
@Composable
private fun LineTexts(title: String, value: String?, under: String?, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val small = MaterialTheme.typography.bodyMedium
    Layout(
        {
            Text(title, style = lineTitle(), color = scheme.onSurface)
            Text(value.orEmpty(), style = small, color = scheme.onSurfaceVariant)
            if (under != null) Text(under, style = small, color = scheme.onSurfaceVariant)
        },
        modifier,
    ) { m, c ->
        val gap = 12.dp.roundToPx()
        val loose = Constraints(maxWidth = c.maxWidth)
        val valueWidth = if (value.isNullOrEmpty()) 0 else m[1].maxIntrinsicWidth(Constraints.Infinity)
        val beside = valueWidth > 0 && m[0].maxIntrinsicWidth(Constraints.Infinity) + gap + valueWidth <= c.maxWidth
        val name = m[0].measure(loose)
        val set = m[1].measure(loose)
        val below = m.getOrNull(2)?.measure(if (beside) Constraints(maxWidth = c.maxWidth - valueWidth - gap) else loose)
        val setBelow = if (valueWidth > 0 && !beside) set.height else 0
        val h = maxOf(name.height + setBelow + (below?.height ?: 0), if (beside) set.height else 0)
        layout(c.maxWidth, h) {
            name.placeRelative(0, 0)
            if (valueWidth > 0) if (beside) set.placeRelative(c.maxWidth - set.width, (h - set.height) / 2) else set.placeRelative(0, name.height)
            below?.placeRelative(0, name.height + setBelow)
        }
    }
}

/** One line: its symbol, its texts and what goes at its end ([modifier] makes it do something). */
@Composable
internal fun MaterialSettingLine(
    title: String,
    symbol: String?,
    value: String? = null,
    under: String? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    end: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).then(modifier).heightIn(min = 60.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp)) { if (symbol != null) MSym(symbol, size = 26.dp, tint = MaterialTheme.colorScheme.onSurface) }
        LineTexts(title, value, under, Modifier.weight(1f).padding(start = 18.dp))
        if (end != null) Box(Modifier.padding(start = 12.dp)) { end() }
    }
}

/** A line that opens something ([arrow]) or does something; without [opens] it only tells. */
@Composable
internal fun MaterialClickLine(title: String, symbol: String?, value: String?, under: String?, enabled: Boolean, opens: Boolean, arrow: Boolean, onClick: () -> Unit) =
    MaterialSettingLine(
        title, symbol, value, under, enabled = enabled,
        modifier = if (opens) Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {},
        end = if (arrow) { { MSym("chevron_right", size = 22.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant) } } else null,
    )

/** A line with a switch: the whole of it toggles. */
@Composable
internal fun MaterialSwitchLine(title: String, symbol: String?, under: String?, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val source = remember { MutableInteractionSource() }
    MaterialSettingLine(
        title, symbol, null, under, enabled = enabled,
        // The line's press reaches the switch, whose handle grows as Material's does.
        modifier = Modifier.toggleable(value = on, enabled = enabled, role = Role.Switch, interactionSource = source, indication = LocalIndication.current, onValueChange = onChange),
        end = { MaterialSwitch(on, source) },
    )
}

/** A name with its value and a slider under them, from where the names start. */
@Composable
internal fun MaterialSliderLine(title: String, symbol: String?, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit, under: String?, enabled: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        MaterialSettingLine(title, symbol, valueLabel, under, Modifier.semantics(mergeDescendants = true) {}, enabled)
        MaterialSlider(value, range, steps, onChange, label = title, modifier = Modifier.padding(start = SettingLineText, end = 12.dp, bottom = 8.dp), enabled = enabled)
    }
}

/** The switches inside are tiles ([MaterialSettingTiles]). */
internal val LocalSettingTiles = staticCompositionLocalOf { false }

/** [layoutId] of a tile that takes the whole row (the one that explains itself). */
internal const val WIDE_TILE = "wide"

/**
 * Switches as tiles, in twos ([across] on a wide page; one by one with big letters). Those with an
 * explanation ([WIDE_TILE]) and one left alone take their whole row.
 */
@Composable
internal fun MaterialSettingTiles(across: Int = 2, content: @Composable () -> Unit) {
    val big = LocalDensity.current.fontScale >= 1.3f
    CompositionLocalProvider(LocalSettingTiles provides true) {
        Layout(content, Modifier.fillMaxWidth().padding(horizontal = 4.dp)) { all, c ->
            val gap = 8.dp.roundToPx()
            val halves = all.filter { it.layoutId != WIDE_TILE }
            // As many as go in with every word whole (never «Cancione s»).
            fun fits(n: Int) = halves.all { it.minIntrinsicWidth(Constraints.Infinity) <= (c.maxWidth - gap * (n - 1)) / n }
            val columns = when {
                big -> 1
                c.maxWidth >= 600.dp.roundToPx() && fits(across) -> across
                fits(2) -> 2
                else -> 1
            }
            val rows = ArrayList<List<Measurable>>()
            var open = ArrayList<Measurable>()
            fun close() { if (open.isNotEmpty()) rows += open; open = ArrayList() }
            all.forEach { m -> if (m.layoutId == WIDE_TILE) { close(); rows += listOf(m) } else { open += m; if (open.size == columns) close() } }
            close()
            var y = 0
            val put = ArrayList<Triple<Placeable, Int, Int>>()
            rows.forEach { r ->
                val each = (c.maxWidth - gap * (r.size - 1)) / r.size
                val h = r.maxOf { it.minIntrinsicHeight(each) }
                r.forEachIndexed { i, m -> put += Triple(m.measure(Constraints.fixed(each, h)), i * (each + gap), y) }
                y += h + gap
            }
            layout(c.maxWidth, (y - gap).coerceAtLeast(0)) { put.forEach { (p, x, top) -> p.placeRelative(x, top) } }
        }
    }
}

/** A switch as a tile: on, tinted with the theme's colour and with its tick; off, only its edge. */
@Composable
internal fun MaterialSwitchTile(title: String, symbol: String?, under: String?, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ground by animateColorAsState(scheme.primary.copy(alpha = if (on) 0.2f else 0f), Expressive.effects(), label = "tile")
    val edge by animateColorAsState(if (on) scheme.outlineVariant.copy(alpha = 0f) else scheme.outlineVariant, Expressive.effects(), label = "tileEdge")
    val mark by animateColorAsState(if (on) scheme.primary else scheme.onSurfaceVariant, Expressive.effects(), label = "tileMark")
    val ink by animateColorAsState(if (on) scheme.onSurface else scheme.onSurfaceVariant, Expressive.effects(), label = "tileInk")
    val corner by animateDpAsState(if (on) 24.dp else 16.dp, Expressive.spatial(), label = "tileCorner")
    val shape = RoundedCornerShape(corner)
    Row(
        Modifier.fillMaxWidth().fillMaxHeight().graphicsLayer { alpha = if (enabled) 1f else 0.6f }.clip(shape).background(ground).border(1.dp, edge, shape)
            .toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (symbol != null) MSym(symbol, size = 24.dp, fill = on, tint = mark)
        Column(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp)) {
            Text(title, style = lineTitle(), color = ink)
            if (under != null) Text(under, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        // Its room is always there: the name never moves as it goes on and off.
        Box(Modifier.size(20.dp).graphicsLayer { alpha = if (on) 1f else 0f }) { MSym("check", size = 20.dp, tint = scheme.primary) }
    }
}
