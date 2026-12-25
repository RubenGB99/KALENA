package com.rubengb.kalena.ui.material

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import kotlinx.coroutines.flow.first

/** The songs of a list with their heart; not in «Favoritas», where all of them are (Rubén, 25-dic). */
internal val LocalHeartMarks = staticCompositionLocalOf { true }

/** «Favoritas»' colour, for its page's accents. */
internal const val FAVORITES_SEED = 0xFFC2338F.toInt()

private val Violet = Color(0xFF7B2FF7)
private val Pink = Color(0xFFF107A3)
private val Night = Color(0xFF120A1C)
private const val HEART = "M12 21.35L10.55 20.03C5.4 15.36 2 12.28 2 8.5C2 5.42 4.42 3 7.5 3C9.24 3 10.91 3.81 12 5.09C13.09 3.81 14.76 3 16.5 3C19.58 3 22 5.42 22 8.5C22 12.28 18.6 15.36 13.45 20.04L12 21.35Z"
private const val ECHOES = 7
private const val OPEN_MS = 1_100

/**
 * «Favoritas»' picture (3.14.5; Rubén, 25-dic: «la 1 pero reformada la imagen, que pegue más con el
 * diseño actual», and of three, «A»): a white heart with others going out of it in fine lines, as
 * sound, from pink to violet to the dark of the page. As the page opens they go out one after
 * another, once, and stay still.
 */
@Composable
internal fun FavoritesArt(modifier: Modifier, /** Whether the echoes went out already: kept by the page, which takes the picture away while it is out of sight. */ kept: androidx.compose.runtime.MutableState<Boolean> = rememberSaveable { mutableStateOf(false) }, /** Its card in Biblioteca: still. */ moving: Boolean = true,
    /** 0: as on its card, the heart in the middle and bigger; 1: as on its page, over the texts. Its page goes from one to the other as it opens out of its card. */
    place: (() -> Float)? = null,
    /** How far out the echoes are, told from outside (the picture travelling between card and page). */
    echoes: (() -> Float)? = null,
    /** In Biblioteca's panel (tablet), which dissolves at its right: the heart clear of it. */
    pane: Boolean = false,
) {
    val open = com.rubengb.kalena.ui.navigation.LocalPageOpen.current
    val base = remember { PathParser().parsePathString(HEART).toPath() }
    val still = !moving || com.rubengb.kalena.ui.theme.Sonora.visual.reduceMotion
    var played by kept
    val out = remember { Animatable(if (still || played) 1f else 0f) }
    LaunchedEffect(Unit) {
        // Once the page has begun to open: until then the picture that travels from its card is over it.
        androidx.compose.runtime.snapshotFlow { still || open() >= 0.4f }.first { it }
        played = true; if (out.value < 1f) out.animateTo(1f, tween(OPEN_MS, easing = LinearEasing)) }
    Canvas(modifier.background(Night).clipToBounds()) {
        // Closed round its cover, the picture that travels is over it: nothing to draw here.
        if (moving && open() <= 0f) return@Canvas
        // On its page over the texts; on its card, with nothing under it, in the middle and bigger.
        // (In its place before the page's shade is over it.)
        val at = ((place ?: { if (moving) open() else 0f })() / 0.45f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        val c = if (pane) Offset(size.width * 0.41f, size.height * 0.42f) else Offset(size.width * 0.5f, size.height * (0.49f - 0.155f * at))
        val big = if (pane) 0.31f else 0.38f - 0.11f * at
        val gone = echoes?.invoke() ?: out.value
        drawRect(Brush.radialGradient(listOf(Color(0xFF3A1252), Night), c, size.width * 0.75f))
        // The heart [width] across with its middle at c (24 × 24, 20 across, its middle at 12, 11.6).
        fun heart(width: Float, color: Color, line: Float? = null) {
            val k = width / 20f
            if (k <= 0f || color.alpha <= 0f) return
            withTransform({ translate(c.x - 12f * k, c.y - 11.6f * k); scale(k, k, Offset.Zero) }) {
                drawPath(base, color, style = if (line == null) androidx.compose.ui.graphics.drawscope.Fill else Stroke(line / k, join = StrokeJoin.Round))
            }
        }
        for (n in ECHOES downTo 1) {
            // Each starts a little after the one inside it, from the heart to its place.
            val t = ((gone * (1f + STAGGER * (ECHOES - 1)) - STAGGER * (n - 1))).coerceIn(0f, 1f).let { 1f - (1f - it) * (1f - it) * (1f - it) }
            val far = n / ECHOES.toFloat()
            val tone = lerp(Pink, Violet, far)
            val width = size.width * (big + (0.17f * n - 0.01f) * t)
            heart(width, tone.copy(alpha = (0.10f + 0.12f * (1 - far)) * t))
            heart(width, tone.copy(alpha = (0.75f * (1 - far) + 0.10f) * t), size.width * 0.006f)
        }
        heart(size.width * big, Color.White)
    }
}

private const val STAGGER = 0.14f
