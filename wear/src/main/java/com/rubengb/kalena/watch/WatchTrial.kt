package com.rubengb.kalena.watch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.Text

/** PROPOSALS for the watch in the current Material (28-dic). Never merged as it is. */
private val Kal = FontFamily(
    Font(R.font.bricolage_grotesque_regular, FontWeight(400)), Font(R.font.bricolage_grotesque_medium, FontWeight(500)),
    Font(R.font.bricolage_grotesque_semibold, FontWeight(600)), Font(R.font.bricolage_grotesque_bold, FontWeight(700)),
    Font(R.font.bricolage_grotesque_extrabold, FontWeight(800)),
)
private fun st(size: Float, w: Int = 500) = TextStyle(fontFamily = Kal, fontWeight = FontWeight(w), fontSize = size.sp, letterSpacing = if (w >= 700) (-0.02).em else 0.em)

class TrialRow(val title: String, val sub: String, val art: ImageBitmap, val artist: Boolean = false)
class TrialData(
    val title: String, val artist: String, val album: String, val art: ImageBitmap,
    /** The cover's ground (dark), and its light tone with its ink, as the phone's. */
    val ground: Color, val deep: Color, val tone: Color, val ink: Color,
    val rows: List<TrialRow>, val songs: List<Pair<String, String>>, val progress: Float = 0.42f,
)

private val Card = Color(0xFF232323)
private val Soft = Color(0xFFC4C4C4)

@Composable private fun T(s: String, size: Float, w: Int = 500, c: Color = Color.White, m: Modifier = Modifier, a: TextAlign = TextAlign.Center) =
    Text(s, style = st(size, w), color = c, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = a, modifier = m)

@Composable private fun Piece(icon: ImageVector, w: Dp, h: Dp, corner: Dp, bg: Color, ink: Color, size: Dp, m: Modifier = Modifier) =
    Box(m.size(w, h).clip(RoundedCornerShape(corner)).background(bg), contentAlignment = Alignment.Center) { Icon(icon, null, tint = ink, modifier = Modifier.size(size)) }

@Composable private fun Cover(i: ImageBitmap, size: Dp, corner: Dp, m: Modifier = Modifier) =
    Image(i, null, contentScale = ContentScale.Crop, modifier = m.size(size).clip(RoundedCornerShape(corner)))

/** The song's progress round the screen's edge, open at the top for the time. */
@Composable private fun EdgeRing(p: Float, tone: Color, track: Color, width: Dp = 5.dp) = Canvas(Modifier.fillMaxSize().padding(4.dp)) {
    val s = width.toPx(); val o = Offset(s / 2, s / 2); val z = Size(size.width - s, size.height - s)
    val from = -90f + 24f; val all = 360f - 48f
    val cut = all * p
    drawArc(track, from + cut + 5f, all - cut - 5f, false, o, z, style = Stroke(s, cap = StrokeCap.Round))
    drawArc(tone, from, cut, false, o, z, style = Stroke(s, cap = StrokeCap.Round))
}

@Composable private fun At(content: @Composable BoxScope.(place: Modifier.(Float, Float) -> Modifier) -> Unit) = Box(Modifier.fillMaxSize()) {
    content { x, y -> this.align(Alignment.Center).offset((x - 113).dp, (y - 113).dp) }
}

/** 1: the player's card of the phone, in the cover's colour. */
@Composable fun TrialPlayer1(d: TrialData) = Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(d.ground, d.deep)))) {
    EdgeRing(d.progress, d.tone, Color.White.copy(alpha = 0.16f))
    At { at ->
        T("10:09", 12f, 600, m = Modifier.at(113f, 13f))
        Cover(d.art, 66.dp, 14.dp, Modifier.at(113f, 58f))
        T(d.title, 18f, 800, m = Modifier.at(113f, 105f).width(180.dp))
        T(d.artist, 13f, 500, Color.White.copy(alpha = 0.75f), Modifier.at(113f, 123f).width(160.dp))
        Row(Modifier.at(113f, 158f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Piece(Icons.Rounded.SkipPrevious, 44.dp, 46.dp, 22.dp, d.tone.copy(alpha = 0.24f), Color.White, 25.dp)
            Piece(Icons.Rounded.Pause, 66.dp, 46.dp, 23.dp, d.tone, d.ink, 28.dp)
            Piece(Icons.Rounded.SkipNext, 44.dp, 46.dp, 22.dp, d.tone.copy(alpha = 0.24f), Color.White, 25.dp)
        }
        Row(Modifier.at(113f, 199f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            listOf(Icons.Rounded.Speaker, Icons.AutoMirrored.Rounded.QueueMusic, Icons.Rounded.FavoriteBorder).forEach { Icon(it, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp)) }
        }
    }
}

/** 2: the whole cover, melting into its colour below. */
@Composable fun TrialPlayer2(d: TrialData) = Box(Modifier.fillMaxSize().background(d.deep)) {
    Image(d.art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(172.dp).align(Alignment.TopCenter))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.28f), 0.16f to Color.Transparent, 0.3f to Color.Transparent, 0.56f to d.ground.copy(alpha = 0.92f), 0.68f to d.ground, 1f to d.deep)))
    At { at ->
        T("10:09", 14f, 700, m = Modifier.at(113f, 18f))
        T(d.title, 21f, 800, m = Modifier.at(113f, 112f).width(196.dp))
        T(d.artist, 13f, 500, Color.White.copy(alpha = 0.8f), Modifier.at(113f, 130f).width(170.dp))
        Row(Modifier.at(113f, 171f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(34.dp))
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(58.dp)) {
                    val s = 4.dp.toPx(); val o = Offset(s / 2, s / 2); val z = Size(size.width - s, size.height - s)
                    drawArc(Color.White.copy(alpha = 0.2f), 0f, 360f, false, o, z, style = Stroke(s)); drawArc(d.tone, -90f, 360f * d.progress, false, o, z, style = Stroke(s, cap = StrokeCap.Round))
                }
                Piece(Icons.Rounded.Pause, 46.dp, 46.dp, 23.dp, d.tone, d.ink, 27.dp)
            }
            Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.at(113f, 211f).size(17.dp))
    }
}

/** 3: the phone's new bar and mini: flat cards on black, only what matters in colour. */
@Composable fun TrialPlayer3(d: TrialData) = Box(Modifier.fillMaxSize().background(Color(0xFF0C0C0C))) {
    At { at ->
        T("10:09", 12f, 600, Soft, Modifier.at(113f, 14f))
        Row(Modifier.at(113f, 67f).size(170.dp, 66.dp).clip(RoundedCornerShape(24.dp)).background(Card).padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(d.art, 48.dp, 15.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                T(d.title, 16f, 700, a = TextAlign.Start, m = Modifier.fillMaxWidth()); T(d.artist, 12f, 400, Soft, a = TextAlign.Start, m = Modifier.fillMaxWidth())
                Canvas(Modifier.padding(top = 7.dp).fillMaxWidth().height(4.dp)) {
                    val y = size.height / 2; val k = size.width * d.progress
                    drawLine(Color.White.copy(alpha = 0.18f), Offset(k + 6.dp.toPx(), y), Offset(size.width, y), size.height, StrokeCap.Round); drawLine(d.tone, Offset(0f, y), Offset(k, y), size.height, StrokeCap.Round)
                }
            }
        }
        Row(Modifier.at(113f, 132f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Piece(Icons.Rounded.SkipPrevious, 58.dp, 56.dp, 20.dp, Card, Color.White, 28.dp)
            Piece(Icons.Rounded.Pause, 82.dp, 56.dp, 20.dp, d.tone, d.ink, 33.dp)
            Piece(Icons.Rounded.SkipNext, 58.dp, 56.dp, 20.dp, Card, Color.White, 28.dp)
        }
        Row(Modifier.at(113f, 186f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Piece(Icons.Rounded.Speaker, 44.dp, 40.dp, 16.dp, Card, Soft, 20.dp)
            Piece(Icons.AutoMirrored.Rounded.QueueMusic, 44.dp, 40.dp, 16.dp, Card, Soft, 20.dp)
            Piece(Icons.Rounded.FavoriteBorder, 44.dp, 40.dp, 16.dp, Card, Soft, 20.dp)
        }
    }
}

@Composable private fun Listed(centre: Int, offset: Int = 0, bg: Color = Color(0xFF0C0C0C), content: ScalingLazyListScope.() -> Unit) = ScalingLazyColumn(
    state = rememberScalingLazyListState(centre, offset), modifier = Modifier.fillMaxSize().background(bg),
    contentPadding = PaddingValues(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp), autoCentering = androidx.wear.compose.foundation.lazy.AutoCenteringParams(itemIndex = 0), content = content,
)
@Composable private fun Shorts(d: TrialData, tint: Color?) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Piece(Icons.Rounded.Search, 74.dp, 44.dp, if (tint != null) 22.dp else 18.dp, tint ?: Card, Color.White, 23.dp)
    Piece(Icons.Rounded.LibraryMusic, 74.dp, 44.dp, if (tint != null) 22.dp else 18.dp, tint ?: Card, Color.White, 23.dp)
}
@Composable private fun Row1(r: TrialRow, bg: Color?, on: Color? = null) = Row(
    Modifier.fillMaxWidth().fitRound(4.dp).height(58.dp).clip(RoundedCornerShape(20.dp)).then(if (bg != null) Modifier.background(bg) else Modifier).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Cover(r.art, 42.dp, if (r.artist) 21.dp else 12.dp); Spacer(Modifier.width(10.dp))
    Column(Modifier.weight(1f)) { T(r.title, 15f, 600, on ?: Color.White, Modifier.fillMaxWidth(), TextAlign.Start); T(r.sub, 12f, 400, Soft, Modifier.fillMaxWidth(), TextAlign.Start) }
}

@Composable fun TrialHome1(d: TrialData) = Listed(2, 6) {
    item { T("Inicio", 22f, 800) }
    item { Shorts(d, d.tone.copy(alpha = 0.2f)) }
    item { T("Hecho para ti", 15f, 700, m = Modifier.padding(top = 4.dp)) }
    d.rows.forEach { r -> item { Row1(r, null) } }
}
@Composable fun TrialHome2(d: TrialData) = Listed(2, 34) {
    item { T("Inicio", 22f, 800) }
    item { T("Hecho para ti", 15f, 700) }
    d.rows.forEach { r ->
        item {
            Box(Modifier.fillMaxWidth().fitRound(4.dp).height(112.dp).clip(RoundedCornerShape(28.dp))) {
                Image(r.art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))))
                Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp, vertical = 10.dp)) { T(r.title, 17f, 800, a = TextAlign.Start); T(r.sub, 12f, 500, Color.White.copy(alpha = 0.85f), a = TextAlign.Start) }
            }
        }
    }
}
@Composable fun TrialHome3(d: TrialData) = Listed(2, 6) {
    item { T("Inicio", 22f, 800) }
    item { Shorts(d, null) }
    item { T("Hecho para ti", 15f, 700, m = Modifier.padding(top = 4.dp)) }
    d.rows.forEach { r -> item { Row1(r, Card) } }
}

@Composable private fun Song(n: Int, s: Pair<String, String>, on: Boolean, d: TrialData, bg: Color?) = Row(
    Modifier.fillMaxWidth().fitRound(4.dp).height(46.dp).clip(RoundedCornerShape(17.dp)).then(if (on) Modifier.background(if (bg == null) d.tone.copy(alpha = 0.18f) else d.tone) else if (bg != null) Modifier.background(bg) else Modifier).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    val ink = if (on) (if (bg == null) d.tone else d.ink) else Color.White
    if (on) Icon(Icons.Rounded.GraphicEq, null, tint = ink, modifier = Modifier.size(18.dp)) else T("$n", 13f, 500, Soft, Modifier.width(18.dp))
    Spacer(Modifier.width(9.dp)); T(s.first, 15f, 600, ink, Modifier.weight(1f), TextAlign.Start); T(s.second, 12f, 400, if (on) ink else Soft)
}
@Composable private fun PlayRow(d: TrialData, corner: Dp, side: Color) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Piece(Icons.Rounded.PlayArrow, 78.dp, 46.dp, corner, d.tone, d.ink, 28.dp); Piece(Icons.Rounded.Shuffle, 46.dp, 46.dp, corner, side, Color.White, 21.dp); Piece(Icons.Rounded.Download, 46.dp, 46.dp, corner, side, Color.White, 21.dp)
}

/** The album's page: 1 in its colour, 2 the whole cover on top, 3 in cards. */
@Composable fun TrialAlbum(d: TrialData, style: Int) = Box(Modifier.fillMaxSize().background(if (style == 1) Brush.verticalGradient(listOf(d.ground, d.deep)) else androidx.compose.ui.graphics.SolidColor(Color(0xFF0C0C0C)))) {
    if (style == 2) {
        Image(d.art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(150.dp))
        Box(Modifier.fillMaxWidth().height(151.dp).background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.15f), 0.35f to Color.Transparent, 1f to Color(0xFF0C0C0C))))
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        when (style) {
            1 -> { Spacer(Modifier.height(12.dp)); Cover(d.art, 52.dp, 13.dp) }
            2 -> Spacer(Modifier.height(66.dp))
            else -> { Spacer(Modifier.height(12.dp)); Cover(d.art, 52.dp, 16.dp) }
        }
        T(d.album, 20f, 800, m = Modifier.padding(top = 3.dp)); T(d.artist, 13f, 500, Soft)
        Spacer(Modifier.height(7.dp)); PlayRow(d, if (style == 3) 17.dp else 23.dp, if (style == 1) d.tone.copy(alpha = 0.22f) else Card); Spacer(Modifier.height(7.dp))
        Song(3, d.songs[2], true, d, if (style == 3) Card else null); Spacer(Modifier.height(4.dp)); Song(4, d.songs[3], false, d, if (style == 3) Card else null)
    }
}
