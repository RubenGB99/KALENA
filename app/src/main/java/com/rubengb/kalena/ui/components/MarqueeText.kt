package com.rubengb.kalena.ui.components

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.theme.Sonora

/**
 * One line of text that, when it does not fit, moves slowly to the left in a loop (Jorge's note of
 * 22-oct, G8): it waits still a moment first, leaves about a third of the width between turns
 * and fades at both edges. If it fits, it stays still; with «Reducir movimiento», still with «…».
 */
@Composable
fun MarqueeText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, textModifier: Modifier = Modifier) =
    MarqueeText(AnnotatedString(text), style, color, modifier, textModifier)

/** [MarqueeText] for text with links (artists' names); [textModifier] goes on the text itself. */
@Composable
fun MarqueeText(text: AnnotatedString, style: TextStyle, color: Color, modifier: Modifier = Modifier, textModifier: Modifier = Modifier) {
    if (Sonora.visual.reduceMotion) {
        Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier.then(textModifier))
        return
    }
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val width = remember(text, style) { measurer.measure(text, style, maxLines = 1, softWrap = false).size.width }
        val fits = width <= constraints.maxWidth
        if (fits) {
            Text(text, style = style, color = color, maxLines = 1, modifier = textModifier)
            return@BoxWithConstraints
        }
        val fade = with(LocalDensity.current) { MARQUEE_FADE.toPx() }
        Text(
            text,
            style = style,
            color = color,
            maxLines = 1,
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val f = (fade / size.width).coerceAtMost(0.3f)
                    drawRect(
                        Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = MARQUEE_WAIT_MS,
                    repeatDelayMillis = 0,
                    spacing = MarqueeSpacing.fractionOfContainer(1f / 3f),
                    velocity = MARQUEE_SPEED,
                )
                .then(textModifier),
        )
    }
}

private const val MARQUEE_WAIT_MS = 1_500
private val MARQUEE_SPEED = 30.dp
private val MARQUEE_FADE = 14.dp
