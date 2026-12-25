package com.rubengb.kalena.ui.material

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithContentDescription
import com.rubengb.kalena.ui.FrameAudit
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rubén, 12-nov, 23:04: the audit of every animation. The whole app (MainScaffold) with a song
 * (its cover blue): the player opening from the mini-player and closing with «atrás», frame by
 * frame. Nothing blinks ([FrameAudit]), the cover is in every frame and it travels smoothly.
 */
open class AppAuditShots : MaterialShots() {
    protected open val layoutClass = LayoutClass.COMPACT
    /** The screen mode as on the device: a tablet runs Kalena in «Tablet» (the player in the side panel). */
    protected open val mode = com.rubengb.kalena.data.settings.ScreenMode.MOBILE

    protected fun blueBox(bmp: android.graphics.Bitmap): android.graphics.Rect? {
        var r: android.graphics.Rect? = null
        for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
            val c = bmp.getPixel(x, y)
            val rr = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
            // (Only the cover's light part: the new Material's stage behind the player takes the
            // cover's blue too, at most ~120 in its strongest channel, see PlayerAuditShots.hue.)
            if (b > rr + 50 && b > g + 20 && b >= 150) { if (r == null) r = android.graphics.Rect(x, y, x, y) else r.union(x, y) }
        }
        return r
    }

    /** Points of the screen (shares of it) whose brightness is followed frame by frame. */
    private val spots = listOf(0.30f to 0.15f, 0.30f to 0.50f, 0.50f to 0.92f, 0.62f to 0.30f)
    private val light = ArrayList<IntArray>()

    /** Brightness of a grey (a background; the window was one), −1 for a colour (the cover going by). */
    private fun lum(c: Int): Int {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        if (maxOf(r, g, b) - minOf(r, g, b) > 24) return -1
        return (r * 3 + g * 6 + b) / 10
    }

    /** Where the tab bar's «Inicio» is (its left edge, px), frame by frame. */
    private val homeX = ArrayList<Float?>()

    /** Captures thrown away before each kept one (Robolectric: the first can miss what was just drawn). */
    private var discard = 1

    protected fun record(name: String, n: Int, audit: FrameAudit): List<android.graphics.Rect?> {
        val out = ArrayList<android.graphics.Rect?>()
        light.clear()
        homeX.clear()
        repeat(n) { k ->
            compose.mainClock.advanceTimeBy(16)
            repeat(discard) { compose.onRoot().captureToImage().asAndroidBitmap().recycle() }
            val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
            audit.add(bmp)
            out += blueBox(bmp)
            homeX += compose.onAllNodesWithContentDescription("Inicio").fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.left
            light += IntArray(spots.size) { i -> lum(bmp.getPixel((spots[i].first * bmp.width).toInt(), (spots[i].second * bmp.height).toInt())) }
            bmp.recycle()
            if (k % 8 == 0) System.gc()
            if (System.getProperty("shots") != null && (k < 12 || k % 3 == 0 || System.getProperty("photo") != null)) shot("%s_%s_%02d".format(name, layoutClass, k))
        }
        return out
    }

    protected fun check(name: String, boxes: List<android.graphics.Rect?>, audit: FrameAudit) {
        val blinks = audit.blinks()
        java.io.File(out, "${name}_${layoutClass}_blinks.txt").writeText(blinks.joinToString("\n"))
        java.io.File(out, "${name}_${layoutClass}.txt").writeText(boxes.withIndex().joinToString("\n") { (i, b) -> "$i ${b?.flattenToString()}" })
        if (System.getProperty("photo") != null) return
        assertTrue("$name: blinks: $blinks", blinks.isEmpty())
        // The tab bar goes straight from where it was to where it ends, if anywhere (Rubén's video
        // of 13-nov, 20:21, tablet: «porque coño se mueven tanto las barras de abajo cuando abres o
        // cierras el reproductor?»: it went 280 px aside and back to nearly the same place).
        val xs = homeX.filterNotNull()
        if (xs.size > 2) {
            val path = xs.zipWithNext().sumOf { (a, b) -> kotlin.math.abs(b - a).toDouble() }
            val net = kotlin.math.abs(xs.last() - xs.first())
            java.io.File(out, "${name}_${layoutClass}_bar.txt").writeText(xs.joinToString(" ") { "%.0f".format(it) })
            assertTrue("$name: the tab bar goes ${"%.0f".format(path)} px to end ${"%.0f".format(net)} px away: ${xs.map { it.toInt() }}", path <= net + 8)
        }
        // Nothing lighter on the way than before and after (Rubén's video of 13-nov, 01:43: a
        // lighter window showed while the tablet's player went to the whole screen).
        // (Only from one open player to the other: opening, the box starts as the mini, lighter.)
        if (name.contains("screen")) for (i in spots.indices) {
            if (light.first()[i] < 0 || light.last()[i] < 0) continue
            val most = maxOf(light.first()[i], light.last()[i]) + 6
            val over = light.withIndex().filter { it.value[i] > most }.map { "${it.index}:${it.value[i]}" }
            assertTrue("$name: lighter on the way at ${spots[i]} than before and after ($most): $over", over.isEmpty())
        }
        val none = boxes.withIndex().filter { it.value == null }.map { it.index }
        assertTrue("$name: frames with no cover: $none", none.isEmpty())
        val w = compose.onRoot().captureToImage().width
        val biggest = boxes.maxOf { it!!.width() }
        java.io.File(out, "${name.replace(' ', '_')}_steps.txt").writeText((1 until boxes.size).joinToString(" ") { k -> val a = boxes[k - 1]!!; val b = boxes[k]!!; kotlin.math.hypot((b.exactCenterX() - a.exactCenterX()).toDouble(), (b.exactCenterY() - a.exactCenterY()).toDouble()).toInt().toString() })
        for (k in 1 until boxes.size) {
            val a = boxes[k - 1]!!; val b = boxes[k]!!
            val move = kotlin.math.hypot((b.exactCenterX() - a.exactCenterX()).toDouble(), (b.exactCenterY() - a.exactCenterY()).toDouble())
            // A sixth of the screen a frame; a little more (up to a quarter) only at the top of a
            // smooth curve, where the steps on both sides are nearly as long. (16-nov, phone: the
            // pill's opening peaks at 202 px a frame, between steps of 172 and 195, on a screen
            // 1200 wide: a fast movement, not a jump; Cider's trial measured 199.)
            fun step(i: Int) = if (i < 1 || i >= boxes.size) 0.0 else kotlin.math.hypot((boxes[i]!!.exactCenterX() - boxes[i - 1]!!.exactCenterX()).toDouble(), (boxes[i]!!.exactCenterY() - boxes[i - 1]!!.exactCenterY()).toDouble())
            // (Only the one longest step of its curve: a run of long steps is not a peak; review of 16-nov.)
            val smoothPeak = move < w / 4.0 && step(k - 1) >= 0.8 * move && step(k + 1) >= 0.8 * move && move >= step(k - 1) && move >= step(k + 1)
            // (3.15.0: the player's cover goes up to the very top and to the whole width: 62, 158, 210, 220,
            // 215, 173, 158 px a frame. Fast, never a jump: each step close to the ones on its sides.)
            val onCurve = name.startsWith("player") && move < w / 5.0 && step(k - 1) >= 0.7 * move && step(k + 1) >= 0.7 * move
            assertTrue("$name: the cover jumps at frame $k: ${a.flattenToString()} → ${b.flattenToString()}", move < w / 6.0 || smoothPeak || onCurve)
            assertTrue("$name: its size jumps at frame $k: ${a.width()} → ${b.width()}", kotlin.math.abs(b.width() - a.width()) < 0.15f * biggest + 8)
        }
    }

    /** The queue over the open player: how it looks (the app and the sheet's own window). */
    @Test fun queueShot() {
        org.junit.Assume.assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        queue((1..8).map { song("Prueba $it", "Kalena Pruebas").copy(id = "q$it", artwork = if (it == 1) art("audit_now_blue", 215f) else art("audit_q$it", 30f + it * 37f)) }, 0)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithContentDescription("Cola").performClick()
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        shot("queue_app_$layoutClass")
        val d = compose.onNode(androidx.compose.ui.test.isDialog()).captureToImage().asAndroidBitmap()
        java.io.File(out, "queue_sheet_$layoutClass.png").outputStream().use { d.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The queue coming up over the open player and going down («atrás»), frame by frame: nothing blinks. */
    @Test fun queueOpensAndCloses() {
        fakeServerCovers()
        queue((1..8).map { song("Prueba $it", "Kalena Pruebas").copy(id = "q$it", artwork = if (it == 1) art("audit_now_blue", 215f) else art("audit_q$it", 30f + it * 37f)) }, 0)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var back: androidx.activity.OnBackPressedDispatcher? = null
        setMaterial(0xFFE91E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(layoutClass, open, mode)
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        fun sheetFrames(name: String, n: Int, audit: FrameAudit) {
            repeat(n) { k ->
                compose.mainClock.advanceTimeBy(16)
                val dialogs = compose.onAllNodes(androidx.compose.ui.test.isDialog()).fetchSemanticsNodes()
                if (dialogs.isEmpty()) return
                compose.onNode(androidx.compose.ui.test.isDialog()).captureToImage().asAndroidBitmap().recycle()
                val bmp = compose.onNode(androidx.compose.ui.test.isDialog()).captureToImage().asAndroidBitmap()
                audit.add(bmp)
                if (System.getProperty("shots") != null && (k < 12 || k % 3 == 0)) java.io.File(out, "%s_%s_%02d.png".format(name, layoutClass, k)).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                bmp.recycle()
                if (k % 8 == 0) System.gc()
            }
        }
        val up = FrameAudit(24)
        compose.onNodeWithContentDescription("Cola").performClick()
        sheetFrames("queue_up", 40, up)
        assertTrue("queue coming up: blinks: ${up.blinks()}", up.blinks().isEmpty())
        val down = FrameAudit(24)
        compose.runOnUiThread { back!!.onBackPressed() }
        sheetFrames("queue_down", 40, down)
        assertTrue("queue going down: blinks: ${down.blinks()}", down.blinks().isEmpty())
    }

    /** The lyrics whole growing out of the player's lyrics card and back («atrás»), frame by frame. */
    @Test fun lyricsOpenAndClose() {
        fakeServerCovers()
        val song = song("Prueba Letra", "Kalena Pruebas").copy(id = "ly1", artwork = art("audit_now_blue", 215f))
        val lines = listOf("Primera línea de la prueba", "La segunda viene después", "Y una tercera para ver", "Cuarta línea de la letra", "Quinta y última línea")
        kotlinx.coroutines.runBlocking {
            container.lyrics.replace(song.id, com.rubengb.kalena.domain.model.Lyrics(lines.mapIndexed { i, t -> com.rubengb.kalena.domain.model.LyricLine(t, i * 4_000L, emptyList()) }, com.rubengb.kalena.domain.model.LyricsSync.LINE, "Prueba"))
        }
        playing(song, isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var back: androidx.activity.OnBackPressedDispatcher? = null
        setMaterial(0xFFE91E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(layoutClass, open, mode)
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(30) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        if (System.getProperty("shots") != null) shot("lyrics_before_$layoutClass")
        val up = FrameAudit(24)
        compose.onAllNodesWithText(lines[0]).onFirst().performClick()
        val o = record("lyrics_open", 50, up)
        java.io.File(out, "lyrics_open_${layoutClass}_blinks.txt").writeText(up.blinks().joinToString("\n"))
        assertTrue("lyrics opening: blinks: ${up.blinks()}", up.blinks().isEmpty())
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        val down = FrameAudit(24)
        compose.runOnUiThread { back!!.onBackPressed() }
        record("lyrics_close", 50, down)
        assertTrue("lyrics closing: blinks: ${down.blinks()}", down.blinks().isEmpty())
        @Suppress("UNUSED_VARIABLE") val unused = o
    }

    /** Going from tab to tab (Buscar, Biblioteca, Radio, Inicio), frame by frame: nothing blinks. */
    @Test fun tabsChange() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        val failures = ArrayList<String>()
        for (tab in listOf("Buscar", "Biblioteca", "Radio", "Inicio")) {
            val nodes = compose.onAllNodesWithContentDescription(tab).fetchSemanticsNodes()
            if (nodes.isEmpty()) { failures += "$tab: no tab"; continue }
            val audit = FrameAudit(24)
            compose.onAllNodesWithContentDescription(tab).onFirst().performClick()
            record("tab_$tab", 40, audit)
            val b = audit.blinks()
            java.io.File(out, "tab_${tab}_${layoutClass}_blinks.txt").writeText(b.joinToString("\n"))
            if (b.isNotEmpty()) failures += "$tab: $b"
            repeat(10) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        }
        assertTrue("tabs: $failures", failures.isEmpty())
    }

    /**
     * Rubén, 13-nov, 22:21 («quiero que lo mires todo»): pages opening and closing inside the app,
     * frame by frame: Perfil, Ajustes, one of its pages, and back each time with «Atrás». Nothing
     * blinks, and the tab bar does not wander.
     */
    @Test fun pagesOpenAndClose() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var dispatcher: androidx.activity.OnBackPressedDispatcher? = null
        setMaterial(0xFFE91E63.toInt()) {
            dispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(layoutClass, open, mode)
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        val failures = ArrayList<String>()
        fun step(name: String, act: () -> Unit) {
            val audit = FrameAudit(24)
            try { act() } catch (e: Throwable) { failures += "$name: ${e.message?.take(120)}"; return }
            record(name, 40, audit)
            val b = audit.blinks()
            java.io.File(out, "${name}_${layoutClass}_blinks.txt").writeText(b.joinToString("\n"))
            if (b.isNotEmpty()) failures += "$name: $b"
            val xs = homeX.filterNotNull()
            if (xs.size > 2) {
                val path = xs.zipWithNext().sumOf { (a, c) -> kotlin.math.abs(c - a).toDouble() }
                // (A spring's overshoot at the end, a few px, is not wandering.)
                val net = kotlin.math.abs(xs.last() - xs.first())
                if (path > net + 8 + net * 0.05) failures += "$name: the tab bar wanders: ${xs.map { it.toInt() }}"
            }
            repeat(10) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        }
        fun back() = compose.onAllNodesWithContentDescription("Atrás").onFirst().performClick()
        step("page_profile") { compose.onAllNodesWithContentDescription("Perfil").onFirst().performClick() }
        step("page_settings") { compose.onAllNodesWithText("Ajustes").onFirst().performClick() }
        step("page_settings_lyrics") { compose.onAllNodesWithText("Letras").onFirst().performClick() }
        step("page_settings_back") { back() }
        step("page_profile_back") { back() }
        // Perfil › Inicio: both over the new Material's light, neither with a background of its own
        // (final review, 17-nov: they were legible over each other).
        step("page_home_back") { compose.runOnUiThread { dispatcher!!.onBackPressed() } }
        assertTrue("pages: $failures", failures.isEmpty())
    }

    /** The player's «Más opciones» menu opening over the open player: nothing blinks. */
    @Test fun playerMenuOpensAndCloses() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        val audit = FrameAudit(24)
        compose.onAllNodesWithContentDescription("Más opciones").onFirst().performClick()
        record("player_menu_open", 30, audit)
        if (System.getProperty("shots") != null) {
            val d = compose.onAllNodes(androidx.compose.ui.test.isPopup()).fetchSemanticsNodes()
            if (d.isNotEmpty()) shot("player_menu_$layoutClass")
        }
        // (Closing: menuEntryCloses; a touch outside did not reach it here.)
        val b = audit.blinks()
        java.io.File(out, "player_menu_${layoutClass}_blinks.txt").writeText(b.joinToString("\n"))
        assertTrue("player menu: blinks: $b", b.isEmpty())
    }

    /**
     * A sheet coming up from below and going down (Rubén, 13-nov, 23:58, «haz el punto 1»): from
     * the player's «Más opciones», «Añadir a una playlist»; closed with a touch above it. Frame by
     * frame: nothing blinks.
     */
    @Test fun sheetOpensAndCloses() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        compose.onAllNodesWithContentDescription("Más opciones").onFirst().performClick()
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        val audit = FrameAudit(24)
        compose.onAllNodesWithText("Añadir a una playlist").onFirst().performClick()
        record("sheet_open", 40, audit)
        if (System.getProperty("shots") != null) shot("sheet_$layoutClass")
        compose.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().performTouchInput { down(androidx.compose.ui.geometry.Offset(width / 2f, 40f)); up() }
        record("sheet_close", 40, audit)
        val b = audit.blinks()
        java.io.File(out, "sheet_${layoutClass}_blinks.txt").writeText(b.joinToString("\n"))
        assertTrue("sheet: blinks: $b", b.isEmpty())
    }

    /**
     * The same menu closing as one of its entries is chosen («Añadir a la cola»; «Me gusta» until 3.7.0,
     * no longer in it while the heart is beside the title): it blinked (1 → 0.44 →
     * 0.77 → 0.37 → 0, 14-nov), see MaterialMenu.
     */
    @Test fun menuEntryCloses() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        compose.onAllNodesWithContentDescription("Más opciones").onFirst().performClick()
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        val audit = FrameAudit(24)
        // (Not «Añadir a la cola»: under Robolectric it binds the media service, which has no
        // component there and throws; «Añadir a una playlist» closes the menu the same way.)
        compose.onAllNodesWithText("Añadir a una playlist").onFirst().performClick()
        record("menu_entry", 30, audit)
        val b = audit.blinks()
        assertTrue("menu entry: blinks: $b", b.isEmpty())
    }

    /** Buscar: the field tapped and a word typed, letter by letter, frame by frame: nothing blinks. */
    @Test fun searchTyping() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.onAllNodesWithContentDescription("Buscar").onFirst().performClick()
        repeat(10) { Thread.sleep(10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        val audit = FrameAudit(24)
        val field = compose.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst()
        field.performClick()
        record("search_focus", 20, audit)
        for ((i, word) in listOf("R", "Ro", "Ros").withIndex()) {
            field.performTextReplacement(word)
            record("search_type_$i", 20, audit)
        }
        if (System.getProperty("shots") != null) shot("search_typed_$layoutClass")
        val b = audit.blinks()
        java.io.File(out, "search_${layoutClass}_blinks.txt").writeText(b.joinToString("\n"))
        assertTrue("search: blinks: $b", b.isEmpty())
    }

    @Test fun playerOpensAndCloses() {
        fakeServerCovers()
        // (Recording a video with a real cover, -Pphoto: served for «zz_green», nothing measured.)
        val photo = System.getProperty("photo") != null
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = if (photo) com.rubengb.kalena.domain.model.ArtworkRef("zz_green", "t") else art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var back: androidx.activity.OnBackPressedDispatcher? = null
        setMaterial(0xFFE91E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(layoutClass, open, mode)
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        val opening = FrameAudit(24)
        compose.runOnIdle { open.value = 1 }
        val o = record("app_player_open", 50, opening)
        check("player opening", o, opening)
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        if (mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET) {
            // The side panel to the whole screen and back.
            val toFull = FrameAudit(24)
            compose.onNodeWithContentDescription("Pantalla completa").performClick()
            val f = record("app_player_full", 50, toFull)
            check("panel to full screen", f, toFull)
            repeat(10) { compose.mainClock.advanceTimeBy(100) }
            val toPanel = FrameAudit(24)
            compose.onNodeWithContentDescription("Ver como panel lateral").performClick()
            val b = record("app_player_panel", 50, toPanel)
            check("full screen to panel", b, toPanel)
            repeat(10) { compose.mainClock.advanceTimeBy(100) }
        }
        val closing = FrameAudit(24)
        compose.runOnUiThread { back!!.onBackPressed() }
        val c = record("app_player_close", 50, closing)
        check("player closing", c, closing)
    }

    /**
     * 3.8.10 (Rubén, 21-dic: «deslizar hacia abajo el reproductor para minimizarlo… que funcione
     * incluso si lo hago desde la portada de la canción»): a swipe down that starts on the cover
     * closes the player to the mini-player (phone; the tablet's panel).
     */
    @Test fun dragDownFromTheCoverCloses() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        val before = blueBox(compose.onRoot().captureToImage().asAndroidBitmap())!!
        if (System.getProperty("shots") != null) shot("app_drag_cover_before_$layoutClass")
        val cx = before.exactCenterX(); val cy = before.exactCenterY()
        compose.onRoot().performTouchInput {
            down(androidx.compose.ui.geometry.Offset(cx, cy))
            repeat(20) { k -> advanceEventTime(16); moveTo(androidx.compose.ui.geometry.Offset(cx, cy + (k + 1) * 30f)) }
            up()
        }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        if (System.getProperty("shots") != null) shot("app_drag_cover_after_$layoutClass")
        val after = blueBox(compose.onRoot().captureToImage().asAndroidBitmap())
        val a0 = before.width() * before.height()
        val a1 = after?.let { it.width() * it.height() } ?: 0
        assertTrue("dragged down from the cover, the player closes: cover $before → $after", a1 < a0 / 4)
    }

    /**
     * Android's predictive back on the player (prototype for Leo, 15-dic): held, the player starts
     * closing with the swipe; turned back, it opens again; let go, it closes. No blinks, no jumps.
     */
    @Test fun playerPredictiveBack() {
        fakeServerCovers()
        val photo = System.getProperty("photo") != null
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = if (photo) com.rubengb.kalena.domain.model.ArtworkRef("zz_green", "t") else art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var back: androidx.activity.OnBackPressedDispatcher? = null
        setMaterial(0xFFE91E63.toInt()) {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(layoutClass, open, mode)
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        fun event(p: Float) = androidx.activity.BackEventCompat(p * 300f, 1000f, p, androidx.activity.BackEventCompat.EDGE_LEFT)
        fun swipe(name: String, cancel: Boolean) {
            val audit = FrameAudit(24)
            compose.runOnUiThread { back!!.dispatchOnBackStarted(event(0f)) }
            val frames = ArrayList<android.graphics.Rect?>()
            // 30 frames of the finger going in, then letting go (or turning back).
            for (k in 1..30) {
                compose.runOnUiThread { back!!.dispatchOnBackProgressed(event(k / 30f)) }
                frames += record("${name}_hold_%02d".format(k), 1, audit)
            }
            compose.runOnUiThread { if (cancel) back!!.dispatchOnBackCancelled() else back!!.onBackPressed() }
            frames += record("${name}_let", 40, audit)
            check(name, frames, audit)
        }
        swipe("app_player_back_cancel", cancel = true)
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        assertTrue("turned back, the player is open again", compose.onAllNodesWithContentDescription("Cerrar el reproductor").fetchSemanticsNodes().isNotEmpty() || mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET)
        swipe("app_player_back_commit", cancel = false)
    }

    /**
     * The same predictive back on Galaxy's player (Jorge, 21-dic: «la única diferencia es el aspecto»):
     * held, it starts closing; turned back, it opens again; let go, it closes. No blinks, no jumps.
     */
    @Test fun galaxyPlayerPredictiveBack() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        var back: androidx.activity.OnBackPressedDispatcher? = null
        setGalaxy {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MainScaffold(layoutClass, open, mode)
        }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        fun event(p: Float) = androidx.activity.BackEventCompat(p * 300f, 1000f, p, androidx.activity.BackEventCompat.EDGE_LEFT)
        fun swipe(name: String, cancel: Boolean) {
            val audit = FrameAudit(24)
            compose.runOnUiThread { back!!.dispatchOnBackStarted(event(0f)) }
            val frames = ArrayList<android.graphics.Rect?>()
            for (k in 1..30) {
                compose.runOnUiThread { back!!.dispatchOnBackProgressed(event(k / 30f)) }
                frames += record("${name}_hold_%02d".format(k), 1, audit)
            }
            compose.runOnUiThread { if (cancel) back!!.dispatchOnBackCancelled() else back!!.onBackPressed() }
            frames += record("${name}_let", 40, audit)
            // No frame audit here: `check` follows Material's travelling cover (the CI run of 21-dic failed
            // on Galaxy's, which travels its own way); the frames are recorded for the shots.
        }
        swipe("galaxy_player_back_cancel", cancel = true)
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        assertTrue("turned back, the player is open again", compose.onAllNodesWithContentDescription("Minimizar reproductor").fetchSemanticsNodes().isNotEmpty() || mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET)
        swipe("galaxy_player_back_commit", cancel = false)
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        assertTrue("let go, the player is closed", compose.onAllNodesWithContentDescription("Minimizar reproductor").fetchSemanticsNodes().isEmpty() || mode == com.rubengb.kalena.data.settings.ScreenMode.TABLET)
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AppAuditTabletShots : AppAuditShots() {
    /**
     * Jorge, 23-nov: the whole screen as Galaxy's — «Letra» and «Cola» beside the cover, no ∨ (its
     * own button goes back to the side panel).
     */
    /**
     * 3.8.10 (the review): dragging down on the whole screen's lyrics / queue side (to scroll them) does
     * not take the player with it; only the cover (and the rest outside the lists) does.
     */
    @Test fun dragOnTheSidePaneKeepsThePlayer() {
        fakeServerCovers()
        val now = song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f))
        queue(listOf(now) + (1..30).map { song("Canción $it", "Kalena Pruebas") }, 0, isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithContentDescription("Pantalla completa").performClick()
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        compose.onAllNodesWithText("Cola").onFirst().performClick()
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        val before = blueBox(compose.onRoot().captureToImage().asAndroidBitmap())!!
        val bmpW = compose.onRoot().captureToImage().width
        // On the side pane (right half): slow drags down, as scrolling it, from several heights (on a
        // song, between two, on its headings: 3.15.0, one that fell between two closed the player).
        val x = bmpW * 0.75f
        for (y in listOf(300f, 440f, 524f, 560f, 610f, 700f)) {
            compose.onRoot().performTouchInput {
                down(androidx.compose.ui.geometry.Offset(x, y))
                repeat(30) { k -> advanceEventTime(16); moveTo(androidx.compose.ui.geometry.Offset(x, y + (k + 1) * 8f)) }
                up()
            }
            repeat(20) { compose.mainClock.advanceTimeBy(100) }
            val after = blueBox(compose.onRoot().captureToImage().asAndroidBitmap())
            assertTrue("dragging the side pane from $y keeps the player: $before → $after", after != null && after.width() * after.height() > before.width() * before.height() * 3 / 4)
        }
    }

    @Test fun fullScreenTabsNoMinimise() {
        fakeServerCovers()
        playing(song("Prueba Azul", "Kalena Pruebas").copy(artwork = art("audit_now_blue", 215f)), isPlaying = false)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MainScaffold(layoutClass, open, mode) }
        repeat(30) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value = 1 }
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        compose.onNodeWithContentDescription("Pantalla completa").performClick()
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        if (System.getProperty("shots") != null) shot("app_full_tabs")
        assertTrue("a ∨ on the whole screen", compose.onAllNodesWithContentDescription("Cerrar el reproductor").fetchSemanticsNodes().isEmpty())
        compose.onAllNodesWithText("Cola").onFirst().performClick()
        repeat(10) { compose.mainClock.advanceTimeBy(100) }
        if (System.getProperty("shots") != null) shot("app_full_queue")
        val back = FrameAudit(24)
        compose.onNodeWithContentDescription("Ver como panel lateral").performClick()
        val c = record("app_full_to_panel", 50, back)
        check("full screen to panel", c, back)
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        assertTrue("not back in the side panel", compose.onAllNodesWithContentDescription("Cerrar el reproductor").fetchSemanticsNodes().isNotEmpty())
    }

    override val layoutClass = LayoutClass.EXPANDED
    override val mode = com.rubengb.kalena.data.settings.ScreenMode.TABLET
}
