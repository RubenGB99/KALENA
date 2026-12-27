package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.selection.selectable
import java.io.File

/** 3.8.5 (Rubén, 17-dic: «el Material nuevo con sus animaciones»): the official pieces moving, frame by frame. */
class MotionDemoShots : MaterialShots() {
    private var frame = 0
    private fun frames(n: Int) = repeat(n) {
        compose.mainClock.advanceTimeBy(16)
        val b = compose.onRoot().captureToImage().asAndroidBitmap()
        File(out, "motion/m_%03d.png".format(frame++)).also { it.parentFile!!.mkdirs() }.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun pieces() {
        assumeTrue(System.getProperty("shots") != null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF4E6B3A.toInt()) {
            var on by remember { mutableStateOf(false) }
            var v by remember { mutableFloatStateOf(30f) }
            var pick by remember { mutableStateOf(0) }
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                androidx.compose.material3.Text("Material 3 Expressive", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                MaterialSwitchLine("Interruptor", null, "El círculo crece al pulsar y al encender", on, true) { on = it }
                MaterialSlider(v, 0f..100f, 0, { v = it }, "Deslizador")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.foundation.layout.Box(Modifier.semantics { contentDescription = "Opción 1" }.selectable(pick == 0) { pick = 0 }) { MaterialRadioDot(pick == 0) }
                    androidx.compose.foundation.layout.Box(Modifier.semantics { contentDescription = "Opción 2" }.selectable(pick == 1) { pick = 1 }) { MaterialRadioDot(pick == 1) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MaterialDialogButton("Reintentar", {})
                    TextButton("Borrar todo", MaterialTheme.colorScheme.primary) {}
                    IconButton48("more_vert", "Más opciones") {}
                }
            }
        }
        frames(10)
        // Press and hold «Reintentar», then let go.
        compose.onNodeWithText("Reintentar").performTouchInput { down(center) }
        frames(18)
        compose.onNodeWithText("Reintentar").performTouchInput { up() }
        frames(18)
        compose.onNodeWithContentDescription("Más opciones").performTouchInput { down(center) }
        frames(18)
        compose.onNodeWithContentDescription("Más opciones").performTouchInput { up() }
        frames(18)
        // The switch: pressed (the handle grows), then on.
        compose.onNodeWithText("Interruptor").performTouchInput { down(center) }
        frames(14)
        compose.onNodeWithText("Interruptor").performTouchInput { up() }
        frames(24)
        // The slider: held and dragged (the handle narrows).
        compose.onNodeWithContentDescription("Deslizador").performTouchInput { down(centerLeft + androidx.compose.ui.geometry.Offset(width * 0.3f, 0f)) }
        frames(10)
        repeat(20) { k -> compose.onNodeWithContentDescription("Deslizador").performTouchInput { moveTo(centerLeft + androidx.compose.ui.geometry.Offset(width * (0.3f + 0.02f * k), 0f)) }; frames(1) }
        compose.onNodeWithContentDescription("Deslizador").performTouchInput { up() }
        frames(18)
        // A choice.
        compose.onNodeWithContentDescription("Opción 2").performTouchInput { down(center); up() }
        frames(20)
    }
}

