package com.rubengb.kalena.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.KaraokeWord
import com.rubengb.kalena.ui.theme.KalenaMotion
import kotlin.math.min

/**
 * Karaoke line: the words fill with light from left to right as they are sung (a soft-edged
 * wipe that follows the voice inside each word, across wrapped lines). Every letter is drawn on
 * its own so the line can move with the voice:
 *  - letters waiting to be sung sit slightly lower and rise into place as they are sung;
 *  - a word sung with some calm grows a little and glows while it lasts, then settles (only with
 *    [glow]: karaoke lyrics, Rubén 11-oct).
 * [sungChars] and [positionMs] are read in the draw phase only, so everything animates every
 * frame without recomposing. Movement is skipped when [motion] is false ("Reducir movimiento").
 */
@Composable
fun KaraokeText(
    text: String,
    sungChars: () -> Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
    dimColor: Color = Color.White.copy(alpha = 0.38f),
    litColor: Color = Color.White,
    maxLines: Int = Int.MAX_VALUE,
    words: List<KaraokeWord> = emptyList(),
    positionMs: () -> Long = { 0L },
    motion: Boolean = true,
    /** Held notes grow and glow: only for lyrics timed by syllables, whose long notes are real. */
    glow: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Short soft edge, inside the letter being sung only (see the draw below).
    val feather = with(density) { 4.dp.toPx() }
    // The letters that are still to be sung sink in softly when the line becomes the current one.
    val appear = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(320, easing = KalenaMotion.Decelerate)) }

    BoxWithConstraints(modifier.semantics { this.text = AnnotatedString(text) }) {
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else Constraints.Infinity
        // Animated text motion: letters move by fractions of a pixel instead of snapping to
        // whole pixels (which made the rise look jerky).
        val animatedStyle = remember(style) { style.copy(textMotion = androidx.compose.ui.text.style.TextMotion.Animated) }
        val plan = remember(text, animatedStyle, width, maxLines, words) { KaraokePlan.build(measurer, text, animatedStyle, width, maxLines, words) }
        // The glow follows whole words: the syllables of a word glow together, as one.
        val wholeWords = remember(text, words) { wholeWords(text, words) }
        Canvas(Modifier.size(with(density) { plan.width.toDp() }, with(density) { plan.height.toDp() })) {
            val f = sungChars()
            val now = positionMs()
            val fontPx = plan.fontPx
            val lift = if (motion) fontPx * 0.07f * appear.value else 0f
            val fillX = FloatArray(plan.lineCount) { plan.fillX(it, f) }
            for (g in plan.glyphs) {
                val x = fillX[g.line]
                val left = g.left
                val right = g.left + g.layout.size.width
                // Rises as the fill reaches it (eased), so the line moves with the voice.
                // Each letter starts rising when the voice reaches it and glides up over a fixed,
                // unhurried time (eased in and out), so fast words move as smoothly as slow ones.
                val rise = g.word?.let { w ->
                    val len = (w.endChar - w.startChar).coerceAtLeast(1)
                    val reach = w.startMs + (w.endMs - w.startMs) * ((g.start - w.startChar).toFloat() / len)
                    smooth(((now - reach) / RISE_MS).coerceIn(0f, 1f))
                } ?: smooth(((f - g.start + 0.5f) / 2f).coerceIn(0f, 1f))
                val held = if (glow) wholeWords.firstOrNull { g.start >= it.startChar && g.start < it.endChar }?.let { heldAmount(it, now) } ?: 0f else 0f
                val glow = held * rise
                val grow = if (motion) 1f + 0.06f * held else 1f
                val dy = lift * (1f - rise) - (if (motion) fontPx * 0.03f * glow else 0f)
                // Always an explicit shadow: identical letters share one measured layout, and a
                // glow left on it would otherwise show on letters that should not glow.
                val shadow = if (glow > 0.02f) Shadow(litColor.copy(alpha = (0.95f * glow).coerceAtMost(1f)), Offset.Zero, fontPx * 0.45f * glow) else Shadow.None
                scale(grow, grow, pivot = g.pivot) {
                    translate(left, g.top + dy) {
                        when {
                            // Alpha always explicit: a measured letter keeps the paint alpha of
                            // its previous draw otherwise (the dim one), which darkened the letter
                            // being sung.
                            // Letters already sung are fully lit, letters not reached are dim; only
                            // the letter being sung gets the soft edge, which trails the voice, so
                            // nothing that has not been sung is ever lit, not even partly.
                            g.start + g.layout.layoutInput.text.length <= f -> drawText(g.layout, color = litColor, alpha = 1f, shadow = shadow)
                            g.start >= f || left >= x -> drawText(g.layout, color = dimColor, alpha = 1f, shadow = Shadow.None)
                            else -> drawText(
                                g.layout,
                                brush = Brush.horizontalGradient(
                                    listOf(litColor, dimColor),
                                    startX = x - feather - left,
                                    endX = x - left,
                                ),
                                alpha = 1f,
                                shadow = shadow,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 0..1: how much a word glows at [now] (0 for quick words). As in the karaoke video Rubén sent
 * (11-oct): any word sung with some calm glows, the longer the more («hands» 0,57 s a little,
 * «side» 0,9 s and «imagination» 1,6 s fully), quick ones («with», «your») do not. Only words
 * whose end is known (never a guessed one). It grows while the word is sung and fades after.
 */
private fun heldAmount(w: KaraokeWord, now: Long): Float {
    if (!w.endKnown || now < w.startMs) return 0f
    val end = w.endMs
    val dur = (end - w.startMs).toFloat()
    val strength = ((dur - HELD_FROM_MS) / (HELD_FULL_MS - HELD_FROM_MS)).coerceIn(0f, 1f)
    if (strength <= 0f) return 0f
    val envelope = if (now <= end) {
        easeOut(((now - w.startMs) / (0.4f * dur)).coerceIn(0f, 1f))
    } else {
        1f - easeOut(((now - end) / 450f).coerceIn(0f, 1f))
    }
    return strength * envelope
}

/** A held note starts glowing from this length and glows fully from this one. */
private const val HELD_FROM_MS = 250f
private const val HELD_FULL_MS = 850f

/** [words] (syllables, when the lyrics have them) joined into whole words of [text]. */
internal fun wholeWords(text: String, words: List<KaraokeWord>): List<KaraokeWord> {
    val out = ArrayList<KaraokeWord>(words.size)
    for (w in words.sortedBy { it.startChar }) {
        val last = out.lastOrNull()
        val sameWord = last != null && w.startChar >= last.endChar && w.startChar in 1..text.length &&
            text.substring(last.endChar, w.startChar).none { it.isWhitespace() } && !text[w.startChar - 1].isWhitespace()
        if (sameWord) {
            out[out.lastIndex] = last!!.copy(endChar = w.endChar, endMs = maxOf(last.endMs, w.endMs), endKnown = w.endKnown)
        } else {
            out += w
        }
    }
    return out
}

/** Time a letter takes to rise into place. */
private const val RISE_MS = 420f

private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

private fun easeOut(t: Float): Float {
    val u = 1f - t
    return 1f - u * u * u
}

/** One grapheme of the line, measured on its own and placed where the whole line puts it. */
private class KaraokeGlyph(
    val start: Int,
    val layout: TextLayoutResult,
    val left: Float,
    val top: Float,
    val line: Int,
    val word: KaraokeWord?,
    val pivot: Offset,
)

/** Layout of a karaoke line: where each letter goes and where each visual line starts / ends. */
private class KaraokePlan(
    val width: Int,
    val height: Int,
    val fontPx: Float,
    val glyphs: List<KaraokeGlyph>,
    private val full: TextLayoutResult,
    val lineCount: Int,
    private val textLength: Int,
    /** Last character shown (the rest is replaced by "…" when the text needs more lines). */
    private val visibleEnd: Int,
) {
    /** Fill position (x) on visual line [i] for [f] sung characters. */
    fun fillX(i: Int, f: Float): Float {
        val start = full.getLineStart(i)
        val end = min(full.getLineEnd(i, visibleEnd = true), visibleEnd)
        val left = full.getLineLeft(i)
        val right = if (i == lineCount - 1 && visibleEnd < textLength) glyphs.lastOrNull()?.let { it.left + it.layout.size.width } ?: full.getLineRight(i) else full.getLineRight(i)
        return when {
            f >= end -> right + 10_000f
            f <= start -> left - 10_000f
            else -> {
                val c = f.toInt().coerceIn(start, (end - 1).coerceAtLeast(start))
                val x0 = full.getHorizontalPosition(c, usePrimaryDirection = true)
                val x1 = full.getHorizontalPosition((c + 1).coerceAtMost(textLength), usePrimaryDirection = true)
                x0 + (x1 - x0) * (f - c)
            }
        }
    }

    companion object {
        fun build(
            measurer: TextMeasurer,
            text: String,
            style: TextStyle,
            width: Int,
            maxLines: Int,
            words: List<KaraokeWord>,
        ): KaraokePlan {
            val full = measurer.measure(text, style, softWrap = true, constraints = Constraints(maxWidth = width))
            val lines = min(full.lineCount, maxLines.coerceAtLeast(1))
            val truncated = full.lineCount > lines
            val fontPx = full.getLineBottom(0) - full.getLineTop(0)
            val single = { s: String -> measurer.measure(s, style, overflow = TextOverflow.Clip, softWrap = false, maxLines = 1) }

            // Graphemes (so accents and emoji stay whole) that fit in the visible lines.
            val raw = ArrayList<Triple<Int, Int, Int>>() // start, end, line
            val bi = java.text.BreakIterator.getCharacterInstance()
            bi.setText(text)
            var s = bi.first()
            var e = bi.next()
            while (e != java.text.BreakIterator.DONE) {
                val line = full.getLineForOffset(s)
                if (line >= lines) break
                raw += Triple(s, e, line)
                s = e
                e = bi.next()
            }
            // Too long for the allowed lines: make room for "…" at the end of the last one.
            var ellipsis: KaraokeGlyph? = null
            var visibleEnd = text.length
            if (truncated && raw.isNotEmpty()) {
                val dots = single("…")
                val last = lines - 1
                val limit = (if (width == Constraints.Infinity) Float.MAX_VALUE else width.toFloat()) - dots.size.width
                while (raw.isNotEmpty()) {
                    val (gs, ge, gl) = raw.last()
                    val box = full.getBoundingBox(gs)
                    if (gl == last && (box.right > limit || text.substring(gs, ge).isBlank())) raw.removeAt(raw.size - 1) else break
                }
                visibleEnd = raw.lastOrNull()?.second ?: 0
                val x = raw.lastOrNull()?.let { full.getBoundingBox(it.first).right } ?: full.getLineLeft(last)
                ellipsis = KaraokeGlyph(
                    start = visibleEnd,
                    layout = dots,
                    left = x,
                    top = full.getLineBaseline(last) - dots.firstBaseline,
                    line = last,
                    word = null,
                    pivot = Offset(x, (full.getLineTop(last) + full.getLineBottom(last)) / 2f),
                )
            }

            fun wordAt(i: Int) = words.firstOrNull { i >= it.startChar && i < it.endChar }
            // Pivot of each word on each visual line: the centre of that part of the word.
            val pivots = HashMap<Pair<KaraokeWord, Int>, Offset>()
            for (w in words) {
                val byLine = raw.filter { (gs, _, _) -> gs >= w.startChar && gs < w.endChar }.groupBy { it.third }
                for ((line, part) in byLine) {
                    val l = full.getBoundingBox(part.first().first).left
                    val r = full.getBoundingBox(part.last().first).right
                    pivots[w to line] = Offset((l + r) / 2f, (full.getLineTop(line) + full.getLineBottom(line)) / 2f)
                }
            }

            val glyphs = ArrayList<KaraokeGlyph>(raw.size + 1)
            for ((gs, ge, line) in raw) {
                val piece = text.substring(gs, ge)
                if (piece.isBlank()) continue
                val layout = single(piece)
                val box = full.getBoundingBox(gs)
                val word = wordAt(gs)
                glyphs += KaraokeGlyph(
                    start = gs,
                    layout = layout,
                    left = box.left,
                    top = full.getLineBaseline(line) - layout.firstBaseline,
                    line = line,
                    word = word,
                    pivot = word?.let { pivots[it to line] } ?: box.center,
                )
            }
            ellipsis?.let { glyphs += it }
            return KaraokePlan(
                width = full.size.width,
                height = kotlin.math.ceil(full.getLineBottom(lines - 1)).toInt(),
                fontPx = fontPx,
                glyphs = glyphs,
                full = full,
                lineCount = lines,
                textLength = text.length,
                visibleEnd = visibleEnd,
            )
        }
    }
}

/**
 * "•••" shown during an instrumental pause. The three dots light up one after the other as the
 * pause goes by while the group breathes gently; just before the next line they swell a little
 * and vanish. [dot] is the diameter of a dot.
 */
@Composable
fun InterludeDots(
    gap: com.rubengb.kalena.domain.model.LyricGap,
    positionMs: () -> Long,
    dot: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    dimColor: Color = Color.White.copy(alpha = 0.35f),
    litColor: Color = Color.White,
    motion: Boolean = true,
) {
    val appear = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(420, easing = KalenaMotion.Decelerate)) }
    val space = dot * 0.55f
    Canvas(
        modifier
            .semantics { this.text = AnnotatedString("Instrumental") }
            .size(width = dot * 3 + space * 2 + dot * 0.4f, height = dot * 1.6f),
    ) {
        val now = positionMs()
        val duration = (gap.endMs - gap.startMs).coerceAtLeast(1L).toFloat()
        val p = ((now - gap.startMs) / duration).coerceIn(0f, 1f)
        val remaining = (gap.endMs - now).toFloat()
        // Last 600 ms: swell, then shrink away.
        val e = if (remaining < 600f) (1f - remaining / 600f).coerceIn(0f, 1f) else 0f
        val endScale = if (e < 0.4f) 1f + 0.18f * (e / 0.4f) else 1.18f * (1f - (e - 0.4f) / 0.6f)
        val endAlpha = if (e < 0.4f) 1f else 1f - (e - 0.4f) / 0.6f
        val breathe = 1f + 0.07f * kotlin.math.sin(2f * Math.PI.toFloat() * (now - gap.startMs) / 2_400f)
        val s = if (motion) breathe * endScale * (0.6f + 0.4f * appear.value) else 1f
        val alpha = (endAlpha * appear.value).coerceIn(0f, 1f)
        if (alpha <= 0f || s <= 0f) return@Canvas
        val r = dot.toPx() / 2f
        val gapPx = space.toPx()
        val groupWidth = 6f * r + 2f * gapPx
        val cx = r * 0.4f + groupWidth / 2f
        scale(s, s, pivot = Offset(cx, size.height / 2f)) {
            for (k in 0 until 3) {
                // Each dot takes a third of the pause to fill.
                val lit = (p * 3f - k).coerceIn(0f, 1f)
                val color = androidx.compose.ui.graphics.lerp(dimColor, litColor, lit)
                drawCircle(
                    color.copy(alpha = color.alpha * alpha),
                    radius = r,
                    center = Offset(r * 0.4f + r + k * (2f * r + gapPx), size.height / 2f),
                )
            }
        }
    }
}
