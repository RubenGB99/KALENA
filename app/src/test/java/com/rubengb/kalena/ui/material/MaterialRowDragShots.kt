package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rubén, 19-nov: in Material, with «A mano», holding a playlist and dragging it moves it, as in
 * Galaxy. Material's grid is rows of cells in a list: «Uno» held and taken to the second row's last
 * place ends there; the others moved up one.
 */
class MaterialRowDragShots : MaterialShots() {
    @Test fun aHeldPlaylistMovesToWhereItIsLetGo() {
        val names = listOf("Uno", "Dos", "Tres", "Cuatro", "Cinco", "Seis")
        var order by mutableStateOf(names)
        var saved: List<String>? = null
        setMaterial(0xFF3060C0.toInt()) {
            val list = rememberLazyListState()
            val drag = rememberMaterialRowDrag(
                list,
                onMove = { from, to -> order = order.toMutableList().apply { add(indexOf(to), removeAt(indexOf(from))) } },
                onEnd = { saved = order },
                canMoveOver = { true },
            )
            LazyColumn(Modifier.materialDragArea(drag), state = list) {
                items(2, key = { "r$it" }) { r ->
                    val up = (0 until 3).any { c -> order[r * 3 + c] == drag.dragging }
                    Row(Modifier.zIndex(if (up) 1f else 0f).fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (c in 0 until 3) {
                            val n = order[r * 3 + c]
                            Box(Modifier.weight(1f).materialDraggable(drag, n, true)) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF6A5AE0)), contentAlignment = Alignment.Center) {
                                    Text(n, color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val from = compose.onNodeWithText("Uno").fetchSemanticsNode().boundsInRoot
        val to = compose.onNodeWithText("Seis").fetchSemanticsNode().boundsInRoot
        compose.onNodeWithText("Uno").performTouchInput {
            down(center)
            advanceEventTime(800)
            val steps = 30
            for (i in 1..steps) {
                moveBy(androidx.compose.ui.geometry.Offset((to.center.x - from.center.x) / steps, (to.center.y - from.center.y) / steps))
                advanceEventTime(16)
            }
            up()
        }
        compose.waitForIdle()
        if (System.getProperty("shots") != null) shot("material_mover_playlist")
        assertEquals(listOf("Dos", "Tres", "Cuatro", "Cinco", "Seis", "Uno"), saved)
    }
}
