package com.rubengb.kalena.ui

import android.graphics.Bitmap

/**
 * Rubén, 12-nov, 23:04: «debes hacer una auditoría de Material y Kalena y solucionar de una vez
 * por todas todos los errores de animaciones». What an eye sees as a blink, measured on the frames
 * of an animation (one every 16 ms): a patch of the screen that changes at once and, a few frames
 * later, changes back at once to what it was (something switched off and on, a frame with nothing,
 * a picture swapped and swapped back). Something moving does not do that: it passes a place once,
 * and the places next to it at other frames.
 *
 * The screen is cut into cells [cellPx] wide; each frame keeps each cell's mean colour.
 */
class FrameAudit(private val cellPx: Int, private val edgesX: List<Int> = emptyList()) {
    private val frames = ArrayList<FloatArray>()
    var cols = 0; private set
    var rows = 0; private set

    fun add(bmp: Bitmap) {
        cols = bmp.width / cellPx; rows = bmp.height / cellPx
        val v = FloatArray(cols * rows * 3)
        val step = maxOf(1, cellPx / 6)
        for (cy in 0 until rows) for (cx in 0 until cols) {
            var r = 0f; var g = 0f; var b = 0f; var n = 0
            var y = cy * cellPx
            while (y < (cy + 1) * cellPx) {
                var x = cx * cellPx
                while (x < (cx + 1) * cellPx) {
                    val c = bmp.getPixel(x, y)
                    r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF; n++
                    x += step
                }
                y += step
            }
            val i = (cy * cols + cx) * 3
            v[i] = r / n; v[i + 1] = g / n; v[i + 2] = b / n
        }
        frames += v
    }

    val size get() = frames.size

    private fun dist(a: FloatArray, i: Int, b: FloatArray, j: Int): Float =
        maxOf(kotlin.math.abs(a[i] - b[j]), kotlin.math.abs(a[i + 1] - b[j + 1]), kotlin.math.abs(a[i + 2] - b[j + 2]))

    /**
     * Whether what cell ([cx], [cy]) shows at frame [t] was within [reach] cells of it at frame t − 1,
     * or part of it: a cell an edge goes across shows a mix of what it showed and what came in, so
     * its colour on the way from its own to a colour beside it counts too.
     */
    private fun cameFromBeside(t: Int, cx: Int, cy: Int, near: Float, reach: Int = maxOf(4, cols / 6), reachUp: Int = maxOf(reach, rows / 4)): Boolean {
        // By the screen's sides, what comes in may come from outside it (a cover sliding in).
        if (cx < 4 || cx >= cols - 4) return true
        // And by its top and foot (a sheet coming up from below, its rows into sight).
        if (cy < maxOf(4, rows / 8) || cy >= rows - maxOf(4, rows / 8)) return true
        // So may it by an edge something is drawn up to ([edgesX], in px: the player's carousel on
        // the tablet, which fades out beside the cover).
        if (edgesX.any { kotlin.math.abs(cx * cellPx + cellPx / 2 - it) <= 3 * cellPx }) return true
        val i = (cy * cols + cx) * 3
        val now = frames[t]; val before = frames[t - 1]
        val x0 = now[i] - before[i]; val x1 = now[i + 1] - before[i + 1]; val x2 = now[i + 2] - before[i + 2]
        // (Up and down further: sheets and lists go up or down fast, a row of the queue a frame.)
        for (ny in maxOf(0, cy - reachUp)..minOf(rows - 1, cy + reachUp)) for (nx in maxOf(0, cx - reach)..minOf(cols - 1, cx + reach)) {
            if (nx == cx && ny == cy) continue
            val j = (ny * cols + nx) * 3
            if (dist(now, i, before, j) < near) return true
            val d0 = before[j] - before[i]; val d1 = before[j + 1] - before[i + 1]; val d2 = before[j + 2] - before[i + 2]
            val dd = d0 * d0 + d1 * d1 + d2 * d2
            if (dd < 1f) continue
            val a = ((x0 * d0 + x1 * d1 + x2 * d2) / dd).coerceIn(0f, 1f)
            if (a > 0.15f && maxOf(kotlin.math.abs(x0 - a * d0), kotlin.math.abs(x1 - a * d1), kotlin.math.abs(x2 - a * d2)) < near) return true
        }
        return false
    }

    /** A blink: from frame [from] to frame [to] (back as before), [cells] cells together, in that box (cells). */
    data class Blink(val from: Int, val to: Int, val cells: Int, val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
        override fun toString() = "frames $from–$to ($cells cells at $x0,$y0–$x1,$y1)"
    }

    /**
     * Each cell's jumps away from what it showed (more than [jump] in a channel, in one frame) that
     * come back to it (within a third of that) after at most [within] frames, having stayed away;
     * those at the same frames (±1) side by side, [minCells] or more, are a blink.
     * (10 of 24 px: measured on every animation audited, things moving make at most 8 that look like
     * one, the tablet player's flat buttons sliding up as it opens; the blinks found were 22 (the
     * next cover's edge), about 50 (the empty box over the mini) and over 1000 (the frame with no
     * cover at a song change).)
     */
    fun blinks(jump: Float = 40f, within: Int = 40, minCells: Int = 10): List<Blink> {
        data class Ev(val s: Int, val e: Int, val cx: Int, val cy: Int)
        val evs = ArrayList<Ev>()
        for (cy in 0 until rows) for (cx in 0 until cols) {
            val i = (cy * cols + cx) * 3
            var t = 1
            while (t < frames.size) {
                if (dist(frames[t], i, frames[t - 1], i) > jump) {
                    val base = frames[t - 1]
                    var e = -1
                    var m = t + 1
                    while (m < frames.size && m <= t + within) {
                        val d = dist(frames[m], i, base, i)
                        if (d < jump / 3f) { e = m; break }
                        if (d < jump * 0.6f) break   // came back slowly: a fade, not a blink
                        m++
                    }
                    // Back at once too: the frame before the return still away; and not something
                    // that moved there: what the cell turned to, or back to, was nowhere next to it
                    // a frame before (a cover going across a cell turns it to the cover's colour,
                    // which was in the cell beside it, and back to the background, also beside it).
                    // And steady while away: what a blink shows meanwhile (what was behind, or a
                    // picture switched in) stays put; something moving over a cell (a cover with its
                    // rings growing) changes it every frame.
                    val steady = e > 0 && (t + 1 until e).all { m2 -> dist(frames[m2], i, frames[m2 - 1], i) < jump / 3f }
                    if (e > 0 && steady && dist(frames[e - 1], i, base, i) > jump * 0.6f) {
                        if (!cameFromBeside(t, cx, cy, jump / 3f) || !cameFromBeside(e, cx, cy, jump / 3f)) evs += Ev(t, e, cx, cy)
                        t = e; continue
                    }
                }
                t++
            }
        }
        // Group: same start and end (±1), touching (8 neighbours).
        val used = BooleanArray(evs.size)
        val out = ArrayList<Blink>()
        for (k in evs.indices) if (!used[k]) {
            used[k] = true
            val group = arrayListOf(evs[k])
            var q = 0
            while (q < group.size) {
                val a = group[q++]
                for (j in evs.indices) if (!used[j]) {
                    val b = evs[j]
                    if (kotlin.math.abs(a.s - b.s) <= 1 && kotlin.math.abs(a.e - b.e) <= 1 && kotlin.math.abs(a.cx - b.cx) <= 1 && kotlin.math.abs(a.cy - b.cy) <= 1) { used[j] = true; group += b }
                }
            }
            if (group.size >= minCells) out += Blink(group.minOf { it.s }, group.maxOf { it.e }, group.size, group.minOf { it.cx }, group.minOf { it.cy }, group.maxOf { it.cx }, group.maxOf { it.cy })
        }
        return out.sortedBy { it.from }
    }
}
