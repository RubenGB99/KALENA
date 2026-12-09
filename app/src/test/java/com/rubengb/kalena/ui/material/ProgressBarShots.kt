package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.settings.ProgressStyle
import com.rubengb.kalena.ui.player.ProgressTrack
import com.rubengb.kalena.ui.theme.barTones
import org.junit.Assume.assumeTrue
import org.junit.Test

/** 3.6.60 (Jorge, 9-dic: «que la del reproductor sea igual» que la de la notificación): Galaxy's bar with three covers' colours. */
class ProgressBarShots : MaterialShots() {
    @Test fun galaxyBars() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setGalaxy {
            Column(
                Modifier.fillMaxSize().background(Color(0xFF2A1A1A)).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                listOf(0xFFE07040.toInt(), 0xFF2E6BE0.toInt(), 0xFFC03080.toInt(), 0xFFE8C020.toInt(), 0xFF30B050.toInt(), 0xFF808080.toInt()).forEach { rgb ->
                    ProgressTrack(
                        ProgressStyle.CLASSIC, 0.42f, Color(rgb), dragging = false, playing = true,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        galaxy = barTones(emptyList(), rgb).map { Color(it) },
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(2_000)
        shot("barra_galaxy")
    }
}
