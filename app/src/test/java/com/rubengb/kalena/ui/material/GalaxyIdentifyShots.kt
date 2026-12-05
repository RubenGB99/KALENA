package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.identify.GalaxyIdentifyButton
import com.rubengb.kalena.ui.identify.GalaxyIdentifyGlows
import com.rubengb.kalena.ui.identify.GlowAnchor
import com.rubengb.kalena.ui.identify.GlowMood
import com.rubengb.kalena.ui.identify.glowOrigin
import com.rubengb.kalena.ui.theme.Sonora
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 3.6.25, for Jorge (it is Galaxy's look): Identificar with Galaxia's glows instead of the green
 * waves. Phone: frame by frame (every 33 ms, a video is made of them) — at rest, listening (the
 * microphone louder and quieter), working the song out, found (the cover's colours), back to rest.
 * Tablet: the same moments as stills.
 */
open class GalaxyIdentifyShots : MaterialShots() {
    private var phase by mutableIntStateOf(0)
    private var level by mutableFloatStateOf(0f)

    /** A cover's glows (a blue and violet one, as Short n' Sweet's): what «found» turns to. */
    private val cover = listOf(Color(0xFF3F6FA8), Color(0xFF6B4E9A), Color(0xFF2F7F8F))

    private fun stage() {
        compose.mainClock.autoAdvance = false
        setGalaxy {
            val anchor = remember { GlowAnchor() }
            var origin by remember { mutableStateOf(Offset.Zero) }
            val orb = if (tablet) 230.dp else 150.dp
            Box(Modifier.fillMaxSize()) {
                GalaxyIdentifyGlows(
                    mood = when (phase) { 1 -> GlowMood.LISTENING; 2 -> GlowMood.WORKING; 3 -> GlowMood.FOUND; else -> GlowMood.REST },
                    level = level,
                    found = cover.takeIf { phase == 3 },
                    centre = { anchor.button?.center?.minus(origin) },
                    radius = { (anchor.button?.width ?: 0f) / 2f },
                    reduceMotion = false,
                    modifier = Modifier.matchParentSize().glowOrigin { origin = it },
                )
                Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    GalaxyIdentifyButton(
                        active = phase == 1 || phase == 2, canStart = phase == 0 || phase == 3, level = level,
                        orbSize = orb, anchor = anchor, onTap = {},
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        when (phase) { 0 -> "Toca para identificar"; 1 -> "Escuchando…"; 2 -> "Buscando la canción…"; else -> "Espresso · Sabrina Carpenter" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = Sonora.colors.textPrimary,
                    )
                }
            }
        }
        repeat(5) { compose.mainClock.advanceTimeBy(100) }
    }

    private fun music(i: Int) = (0.45f + 0.35f * kotlin.math.sin(i / 4f) + 0.15f * kotlin.math.sin(i / 1.7f)).coerceIn(0f, 1f)

    @Test fun frames() {
        assumeTrue(System.getProperty("shots") != null && !tablet)
        stage()
        var n = 0
        fun frames(count: Int, each: (Int) -> Unit = {}) = repeat(count) { i -> each(i); compose.mainClock.advanceTimeBy(33); shot("gid_%03d".format(n++)) }
        frames(15)
        phase = 1
        frames(120) { i -> level = music(i) }
        level = 0f
        phase = 2
        frames(45)
        phase = 3
        frames(60)
        phase = 0
        frames(40)
    }

    @Test fun stills() {
        assumeTrue(System.getProperty("shots") != null)
        stage()
        val tab = if (tablet) "_tab" else ""
        shot("galaxy_identificar_reposo$tab")
        phase = 1
        repeat(40) { i -> level = music(i); compose.mainClock.advanceTimeBy(33) }
        level = 0.95f
        repeat(8) { compose.mainClock.advanceTimeBy(33) }
        shot("galaxy_identificar_escuchando_fuerte$tab")
        level = 0.1f
        repeat(10) { compose.mainClock.advanceTimeBy(33) }
        shot("galaxy_identificar_escuchando_bajo$tab")
        level = 0f
        phase = 3
        repeat(40) { compose.mainClock.advanceTimeBy(33) }
        shot("galaxy_identificar_encontrada$tab")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyIdentifyTabletShots : GalaxyIdentifyShots() {
    override val tablet = true
}
