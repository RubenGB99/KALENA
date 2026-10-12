package com.rubengb.kalena.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import com.rubengb.kalena.R

/**
 * ZunekiKalena, Jorge's font (2.15.0, his note of 10 October): the title at the top of each
 * screen or panel («Buscar», «Biblioteca», «Ajustes», «Actualizaciones», «Kalena Connect»…), in
 * the three modes, whatever font the app uses. Since 2.23.0 it can also be the app's own font for
 * everything («ZunekiKalena en toda la app», see [ZunekiFamily]); the lyrics have their own (see
 * [lyricsStyle]). Only its Regular (400), never with a synthesized bold on top.
 *
 * It has 170 characters (Spanish and Western Europe; not ø, æ, œ, ß…): a title with any other
 * character keeps the app's font as a whole, so two fonts never mix in one title. The logo and the
 * name «Kalena» stay the official pictures.
 */
val HeaderFamily = FontFamily(Font(R.font.zuneki_kalena_regular, FontWeight.Normal))

/** The characters ZunekiKalena has (read from the font file). */
private const val HEADER_CHARS = " !\"#\$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u00A0\u00A1\u00A8\u00AA\u00AB\u00AD\u00B0\u00B4\u00B7\u00BA\u00BB\u00BF\u00C0\u00C1\u00C2\u00C3\u00C4\u00C5\u00C7\u00C8\u00C9\u00CA\u00CB\u00CC\u00CD\u00CE\u00CF\u00D1\u00D2\u00D3\u00D4\u00D5\u00D6\u00D9\u00DA\u00DB\u00DC\u00DD\u00E0\u00E1\u00E2\u00E3\u00E4\u00E5\u00E7\u00E8\u00E9\u00EA\u00EB\u00EC\u00ED\u00EE\u00EF\u00F1\u00F2\u00F3\u00F4\u00F5\u00F6\u00F9\u00FA\u00FB\u00FC\u00FD\u00FF\u0131\u2013\u2014\u2018\u2019\u201C\u201D\u2022\u2026\u20AC"

/** Whether [text] can be written whole with ZunekiKalena. */
fun fitsHeaderFont(text: String): Boolean = text.all { it in HEADER_CHARS || it == '\n' }

/** [style] with ZunekiKalena Regular when the whole [text] fits it; otherwise [style] as it is. */
fun headerStyle(style: TextStyle, text: String): TextStyle =
    if (fitsHeaderFont(text)) {
        style.copy(fontFamily = HeaderFamily, fontWeight = FontWeight.Normal, fontSynthesis = FontSynthesis.None)
    } else style

/**
 * ZunekiKalena Regular for the names of artists, albums and playlists and the titles of songs
 * (2.18.1, Jorge's note of 12 October): lists, cards, players, the headers of their own pages,
 * search and «Canciones identificadas», in every mode. Unlike [headerStyle], a name with letters
 * the font lacks (ø, ß, Japanese…) keeps it for the rest: the system draws just those letters.
 * Size and colour keep the difference between a song's title and its artist.
 */
fun nameStyle(style: TextStyle): TextStyle =
    if (!KalenaNames.inZuneki) style
    else style.copy(fontFamily = HeaderFamily, fontWeight = FontWeight.Normal, fontSynthesis = FontSynthesis.None)

/** Whether names and song titles go in ZunekiKalena («ZunekiKalena en toda la app», on by default). */
object KalenaNames {
    var inZuneki by androidx.compose.runtime.mutableStateOf(true)
}
