package com.rubengb.kalena.watch

import androidx.activity.ComponentActivity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.rubengb.kalena.wearlink.WearState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Inmersivo's screens are separate (Rubén, 24-oct): a swipe goes straight from the controls to
 * the whole cover and back, and from the controls up to the start; never left halfway.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w226dp-h226dp-round-watch-340dpi")
class ImmersivePagesTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun swipesTurnWholePages() {
        val page = mutableStateOf(ImmersivePage.CONTROLS)
        val ui = WatchUi(
            state = WearState(songId = "s", title = "Canción", artist = "Artista", isPlaying = true, durationMs = 200_000),
            stateAt = System.currentTimeMillis(),
        )
        compose.setContent {
            WatchTheme {
                MainScreen(
                    ui = ui, list = rememberLazyListState(), onControl = {}, onSeek = {}, onOutput = {}, onQueue = {}, onSave = {},
                    onSearch = {}, onLibrary = {}, onOpen = {}, onRetry = {}, page = page,
                )
            }
        }
        compose.onNodeWithContentDescription("Anterior").assertExists()
        compose.onRoot().performTouchInput { swipeDown(startY = centerY - 60f, endY = centerY + 60f) }
        compose.waitForIdle()
        assertEquals(ImmersivePage.COVER, page.value)
        compose.onRoot().performTouchInput { swipeUp(startY = centerY + 60f, endY = centerY - 60f) }
        compose.waitForIdle()
        assertEquals(ImmersivePage.CONTROLS, page.value)
        compose.onRoot().performTouchInput { swipeUp(startY = centerY + 150f, endY = centerY + 30f) }
        compose.waitForIdle()
        assertEquals(ImmersivePage.START, page.value)
        compose.onNodeWithContentDescription("Inicio").assertExists()
    }
}
