package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.home.QuickAccessGrid
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Inicio's pieces in style Material. */
class HomeShots : MaterialShots() {
    @Test fun recents() {
        assumeTrue(System.getProperty("shots") != null)
        val items = listOf(
            Triple("Romance", ContextType.ALBUM, 352f), Triple("Imagine Dragons", ContextType.ARTIST, 280f), Triple("LOS40", ContextType.PLAYLIST, 0f),
            Triple("Believer", ContextType.ALBUM, 285f), Triple("Camila Cabello", ContextType.ARTIST, 330f), Triple("FOUR", ContextType.ALBUM, 30f),
            Triple("Safe and Sound", ContextType.ALBUM, 160f), Triple("Una playlist con un nombre muy largo", ContextType.PLAYLIST, 210f),
        ).mapIndexed { i, (t, k, h) -> QuickItem(if (t == "LOS40") "radio:los40" else "q$i", k, t, null, null, localCover = cover("q$i", h)) }
        setMaterial(0xFFE91E63.toInt()) {
            Column(Modifier.padding(top = 24.dp)) { QuickAccessGrid(items, 2, playingContextId = "q3") {} }
        }
        compose.waitForIdle()
        repeat(10) { Thread.sleep(200); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        shot("home_recents")
    }
}
