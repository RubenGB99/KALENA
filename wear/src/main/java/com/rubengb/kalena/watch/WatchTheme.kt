package com.rubengb.kalena.watch

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import com.rubengb.kalena.wearlink.WearKind

/** Kalena's colours on the watch: pure black, Kalena's green for what is active. */
object WatchColors {
    val Background = Color.Black
    val Surface: Color get() = if (WatchLook.material) Color(0xFF232323) else Color(0xFF1C1F26)
    /** Kalena's own teal, unless the phone's «Paleta de colores» says otherwise (Jorge, 10-nov). */
    val Teal = Color(0xFF5FC4BD)
    private val accent = androidx.compose.runtime.mutableStateOf(Teal)
    /** In Material, always the colour of the cover that plays, as the phone (28-dic). */
    val Accent: Color get() = if (WatchLook.material) WatchLook.tones.tone else accent.value
    /** What is written on [Accent]. */
    val OnAccent: Color get() = if (WatchLook.material) WatchLook.tones.ink else Color.Black

    /** The phone's palette colour ([argb]; null: the teal), made bright enough for the black screen. */
    fun setAccent(argb: Int?) {
        accent.value = argb?.let { coverRing(it) } ?: Teal
    }
    val Text = Color.White
    val TextSecondary: Color get() = if (WatchLook.material) Color(0xFFC4C4C4) else Color(0xFFA3A8B0)
    /** The official logo colour. */
    val Logo = Color(0xFF3D7F7E)
}

/**
 * Kalena's own font (ZunekiKalena Regular): headers, the time and, as on the phone (Jorge, 12
 * October), the names of playlists, albums and artists and the titles of songs. Only its
 * Regular, never with a made-up bold on top; letters it lacks are drawn by the system font.
 */
val HeaderFont = FontFamily(Font(R.font.zuneki_kalena_regular, FontWeight.Normal))

/**
 * Every text of the watch in ZunekiKalena Regular (Jorge's note of 12-oct, evening: only the
 * Regular here, the Light is hard to read on so small a screen). A bold asked for anywhere is
 * drawn in that same Regular, never thickened.
 */
private val WatchFont = FontFamily(
    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold, FontWeight.Black)
        .map { Font(R.font.zuneki_kalena_regular, it) },
)

/** Text in Kalena's font at [size]; in Material, in the phone's, bolder the bigger it is. */
fun kalenaStyle(size: TextUnit): TextStyle =
    if (WatchLook.material) materialStyle(size, if (size.value >= 17f) 800 else 600)
    else TextStyle(fontFamily = HeaderFont, fontWeight = FontWeight.Normal, fontSynthesis = FontSynthesis.None, fontSize = size)

@Composable
fun WatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = Colors(
            primary = WatchColors.Accent,
            onPrimary = WatchColors.OnAccent,
            background = WatchColors.Background,
            onBackground = WatchColors.Text,
            surface = WatchColors.Surface,
            onSurface = WatchColors.Text,
            onSurfaceVariant = WatchColors.TextSecondary,
        ),
        typography = androidx.wear.compose.material.Typography(defaultFontFamily = if (WatchLook.material) MaterialFont else WatchFont),
        content = content,
    )
}

/** The official Kalena logo, in its colour. */
@Composable
fun KalenaLogo(height: Dp, modifier: Modifier = Modifier, tint: Color = WatchColors.Logo) {
    Image(
        painter = painterResource(R.drawable.kalena_logo_white),
        contentDescription = "Kalena",
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(tint, BlendMode.SrcIn),
        modifier = modifier.height(height).aspectRatio(940f / 1034f),
    )
}

/** Quiet tile colours (for what has no cover). */
private val TileColors = listOf(
    Color(0xFF213F3B), Color(0xFF3A2742), Color(0xFF473820), Color(0xFF26324A),
    Color(0xFF452626), Color(0xFF283F2A), Color(0xFF3F3524), Color(0xFF2B2E45),
)

/** Where the covers come from (the phone, through [WatchViewModel]). */
class CoverSource(val covers: Map<String, ImageBitmap?>, val askBig: (kind: String, id: String) -> Unit = { _, _ -> }, val ask: (kind: String, id: String) -> Unit)

val LocalCovers = staticCompositionLocalOf { CoverSource(emptyMap()) { _, _ -> } }

/** Grey of the shapes shown while something loads. */
val Placeholder: Color get() = if (WatchLook.material) Color(0xFF2A2A2A) else Color(0xFF2A2D33)

/**
 * The cover of [kind] [id] as the phone shows it: grey while it arrives, then the picture, or a
 * coloured tile with a note when it has none.
 */
@Composable
fun ItemTile(kind: String, id: String, size: Dp = 48.dp) {
    val source = LocalCovers.current
    val key = "$kind:$id"
    LaunchedEffect(key) { source.ask(kind, id) }
    val shape = if (kind == WearKind.ARTIST) CircleShape else RoundedCornerShape(12.dp)
    val known = source.covers.containsKey(key)
    val image = source.covers[key]
    when {
        image != null -> Box(Modifier.size(size).clip(shape)) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            // A playlist: Kalena's frame and K, as on the phone and the tablet (Jorge, 10-nov), however small.
            if (kind == WearKind.PLAYLIST) PlaylistMark(image, size, shape)
        }
        !known -> Box(Modifier.size(size).clip(shape).background(Placeholder))
        else -> {
            val color = TileColors[(id.hashCode() and Int.MAX_VALUE) % TileColors.size]
            val icon = when (kind) {
                WearKind.ARTIST -> Icons.Rounded.Person
                WearKind.ALBUM -> Icons.Rounded.Album
                else -> Icons.Rounded.MusicNote
            }
            Box(Modifier.size(size).clip(shape).background(color), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(size * 0.45f))
            }
        }
    }
}

/**
 * Kalena's mark on a playlist's cover, as the phone's (CoverMarkOverlay) in proportion: a thin
 * frame inside the edge and the K at the top right, both in a light tone of the cover's colour,
 * the K over a soft shade from that corner.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.PlaylistMark(image: ImageBitmap, size: Dp, shape: androidx.compose.ui.graphics.Shape) {
    val tone = androidx.compose.runtime.remember(image) {
        runCatching {
            val one = android.graphics.Bitmap.createScaledBitmap(image.asAndroidBitmap(), 1, 1, true)
            coverRing(one.getPixel(0, 0) or 0xFF000000.toInt())
        }.getOrDefault(Color.White)
    }
    Box(
        Modifier.matchParentSize().drawBehind {
            drawCircle(
                androidx.compose.ui.graphics.Brush.radialGradient(
                    0f to Color.Black.copy(alpha = 0.34f),
                    1f to Color.Transparent,
                    center = androidx.compose.ui.geometry.Offset(this.size.width, 0f),
                    radius = this.size.width * 0.42f,
                ),
                radius = this.size.width * 0.42f,
                center = androidx.compose.ui.geometry.Offset(this.size.width, 0f),
            )
        }.border((size * 0.011f).coerceIn(1.dp, 3.dp), tone.copy(alpha = 0.9f), shape),
    )
    val inset = (size * 0.065f).coerceIn(4.dp, 18.dp)
    Image(
        painterResource(R.drawable.kalena_logo_white),
        contentDescription = null,
        colorFilter = ColorFilter.tint(tone),
        modifier = Modifier.align(Alignment.TopEnd).padding(top = inset, end = inset).size((size * 0.13f).coerceIn(9.dp, 30.dp)),
    )
}

/** A grey row in the shape of a list item, while the list arrives. */
@Composable
fun SkeletonRow() {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Placeholder))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth(0.8f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Placeholder))
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth(0.5f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Placeholder))
        }
    }
}
