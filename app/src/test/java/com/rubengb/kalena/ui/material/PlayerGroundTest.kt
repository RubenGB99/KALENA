package com.rubengb.kalena.ui.material

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.materialkolor.hct.Hct
import org.junit.Assert.assertTrue
import org.junit.Test

/** The player's ground in the cover's colour (3.15.5): everything reads on it, whatever the cover. */
class PlayerGroundTest {
    private fun contrast(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f) }
    private val seeds = (0 until 360 step 15).flatMap { h -> listOf(12.0, 50.0, 100.0).flatMap { c -> listOf(20.0, 50.0, 90.0).map { t -> Hct.from(h.toDouble(), c, t).toInt() } } } + listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF808080.toInt())

    @Test fun everythingReadsOnIt() {
        for (dark in listOf(true, false)) for (seed in seeds) {
            val plain = CoverScheme.colorScheme(seed, dark = dark, picture = true)
            val g = plain.playerGround(); val s = plain.onPlayerGround()
            val at = "${Integer.toHexString(seed)} dark=$dark"
            for (ground in listOf(g.top, g.middle, g.foot, s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHigh)) {
                assertTrue("text $at ${contrast(s.onSurface, ground)}", contrast(s.onSurface, ground) >= 7f)
                assertTrue("second text $at ${contrast(s.onSurfaceVariant, ground)}", contrast(s.onSurfaceVariant, ground) >= 4.5f)
            }
            assertTrue("buttons $at", contrast(s.onSecondaryContainer, s.secondaryContainer) >= 4.5f)
            // Play, the heart and the bar stand out from the ground they are on.
            for (ground in listOf(g.middle, g.foot)) assertTrue("accent $at ${contrast(s.primary, ground)}", contrast(s.primary, ground) >= 3f)
            assertTrue("chosen $at", contrast(s.onPrimaryContainer, s.primaryContainer) >= 3f)
        }
    }

    @Test fun aGreyCoverStaysGrey() {
        for (seed in listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF808080.toInt())) {
            val top = Hct.fromInt(CoverScheme.colorScheme(seed, picture = true).playerGround().top.toArgb())
            assertTrue("${top.chroma}", top.chroma < 6.0)
        }
    }

    /** Between two songs every colour is on the way at once: none passes through another cover's hue in one step. */
    @Test fun itMovesWithTheSong() {
        val a = CoverScheme.colorScheme(0xFF1E6F50.toInt(), picture = true); val b = CoverScheme.colorScheme(0xFFB02A2A.toInt(), picture = true)
        var before = a.playerGround().top
        for (k in 1..12) {
            val now = lerpScheme(a, b, k / 12f).playerGround().top
            val jump = maxOf(kotlin.math.abs(now.red - before.red), kotlin.math.abs(now.green - before.green), kotlin.math.abs(now.blue - before.blue))
            assertTrue("step $k: $jump", jump < 0.12f); before = now
        }
    }

    /** The theme changing while it is open: little by little too. */
    @Test fun itMovesWithTheTheme() {
        val a = CoverScheme.colorScheme(0xFF1E6F50.toInt(), dark = true, picture = true); val b = CoverScheme.colorScheme(0xFF1E6F50.toInt(), dark = false, picture = true)
        var before = a.playerGround().top
        for (k in 1..12) {
            val now = lerpScheme(a, b, k / 12f).playerGround().top
            assertTrue("step $k", kotlin.math.abs(now.green - before.green) < 0.12f); before = now
        }
    }
}
