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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
object BarTrial { @Volatile var style = 0; @Volatile var open = false }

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
        // Una tarjeta con la portada grande a la izquierda; a su lado, arriba la canción y abajo las secciones.
        5 -> Box(modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.widthIn(max = 620.dp).fillMaxWidth().height(124.dp).shadow(16.dp, RoundedCornerShape(30.dp)).background(s.surfaceContainerHigh).clickable(onClick = onExpand)) {
                Cover(Modifier.fillMaxHeight().aspectRatio(1f), RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp, topEnd = 14.dp, bottomEnd = 14.dp), big = true)
                Column(Modifier.weight(1f).padding(start = 6.dp, end = 8.dp)) {
                    Row(Modifier.weight(1.05f).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) { Texts(Modifier.weight(1f)); Controls(bare = true) }
                    Line(part, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                    Row(Modifier.weight(1f)) {
                        tabs.forEach { t ->
                            val on = selected(t)
                            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { TrialIcon(t, on, if (on) s.primary else s.onSurfaceVariant, 26.dp) }
                        }
                    }
                }
            }
        }
        // Clásica: lisa, de borde a borde, con los nombres; la canción, una franja con la portada a sangre.
        6 -> Column(modifier.background(s.surface).drawBehind { drawRect(s.surface, size = Size(size.width, size.height + 120.dp.toPx())) }) {
            Line(part, Modifier.fillMaxWidth())
            if (wide) Row(Modifier.fillMaxWidth().height(72.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(0.8f), verticalAlignment = Alignment.CenterVertically) { Cover(Modifier.size(72.dp), androidx.compose.ui.graphics.RectangleShape); Texts(Modifier.weight(1f).padding(horizontal = 14.dp)); Controls(bare = true) }
                Named(tabs, ::selected, Modifier.weight(1f).padding(horizontal = 16.dp))
            } else {
                Row(Modifier.fillMaxWidth().height(64.dp).background(s.surfaceContainer), verticalAlignment = Alignment.CenterVertically) { Cover(Modifier.size(64.dp), androidx.compose.ui.graphics.RectangleShape); Texts(Modifier.weight(1f).padding(horizontal = 14.dp)); Controls(bare = true) }
                Named(tabs, ::selected, Modifier.fillMaxWidth().height(68.dp).padding(horizontal = 6.dp))
            }
        }
        // La portada llena el reproductor y se funde con su color.
        7 -> {
            val song = @Composable { m: Modifier ->
                Box(m.height(72.dp).shadow(14.dp, RoundedCornerShape(24.dp)).background(s.primaryContainer).clickable(onClick = onExpand)) {
                    Cover(Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.62f).fillMaxHeight(), androidx.compose.ui.graphics.RectangleShape, big = true)
                    Box(Modifier.matchParentSize().background(androidx.compose.ui.graphics.Brush.horizontalGradient(0f to s.primaryContainer, 0.42f to s.primaryContainer, 0.8f to s.primaryContainer.copy(alpha = 0.35f), 1f to s.primaryContainer.copy(alpha = 0.25f))))
                    Row(Modifier.fillMaxSize().padding(start = 18.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { Texts(Modifier.weight(1f), s.onSurface.copy(alpha = 0.8f)); Controls() }
                    Line(part, Modifier.align(Alignment.BottomCenter).fillMaxWidth())
                }
            }
            val nav = @Composable { m: Modifier -> Row(m.height(60.dp).shadow(12.dp, RoundedCornerShape(24.dp)).background(s.surfaceContainerHigh).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) { plain(tabs, ::selected, navigator) } }
            if (wide) Row(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { nav(Modifier.weight(1f, false).widthIn(max = 460.dp)); song(Modifier.weight(1f, false).widthIn(max = 460.dp)) }
            else Column(modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { song(Modifier.fillMaxWidth()); nav(Modifier.fillMaxWidth()) }
        }
        // Solo la canción y un botón: al tocarlo salen las secciones.
        8 -> Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), horizontalAlignment = if (wide) Alignment.CenterHorizontally else Alignment.End) {
            val room = if (wide) Modifier.width(560.dp) else Modifier.fillMaxWidth()
            Column(room, horizontalAlignment = Alignment.End) {
                if (BarTrial.open) Column(Modifier.padding(bottom = 8.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEach { t ->
                        val on = selected(t)
                        Row(Modifier.height(54.dp).shadow(10.dp, RoundedCornerShape(27.dp)).background(if (on) s.onSurface else s.surfaceContainerHigh).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(name(t), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(700)), color = if (on) s.surface else s.onSurface)
                            Spacer(Modifier.width(14.dp)); TrialIcon(t, on, if (on) s.surface else s.onSurface, 24.dp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MaterialMiniPlayer(onExpand, Modifier.weight(1f).height(64.dp), cider = true)
                    Box(Modifier.size(64.dp).shadow(12.dp, RoundedCornerShape(if (BarTrial.open) 32.dp else 22.dp)).background(s.primary), contentAlignment = Alignment.Center) {
                        if (BarTrial.open) MSym("close", size = 28.dp, tint = s.onPrimary) else tabs.firstOrNull(::selected)?.let { TrialIcon(it, true, s.onPrimary, 28.dp) }
                    }
                }
            }
        }
        // Más fina y sin color: dos píldoras iguales de ancho y más bajas.
        9 -> {
            val pill = Modifier.clip(RoundedCornerShape(50)).background(s.surfaceContainer)
            if (wide) Row(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                Quiet(tabs, ::selected, Modifier.weight(1f, false).widthIn(max = 480.dp).height(60.dp).then(pill).padding(horizontal = 8.dp), true)
                Song(Modifier.weight(1f, false).widthIn(max = 440.dp).height(60.dp).then(pill), part, true, true, onExpand)
            } else Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Song(Modifier.fillMaxWidth().height(60.dp).then(pill), part, true, true, onExpand)
                Quiet(tabs, ::selected, Modifier.fillMaxWidth().height(54.dp).then(pill).padding(horizontal = 8.dp), true)
            }
        }
        // Juntas: dos bloques pegados, redondos por fuera y casi rectos donde se tocan.
        10 -> {
            val o = 28.dp; val i = 7.dp
            if (wide) Box(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), contentAlignment = Alignment.Center) { Row(Modifier.widthIn(max = 923.dp).clip(RoundedCornerShape(o)).background(s.background), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Quiet(tabs, ::selected, Modifier.weight(1f, false).widthIn(max = 480.dp).height(64.dp).clip(RoundedCornerShape(o, i, i, o)).background(s.surfaceContainerHigh).padding(horizontal = 8.dp), true)
                Song(Modifier.weight(1f, false).widthIn(max = 440.dp).height(64.dp).clip(RoundedCornerShape(i, o, o, i)).background(s.surfaceContainerHigh), part, false, true, onExpand)
            } } else Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).clip(RoundedCornerShape(o)).background(s.background), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Song(Modifier.fillMaxWidth().height(66.dp).clip(RoundedCornerShape(o, o, i, i)).background(s.surfaceContainerHigh), part, false, true, onExpand)
                Quiet(tabs, ::selected, Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(i, i, o, o)).background(s.surfaceContainerHigh).padding(horizontal = 8.dp), true)
            }
        }
        // Una sola tarjeta que flota, con los mismos márgenes de ahora.
        11 -> if (wide) Box(modifier.padding(bottom = 12.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.padding(horizontal = 24.dp).widthIn(max = 920.dp).fillMaxWidth().height(66.dp).clip(RoundedCornerShape(33.dp)).background(s.surfaceContainerHigh), verticalAlignment = Alignment.CenterVertically) {
                Quiet(tabs, ::selected, Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp), false)
                Song(Modifier.weight(1f).fillMaxHeight(), part, false, true, onExpand)
            }
        } else Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).clip(RoundedCornerShape(32.dp)).background(s.surfaceContainerHigh)) {
            Song(Modifier.fillMaxWidth().height(68.dp), part, false, true, onExpand)
            Quiet(tabs, ::selected, Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 10.dp), false)
        }
        // La de ahora, pero la página se apaga detrás: no asoma nada entre las píldoras.
        12 -> {
            val ground = Modifier.drawBehind {
                val up = 70.dp.toPx(); val h = size.height + up + 120.dp.toPx()
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to s.background.copy(alpha = 0f), 0.32f to s.background.copy(alpha = 0.86f), 0.5f to s.background, 1f to s.background, startY = -up, endY = h - up), Offset(0f, -up), Size(size.width, h))
            }
            val pill = Modifier.clip(RoundedCornerShape(50)).background(s.surfaceContainerHigh)
            if (wide) Row(modifier.then(ground).padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f, false).widthIn(max = 560.dp).height(62.dp).then(pill).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) { plain(tabs, ::selected, navigator) }
                Song(Modifier.weight(1f, false).widthIn(max = 420.dp).height(64.dp).then(pill), part, false, true, onExpand)
            } else Column(modifier.then(ground).padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Song(Modifier.fillMaxWidth().height(64.dp).then(pill), part, false, true, onExpand)
                Row(Modifier.fillMaxWidth().height(62.dp).then(pill).padding(horizontal = 7.dp), verticalAlignment = Alignment.CenterVertically) { plain(tabs, ::selected, navigator) }
            }
        }
        // Con las piezas de las pestañas de Biblioteca: el mismo gris liso y la elegida en blanco.
        13 -> {
            val pill = Modifier.clip(RoundedCornerShape(50)).background(s.surfaceContainerHigh)
            val nav = @Composable { m: Modifier -> Marked(navigator, tabs, ::selected, m.height(60.dp).then(pill).padding(horizontal = 6.dp), 60.dp, 44.dp, 22.dp, s.onSurface, s.surface) }
            if (wide) Row(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                nav(Modifier.weight(1f, false).widthIn(max = 500.dp)); Song(Modifier.weight(1f, false).widthIn(max = 440.dp).height(60.dp).then(pill), part, false, true, onExpand)
            } else Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Song(Modifier.fillMaxWidth().height(64.dp).then(pill), part, false, true, onExpand); nav(Modifier.fillMaxWidth())
            }
        }
        // Como las listas: sin cajas, sobre el fondo de la app; la canción es una fila más.
        14 -> {
            val ground = Modifier.drawBehind {
                val up = 28.dp.toPx()
                drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(s.surface.copy(alpha = 0f), s.surface), startY = -up, endY = 0f), Offset(0f, -up), Size(size.width, up))
                drawRect(s.surface, size = Size(size.width, size.height + 120.dp.toPx()))
            }
            val song = @Composable { m: Modifier ->
                Row(m.clickable(onClick = onExpand), verticalAlignment = Alignment.CenterVertically) {
                    Cover(Modifier.size(52.dp), RoundedCornerShape(12.dp))
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
                        Text(state.current?.title.orEmpty(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(600), fontSize = androidx.compose.ui.unit.TextUnit(17f, androidx.compose.ui.unit.TextUnitType.Sp)), color = s.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(state.current?.artistLine.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (wide) { Spacer(Modifier.height(5.dp)); Line(part, Modifier.fillMaxWidth()) }
                    }
                    Controls(bare = true)
                }
            }
            if (wide) Row(modifier.then(ground).padding(horizontal = 24.dp).height(72.dp), verticalAlignment = Alignment.CenterVertically) {
                song(Modifier.weight(0.85f)); Spacer(Modifier.width(24.dp)); Marked(navigator, tabs, ::selected, Modifier.weight(1f).fillMaxHeight(), 60.dp, 44.dp, 22.dp, Color.Transparent, s.onSurface)
            } else Column(modifier.then(ground).padding(horizontal = 16.dp)) {
                song(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)); Line(part, Modifier.fillMaxWidth())
                Marked(navigator, tabs, ::selected, Modifier.fillMaxWidth().height(62.dp), 60.dp, 44.dp, 22.dp, Color.Transparent, s.onSurface)
            }
        }
        // Con los cuadros de Ajustes: la elegida, teñida con el color de la portada.
        15 -> {
            val nav = @Composable { m: Modifier -> Marked(navigator, tabs, ::selected, m, 62.dp, 46.dp, 18.dp, s.primary.copy(alpha = 0.2f), s.primary) }
            if (wide) Row(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                val card = Modifier.height(66.dp).clip(RoundedCornerShape(24.dp)).background(s.surfaceContainerHigh)
                nav(Modifier.weight(1f, false).widthIn(max = 500.dp).then(card).padding(horizontal = 8.dp)); Song(Modifier.weight(1f, false).widthIn(max = 440.dp).then(card), part, true, true, onExpand)
            } else Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).clip(RoundedCornerShape(28.dp)).background(s.surfaceContainerHigh)) {
                Song(Modifier.fillMaxWidth().height(68.dp), part, true, true, onExpand); nav(Modifier.fillMaxWidth().height(58.dp).padding(start = 8.dp, end = 8.dp, bottom = 6.dp))
            }
        }
        // La A con el color de la portada en la elegida, y cuatro minirreproductores.
        21, 22, 23, 24, 25, 26, 27 -> {
            val pill = Modifier.clip(RoundedCornerShape(50)).background(s.surfaceContainerHigh)
            val nav = @Composable { m: Modifier -> Marked(navigator, tabs, ::selected, m.height(60.dp).then(pill).padding(horizontal = 6.dp), 60.dp, 44.dp, 22.dp, s.primary, s.onPrimary) }
            val skip = @Composable { Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { MSym("skip_next", fill = true, tint = s.onSurface) } }
            val bare = @Composable { Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { MSym("pause", fill = true, size = 30.dp, tint = s.onSurface) } }
            val match = @Composable { Box(Modifier.size(60.dp, 48.dp).clip(RoundedCornerShape(24.dp)).background(s.primary), contentAlignment = Alignment.Center) { MSym("pause", fill = true, size = 26.dp, tint = s.onPrimary) } }
            val song = @Composable { m: Modifier ->
                Box(m.height(if (BarTrial.style >= 25) 72.dp else 64.dp).then(pill).clickable(onClick = onExpand)) {
                    when (BarTrial.style) {
                        // 1: limpio, con el progreso en el borde de abajo de la píldora.
                        21 -> {
                            Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { Cover(Modifier.size(44.dp), RoundedCornerShape(12.dp)); Texts(Modifier.weight(1f).padding(horizontal = 12.dp)); bare(); skip() }
                            Line(part, Modifier.align(Alignment.BottomCenter).padding(horizontal = 30.dp).fillMaxWidth())
                        }
                        // 2: la pausa con la misma forma y color que la sección elegida.
                        22 -> Row(Modifier.fillMaxSize().padding(start = 10.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(Modifier.size(44.dp), RoundedCornerShape(12.dp))
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) { Texts(Modifier); Spacer(Modifier.height(5.dp)); Line(part, Modifier.fillMaxWidth()) }
                            skip()
                            Box(Modifier.size(60.dp, 44.dp).clip(RoundedCornerShape(22.dp)).background(s.primary), contentAlignment = Alignment.Center) { MSym("pause", fill = true, tint = s.onPrimary) }
                        }
                        // 3: portada redonda con el progreso alrededor.
                        23 -> Row(Modifier.fillMaxSize().padding(start = 5.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            val fill = s.primary; val track = s.onSurface.copy(alpha = 0.14f)
                            Box(Modifier.size(54.dp).drawBehind {
                                val w = 3.dp.toPx(); val o = Offset(w / 2, w / 2); val z = Size(size.width - w, size.height - w)
                                drawArc(track, 0f, 360f, false, o, z, style = Stroke(w)); drawArc(fill, -90f, 360f * part, false, o, z, style = Stroke(w, cap = StrokeCap.Round))
                            }, contentAlignment = Alignment.Center) { Cover(Modifier.size(44.dp), CircleShape) }
                            Texts(Modifier.weight(1f).padding(horizontal = 12.dp)); bare(); skip()
                        }
                        // 5 (2 + 4): la portada llena la punta y la pausa, a juego.
                        25 -> Row(Modifier.fillMaxSize().padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(Modifier.size(width = 84.dp, height = 72.dp), androidx.compose.ui.graphics.RectangleShape, big = true)
                            Column(Modifier.weight(1f).padding(start = 14.dp, end = 6.dp)) { Texts(Modifier); Spacer(Modifier.height(6.dp)); Line(part, Modifier.fillMaxWidth()) }
                            skip(); match()
                        }
                        // 6 (2 + 3): portada redonda con el progreso alrededor y la pausa, a juego.
                        26 -> Row(Modifier.fillMaxSize().padding(start = 5.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            val fill = s.primary; val track = s.onSurface.copy(alpha = 0.14f)
                            Box(Modifier.size(62.dp).drawBehind {
                                val w = 3.5.dp.toPx(); val o = Offset(w / 2, w / 2); val z = Size(size.width - w, size.height - w)
                                drawArc(track, 0f, 360f, false, o, z, style = Stroke(w)); drawArc(fill, -90f, 360f * part, false, o, z, style = Stroke(w, cap = StrokeCap.Round))
                            }, contentAlignment = Alignment.Center) { Cover(Modifier.size(51.dp), CircleShape, big = true) }
                            Texts(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)); skip(); match()
                        }
                        // 7: el minirreproductor entero, en un tono oscuro de la portada.
                        27 -> Row(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.lerp(s.surfaceContainerHigh, s.primary, 0.24f)).padding(start = 10.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(Modifier.size(52.dp), RoundedCornerShape(18.dp), big = true)
                            Column(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)) { Texts(Modifier, s.onSurface.copy(alpha = 0.8f)); Spacer(Modifier.height(6.dp)); Line(part, Modifier.fillMaxWidth()) }
                            skip(); match()
                        }
                        // 4: la portada llena la punta izquierda de la píldora.
                        else -> Row(Modifier.fillMaxSize().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(Modifier.size(width = 76.dp, height = 64.dp), androidx.compose.ui.graphics.RectangleShape)
                            Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) { Texts(Modifier); Spacer(Modifier.height(5.dp)); Line(part, Modifier.fillMaxWidth()) }
                            bare(); skip()
                        }
                    }
                }
            }
            if (wide) Row(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                nav(Modifier.weight(1f, false).widthIn(max = 500.dp)); song(Modifier.weight(1f, false).widthIn(max = 440.dp))
            } else Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { song(Modifier.fillMaxWidth()); nav(Modifier.fillMaxWidth()) }
        }
        // La A con la portada entera: 31 tarjeta con esquinas a juego; 32 pausa aparte; 33 progreso en onda.
        31, 32, 33 -> {
            val r = if (BarTrial.style == 31) 24.dp else 34.dp
            val shape = Modifier.clip(RoundedCornerShape(r)).background(s.surfaceContainerHigh)
            val h = 68.dp
            val nav = @Composable { m: Modifier -> Marked(navigator, tabs, ::selected, m.height(if (wide) h else 60.dp).then(shape).padding(horizontal = 6.dp), 60.dp, 46.dp, if (BarTrial.style == 31) 17.dp else 23.dp, s.primary, s.onPrimary) }
            val skip = @Composable { Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { MSym("skip_next", fill = true, tint = s.onSurface) } }
            val song = @Composable { m: Modifier ->
                when (BarTrial.style) {
                    // La portada, más grande, con la misma curva que la tarjeta; el progreso, de lado a lado abajo.
                    31 -> Column(m.height(h + 6.dp).then(shape).clickable(onClick = onExpand).padding(start = 8.dp, end = 8.dp, top = 8.dp)) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Cover(Modifier.size(52.dp), RoundedCornerShape(16.dp), big = true); Texts(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp)); skip()
                            Box(Modifier.size(60.dp, 46.dp).clip(RoundedCornerShape(17.dp)).background(s.primary), contentAlignment = Alignment.Center) { MSym("pause", fill = true, size = 26.dp, tint = s.onPrimary) }
                        }
                        Line(part, Modifier.padding(start = 8.dp, end = 8.dp, top = 5.dp, bottom = 6.dp).fillMaxWidth())
                    }
                    // La pausa, en su propio botón redondo junto a la píldora.
                    32 -> Row(m.height(h), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).fillMaxHeight().then(shape).clickable(onClick = onExpand).padding(start = 12.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(Modifier.size(46.dp), RoundedCornerShape(13.dp))
                            Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) { Texts(Modifier); Spacer(Modifier.height(5.dp)); Line(part, Modifier.fillMaxWidth()) }
                            skip()
                        }
                        Box(Modifier.size(h).clip(CircleShape).background(s.primary), contentAlignment = Alignment.Center) { MSym("pause", fill = true, size = 30.dp, tint = s.onPrimary) }
                    }
                    // El progreso en onda, como el del reproductor.
                    else -> Row(m.height(h).then(shape).clickable(onClick = onExpand).padding(start = 12.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(Modifier.size(46.dp), RoundedCornerShape(13.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp)) {
                            Texts(Modifier); Spacer(Modifier.height(3.dp))
                            val fill = s.primary; val track = s.onSurface.copy(alpha = 0.16f)
                            Box(Modifier.fillMaxWidth().height(9.dp).drawBehind {
                                val w = 3.dp.toPx(); val mid = size.height / 2; val end = size.width * part; val len = 18.dp.toPx(); val amp = 2.6.dp.toPx()
                                drawLine(track, Offset(end + 6.dp.toPx(), mid), Offset(size.width - w / 2, mid), w, StrokeCap.Round)
                                val path = androidx.compose.ui.graphics.Path().apply { moveTo(w / 2, mid); var x = w / 2; while (x < end) { x += 1f; lineTo(x, mid - amp * kotlin.math.sin((x - w / 2) / len * 2 * Math.PI).toFloat()) } }
                                drawPath(path, fill, style = Stroke(w, cap = StrokeCap.Round))
                            })
                        }
                        skip()
                        Box(Modifier.size(60.dp, 46.dp).clip(RoundedCornerShape(23.dp)).background(s.primary), contentAlignment = Alignment.Center) { MSym("pause", fill = true, size = 26.dp, tint = s.onPrimary) }
                    }
                }
            }
            if (wide) Row(modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
                nav(Modifier.weight(1f, false).widthIn(max = 500.dp).then(if (BarTrial.style == 31) Modifier.heightIn(min = h + 6.dp) else Modifier)); song(Modifier.weight(1f, false).widthIn(max = 460.dp))
            } else Column(modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { song(Modifier.fillMaxWidth()); nav(Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun Texts(modifier: Modifier, artistColor: Color? = null) {
    val s = MaterialTheme.colorScheme
    val song = LocalAppContainer.current.player.state.collectAsStateWithLifecycle().value.current ?: return
    Column(modifier) {
        Text(song.title, style = MaterialTheme.typography.titleMedium, color = s.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artistLine, style = MaterialTheme.typography.bodyMedium, color = artistColor ?: s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Cover(modifier: Modifier, shape: androidx.compose.ui.graphics.Shape, big: Boolean = false) {
    val song = LocalAppContainer.current.player.state.collectAsStateWithLifecycle().value.current ?: return
    com.rubengb.kalena.ui.components.Artwork(song.artwork, contentDescription = null, modifier = modifier, size = if (big) com.rubengb.kalena.ui.components.ArtSize.LARGE else com.rubengb.kalena.ui.components.ArtSize.SMALL, shape = shape)
}

@Composable
private fun Controls(bare: Boolean = false) {
    val s = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).clip(CircleShape).background(if (bare) Color.Transparent else s.primary), contentAlignment = Alignment.Center) { MSym("pause", fill = true, size = if (bare) 30.dp else 24.dp, tint = if (bare) s.onSurface else s.onPrimary) }
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { MSym("skip_next", fill = true, tint = s.onSurface) }
}

/** La canción, sin superficie: portada, textos (con el progreso debajo si [line]) y controles. */
@Composable
private fun Song(modifier: Modifier, part: Float, bare: Boolean, line: Boolean, onExpand: () -> Unit) =
    Row(modifier.clickable(onClick = onExpand).padding(start = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(Modifier.size(44.dp), RoundedCornerShape(12.dp))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) { Texts(Modifier); if (line) { Spacer(Modifier.height(5.dp)); Line(part, Modifier.fillMaxWidth()) } }
        Controls(bare)
    }

/** Las secciones con la marca que se pida para la elegida. */
@Composable
private fun Marked(nav: AppNavigator, tabs: List<TopLevel>, selected: (TopLevel) -> Boolean, modifier: Modifier, w: Dp, h: Dp, corner: Dp, ground: Color, ink: Color) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val s = MaterialTheme.colorScheme
    tabs.forEach { t ->
        val on = selected(t)
        Box(Modifier.weight(1f).fillMaxHeight().clickable { t.openPage?.invoke(nav) ?: nav.openTab(t.route) }.semantics { contentDescription = t.label }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(w, h).clip(RoundedCornerShape(corner)).background(if (on) ground else Color.Transparent), contentAlignment = Alignment.Center) { TrialIcon(t, on, if (on) ink else s.onSurfaceVariant, 26.dp) }
        }
    }
}

/** Las secciones, sobrias: la elegida con el icono relleno y, si [mark], una píldora gris suave detrás. */
@Composable
private fun Quiet(tabs: List<TopLevel>, selected: (TopLevel) -> Boolean, modifier: Modifier, mark: Boolean) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val s = MaterialTheme.colorScheme
    tabs.forEach { t ->
        val on = selected(t)
        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(width = 58.dp, height = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on && mark) s.onSurface.copy(alpha = 0.12f) else Color.Transparent), contentAlignment = Alignment.Center) {
                TrialIcon(t, on, if (on) s.onSurface else s.onSurfaceVariant.copy(alpha = 0.75f), 26.dp)
            }
        }
    }
}

@Composable
private fun Named(tabs: List<TopLevel>, selected: (TopLevel) -> Boolean, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val s = MaterialTheme.colorScheme
    tabs.forEach { t ->
        val on = selected(t)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) { TrialIcon(t, on, if (on) s.onSurface else s.onSurfaceVariant, 26.dp) }
            Text(name(t), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight(if (on) 750 else 500)), color = if (on) s.onSurface else s.onSurfaceVariant, maxLines = 1)
        }
    }
}

private fun name(t: TopLevel) = if (t.isProfile) "Perfil" else t.label

@Composable
private fun Line(part: Float, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    Box(modifier.height(3.dp).drawBehind {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(s.onSurface.copy(alpha = 0.12f), cornerRadius = r)
        drawRoundRect(s.primary, size = Size(size.width * part, size.height), cornerRadius = r)
    })
}
