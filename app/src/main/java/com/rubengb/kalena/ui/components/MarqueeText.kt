package com.rubengb.kalena.ui.components

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.flow.first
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
        // Measured as it is drawn: with the theme's own text style under it (its font). Measured with [style]
        // alone, a wider font than the default «fitted» and was cut at both edges, still (Jorge, 31-dic:
        // «LOS40 Classic», «Grand Theft Auto VI»).
        val drawn = androidx.compose.material3.LocalTextStyle.current.merge(style)
        val width = remember(text, drawn) { measurer.measure(text, drawn, maxLines = 1, softWrap = false).size.width }
        val fits = width <= constraints.maxWidth
        // With (almost) no room it does not move: a marquee in no width loops on nothing and froze
        // the app (the new Material's mini folding to its cover, 15-nov: measured, the test hung).
        if (fits || constraints.maxWidth < with(LocalDensity.current) { 24.dp.roundToPx() }) {
            Text(text, style = style, color = color, maxLines = 1, modifier = textModifier)
            return@BoxWithConstraints
        }
        // Galaxy a wider soft edge (Jorge, 31-dic); the others as they were.
        val fade = with(LocalDensity.current) { (if (com.rubengb.kalena.ui.theme.Sonora.visual.galaxyNew) MARQUEE_FADE else 14.dp).toPx() }
        val sync = LocalMarqueeSync.current
        if (sync != null) {
            SyncedMarquee(text, style, color, textModifier, sync, width = width.toFloat(), gap = (constraints.maxWidth / 3).toFloat(), fade = fade)
            return@BoxWithConstraints
        }
        // Still at the start (the wait before it moves) the first letters are not faded: they were
        // half hidden at rest («I LUV IT», «HE KNOWS», 15-dic review). The left fade comes in as it
        // starts moving, and stays (the text keeps going round).
        // basicMarquee starts again (and waits again) when the room or the text's size changes
        // (turning the tablet, the player's panel, the mini folding): so does the fade.
        val room = constraints.maxWidth
        val leftFade = remember(text, style, room) { androidx.compose.animation.core.Animatable(0f) }
        androidx.compose.runtime.LaunchedEffect(text, style, room) {
            kotlinx.coroutines.delay(MARQUEE_WAIT_MS.toLong())
            leftFade.animateTo(1f, androidx.compose.animation.core.tween(400))
        }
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
                    val left = Color.Black.copy(alpha = 1f - leftFade.value)
                    drawRect(
                        Brush.horizontalGradient(0f to left, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent),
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

/**
 * The lines that move together (Jorge, 11-nov: the player's title and artists «no van a la vez»).
 * Inside, every long line waits, then all move left at the same speed from the same moment, as a tape
 * (Jorge, 31-dic, option A: «¿qué es ese rebobinado? ni que fuera una película VHS»): each goes out at
 * the left and comes in again at the right after a gap, always the same way; the gap of the shorter ones
 * is wider so all go round together, side by side, and stop at the same moment (Jorge, 1-ene). Then they
 * wait and go round again. Never sliding backwards.
 */
@androidx.compose.runtime.Stable
class MarqueeSync {
    /** For each line, how far it goes round: its width and the gap before it comes in again. */
    internal val overflows = androidx.compose.runtime.mutableStateMapOf<Any, Float>()
    internal var scrolled by androidx.compose.runtime.mutableFloatStateOf(0f)
    internal var alpha by androidx.compose.runtime.mutableFloatStateOf(1f)
}

val LocalMarqueeSync = androidx.compose.runtime.staticCompositionLocalOf<MarqueeSync?> { null }

/** A [MarqueeSync] for the lines of one song ([key]: they start again with every song). */
@Composable
fun rememberMarqueeSync(key: Any?): MarqueeSync {
    val sync = remember(key) { MarqueeSync() }
    val speed = with(LocalDensity.current) { MARQUEE_SPEED.toPx() }
    androidx.compose.runtime.LaunchedEffect(sync) {
        while (true) {
            val longest = androidx.compose.runtime.snapshotFlow { sync.overflows.values.maxOrNull() ?: 0f }.first { it > 0f }
            sync.scrolled = 0f
            sync.alpha = 1f
            kotlinx.coroutines.delay(MARQUEE_WAIT_MS.toLong())
            // (Endless: an infinite animation's frames, which the tests do not wait for.)
            val start = androidx.compose.animation.core.withInfiniteAnimationFrameMillis { it }
            // The longest read again every frame: a line that changes width (turning the tablet) never leaves them halfway.
            fun longestNow() = sync.overflows.values.maxOrNull() ?: longest
            while (sync.scrolled < longestNow()) {
                val now = androidx.compose.animation.core.withInfiniteAnimationFrameMillis { it }
                sync.scrolled = ((now - start) / 1000f * speed).coerceAtMost(longestNow())
            }
            // Every line is back at its start (a full turn looks the same as none): the next turn begins at 0
            // without anything moving, after the usual wait at the top of the loop.
        }
    }
    return sync
}

/**
 * A line that loops when it does not fit in Galaxy and Material (Jorge, 30-dic); in Kalena's own style (and
 * the car), cut with «…» as before.
 */
@Composable
fun LoopText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    if ((Sonora.visual.galaxy || Sonora.visual.material) && !Sonora.visual.car) MarqueeText(text, style, color, modifier)
    else Text(text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/**
 * The lines of one thing (a song's title and artists, an album's name and artist) moving together (Jorge, 30-dic,
 * both styles: «que se muevan los dos a la vez paralelamente; si uno de los dos es corto solo se mueve el que no
 * entra»): the [MarqueeText]s inside share one [MarqueeSync], started again when [key] changes.
 */
@Composable
fun SyncedLines(key: Any?, content: @Composable () -> Unit) {
    if (LocalMarqueeSync.current != null || Sonora.visual.reduceMotion) { content(); return }
    androidx.compose.runtime.CompositionLocalProvider(LocalMarqueeSync provides rememberMarqueeSync(key), content = content)
}

@Composable
private fun SyncedMarquee(text: AnnotatedString, style: TextStyle, color: Color, textModifier: Modifier, sync: MarqueeSync, width: Float, gap: Float, fade: Float) {
    val id = remember { Any() }
    val own = width + gap
    androidx.compose.runtime.DisposableEffect(sync, own) {
        sync.overflows[id] = own
        onDispose { sync.overflows.remove(id) }
    }
    // Side by side the whole way (Jorge, 1-ene: «no se mueven a la vez de forma paralela»): every long line goes
    // round as far as the longest, its own gap a little wider, so they move and come back at the same moment.
    val turn = maxOf(own, sync.overflows.values.maxOrNull() ?: own)
    val wideGap = turn - width
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxWidth().clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = sync.alpha }
            .drawWithContent {
                drawContent()
                val moved = sync.scrolled.coerceAtMost(turn)
                val f = (fade / size.width).coerceAtMost(0.3f)
                // At rest (at the start, or a whole turn later) only the right side fades: the first letters
                // are whole. Going round, both.
                val left = if (moved > 0.5f && moved < turn - 0.5f) Color.Transparent else Color.Black
                val right = Color.Transparent
                drawRect(Brush.horizontalGradient(0f to left, f to Color.Black, 1f - f to Color.Black, 1f to right), blendMode = BlendMode.DstIn)
            },
    ) {
        // The text, the gap and the text again: as the first goes out at the left, the second comes in.
        androidx.compose.foundation.layout.Row(
            Modifier
                .wrapContentWidth(androidx.compose.ui.Alignment.Start, unbounded = true)
                .graphicsLayer { translationX = -sync.scrolled.coerceAtMost(turn) },
        ) {
            Text(text, style = style, color = color, maxLines = 1, softWrap = false, modifier = textModifier)
            androidx.compose.foundation.layout.Spacer(Modifier.width(with(LocalDensity.current) { wideGap.toInt().toDp() }))
            Text(text, style = style, color = color, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics {}.then(textModifier))
        }
    }
}

private const val MARQUEE_WAIT_MS = 2_500
private val MARQUEE_SPEED = 30.dp
private val MARQUEE_FADE = 20.dp
