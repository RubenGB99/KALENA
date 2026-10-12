package com.rubengb.kalena.watch

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
    val Surface = Color(0xFF1C1F26)
    val Accent = Color(0xFF5FC4BD)
    val Text = Color.White
    val TextSecondary = Color(0xFFA3A8B0)
    /** The official logo colour. */
    val Logo = Color(0xFF3D7F7E)
}

/** Headers and the time: Kalena's own font (ZunekiKalena Regular). */
val HeaderFont = FontFamily(Font(R.font.zuneki_kalena_regular))

@Composable
fun WatchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colors = Colors(
            primary = WatchColors.Accent,
            onPrimary = Color.Black,
            background = WatchColors.Background,
            onBackground = WatchColors.Text,
            surface = WatchColors.Surface,
            onSurface = WatchColors.Text,
            onSurfaceVariant = WatchColors.TextSecondary,
        ),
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

/** Quiet tile colours (the watch shows no covers in lists, to save battery). */
private val TileColors = listOf(
    Color(0xFF213F3B), Color(0xFF3A2742), Color(0xFF473820), Color(0xFF26324A),
    Color(0xFF452626), Color(0xFF283F2A), Color(0xFF3F3524), Color(0xFF2B2E45),
)

/** The tile of [kind] for [id]: always the same colour for the same thing. */
@Composable
fun ItemTile(kind: String, id: String, size: Dp = 48.dp) {
    val color = TileColors[(id.hashCode() and Int.MAX_VALUE) % TileColors.size]
    val icon = when (kind) {
        WearKind.ARTIST -> Icons.Rounded.Person
        WearKind.ALBUM -> Icons.Rounded.Album
        else -> Icons.Rounded.MusicNote
    }
    val shape = if (kind == WearKind.ARTIST) CircleShape else RoundedCornerShape(12.dp)
    Box(
        Modifier.size(size).clip(shape).background(color),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(size * 0.45f))
    }
}
