package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Moving songs in the queue (3.16.5), for a video: a dot shows the finger. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class QueueVideoShots : MaterialShots() {
    private val dir = System.getenv("KALENA_REAL_COVERS")
    private var n = 0

    @Test fun film() {
        assumeTrue(System.getProperty("shots") != null && dir != null)
        fakeServerCovers()
        fun real(name: String): ArtworkRef {
            val f = java.io.File(out, "covers/zz_$name.png").also { it.parentFile!!.mkdirs() }
            java.io.File(dir!!, "$name.png").copyTo(f, overwrite = true); return ArtworkRef("zz_$name", "t")
        }
        val all = listOf(
            Triple("Showgirl", "The Fate of Ophelia", "Taylor Swift"), Triple("Mercury", "Enemy", "Imagine Dragons"), Triple("reputation", "Delicate", "Taylor Swift"),
            Triple("OASIS", "LA CANCIÓN", "J Balvin, Bad Bunny"), Triple("futurenostalgia", "Levitating", "Dua Lipa"), Triple("soclosetowhat", "Sports car", "Tate McRae"),
            Triple("tpwk", "Ribs", "Lorde"), Triple("LOOM", "Eyes Closed", "Imagine Dragons"), Triple("thinklater", "greedy", "Tate McRae"), Triple("housewife", "Housewife", "Artista"),
        )
        val ctx = PlaybackContext(ContextType.PLAYLIST, "p", "Favoritas")
        val q = all.mapIndexed { i, (c, t, a) -> QueueEntry(i, song(t, a).copy(id = "s$i", artwork = real(c)), if (i < 6) ctx else PlaybackContext.Autoplay) }
        val state = mutableStateOf(PlayerUiState(connected = true, current = q[0].song, currentIndex = 0, currentContext = ctx, isPlaying = true, queue = q))
        val finger = mutableStateOf<Offset?>(null)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFB4635A.toInt()) {
            Box(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow).drawWithContent {
                drawContent(); finger.value?.let { drawCircle(Color.White.copy(alpha = 0.45f), 26.dp.toPx(), it) }
            }) {
                MaterialQueueSheet(state.value, onDismiss = {}, inline = Modifier.widthIn(max = 640.dp).padding(horizontal = 16.dp, vertical = 24.dp), inlineTitle = true, move = { a, b ->
                    state.value = state.value.let { s -> s.copy(queue = s.queue.toMutableList().apply { add(b, removeAt(a)) }.mapIndexed { i, e -> e.copy(index = i) }) }
                })
            }
        }
        repeat(25) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        fun film(times: Int) = repeat(times) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(32)
            val b = compose.onRoot().captureToImage().asAndroidBitmap()
            java.io.File(out, "cola_%s_%03d.jpg".format(if (tablet) "tab" else "movil", n++)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
            b.recycle()
        }
        fun take(title: String, by: Float, steps: Int) {
            val row = compose.onAllNodesWithText(title, useUnmergedTree = true).fetchSemanticsNodes().first().positionInRoot
            val right = compose.onAllNodesWithText("Vaciar").fetchSemanticsNodes().first().boundsInRoot.right
            var p = Offset(right - 40f, row.y + 30f)
            finger.value = p; compose.onRoot().performTouchInput { down(p) }; film(8)
            for (s in 1..steps) {
                val e = { x: Float -> x * x * (3 - 2 * x) }
                val d = by * (e(s / steps.toFloat()) - e((s - 1) / steps.toFloat()))
                p += Offset(0f, d); finger.value = p; compose.onRoot().performTouchInput { moveBy(Offset(0f, d)) }; film(1)
            }
            film(6); compose.onRoot().performTouchInput { up() }; finger.value = null; film(22)
        }
        film(10)
        take("Enemy", 400f, 40)
        take("Eyes Closed", -640f, 50)
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class QueueVideoTabletShots : QueueVideoShots() { override val tablet = true }
