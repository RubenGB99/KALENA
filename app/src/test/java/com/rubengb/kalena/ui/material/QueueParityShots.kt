package com.rubengb.kalena.ui.material

import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.domain.model.PlaybackContext
import com.rubengb.kalena.player.PlayerUiState
import com.rubengb.kalena.player.QueueEntry
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 3.3.0 (Jorge, 18-nov: only the look differs between Galaxy and Material): Material's queue with
 * what Galaxy's has — the three toggles, «Historial» with «Borrar», «De …», «Vaciar» and the
 * automatic songs.
 */
open class QueueParityShots : MaterialShots() {
    @Test fun fullQueue() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val album = PlaybackContext(ContextType.ALBUM, "al1", "Short n' Sweet")
        val titles = listOf("Taste", "Please Please Please", "Good Graces", "Sharpest Tool", "Coincidence", "Bed Chem")
        val mine = titles.mapIndexed { i, t -> QueueEntry(i, song(t, "Sabrina Carpenter"), album) }
        val auto = listOf("Espresso", "Feather").mapIndexed { i, t -> QueueEntry(6 + i, song(t, "Sabrina Carpenter"), PlaybackContext.Autoplay) }
        val f = com.rubengb.kalena.player.PlayerConnection::class.java.getDeclaredField("_state").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val flow = f.get(container.player) as kotlinx.coroutines.flow.MutableStateFlow<PlayerUiState>
        flow.value = PlayerUiState(
            connected = true, current = mine[2].song, currentIndex = 2, currentContext = album, isPlaying = true, playWhenReady = true,
            durationMs = 200_000, shuffle = true, repeatMode = androidx.media3.common.Player.REPEAT_MODE_ALL, queue = mine + auto, hasNext = true, hasPrevious = true,
        )
        compose.mainClock.autoAdvance = false
        setMaterial(0xFFE91E63.toInt()) { MaterialQueueSheet(container.player.state.value, onDismiss = {}) }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("cola_paridad")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class QueueParityTabletShots : QueueParityShots() {
    override val tablet = true
}
