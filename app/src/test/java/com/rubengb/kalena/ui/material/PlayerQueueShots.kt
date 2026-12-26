package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalAppContainer
import com.rubengb.kalena.ui.navigation.LocalLayoutClass
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import com.rubengb.kalena.ui.theme.SonoraTheme
import com.rubengb.kalena.ui.theme.VisualPrefs
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The queue in the player's place (3.16.5), for a video: the cover flies up, a song is moved, and back. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class PlayerQueueShots : MaterialShots() {
    private val dir = System.getenv("KALENA_REAL_COVERS")
    protected open val tag = "movil"
    protected open val reach = 640f
    protected open val width: androidx.compose.ui.unit.Dp? = null
    private var n = 0

    @Test fun film() {
        assumeTrue(System.getProperty("shots") != null && dir != null)
        fakeServerCovers()
        fun real(name: String): ArtworkRef {
            val f = java.io.File(out, "covers/zz_$name.png").also { it.parentFile!!.mkdirs() }
            java.io.File(dir!!, "$name.png").copyTo(f, overwrite = true); return ArtworkRef("zz_$name", "t")
        }
        val all = listOf(
            Triple("LOOM", "Eyes Closed", "Imagine Dragons"), Triple("tpwk", "Ribs", "Lorde"),
            Triple("Showgirl", "The Fate of Ophelia", "Taylor Swift"), Triple("Mercury", "Enemy", "Imagine Dragons"), Triple("reputation", "Delicate", "Taylor Swift"),
            Triple("OASIS", "LA CANCIÓN", "J Balvin, Bad Bunny"), Triple("futurenostalgia", "Levitating", "Dua Lipa"), Triple("soclosetowhat", "Sports car", "Tate McRae"),
            Triple("iusedtothink", "Greedy", "Tate McRae"), Triple("thinklater", "exes", "Tate McRae"), Triple("housewife", "Housewife", "Artista"), Triple("justkeepwatching", "Just Keep Watching", "Tate McRae"),
        )
        val ctx = PlaybackContext(ContextType.PLAYLIST, "p", "Favoritas")
        val q = all.mapIndexed { i, (c, t, a) -> QueueEntry(i, song(t, a).copy(id = "s$i", artwork = real(c)), if (i < 9) ctx else PlaybackContext.Autoplay) }
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<PlayerUiState>
        flow.value = PlayerUiState(connected = true, current = q[2].song, currentIndex = 2, currentContext = ctx, isPlaying = false, playWhenReady = false, durationMs = 200_000, queue = q, hasNext = true, hasPrevious = true)
        val finger = mutableStateOf<Offset?>(null)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                val state by container.player.state.collectAsStateWithLifecycle()
                val scheme = rememberCoverColorScheme(state.current?.artwork, dark = !lightTheme)
                CompositionLocalProvider(LocalMaterialDark provides !lightTheme, LocalSchemeBeforeBlack provides scheme, LocalCoverFollows provides true) {
                    SonoraTheme(visual = VisualPrefs(material = true), materialScheme = scheme) {
                        val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }
                        val morph = remember { PlayerMorph() }
                        LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
                        CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph, LocalQueueRemove provides { a -> flow.value = flow.value.let { s -> s.copy(queue = s.queue.filter { it.index != a }.mapIndexed { i, e -> e.copy(index = i) }) } }, LocalQueueMove provides { a, b ->
                            flow.value = flow.value.let { s -> s.copy(queue = s.queue.toMutableList().apply { add(b, removeAt(a)) }.mapIndexed { i, e -> e.copy(index = i) }) }
                        }) {
                            Box((width?.let { Modifier.requiredWidth(it) } ?: Modifier.fillMaxSize()).drawWithContent {
                                drawContent(); finger.value?.let { drawCircle(Color.White.copy(alpha = 0.45f), 24.dp.toPx(), it) }
                            }) { MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {}, onToggleFull = if (tablet) ({}) else null, isFull = { width == null }) }
                        }
                    }
                }
            }
        }
        repeat(30) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        fun film(times: Int) = repeat(times) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32)
            val b = compose.onRoot().captureToImage().asAndroidBitmap()
            java.io.File(out, "colarep_%s_%03d.jpg".format(tag, n++)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            b.recycle()
        }
        fun tap(at: Offset) { finger.value = at; compose.onRoot().performTouchInput { down(at) }; film(3); compose.onRoot().performTouchInput { up() }; finger.value = null }
        fun button() = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Cola", substring = true, ignoreCase = true) and androidx.compose.ui.test.hasClickAction()).onLast().fetchSemanticsNode().boundsInRoot.center
        fun path(title: String, steps: List<Pair<Float, Int>>) {
            var p = compose.onAllNodesWithContentDescription("Mover $title", useUnmergedTree = true).onLast().fetchSemanticsNode().boundsInRoot.center
            finger.value = p; compose.onRoot().performTouchInput { down(p) }; film(8)
            for ((by, n) in steps) for (s in 1..n) {
                val e = { x: Float -> x * x * (3 - 2 * x) }
                val d = by * (e(s / n.toFloat()) - e((s - 1) / n.toFloat())) + if (by == 0f && s % 2 == 0) 1f else 0f
                p += Offset(0f, d); finger.value = p; compose.onRoot().performTouchInput { moveBy(Offset(0f, d)) }; film(1)
            }
            compose.onRoot().performTouchInput { up() }; finger.value = null; film(26)
        }
        fun swipe(title: String, by: Float) {
            val row = compose.onAllNodesWithText(title, useUnmergedTree = true).onLast().fetchSemanticsNode().positionInRoot
            val right = compose.onRoot().fetchSemanticsNode().size.width - 200f
            var p = Offset(right, row.y + 24f); finger.value = p; compose.onRoot().performTouchInput { down(p) }; film(2)
            repeat(16) { p += Offset(by / 16, 0f); finger.value = p; compose.onRoot().performTouchInput { advanceEventTime(16); moveBy(Offset(by / 16, 0f)) }; film(1) }
            film(3); compose.onRoot().performTouchInput { advanceEventTime(100); up() }; finger.value = null
        }
        fun take(title: String, by: Float, steps: Int) {
            val h = compose.onAllNodesWithContentDescription("Mover $title", useUnmergedTree = true).onLast().fetchSemanticsNode().boundsInRoot.center
            var p = h
            val before = compose.onAllNodesWithText("Enemy", useUnmergedTree = true).onLast().fetchSemanticsNode().positionInRoot.y
            finger.value = p; compose.onRoot().performTouchInput { down(p) }; film(12)
            for (s in 1..steps) {
                val e = { x: Float -> x * x * (3 - 2 * x) }
                val d = by * (e(s / steps.toFloat()) - e((s - 1) / steps.toFloat()))
                p += Offset(0f, d); finger.value = p; compose.onRoot().performTouchInput { moveBy(Offset(0f, d)) }; film(1)
            }
            val first = compose.onAllNodesWithText("Enemy", useUnmergedTree = true).onLast().fetchSemanticsNode().positionInRoot.y
            org.junit.Assert.assertEquals("the list moved", before, first, 2f)
            film(8); compose.onRoot().performTouchInput { up() }; finger.value = null; film(28)
        }
        film(10); tap(button()); film(30)
        // One of yours down among Kalena's and let go there; one of Kalena's up over everything.
        path("Delicate", listOf(reach to 40, 0f to 14)); if (reach > 300f) path("exes", listOf(-reach * 1.1f to 44, 0f to 10))
        // A short swipe and its button; two long ones.
        swipe("Enemy", -170f); film(24)
        val b = compose.onAllNodesWithContentDescription("Quitar").onLast().fetchSemanticsNode().boundsInRoot.center; tap(b); film(26)
        for (t in listOf("LA CANCIÓN", "Levitating")) { swipe(t, -560f); film(26) }
        tap(button()); film(26)
    }
}

/** The tablet's side panel. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerQueuePanelShots : PlayerQueueShots() { override val tablet = true; override val tag = "panel"; override val width = 420.dp }

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class PlayerQueueStandingShots : PlayerQueueShots() { override val tablet = true; override val tag = "vertical" }

/** The whole tablet, the app behind: the side panel, then the whole screen. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
open class TabletQueueFilm : MaterialShots() {
    override val tablet = true
    private val dir = System.getenv("KALENA_REAL_COVERS")
    protected open val tag = "tumbada"
    private var n = 0

    @Test fun film() {
        assumeTrue(System.getProperty("shots") != null && dir != null)
        fakeServerCovers()
        fun real(name: String): ArtworkRef {
            val f = java.io.File(out, "covers/zz_$name.png").also { it.parentFile!!.mkdirs() }
            java.io.File(dir!!, "$name.png").copyTo(f, overwrite = true); return ArtworkRef("zz_$name", "t")
        }
        val all = listOf(
            Triple("LOOM", "Eyes Closed", "Imagine Dragons"), Triple("tpwk", "Ribs", "Lorde"),
            Triple("Showgirl", "The Fate of Ophelia", "Taylor Swift"), Triple("Mercury", "Enemy", "Imagine Dragons"), Triple("reputation", "Delicate", "Taylor Swift"),
            Triple("OASIS", "LA CANCIÓN", "J Balvin, Bad Bunny"), Triple("futurenostalgia", "Levitating", "Dua Lipa"), Triple("soclosetowhat", "Sports car", "Tate McRae"),
            Triple("iusedtothink", "Greedy", "Tate McRae"), Triple("thinklater", "exes", "Tate McRae"), Triple("housewife", "Housewife", "Artista"), Triple("justkeepwatching", "Just Keep Watching", "Tate McRae"),
        )
        val ctx = PlaybackContext(ContextType.PLAYLIST, "p", "Favoritas")
        val q = all.mapIndexed { i, (c, t, a) -> QueueEntry(i, song(t, a).copy(id = "s$i", artwork = real(c)), if (i < 9) ctx else PlaybackContext.Autoplay) }
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<PlayerUiState>
        flow.value = PlayerUiState(connected = true, current = q[2].song, currentIndex = 2, currentContext = ctx, isPlaying = false, playWhenReady = false, durationMs = 200_000, queue = q, hasNext = true, hasPrevious = true)
        val finger = mutableStateOf<Offset?>(null)
        val open = kotlinx.coroutines.flow.MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container, LocalLayoutClass provides LayoutClass.EXPANDED, LocalQueueMove provides { a, b ->
                flow.value = flow.value.let { s -> s.copy(queue = s.queue.toMutableList().apply { add(b, removeAt(a)) }.mapIndexed { i, e -> e.copy(index = i) }) }
            }) {
                val state by container.player.state.collectAsStateWithLifecycle()
                val scheme = rememberCoverColorScheme(state.current?.artwork, dark = true)
                CompositionLocalProvider(LocalMaterialDark provides true, LocalSchemeBeforeBlack provides scheme, LocalCoverFollows provides true) {
                    SonoraTheme(visual = VisualPrefs(material = true), materialScheme = scheme) {
                        Box(Modifier.fillMaxSize().drawWithContent { drawContent(); finger.value?.let { drawCircle(Color.White.copy(alpha = 0.45f), 24.dp.toPx(), it) } }) {
                            com.rubengb.kalena.ui.navigation.MainScaffold(LayoutClass.EXPANDED, open, com.rubengb.kalena.data.settings.ScreenMode.TABLET)
                        }
                    }
                }
            }
        }
        fun settle(k: Int) = repeat(k) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        settle(30); compose.runOnIdle { open.value = 1 }; settle(20)
        fun film(times: Int) = repeat(times) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32)
            val b = compose.onRoot().captureToImage().asAndroidBitmap()
            val small = android.graphics.Bitmap.createScaledBitmap(b, b.width / 2 / 2 * 2, b.height / 2 / 2 * 2, true)
            java.io.File(out, "colatab_%s_%03d.jpg".format(tag, n++)).outputStream().use { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
            b.recycle(); small.recycle(); if (n % 10 == 0) System.gc()
        }
        fun tap(at: Offset) { finger.value = at; compose.onRoot().performTouchInput { down(at) }; film(3); compose.onRoot().performTouchInput { up() }; finger.value = null }
        fun desc(t: String) = compose.onAllNodesWithContentDescription(t, useUnmergedTree = true).onLast().fetchSemanticsNode().boundsInRoot.center
        fun take(title: String, by: Float, steps: Int) {
            var p = desc("Mover $title")
            finger.value = p; compose.onRoot().performTouchInput { down(p) }; film(12)
            for (s in 1..steps) {
                val e = { x: Float -> x * x * (3 - 2 * x) }
                val d = by * (e(s / steps.toFloat()) - e((s - 1) / steps.toFloat()))
                p += Offset(0f, d); finger.value = p; compose.onRoot().performTouchInput { moveBy(Offset(0f, d)) }; film(1)
            }
            film(8); compose.onRoot().performTouchInput { up() }; finger.value = null; film(26)
        }
        film(14); tap(desc("Cola")); film(34)
        take("Delicate", 520f, 40)
        tap(desc("Cerrar la cola")); film(26)
        tap(desc("Pantalla completa")); film(36)
        shotNow("colatab_${tag}_entera")
        val tab = compose.onAllNodesWithText("Cola", useUnmergedTree = true).fetchSemanticsNodes()
        if (tab.isNotEmpty()) { tap(tab.last().boundsInRoot.center); film(22) } else { tap(desc("Cola")); film(34) }
        val firstAt = compose.onAllNodesWithText("Enemy", useUnmergedTree = true).onLast().fetchSemanticsNode().positionInRoot.y
        take("Levitating", -300f, 36)
        if (tab.isEmpty()) {
            val top = compose.onAllNodesWithText("Levitating", useUnmergedTree = true).onLast().fetchSemanticsNode().positionInRoot.y
            org.junit.Assert.assertEquals("the list slid", firstAt, top, 2f)
            tap(desc("Cerrar la cola")); film(28)
        }
    }
    private fun shotNow(name: String) = compose.onRoot().captureToImage().asAndroidBitmap().let { b -> java.io.File(out, "$name.jpg").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) } }
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class TabletQueueStandingFilm : TabletQueueFilm() { override val tag = "depie" }

@org.robolectric.annotation.Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.3f)
class PlayerQueueSmallShots : PlayerQueueShots() { override val tag = "chico"; override val reach = 120f }

@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
class PlayerQueueLightShots : PlayerQueueShots() { override val tag = "claro"; override val lightTheme = true }

/** The output picker's proposals (26-dic). */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class OutputTrialShots : MaterialShots() {
    protected open val cover = "Showgirl"
    private fun shoot(n: Int) {
        assumeTrue(System.getProperty("shots") != null); fakeServerCovers()
        val f0 = java.io.File(out, "covers/zz_$cover.png").also { it.parentFile!!.mkdirs() }; java.io.File(System.getenv("KALENA_REAL_COVERS")!!, "$cover.png").copyTo(f0, overwrite = true)
        val now = (if (cover == "Showgirl") song("The Fate of Ophelia", "Taylor Swift") else song("Sports car", "Tate McRae")).copy(artwork = ArtworkRef("zz_$cover", "t"))
        queue(listOf(now), 0); compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalAppContainer provides container, LocalOutputTrial provides n, LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                val state by container.player.state.collectAsStateWithLifecycle()
                val scheme = rememberCoverColorScheme(state.current?.artwork, dark = !lightTheme)
                CompositionLocalProvider(LocalMaterialDark provides !lightTheme, LocalSchemeBeforeBlack provides scheme, LocalCoverFollows provides true) {
                    SonoraTheme(visual = VisualPrefs(material = true), materialScheme = scheme) {
                        val open = remember { kotlinx.coroutines.flow.MutableStateFlow(0) }
                        if (tablet) { com.rubengb.kalena.ui.navigation.MainScaffold(LayoutClass.EXPANDED, open, com.rubengb.kalena.data.settings.ScreenMode.TABLET); LaunchedEffect(Unit) { kotlinx.coroutines.delay(800); open.value = 1 } }
                        else {
                            val nav = rememberNavController(); val navigator = remember(nav) { AppNavigator(nav) {} }; val morph = remember { PlayerMorph() }
                            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
                            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) { MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {}) }
                        }
                    }
                }
            }
        }
        repeat(45) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("salida_${n}_$cover")
    }
    @Test fun now() { if (System.getProperty("shots") != null) shoot(0) }
    @Test fun one() = shoot(1)
    @Test fun two() = shoot(2)
    @Test fun three() = shoot(3)
}
class OutputTrialLightShots : OutputTrialShots() { override val cover = "soclosetowhat"; override val lightTheme = true }
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class OutputTrialTabletShots : OutputTrialShots() { override val tablet = true }
