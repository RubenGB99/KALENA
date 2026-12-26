package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import com.rubengb.kalena.data.radio.Radio
import com.rubengb.kalena.data.radio.RadioStation
import com.rubengb.kalena.domain.model.ArtworkRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Radio's dial (3.16.0): what sliding, touching and changing from elsewhere do. */
open class RadioDialTest : MaterialShots() {
    private val all by lazy { container.radio.kalena.value }
    private val tuned = ArrayList<String>(); private val played = ArrayList<String>(); private var toggled = 0; private var stepped = 0; private var opened = 0
    private var front by mutableStateOf<RadioStation?>(null); private var onAir by mutableStateOf<String?>(null); private var sounding by mutableStateOf(false)
    private var live by mutableStateOf<Pair<String?, String>?>(null); private var cover by mutableStateOf<ArtworkRef?>(null); private var mine by mutableStateOf<List<RadioStation>>(emptyList())

    /** Bundled logos (and the covers of the machine's folder, never in the repository). */
    private fun logos() = coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).components {
        add(coil3.intercept.Interceptor { chain ->
            val u = chain.request.data as? String; val c = u?.substringAfter("Items/zz_", "")?.substringBefore('/')?.takeIf { it.isNotEmpty() }
            val to: Any? = if (c != null) java.io.File(System.getenv("KALENA_REAL_COVERS").orEmpty(), "$c.png") else Radio.bundledLogoName(u)?.let { "file:///android_asset/radio/$it" }
            if (to != null) chain.withRequest(chain.request.newBuilder().data(to).build()).proceed() else chain.proceed()
        })
    }.build())
    private fun start(at: Int = 2, air: Boolean = true) {
        logos(); mine = all.take(6); front = mine[at]; onAir = mine[at].uuid.takeIf { air }; sounding = air
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) {
            RadioDial(
                RadioDialData(mine, all.filter { a -> mine.none { it.uuid == a.uuid } }, front, onAir, sounding, false, live, cover, heard = front?.uuid), tablet, PaddingValues(),
                onTune = { tuned += it.name; front = it; if (sounding) { onAir = it.uuid; live = null; cover = null } }, onPlay = { played += it.name; front = it; onAir = it.uuid; sounding = true; live = null; cover = null },
                onToggle = { toggled++; sounding = !sounding }, onStep = { stepped += it }, onOpen = if (tablet) null else ({ opened++ }), onAdd = { mine = mine + it }, onRemove = { x -> mine = mine.filter { it.uuid != x.uuid } },
            )
        }
        settle(12)
    }
    private fun settle(n: Int = 15) = repeat(n) { Thread.sleep(15); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    private fun slide(dp: Int, frame: () -> Unit = {}) {
        val step = dp / 10f * compose.density.density
        val y = (if (tablet) 160 else 200) * compose.density.density
        compose.onRoot().performTouchInput { down(Offset(width / 2f, y)) }
        repeat(10) { compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(step, 0f)) }; compose.mainClock.advanceTimeBy(16); frame() }
        compose.onRoot().performTouchInput { up() }
    }

    @Test fun slidingTunesTheNextOnce() { start(); slide(-190); settle(); assertEquals(listOf(mine[3].name), tuned); assertTrue(played.isEmpty()) }
    @Test fun slidingBackTunesTheOneBefore() { start(); slide(190); settle(); assertEquals(listOf(mine[1].name), tuned) }
    @Test fun aLittleSlideTunesNothing() { start(); slide(-30); settle(); assertTrue("$tuned", tuned.isEmpty()) }
    @Test fun movedFromElsewhereTunesNothing() {
        start(); compose.runOnIdle { front = mine[5]; onAir = mine[5].uuid }; settle()
        assertTrue("$tuned", tuned.isEmpty()); assertTrue(compose.onAllNodesWithText(mine[5].name).fetchSemanticsNodes().isNotEmpty())
        // And the next slide goes on from there.
        slide(190); settle(); assertEquals(listOf(mine[4].name), tuned)
    }
    @Test fun oneAddedKeepsItsPlace() {
        start(); compose.runOnIdle { mine = listOf(all[8]) + mine }; settle(); assertTrue("$tuned", tuned.isEmpty())
        slide(-190); settle(); assertEquals(listOf(mine[4].name), tuned)
    }
    @Test fun oneThatIsNotYoursIsOnTheDial() { start(); compose.runOnIdle { front = all[9]; onAir = all[9].uuid }; settle(); assertTrue("$tuned", tuned.isEmpty()); slide(-190); settle(); assertEquals(listOf(mine[0].name), tuned) }
    /** ⏭ from the notification: the dial goes to the new one with ⏸ all the way, never ▶. */
    @Test fun nextNeverShowsPlay() {
        start(); compose.runOnIdle { front = mine[3]; onAir = mine[3].uuid }
        repeat(40) { compose.mainClock.advanceTimeBy(16); assertEquals("frame $it", 1, compose.onAllNodesWithContentDescription("Pausar").fetchSemanticsNodes().size) }
        settle(); assertTrue("$tuned", tuned.isEmpty())
    }
    /** TalkBack's and a keyboard's «next page»: tuned too. */
    @Test fun movedWithoutAFingerTunes() {
        start(); compose.onNode(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.PageRight)).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.PageRight)
        settle(); assertEquals(listOf(mine[3].name), tuned)
    }
    /** A neighbour touched: tuned, once. */
    @Test fun aNeighbourTouched() {
        start(); val x = compose.onRoot().fetchSemanticsNode().size.width; compose.onRoot().performTouchInput { down(Offset(if (tablet) x / 2f + 256f * compose.density.density else x - 12f * compose.density.density, (if (tablet) 160 else 200) * compose.density.density)); up() }
        settle(25); assertEquals(1, tuned.size)
    }
    /** ⏭ three times running: it follows them all, and the one before is never tuned again. */
    @Test fun nextManyTimes() {
        start(at = 1)
        for (k in 2..4) { compose.runOnIdle { front = mine[k]; onAir = mine[k].uuid }; repeat(6) { compose.mainClock.advanceTimeBy(16) } }
        settle(25); assertTrue("$tuned", tuned.isEmpty())
        slide(-190); settle(); assertEquals(listOf(mine[5].name), tuned)
    }
    /** There and back at once: it ends in its place, not between two. */
    @Test fun nextAndBack() {
        start(); compose.runOnIdle { front = mine[3]; onAir = mine[3].uuid }; repeat(5) { compose.mainClock.advanceTimeBy(16) }
        compose.runOnIdle { front = mine[2]; onAir = mine[2].uuid }; settle(20)
        assertTrue("$tuned", tuned.isEmpty()); slide(-190); settle(); assertEquals(listOf(mine[3].name), tuned)
    }
    /** A neighbour touched and stopped half way by the finger: it can be touched again. */
    @Test fun aNeighbourTouchedAgain() {
        start(); val d = compose.density.density; val w = compose.onRoot().fetchSemanticsNode().size.width
        val at = Offset(if (tablet) w / 2f + 256f * d else w - 12f * d, (if (tablet) 160 else 200) * d)
        fun touch() = compose.onRoot().performTouchInput { down(at); up() }
        touch(); repeat(4) { compose.mainClock.advanceTimeBy(16) }
        slide(60); settle(20); val once = tuned.size
        if (tuned.lastOrNull() == mine[3].name) { slide(190); settle(20) }
        val before = tuned.size; assertTrue("$once", once <= 1)
        touch(); settle(25); assertEquals(before + 1, tuned.size)
    }
    @Test fun addingTheOneThatSounds() {
        start(); compose.runOnIdle { front = all[9]; onAir = all[9].uuid }; settle(); compose.runOnIdle { mine = mine + all[9] }; settle()
        assertTrue("$tuned", tuned.isEmpty()); slide(190); settle(); assertEquals(listOf(mine[5].name), tuned)
    }
    @Test fun buttons() {
        start(); compose.onNodeWithContentDescription("Pausar").performClick(); settle(5); assertEquals(1, toggled)
        compose.onNodeWithContentDescription("Emisora siguiente").performClick(); settle(5); assertEquals(1, stepped)
    }
    @Test fun noStationsAtAll() { logos(); compose.mainClock.autoAdvance = false; setMaterial(0xFF8D6E63.toInt()) { RadioDial(RadioDialData(emptyList(), all, null, null, false, false, null, null), tablet, PaddingValues(), {}, {}, {}, {}, null, {}, {}) }; settle(5); assertTrue(compose.onAllNodesWithText("Radio").fetchSemanticsNodes().isNotEmpty()) }

    /** For a video: a slide by hand, a song and its cover found, ⏭ and one far away touched. */
    @Test fun film() {
        assumeTrue(System.getProperty("shots") != null && System.getenv("KALENA_REAL_COVERS") != null)
        fun song(c: String, who: String, t: String) { live = who to t; cover = ArtworkRef("zz_$c", "t") }
        live = "Imagine Dragons" to "Eyes Closed"; cover = ArtworkRef("zz_LOOM", "t"); start(); settle()
        var i = 0
        fun frame() {
            Thread.sleep(5); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.onRoot().captureToImage().asAndroidBitmap().recycle(); val b = compose.onRoot().captureToImage().asAndroidBitmap()
            java.io.File(out, "dial_%s_%03d.jpg".format(if (tablet) "tab" else "movil", i++)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }; b.recycle(); if (i % 10 == 0) System.gc()
        }
        fun frames(n: Int) = repeat(n) { compose.mainClock.advanceTimeBy(32); frame() }
        frames(15); slide(-190) { frame(); frame() }; frames(28); compose.runOnIdle { song("tpwk", "Harry Styles", "Watermelon Sugar") }; frames(34)
        slide(-190) { frame(); frame() }; frames(40); compose.runOnIdle { front = mine[1]; onAir = mine[1].uuid }; frames(30); compose.runOnIdle { song("futurenostalgia", "Dua Lipa", "Levitating") }; frames(36)
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class RadioDialTabletTest : RadioDialTest() { override val tablet = true }
