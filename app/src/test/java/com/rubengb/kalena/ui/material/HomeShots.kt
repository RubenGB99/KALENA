package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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

    @Test fun sections() {
        assumeTrue(System.getProperty("shots") != null)
        val mixes = (1..3).map { com.rubengb.kalena.data.repository.SmartMix("m$it", "Mezcla $it", "Camila Cabello, Dua Lipa, Aitana y más", com.rubengb.kalena.data.repository.MixSource.Favorites, covers = List(4) { k -> com.rubengb.kalena.domain.model.ArtworkRef("x$it$k", null) }) }
        setMaterial(0xFF3D7F7E.toInt()) {
            Column {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 31.dp)
                }
                com.rubengb.kalena.ui.components.SectionHeader("Mezclas del día", subtitle = "Creadas al momento con tu propia música")
                com.rubengb.kalena.ui.components.Carousel(mixes, key = { it.key }) { com.rubengb.kalena.ui.home.SmartMixCard(it) {} }
                com.rubengb.kalena.ui.components.SectionHeader("Vuelve a escuchar", onSeeAll = {})
            }
        }
        compose.waitForIdle()
        shot("home_sections")
    }
}
