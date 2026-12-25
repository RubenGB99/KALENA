package com.rubengb.kalena.ui.material

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser

private val Violet = Color(0xFF7B2FF7)
private val Pink = Color(0xFFF107A3)
private val Night = Color(0xFF120A1C)
private const val HEART = "M12 21.35L10.55 20.03C5.4 15.36 2 12.28 2 8.5C2 5.42 4.42 3 7.5 3C9.24 3 10.91 3.81 12 5.09C13.09 3.81 14.76 3 16.5 3C19.58 3 22 5.42 22 8.5C22 12.28 18.6 15.36 13.45 20.04L12 21.35Z"

/** The heart, [width] across, its middle at [at], turned [turn] degrees. */
private fun heart(base: Path, at: Offset, width: Float, turn: Float = 0f): Path = Path().apply {
    addPath(base)
    transform(Matrix().apply { translate(at.x, at.y); rotateZ(turn); scale(width / 20f, width / 20f); translate(-12f, -11.6f) })
}

/** PROPOSAL (25-dic, pictures only; Rubén: «la 1 pero reformada la imagen, que pegue más con el diseño actual»). */
@Composable
fun FavoritasIdea(which: Int, modifier: Modifier) {
    val base = remember { PathParser().parsePathString(HEART).toPath() }
    Canvas(modifier.background(Night).clipToBounds()) {
        when (which) {
            0 -> echoes(base)
            1 -> huge(base)
            2 -> folded(base)
            else -> {}
        }
    }
}

/** A: hearts one inside another going out as sound, from pink to violet to the dark. */
private fun DrawScope.echoes(base: Path) {
    val c = Offset(size.width * 0.5f, size.height * 0.335f)
    drawRect(Brush.radialGradient(listOf(Color(0xFF3A1252), Night), c, size.width * 0.75f))
    val n = 7
    for (k in n downTo 1) {
        val t = k / n.toFloat()
        val w = size.width * (0.26f + 0.17f * k)
        drawPath(heart(base, c, w), lerp(Pink, Violet, t).copy(alpha = 0.10f + 0.12f * (1 - t)))
        drawPath(heart(base, c, w), lerp(Pink, Violet, t).copy(alpha = 0.75f * (1 - t) + 0.10f), style = Stroke(size.width * 0.006f, join = StrokeJoin.Round))
    }
    val h = heart(base, c, size.width * 0.27f)
    drawPath(h, Color.White)
}

/** B: one heart so big that it leaves the page, turned, lit from a side. */
private fun DrawScope.huge(base: Path) {
    drawRect(Brush.linearGradient(listOf(Color(0xFF1E0F33), Night), Offset.Zero, Offset(0f, size.height)))
    val c = Offset(size.width * 0.60f, size.height * 0.40f)
    val h = heart(base, c, size.width * 0.98f, 14f)
    drawPath(h, Brush.linearGradient(0f to Color(0xFFFF5CB8), 0.42f to Pink, 1f to Violet, start = Offset(size.width * 0.35f, 0f), end = Offset(size.width * 0.75f, size.height * 0.9f)))
    // A soft light on its upper side.
    clipPath(h) { drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent), Offset(size.width * 0.38f, size.height * 0.14f), size.width * 0.42f), size.width * 0.42f, Offset(size.width * 0.38f, size.height * 0.14f)) }
}

/** C: flat, as cut paper: the two halves of the heart in two tones, over a big soft cookie. */
private fun DrawScope.folded(base: Path) {
    val c = Offset(size.width * 0.5f, size.height * 0.345f)
    drawRect(Color(0xFF17101F))
    val side = size.width * 0.78f
    val cookie = CookieShape.createOutline(androidx.compose.ui.geometry.Size(side, side), layoutDirection, this)
    val p = Path().apply { when (cookie) { is androidx.compose.ui.graphics.Outline.Generic -> addPath(cookie.path); else -> addOval(Rect(0f, 0f, side, side)) }; translate(Offset(c.x - side / 2, c.y - side / 2)) }
    drawPath(p, Brush.linearGradient(listOf(Color(0xFF5B24B8), Color(0xFF8E1A86)), Offset(c.x - side / 2, c.y - side / 2), Offset(c.x + side / 2, c.y + side / 2)))
    val h = heart(base, c, size.width * 0.38f)
    drawPath(h, Color(0xFFFFD9EE))
    clipPath(h) { drawRect(Color(0xFFFF8FCB), Offset(c.x, 0f), androidx.compose.ui.geometry.Size(size.width, size.height)) }
}
