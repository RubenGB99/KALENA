package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Jorge, 11-dic: «el diseño de la cola en la tablet (Material) no me gusta»: the tablet's whole-screen player with the queue beside. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class QueueTabletShots : MaterialShots() {
    override val tablet = true

    @Test fun tabletQueue() = render(1, "cola_tablet_1")
    @Test fun tabletQueueNoBox() = render(2, "cola_tablet_2")

    private fun render(look: Int, name: String) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        kotlinx.coroutines.runBlocking { container.settings.update { it.copy(showLyrics = false) } }
        val album = PlaybackContext(ContextType.ALBUM, "al1", "Short n' Sweet")
        val titles = listOf("Taste", "Please Please Please", "Good Graces", "Sharpest Tool", "Coincidence", "Bed Chem", "Juno", "Lie To Girls")
        val mine = titles.mapIndexed { i, t -> QueueEntry(i, song(t, "Sabrina Carpenter"), album) }
        val auto = listOf("Espresso", "Feather").mapIndexed { i, t -> QueueEntry(8 + i, song(t, "Sabrina Carpenter"), PlaybackContext.Autoplay) }
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<PlayerUiState>
        flow.value = PlayerUiState(
            connected = true, current = mine[2].song, currentIndex = 2, currentContext = album, isPlaying = true, playWhenReady = true,
            durationMs = 200_000, shuffle = true, repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL, queue = mine + auto, hasNext = true, hasPrevious = true,
        )
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) {
                CompositionLocalProvider(LocalTabletQueueLook provides look) {
                    MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {}, onToggleFull = {}, isFull = { true })
                }
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot(name)
    }
}
