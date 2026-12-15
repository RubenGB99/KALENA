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
 * Karaoke line, as Apple Music draws it (measured on Rubén's recordings of 12-oct, «Midnight
 * Sun», «Ain't In LA», «Dance No More»):
 *  - the words fill with light from left to right as they are sung, with a wide soft edge that
 *    leads the voice a little;
 *  - the words still to be sung sit slightly lower and each one rises into place, as a block,
 *    when the voice reaches it;
 *  - a held word (only with [glow]: lyrics with their own times per word or syllable) slowly
 *    grows upwards from its baseline and its lit letters take a soft white halo, both more the
 *    longer the note; they stay while the note lasts and settle slowly after it ends.
 * [sungChars] and [positionMs] are read in the draw phase only, so everything animates every
 * frame without recomposing, and pausing or seeking simply shows that moment. Movement is
 * skipped when [motion] is false ("Reducir movimiento"); the halo then still shows, still.
 */
@Composable
fun KaraokeText(
    text: String,
    sungChars: () -> Float,
    style: TextStyle,
    modifier: Modifier = Modifier,
    dimColor: Color = Color.White.copy(alpha = 0.34f),
    litColor: Color = Color.White,
    maxLines: Int = Int.MAX_VALUE,
    words: List<KaraokeWord> = emptyList(),
    positionMs: () -> Long = { 0L },
    motion: Boolean = true,
    /** Held notes grow and glow: lyrics timed by words or syllables (Rubén, 16-oct: «easy» did not). */
    glow: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // The words that are still to be sung sink in softly when the line becomes the current one.
    val appear = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(320, easing = KalenaMotion.Decelerate)) }

    BoxWithConstraints(modifier.semantics { this.text = AnnotatedString(text) }) {
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else Constraints.Infinity
        // Animated text motion: letters move by fractions of a pixel instead of snapping to
        // whole pixels (which made the rise look jerky).
        val animatedStyle = remember(style) { style.copy(textMotion = androidx.compose.ui.text.style.TextMotion.Animated) }
        // Rise, glow and growth follow whole words: the syllables of a word move together.
        val wholeWords = remember(text, words) { wholeWords(text, words) }
        val plan = remember(text, animatedStyle, width, maxLines, words) { KaraokePlan.build(measurer, text, animatedStyle, width, maxLines, words, wholeWords) }
        Canvas(Modifier.size(with(density) { plan.width.toDp() }, with(density) { plan.height.toDp() })) {
            val f = sungChars()
            val now = positionMs()
            val fontPx = plan.fontPx
            val lift = if (motion) fontPx * LIFT * appear.value else 0f
            val fillX = FloatArray(plan.lineCount) { plan.fillX(it, f) }
            // Apple's soft edge: wide, mostly behind the voice and a little ahead of it.
            val soft = fontPx * FILL_SOFTNESS
            for (g in plan.glyphs) {
                val x = fillX[g.line]
                val left = g.left
                val right = g.left + g.layout.size.width
                val whole = g.whole
                // The word rises as a block once the voice reaches it.
                val rise = whole?.let { w ->
                    val time = (w.endMs - w.startMs).toFloat().coerceIn(RISE_MIN_MS, RISE_MAX_MS)
                    smooth(((now - w.startMs) / time).coerceIn(0f, 1f))
                } ?: smooth(((f - g.start + 0.5f) / 2f).coerceIn(0f, 1f))
                val held = if (glow && whole != null) heldStrength(whole) else 0f
                val swell = if (held > 0f && motion) held * swellLevel(whole!!, now) else 0f
                // Never into the space between words (Kalena showed «Rooftopdown», 13-oct).
                val grow = 1f + min(SWELL_SCALE, g.maxGrow) * swell
                // How lit this letter is (only lit letters glow), where the voice is on the screen.
                val xHere = g.pivot.x + (x - g.pivot.x) / grow
                val lit = ((xHere - left) / (right - left).coerceAtLeast(1f)).coerceIn(0f, 1f)
                val halo = if (held > 0f) held * haloLevel(whole!!, now) * lit else 0f
                val dy = lift * (1f - rise)
                // Always an explicit shadow: identical letters share one measured layout, and a
                // glow left on it would otherwise show on letters that should not glow.
                val shadow = if (halo > 0.02f) Shadow(litColor.copy(alpha = (HALO_ALPHA * halo).coerceAtMost(1f)), Offset.Zero, fontPx * HALO_RADIUS * halo) else Shadow.None
                val from = x - soft * (1f - FILL_LEAD)
                val to = x + soft * FILL_LEAD
                // A held word is drawn grown around its pivot: the fill's edge is where the voice is
                // on the screen, so it is taken back into the word's own (unscaled) place. Before,
                // the edge grew with the word and ran up to a tenth of its width ahead of (or behind)
                // the voice, then jumped back at the next word (15-dic review).
                val px = g.pivot.x
                val fromHere = px + (from - px) / grow
                val toHere = px + (to - px) / grow
                scale(grow, grow, pivot = g.pivot) {
                    translate(left, g.top + dy) {
                        when {
                            // Alpha always explicit: a measured letter keeps the paint alpha of
                            // its previous draw otherwise (the dim one).
                            right <= fromHere -> drawText(g.layout, color = litColor, alpha = 1f, shadow = shadow)
                            left >= toHere -> drawText(g.layout, color = dimColor, alpha = 1f, shadow = Shadow.None)
                            else -> drawText(
                                g.layout,
                                brush = Brush.horizontalGradient(listOf(litColor, dimColor), startX = fromHere - left, endX = toHere - left),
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
 * 0..1: how held a word is, from its length. In Apple Music quick words do not glow, «lie»
 * (1,4 s) already glows and grows fully, and so does «sun» (6 s). Only words whose end is
 * known (never a guessed one).
 */
private fun heldStrength(w: KaraokeWord): Float {
    if (!w.endKnown) return 0f
    val t = ((w.endMs - w.startMs - HELD_FROM_MS) / (HELD_FULL_MS - HELD_FROM_MS)).coerceIn(0f, 1f)
    return smooth(t)
}

/**
 * 0..1: the halo of a held word at [now]. It comes in slowly with the note (in «sun», 6 s, it
 * takes about half of it), stays while the note lasts and fades slowly after it.
 */
private fun haloLevel(w: KaraokeWord, now: Long): Float {
    if (now < w.startMs) return 0f
    val dur = (w.endMs - w.startMs).toFloat()
    val ramp = (dur * HALO_RAMP).coerceIn(250f, 3_000f)
    return easeOut(((now - w.startMs) / ramp).coerceIn(0f, 1f)) * settle(w, now)
}

/** 0..1: how much a held word has grown: quicker than the halo (in «sun», 1,5 s), then it stays. */
private fun swellLevel(w: KaraokeWord, now: Long): Float {
    if (now < w.startMs) return 0f
    val dur = (w.endMs - w.startMs).toFloat()
    val ramp = (dur * SWELL_RAMP).coerceIn(250f, 1_600f)
    return smooth(((now - w.startMs) / ramp).coerceIn(0f, 1f)) * settle(w, now)
}

/** 1 while the word is sung, then down to 0 (in «sun», about 1,6 s; quicker for shorter notes). */
private fun settle(w: KaraokeWord, now: Long): Float {
    if (now <= w.endMs) return 1f
    val time = ((w.endMs - w.startMs) * SETTLE_PART).toFloat().coerceIn(500f, 1_800f)
    return 1f - smooth(((now - w.endMs) / time).coerceIn(0f, 1f))
}

/** A word starts glowing from this length and glows fully from this one. */
private const val HELD_FROM_MS = 650f
private const val HELD_FULL_MS = 1_350f
/** Part of the note the halo and the growth take to come in, and the settling after it. */
private const val HALO_RAMP = 0.45f
private const val SWELL_RAMP = 0.27f
private const val SETTLE_PART = 0.3f
/**
 * Halo at full strength: opacity and blur (part of the line height). Apple's is tight and bright
 * against the letters (gone about 14 px away at Rubén's size, 13-oct recordings), not a cloud.
 */
private const val HALO_ALPHA = 0.9f
private const val HALO_RADIUS = 0.07f
/** A held word grows this much, upwards from its baseline… */
private const val SWELL_SCALE = 0.1f
/** …but each side takes at most this part of the space to the next word (they never touch). */
private const val SWELL_GAP_SHARE = 0.35f
/** Words still to be sung sit this much lower (part of the line height: about 5 px in Apple)… */
private const val LIFT = 0.045f
/** …and rise over their own length, between these times. */
private const val RISE_MIN_MS = 400f
private const val RISE_MAX_MS = 700f
/** Width of the fill's soft edge (part of the line height: 50–58 px in Apple) and how much of it leads the voice. */
private const val FILL_SOFTNESS = 0.45f
private const val FILL_LEAD = 0.4f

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
    /** The syllable (or word) this letter belongs to: when the voice reaches it. */
    val word: KaraokeWord?,
    /** The whole word: it glows and grows as one. */
    val whole: KaraokeWord?,
    val pivot: Offset,
    /** How much its word may grow without reaching the words beside it. */
    val maxGrow: Float = 0f,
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
            wholeWords: List<KaraokeWord>,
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
                    whole = null,
                    pivot = Offset(x, (full.getLineTop(last) + full.getLineBottom(last)) / 2f),
                )
            }

            fun wordAt(i: Int) = words.firstOrNull { i >= it.startChar && i < it.endChar }
            fun wholeAt(i: Int) = wholeWords.firstOrNull { i >= it.startChar && i < it.endChar }
            // Pivot of each whole word on each visual line: the centre of that part of the word.
            val pivots = HashMap<Pair<KaraokeWord, Int>, Offset>()
            val growth = HashMap<Pair<KaraokeWord, Int>, Float>()
            val inked = raw.filter { (gs, ge, _) -> text.substring(gs, ge).isNotBlank() }
            for (w in wholeWords) {
                val byLine = raw.filter { (gs, _, _) -> gs >= w.startChar && gs < w.endChar }.groupBy { it.third }
                for ((line, part) in byLine) {
                    val l = full.getBoundingBox(part.first().first).left
                    val r = full.getBoundingBox(part.last().first).right
                    // The word grows upwards from its baseline (as in Apple Music), from its centre sideways.
                    pivots[w to line] = Offset((l + r) / 2f, full.getLineBaseline(line))
                    // Each side may take at most part of the space to the next word on that line.
                    val before = inked.lastOrNull { it.third == line && it.first < w.startChar }?.let { full.getBoundingBox(it.first).right }
                    val after = inked.firstOrNull { it.third == line && it.first >= w.endChar }?.let { full.getBoundingBox(it.first).left }
                    val gap = listOfNotNull(before?.let { l - it }, after?.let { it - r }).minOrNull()
                    growth[w to line] = if (gap == null) SWELL_SCALE else (2f * SWELL_GAP_SHARE * gap.coerceAtLeast(0f) / (r - l).coerceAtLeast(1f))
                }
            }

            val glyphs = ArrayList<KaraokeGlyph>(raw.size + 1)
            for ((gs, ge, line) in raw) {
                val piece = text.substring(gs, ge)
                if (piece.isBlank()) continue
                val layout = single(piece)
                val box = full.getBoundingBox(gs)
                val word = wordAt(gs)
                val whole = wholeAt(gs)
                glyphs += KaraokeGlyph(
                    start = gs,
                    layout = layout,
                    left = box.left,
                    top = full.getLineBaseline(line) - layout.firstBaseline,
                    line = line,
                    word = word,
                    whole = whole,
                    pivot = whole?.let { pivots[it to line] } ?: box.center,
                    maxGrow = whole?.let { growth[it to line] } ?: 0f,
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
