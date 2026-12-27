package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rubengb.kalena.domain.model.*
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.navigation.*
import com.rubengb.kalena.ui.player.LocalOutputPlaces
import com.rubengb.kalena.ui.player.OutputPlace
import com.rubengb.kalena.ui.player.OutputPlaces
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Where it sounds (3.16.15): the card grows out of its button, passes from one place to another and goes back. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class OutputCardTest : MaterialShots() {
    protected open val tag = "movil"
    private val active = mutableStateOf("a"); private var coming by mutableStateOf<String?>(null)
    private val volume = mutableFloatStateOf(0.55f); private var other = 0
    private val open = MutableStateFlow(0); private var back: androidx.activity.OnBackPressedDispatcher? = null
    private val finger = mutableStateOf<Offset?>(null); private var n = 0
    /** Another device takes this long to answer (frames), or never (-1). */
    private var slow = 0
    private var moving by mutableStateOf(false); private var known by mutableStateOf(true); private var playing by mutableStateOf<Boolean?>(true)
    private var hint by mutableStateOf<String?>(null); private var there by mutableStateOf("Kalena")
    private var steps by mutableStateOf(0)
    private val picked = ArrayList<String>()
    private val names = mutableStateMapOf("m" to "Este móvil", "a" to "MOMENTUM 4", "t" to "Tablet de Rubén", "s" to "Altavoz del salón")
    private val icons = mutableMapOf("m" to Icons.Rounded.PhoneAndroid, "a" to Icons.Rounded.Headphones, "t" to Icons.Rounded.TabletAndroid, "s" to Icons.Rounded.Speaker, "n" to Icons.Rounded.Tv)
    private fun places() = OutputPlaces(
        names.toSortedMap(compareBy { "matsn".indexOf(it) }).map { (k, v) -> OutputPlace(k, icons.getValue(k), v, mapOf("a" to "Bluetooth", "t" to there, "s" to "Vinculado")[k], active.value == k, far = k == "t") { picked += k; if (slow == 0) active.value = k else coming = k } },
        volume.floatValue, { v, _ -> volume.floatValue = if (steps > 0) Math.round(v * steps) / steps.toFloat() else v }, if (active.value == "t") ({ active.value = "m" }) else null, { other++; true }, known, moving, playing, hint, steps,
    )
    @Suppress("UNCHECKED_CAST")
    private fun start(real: Boolean = false) {
        fun art(c: String) = if (!real) null else { val f = java.io.File(out, "covers/zz_$c.png").also { it.parentFile!!.mkdirs() }; java.io.File(System.getenv("KALENA_REAL_COVERS")!!, "$c.png").copyTo(f, overwrite = true); ArtworkRef("zz_$c", "t") }
        if (real) fakeServerCovers()
        val ctx = PlaybackContext(ContextType.PLAYLIST, "p", "Favoritas")
        val q = listOf(song("The Fate of Ophelia", "Taylor Swift").copy(id = "a", artwork = art("Showgirl")), song("Enemy", "Imagine Dragons").copy(id = "b", artwork = art("Mercury"))).mapIndexed { i, s -> QueueEntry(i, s, ctx) }
        (com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(container.player) as MutableStateFlow<PlayerUiState>).value =
            PlayerUiState(connected = true, current = q[0].song, currentIndex = 0, currentContext = ctx, durationMs = 200_000, queue = q, hasNext = true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            val layout = if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT
            CompositionLocalProvider(LocalAppContainer provides container, LocalLayoutClass provides layout, LocalOutputPlaces provides places()) {
                val state by container.player.state.collectAsStateWithLifecycle()
                val scheme = rememberCoverColorScheme(state.current?.artwork, dark = true)
                CompositionLocalProvider(LocalMaterialDark provides true, LocalSchemeBeforeBlack provides scheme, LocalCoverFollows provides true) {
                    SonoraTheme(visual = VisualPrefs(material = true), materialScheme = scheme) {
                        Box(Modifier.fillMaxSize().drawWithContent { drawContent(); finger.value?.let { drawCircle(Color.White.copy(alpha = 0.45f), 24.dp.toPx(), it) } }) {
                            MainScaffold(layout, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE)
                        }
                    }
                }
            }
        }
        repeat(25) { Thread.sleep(if (real) 40 else 10); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        compose.runOnIdle { open.value++ }; frames(90); assertTrue(has("Kalena Connect"))
    }
    private fun frames(k: Int) = repeat(k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeByFrame() }
    private fun has(d: String) = compose.onAllNodesWithContentDescription(d, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun box(t: String) = (compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes() + compose.onAllNodesWithContentDescription(t, useUnmergedTree = true).fetchSemanticsNodes()).last().boundsInRoot
    private fun text(t: String) = compose.onAllNodesWithText(t, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun shown() = text("Conectar otro aparato")
    private fun tap(p: Offset) { compose.onRoot().performTouchInput { down(p); up() }; frames(1) }
    private fun openCard() { tap(box("Kalena Connect").center); frames(70); assertTrue("the card is open", shown()) }
    private fun gone() { assertTrue("the card is gone", !shown()); assertTrue("the player is there", has("Cola")) }

    @Test fun itStaysAsOneChooses() {
        start(); openCard(); assertTrue(text("Reproduciendo")); val before = box("MOMENTUM 4").top
        tap(box("Tablet de Rubén").center); frames(60)
        assertEquals("t", active.value); assertTrue("it stays open", shown()); assertTrue(has("Volumen de Tablet de Rubén")); assertTrue(!has("Volumen de MOMENTUM 4")); assertTrue("each in its place", box("MOMENTUM 4").top < box("Tablet de Rubén").top && box("MOMENTUM 4").top <= before + 40f)
        assertTrue(has("Desconectar")); tap(box("Tablet de Rubén").center); frames(60); gone()
    }
    @Test fun aSlowDeviceSaysSo() {
        start(); openCard(); slow = 1; tap(box("Tablet de Rubén").center); frames(30); assertTrue(text("Conectando…"))
        active.value = "t"; frames(30); assertTrue(!text("Conectando…")); assertTrue(text("Reproduciendo"))
    }
    @Test fun oneThatNeverAnswersGivesUp() {
        start(); openCard(); slow = -1; tap(box("Altavoz del salón").center); frames(30); assertTrue(text("Conectando…")); frames(600)
        assertTrue(!text("Conectando…")); assertTrue(has("Volumen de MOMENTUM 4"))
    }
    @Test fun theVolumeFollowsTheFinger() {
        start(); openCard(); val b = box("Volumen de MOMENTUM 4"); val from = Offset(b.left + b.width * 0.55f, b.center.y)
        compose.onRoot().performTouchInput { down(from) }; repeat(20) { compose.onRoot().performTouchInput { moveBy(Offset(-b.width * 0.02f, 0f)) }; frames(1) }; compose.onRoot().performTouchInput { up() }; frames(20)
        assertEquals(0.15f, volume.floatValue, 0.04f); assertTrue("still open", shown())
        tap(Offset(b.left + b.width * 0.8f, b.center.y)); frames(10); assertEquals(0.8f, volume.floatValue, 0.03f)
        compose.onRoot().performTouchInput { down(Offset(b.left + b.width * 0.8f, b.center.y)); repeat(20) { moveBy(Offset(b.width * 0.03f, 0f)) }; up() }; frames(10); assertEquals(1f, volume.floatValue, 0.001f)
    }
    @Test fun outsideAndBackCloseIt() {
        start(); openCard(); tap(Offset(box("Conectar otro aparato").center.x, box("MOMENTUM 4").top - 260f)); frames(60); gone()
        openCard(); compose.runOnUiThread { back!!.onBackPressed() }; frames(60); gone(); openCard(); tap(box("Conectar otro aparato").center); frames(60); assertEquals(1, other); gone()
    }
    @Test fun inAHurry() {
        start(); val at = box("Más opciones"); val button = box("Kalena Connect").center; repeat(6) { k -> tap(button); frames(2 + 3 * k); tap(Offset(at.center.x, at.top - 6f)); frames(6 + 2 * k) }; frames(80); gone(); openCard()
        tap(box("Este móvil").center); frames(3); tap(box("Tablet de Rubén").center); frames(3); tap(box("Este móvil").center); frames(60); assertEquals("m", active.value); assertTrue(has("Volumen de Este móvil"))
    }
    /** A change of mind while the music leaves for another device: the last one chosen, and it waits for it. */
    @Test fun aChangeOfMind() {
        active.value = "m"; start(); openCard(); slow = 1; moving = true; tap(box("Tablet de Rubén").center); frames(20); tap(box("Este móvil").center); frames(200)
        assertEquals(listOf("t", "m"), picked); assertTrue("still on its way", text("Conectando…")); assertTrue(has("Volumen de Este móvil"))
        active.value = "t"; frames(10); assertTrue("it does not pass by the tablet", has("Volumen de Este móvil") && !text("Reproduciendo"))
        active.value = "m"; moving = false; frames(40); assertTrue(text("Reproduciendo")); assertTrue(!text("Conectando…")); assertTrue(has("Volumen de Este móvil"))
    }
    /** One that comes or goes does it little by little; the one chosen going away leaves the one that sounds. */
    @Test fun devicesComeAndGo() {
        start(); openCard(); fun top() = box("MOMENTUM 4").top
        var last = top(); val before = last
        fun steps(k: Int, what: String) = repeat(k) { frames(1); val y = top(); assertTrue("$what: a jump of ${y - last}", kotlin.math.abs(y - last) < 40f); last = y }
        names["n"] = "Tele"; steps(60, "it comes"); assertTrue(text("Tele")); assertTrue(last <= before)
        slow = -1; tap(box("Tele").center); frames(30); assertTrue(text("Conectando…")); last = top()
        names.remove("n"); steps(70, "it goes"); assertTrue(!text("Tele")); assertTrue(!text("Conectando…")); assertTrue(has("Volumen de MOMENTUM 4"))
    }
    @Test fun itSaysWhatIsTrue() {
        start(); openCard(); playing = false; frames(3); if (System.getProperty("shots") != null) { val b = compose.onRoot().captureToImage().asAndroidBitmap(); java.io.File(out, "esc_${tag}_pausa.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }; assertTrue(text("En pausa")); playing = null; frames(3); assertTrue(text("Sin música")); known = false; frames(3); assertTrue(has("Volumen de MOMENTUM 4"))
        assertTrue("only the card is read", compose.onAllNodesWithContentDescription("Cola").fetchSemanticsNodes().isEmpty()); compose.onNodeWithContentDescription("Volumen de MOMENTUM 4").assertExists()
    }
    /** Real names (Rubén's): the one that sounds is still the big one. */
    @Test fun hisOwnDevices() {
        names["a"] = "MOMENTUM 4 de RubenGB"; names["m"] = "Este teléfono"; names.remove("s"); active.value = "m"; start(); openCard()
        fun high(t: String) = compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot.height
        if (resources().fontScale <= 1f) assertTrue("big ${high("Este teléfono")} over ${high("MOMENTUM 4 de RubenGB")}", high("Este teléfono") > high("MOMENTUM 4 de RubenGB") * 1.12f)
    }
    private fun resources() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>().resources.configuration
    /** The help comes down with the card, whole from the first moment, never sideways. */
    @Test fun theHelpComesStraight() {
        start(); openCard(); hint = "Abre Kalena con tu cuenta en otro móvil o tablet y aparecerá aquí."
        fun x() = compose.onAllNodesWithText(hint!!, useUnmergedTree = true).fetchSemanticsNodes().lastOrNull()?.positionInRoot?.x
        val seen = (0 until 60).mapNotNull { frames(1); x() }; assertTrue(seen.size > 40); assertEquals("it moved sideways: $seen", 1, seen.distinct().size)
    }
    /** The phone has 15 levels: what the bar says while held is what there is when let go. */
    @Test fun theVolumeStaysWhereItIsLeft() {
        steps = 15; volume.floatValue = 1f / 15; start(); openCard(); val b = box("Volumen de MOMENTUM 4")
        val said = { compose.onAllNodesWithContentDescription("Volumen de MOMENTUM 4", useUnmergedTree = true).fetchSemanticsNodes().last().config[androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo].current }
        compose.onRoot().performTouchInput { down(Offset(b.left + b.width * 0.07f, b.center.y)) }
        repeat(12) { compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(b.width * 0.004f + 3f, 0f)) }; frames(1); assertEquals("a level: ${said()}", 0f, said() * 15 - Math.round(said() * 15), 0.001f) }
        val held = said(); compose.onRoot().performTouchInput { advanceEventTime(16); up() }; frames(60); assertEquals(held, said(), 0.0001f)
    }

    /** Every name as tall as the others, in a row and in big (Rubén, 27-dic). */
    @Test fun theNamesAreOneSize() {
        start(); openCard(); fun high(t: String) = compose.onAllNodesWithText(t, useUnmergedTree = true).fetchSemanticsNodes().last().boundsInRoot.height
        val big = high("MOMENTUM 4"); val rows = listOf("Este móvil", "Tablet de Rubén", "Altavoz del salón").map { high(it) }; assertEquals(rows.toString(), 1, rows.distinct().size); assertTrue(rows[0] > high("Vinculado")); assertTrue(big >= rows[0])
        tap(box("Tablet de Rubén").center); frames(80); assertEquals(big, high("Tablet de Rubén"), 1f); assertEquals(rows[0], high("MOMENTUM 4"), 1f)
        names["n"] = "Barra de sonido del salón grande de casa"; frames(80); assertEquals("a very long one does not make the rest tiny", rows[0], high("MOMENTUM 4"), 1f)
    }
    @Test fun aDoubleTapOnTheButton() {
        start(); val b = box("Kalena Connect").center; tap(b); frames(4); tap(b); frames(70); assertTrue(shown()); assertEquals(0, other); assertTrue(picked.isEmpty())
    }

    /** From the queue and back to it. */
    @Test fun overTheQueue() {
        start(); tap(box("Cola").center); frames(70); val inQueue = has("Cerrar la cola"); if (!inQueue) return
        openCard(); compose.runOnUiThread { back!!.onBackPressed() }; frames(60); assertTrue("back in the queue", has("Cerrar la cola")); assertTrue(!shown())
    }

    /** The pictures for Rubén of each thing. */
    @Test fun scenes() {
        assumeTrue(System.getProperty("shots") != null && System.getenv("KALENA_REAL_COVERS") != null); 
        // (On the tablet, this device is the tablet.)
        val mine = if (tablet) "Esta tablet" else "Este teléfono"; val yours = if (tablet) "Móvil de Rubén" else "Tablet de Rubén"
        names["m"] = mine; names["t"] = yours; if (tablet) { icons["m"] = Icons.Rounded.TabletAndroid; icons["t"] = Icons.Rounded.PhoneAndroid }
        start(real = true)
        fun shot(name: String) { val b = compose.onRoot().captureToImage().asAndroidBitmap(); java.io.File(out, "esc_${tag}_$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }; b.recycle() }
        fun scenes(at: String) {
            shot("${at}antes"); openCard(); shot("${at}abierta"); there = "En uso"; frames(5); shot("${at}sonando"); there = "Kalena"
            slow = 1; moving = true; tap(box(yours).center); frames(40); shot("${at}cambio1")
            tap(box(mine).center); frames(40); shot("${at}cambio2")
            active.value = "m"; coming = null; moving = false; slow = 0; frames(40); shot("${at}cambio3")
            active.value = "t"; frames(60); shot("${at}otro"); volume.floatValue = 0.8f; frames(40); shot("${at}otro2"); active.value = "a"; volume.floatValue = 0.55f; frames(60)
            names["n"] = "Tele del salón"; frames(6); shot("${at}llega1"); frames(6); shot("${at}llega2"); frames(50); shot("${at}llega3"); names.remove("n"); frames(60)
            val all = names.toMap(); active.value = "m"; listOf("a", "t", "s").forEach { names.remove(it) }; hint = "Abre Kalena con tu cuenta en otro móvil o tablet y aparecerá aquí."; frames(80); shot("${at}solo")
            hint = null; names.putAll(all); active.value = "a"; frames(80); compose.runOnUiThread { back!!.onBackPressed() }; frames(60)
        }
        scenes("")
        if (tablet) { tap(box("Pantalla completa").center); frames(70); scenes("grande_") }
    }

    @Test fun film() {
        assumeTrue(System.getProperty("shots") != null && System.getenv("KALENA_REAL_COVERS") != null); start(real = true)
        fun film(k: Int) = repeat(k) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32)
            val b = compose.onRoot().captureToImage().asAndroidBitmap(); val s = if (tablet) android.graphics.Bitmap.createScaledBitmap(b, b.width / 4 * 2, b.height / 4 * 2, true) else b
            java.io.File(out, "salida_%s_%03d.jpg".format(tag, n++)).outputStream().use { s.compress(android.graphics.Bitmap.CompressFormat.JPEG, 91, it) }; b.recycle(); if (n % 10 == 0) System.gc()
        }
        fun touch(p: Offset) { finger.value = p; compose.onRoot().performTouchInput { down(p) }; film(3); compose.onRoot().performTouchInput { up() }; finger.value = null }
        fun round() {
            film(10); touch(box("Kalena Connect").center); film(34)
            slow = 1; touch(box("Tablet de Rubén").center); film(24); active.value = "t"; slow = 0; film(22)
            val b = box("Volumen de Tablet de Rubén"); var p = Offset(b.left + b.width * 0.55f, b.center.y); finger.value = p; compose.onRoot().performTouchInput { down(p) }; film(2)
            repeat(22) { val d = b.width * (if (it < 14) 0.02f else -0.025f); p += Offset(d, 0f); finger.value = p; compose.onRoot().performTouchInput { moveBy(Offset(d, 0f)) }; film(1) }
            compose.onRoot().performTouchInput { up() }; finger.value = null; film(10)
            touch(box("MOMENTUM 4").center); film(24)
            touch(Offset(box("Conectar otro aparato").center.x, box("MOMENTUM 4").top - 260f)); film(22)
        }
        round()
        if (tablet) { touch(box("Pantalla completa").center); film(34); round() }
    }
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class OutputCardTabletTest : OutputCardTest() { override val tablet = true; override val tag = "tablet" }
@org.robolectric.annotation.Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
class OutputCardSmallTest : OutputCardTest() { override val tag = "chico" }
