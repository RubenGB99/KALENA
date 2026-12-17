package com.rubengb.kalena.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Rubén, 17-dic (a video: one swipe «A la cola» put Golden in the queue dozens of times): one
 * swipe past the line does its action once, however the box settles afterwards.
 */
class SongSwipeOnceTest : com.rubengb.kalena.ui.material.MaterialShots() {
    @Test fun oneSwipeQueuesOnce() {
        var queued = 0
        setMaterial(0xFFB4635A.toInt()) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) {
            SongSwipe(song("Golden", "Harry Styles"), isFavorite = false, onQueue = { queued++ }, onToggleFavorite = null) {
                Box(Modifier.fillMaxWidth().height(64.dp).testTag("row"))
            }
            }
        }
        compose.onNodeWithTag("row").performTouchInput { swipeRight(startX = left + 10f, endX = right - 10f, durationMillis = 400) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertEquals(1, queued)
    }

    /** The same in the queue: one swipe to the left takes one song out, not the ones after it too. */
    @Test fun oneSwipeRemovesOnce() {
        var removed = 0
        setMaterial(0xFFB4635A.toInt()) {
            androidx.compose.foundation.layout.Box(Modifier.testTag("q")) {
                com.rubengb.kalena.ui.material.QueueRow(song("Golden", "Harry Styles"), onClick = {}, onMore = {}, onRemove = { removed++ })
            }
        }
        compose.onNodeWithTag("q").performTouchInput { swipeLeft(startX = right - 10f, endX = left + 10f, durationMillis = 400) }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        assertEquals(1, removed)
    }
}
