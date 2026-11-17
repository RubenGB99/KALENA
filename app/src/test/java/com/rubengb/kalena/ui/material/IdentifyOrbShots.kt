package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.identify.IdentifyIcon
import com.rubengb.kalena.ui.identify.IdentifyIconFilled
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Jorge, 17-nov (3.2.1): Identificar's animations in Material, frame by frame (every 33 ms, a video
 * is made of them): at rest, listening (the microphone louder and quieter), working the song out.
 */
@org.robolectric.annotation.Config(qualifiers = "w360dp-h440dp-hdpi")
class IdentifyOrbShots : MaterialShots() {
    @Test fun frames() {
        assumeTrue(System.getProperty("shots") != null)
        var phase by mutableIntStateOf(0)
        var level by mutableFloatStateOf(0f)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) {
            AsTab {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    MaterialIdentifyOrb(
                        listening = phase == 1, working = phase == 2, level = level, canStart = phase == 0, reduceMotion = false,
                        orbSize = 140.dp, icon = IdentifyIcon, iconActive = IdentifyIconFilled, onTap = {},
                    )
                    Text(
                        when (phase) { 0 -> "Toca para identificar"; 1 -> "Escuchando…"; else -> "Buscando la canción…" },
                        style = androidx.compose.material3.MaterialTheme.typography.headlineSmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        repeat(5) { compose.mainClock.advanceTimeBy(100) }
        var n = 0
        fun frames(count: Int, each: (Int) -> Unit = {}) = repeat(count) { i -> each(i); compose.mainClock.advanceTimeBy(33); shot("id_%03d".format(n++)) }
        frames(15)
        phase = 1
        // A song playing: the level going up and down as music does.
        frames(110) { i -> level = (0.45f + 0.35f * kotlin.math.sin(i / 4f) + 0.15f * kotlin.math.sin(i / 1.7f)).coerceIn(0f, 1f) }
        phase = 2
        frames(60)
        phase = 0
        frames(30)
    }
}
