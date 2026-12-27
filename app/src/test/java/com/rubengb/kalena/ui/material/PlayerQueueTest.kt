package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The queue inside the player, used badly on purpose (3.16.5; Rubén, 26-dic: «lo veo bien mientras no se buguee»). */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class PlayerQueueTest : MaterialShots() {
    private val open = MutableStateFlow(0)
    private var back: androidx.activity.OnBackPressedDispatcher? = null
    private val ctx = PlaybackContext(ContextType.PLAYLIST, "p", "Favoritas")
    private var moves = 0
    @Suppress("UNCHECKED_CAST")
    private val flow get() = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(container.player) as MutableStateFlow<PlayerUiState>

    private fun frames(n: Int) = repeat(n) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeByFrame() }
    private fun start(songs: Int = 20, current: Int = 3) {
        val q = (0 until songs).map { QueueEntry(it, song("Tema $it", "Artista $it").copy(id = "s$it", albumId = "al"), ctx) }
        flow.value = PlayerUiState(connected = true, current = q[current].song, currentIndex = current, currentContext = ctx, durationMs = 200_000, queue = q, hasNext = true, hasPrevious = true)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            CompositionLocalProvider(LocalQueueRemove provides { i -> flow.value = flow.value.let { s -> s.copy(queue = s.queue.filter { it.index != i }.mapIndexed { k, e -> e.copy(index = k) }) } }, LocalQueueMove provides { a, b ->
                moves++
                flow.value = flow.value.let { s -> s.copy(queue = s.queue.toMutableList().apply { add(b, removeAt(a)) }.mapIndexed { i, e -> e.copy(index = i) }) }
            }) { MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE) }
        }
        repeat(20) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value++ }; frames(90)
        assertTrue("the player is open", has("Cola"))
    }
    private fun has(d: String) = compose.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty()
    private fun at(d: String) = compose.onAllNodesWithContentDescription(d, useUnmergedTree = true).onLast().fetchSemanticsNode().boundsInRoot
    private fun y(t: String) = compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().lastOrNull()?.positionInRoot?.y
    private fun tap(p: Offset) { compose.onRoot().performTouchInput { down(p); up() }; frames(1) }
    private fun button() = at(if (has("Cerrar la cola")) "Cerrar la cola" else "Cola").center
    private fun queueShown() = has("Volver al reproductor")
    private fun openQueue() = openQueueWith("Tema 4")
    private fun openQueueWith(song: String) { tap(button()); frames(60); assertTrue("the queue is open", queueShown()); assertTrue("its songs too", y(song) != null) }
    private fun playerBack() {
        assertTrue("the queue is gone", !queueShown()); assertTrue("no song of it left", !has("Mover Tema 5"))
        assertTrue("the title is back", y("Tema 3") != null || y("Tema 4") != null); assertTrue("the player stays", has("Cola"))
    }

    @Test fun openAndCloseInAHurry() {
        start()
        for (wait in listOf(1, 3, 6, 2, 9, 4, 1, 1, 12, 5)) { tap(button()); frames(wait) }
        frames(90); playerBack(); openQueue(); tap(button()); frames(60); playerBack()
    }
    @Test fun backClosesOnlyTheQueue() { start(); openQueue(); compose.runOnUiThread { back!!.onBackPressed() }; frames(60); playerBack() }
    @Test fun theSmallCoverGoesBack() {
        start(); openQueue()
        tap(at("Volver al reproductor").center)
        frames(60); playerBack()
    }
    /** Where the lyrics, the title and the controls were hidden, a touch is for the list. */
    @Test fun hiddenThingsDoNotAnswer() {
        start(); openQueue()
        val p = compose.onAllNodesWithText("Tema 5", useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot
        compose.onRoot().performTouchInput { down(p.center); repeat(12) { moveBy(Offset(0f, -30f)) }; up() }; frames(40)
        assertTrue("it scrolled", (y("Tema 5") ?: 0f) < p.top - 100f); assertTrue(queueShown())
    }
    @Test fun theSongChangesWithItOpen() {
        start(); openQueue()
        repeat(4) { k -> val s = flow.value; flow.value = s.copy(currentIndex = 4 + k, current = s.queue[4 + k].song); frames(8) }
        frames(90)
        assertTrue("the next one first in sight", has("Mover Tema 8")); assertTrue(queueShown())
        tap(button()); frames(60); assertTrue(!queueShown()); assertTrue("the song now", y("Tema 7") != null)
    }
    /** The queue closes (back) with a song in the hand: nothing stays lifted, the controls are there. */
    @Test fun closedWithASongInTheHand() {
        start(); openQueue(); compose.onRoot().performTouchInput { down(at("Mover Tema 5").center); moveBy(Offset(0f, 50f)) }; frames(20)
        compose.runOnUiThread { back!!.onBackPressed() }; frames(60); compose.onRoot().performTouchInput { up() }; frames(60)
        playerBack(); openQueue(); tap(button()); frames(60); playerBack()
    }
    @Test fun emptiedWithASongInTheHand() {
        start(); openQueue(); compose.onRoot().performTouchInput { down(at("Mover Tema 5").center); moveBy(Offset(0f, 50f)) }; frames(20)
        flow.value = flow.value.let { it.copy(queue = listOf(QueueEntry(0, it.current!!, ctx)), currentIndex = 0) }; frames(30)
        compose.onRoot().performTouchInput { up() }; frames(60)
        assertTrue("the controls came back", has("Cerrar la cola")); assertEquals(0, moves); tap(button()); frames(60); assertTrue(!queueShown())
    }
    /** The player closed with the queue open, half way too, and opened again: the player, whole. */
    @Test fun thePlayerClosesWithItOpen() {
        start()
        for (wait in listOf(60, 6)) {
            tap(button()); frames(wait)
            tap(at("Cerrar el reproductor").center); frames(120)
            compose.runOnIdle { open.value++ }; frames(120)
            playerBack()
        }
        openQueue()
    }
    /** A slow drag down in the list, from where there is no song: the list's, never the player closing. */
    @Test fun aSlowDragDownIsTheLists() {
        start(songs = 6, current = 4); openQueueWith("Tema 5")
        val low = at("Cerrar la cola").top - 460f
        compose.onRoot().performTouchInput { down(Offset(at("Cerrar la cola").center.x, low)) }
        repeat(60) { compose.onRoot().performTouchInput { moveBy(Offset(0f, 3f)) }; frames(1) }
        compose.onRoot().performTouchInput { up() }; frames(90)
        assertTrue("the queue is still there", queueShown()); assertTrue("and the player", has("Cerrar la cola"))
    }
    /** Only Kalena's songs left: their name once. */
    @Test fun onlyAutomaticOnes() {
        start(); flow.value = flow.value.let { s -> s.copy(queue = s.queue.map { e -> if (e.index > 3) e.copy(context = PlaybackContext.Autoplay) else e }) }
        openQueue(); assertEquals(1, compose.onAllNodesWithText("Reproducción automática").fetchSemanticsNodes().size)
    }
    /** ☰ touched and let go: the controls do not even start to leave. */
    @Test fun touchingTheHandleMovesNothing() {
        start(); openQueue(); val before = at("Cerrar la cola")
        compose.onRoot().performTouchInput { down(at("Mover Tema 5").center) }; repeat(12) { frames(1); assertEquals(before, at("Cerrar la cola")) }
        compose.onRoot().performTouchInput { up() }; frames(30); assertEquals(0, moves)
    }
    /** After the queue has been open, a drag down from the cover closes the player as ever. */
    @Test fun afterItTheCoverStillClosesThePlayer() {
        start(); openQueue(); tap(button()); frames(60); playerBack()
        val b = at("Cola"); val from = Offset(b.center.x, b.top * 0.35f)
        compose.onRoot().performTouchInput { down(from) }; repeat(20) { compose.onRoot().performTouchInput { moveBy(Offset(0f, 30f)) }; frames(1) }
        compose.onRoot().performTouchInput { up() }; frames(120)
        assertTrue("the player is closed", !has("Cola"))
    }
    /** Taken out and the queue closed at once: it is gone all the same. */
    @Test fun takenOutAndClosedAtOnce() {
        start(); openQueue(); val t = compose.onAllNodesWithText("Tema 5", useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot
        val from = Offset(at("Mover Tema 5").left - 60f, t.center.y); val wide = from.x - t.left + 200f
        compose.onRoot().performTouchInput { down(from) }; repeat(12) { compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(-wide / 12, 0f)) }; frames(1) }
        compose.onRoot().performTouchInput { advanceEventTime(100); up() }; frames(2)
        tap(at("Cerrar el reproductor").center); frames(150)
        assertTrue("it is gone: ${flow.value.queue.map { it.song.title }}", flow.value.queue.none { it.song.title == "Tema 5" }); assertEquals(19, flow.value.queue.size)
    }
    @Test fun nothingLeftToPlay() {
        start(); openQueue(); flow.value = PlayerUiState(connected = true); frames(60)
        val q = listOf(QueueEntry(0, song("Otra", "Artista").copy(id = "o"), ctx)); flow.value = PlayerUiState(connected = true, current = q[0].song, queue = q, currentIndex = 0, durationMs = 1000); frames(90)
    }
    private fun light(p: Offset): Float { val b = compose.onRoot().captureToImage().asAndroidBitmap(); val c = b.getPixel(p.x.toInt(), p.y.toInt()); b.recycle(); return (android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c)) / 3f }
    /** Let go, its card fades once: it lit up again as it landed (Rubén's video of 27-dic). */
    @Test fun theCardFadesOnlyOnce() {
        start(); openQueue(); val step = y("Tema 5")!! - y("Tema 4")!!; val h = at("Mover Tema 4")
        compose.onRoot().performTouchInput { down(h.center) }; repeat(12) { compose.onRoot().performTouchInput { moveBy(Offset(0f, step / 12)) }; frames(1) }; frames(30)
        compose.onRoot().performTouchInput { up() }
        val seen = (0 until 45).map { frames(1); val r = at("Mover Tema 4"); light(Offset(r.left - 12f, r.center.y)) }
        val low = seen.runningFold(255f) { a, b -> minOf(a, b) }.drop(1); val again = seen.zip(low).maxOf { (a, b) -> a - b }
        assertTrue("lit up again by $again: $seen", again < 4f)
    }
    /** Let go low down, where the controls come back: it ends whole in sight over them. */
    @Test fun leftLowItStaysInSight() {
        start(); openQueue(); val h = at("Mover Tema 5").center; val end = compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom - 140f
        compose.onRoot().performTouchInput { down(h) }; repeat(20) { compose.onRoot().performTouchInput { moveBy(Offset(0f, (end - h.y) / 20)) }; frames(1) }; frames(3)
        compose.onRoot().performTouchInput { up() }; frames(90)
        assertTrue("the controls are back", has("Cerrar la cola")); val r = at("Mover Tema 5"); val bar = at("Cerrar la cola").top
        assertTrue("in sight: $r over $bar", has("Mover Tema 5") && r.height > 40f && r.bottom < bar)
        val still = r.top; frames(30); assertEquals("and still", still, at("Mover Tema 5").top, 1f)
    }
    @Test fun aSongMovedStaysMoved() {
        start(); openQueue(); val step = y("Tema 5")!! - y("Tema 4")!!; val h = at("Mover Tema 4").center
        compose.onRoot().performTouchInput { down(h) }; repeat(20) { compose.onRoot().performTouchInput { moveBy(Offset(0f, step * 2 / 20)) }; frames(1) }
        compose.onRoot().performTouchInput { up() }; frames(90)
        assertEquals(1, moves); assertTrue("Tema 4 under Tema 6", y("Tema 4")!! > y("Tema 6")!!); assertTrue(has("Cerrar la cola"))
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerQueueTabletTest : PlayerQueueTest() { override val tablet = true }
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class PlayerQueueStandingTest : PlayerQueueTest() { override val tablet = true }
/** A small phone with big letters: the least room there is. */
@org.robolectric.annotation.Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
class PlayerQueueSmallTest : PlayerQueueTest()
