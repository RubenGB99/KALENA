package com.rubengb.kalena.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.rubengb.kalena.R

/**
 * KalenaZuneki, Jorge's font, only for three screen titles since 2.14.0 (Rubén): «Buscar»,
 * «Biblioteca» and «Identificar canción». Its Regular already looks bold. It has 138 characters (Spanish, digits, the usual
 * punctuation): a title with any other letter (ö, ç, ß, Japanese…) keeps the app's font as a
 * whole, so two fonts never mix in one title. The logo and the name «Kalena» stay the official
 * pictures.
 */
val KalenaTitleFamily = FontFamily(
    Font(R.font.kalena_zuneki_light, FontWeight.Light),
    Font(R.font.kalena_zuneki_regular, FontWeight.Normal),
    Font(R.font.kalena_zuneki_bold, FontWeight.Bold),
)

/** The characters KalenaZuneki has (read from the font files). */
private const val TITLE_CHARS = " !\"#\$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u00A0\u00A1\u00A3\u00A5\u00A8\u00A9\u00AB\u00AE\u00B0\u00B4\u00B7\u00BB\u00BF\u00C1\u00C9\u00CD\u00D1\u00D3\u00D7\u00DA\u00DC\u00E1\u00E9\u00ED\u00F1\u00F3\u00F7\u00FA\u00FC\u0131\u2013\u2014\u2018\u2019\u201C\u201D\u2022\u2026\u20AC\u2122\u2264\u2265\u25CF"

/** Whether [text] can be written whole with KalenaZuneki. */
fun fitsTitleFont(text: String): Boolean = text.all { it in TITLE_CHARS || it == '\n' }

/** [style] with KalenaZuneki (Regular) when the whole [text] fits it; otherwise [style] as it is. */
fun titleStyle(style: TextStyle, text: String): TextStyle =
    if (fitsTitleFont(text)) style.copy(fontFamily = KalenaTitleFamily, fontWeight = FontWeight.Normal) else style
