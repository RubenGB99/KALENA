package com.rubengb.kalena.ui.material

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.unit.dp

internal object CoverDissolve {
    /**
     * Whether this phone can do the blur that grows (Compose 1.13's, Android 13 and later), tried once
     * and not taken for granted: it is a small program its graphics compile, and one that could not be
     * compiled would close Kalena while drawing. (The tests' Android cannot: robolectric#9691.)
     */
    val blurs: Boolean by lazy {
        android.os.Build.VERSION.SDK_INT >= 33 && runCatching {
            BlurRadiusSpec.verticalGradient(listOf(BlurStop(0f, 0.dp), BlurStop(0.6f, 0.dp), BlurStop(1f, 8.dp)))
                .createRenderEffect(androidx.compose.ui.geometry.Size(64f, 64f), androidx.compose.ui.unit.Density(2f), androidx.compose.ui.graphics.TileMode.Clamp).asAndroidRenderEffect()
        }.isSuccess
    }
    /** For the captures: something that looks the same where the real one cannot be drawn. */
    var standIn: ((begin: Float, end: Float, radius: androidx.compose.ui.unit.Dp) -> Modifier)? = null
}

/**
 * The player's cover from edge to edge, going into the page at its foot (3.15.0; Rubén, 25-dic: «la
 * portada que ocupe toda la parte de arriba»): it blurs little by little and the page's colour comes
 * over it, with a shade at the top for the clock and the bar. In the tablet's whole screen ([wide]
 * 1) it goes at its right too, and sooner at its foot, where the title is.
 *
 * The cover flying from the mini-player wears it as well, by [amount], so it lands already as it
 * stays: [window] is the part of it that shows (0 … 1) and [scale] how big it is drawn.
 * (The blur needs Android 13; before, the colour alone.)
 */
internal fun Modifier.coverDissolve(
    ground: Color, wide: () -> Float = { 0f }, amount: () -> Float = { 1f }, scale: () -> Float = { 1f }, window: () -> Rect = { Whole },
): Modifier = drawWithContent {
    drawContent()
    val a = amount().coerceIn(0f, 1f)
    if (a <= 0f) return@drawWithContent
    val k = wide().coerceIn(0f, 1f)
    val w = window()
    val top = w.top * size.height; val high = w.height * size.height
    val left = w.left * size.width; val across = w.width * size.width
    fun mix(phone: Float, tablet: Float) = phone + (tablet - phone) * k
    val d = density / scale().coerceAtLeast(0.01f)
    // (In the tablet's whole screen the bar goes on past the cover: its shade is the page's own colour,
    // so the clock and the bar read the same all along, in the light theme too.)
    val shade = androidx.compose.ui.graphics.lerp(Color.Black, ground, k)
    drawRect(
        Brush.verticalGradient(0f to shade.copy(alpha = mix(0.55f, 0.72f) * a), 0.45f to shade.copy(alpha = mix(0.42f, 0.5f) * a), 1f to shade.copy(alpha = 0f), // (A part of the cover, so on the way it is as much of it as in its place.)
            startY = top, endY = top + high * mix(0.34f, 0.26f)),
    )
    val none = ground.copy(alpha = 0f)
    // A little past its edges: half a pixel of it showed at its foot.
    val past = 2f * d
    val from = Offset(-past, -past); val all = androidx.compose.ui.geometry.Size(size.width + past * 2, size.height + past * 2)
    if (k > 0f) drawRect(Brush.horizontalGradient(0.7f to none, 0.88f to ground.copy(alpha = 0.7f * a * k), 1f to ground.copy(alpha = a * k), startX = left, endX = left + across), from, all)
    drawRect(
        Brush.verticalGradient(mix(0.7f, 0.46f) to none, mix(0.89f, 0.68f) to ground.copy(alpha = 0.66f * a), mix(1f, 0.96f) to ground.copy(alpha = a), startY = top, endY = top + high),
        from, all,
    )
}.growingBlur(
    // Only its last part: the cover itself stays sharp.
    begin = { window().let { it.top + it.height * (0.8f + (0.6f - 0.8f) * wide().coerceIn(0f, 1f)) } },
    end = { window().let { it.top + it.height * (1f + (0.88f - 1f) * wide().coerceIn(0f, 1f)) } },
    // (By steps: on the way each strength is another program for the graphics.)
    amount = { (((amount() - 0.5f) / 0.5f).coerceIn(0f, 1f) * 12f).toInt() / 12f / scale().coerceAtLeast(0.01f) },
)

/**
 * A picture that blurs little by little from [begin] to [end] (0 … 1, down it), as it goes into the
 * page: the player's cover and the headers of albums, playlists, genres and artists (3.15.0).
 */
internal fun Modifier.growingBlur(begin: () -> Float = { 0.8f }, end: () -> Float = { 1f }, amount: () -> Float = { 1f }): Modifier = then(
    if (!CoverDissolve.blurs) CoverDissolve.standIn?.invoke(begin(), end(), 22.dp) ?: Modifier
    else Modifier.blur {
        val a = amount()
        if (a > 0f) {
            val r = 22.dp * a
            blurRadiusSpec = BlurRadiusSpec.verticalGradient(listOf(BlurStop(0f, 0.dp), BlurStop(begin(), 0.dp), BlurStop(end(), r), BlurStop(1f, r)))
        }
    },
)

private val Whole = Rect(0f, 0f, 1f, 1f)
