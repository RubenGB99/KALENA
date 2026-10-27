package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Inmersivo's queue (reform of 27-oct, §7): holding a row moves it, as its handle does; held and
 * let go without moving, it opens the song's options instead.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class HoldToMoveTest {
    @get:Rule val compose = androidx.compose.ui.test.junit4.createComposeRule()

    private var held = 0
    private val moves = mutableListOf<Pair<Any, Any>>()
    private var ends = 0

    private fun list() {
        compose.setContent {
            val state = rememberLazyListState()
            val reorder = rememberListReorder(state, onMove = { from, to -> moves += from to to }, onEnd = { ends++ })
            LazyColumn(state = state) {
                items(listOf("a", "b", "c", "d"), key = { it }) { key ->
                    Text(
                        key,
                        Modifier.fillMaxWidth().height(60.dp).testTag(key).reorderHandle(reorder, key, onHold = { held++ }),
                    )
                }
            }
        }
    }

    @Test fun heldAndLetGoOpensOptions() {
        list()
        compose.onNodeWithTag("b").performTouchInput { longClick() }
        compose.waitForIdle()
        assertEquals(1, held)
        assertTrue("Nothing moved", moves.isEmpty())
    }

    @Test fun heldAndDraggedMovesWithoutOptions() {
        list()
        compose.onNodeWithTag("a").performTouchInput {
            down(center)
            advanceEventTime(1_000)
            // Down past the next two rows, in small steps as a finger does.
            repeat(30) { moveBy(androidx.compose.ui.geometry.Offset(0f, 12f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals("No options when it moved", 0, held)
        assertTrue("It moved over the rows below: $moves", moves.isNotEmpty() && moves.first().first == "a")
        assertEquals(1, ends)
    }
}
