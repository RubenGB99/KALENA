package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork

/** PROPOSAL (24-dic, pictures only): the album's new look on playlists and artists. Not in any version. */
class IdeaSong(val title: String, val artist: String, val length: String, val art: ArtworkRef)

private val sharp = RoundedCornerShape(0.dp)

@Composable
private fun Play(modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    Row(modifier.height(56.dp).clip(CircleShape).background(s.onSurface), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        MSym("play_arrow", fill = true, tint = s.surface); Spacer(Modifier.width(8.dp))
        Text("Reproducir", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = s.surface, maxLines = 1, softWrap = false)
    }
}

/** Kalena's K in its cookie, before «Playlist». */
@Composable
private fun PlaylistLine() {
    val s = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        Box(Modifier.size(32.dp).clip(CookieShape).background(s.primary), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.rubengb.kalena.R.drawable.kalena_logo_white), null, Modifier.size(17.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(s.onPrimary))
        }
        Text("Playlist", style = MaterialTheme.typography.titleLarge, color = s.primary)
    }
}

@Composable
private fun SongLine(i: Int, a: IdeaSong, now: Boolean, art: Boolean) {
    val s = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp)).background(if (now) s.primary.copy(alpha = 0.14f) else Color.Transparent).height(if (art) 64.dp else 58.dp).padding(start = if (art) 12.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art) Box(Modifier.size(48.dp)) {
            Artwork(a.art, null, Modifier.fillMaxSize(), size = ArtSize.SMALL, shape = RoundedCornerShape(10.dp))
            if (now) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) { MSym("graphic_eq", tint = Color.White) }
        } else Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
            if (now) MSym("graphic_eq", size = 22.dp, tint = s.primary) else Text("$i", style = MaterialTheme.typography.bodyLarge, color = s.onSurfaceVariant)
        }
        Column(Modifier.weight(1f).padding(start = if (art) 14.dp else 10.dp, end = 12.dp)) {
            Text(a.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(if (now) 700 else 500)), color = if (now) s.primary else s.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(a.artist, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(a.length, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { MSym("more_vert", tint = s.onSurfaceVariant) }
    }
}

@Composable
private fun Sort() = Row(Modifier.padding(start = 20.dp, bottom = 6.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    MSym("swap_vert", size = 20.dp, tint = MaterialTheme.colorScheme.primary); Text("Mi orden", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Bar() = Row(Modifier.fillMaxWidth().padding(12.dp, 36.dp)) { OverButton("arrow_back", "Atrás", true) {}; Spacer(Modifier.weight(1f)); OverButton("more_vert", "Más", true) {} }

/** Playlist. [art]: each song with its cover (else its number). */
@Composable
fun PlaylistIdea(title: String, meta: String, cover: ArtworkRef, songs: List<IdeaSong>, sideways: Boolean, art: Boolean) = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.surface)) {
    val s = MaterialTheme.colorScheme
    val head: @Composable (Modifier) -> Unit = { m ->
        Column(m) {
            Text(title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), color = s.onSurface, maxLines = 2)
            PlaylistLine()
            Text(meta, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
            Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Play(Modifier.weight(1f)); HeadButton("shuffle", "Aleatorio") {}; HeadButton("download", "Descargar") {} }
        }
    }
    val rows: @Composable () -> Unit = { Sort(); songs.forEachIndexed { i, a -> SongLine(i + 1, a, i == 2, art) } }
    val side = if (sideways) maxWidth * 0.46f else maxWidth
    Box(Modifier.size(side)) { Artwork(cover, null, Modifier.fillMaxSize(), size = ArtSize.XL, shape = sharp); Shade(s.surface, sides = false, right = sideways) { 0.73f } }
    if (sideways) {
        head(Modifier.align(Alignment.BottomStart).width(side).padding(start = 32.dp, end = 32.dp, bottom = 110.dp))
        Column(Modifier.padding(start = side, top = 84.dp).wrapContentHeight(Alignment.Top, unbounded = true)) { rows() }
    } else Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(top = side - 108.dp)) { head(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 14.dp)); rows() }
    Bar()
}

/** Artist. [split]: on a tablet held sideways, the photo on the left as an album (else a wide band on top). */
@Composable
fun ArtistIdea(name: String, meta: String, photo: ArtworkRef, wide: ArtworkRef, songs: List<IdeaSong>, albums: List<Triple<String, String, ArtworkRef>>, sideways: Boolean, split: Boolean) = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.surface)) {
    val s = MaterialTheme.colorScheme
    val pageW = maxWidth
    val head: @Composable (Modifier, Dp) -> Unit = { m, w ->
        Column(m) {
            Text(name, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), color = s.onSurface, maxLines = 1)
            Text(meta, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
            Row(Modifier.padding(top = 16.dp).width(w), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Play(Modifier.weight(1f)); HeadButton("shuffle", "Aleatorio") {}; HeadButton("sensors", "Mezcla") {}; HeadButton("favorite", "Favorito", fill = true, tint = s.primary) {} }
        }
    }
    val shelf: @Composable (String) -> Unit = { Text(it, Modifier.padding(start = 24.dp, top = 22.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge, color = s.onSurface) }
    val albumsRow: @Composable (Dp) -> Unit = { d ->
        shelf("Álbumes")
        Row(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).padding(start = 24.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            albums.forEach { (t, y, a) -> Column(Modifier.width(d)) { Artwork(a, null, Modifier.size(d), size = ArtSize.MEDIUM, shape = RoundedCornerShape(16.dp)); Text(t, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium, color = s.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(y, style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant) } }
        }
    }
    val face = BiasAlignment(0f, -0.4f)
    if (!sideways || split) {
        val side = if (sideways) maxWidth * 0.46f else maxWidth
        Box(Modifier.size(side)) { Artwork(photo, null, Modifier.fillMaxSize(), size = ArtSize.XL, shape = sharp, alignment = face); Shade(s.surface, sides = false, right = sideways) { 0.73f } }
        if (sideways) {
            head(Modifier.align(Alignment.BottomStart).width(side).padding(start = 32.dp, end = 32.dp, bottom = 110.dp), side - 64.dp)
            Column(Modifier.padding(start = side, top = 62.dp).wrapContentHeight(Alignment.Top, unbounded = true)) { shelf("Canciones"); songs.take(5).forEachIndexed { i, a -> SongLine(i + 1, a, i == 1, true) }; albumsRow(170.dp) }
        } else Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(top = side - 100.dp)) { head(Modifier.padding(horizontal = 24.dp), pageW - 48.dp); shelf("Canciones"); songs.take(4).forEachIndexed { i, a -> SongLine(i + 1, a, i == 1, true) }; albumsRow(150.dp) }
    } else {
        Box(Modifier.fillMaxWidth().height(430.dp)) {
            Artwork(wide, null, Modifier.fillMaxSize(), size = ArtSize.XL, shape = sharp, alignment = BiasAlignment(0f, -0.1f)); Shade(s.surface, sides = false, right = false) { 0.55f }
            head(Modifier.align(Alignment.BottomStart).padding(start = 32.dp, bottom = 10.dp), 440.dp)
        }
        Column(Modifier.padding(top = 430.dp).wrapContentHeight(Alignment.Top, unbounded = true)) {
            shelf("Canciones")
            Row { Column(Modifier.weight(1f)) { songs.take(4).forEachIndexed { i, a -> SongLine(i + 1, a, i == 1, true) } }; Column(Modifier.weight(1f)) { songs.drop(4).take(4).forEachIndexed { i, a -> SongLine(i + 5, a, false, true) } } }
        }
    }
    Bar()
}
