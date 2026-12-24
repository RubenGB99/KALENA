package com.rubengb.kalena.ui.identify

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.identify.IdentifyIdeas.Moment
import com.rubengb.kalena.ui.theme.Sonora

/**
 * PROPUESTA 4 (Rubén, 24-dic: «me gusta como busca actualmente… lo que quiero cambiar más es el
 * comportamiento y la información con los resultados»): the search as it is; the results, new.
 */
@Composable
internal fun ResultsIdea(wide: Boolean, padding: PaddingValues) {
    val m = IdentifyIdeas.moment
    val songs = IdentifyIdeas.songs
    val song = if (m == Moment.NOT_MINE) songs[1] else songs[0]
    val found = m == Moment.FOUND || m == Moment.NOT_MINE
    val floor = padding.calculateBottomPadding().coerceAtMost(100.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        if (m != Moment.LIST) Glows(m, Offset(if (wide) w * 0.26f else w / 2, h * if (found) 0.24f else 0.36f), if (wide) w * 0.08f else w * 0.2f, song.tint)
        if (wide) Row(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Title("Identificar canción", Modifier.padding(top = 12.dp))
                Column(Modifier.weight(1f).fillMaxWidth().padding(bottom = 84.dp), Arrangement.Center, Alignment.CenterHorizontally) { if (found) { Sheet(song, true); Spacer(Modifier.height(20.dp)); Action(IdentifyIcon, "Identificar otra", modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp)) } else Search(m, true) }
            }
            Column(Modifier.weight(1f).padding(top = 20.dp)) {
                if (found) { MoreOf(song); Spacer(Modifier.height(24.dp)); Head("Identificadas"); KnownList(songs.drop(if (m == Moment.FOUND) 1 else 2).take(3)) }
                else { Head("Identificadas"); Filters(0); KnownList(songs) }
            }
        } else Box(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Title(if (m == Moment.LIST) "Identificadas" else "Identificar canción", Modifier.fillMaxWidth().padding(vertical = 8.dp))
                when {
                    m == Moment.LIST -> { Filters(2); KnownList(songs.filter { !it.mine }) }
                    found -> { Sheet(song, false); Spacer(Modifier.height(14.dp)); MoreOf(song) }
                    else -> {
                        Spacer(Modifier.height(8.dp)); Search(m, false)
                        if (m != Moment.LISTENING) { Spacer(Modifier.height(24.dp)); Head("Identificadas", "Ver todas"); KnownList(songs.take(3), days = false) }
                    }
                }
            }
            if (found) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(floor + 90.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.4f to ground, 1f to ground)))
                Action(IdentifyIcon, "Identificar otra", modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = floor + 8.dp).fillMaxWidth())
            }
        }
    }
}

/** The search of always (its button, its waves, its glows); what it says, clearer. */
@Composable
private fun Search(m: Moment, wide: Boolean) {
    val on = m == Moment.LISTENING
    val size = if (wide) 210.dp else 150.dp
    if (material) com.rubengb.kalena.ui.material.MaterialIdentifyOrb(on, false, if (on) 0.7f else 0f, !on, false, size, IdentifyIcon, IdentifyIconFilled) {}
    else GalaxyIdentifyButton(on, !on, if (on) 0.7f else 0f, size, null) {}
    Text(
        when (m) { Moment.LISTENING -> "Escuchando…"; Moment.NO_MATCH -> "No la he reconocido"; else -> "Toca para identificar" },
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        when (m) { Moment.LISTENING -> "Si la reconozco antes, te lo digo al momento"; Moment.NO_MATCH -> "He escuchado dos veces. Acércate más a la música"; else -> "Se pausa tu música mientras escucho" },
        style = MaterialTheme.typography.bodyMedium, color = soft, textAlign = TextAlign.Center,
    )
    if (on) { Spacer(Modifier.height(22.dp)); Action(Icons.Rounded.Close, "Cancelar") }
    if (m == Moment.NO_MATCH) { Spacer(Modifier.height(18.dp)); Action(Icons.Rounded.Refresh, "Probar otra vez", true) }
}

@Composable
private fun Head(text: String, more: String? = null) = Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary)
    if (more != null) Text(more, style = MaterialTheme.typography.labelLarge, color = strong)
}

@Composable
private fun Filters(on: Int) = Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf("Todas", "Las tengo", "Por conseguir").forEachIndexed { i, t ->
        Text(
            t, style = MaterialTheme.typography.labelLarge, color = if (i == on) ground else Sonora.colors.textPrimary,
            modifier = Modifier.clip(CircleShape).background(if (i == on) Sonora.colors.textPrimary else card).padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}

/** What was found: which one it is, whether it is yours and how, and what can be done with it. */
@Composable
private fun Sheet(s: IdentifyIdeas.Known, wide: Boolean) = Column(Modifier.fillMaxWidth().widthIn(max = 520.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
        Cover(s, Modifier.size(if (wide) 176.dp else 136.dp).clip(RoundedCornerShape(if (material) 20.dp else 16.dp)))
        Column(Modifier.padding(start = 18.dp)) {
            Text(s.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, maxLines = 3)
            Text(s.artist, style = MaterialTheme.typography.titleMedium, color = Sonora.colors.textPrimary.copy(alpha = 0.85f))
            Text("${s.album} · 2025", style = MaterialTheme.typography.bodyMedium, color = soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    Spacer(Modifier.height(14.dp))
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (s.mine) strong.copy(alpha = 0.14f) else card).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (s.mine) Icons.Rounded.CheckCircle else Icons.Rounded.LibraryMusic, null, tint = if (s.mine) strong else soft, modifier = Modifier.size(26.dp))
        Column(Modifier.padding(start = 14.dp)) {
            Text(if (s.mine) "La tienes en tu biblioteca" else "No la tienes en tu biblioteca", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary)
            Text(if (s.mine) "FLAC · la has escuchado 24 veces" else "Pero tienes 4 álbumes de ${s.artist}", style = MaterialTheme.typography.bodySmall, color = soft)
        }
    }
    Spacer(Modifier.height(14.dp))
    Action(Icons.Rounded.PlayArrow, if (s.mine) "Reproducir" else "Escuchar 30 s", true, Modifier.fillMaxWidth())
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        val l: List<Pair<ImageVector, String>> = if (s.mine) listOf(Icons.AutoMirrored.Rounded.QueueMusic to "A la cola", Icons.AutoMirrored.Rounded.PlaylistAdd to "A playlist", Icons.Rounded.Album to "Ver álbum", Icons.Rounded.MoreHoriz to "Más")
        else listOf(Icons.AutoMirrored.Rounded.OpenInNew to "Spotify", Icons.Rounded.Person to "Artista", Icons.Rounded.Share to "Compartir", Icons.Rounded.MoreHoriz to "Más")
        l.forEach { (i, t) -> Named(i, t, 84.dp) }
    }
}

@Composable
private fun MoreOf(s: IdentifyIdeas.Known) = Column(Modifier.fillMaxWidth()) {
    Head(if (s.mine) "Más de ${s.artist}" else "De ${s.artist} sí tienes")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IdentifyIdeas.more.filter { it.album != s.album }.take(3).forEach { a ->
            Column(Modifier.weight(1f).clickable { }) {
                Cover(a, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)))
                Text(a.album, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
