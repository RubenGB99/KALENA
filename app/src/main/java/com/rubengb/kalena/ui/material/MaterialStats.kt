package com.rubengb.kalena.ui.material

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.data.recap.StatsPeriod
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.stats.StatsColors
import com.rubengb.kalena.ui.stats.StatsIcon
import com.rubengb.kalena.ui.stats.StatsLook
import com.rubengb.kalena.ui.stats.StatsText
import com.rubengb.kalena.ui.stats.StatsType
import com.rubengb.kalena.ui.theme.AdaptiveRoundedShape

/**
 * «Estadísticas de escucha» in style Material (3.1.0): the cards on surface-container with 24
 * corners as Perfil's groups, Google Sans Flex in the prototype's weights, the colours of what is
 * playing, and Expressive's connected button group for Semana · Mes · Año (the chosen one turns
 * round and filled).
 */
object MaterialStatsLook : StatsLook {
    @Composable override fun colors(): StatsColors {
        val s = MaterialTheme.colorScheme
        // Rubén, 10-nov, 18:27: up in green and down in red, whatever is playing. Contrast measured
        // on surface, surface-container and -high: dark ≥ 7,2 (green) and ≥ 5,0 (red); light ≥ 4,3 and ≥ 5,0.
        val dark = s.surface.luminance() < 0.5f
        return StatsColors(
            fg = s.onSurface, fgVariant = s.onSurfaceVariant, accent = s.primary, chart = s.primary,
            track = s.surfaceContainerHighest,
            up = if (dark) Color(0xFF5BD27A) else Color(0xFF188038),
            down = if (dark) Color(0xFFFF6B6B) else Color(0xFFC5221F),
            newBg = s.tertiaryContainer, newFg = s.onTertiaryContainer,
        )
    }

    @Composable override fun type(): StatsType {
        val f = materialFamily
        val ty = MaterialTheme.typography
        return StatsType(
            heading = TextStyle(fontFamily = f, fontWeight = FontWeight(750), fontSize = 28.sp, lineHeight = 36.sp, letterSpacing = (-0.2).sp),
            big = TextStyle(fontFamily = f, fontWeight = FontWeight(800), fontSize = 64.sp, lineHeight = 68.sp, letterSpacing = (-1).sp),
            sentence = TextStyle(fontFamily = f, fontWeight = FontWeight(750), fontSize = 30.sp, lineHeight = 38.sp, letterSpacing = (-0.3).sp),
            label = ty.labelLarge,
            cardName = TextStyle(fontFamily = f, fontWeight = FontWeight(700), fontSize = 20.sp, lineHeight = 26.sp),
            section = TextStyle(fontFamily = f, fontWeight = FontWeight(750), fontSize = 22.sp, lineHeight = 28.sp),
            rowTitle = ty.titleMedium,
            rowDetail = ty.bodyMedium,
            body = ty.bodyLarge,
        )
    }

    override val cardShape: Shape = RoundedCornerShape(24.dp)
    override val coverShape: Shape = AdaptiveRoundedShape(fraction = 0.12f, min = 10.dp, max = 20.dp)

    @Composable override fun Page(title: String, contentPadding: PaddingValues, content: LazyListScope.() -> Unit) {
        val navigator = LocalNavigator.current
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            MaterialPageBar(title, navigator::back)
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp),
                content = content,
            )
        }
    }

    @Composable override fun Card(modifier: Modifier, onClick: (() -> Unit)?, label: String?, content: @Composable ColumnScope.() -> Unit) {
        val s = MaterialTheme.colorScheme
        Column(
            modifier.clip(cardShape).background(s.surfaceContainer)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = label?.let { "Ver $it" }, onClick = onClick) else Modifier)
                .padding(16.dp),
        ) {
            if (label != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = s.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (onClick != null) MSym("chevron_right", size = 20.dp, tint = s.onSurfaceVariant)
            }
            content()
        }
    }

    @Composable override fun Choice(selected: StatsPeriod.Kind, onSelect: (StatsPeriod.Kind) -> Unit, modifier: Modifier) {
        val s = MaterialTheme.colorScheme
        val kinds = StatsPeriod.Kind.entries
        Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            kinds.forEachIndexed { i, k ->
                val on = k == selected
                // Connected: the outer ends round, the inner ones nearly square; the chosen one round whole.
                val outer = 24.dp
                val inner by animateDpAsState(if (on) 24.dp else 8.dp, label = "inner")
                val start = if (i == 0) outer else inner
                val end = if (i == kinds.lastIndex) outer else inner
                val bg by animateColorAsState(if (on) s.primary else s.surfaceContainerHigh, label = "bg")
                val fg by animateColorAsState(if (on) s.onPrimary else s.onSurfaceVariant, label = "fg")
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end))
                        .background(bg).selectable(on, role = Role.Tab) { onSelect(k) },
                    contentAlignment = Alignment.Center,
                ) { Text(StatsText.kindLabel(k), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight(if (on) 700 else 500)), color = fg) }
            }
        }
    }

    @Composable override fun Icon(icon: StatsIcon, tint: Color, size: Dp) = MSym(
        when (icon) {
            StatsIcon.ARTIST -> "artist"
            StatsIcon.SONG -> "music_note"
            StatsIcon.ALBUM -> "album"
            StatsIcon.CHEVRON -> "chevron_right"
        },
        size = size, tint = tint,
    )
}
