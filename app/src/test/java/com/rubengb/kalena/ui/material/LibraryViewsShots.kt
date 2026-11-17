package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.data.settings.ViewMode
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.library.LibItem
import com.rubengb.kalena.ui.library.LibItemView
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Jorge, 17-nov (3.2.1): Biblioteca's other views in Material (the album cards, the wide list, the
 * artists' cards and list) were glass and grey; now solid, each in its cover's colour. And the K on
 * the playlists' wide cards, Galaxy's size. Real covers when the run has them.
 */
open class LibraryViewsShots : MaterialShots() {
    private fun realCover(name: String, hue: Float): ArtworkRef =
        if (File(out, "covers/real_$name.png").exists()) ArtworkRef("real_$name", "t") else art(name, hue)

    private val names = listOf("sns" to "Short n' Sweet", "sour" to "SOUR", "midnights" to "Midnights", "dawnfm" to "Dawn FM", "happier" to "Happier Than Ever", "1989" to "1989", "evolve" to "Evolve", "romance" to "Romance")

    private fun shotOf(name: String, mode: ViewMode, cols: Int, round: Boolean = false, playlists: Boolean = false) {
        fakeServerCovers()
        val items = names.mapIndexed { i, (id, t) ->
            LibItem(
                title = if (round) "Artista ${i + 1}" else t,
                subtitle = if (playlists) "${20 + i} canciones" else if (round) "Artista" else "Autor ${i + 1}",
                artwork = realCover(id, i * 45f),
                placeholder = if (round) Icons.Rounded.Person else Icons.Rounded.Album,
                onClick = {},
                round = round,
                monogram = if (round) "Artista ${i + 1}" else null,
                mark = if (playlists) com.rubengb.kalena.ui.components.CoverMark(t) else null,
            )
        }
        setMaterial(0xFF3F51B5.toInt()) {
            AsTab {
                Column(Modifier.fillMaxWidth().padding(top = 40.dp, start = 16.dp, end = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items.chunked(cols).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (c in 0 until cols) Box(Modifier.weight(1f)) { row.getOrNull(c)?.let { LibItemView(it, mode) } }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        repeat(20) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        shot(name)
    }

    private val wideCols get() = if (tablet) 4 else 1
    private val gridCols get() = if (tablet) 5 else 2

    @Test fun albumCards() { assumeTrue(System.getProperty("shots") != null); shotOf("views_album_cards", ViewMode.GRID_CARDS, gridCols) }
    @Test fun albumWide() { assumeTrue(System.getProperty("shots") != null); shotOf("views_album_wide", ViewMode.GRID_WIDE, wideCols) }
    @Test fun artistCards() { assumeTrue(System.getProperty("shots") != null); shotOf("views_artist_cards", ViewMode.GRID_CARDS, gridCols, round = true) }
    @Test fun artistWide() { assumeTrue(System.getProperty("shots") != null); shotOf("views_artist_wide", ViewMode.GRID_WIDE_ROUND, wideCols, round = true) }
    @Test fun playlistsOverlay() { assumeTrue(System.getProperty("shots") != null); shotOf("views_playlists_overlay", ViewMode.OVERLAY_WIDE, if (tablet) 2 else 1, playlists = true) }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LibraryViewsShotsTablet : LibraryViewsShots() {
    override val tablet = true
}
