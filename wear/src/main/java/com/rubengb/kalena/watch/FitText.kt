package com.rubengb.kalena.watch

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Text

/**
 * A title that never breaks a word in two (Jorge's note of 13-oct: «SUPERESTREL / LA»): if it
 * does not fit in [maxLines] lines, its letters get smaller, down to [minSize]; if it still does
 * not fit, it ends in «…». A single word too long even then goes on one line, ending in «…».
 */
@Composable
fun FitText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    minSize: TextUnit = 12.sp,
    textAlign: TextAlign? = null,
) {
    val measurer = rememberTextMeasurer()
    val text = remember(text) { forKalenaFont(text) }
    BoxWithConstraints(modifier, contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart) {
        val width = constraints.maxWidth
        val fit = remember(text, style, width, maxLines, minSize) { fitText(measurer, text, style, width, maxLines, minSize) }
        Text(
            text,
            style = style.copy(fontSize = fit.size),
            color = color,
            maxLines = if (fit.wraps) maxLines else 1,
            softWrap = fit.wraps,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
        )
    }
}

/** The letter size a title is shown at, and whether it may go over several lines. */
internal data class Fit(val size: TextUnit, val wraps: Boolean)

/** The biggest size, from [style]'s down to [minSize], at which [text] fits without breaking a word. */
internal fun fitText(measurer: TextMeasurer, text: String, style: TextStyle, width: Int, maxLines: Int, minSize: TextUnit): Fit {
    val start = style.fontSize.takeIf { it.isSp } ?: return Fit(style.fontSize, true)
    if (width == Constraints.Infinity || width <= 0) return Fit(start, true)
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    var size = start.value
    while (true) {
        val s = style.copy(fontSize = size.sp)
        val wordsFit = words.all { measurer.measure(it, s, softWrap = false, maxLines = 1).size.width <= width }
        if (wordsFit && !overflows(measurer.measure(text, s, constraints = Constraints(maxWidth = width), maxLines = maxLines))) {
            return Fit(size.sp, true)
        }
        if (size - 1f < minSize.value) return Fit(size.sp, wordsFit)
        size -= 1f
    }
}

private fun overflows(layout: TextLayoutResult): Boolean = layout.hasVisualOverflow || layout.didOverflowHeight || layout.didOverflowWidth

/** The characters ZunekiKalena has (read from the font file; the same list as the phone's). */
private const val FONT_CHARS = " !\"#\$%&'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\]^_`abcdefghijklmnopqrstuvwxyz{|}~\u00A0\u00A1\u00A8\u00AA\u00AB\u00AD\u00B0\u00B4\u00B7\u00BA\u00BB\u00BF\u00C0\u00C1\u00C2\u00C3\u00C4\u00C5\u00C7\u00C8\u00C9\u00CA\u00CB\u00CC\u00CD\u00CE\u00CF\u00D1\u00D2\u00D3\u00D4\u00D5\u00D6\u00D9\u00DA\u00DB\u00DC\u00DD\u00E0\u00E1\u00E2\u00E3\u00E4\u00E5\u00E7\u00E8\u00E9\u00EA\u00EB\u00EC\u00ED\u00EE\u00EF\u00F1\u00F2\u00F3\u00F4\u00F5\u00F6\u00F9\u00FA\u00FB\u00FC\u00FD\u00FF\u0131\u2013\u2014\u2018\u2019\u201C\u201D\u2022\u2026\u20AC"

/**
 * [text] ready for ZunekiKalena (Jorge's note of 13-oct, night: some titles showed in the
 * system's font). Invisible formatting characters (direction marks, zero-width spaces…) are left
 * out, and a title with letters the font lacks, such as Unicode's «styled» ones (𝐒𝐔𝐏𝐄𝐑, ＳＵＰＥＲ),
 * is turned into the plain letters they stand for. Anything else stays exactly as it is.
 */
internal fun forKalenaFont(text: String): String {
    val visible = text.filterNot { Character.getType(it) == Character.FORMAT.toInt() }
    if (visible.all { it in FONT_CHARS || it == '\n' }) return visible
    val plain = java.text.Normalizer.normalize(visible, java.text.Normalizer.Form.NFKC)
    return if (plain.count { it !in FONT_CHARS } < visible.count { it !in FONT_CHARS }) plain else visible
}
