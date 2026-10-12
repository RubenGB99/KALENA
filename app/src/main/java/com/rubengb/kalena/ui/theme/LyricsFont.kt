package com.rubengb.kalena.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.R

/**
 * The lyrics' font (2.20.0, Rubén: like Apple Music, «for the small letters and the big ones»).
 * Apple writes lyrics in San Francisco, which cannot be shipped in an Android app; Inter (SIL Open
 * Font License, docs/licencias/Inter-OFL.txt) is the free font closest to it and, like it, comes
 * in two cuts: "Display" for big text and "Text" for small text. Measured on Rubén's recordings:
 * Apple's big lyrics match Inter Display ExtraBold in width and cap height, with no extra spacing.
 */
private val LyricsDisplay = FontFamily(
    Font(R.font.inter_display_bold, FontWeight.Bold),
    Font(R.font.inter_display_extrabold, FontWeight.ExtraBold),
)
private val LyricsText = FontFamily(Font(R.font.inter_bold, FontWeight.Bold))

/** From this size on the big cut is used (as San Francisco does). */
private val DISPLAY_FROM = 20.sp

/** [style] in the lyrics' font: Display (ExtraBold or Bold) when big, Text (Bold) when small. */
fun lyricsStyle(style: TextStyle): TextStyle {
    val size = style.fontSize
    val big = size.type == TextUnitType.Sp && size.value >= DISPLAY_FROM.value
    return if (big) {
        style.copy(
            fontFamily = LyricsDisplay,
            fontWeight = if ((style.fontWeight ?: FontWeight.Bold) >= FontWeight.ExtraBold) FontWeight.ExtraBold else FontWeight.Bold,
            letterSpacing = 0.sp,
            fontSynthesis = FontSynthesis.None,
        )
    } else {
        style.copy(fontFamily = LyricsText, fontWeight = FontWeight.Bold, letterSpacing = 0.sp, fontSynthesis = FontSynthesis.None)
    }
}
