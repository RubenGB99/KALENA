package com.rubengb.kalena.ui.identify

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora
import kotlin.math.abs
import kotlin.math.sin

/**
 * PROPUESTA 5–7 (Rubén, 24-dic: «al darle se abre una ventana y ves información sobre la canción y
 * quitar lo de Spotify… mostrar de una manera más estética la vista previa, más de app música premium»).
 */
@Composable
fun SongWindowIdea(idea: Int, padding: PaddingValues) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = maxWidth > 700.dp && maxWidth > maxHeight
    ResultsIdea(wide, padding)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.66f)))
    val s = IdentifyIdeas.songs.first()
    when (idea) { 5 -> LivingCover(s, wide); 6 -> Record(s, wide); else -> Card(s, wide) }
}

private val White70 = Color.White.copy(alpha = 0.72f)
private const val PLAYED = 0.42f

/** The cover out of focus, filling: small first, then drawn big. */
@Composable
private fun Blurred(s: IdentifyIdeas.Known, dark: Float, modifier: Modifier) {
    val b = remember(s.file) {
        BitmapFactory.decodeFile(s.file)?.let { android.graphics.Bitmap.createScaledBitmap(it, 96, 96, true) }?.let { android.graphics.Bitmap.createScaledBitmap(it, 10, 10, true) }?.let { android.graphics.Bitmap.createScaledBitmap(it, 160, 160, true) }?.asImageBitmap()
    }
    Box(modifier.background(s.tint)) {
        if (b != null) Image(b, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.High)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dark)))
    }
}

/** The preview's wave: what has sounded, lit; touch it to move. */
@Composable
private fun Wave(modifier: Modifier, count: Int = 46, played: Float = PLAYED) = Canvas(modifier) {
    val step = size.width / count
    repeat(count) { i ->
        val k = 0.22f + 0.78f * abs(sin(i * 0.71f) * 0.55f + sin(i * 0.23f + 1f) * 0.45f)
        val h = size.height * k
        drawRoundRect(Color.White.copy(alpha = if (i < count * played) 1f else 0.30f), Offset(step * i + step * 0.24f, (size.height - h) / 2), Size(step * 0.52f, h), CornerRadius(step))
    }
}

@Composable
private fun PlayDot(size: Dp, glass: Boolean = false) = Box(
    Modifier.size(size).clip(CircleShape).background(if (glass) Color.Black.copy(alpha = 0.42f) else Color.White).then(if (glass) Modifier.border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape) else Modifier),
    contentAlignment = Alignment.Center,
) { Icon(Icons.Rounded.Pause, null, tint = if (glass) Color.White else Color(0xFF111111), modifier = Modifier.size(size * 0.5f)) }

@Composable
private fun Names(s: IdentifyIdeas.Known, centred: Boolean = false) = Column(Modifier.fillMaxWidth(), horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start) {
    Text(s.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = if (centred) TextAlign.Center else TextAlign.Start)
    Text(s.artist, style = MaterialTheme.typography.titleLarge, color = White70, maxLines = 1)
}

private val FACTS = listOf("Álbum" to "So Close To What", "Lanzamiento" to "24 ene 2025", "Género" to "Pop", "Duración" to "2:45")

@Composable
private fun PlayWhole(modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().height(58.dp).clip(CircleShape).background(Color.White), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
) {
    Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF111111)); Spacer(Modifier.width(8.dp))
    Text("Reproducir completa", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color(0xFF111111))
}

@Composable
private fun Grab(modifier: Modifier = Modifier) = Box(modifier.padding(top = 10.dp).size(40.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)))

@Composable
private fun BoxScope.Frame(wide: Boolean, tall: Float, content: @Composable BoxScope.() -> Unit) {
    val r = if (material) 32.dp else 30.dp
    if (wide) Box(Modifier.align(Alignment.Center).size(940.dp, 540.dp).clip(RoundedCornerShape(r)), content = content)
    else Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(tall).clip(RoundedCornerShape(topStart = r, topEnd = r)), content = content)
}

// ---- 5 · the cover fills the top and dissolves into the window

@Composable
private fun BoxScope.LivingCover(s: IdentifyIdeas.Known, wide: Boolean) = Frame(wide, 0.93f) {
    val tone = lerp(Color(0xFF101012), s.tint, 0.34f)
    Box(Modifier.fillMaxSize().background(tone))
    Box(if (wide) Modifier.size(560.dp, 540.dp) else Modifier.fillMaxWidth().aspectRatio(0.92f)) {
        Cover(s, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(if (wide) Brush.horizontalGradient(0.55f to Color.Transparent, 1f to tone) else Brush.verticalGradient(0.45f to Color.Transparent, 1f to tone)))
    }
    if (!wide) Grab(Modifier.align(Alignment.TopCenter))
    Column(
        if (wide) Modifier.align(Alignment.CenterEnd).width(430.dp).padding(end = 36.dp) else Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp).padding(bottom = 28.dp),
    ) {
        Names(s); Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayDot(60.dp)
            Column(Modifier.padding(start = 16.dp)) {
                Wave(Modifier.fillMaxWidth().height(44.dp)); Spacer(Modifier.height(4.dp))
                Row { Text("Vista previa", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = White70); Text("0:12 / 0:30", style = MaterialTheme.typography.labelMedium, color = White70) }
            }
        }
        Spacer(Modifier.height(24.dp))
        FACTS.chunked(2).forEach { pair ->
            Row(Modifier.padding(bottom = 14.dp)) {
                pair.forEach { (k, v) -> Column(Modifier.weight(1f)) { Text(k, style = MaterialTheme.typography.labelMedium, color = White70); Text(v, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
            }
        }
        Spacer(Modifier.height(8.dp)); PlayWhole()
    }
}

// ---- 6 · a record that turns, its ring the 30 seconds

@Composable
private fun Disc(s: IdentifyIdeas.Known, size: Dp) = Box(Modifier.size(size), contentAlignment = Alignment.Center) {
    Canvas(Modifier.fillMaxSize().padding(3.dp)) {
        val st = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
        drawArc(Color.White.copy(alpha = 0.22f), 0f, 360f, false, style = st); drawArc(Color.White, -90f, 360f * PLAYED, false, style = st)
    }
    Box(Modifier.size(size * 0.9f).clip(CircleShape).background(Color(0xFF0B0B0D)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { for (i in 0..9) drawCircle(Color.White.copy(alpha = 0.07f), this.size.minDimension / 2 * (0.99f - i * 0.022f), style = Stroke(1.dp.toPx())) }
        Cover(s, Modifier.size(size * 0.9f * 0.78f).clip(CircleShape))
        PlayDot(size * 0.23f, glass = true)
    }
}

@Composable
private fun Pills(centred: Boolean) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = if (centred) Alignment.CenterHorizontally else Alignment.Start) {
    listOf(listOf(Icons.Rounded.Album to "So Close To What"), listOf(Icons.Rounded.CalendarMonth to "24 ene 2025", Icons.Rounded.MusicNote to "Pop", Icons.Rounded.Schedule to "2:45")).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (i, t) ->
                Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.13f)).padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(i, null, tint = White70, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)); Text(t, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.Record(s: IdentifyIdeas.Known, wide: Boolean) = Frame(wide, 0.88f) {
    Blurred(s, 0.38f, Modifier.fillMaxSize())
    if (wide) Row(Modifier.fillMaxSize().padding(36.dp), verticalAlignment = Alignment.CenterVertically) {
        Disc(s, 420.dp); Spacer(Modifier.width(40.dp))
        Column { Names(s); Spacer(Modifier.height(6.dp)); Text("Vista previa · quedan 18 s", style = MaterialTheme.typography.bodyMedium, color = White70); Spacer(Modifier.height(22.dp)); Pills(false); Spacer(Modifier.height(28.dp)); PlayWhole() }
    } else Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(bottom = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Grab(); Spacer(Modifier.weight(1f)); Disc(s, 320.dp); Spacer(Modifier.height(14.dp))
        Text("Vista previa · quedan 18 s", style = MaterialTheme.typography.bodyMedium, color = White70)
        Spacer(Modifier.weight(1f)); Names(s, true); Spacer(Modifier.height(20.dp)); Pills(true); Spacer(Modifier.height(26.dp)); PlayWhole()
    }
}

// ---- 7 · a floating card: the cover is the button

@Composable
private fun CardCover(s: IdentifyIdeas.Known, modifier: Modifier) = Box(modifier.clip(RoundedCornerShape(if (material) 24.dp else 20.dp))) {
    Cover(s, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f))))
    Row(Modifier.align(Alignment.BottomCenter).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        PlayDot(50.dp); Wave(Modifier.weight(1f).padding(horizontal = 14.dp).height(36.dp), 32)
        Text("0:18", style = MaterialTheme.typography.labelLarge, color = Color.White)
    }
}

@Composable
private fun Facts() = Column {
    FACTS.forEachIndexed { i, (k, v) ->
        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.10f)))
        Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) { Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = White70); Text(v, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = Color.White) }
    }
}

@Composable
private fun BoxScope.Card(s: IdentifyIdeas.Known, wide: Boolean) {
    val shape = RoundedCornerShape(36.dp)
    Box(Modifier.align(Alignment.Center).then(if (wide) Modifier.size(900.dp, 480.dp) else Modifier.padding(horizontal = 18.dp).fillMaxWidth()).clip(shape).background(if (material) Color(0xFF1C1B1B) else Color(0xFF17171F)).border(1.dp, Color.White.copy(alpha = 0.08f), shape)) {
        if (wide) Row(Modifier.fillMaxSize().padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            CardCover(s, Modifier.size(440.dp)); Spacer(Modifier.width(30.dp)); Column(Modifier.padding(end = 12.dp)) { Names(s); Spacer(Modifier.height(14.dp)); Facts(); Spacer(Modifier.height(18.dp)); PlayWhole() }
        } else Column(Modifier.padding(14.dp)) {
            CardCover(s, Modifier.fillMaxWidth().aspectRatio(1f))
            Column(Modifier.padding(horizontal = 10.dp)) { Spacer(Modifier.height(16.dp)); Names(s); Spacer(Modifier.height(8.dp)); Facts(); Spacer(Modifier.height(12.dp)) }
            PlayWhole()
        }
    }
}
