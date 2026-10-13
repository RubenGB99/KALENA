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
