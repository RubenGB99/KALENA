package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.components.ArtSize
import com.rubengb.kalena.ui.components.Artwork
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Rubén, 11-nov, 00:25: where the album cards' ⋮ goes, the options side by side (his covers). */
@Config(qualifiers = "w383dp-h830dp-xxhdpi")
class CardMoreShots : MaterialShots() {
    private fun grid(style: CardMore, name: String) {
        assumeTrue(System.getProperty("shots") != null)
        cardMore = style
        fakeServerCovers()
        val cards = listOf(
            Triple("cv-adele", "30", "Adele"), Triple("cv-imagine", "Mercury - Act 1", "Imagine Dragons"),
            Triple("cv-katseye2", "BEAUTIFUL CHAOS", "KATSEYE"), Triple("cv-shawn", "Shawn Mendes", "Shawn Mendes"),
        )
        setMaterial(0xFFB4635A.toInt()) {
            Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                cards.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { (id, t, a) ->
                            Column(Modifier.weight(1f)) {
                                CoverCard(t, a, pinned = false, downloaded = false,
                                    cover = { m -> Artwork(ArtworkRef(id, "t"), contentDescription = null, modifier = m, size = ArtSize.MEDIUM) },
                                    onOpen = {}, onLong = {}, onMore = {}, menu = {})
                            }
                        }
                    }
                }
            }
        }
        repeat(20) { Thread.sleep(80); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        shot(name)
        cardMore = CardMore.OVERLAY
    }

    @Test fun now() = grid(CardMore.OVERLAY, "card_more_now")
    @Test fun notch() = grid(CardMore.NOTCH, "card_more_notch")
    @Test fun below() = grid(CardMore.BELOW, "card_more_below")
    @Test fun bare() = grid(CardMore.BARE, "card_more_bare")
    @Test fun scrim() = grid(CardMore.SCRIM, "card_more_scrim")
    @Test fun none() = grid(CardMore.NONE, "card_more_none")
}
