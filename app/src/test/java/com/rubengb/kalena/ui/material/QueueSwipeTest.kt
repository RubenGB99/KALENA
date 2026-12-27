package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Taking songs out by swiping, as in Rubén's video of Apple Music (26-dic, 21:18). */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class QueueSwipeTest : MaterialShots() {
    private val songs = mutableStateOf((0 until 8).map { "Tema $it" })
    private var taken = mutableListOf<String>()
    private var played = 0
    private fun open() {
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
                items(songs.value.size, key = { songs.value[it] }) { i -> val t = songs.value[i]
                    QueueRow(song(t, "Artista"), plain = true, onClick = { played++ }, onMore = {}, onRemove = { taken += t; songs.value -= t }, handle = Modifier)
                }
            }
        }
        frames(20)
    }
    private fun frames(n: Int) = repeat(n) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeByFrame() }
    private fun y(t: String) = compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
    private fun x(t: String) = compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().first().positionInRoot.x
    private fun swipe(t: String, by: Float) {
        compose.onRoot().performTouchInput { down(Offset(600f, y(t)!! + 20f)) }
        repeat(20) { compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(by / 20, 0f)) }; frames(1) }
        compose.onRoot().performTouchInput { advanceEventTime(100); up() }
    }
    private fun button() = compose.onAllNodesWithContentDescription("Quitar").fetchSemanticsNodes().firstOrNull()?.boundsInRoot
    private fun tap(p: Offset) { compose.onRoot().performTouchInput { down(p); up() } }

    @Test fun aShortSwipeShowsTheButton() {
        open(); val at = x("Tema 2"); swipe("Tema 2", -150f); frames(50)
        assertEquals("nothing taken yet", 0, taken.size); assertTrue("moved aside", x("Tema 2") < at - 100f); assertTrue("the button", button()!!.width > 80f)
        tap(button()!!.center); val below = y("Tema 3")!!; var last = below
        repeat(60) { frames(1); val now = y("Tema 3")!!; assertTrue("it jumped ${last - now}", last - now in -1f..40f); last = now }
        assertEquals(listOf("Tema 2"), taken); assertTrue("they come up", last < below - 100f)
    }
    @Test fun aLongSwipeTakesItOut() { open(); swipe("Tema 2", -560f); frames(60); assertEquals(listOf("Tema 2"), taken); assertTrue(y("Tema 2") == null) }
    @Test fun aTouchPutsItBack() {
        open(); val at = x("Tema 2"); swipe("Tema 2", -150f); frames(50); tap(Offset(200f, y("Tema 2")!! + 20f)); frames(50)
        assertEquals(at, x("Tema 2"), 1f); assertEquals("it does not play", 0, played); assertEquals(0, taken.size); assertTrue(button() == null)
    }
    @Test fun onlyOneAtATime() {
        open(); val at = x("Tema 2"); swipe("Tema 2", -150f); frames(50); swipe("Tema 4", -150f); frames(50)
        assertEquals(at, x("Tema 2"), 1f); assertTrue(x("Tema 4") < at - 100f)
    }
    /** In the player's own queue, with a history and few left: the list does not slide down as one goes; and it goes even with the list flung away at once. */
    @Test fun inTheQueueItself() {
        val ctx = com.rubengb.kalena.domain.model.PlaybackContext(com.rubengb.kalena.domain.model.ContextType.PLAYLIST, "p", "Favoritas")
        val st = mutableStateOf((0 until 30).map { com.rubengb.kalena.player.QueueEntry(it, song(if (it == 27) "Tema 26" else "Tema $it", "Artista").copy(id = if (it == 27) "s26" else "s$it"), ctx) }.let { q -> com.rubengb.kalena.player.PlayerUiState(current = q[24].song, queue = q, currentIndex = 24, currentContext = ctx) })
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            androidx.compose.runtime.CompositionLocalProvider(LocalQueueRemove provides { i -> taken += st.value.queue[i].song.title; st.value = st.value.copy(queue = st.value.queue.filter { it.index != i }.mapIndexed { k, e -> e.copy(index = k) }, currentIndex = st.value.currentIndex - if (i < st.value.currentIndex) 1 else 0) }) {
                androidx.compose.foundation.layout.BoxWithConstraints { MaterialQueuePane(st.value, st.value.current!!, Modifier.fillMaxSize(), modesBelow = true, heart = false, sheets = androidx.compose.material3.MaterialTheme.colorScheme, onHeld = {}, tallest = maxHeight, tall = { false }, resting = maxHeight, onList = {}) }
            }
        }
        frames(30); val first = y("Tema 25")!!
        // «Tema 26» is there twice, one after the other.
        assertEquals(2, compose.onAllNodesWithText("Tema 26", useUnmergedTree = true).fetchSemanticsNodes().size)
        swipe("Tema 26", -560f); repeat(70) { frames(1); assertEquals("the list slid", first, y("Tema 25")!!, 1f) }
        assertEquals(listOf("Tema 26"), taken); assertEquals("the other is still there, whole", 1, compose.onAllNodesWithText("Tema 26", useUnmergedTree = true).fetchSemanticsNodes().size)
        assertTrue(y("Tema 28")!! - y("Tema 26")!! > 100f)
        swipe("Tema 28", -560f); frames(4)
        repeat(5) { compose.onRoot().performTouchInput { down(Offset(300f, 600f)); repeat(6) { advanceEventTime(8); moveBy(Offset(0f, 150f)) }; up() }; frames(4) }
        frames(120); assertEquals(listOf("Tema 26", "Tema 28"), taken)
    }
    /** Past half way and thrown back: it stays. */
    @Test fun thrownBackItStays() {
        open(); val at = x("Tema 2"); compose.onRoot().performTouchInput { down(Offset(700f, y("Tema 2")!! + 20f)) }
        repeat(20) { compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(-32f, 0f)) }; frames(1) }
        repeat(8) { compose.onRoot().performTouchInput { advanceEventTime(8); moveBy(Offset(20f, 0f)) }; frames(1) }
        compose.onRoot().performTouchInput { up() }; frames(80); assertEquals(0, taken.size); assertTrue(x("Tema 2") >= at - 150f)
    }
    /** Several, one after the other, in a hurry. */
    @Test fun severalInARow() { open(); for (t in listOf("Tema 1", "Tema 2", "Tema 3")) { swipe(t, -560f); frames(40) }; frames(40); assertEquals(listOf("Tema 1", "Tema 2", "Tema 3"), taken); assertTrue(y("Tema 0") != null && y("Tema 4") != null) }
}
