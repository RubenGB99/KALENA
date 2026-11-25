package com.rubengb.kalena.ui.material

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Jorge, 25-nov (a screenshot of Playlists, ClassicFest pinned): «Pon la chincheta en la parte
 * derecha a la altura del texto y que ese espacio se ajuste el tamaño dependiendo del contenido».
 * The tinted playlist cards with the name on the cover: one line under it, «74 canciones» with the
 * pin at its right, the same height pinned or not; with the name under the cover, two lines.
 */
open class PinnedCardShots : MaterialShots() {
    private val heights = HashMap<String, Int>()

    @Composable
    private fun Card(key: String, title: String, pinned: Boolean, downloaded: Boolean, tint: Color) {
        Box(Modifier.onGloballyPositioned { heights[key] = it.size.height }) {
            CoverCard(
                title = title, subtitle = "74 canciones", pinned = pinned, downloaded = downloaded,
                cover = { m -> Box(m.background(Color(0xFF6A2C8C))) },
                onOpen = {}, onLong = null, onMore = {}, tint = tint, menu = {},
            )
        }
    }

    @Test fun pinAtTheRightOfWhatItHolds() {
        setMaterial(0xFFE91E63.toInt()) {
            Column(Modifier.fillMaxSize().background(Color(0xFF1C1A22)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(160.dp)) { Card("plain", "", pinned = false, downloaded = false, tint = Color(0xFF5B5440)) }
                    Box(Modifier.width(160.dp)) { Card("pinned", "", pinned = true, downloaded = false, tint = Color(0xFF5A1E48)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(160.dp)) { Card("both", "", pinned = true, downloaded = true, tint = Color(0xFF3E2A5A)) }
                    Box(Modifier.width(160.dp)) { Card("named", "ClassicFest", pinned = true, downloaded = false, tint = Color(0xFF5A1E48)) }
                }
                Box(Modifier.fillMaxWidth()) { Card("wide", "", pinned = true, downloaded = false, tint = Color(0xFF5A1E48)) }
            }
        }
        compose.waitForIdle()
        shot("pinned_cards")
        val plain = heights["plain"]!!
        assertEquals("pinned or not, the same height", plain, heights["pinned"])
        assertEquals(plain, heights["both"])
        assertTrue("the name under the cover: one more line", heights["named"]!! > plain + 10)
        // With the name on the cover, only one line under it: the card's width plus about a line.
        val w = with(compose.density) { 160.dp.toPx() }
        assertTrue("no empty line kept under the cover: $plain for a card ${w}px wide", plain < w + with(compose.density) { 44.dp.toPx() })
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PinnedCardShotsTablet : PinnedCardShots() {
    override val tablet = true
}
