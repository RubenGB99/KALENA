package com.rubengb.kalena.ui.material

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.util.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** PROPUESTA (Rubén, 24-dic): la página de álbum, tres ideas. Only pictures: nothing here plays. */
class AlbumIdea(val title: String, val artist: String, val meta: String, val cover: String, val tone: Color, val songs: List<Pair<String, String>>, val now: Int, val more: List<Pair<String, String>>)

private val INK = Color(0xFF121214)

@Composable
fun AlbumIdeaPage(which: Int, a: AlbumIdea) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
    val wide = maxWidth > maxHeight
    val h = maxHeight; val w = maxWidth
    when (which) { 1 -> Living(a, wide, w, h); 2 -> Compact(a, wide); else -> Floating(a, wide) }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 40.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Glass("arrow_back"); if (which != 2) Glass("more_vert")
    }
}

@Composable
private fun Glass(icon: String) = Box(Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.32f)), contentAlignment = Alignment.Center) { MSym(icon, tint = Color.White) }

@Composable
private fun Pic(path: String, modifier: Modifier) {
    val b = remember(path) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    if (b != null) Image(b, null, modifier, contentScale = ContentScale.Crop) else Box(modifier.background(Color.Gray))
}

@Composable
private fun Circle(icon: String, size: Dp, ground: Color, ink: Color, fill: Boolean = false) = Box(Modifier.size(size).clip(CircleShape).background(ground).clickable { }, contentAlignment = Alignment.Center) { MSym(icon, size = size * 0.46f, fill = fill, tint = ink) }

@Composable
private fun Wide(icon: String, text: String, ground: Color, ink: Color, modifier: Modifier) = Row(modifier.height(56.dp).clip(CircleShape).background(ground), Arrangement.Center, Alignment.CenterVertically) {
    MSym(icon, fill = true, tint = ink); Spacer(Modifier.width(8.dp)); Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = ink)
}

/** A song: its number, its name and how long. The album's own artist is not said on every line. */
@Composable
private fun Track(n: Int, name: String, time: String, now: Boolean, ink: Color, soft: Color, mark: Color, tall: Dp = 58.dp, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().height(tall).then(if (now) Modifier.clip(RoundedCornerShape(16.dp)).background(mark.copy(alpha = 0.14f)) else Modifier).padding(start = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) { if (now) MSym("graphic_eq", size = 22.dp, tint = mark) else Text("$n", style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"), color = soft) }
    Text(name, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(if (now) 700 else 500)), color = if (now) mark else ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(time, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = soft)
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { MSym("more_vert", size = 22.dp, tint = soft) }
}

@Composable
private fun Tracks(a: AlbumIdea, ink: Color, soft: Color, mark: Color, tall: Dp = 58.dp) = Column { a.songs.forEachIndexed { i, (n, t) -> Track(i + 1, n, t, i == a.now, ink, soft, mark, tall) } }

@Composable
private fun More(a: AlbumIdea, ink: Color, count: Int, side: Dp) = Column(Modifier.padding(top = 28.dp, bottom = 40.dp)) {
    Text("Más de ${a.artist}", Modifier.padding(horizontal = side), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = ink)
    Row(Modifier.padding(horizontal = side, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        a.more.take(count).forEach { (t, f) -> Column(Modifier.weight(1f)) { Pic(f, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))); Text(t, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    }
}

// ---- 1: the cover from edge to edge, dissolving into the page (as Identificar's window)

@Composable
private fun Living(a: AlbumIdea, wide: Boolean, w: Dp, h: Dp, bare: Boolean = false, veil: Float = 1f, text: (Int) -> Modifier = { Modifier }) {
    val s = MaterialTheme.colorScheme
    val head: @Composable () -> Unit = {
        Column(text(0)) {
        Text(a.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(a.artist, style = MaterialTheme.typography.titleLarge, color = s.primary)
        Text(a.meta, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.72f))
        }
        Row(text(1).padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Wide("play_arrow", "Reproducir", Color.White, INK, Modifier.weight(1f))
            Circle("shuffle", 56.dp, Color.White.copy(alpha = 0.14f), Color.White); Circle("favorite", 56.dp, Color.White.copy(alpha = 0.14f), Color.White)
        }
    }
    if (wide) Row(Modifier.fillMaxSize()) {
        Box(Modifier.width(w * 0.46f).fillMaxHeight()) {
            if (!bare) Pic(a.cover, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().alpha(veil).background(Brush.horizontalGradient(0.55f to Color.Transparent, 1f to s.surface)))
            Box(Modifier.fillMaxSize().alpha(veil).background(Brush.verticalGradient(0.35f to Color.Transparent, 0.8f to s.surface.copy(alpha = 0.9f), 1f to s.surface)))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 32.dp, end = 48.dp, bottom = 36.dp)) { head() }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 28.dp, top = 96.dp)) { a.songs.forEachIndexed { k, (n, t) -> Track(k + 1, n, t, k == a.now, s.onSurface, s.onSurfaceVariant, s.primary, 54.dp, text(2 + k)) } }
    } else Box(Modifier.verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(w * 1.08f)) {
            if (!bare) Pic(a.cover, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().alpha(veil).background(Brush.verticalGradient(0.42f to Color.Transparent, 0.82f to s.surface.copy(alpha = 0.85f), 1f to s.surface)))
        }
        Column(Modifier.padding(top = w * 1.08f - 104.dp)) {
            Column(Modifier.padding(horizontal = 24.dp)) { head() }
            Column(Modifier.padding(horizontal = 12.dp).padding(top = 16.dp)) { a.songs.forEachIndexed { k, (n, t) -> Track(k + 1, n, t, k == a.now, s.onSurface, s.onSurfaceVariant, s.primary, modifier = text(2 + k)) } }
            More(a, s.onSurface, 3, 24.dp)
        }
    }
}

// ---- 2: the songs first: all that is known of the album in one short head

@Composable
private fun Compact(a: AlbumIdea, wide: Boolean) {
    val s = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val side = if (wide) 32.dp else 20.dp
        Row(Modifier.padding(start = side, end = side, top = if (wide) 96.dp else 100.dp), verticalAlignment = Alignment.CenterVertically) {
            Pic(a.cover, Modifier.size(if (wide) 220.dp else 136.dp).clip(RoundedCornerShape(24.dp)))
            Column(Modifier.weight(1f).padding(start = if (wide) 28.dp else 18.dp)) {
                Text(a.title, style = (if (wide) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium).copy(fontWeight = FontWeight(800)), color = s.onSurface, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(a.artist, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium, color = s.primary)
                Text(if (wide) a.meta else a.meta.removePrefix("Álbum · ").substringBeforeLast(" · "), Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = s.onSurfaceVariant)
                if (wide) Actions(s.primary, s.onPrimary, Modifier.padding(top = 18.dp).width(420.dp))
            }
        }
        if (!wide) Actions(s.primary, s.onPrimary, Modifier.padding(horizontal = side).padding(top = 18.dp))
        Spacer(Modifier.height(16.dp))
        if (wide) Row(Modifier.padding(horizontal = side - 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            val half = (a.songs.size + 1) / 2
            listOf(0 until half, half until a.songs.size).forEach { r -> Column(Modifier.weight(1f)) { r.forEach { i -> Track(i + 1, a.songs[i].first, a.songs[i].second, i == a.now, s.onSurface, s.onSurfaceVariant, s.primary, 54.dp) } } }
        } else Box(Modifier.padding(horizontal = side - 8.dp)) { Tracks(a, s.onSurface, s.onSurfaceVariant, s.primary, 56.dp) }
        More(a, s.onSurface, if (wide) 4 else 3, side)
    }
}

@Composable
private fun Actions(ground: Color, ink: Color, modifier: Modifier) {
    val s = MaterialTheme.colorScheme
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Wide("play_arrow", "Reproducir", ground, ink, Modifier.weight(1f))
        listOf("shuffle", "favorite", "more_vert").forEach { Circle(it, 56.dp, s.surfaceContainerHigh, s.onSurface) }
    }
}

// ---- 3: the page of the cover's colour, the cover whole and floating

@Composable
private fun Floating(a: AlbumIdea, wide: Boolean) {
    val soft = Color.White.copy(alpha = 0.7f)
    val shade = Color.Black.copy(alpha = 0.18f)
    val head: @Composable (Dp) -> Unit = { side ->
        Pic(a.cover, Modifier.size(side).shadow(28.dp, RoundedCornerShape(28.dp)).clip(RoundedCornerShape(28.dp)))
        Text(a.title, Modifier.padding(top = 22.dp), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), color = Color.White, textAlign = TextAlign.Center, maxLines = 2)
        Text(a.artist, style = MaterialTheme.typography.titleLarge, color = soft)
        Text(a.meta, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = soft)
        Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Circle("shuffle", 56.dp, Color.White.copy(alpha = 0.13f), Color.White); Circle("play_arrow", 80.dp, Color.White, INK, true); Circle("favorite", 56.dp, Color.White.copy(alpha = 0.13f), Color.White)
        }
    }
    if (wide) Row(Modifier.fillMaxSize().background(a.tone)) {
        Column(Modifier.weight(0.42f).fillMaxHeight(), Arrangement.Center, Alignment.CenterHorizontally) { head(330.dp) }
        Column(Modifier.weight(0.58f).fillMaxHeight().padding(start = 24.dp, end = 24.dp, bottom = 24.dp, top = 96.dp).clip(RoundedCornerShape(32.dp)).background(shade).verticalScroll(rememberScrollState()).padding(16.dp)) { Tracks(a, Color.White, soft, Color.White, 54.dp); More(a, Color.White, 4, 8.dp) }
    } else Column(Modifier.fillMaxSize().background(a.tone).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(92.dp)); head(264.dp)
        Column(Modifier.padding(top = 26.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(shade).padding(horizontal = 12.dp, vertical = 14.dp)) { Tracks(a, Color.White, soft, Color.White); More(a, Color.White, 3, 12.dp) }
    }
}


// ---- the flight of idea 1: out of the card and back into it

private fun part(p: Float, from: Float, to: Float): Float { val t = ((p - from) / (to - from)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

/** [p] 0 = the card in its list, 1 = the page. [hold] 0–1: how far the finger takes the page back (Android's gesture). */
@Composable
fun AlbumFlight(a: AlbumIdea, covers: List<Pair<String, String>>, p: Float, hold: Float, finger: androidx.compose.ui.geometry.Offset?) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
    val s = MaterialTheme.colorScheme
    val wide = maxWidth > maxHeight; val w = maxWidth; val h = maxHeight
    val cols = if (wide) 5 else 2; val side = if (wide) 32.dp else 20.dp; val gap = 16.dp
    val cell = (w - side * 2 - gap * (cols - 1)) / cols; val top = if (wide) 150.dp else 170.dp; val row = cell + 58.dp
    val mine = if (wide) 1 else 1
    // The list stays where it is, going a little back and darker.
    Box(Modifier.fillMaxSize().graphicsLayer { val k = lerp(1f, 0.96f, part(p, 0f, 0.6f)); scaleX = k; scaleY = k }) {
        Text("Álbumes", Modifier.offset(side, top - 66.dp), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight(800)), color = s.onSurface)
        covers.forEachIndexed { i, (t, f) ->
            Column(Modifier.offset(side + (cell + gap) * (i % cols), top + row * (i / cols)).width(cell)) {
                Box(Modifier.size(cell)) { if (i != mine || p == 0f) Pic(f, Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp))) }
                Text(t, Modifier.padding(top = 8.dp, start = 4.dp), style = MaterialTheme.typography.titleSmall, color = s.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    if (p > 0f) Box(
        Modifier.fillMaxSize().graphicsLayer {
            // With the finger: smaller, to the side it goes, its corners rounding.
            val k = lerp(1f, 0.86f, hold); scaleX = k; scaleY = k; translationX = size.width * 0.05f * hold
            clip = hold > 0f; shape = RoundedCornerShape(36.dp)
        },
    ) {
        Box(Modifier.fillMaxSize().alpha(part(p, 0.05f, 0.55f)).background(s.surface))
        val c = part(p, 0f, 0.82f)
        val toW = if (wide) w * 0.46f else w; val toH = if (wide) h else w * 1.08f
        val x = side + (cell + gap) * (mine % cols); val y = top + row * (mine / cols)
        Pic(a.cover, Modifier.offset(x * (1 - c), y * (1 - c)).size(cell + (toW - cell) * c, cell + (toH - cell) * c).clip(RoundedCornerShape(20.dp * (1 - c))))
        Living(a, wide, w, h, bare = true, veil = part(p, 0.28f, 0.66f)) { n ->
            val from = 0.52f + minOf(n, 9) * 0.025f
            val t = part(p, from, from + 0.25f)
            Modifier.graphicsLayer { alpha = t; translationY = 28.dp.toPx() * (1 - t) }
        }
        Row(Modifier.fillMaxWidth().alpha(part(p, 0.6f, 0.95f)).padding(start = 12.dp, end = 12.dp, top = 40.dp), horizontalArrangement = Arrangement.SpaceBetween) { Glass("arrow_back"); Glass("more_vert") }
    }
    if (finger != null) Box(Modifier.offset(w * finger.x - 22.dp, h * finger.y - 22.dp).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.45f)))
}
