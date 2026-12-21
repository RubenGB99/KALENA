package com.rubengb.kalena.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.sp
import com.rubengb.kalena.R
import com.rubengb.kalena.data.fonts.LyricsFonts
import java.io.File

/**
 * The lyrics' font (2.20.0, Rubén: like Apple Music, «for the small letters and the big ones»).
 * Apple writes lyrics in San Francisco, which cannot be shipped in an Android app; Kalena comes
 * with Inter (SIL Open Font License, docs/licencias/Inter-OFL.txt), the free font closest to it,
 * which like it has two cuts: "Display" for big text and "Text" for small text. Measured on
 * Rubén's recordings: Apple's big lyrics match Inter Display ExtraBold in width and cap height,
 * with no extra spacing. In Ajustes → Letras each cut can be replaced by a font file from the
 * device (it stays on the device).
 */
class LyricsFamilies(val display: FontFamily, val text: FontFamily, val displayImported: Boolean, val textImported: Boolean)

private val InterDisplay = FontFamily(
    Font(R.font.inter_display_bold, FontWeight.Bold),
    Font(R.font.inter_display_extrabold, FontWeight.ExtraBold),
)
private val InterText = FontFamily(Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold))

val LocalLyricsFamilies = staticCompositionLocalOf { LyricsFamilies(InterDisplay, InterText, displayImported = false, textImported = false) }

/** The families for the user's lyrics fonts: a file serves every weight (it is drawn as it is). */
fun lyricsFamiliesFor(fonts: LyricsFonts): LyricsFamilies = LyricsFamilies(
    display = fonts.big?.let { fileFamily(it.file) } ?: InterDisplay,
    text = fonts.small?.let { fileFamily(it.file) } ?: InterText,
    displayImported = fonts.big != null,
    textImported = fonts.small != null,
)

private fun fileFamily(file: File) = FontFamily(Font(file, FontWeight.SemiBold), Font(file, FontWeight.Bold), Font(file, FontWeight.ExtraBold))

/** From this size on the big font is used (as San Francisco does with its two cuts). */
private val DISPLAY_FROM = 20.sp

/**
 * [style] in the lyrics' font: the big one (ExtraBold or Bold) when big, the small one (Bold) when
 * small or when it is [secondary] text (the background vocals, small next to their line; SemiBold
 * when asked for, as Apple Music draws them).
 */
@Composable
@ReadOnlyComposable
fun lyricsStyle(style: TextStyle, secondary: Boolean = false): TextStyle =
    // Style Material: its own typeface (Kalena's since 3.9.0, Rubén: «las letras de las canciones también
    // con la nueva fuente»), 750 for the lines, 600 for what goes under them.
    if (LocalVisualPrefs.current.material) style.copy(
        fontFamily = com.rubengb.kalena.ui.material.LocalMaterialFamily.current,
        fontWeight = if (secondary) FontWeight(600) else FontWeight(750),
        letterSpacing = (-0.3).sp,
        fontSynthesis = FontSynthesis.None,
    )
    else lyricsStyle(style, LocalLyricsFamilies.current, secondary)

fun lyricsStyle(style: TextStyle, families: LyricsFamilies, secondary: Boolean = false): TextStyle {
    val size = style.fontSize
    val big = !secondary && size.type == TextUnitType.Sp && size.value >= DISPLAY_FROM.value
    return if (big) {
        style.copy(
            fontFamily = families.display,
            fontWeight = if ((style.fontWeight ?: FontWeight.Bold) >= FontWeight.ExtraBold) FontWeight.ExtraBold else FontWeight.Bold,
            letterSpacing = 0.sp,
            fontSynthesis = FontSynthesis.None,
        )
    } else {
        val weight = if (secondary && style.fontWeight == FontWeight.SemiBold) FontWeight.SemiBold else FontWeight.Bold
        style.copy(fontFamily = families.text, fontWeight = weight, letterSpacing = 0.sp, fontSynthesis = FontSynthesis.None)
    }
}
