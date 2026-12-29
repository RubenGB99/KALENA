package com.rubengb.kalena.desktop.ui.pc

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.desktop.ui.CoverScheme

/*
 * PRUEBA, sin enganchar (Rubén, 29-dic: «actualizar todo Kalena de Windows al Material de ahora», «que sea
 * una interfaz muy de PC, no quiero otra similar a tablet»). The phone's Material of today (Bricolage, calm greys,
 * the cover's colour only on what is chosen) in a program for a mouse and a keyboard: a fixed side menu with
 * the playlists, lists in columns, a panel at the right, the player across the bottom.
 */

val Bricolage = FontFamily(
    Font("kalena/bricolage_grotesque_regular.ttf", FontWeight.Normal), Font("kalena/bricolage_grotesque_medium.ttf", FontWeight.Medium),
    Font("kalena/bricolage_grotesque_semibold.ttf", FontWeight.SemiBold), Font("kalena/bricolage_grotesque_bold.ttf", FontWeight.Bold),
    Font("kalena/bricolage_grotesque_extrabold.ttf", FontWeight.ExtraBold),
)

/** The phone's scheme since 3.9.0: neutral greys, only the accents from the cover. */
fun pcScheme(seed: Int?): ColorScheme = CoverScheme.colorScheme(seed).copy(
    background = Color(0xFF0E0E0E), surface = Color(0xFF0E0E0E), surfaceContainerLowest = Color(0xFF090909), surfaceContainerLow = Color(0xFF141414),
    surfaceContainer = Color(0xFF191919), surfaceContainerHigh = Color(0xFF202020), surfaceContainerHighest = Color(0xFF282828),
    onSurface = Color(0xFFF1F1F1), onSurfaceVariant = Color(0xFFA9A9A9), outlineVariant = Color(0xFF2C2C2C),
)

data class PItem(val title: String, val sub: String = "", val img: ImageBitmap? = null, val round: Boolean = false)
data class PSong(val title: String, val artist: String, val album: String, val added: String, val plays: Int, val length: String, val img: ImageBitmap?)

private val S @Composable get() = MaterialTheme.colorScheme

@Composable
fun PcTheme(seed: Int?, content: @Composable () -> Unit) = MaterialTheme(pcScheme(seed)) {
    CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = Bricolage), content = content)
}

@Composable
private fun T(t: String, size: Int = 13, w: FontWeight = FontWeight.Normal, c: Color = S.onSurface, m: Modifier = Modifier, lines: Int = 1, align: TextAlign? = null) =
    Text(t, m, color = c, fontSize = size.sp, fontWeight = w, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = (size * 1.28f).sp,
        letterSpacing = if (size >= 20) (-0.03).em else 0.em, fontFamily = Bricolage)

@Composable
private fun Pic(i: ImageBitmap?, m: Modifier, corner: Dp = 6.dp, round: Boolean = false) {
    val s = if (round) CircleShape else RoundedCornerShape(corner)
    if (i != null) Image(i, null, m.clip(s), contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium) else Box(m.clip(s).background(S.surfaceContainerHighest))
}

@Composable
private fun I(i: ImageVector, size: Int = 18, c: Color = S.onSurfaceVariant, m: Modifier = Modifier) = Icon(i, null, m.size(size.dp), c)

// ------------------------------------------------------------------ Armazón

/** The window: caption with back, forward and the search; menu, page, panel; the player at the foot. */
@Composable
fun PcWindow(on: String, playlists: List<PItem>, song: PItem, narrow: Boolean = false, panel: (@Composable ColumnScope.() -> Unit)? = null, panelTab: String = "", over: @Composable BoxScope.() -> Unit = {}, page: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(S.surfaceContainerLowest)) {
        Column(Modifier.fillMaxSize()) {
            Caption(narrow)
            Row(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (narrow) Rail(on, playlists) else Side(on, playlists)
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(S.surfaceContainerLow)) { page() }
                if (panel != null) Column(Modifier.width(300.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(S.surfaceContainerLow)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        listOf("Cola", "Letra").forEach { l ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                T(l, 14, if (l == panelTab) FontWeight.Bold else FontWeight.Medium, if (l == panelTab) S.onSurface else S.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp)); Box(Modifier.width(22.dp).height(2.dp).background(if (l == panelTab) S.primary else Color.Transparent))
                            }
                        }
                        Spacer(Modifier.weight(1f)); I(Icons.Rounded.Close, 16)
                    }
                    panel()
                }
            }
            PlayerBar(song, narrow, panelTab)
        }
        over()
    }
}

@Composable
private fun Caption(narrow: Boolean) = Box(Modifier.fillMaxWidth().height(46.dp)) {
    Row(Modifier.fillMaxHeight().padding(start = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(androidx.compose.ui.res.painterResource("kalena/kalena_logo_white.png"), "Kalena", Modifier.size(24.dp), S.primary)
        if (!narrow) { Spacer(Modifier.width(9.dp)); T("Kalena", 14, FontWeight.Bold); Spacer(Modifier.width(120.dp)) } else Spacer(Modifier.width(26.dp))
        I(Icons.AutoMirrored.Rounded.ArrowBack, 18, S.onSurface); Spacer(Modifier.width(16.dp)); I(Icons.AutoMirrored.Rounded.ArrowForward, 18, S.onSurface.copy(alpha = 0.35f))
    }
    Row(Modifier.align(Alignment.Center).width(if (narrow) 320.dp else 420.dp).height(32.dp).clip(RoundedCornerShape(8.dp)).background(S.surfaceContainerHigh).border(1.dp, S.outlineVariant, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        I(Icons.Rounded.Search, 16); Spacer(Modifier.width(8.dp)); T("Buscar en tu música", 13, c = S.onSurfaceVariant, m = Modifier.weight(1f)); Key("Ctrl K")
    }
    Row(Modifier.align(Alignment.CenterEnd)) { listOf(Icons.Rounded.Remove, Icons.Rounded.CropSquare, Icons.Rounded.Close).forEach { Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) { I(it, if (it == Icons.Rounded.CropSquare) 13 else 16, S.onSurface.copy(alpha = 0.8f)) } } }
}

@Composable
private fun Key(t: String) = Box(Modifier.clip(RoundedCornerShape(4.dp)).background(S.surfaceContainerHighest).padding(horizontal = 6.dp, vertical = 1.dp)) { T(t, 11, FontWeight.Medium, S.onSurfaceVariant) }

private val NAV = listOf(Icons.Rounded.Home to "Inicio", Icons.Rounded.Radio to "Radio", Icons.Rounded.GraphicEq to "Identificar canción")
private val LIB = listOf(Icons.Rounded.MusicNote to "Canciones", Icons.Rounded.Album to "Álbumes", Icons.Rounded.Person to "Artistas", Icons.Rounded.Favorite to "Favoritas")

@Composable
private fun Side(on: String, playlists: List<PItem>) = Column(Modifier.width(228.dp).fillMaxHeight()) {
    NAV.forEach { (i, n) -> NavRow(i, n, n == on) }
    Head("Biblioteca"); LIB.forEach { (i, n) -> NavRow(i, n, n == on) }
    Head("Playlists", Icons.Rounded.Add)
    Column(Modifier.weight(1f).clip(RoundedCornerShape(0.dp))) {
        Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
            playlists.forEach { p ->
                Row(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(8.dp)).background(if (p.title == on) S.surfaceContainerHighest else Color.Transparent).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Pic(p.img, Modifier.size(24.dp), 5.dp); Spacer(Modifier.width(10.dp)); T(p.title, 13, m = Modifier.weight(1f), c = S.onSurface.copy(alpha = 0.88f))
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(S.primaryContainer), contentAlignment = Alignment.Center) { T("R", 13, FontWeight.Bold, S.onPrimaryContainer) }
        Spacer(Modifier.width(10.dp)); T("Rubén", 13, FontWeight.Medium, m = Modifier.weight(1f)); I(Icons.Rounded.Settings, 17)
    }
}

@Composable
private fun Head(t: String, i: ImageVector? = null) = Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
    T(t, 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.weight(1f)); if (i != null) I(i, 16)
}

@Composable
private fun NavRow(i: ImageVector, n: String, on: Boolean) = Row(
    Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(8.dp)).background(if (on) S.primaryContainer else Color.Transparent).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
) { I(i, 18, if (on) S.onPrimaryContainer else S.onSurfaceVariant); Spacer(Modifier.width(12.dp)); T(n, 13, if (on) FontWeight.Bold else FontWeight.Medium, if (on) S.onPrimaryContainer else S.onSurface.copy(alpha = 0.88f)) }

@Composable
private fun Rail(on: String, playlists: List<PItem>) = Column(Modifier.width(52.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    (NAV + LIB).forEach { (i, n) -> Box(Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)).background(if (n == on) S.primaryContainer else Color.Transparent), contentAlignment = Alignment.Center) { I(i, 19, if (n == on) S.onPrimaryContainer else S.onSurfaceVariant) } }
    Box(Modifier.padding(vertical = 6.dp).width(24.dp).height(1.dp).background(S.outlineVariant))
    playlists.take(4).forEach { Pic(it.img, Modifier.size(30.dp), 6.dp); Spacer(Modifier.height(4.dp)) }
}

/** The player: what plays at the left, the controls and the time in the middle, the rest at the right. */
@Composable
private fun PlayerBar(song: PItem, narrow: Boolean, panelTab: String) = Row(Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        Pic(song.img, Modifier.size(56.dp), 10.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f, fill = false)) { T(song.title, 14, FontWeight.Bold); Spacer(Modifier.height(2.dp)); T(song.sub, 12, c = S.onSurfaceVariant) }
        Spacer(Modifier.width(16.dp)); I(Icons.Rounded.FavoriteBorder, 18)
    }
    Column(Modifier.width(if (narrow) 380.dp else 560.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            I(Icons.Rounded.Shuffle, 17, S.primary); I(Icons.Rounded.SkipPrevious, 24, S.onSurface)
            Box(Modifier.size(52.dp, 36.dp).clip(RoundedCornerShape(12.dp)).background(S.primary), contentAlignment = Alignment.Center) { I(Icons.Rounded.Pause, 22, S.onPrimary) }
            I(Icons.Rounded.SkipNext, 24, S.onSurface); I(Icons.Rounded.Repeat, 17)
        }
        Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { T("1:12", 11, c = S.onSurfaceVariant); Bar(0.42f, Modifier.weight(1f)); T("2:50", 11, c = S.onSurfaceVariant) }
    }
    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
        I(Icons.Rounded.Lyrics, 18, if (panelTab == "Letra") S.primary else S.onSurfaceVariant); I(Icons.AutoMirrored.Rounded.QueueMusic, 19, if (panelTab == "Cola") S.primary else S.onSurfaceVariant); I(Icons.Rounded.Devices, 18)
        if (!narrow) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { I(Icons.AutoMirrored.Rounded.VolumeUp, 18); Bar(0.7f, Modifier.width(92.dp)) }
        I(Icons.Rounded.PictureInPictureAlt, 17); I(Icons.Rounded.OpenInFull, 16)
    }
}

@Composable
private fun Bar(f: Float, m: Modifier) = Box(m.height(12.dp), contentAlignment = Alignment.CenterStart) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(S.surfaceContainerHighest)); Box(Modifier.fillMaxWidth(f).height(4.dp).clip(CircleShape).background(S.primary))
}

// ------------------------------------------------------------------ Páginas

@Composable
fun PcHome(quick: List<PItem>, made: List<PItem>, week: List<PItem>, fresh: List<PItem>, cols: Int = 4, cards: Int = 6) = Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).padding(horizontal = 24.dp, vertical = 20.dp)) {
    quick.chunked(cols).forEach { r ->
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            r.forEachIndexed { k, q ->
                val hot = q === quick[1]
                Row(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(10.dp)).background(if (hot) S.surfaceContainerHighest else S.surfaceContainerHigh), verticalAlignment = Alignment.CenterVertically) {
                    Pic(q.img, Modifier.padding(start = 6.dp).size(36.dp), 7.dp, q.round); T(q.title, 13, FontWeight.SemiBold, m = Modifier.weight(1f).padding(horizontal = 12.dp))
                    if (hot) Box(Modifier.padding(end = 9.dp).size(30.dp).clip(CircleShape).background(S.primary), contentAlignment = Alignment.Center) { I(Icons.Rounded.PlayArrow, 18, S.onPrimary) }
                }
            }
        }
    }
    Shelf("Hecho para ti", made, cards)
    Title("Tu semana")
    val half = (week.size + 1) / 2
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        week.chunked(half).forEach { c -> Column(Modifier.weight(1f)) { c.forEach { s -> Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) { Pic(s.img, Modifier.size(34.dp)); Spacer(Modifier.width(12.dp)); T(s.title, 13, FontWeight.SemiBold, m = Modifier.weight(1f)); T(s.sub, 12, c = S.onSurfaceVariant, m = Modifier.weight(0.8f)); T("${3 + s.title.length % 9} veces", 12, c = S.onSurfaceVariant) } } } }
    }
    Shelf("Nuevo en tu biblioteca", fresh, cards)
}

@Composable
private fun Title(t: String) = Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { T(t, 21, FontWeight.ExtraBold, m = Modifier.weight(1f)); T("Ver todo", 12, FontWeight.SemiBold, S.onSurfaceVariant) }

@Composable
private fun Shelf(t: String, items: List<PItem>, n: Int) {
    Title(t)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { items.take(n).forEach { a -> Column(Modifier.weight(1f)) { Pic(a.img, Modifier.fillMaxWidth().aspectRatio(1f), 12.dp, a.round); Spacer(Modifier.height(8.dp)); T(a.title, 13, FontWeight.SemiBold); T(a.sub, 12, c = S.onSurfaceVariant) } } }
}

/** A list in columns, as a PC's: its heads order it, rows of 38, several chosen at once. */
@Composable
fun PcTable(songs: List<PSong>, chosen: Set<Int> = emptySet(), playing: Int = -1, hover: Int = -1, sortBy: String = "Añadida", covers: Boolean = true, columns: Boolean = true) = Column {
    @Composable fun cell(t: String, w: Float, r: RowScope, head: Boolean = false, end: Boolean = false, strong: Color? = null) = with(r) {
        Row(Modifier.weight(w).padding(end = 14.dp), horizontalArrangement = if (end) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
            T(t, if (head) 12 else 13, if (head) FontWeight.SemiBold else FontWeight.Normal, strong ?: if (head && t == sortBy) S.onSurface else S.onSurfaceVariant)
            if (head && t == sortBy) I(Icons.Rounded.ArrowDownward, 13, S.onSurface, Modifier.padding(start = 4.dp))
        }
    }
    Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        T("#", 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.width(34.dp)); cell("Título", 2.6f, this, true); cell("Artista", 1.6f, this, true)
        if (columns) { cell("Álbum", 1.7f, this, true); cell("Añadida", 1f, this, true) }
        cell("Veces", 0.6f, this, true, true); Box(Modifier.width(48.dp), contentAlignment = Alignment.CenterEnd) { I(Icons.Rounded.Schedule, 14) }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(S.outlineVariant)); Spacer(Modifier.height(4.dp))
    songs.forEachIndexed { i, s ->
        val on = i in chosen
        Row(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(8.dp)).background(if (on) S.primaryContainer.copy(alpha = 0.55f) else if (i == hover) S.surfaceContainerHigh else Color.Transparent).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(34.dp)) { if (i == playing) I(Icons.Rounded.GraphicEq, 16, S.primary) else if (i == hover) I(Icons.Rounded.PlayArrow, 18, S.onSurface) else T("${i + 1}", 12, c = S.onSurfaceVariant) }
            Row(Modifier.weight(2.6f).padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (covers) { Pic(s.img, Modifier.size(28.dp), 5.dp); Spacer(Modifier.width(12.dp)) }
                T(s.title, 13, FontWeight.SemiBold, if (i == playing) S.primary else S.onSurface)
            }
            cell(s.artist, 1.6f, this); if (columns) { cell(s.album, 1.7f, this); cell(s.added, 1f, this) }
            cell("${s.plays}", 0.6f, this, end = true); T(s.length, 12, c = S.onSurfaceVariant, m = Modifier.width(48.dp), align = TextAlign.End)
        }
    }
}

@Composable
fun PcSongs(songs: List<PSong>, chosen: Set<Int>, playing: Int) = Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        T("Canciones", 28, FontWeight.ExtraBold); Spacer(Modifier.width(12.dp)); T(if (chosen.isEmpty()) "4.812 canciones" else "${chosen.size} de 4.812 seleccionadas", 12, c = S.onSurfaceVariant, m = Modifier.padding(top = 9.dp).weight(1f))
        Row(Modifier.width(180.dp).height(30.dp).clip(RoundedCornerShape(8.dp)).background(S.surfaceContainerHigh).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) { I(Icons.Rounded.FilterList, 15); Spacer(Modifier.width(8.dp)); T("Filtrar esta lista", 12, c = S.onSurfaceVariant) }
        Spacer(Modifier.width(8.dp)); Btn(Icons.Rounded.PlayArrow, "Reproducir", true); Spacer(Modifier.width(6.dp)); Btn(Icons.Rounded.Shuffle, "Aleatorio", false)
    }
    PcTable(songs, chosen, playing, 1)
}

@Composable
private fun Btn(i: ImageVector, t: String, main: Boolean) = Row(Modifier.height(30.dp).clip(RoundedCornerShape(9.dp)).background(if (main) S.primary else S.surfaceContainerHighest).padding(start = 10.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
    I(i, 16, if (main) S.onPrimary else S.onSurface); Spacer(Modifier.width(6.dp)); T(t, 12, FontWeight.Bold, if (main) S.onPrimary else S.onSurface)
}

/** The right button's menu, with its keys. */
@Composable
fun PcMenu(m: Modifier) = Column(m.width(268.dp).shadow(18.dp, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)).background(S.surfaceContainerHighest).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)).padding(6.dp)) {
    val rows = listOf(Triple(Icons.Rounded.PlayArrow, "Reproducir", "Intro"), Triple(Icons.AutoMirrored.Rounded.PlaylistPlay, "Reproducir a continuación", ""), Triple(Icons.AutoMirrored.Rounded.QueueMusic, "Añadir a la cola", "Ctrl Q"), null,
        Triple(Icons.AutoMirrored.Rounded.PlaylistAdd, "Añadir a una playlist", "›"), Triple(Icons.Rounded.FavoriteBorder, "Añadir a favoritas", "Ctrl D"), null, Triple(Icons.Rounded.Album, "Ir al álbum", ""), Triple(Icons.Rounded.Person, "Ir al artista", ""), Triple(Icons.Rounded.Info, "Información", "Alt Intro"))
    rows.forEachIndexed { k, r ->
        if (r == null) Box(Modifier.padding(vertical = 5.dp, horizontal = 8.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
        else Row(Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(7.dp)).background(if (k == 4) Color.White.copy(alpha = 0.09f) else Color.Transparent).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) { I(r.first, 16); Spacer(Modifier.width(11.dp)); T(r.second, 13, m = Modifier.weight(1f)); T(r.third, 11, c = S.onSurfaceVariant) }
    }
}

/** Artistas in three columns: the artist, their albums, the songs, without leaving the page. */
@Composable
fun PcArtists(artists: List<PItem>, on: Int, albums: List<PItem>, album: Int, songs: List<PSong>) = Row(Modifier.fillMaxSize()) {
    Column(Modifier.width(214.dp).fillMaxHeight().padding(horizontal = 10.dp, vertical = 16.dp)) {
        T("Artistas", 24, FontWeight.ExtraBold, m = Modifier.padding(start = 8.dp, bottom = 12.dp))
        artists.forEachIndexed { i, a -> Row(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(9.dp)).background(if (i == on) S.primaryContainer else Color.Transparent).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) { Pic(a.img, Modifier.size(32.dp), round = true); Spacer(Modifier.width(11.dp)); Column { T(a.title, 13, FontWeight.SemiBold, if (i == on) S.onPrimaryContainer else S.onSurface); T(a.sub, 11, c = if (i == on) S.onPrimaryContainer.copy(alpha = 0.75f) else S.onSurfaceVariant) } } }
    }
    Box(Modifier.width(1.dp).fillMaxHeight().background(S.outlineVariant))
    Column(Modifier.weight(1f).padding(horizontal = 20.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { T(artists[on].title, 28, FontWeight.ExtraBold, m = Modifier.weight(1f)); Btn(Icons.Rounded.PlayArrow, "Reproducir", true); Spacer(Modifier.width(6.dp)); Btn(Icons.Rounded.Radio, "Radio", false) }
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            albums.forEachIndexed { i, a -> Column(Modifier.width(132.dp).clip(RoundedCornerShape(12.dp)).background(if (i == album) S.surfaceContainerHighest else Color.Transparent).padding(8.dp)) { Pic(a.img, Modifier.fillMaxWidth().aspectRatio(1f), 8.dp); Spacer(Modifier.height(7.dp)); T(a.title, 12, FontWeight.SemiBold); T(a.sub, 11, c = S.onSurfaceVariant) } }
        }
        Spacer(Modifier.height(16.dp))
        T(albums[album].title, 17, FontWeight.Bold); Spacer(Modifier.height(4.dp)); PcTable(songs, playing = 2, sortBy = "", covers = false, columns = false)
    }
}

@Composable
fun PcAlbum(a: PItem, info: String, songs: List<PSong>, playing: Int) = Column(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxWidth().height(196.dp)) {
        if (a.img != null) Image(a.img, null, Modifier.fillMaxSize().graphicsLayer { alpha = 0.5f }.blur(60.dp), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(S.surfaceContainerLow.copy(alpha = 0.35f), S.surfaceContainerLow))))
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Pic(a.img, Modifier.size(148.dp), 14.dp); Spacer(Modifier.width(24.dp))
            Column(Modifier.weight(1f)) {
                T(a.title, 38, FontWeight.ExtraBold); Spacer(Modifier.height(2.dp)); Row { T(a.sub, 14, FontWeight.SemiBold); T("  ·  $info", 13, c = S.onSurfaceVariant) }
                Spacer(Modifier.height(16.dp)); Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Btn(Icons.Rounded.PlayArrow, "Reproducir", true); Btn(Icons.Rounded.Shuffle, "Aleatorio", false); Spacer(Modifier.width(6.dp)); I(Icons.Rounded.FavoriteBorder, 19); Spacer(Modifier.width(6.dp)); I(Icons.Rounded.MoreHoriz, 20) }
            }
        }
    }
    Column(Modifier.padding(horizontal = 14.dp)) { PcTable(songs, playing = playing, hover = 5, sortBy = "", covers = false, columns = false) }
}

@Composable
fun ColumnScope.PcQueue(now: PItem, next: List<PItem>) {
    @Composable fun row(s: PItem, on: Boolean) = Row(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { Pic(s.img, Modifier.size(36.dp)); Spacer(Modifier.width(11.dp)); Column(Modifier.weight(1f)) { T(s.title, 13, FontWeight.SemiBold, if (on) S.primary else S.onSurface); T(s.sub, 12, c = S.onSurfaceVariant) }; I(if (on) Icons.Rounded.GraphicEq else Icons.Rounded.DragIndicator, 16, if (on) S.primary else S.onSurfaceVariant.copy(alpha = 0.6f)) }
    T("Sonando", 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp)); row(now, true)
    T("A continuación", 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp)); next.forEach { row(it, false) }
}

@Composable
fun ColumnScope.PcLyrics(lines: List<String>, on: Int, size: Int = 19) = Column(Modifier.weight(1f).padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy((size * 0.85f).dp)) {
    lines.forEachIndexed { i, l -> T(l, size, FontWeight.Bold, if (i == on) S.onSurface else S.onSurface.copy(alpha = if (i < on) 0.28f else 0.4f), lines = 3) }
}

/** Ctrl+K: the search over whatever is on screen, moved with the arrows. */
@Composable
fun BoxScope.PcSearch(query: String, groups: List<Pair<String, List<PItem>>>) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
    Column(Modifier.align(Alignment.TopCenter).padding(top = 90.dp).width(640.dp).shadow(30.dp, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).background(S.surfaceContainerHigh).border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(16.dp))) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) { I(Icons.Rounded.Search, 20, S.onSurface); Spacer(Modifier.width(13.dp)); T(query, 18, FontWeight.Medium); Box(Modifier.padding(start = 2.dp).width(2.dp).height(21.dp).background(S.primary)); Spacer(Modifier.weight(1f)); Key("Esc") }
        Box(Modifier.fillMaxWidth().height(1.dp).background(S.outlineVariant))
        var n = 0
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            groups.forEach { (g, l) ->
                T(g, 12, FontWeight.SemiBold, S.onSurfaceVariant, Modifier.padding(start = 10.dp, top = 9.dp, bottom = 4.dp))
                l.forEach { r -> val first = n++ == 0
                    Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(9.dp)).background(if (first) S.primaryContainer else Color.Transparent).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) { Pic(r.img, Modifier.size(32.dp), round = r.round); Spacer(Modifier.width(12.dp)); T(r.title, 14, FontWeight.SemiBold, if (first) S.onPrimaryContainer else S.onSurface); Spacer(Modifier.width(10.dp)); T(r.sub, 12, c = if (first) S.onPrimaryContainer.copy(alpha = 0.75f) else S.onSurfaceVariant, m = Modifier.weight(1f)); if (first) I(Icons.AutoMirrored.Rounded.KeyboardReturn, 16, S.onPrimaryContainer) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(S.surfaceContainer).padding(horizontal = 18.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) { Key("↑ ↓"); T("moverse", 12, c = S.onSurfaceVariant); Spacer(Modifier.width(10.dp)); Key("Intro"); T("abrir", 12, c = S.onSurfaceVariant); Spacer(Modifier.width(10.dp)); Key("Ctrl Intro"); T("reproducir", 12, c = S.onSurfaceVariant) }
    }
}

/** The player over the whole window (F11): the cover and the lyrics, one beside the other. */
@Composable
fun PcFull(song: PItem, album: String, lines: List<String>, on: Int) = Box(Modifier.fillMaxSize().background(Color.Black)) {
    if (song.img != null) Image(song.img, null, Modifier.fillMaxSize().graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }.blur(90.dp), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.52f)))
    Row(Modifier.fillMaxSize().padding(horizontal = 96.dp, vertical = 64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(88.dp)) {
        Column(Modifier.width(500.dp)) {
            Pic(song.img, Modifier.fillMaxWidth().aspectRatio(1f).shadow(30.dp, RoundedCornerShape(24.dp)), 24.dp)
            Spacer(Modifier.height(22.dp)); T(song.title, 32, FontWeight.ExtraBold, Color.White); T("${song.sub} · $album", 16, c = Color.White.copy(alpha = 0.75f)); Spacer(Modifier.height(16.dp)); Bar(0.42f, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { I(Icons.Rounded.Shuffle, 20, Color.White.copy(alpha = 0.7f)); I(Icons.Rounded.SkipPrevious, 32, Color.White); Box(Modifier.size(78.dp, 50.dp).clip(RoundedCornerShape(17.dp)).background(S.primary), contentAlignment = Alignment.Center) { I(Icons.Rounded.Pause, 30, S.onPrimary) }; I(Icons.Rounded.SkipNext, 32, Color.White); I(Icons.Rounded.Repeat, 20, Color.White.copy(alpha = 0.7f)) }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.dp)) { lines.forEachIndexed { i, l -> T(l, 34, FontWeight.ExtraBold, Color.White.copy(alpha = if (i == on) 1f else 0.34f), lines = 2) } }
    }
    Row(Modifier.align(Alignment.TopEnd).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Key("F11"); I(Icons.Rounded.CloseFullscreen, 18, Color.White) }
}

/** The small player always on top of other programs. */
@Composable
fun PcMini(song: PItem) = Row(Modifier.fillMaxSize().background(S.surfaceContainer).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
    Pic(song.img, Modifier.fillMaxHeight().aspectRatio(1f), 10.dp); Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
        T(song.title, 15, FontWeight.Bold); T(song.sub, 12, c = S.onSurfaceVariant); Spacer(Modifier.height(9.dp)); Bar(0.42f, Modifier.fillMaxWidth()); Spacer(Modifier.height(7.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) { I(Icons.Rounded.SkipPrevious, 22, S.onSurface); Box(Modifier.size(42.dp, 28.dp).clip(RoundedCornerShape(10.dp)).background(S.primary), contentAlignment = Alignment.Center) { I(Icons.Rounded.Pause, 18, S.onPrimary) }; I(Icons.Rounded.SkipNext, 22, S.onSurface) }
    }
}
