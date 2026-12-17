package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assume.assumeTrue
import org.junit.Test

/** 3.8.5 (Rubén, 17-dic): the empty lyrics side of the tablet's whole-screen player, as it is drawn. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PaneEmptyShots : MaterialShots() {
    override val tablet = true

    @Test fun noLyrics() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3F51B5.toInt()) {
            Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
                Box(Modifier.padding(24.dp).size(580.dp, 620.dp).clip(RoundedCornerShape(28.dp)).background(Color.Black.copy(alpha = 0.32f))) {
                    MaterialPaneEmpty("lyrics", "Esta canción no tiene letra", "No hay letra ni en tu servidor ni en internet.", Modifier.align(Alignment.Center), titleColor = Color.White, helpColor = Color.White.copy(alpha = 0.7f))
                }
            }
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("sin_letra")
    }
}
