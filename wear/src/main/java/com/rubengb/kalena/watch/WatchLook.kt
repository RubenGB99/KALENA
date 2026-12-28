package com.rubengb.kalena.watch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em

/**
 * The watch in the phone's Material of now (Rubén, 28-dic: «renovar todo al Material actual»; of the
 * three proposals, the 2: the whole cover, melting into its colour). Everything that is not
 * Galaxy, which is Jorge's and stays as it was: the shared screens ask [material] and nothing else.
 */
object WatchLook {
    /** The phone is not in the Galaxy style. */
    var material by mutableStateOf(false)
        private set

    /** The colours of the cover that plays. */
    var tones by mutableStateOf(tonesOf(null, null))
        private set

    fun set(galaxy: Boolean, artColor: Int?, accent: Int?) {
        material = !galaxy
        val next = tonesOf(artColor, accent)
        if (next != tones) tones = next
    }
}

/** A cover's colours, as the phone's player has them: [ground] and [deep] behind, [tone] for what is touched, its [ink] on it. */
data class CoverTones(val ground: Color, val deep: Color, val tone: Color, val ink: Color)

/** For a cover known to have no colour of its own. */
internal val GREY = 0xFF808080.toInt()

/** From the cover's colour and, when the phone says it, its progress bar's; with neither, Kalena's teal. */
fun tonesOf(artColor: Int?, accent: Int?): CoverTones {
    val base = artColor ?: accent ?: 0xFF3D7F7E.toInt()
    val hsv = hsvOf(Color(base))
    // A grey, black or white cover: greys, never a colour made up out of its noise.
    val grey = hsv[1] < 0.12f || hsv[2] < 0.06f
    val s = if (grey) 0f else (hsv[1] * 0.95f).coerceIn(0.35f, 0.68f)
    // Yellows and greens look lighter than blues at the same value: a little darker, for the white text on them.
    val ground = Color.hsv(hsv[0], s, if (grey) 0.24f else 0.42f).let { c -> if (c.luminance() > 0.075f) lerp(c, Color.Black, 0.3f) else c }
    val deep = Color.hsv(hsv[0], if (grey) 0f else (s * 1.05f).coerceAtMost(1f), if (grey) 0.07f else 0.13f)
    val from = accent?.let { Color(it) } ?: if (grey) Color(0xFFDDDDDD) else Color.hsv(hsv[0], (s * 0.6f).coerceAtMost(0.42f), 1f)
    // Always clear enough to be read on black, and for its ink to be read on it.
    var tone = from.copy(alpha = 1f)
    var i = 0
    while (tone.luminance() < 0.42f && i++ < 8) tone = lerp(tone, Color.White, 0.18f)
    val t = hsvOf(tone)
    val ink = Color.hsv(t[0], if (t[1] < 0.06f) 0f else 0.75f, if (t[1] < 0.06f) 0.1f else 0.26f)
    return CoverTones(ground, deep, tone, ink)
}

private fun hsvOf(c: Color): FloatArray {
    val max = maxOf(c.red, c.green, c.blue)
    val min = minOf(c.red, c.green, c.blue)
    val d = max - min
    val h = when {
        d < 0.0001f -> 0f
        max == c.red -> 60f * (((c.green - c.blue) / d) % 6f)
        max == c.green -> 60f * ((c.blue - c.red) / d + 2f)
        else -> 60f * ((c.red - c.green) / d + 4f)
    }
    return floatArrayOf((h + 360f) % 360f, if (max <= 0f) 0f else d / max, max)
}

/** The phone's typeface in Material since 3.9.0 (Bricolage Grotesque). */
val MaterialFont = FontFamily(
    Font(R.font.bricolage_grotesque_regular, FontWeight(400)),
    Font(R.font.bricolage_grotesque_medium, FontWeight(500)),
    Font(R.font.bricolage_grotesque_semibold, FontWeight(600)),
    Font(R.font.bricolage_grotesque_bold, FontWeight(700)),
    Font(R.font.bricolage_grotesque_extrabold, FontWeight(800)),
)

fun materialStyle(size: TextUnit, weight: Int): TextStyle =
    TextStyle(fontFamily = MaterialFont, fontWeight = FontWeight(weight), fontSize = size, letterSpacing = if (weight >= 700) (-0.02).em else 0.em)
