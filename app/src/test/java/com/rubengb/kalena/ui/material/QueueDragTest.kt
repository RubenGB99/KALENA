package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Moving songs in the queue as Apple Music's (Rubén, 26-dic: «va bugueada al mover canciones»),
 * measured frame by frame with a finger on the ☰: the song under the finger all the time, the rest
 * still, and once let go it stays where it was left.
 */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class QueueDragTest : MaterialShots() {
    private val album = PlaybackContext(ContextType.ALBUM, "a", "Álbum")
    protected var asked: Pair<Int, Int>? = null
    protected val shown = mutableStateOf(PlayerUiState())
    protected open fun content(state: PlayerUiState): @androidx.compose.runtime.Composable () -> Unit = {
        androidx.compose.foundation.layout.BoxWithConstraints { MaterialQueuePane(
            state, state.current!!, Modifier.fillMaxSize(), modesBelow = false, heart = false, sheets = androidx.compose.material3.MaterialTheme.colorScheme, onHeld = {}, tallest = maxHeight, tall = { false }, resting = maxHeight, onList = {},
            move = { a, b -> asked = a to b; shown.value = shown.value.moved(a, b) },
        ) }
    }

    private fun queue(own: Int, auto: Int = 0) = (0 until own).map { QueueEntry(it, song("Tema $it", "Artista").copy(id = "s$it"), album) } +
        (0 until auto).map { QueueEntry(own + it, song("Auto $it", "Artista").copy(id = "a$it"), PlaybackContext.Autoplay) }

    protected open fun show(content: @androidx.compose.runtime.Composable () -> Unit) = setMaterial(0xFFE91E63.toInt(), content)
    private fun open(q: List<QueueEntry>, current: Int) {
        compose.mainClock.autoAdvance = false
        shown.value = PlayerUiState(current = q[current].song, queue = q, currentIndex = current, isPlaying = true, currentContext = album)
        show { content(shown.value)() }
        frames(20)
    }
    private fun frames(n: Int) = repeat(n) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeByFrame() }
    private fun y(t: String): Float? = compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().lastOrNull()?.let { it.positionInRoot.y } // (the one in the hand is drawn apart, last)
    private fun order(): List<String> = compose.onAllNodesWithText("", substring = true, useUnmergedTree = true).fetchSemanticsNodes()
        .mapNotNull { n -> n.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }?.firstOrNull()?.text?.takeIf { it.startsWith("Tema ") || it.startsWith("Auto ") }?.let { it to n.positionInRoot.y } }
        .toMap().toList().sortedBy { it.second }.map { it.first } // (its last place, if it is there twice)
    private fun grab(t: String) { val p = Offset(handleX(), y(t)!! + 20f); compose.onRoot().performTouchInput { down(p) }; frames(1) }
    /** The song in the hand leaves the list with the finger. */
    protected open val free = true
    protected open fun handleX() = compose.onRoot().fetchSemanticsNode().size.width - 40f
    private fun drag(by: Float) { compose.onRoot().performTouchInput { moveBy(Offset(0f, by)) }; frames(1) }
    private fun drop() { compose.onRoot().performTouchInput { up() } }
    /** What the player does with a move, as it comes back. */
    protected fun PlayerUiState.moved(from: Int, to: Int) = copy(queue = queue.toMutableList().apply { add(to, removeAt(from)) }.mapIndexed { i, e -> e.copy(index = i) })

    /** Drags [t] [by] px in small steps; returns how far it got from the finger at worst. */
    private fun follow(t: String, by: Float, steps: Int): Float {
        val start = y(t)!!; grab(t)
        var worst = 0f; var gone = 0f
        repeat(steps) {
            drag(by / steps); gone += by / steps
            worst = maxOf(worst, abs((y(t) ?: -9999f) - (start + gone)))
        }
        return worst
    }

    @Test fun theSongStaysUnderTheFinger() {
        open(queue(10), 0)
        val worst = follow("Tema 2", 420f, 42)
        // (The first few px are what a finger needs to be told from a tap.)
        assertTrue("away from the finger: $worst px", worst <= 3f)
    }

    /** The first row on screen picked up: the list does not run away with it. */
    @Test fun theFirstRowOnScreenDoesNotDragTheList() {
        open(queue(40), 0)
        compose.onRoot().performTouchInput { down(Offset(200f, 1500f)); repeat(20) { moveBy(Offset(0f, -60f)) }; repeat(6) { advanceEventTime(50); moveBy(Offset(0f, 0f)) }; up() }
        frames(90)
        val first = order().first { it != "Tema 0" && y(it)!! > (compose.onAllNodesWithContentDescription("Aleatorio").fetchSemanticsNodes().first().boundsInRoot.bottom) }
        val far = order().last(); val before = y(far)!!
        follow(first, 330f, 33); frames(20)
        assertTrue("the list moved ${y(far)!! - before} px", abs(y(far)!! - before) < 2f)
    }

    /** Let go: it slides to its place and nothing jumps, also when the player gives its new order. */
    @Test fun letGoItSettlesWithoutAJump() {
        open(queue(10), 0); follow("Tema 2", 300f, 30)
        val others = listOf("Tema 1", "Tema 3", "Tema 4", "Tema 5", "Tema 6"); frames(40)
        val rest = others.associateWith { y(it)!! }; var last = y("Tema 2")!!
        val at = order().indexOf("Tema 2") // (0 is the one sounding.)
        drop(); assertEquals(2 to at, asked)
        repeat(40) {
            frames(1); val now = y("Tema 2")!!
            assertTrue("it jumped ${now - last} px", abs(now - last) < 30f); last = now
            for (o in others) assertEquals("$o moved", rest[o]!!, y(o)!!, 1f)
        }
        assertEquals(at, order().indexOf("Tema 2")); assertTrue("moved down: ${order()}", at >= 4)
    }

    /** Thrown: the last move and the finger up in one go, with no frame between. */
    @Test fun aQuickDropCountsItsLastPlace() {
        open(queue(10), 0); val step = y("Tema 3")!! - y("Tema 2")!!; grab("Tema 2")
        compose.onRoot().performTouchInput { moveBy(Offset(0f, step * 2)); up() }
        assertEquals(2 to 4, asked); frames(40); assertEquals(4, order().indexOf("Tema 2"))
    }

    /** A second finger on another ☰ does not take the first one's song. */
    @Test fun aSecondFingerDoesNothing() {
        open(queue(10), 0); val start = y("Tema 2")!!; val other = Offset(handleX(), y("Tema 7")!! + 20f); grab("Tema 2")
        compose.onRoot().performTouchInput { down(1, other); moveBy(1, Offset(0f, 60f)); up(1) }; frames(2)
        drag(30f); frames(1); assertEquals(start + 30f, y("Tema 2")!!, 3f)
    }

    /** A jump to a song far down with the list at the one sounding: the list goes with it. */
    @Test fun theListGoesWithTheSongSounding() {
        open(queue(60), 0); shown.value = shown.value.copy(currentIndex = 40, current = shown.value.queue[40].song); frames(120)
        assertTrue("not in sight: ${order()}", "Tema 40" in order())
        shown.value = shown.value.copy(currentIndex = 0, current = shown.value.queue[0].song); frames(120)
        assertTrue("not back: ${order()}", "Tema 0" in order())
    }

    /**
     * Rubén's video of 26-dic, 21:05 («se queda atascado a veces y no se mueve más»): held at an edge
     * with a finger that is never still, the list has to go all the way and the others to make room.
     */
    @Test fun upWithAFingerNeverStill() = atTheEdgeTrembling(up = true)
    @Test fun downWithAFingerNeverStill() = atTheEdgeTrembling(up = false)
    /** Up and down again and again without letting go, as in the video: it always has its own room, under the finger. */
    @Test fun upAndDownWithoutLettingGo() {
        open(queue(80), 0); val h = compose.onRoot().fetchSemanticsNode().size.height
        follow("Tema 3", h - 100f - y("Tema 3")!!, 20)
        val random = java.util.Random(3); var at = h - 100f
        repeat(12) { turn ->
            val to = if (turn % 2 == 0) y("Aleatorio")?.let { 0f } ?: (h * 0.1f) else h - 100f - random.nextInt(60)
            repeat(20) { val d = (to - at) / (20 - it); at += d; compose.onRoot().performTouchInput { moveBy(Offset(0f, d / 2)); moveBy(Offset(0f, d / 2)) }; frames(1) }
            repeat(30 + random.nextInt(60)) { val d = if (it % 2 == 0) 3f else -3f; compose.onRoot().performTouchInput { moveBy(Offset(0f, d)) }; frames(1 + random.nextInt(2)) }
            // In the middle, still: the rest leave its room, one row's height, and are in order.
            val mid = h * 0.5f; val d = mid - at; at = mid; repeat(10) { compose.onRoot().performTouchInput { moveBy(Offset(0f, d / 10)) }; frames(1) }; frames(40)
            val rows = order().filter { it != "Tema 0" && it != "Tema 3" }.map { y(it)!! }
            val gaps = rows.zipWithNext { a, b -> b - a }; val one = gaps.min()
            assertEquals("turn $turn: its room: $gaps", 1, gaps.count { it > one * 1.8f })
        }
        compose.onRoot().performTouchInput { up() }; frames(60)
    }
    /** Picked up beside the edge, taken up and brought back to the same height: the list goes on there too. */
    @Test fun backAtTheHeightItWasPickedUp() {
        open(queue(60), 0); val h = compose.onRoot().fetchSemanticsNode().size.height
        val t = order().last { y(it)!! < h - 60f }; val start = y(t)!!
        grab(t); repeat(10) { drag(-30f) }; repeat(10) { drag(30f) }
        repeat(200) { frames(1) }
        assertEquals("under the finger", start, y(t)!!, 40f); compose.onRoot().performTouchInput { up() }; frames(60)
        assertTrue("the list went on: ${asked?.second}", (asked?.second ?: 0) > t.removePrefix("Tema ").toInt() + 10)
    }
    /** The phone stops for a while just as a song changes place: nothing is undone nor stuck. */
    @Test fun aHiccupInTheMiddle() {
        open(queue(60), 0); val h = compose.onRoot().fetchSemanticsNode().size.height
        follow("Tema 3", h - 100f - y("Tema 3")!!, 20)
        repeat(12) { compose.onRoot().performTouchInput { moveBy(Offset(0f, if (it % 2 == 0) 3f else -3f)) }; Thread.sleep(230); frames(20) }
        repeat(600) { compose.onRoot().performTouchInput { moveBy(Offset(0f, if (it % 2 == 0) 2f else -2f)) }; frames(1) }
        compose.onRoot().performTouchInput { up() }; frames(60); assertEquals(59, asked?.second)
    }
    private fun atTheEdgeTrembling(up: Boolean) {
        val n = 60; open(queue(n), 0)
        val height = compose.onRoot().fetchSemanticsNode().size.height
        if (up) { compose.onRoot().performTouchInput { down(Offset(200f, height * 0.8f)) }; repeat(6) { compose.onRoot().performTouchInput { repeat(8) { moveBy(Offset(0f, -height * 0.07f)) } }; frames(2); compose.onRoot().performTouchInput { up(); down(Offset(200f, height * 0.8f)) } }; compose.onRoot().performTouchInput { up() }; frames(120) }
        val t = order().let { it[it.size - 3] }; val from = t.removePrefix("Tema ").toInt()
        if (up) assertTrue("far down the queue: $from", from > 25)
        val target = if (up) y(order().first { it != "Tema 0" })!! - 60f else height - 100f
        follow(t, target - y(t)!!, 25)
        val random = java.util.Random(7); var off = 0f
        repeat(1500) { k ->
            if (k % 7 != 3) { val d = (random.nextInt(9) - 4).toFloat() - off; off += d; compose.onRoot().performTouchInput { moveBy(Offset(0f, d)) } }
            frames(1)
            if (k % 10 == 0) assertTrue("it is on screen", t in order())
        }
        compose.onRoot().performTouchInput { up() }; frames(60)
        assertEquals("all the way", if (up) 1 else n - 1, asked?.second)
    }

    /** Taken again as it goes to its place: it answers at once. */
    @Test fun takenAgainOnItsWay() {
        open(queue(12), 0); follow("Tema 2", if (free) -900f else 300f, 20); compose.onRoot().performTouchInput { up() }; frames(3)
        val at = y("Tema 2")!!; val worst = follow("Tema 2", 200f, 20); assertTrue("away from the finger: $worst px from $at", worst <= 4f)
        compose.onRoot().performTouchInput { up() }; frames(60)
    }
    /** A whole library in the queue: a frame of dragging does not cost more than a little. */
    @Test fun aVeryLongQueue() {
        open(queue(3000), 1500); follow("Tema 1502", 300f, 20)
        val t = System.nanoTime(); repeat(60) { compose.onRoot().performTouchInput { moveBy(Offset(0f, if (it % 2 == 0) 6f else -6f)) }; frames(1) }
        val ms = (System.nanoTime() - t) / 60e6; println("COLA3000 $ms ms"); assertTrue("$ms ms a frame", ms < 60)
        compose.onRoot().performTouchInput { up() }; frames(60)
    }

    /** Taken to the first place, the list does not go on up into the history. */
    @Test fun atTheFirstPlaceTheListStays() {
        open(queue(40), 6); val place = y("Tema 7")!!
        follow("Tema 9", place - y("Tema 9")!! - 60f, 30); repeat(90) { frames(1) }
        drop(); frames(60)
        assertEquals("the list went up", place, y("Tema 9")!!, 3f); assertEquals(9 to 7, asked)
    }

    /** A song Kalena added, taken up among yours, goes with the finger and, let go, is the first of Kalena's (Rubén's video of 26-dic, 21:18). */
    @Test fun anAutoplaySongStaysInItsPart() {
        open(queue(4, 4), 0); val worst = follow("Auto 1", -400f, 40); if (free) assertTrue("away from the finger: $worst px", worst <= 3f)
        compose.onRoot().performTouchInput { up() }; assertEquals(5 to 4, asked); frames(60)
        assertEquals(listOf("Auto 1", "Auto 0"), order().filter { it.startsWith("Auto") }.take(2)); assertEquals("yours as they were", listOf("Tema 1", "Tema 2", "Tema 3"), order().filter { it.startsWith("Tema") && it != "Tema 0" })
    }
    /** And one of yours, taken down among Kalena's, is the last of yours; the list goes on past them. */
    @Test fun oneOfYoursStaysAmongYours() {
        open(queue(8, 40), 0); val h = compose.onRoot().fetchSemanticsNode().size.height
        follow("Tema 2", h - 100f - y("Tema 2")!!, 30)
        repeat(260) { compose.onRoot().performTouchInput { moveBy(Offset(0f, if (it % 2 == 0) 2f else -2f)) }; frames(1) }
        assertTrue("the list went on: ${order()}", order().any { it.startsWith("Auto") && it.removePrefix("Auto ").toInt() > 14 })
        assertTrue("still in the hand", "Tema 2" in order())
        compose.onRoot().performTouchInput { up() }; assertEquals(2 to 7, asked); frames(90)
        assertEquals("nothing else held", 0, compose.onAllNodesWithText("Tema 2").fetchSemanticsNodes().count { it.positionInRoot.y in 1f..h.toFloat() && order().none { o -> o == "Tema 7" } })
        // Brought back up without letting go of the queue: it is there, after the seventh.
        compose.onRoot().performTouchInput { down(Offset(200f, h * 0.3f)); }; repeat(60) { compose.onRoot().performTouchInput { moveBy(Offset(0f, 60f)) }; if (it % 10 == 9) { compose.onRoot().performTouchInput { up(); down(Offset(200f, h * 0.3f)) } }; frames(1) }
        compose.onRoot().performTouchInput { up() }; frames(120)
        order().let { o -> if ("Tema 7" in o && "Tema 2" in o) assertEquals(o.indexOf("Tema 7") + 1, o.indexOf("Tema 2")) }
    }
    /** It goes over the heading and the buttons, wherever the finger does (Material: Galaxy keeps it in its list). */
    @Test fun itGoesOverTheHeading() {
        org.junit.Assume.assumeTrue(free); open(queue(20), 0); val top = compose.onAllNodesWithContentDescription("Aleatorio").fetchSemanticsNodes().first().boundsInRoot.top
        val worst = follow("Tema 2", top - y("Tema 2")!!, 30); assertTrue("away from the finger: $worst px", worst <= 3f); assertTrue(y("Tema 2")!! < top + 20f)
        compose.onRoot().performTouchInput { up() }; frames(60); assertEquals(1, asked?.second)
    }

    /** The song sounding ends while one is held: it stays under the finger. */
    @Test fun theSongChangingDoesNotLetGo() {
        open(queue(12), 0); val start = y("Tema 4")!!; grab("Tema 4"); repeat(10) { drag(10f) }
        shown.value = shown.value.copy(currentIndex = 1, current = shown.value.queue[1].song)
        repeat(20) { frames(1); assertEquals("under the finger", start + 100f, y("Tema 4")!!, 3f) }
    }

    /** Held at the edge, the list goes on by itself and the song stays with the finger. */
    @Test fun atTheEdgeTheListGoesOn() {
        open(queue(60), 0); follow("Tema 2", compose.onRoot().fetchSemanticsNode().size.height - 160f - y("Tema 2")!!, 40); val held = y("Tema 2")!!
        repeat(150) { frames(1); assertEquals(held, y("Tema 2") ?: -1f, 3f) }
        drop(); frames(40)
        val above = order().let { it[it.indexOf("Tema 2") - 1] }.removePrefix("Tema ").toInt()
        assertTrue("it went only past $above", above > 20)
    }
}

/** The same in Galaxy: only the look differs. */
class QueueDragGalaxyTest : QueueDragTest() {
    override val free = false
    override fun content(state: PlayerUiState): @androidx.compose.runtime.Composable () -> Unit =
        { com.rubengb.kalena.ui.player.QueuePanel(state, Modifier.fillMaxSize(), showCurrent = true, move = { a, b -> asked = a to b; shown.value = shown.value.moved(a, b) }) }
    override fun show(content: @androidx.compose.runtime.Composable () -> Unit) = setGalaxy(content)
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class QueueDragTabletTest : QueueDragTest() { override val tablet = true }

/** Material's queue beside the cover (the tablet's whole screen): a card, the song in the hand stays in it. */
class QueueDragSheetTest : QueueDragTest() {
    override val free = false
    override fun content(state: PlayerUiState): @androidx.compose.runtime.Composable () -> Unit = { MaterialQueueSheet(state, onDismiss = {}, inline = Modifier.fillMaxSize(), move = { a, b -> asked = a to b; shown.value = shown.value.moved(a, b) }) }
}
