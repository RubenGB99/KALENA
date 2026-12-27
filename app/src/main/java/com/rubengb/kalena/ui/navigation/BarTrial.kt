package com.rubengb.kalena.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.rubengb.kalena.ui.material.MSym
import com.rubengb.kalena.ui.material.MaterialMiniPlayer
import com.rubengb.kalena.ui.material.chosen
import com.rubengb.kalena.ui.material.onChosen

/** PROPUESTA (27-dic, segunda ronda de la barra de abajo): solo capturas de esta rama, nunca fusionar. 1 de una pieza; 2 botones sueltos; 3 todo en una línea; 4 la canción llena su píldora. */
object BarTrial { @Volatile var style = 0 }

@Composable
private fun TrialIcon(item: TopLevel, sel: Boolean, tint: Color, size: Dp = 26.dp) {
    if (item.isProfile) com.rubengb.kalena.ui.profile.UserAvatar(size = 32.dp, decorative = true)
    else materialSymbolOf(item)?.let { MSym(it, size = size, fill = sel, weight = if (sel) 500 else 400, tint = tint) }
}

@Composable
private fun RowScope.plain(tabs: List<TopLevel>, selected: (TopLevel) -> Boolean, navigator: AppNavigator) {
    val s = MaterialTheme.colorScheme
    tabs.forEach { t ->
        val on = selected(t)
        Box(Modifier.weight(1f).fillMaxHeight().clickable { navigator.openTab(t.route) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (on) s.chosen else Color.Transparent), contentAlignment = Alignment.Center) { TrialIcon(t, on, if (on) s.onChosen else s.onSurfaceVariant) }
        }
    }
}

@Composable
internal fun TrialBottom(destination: NavDestination?, navigator: AppNavigator, onExpand: () -> Unit, showMini: Boolean, wide: Boolean, modifier: Modifier) {
    val bar = rememberBarPages()
    fun selected(t: TopLevel) = destination?.hierarchy?.any { t.matches(it) } == true
    val tabs = bar.pages.first() + bar.profile
    val s = MaterialTheme.colorScheme
    val c = LocalAppContainer.current
    val state by c.player.state.collectAsStateWithLifecycle()
    val position by c.player.position.collectAsStateWithLifecycle()
    val part = if (state.durationMs > 0) (position.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    when (BarTrial.style) {
        1 -> if (wide) Box(modifier.padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.widthIn(max = 992.dp).padding(horizontal = 24.dp).fillMaxWidth().height(76.dp).shadow(12.dp, RoundedCornerShape(28.dp)).background(s.surfaceContainer), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1.15f).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { plain(tabs, ::selected, navigator) }
                if (showMini) {
                    Box(Modifier.width(1.dp).height(40.dp).background(s.outlineVariant))
                    Column(Modifier.weight(1f)) {
                        MaterialMiniPlayer(onExpand, Modifier.fillMaxWidth().weight(1f).padding(horizontal = 4.dp), cider = true)
                        Line(part, Modifier.fillMaxWidth().padding(start = 14.dp, end = 20.dp))
                        Spacer(Modifier.height(7.dp))
                    }
                }
            }
        } else Column(
            modifier.drawBehind {
                // Anclada: llega al borde de abajo de la pantalla.
                drawRoundRect(s.surfaceContainer, size = Size(size.width, size.height + 120.dp.toPx()), cornerRadius = CornerRadius(28.dp.toPx()))
            },
        ) {
            if (showMini) {
                MaterialMiniPlayer(onExpand, Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 10.dp, vertical = 4.dp), cider = true)
                Line(part, Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(64.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) { plain(tabs, ::selected, navigator) }
        }
        2 -> {
            val buttons = @Composable { m: Modifier ->
                Row(m.height(56.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEach { t ->
                        val on = selected(t)
                        Row(
                            Modifier.weight(if (on) 2.3f else 1f).fillMaxHeight().shadow(8.dp, RoundedCornerShape(if (on) 28.dp else 18.dp)).background(if (on) s.onSurface else s.surfaceContainerHigh).clickable { navigator.openTab(t.route) },
                            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TrialIcon(t, on, if (on) s.surface else s.onSurfaceVariant, 24.dp)
                            if (on) Text(if (t.isProfile) "Perfil" else t.label, Modifier.padding(start = 8.dp), color = s.surface, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight(700)), maxLines = 1)
                        }
                    }
                }
            }
            if (wide) Row(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                buttons(Modifier.weight(1f, fill = false).widthIn(max = 520.dp))
                if (showMini) MaterialMiniPlayer(onExpand, Modifier.weight(1f, fill = false).widthIn(max = 420.dp).height(64.dp), cider = true)
            } else Column(modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showMini) MaterialMiniPlayer(onExpand, Modifier.fillMaxWidth().height(64.dp), cider = true)
                buttons(Modifier.fillMaxWidth())
            }
        }
        3 -> Box(modifier.padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
            Row(
                Modifier.widthIn(max = if (wide) 860.dp else Dp.Unspecified).padding(horizontal = 12.dp).fillMaxWidth().height(68.dp).shadow(12.dp, RoundedCornerShape(50)).background(s.surfaceContainerHigh).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val song = state.current
                if (showMini && song != null) {
                    Row(Modifier.then(if (wide) Modifier.weight(0.8f) else Modifier).clickable(onClick = onExpand), verticalAlignment = Alignment.CenterVertically) {
                        val fill = s.primary; val track = s.onSurface.copy(alpha = 0.14f)
                        Box(Modifier.size(54.dp).drawBehind {
                            val w = 3.dp.toPx(); val o = Offset(w / 2, w / 2); val z = Size(size.width - w, size.height - w)
                            drawArc(track, 0f, 360f, false, o, z, style = Stroke(w)); drawArc(fill, -90f, 360f * part, false, o, z, style = Stroke(w, cap = StrokeCap.Round))
                        }, contentAlignment = Alignment.Center) {
                            com.rubengb.kalena.ui.components.Artwork(song.artwork, contentDescription = null, modifier = Modifier.size(44.dp), size = com.rubengb.kalena.ui.components.ArtSize.SMALL, shape = CircleShape)
                        }
                        if (wide) Column(Modifier.padding(start = 12.dp)) {
                            Text(song.title, style = MaterialTheme.typography.titleMedium, color = s.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(Modifier.weight(1f).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) { plain(tabs, ::selected, navigator) }
                if (showMini) Box(Modifier.padding(start = 4.dp).size(48.dp).clip(CircleShape).background(s.primary).clickable { c.player.togglePlayPause() }, contentAlignment = Alignment.Center) {
                    MSym(if (state.isPlaying) "pause" else "play_arrow", fill = true, tint = s.onPrimary)
                }
            }
        }
    }
}

@Composable
private fun Line(part: Float, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    Box(modifier.height(3.dp).drawBehind {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(s.onSurface.copy(alpha = 0.12f), cornerRadius = r)
        drawRoundRect(s.primary, size = Size(size.width * part, size.height), cornerRadius = r)
    })
}
