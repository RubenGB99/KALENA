package com.rubengb.kalena.ui.stats

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.recap.StatsPeriod
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.theme.KalenaShapes
import com.rubengb.kalena.ui.theme.Sonora
import com.rubengb.kalena.ui.theme.glass
import com.rubengb.kalena.ui.theme.headerStyle

/**
 * «Estadísticas de escucha» in style Galaxy (Leo, 10-nov, from Rubén's draft in 6933c5a): the same pages
 * dressed as Galaxy's own (Perfil, Actualizaciones): glass cards, Kalena's accent, the title in
 * ZunekiKalena under the round glass back arrow, and a glass capsule for Semana · Mes · Año whose
 * accent pill slides to the one chosen. Nothing else of Galaxy changes.
 */
object GalaxyStatsLook : StatsLook {
    @Composable override fun colors(): StatsColors {
        val c = Sonora.colors
        return StatsColors(
            fg = c.textPrimary, fgVariant = c.textSecondary, accent = c.accent, chart = c.accent,
            track = c.textPrimary.copy(alpha = if (c.isDark) 0.10f else 0.08f), // Rubén (#69, 3.1.3): what climbs in green, what falls in red, the same
            // shades as Material's (contrast checked there).
            up = if (c.isDark) Color(0xFF5BD27A) else Color(0xFF188038),
            down = if (c.isDark) Color(0xFFFF6B6B) else Color(0xFFC5221F),
            newBg = c.accent.copy(alpha = 0.18f), newFg = c.accent,
        )
    }

    @Composable override fun type(): StatsType {
        val ty = MaterialTheme.typography
        return StatsType(
            heading = ty.titleLarge.copy(fontWeight = FontWeight.Bold),
            big = ty.displayMedium.copy(fontWeight = FontWeight.Bold),
            sentence = ty.headlineMedium.copy(fontWeight = FontWeight.Bold),
            label = ty.labelLarge,
            cardName = ty.titleMedium.copy(fontWeight = FontWeight.Bold),
            section = ty.titleLarge,
            rowTitle = ty.titleMedium,
            rowDetail = ty.bodyMedium,
            body = ty.bodyLarge,
        )
    }

    override val gutter: Dp = 20.dp
    override val cardShape: Shape = KalenaShapes.tile
    override val coverShape: Shape = KalenaShapes.art

    @Composable override fun Page(title: String, contentPadding: PaddingValues, content: LazyListScope.() -> Unit) {
        val navigator = LocalNavigator.current
        val c = Sonora.colors
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(top = 64.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
            ) {
                item(key = "title") {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                        Text(
                            title, style = headerStyle(MaterialTheme.typography.headlineMedium, title), color = c.textPrimary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp).semantics { heading() },
                        )
                    }
                }
                content()
            }
            com.rubengb.kalena.ui.settings.SettingsBackButton(
                onBack = navigator::back,
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 12.dp, top = 8.dp),
            )
        }
    }

    @Composable override fun Card(modifier: Modifier, onClick: (() -> Unit)?, label: String?, content: @Composable ColumnScope.() -> Unit) {
        val c = Sonora.colors
        Column(
            modifier.glass(cardShape)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = label?.let { "Ver $it" }, onClick = onClick) else Modifier)
                .padding(16.dp),
        ) {
            if (label != null) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = c.textSecondary, modifier = Modifier.weight(1f))
                if (onClick != null) androidx.compose.material3.Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
            }
            content()
        }
    }

    @Composable override fun Choice(selected: StatsPeriod.Kind, onSelect: (StatsPeriod.Kind) -> Unit, modifier: Modifier) {
        val c = Sonora.colors
        val kinds = StatsPeriod.Kind.entries
        BoxWithConstraints(modifier.height(48.dp).glass(KalenaShapes.pill).padding(4.dp).selectableGroup()) {
            val w = maxWidth / kinds.size
            val x by animateDpAsState(w * kinds.indexOf(selected), label = "pill")
            Box(Modifier.offset(x = x).width(w).fillMaxHeight().background(c.accent, KalenaShapes.pill))
            Row(Modifier.fillMaxSize()) {
                kinds.forEach { k ->
                    val on = k == selected
                    val fg by animateColorAsState(if (on) Color.White else c.textSecondary, label = "fg")
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(KalenaShapes.pill)
                            .selectable(on, role = Role.Tab) { onSelect(k) },
                        contentAlignment = Alignment.Center,
                    ) { Text(StatsText.kindLabel(k), style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Medium), color = fg) }
                }
            }
        }
    }

    @Composable override fun Icon(icon: StatsIcon, tint: Color, size: Dp) = androidx.compose.material3.Icon(
        when (icon) {
            StatsIcon.ARTIST -> Icons.Rounded.Person
            StatsIcon.SONG -> Icons.Rounded.MusicNote
            StatsIcon.ALBUM -> Icons.Rounded.Album
            StatsIcon.CHEVRON -> Icons.Rounded.ChevronRight
        },
        contentDescription = null, tint = tint, modifier = Modifier.size(size),
    )
}
