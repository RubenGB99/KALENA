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
                        CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph, LocalQueueMove provides { a, b ->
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
        fun button() = compose.onAllNodesWithContentDescription("Cola").onLast().fetchSemanticsNode().boundsInRoot.center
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
        // A song held does not push the others down.
        film(12)
        tap(button()); film(34)
        take("Delicate", 640f, 44)
        tap(button()); film(28)
    }
}

/** The tablet's side panel. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PlayerQueuePanelShots : PlayerQueueShots() { override val tablet = true; override val tag = "panel"; override val width = 420.dp }

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class PlayerQueueStandingShots : PlayerQueueShots() { override val tablet = true; override val tag = "vertical" }
