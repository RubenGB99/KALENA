package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.ui.navigation.OFFLINE_CHIP
import com.rubengb.kalena.ui.navigation.OfflineChip
import org.junit.Test

/** Rubén, 21:31: «Sin conexión · Usando lo guardado», with its capital and in Material. */
class OfflineChipShots : MaterialShots() {
    @Test fun offlineChip() {
        setMaterial(0xFFB4635A.toInt()) {
            Column(Modifier.fillMaxSize().padding(top = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Top) {
                OfflineChip(true)
            }
        }
        compose.onNodeWithText("Sin conexión · Usando lo guardado").assertIsDisplayed()
        assert(OFFLINE_CHIP.contains("· Usando"))
        shot("offline_chip")
    }
}
