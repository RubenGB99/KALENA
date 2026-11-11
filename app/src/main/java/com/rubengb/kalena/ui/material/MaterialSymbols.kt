package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.R

/**
 * The prototype's icons: Google's Material Symbols Rounded (variable: FILL, wght, GRAD, opsz),
 * written by their names as the prototype does (`<span class="sym">home</span>`), from a copy
 * of the font cut down to the icons Kalena uses (res/font/material_symbols_rounded.ttf, Apache
 * 2.0, docs/licencias). Not the older «Material Icons» of Compose, whose drawings differ.
 */
object MaterialSymbols {
    private val families = HashMap<Long, FontFamily>()

    /** The font at [fill] (0 / 1), [weight] (100–700) and optical size [opsz] (20–48), kept once made. */
    @OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
    fun family(fill: Boolean, weight: Int, opsz: Int): FontFamily {
        val key = (if (fill) 1L else 0L) or (weight.toLong() shl 1) or (opsz.toLong() shl 12)
        return synchronized(families) {
            families.getOrPut(key) {
                FontFamily(
                    Font(
                        R.font.material_symbols_rounded,
                        weight = FontWeight(weight),
                        variationSettings = FontVariation.Settings(
                            FontVariation.Setting("FILL", if (fill) 1f else 0f),
                            FontVariation.weight(weight),
                            FontVariation.Setting("GRAD", 0f),
                            FontVariation.Setting("opsz", opsz.toFloat()),
                        ),
                    ),
                )
            }
        }
    }
}

/**
 * One icon: [name] as in Material Symbols («play_arrow», «library_music»…), [size] square (the
 * prototype's default 24), filled or not, at [weight] (400 as the prototype's `.sym`; its chosen
 * tab 500). Decorative: give the button around it its name.
 */
@Composable
fun MSym(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    fill: Boolean = false,
    weight: Int = 400,
    tint: Color = LocalContentColor.current,
    /** A soft shadow of its own, for a white symbol over a picture ([OverPictureShadow]). */
    shadow: androidx.compose.ui.graphics.Shadow? = null,
) {
    val density = LocalDensity.current
    // The glyph is exactly [size] whatever the user's text size (an icon, not text).
    val fontSize = (size.value / density.fontScale).sp
    val opsz = size.value.coerceIn(20f, 48f).toInt()
    // Centred as the prototype's `line-height: 1` does (Jorge, 3-nov: Radio's pause looked low).
    // The font's line is 1.1 em above the baseline and 0.1 below, and every glyph fills the em
    // just above the baseline, so the line's middle is the glyph's middle: the whole line is
    // laid out (taller than the icon) and centred in its square. Trimming it to 1 em, as before,
    // left every symbol about a tenth of its size too low.
    Box(modifier.size(size).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Text(
            name,
            modifier = Modifier.wrapContentSize(unbounded = true),
            style = TextStyle(
                fontFamily = MaterialSymbols.family(fill, weight, opsz),
                fontWeight = FontWeight(weight),
                fontSize = fontSize,
                letterSpacing = 0.em,
                textAlign = TextAlign.Center,
                color = tint,
                shadow = shadow,
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * The shadow of a white symbol over a cover or a photo (3.1.4, Rubén, 11-nov: the cards' ⋮ «en
 * todos los sitios que haya 3 puntos encima de una portada»): close and soft, so it reads on light
 * pictures without a circle behind it.
 */
val OverPictureShadow = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.85f), androidx.compose.ui.geometry.Offset.Zero, 7f)

/**
 * Galaxy's ✓ (Jorge's review of 2.57.0) in style Material (Jorge, 3-nov): at the end of a song's
 * row, when the song is in one of your playlists; it only tells. Its room is kept in every row so
 * the ends stay in line. Not inside a playlist.
 */
@Composable
fun MaterialInPlaylistMark(songId: String) {
    // ✓ in one, ✓✓ in two, the number from three (Jorge's list of 8-nov).
    val n = com.rubengb.kalena.ui.components.LocalPlaylistSongCounts.current[songId]
        ?: if (songId in com.rubengb.kalena.ui.components.LocalPlaylistSongIds.current) 1 else 0
    val tint = androidx.compose.material3.MaterialTheme.colorScheme.primary
    Box(Modifier.size(width = 18.dp, height = 18.dp).semantics { if (n > 0) contentDescription = com.rubengb.kalena.ui.components.inPlaylistsLabel(n) }, contentAlignment = Alignment.Center) {
        when {
            n >= 3 -> Text("$n", style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = tint, maxLines = 1)
            n == 2 -> MSym("done_all", size = 18.dp, tint = tint)
            n == 1 -> MSym("check", size = 18.dp, tint = tint)
        }
    }
}
