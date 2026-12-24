package com.rubengb.kalena.ui.identify

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.material.ExpressiveShapes
import com.rubengb.kalena.ui.material.MaterialTitles
import com.rubengb.kalena.ui.theme.Sonora

/**
 * PROPUESTA (Rubén, 24-dic: «quiero reformar cómo se ve y cómo funciona Identificar canción para
 * Material y Galaxy, está muy ambigua»). Three ideas as pictures only: nothing here listens.
 */
object IdentifyIdeas {
    enum class Moment { REST, LISTENING, FOUND, NOT_MINE, NO_MATCH, LIST }
    data class Known(val title: String, val artist: String, val album: String, val file: String, val day: String, val mine: Boolean, val tint: Color)
    /** Which (1–3), and its moment; null: the real screen. */
    var idea by mutableIntStateOf(0)
    var moment by mutableStateOf(Moment.REST)
    var songs: List<Known> = emptyList()
    var more: List<Known> = emptyList()
}

internal val material: Boolean @Composable get() = Sonora.visual.material
internal val ground: Color @Composable get() = if (material) MaterialTheme.colorScheme.surface else Sonora.colors.background
internal val card: Color @Composable get() = if (material) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White.copy(alpha = 0.08f)
internal val strong: Color @Composable get() = if (material) MaterialTheme.colorScheme.primary else Sonora.colors.accent
private val onStrong: Color @Composable get() = if (material) MaterialTheme.colorScheme.onPrimary else Color.White
internal val soft: Color @Composable get() = Sonora.colors.textSecondary
private val corner: RoundedCornerShape @Composable get() = RoundedCornerShape(if (material) 24.dp else 22.dp)

@Composable
fun IdentifyIdea(idea: Int, padding: PaddingValues) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > 700.dp && maxWidth > maxHeight
        when (idea) { 1 -> OneButton(wide, padding); 2 -> HistoryFirst(wide, padding); 4 -> ResultsIdea(wide, padding); else -> FullScreen(wide, padding) }
    }
}

// ---- pieces

/** Over the bar (nothing plays while it listens). */
private val PaddingValues.floor: Dp get() = calculateBottomPadding().coerceAtMost(100.dp)

@Composable
internal fun Title(text: String = "Identificar", modifier: Modifier = Modifier) = Text(
    text, modifier, color = Sonora.colors.textPrimary, maxLines = 1, softWrap = false,
    style = if (material) MaterialTitles.screen(com.rubengb.kalena.ui.navigation.LocalLayoutClass.current != com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT).let { if (text.length > 14) it.copy(fontSize = it.fontSize * 0.94f) else it }
    else com.rubengb.kalena.ui.theme.headerStyle(MaterialTheme.typography.headlineLarge, text),
)

@Composable
internal fun Cover(s: IdentifyIdeas.Known, modifier: Modifier) {
    val b = remember(s.file) { BitmapFactory.decodeFile(s.file)?.asImageBitmap() }
    if (b == null) Box(modifier.background(s.tint)) else Image(b, null, modifier, contentScale = ContentScale.Crop)
}

@Composable
internal fun Action(icon: ImageVector, label: String, main: Boolean = false, modifier: Modifier = Modifier) = Row(
    modifier.height(56.dp).clip(CircleShape).background(if (main) strong else card).clickable { }.padding(horizontal = 22.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
) {
    val c = if (main) onStrong else Sonora.colors.textPrimary
    Icon(icon, null, tint = c, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(10.dp))
    Text(label, color = c, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
}

/** A round action with its name under it: what each one does is read, not guessed. */
@Composable
internal fun Named(icon: ImageVector, label: String, width: Dp = 96.dp) = Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(width)) {
    Box(Modifier.size(56.dp).clip(if (material) RoundedCornerShape(20.dp) else CircleShape).background(card).clickable { }, contentAlignment = Alignment.Center) { Icon(icon, null, tint = Sonora.colors.textPrimary) }
    Spacer(Modifier.height(8.dp))
    Text(label, style = MaterialTheme.typography.labelLarge, color = soft, maxLines = 1)
}

@Composable
private fun SideActions(modifier: Modifier = Modifier) = Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Named(Icons.Rounded.Album, "Ver álbum"); Named(Icons.AutoMirrored.Rounded.OpenInNew, "Spotify"); Named(Icons.Rounded.Share, "Compartir")
}

@Composable
private fun MineLine(s: IdentifyIdeas.Known, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Rounded.CheckCircle, null, tint = strong, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp))
    Text("En tu biblioteca", color = Sonora.colors.textPrimary, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
}

private val LEVELS = floatArrayOf(.25f, .4f, .62f, .38f, .8f, .55f, .95f, .7f, .46f, .85f, 1f, .6f, .74f, .42f, .9f, .52f, .3f, .66f, .44f, .28f, .5f, .36f, .22f)

/** What the microphone hears. */
@Composable
private fun Bars(modifier: Modifier, colour: Color, count: Int = 23) = Canvas(modifier) {
    val gap = size.width / count
    repeat(count) { i ->
        val h = size.height * LEVELS[i % LEVELS.size]
        drawRoundRect(colour.copy(alpha = if (i < count * 0.6f) 1f else 0.35f), Offset(gap * i + gap * 0.22f, (size.height - h) / 2), Size(gap * 0.56f, h), CornerRadius(gap))
    }
}

/** One of the identified: its cover, its name and ONE thing on the right, said with a word when it is not yours. */
@Composable
private fun KnownRow(s: IdentifyIdeas.Known, selected: Boolean = false) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (selected) card else Color.Transparent).clickable { }.padding(horizontal = 8.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Cover(s, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
        Text(s.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(s.artist, style = MaterialTheme.typography.bodyMedium, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    if (s.mine) Box(Modifier.size(40.dp).clip(CircleShape).background(strong.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.PlayArrow, null, tint = strong) }
    else Text("No la tienes", style = MaterialTheme.typography.labelMedium, color = soft, modifier = Modifier.clip(CircleShape).background(card).padding(horizontal = 12.dp, vertical = 7.dp))
}

@Composable
internal fun KnownList(songs: List<IdentifyIdeas.Known>, selected: Int = -1, days: Boolean = true) = Column {
    var day = ""
    songs.forEachIndexed { i, s ->
        if (days && s.day != day) { day = s.day; Text(day, style = MaterialTheme.typography.titleSmall, color = soft, modifier = Modifier.padding(start = 8.dp, top = if (i == 0) 4.dp else 16.dp, bottom = 6.dp)) }
        KnownRow(s, i == selected)
    }
}

@Composable
internal fun Glows(moment: IdentifyIdeas.Moment, at: Offset, r: Float, tint: Color) {
    if (!material) GalaxyIdentifyGlows(
        when (moment) { IdentifyIdeas.Moment.REST, IdentifyIdeas.Moment.NO_MATCH, IdentifyIdeas.Moment.LIST -> GlowMood.REST; IdentifyIdeas.Moment.LISTENING -> GlowMood.LISTENING; else -> GlowMood.FOUND }, 0.7f,
        if (moment == IdentifyIdeas.Moment.FOUND || moment == IdentifyIdeas.Moment.NOT_MINE) listOf(tint, lerp(tint, Color(0xFF4A5BD0), 0.4f), lerp(tint, Color.Black, 0.2f)) else null, { at }, { r }, true,
    )
}

@Composable
private fun thing() = if (com.rubengb.kalena.ui.navigation.LocalLayoutClass.current == com.rubengb.kalena.ui.navigation.LayoutClass.COMPACT) "el móvil" else "la tablet"

// ---- 1: one clear button

@Composable
private fun OneButton(wide: Boolean, padding: PaddingValues) {
    val m = IdentifyIdeas.moment
    val song = IdentifyIdeas.songs.first()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        Glows(m, Offset(if (wide) w * 0.27f else w / 2, h * 0.42f), if (wide) w * 0.09f else w * 0.24f, song.tint)
        val main: @Composable ColumnScope.() -> Unit = {
            when (m) {
                IdentifyIdeas.Moment.FOUND -> {
                    Cover(song, Modifier.size(if (wide) 260.dp else 248.dp).clip(corner))
                    Spacer(Modifier.height(20.dp))
                    Text(song.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary)
                    Text("${song.artist} · ${song.album}", style = MaterialTheme.typography.bodyLarge, color = soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(12.dp)); MineLine(song); Spacer(Modifier.height(18.dp))
                    Action(Icons.Rounded.PlayArrow, "Reproducir", true, Modifier.width(296.dp))
                    Spacer(Modifier.height(18.dp)); SideActions()
                }
                else -> {
                    val on = m == IdentifyIdeas.Moment.LISTENING
                    Text(if (on) "Escuchando…" else "¿Qué canción suena?", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(if (on) "Acerca ${thing()} a la música" else "Toca el botón y acerca ${thing()} a la música", style = MaterialTheme.typography.bodyLarge, color = soft, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(30.dp))
                    val ring = strong; val track = card
                    Box(Modifier.size(244.dp), contentAlignment = Alignment.Center) {
                        if (on) Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                            val st = Stroke(9.dp.toPx(), cap = StrokeCap.Round)
                            drawArc(track, 0f, 360f, false, style = st); drawArc(ring, -90f, 216f, false, style = st)
                        }
                        Column(
                            Modifier.size(204.dp).clip(if (material && on) ExpressiveShapes.Cookie12 else CircleShape).background(ring).clickable { },
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            if (on) Bars(Modifier.size(112.dp, 64.dp), onStrong, 9)
                            else { Icon(IdentifyIcon, null, tint = onStrong, modifier = Modifier.size(104.dp)); Text("Escuchar", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = onStrong) }
                        }
                    }
                    if (on) { Spacer(Modifier.height(26.dp)); Action(Icons.Rounded.Close, "Cancelar") }
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Title(modifier = Modifier.padding(top = 12.dp))
                Column(Modifier.fillMaxWidth().weight(1f).padding(bottom = 84.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, content = main)
            }
            Column(Modifier.weight(1f).padding(top = 20.dp)) { Text("Tus últimas", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary, modifier = Modifier.padding(8.dp)); KnownList(IdentifyIdeas.songs) }
        } else Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp).padding(bottom = padding.floor), horizontalAlignment = Alignment.CenterHorizontally) {
            Title(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center, content = main)
            when (m) {
                IdentifyIdeas.Moment.REST -> {
                    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Tus últimas", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary)
                        Text("Ver todas", style = MaterialTheme.typography.labelLarge, color = strong)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IdentifyIdeas.songs.take(3).forEach { s ->
                            Column(Modifier.weight(1f)) {
                                Cover(s, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)))
                                Text(s.title, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge, color = Sonora.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                IdentifyIdeas.Moment.FOUND -> { Action(IdentifyIcon, "Identificar otra", modifier = Modifier.fillMaxWidth()); Spacer(Modifier.height(12.dp)) }
                else -> Unit
            }
        }
    }
}

// ---- 2: the list is the screen, the button always at hand

@Composable
private fun Result(s: IdentifyIdeas.Known, wide: Boolean) = Column(
    Modifier.fillMaxWidth().clip(corner).background(lerp(ground, s.tint, 0.42f)).padding(18.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Cover(s, Modifier.size(if (wide) 190.dp else 124.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.padding(start = 16.dp)) {
            Text("Es esta", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.75f))
            Text(s.title, style = (if (wide) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall).copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 2)
            Text(s.artist, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(8.dp)); MineLine(s)
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Action(Icons.Rounded.PlayArrow, "Reproducir", true, Modifier.weight(1f))
        Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Album, null, tint = Color.White) }
        Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.MoreVert, null, tint = Color.White) }
    }
}

@Composable
private fun ListenPanel() = Column(
    Modifier.fillMaxWidth().clip(corner).background(if (material) MaterialTheme.colorScheme.surfaceContainerHigh else Color(0xFF1C1C26)).padding(22.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val on = Sonora.colors.textPrimary
    Text("Escuchando…", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = on)
    Text("Acerca ${thing()} a la música", style = MaterialTheme.typography.bodyMedium, color = on.copy(alpha = 0.75f))
    Spacer(Modifier.height(18.dp)); Bars(Modifier.fillMaxWidth().height(84.dp), strong); Spacer(Modifier.height(18.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Quedan 4 s", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = on.copy(alpha = 0.75f))
        Text("Cancelar", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), color = on, modifier = Modifier.clip(CircleShape).background(on.copy(alpha = 0.14f)).padding(horizontal = 22.dp, vertical = 12.dp))
    }
}

@Composable
private fun HistoryFirst(wide: Boolean, padding: PaddingValues) {
    val m = IdentifyIdeas.moment
    val songs = IdentifyIdeas.songs
    if (wide) Row(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(Modifier.width(420.dp)) { Title("Identificadas", Modifier.padding(top = 12.dp, bottom = 12.dp)); KnownList(songs, if (m == IdentifyIdeas.Moment.FOUND) 0 else -1) }
        Column(Modifier.weight(1f).fillMaxHeight().padding(bottom = 90.dp), verticalArrangement = Arrangement.Center) {
            when (m) { IdentifyIdeas.Moment.FOUND -> { Result(songs.first(), true); Spacer(Modifier.height(16.dp)); Action(IdentifyIcon, "Identificar otra", modifier = Modifier.fillMaxWidth()) }
                IdentifyIdeas.Moment.LISTENING -> ListenPanel(); else -> Column(Modifier.fillMaxWidth().clip(corner).background(card).padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("¿Qué canción suena?", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), color = Sonora.colors.textPrimary)
                    Text("Acerca la tablet a la música", style = MaterialTheme.typography.bodyLarge, color = soft); Spacer(Modifier.height(26.dp))
                    Action(IdentifyIcon, "Identificar lo que suena", true, Modifier.fillMaxWidth().height(72.dp))
                } }
        }
    } else Box(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Column {
            Title("Identificadas", Modifier.padding(start = 4.dp, top = 8.dp, bottom = 12.dp))
            if (m == IdentifyIdeas.Moment.FOUND) { Result(songs.first(), false); Spacer(Modifier.height(12.dp)); KnownList(songs.drop(1)) } else KnownList(songs)
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(padding.floor + 150.dp).background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to ground, 1f to ground)))
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = padding.floor + 10.dp)) {
            if (m == IdentifyIdeas.Moment.LISTENING) ListenPanel()
            else Action(IdentifyIcon, if (m == IdentifyIdeas.Moment.FOUND) "Identificar otra" else "Identificar lo que suena", true, Modifier.fillMaxWidth().height(64.dp))
        }
    }
}

// ---- 3: the whole screen; it starts on opening it

@Composable
private fun FullScreen(wide: Boolean, padding: PaddingValues) {
    val m = IdentifyIdeas.moment
    val song = IdentifyIdeas.songs.first()
    val bottom = padding.floor
    val base = ground
    if (m == IdentifyIdeas.Moment.FOUND) {
        val tone = lerp(base, song.tint, 0.30f)
        Box(Modifier.fillMaxSize().background(tone)) {
            Box(if (wide) Modifier.fillMaxHeight().fillMaxWidth(0.52f) else Modifier.fillMaxWidth().aspectRatio(1f)) {
                Cover(song, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(if (wide) Brush.horizontalGradient(0.62f to Color.Transparent, 1f to tone) else Brush.verticalGradient(0.62f to Color.Transparent, 1f to tone)))
            }
            Column(
                (if (wide) Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.46f).padding(end = 32.dp, bottom = 70.dp) else Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = bottom + 12.dp)),
            ) {
                Text(song.title, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                Text("${song.artist} · ${song.album}", style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(10.dp)); MineLine(song); Spacer(Modifier.height(18.dp))
                Action(Icons.Rounded.PlayArrow, "Reproducir", true, Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp)); SideActions(Modifier.align(Alignment.CenterHorizontally)); Spacer(Modifier.height(14.dp))
                Action(IdentifyIcon, "Identificar otra", modifier = Modifier.fillMaxWidth())
            }
        }
        return
    }
    val on = m == IdentifyIdeas.Moment.LISTENING
    BoxWithConstraints(Modifier.fillMaxSize().then(if (material) Modifier.background(ground) else Modifier)) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        Glows(m, Offset(w / 2, h * 0.45f), if (wide) w * 0.14f else w * 0.32f, song.tint)
        val ink = Sonora.colors.textPrimary
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(ink.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Close, null, tint = ink) }
            Row(Modifier.height(48.dp).clip(CircleShape).background(ink.copy(alpha = 0.1f)).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.History, null, tint = ink); Spacer(Modifier.width(8.dp)); Text("Historial", color = ink, style = MaterialTheme.typography.titleSmall) }
        }
        Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(bottom = bottom / 2), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (on) "Escuchando" else "No la he reconocido", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold), color = ink, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(if (on) "Acerca ${thing()} a la música" else "Acércate más o espera a que haya menos ruido", style = MaterialTheme.typography.bodyLarge, color = ink.copy(alpha = 0.75f), textAlign = TextAlign.Center)
            Spacer(Modifier.height(44.dp))
            if (on) { Bars(Modifier.fillMaxWidth(if (wide) 0.6f else 0.9f).height(210.dp), if (material) MaterialTheme.colorScheme.primary else Color.White); Spacer(Modifier.height(40.dp)); Text("Quedan 4 s", color = ink.copy(alpha = 0.75f), style = MaterialTheme.typography.titleMedium) }
            else Action(Icons.Rounded.Refresh, "Probar otra vez", true)
        }
    }
}
