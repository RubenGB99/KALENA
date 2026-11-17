package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.navigation.CiderAlbumTablet
import com.rubengb.kalena.ui.navigation.CiderTrial
import com.rubengb.kalena.ui.navigation.LocalCiderTrial
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Rubén's brief of 15-nov, 0.1: the album on a tablet, A (two panes) and B (one column), with
 * the panel of the player closed (the whole width) and open (848 of 1280); and Search's
 * categories made from a library. Real covers: -Pphoto for the album, `covers/real_*.png` in the
 * shots' folder for the categories.
 */
abstract class CiderAlbumTrialShots : MaterialShots() {
    protected abstract val label: String
    protected open val trial = CiderTrial()

    private val tracks = listOf(
        "Taste", "Please Please Please", "Good Graces", "Sharpest Tool", "Coincidence", "Bed Chem",
        "Espresso", "Dumb & Poetic", "Slim Pickins", "Juno", "Lie to Girls", "Don't Smile",
    )

    private fun page(panelOpen: Boolean) {
        fakeServerCovers()
        if (System.getProperty("photo") == null) cover("zz_green", 140f)
        val songs = tracks.mapIndexed { i, t -> song(t, "Sabrina Carpenter").copy(id = "sns$i", durationMs = 150_000L + i * 7_000L) }
        setMaterial(0xFF3060C0.toInt()) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = androidx.compose.runtime.remember(nav) { com.rubengb.kalena.ui.navigation.AppNavigator(nav) {} }
            CompositionLocalProvider(LocalCiderTrial provides trial, com.rubengb.kalena.ui.navigation.LocalNavigator provides navigator) {
                Box(Modifier.fillMaxSize()) {
                    Box(if (panelOpen) Modifier.fillMaxHeight().width(848.dp) else Modifier.fillMaxSize()) {
                        MaterialCollectionPage(
                            title = "Short n' Sweet", who = "Sabrina Carpenter", meta = "Álbum · 2024 · 12 canciones",
                            cover = ArtworkRef("zz_green", "t"), localCover = null, songs = songs,
                            onBack = {}, onPlay = {}, onShuffle = {}, onWho = {}, menu = emptyList(),
                            contentPadding = PaddingValues(bottom = 160.dp), onAlbumPage = true,
                        )
                    }
                }
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    }

    @Test fun albumPanelClosed() {
        assumeTrue(System.getProperty("shots") != null)
        page(false)
        shot("album_${label}_panel_cerrado")
    }

    @Test fun albumPanelOpen() {
        assumeTrue(System.getProperty("shots") != null)
        page(true)
        shot("album_${label}_panel_abierto")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CiderAlbumSplitShots : CiderAlbumTrialShots() {
    override val tablet = true
    override val label = "A_dos_paneles"
    override val trial = CiderTrial(album = CiderAlbumTablet.SPLIT)
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CiderAlbumColumnShots : CiderAlbumTrialShots() {
    override val tablet = true
    override val label = "B_columna"
    override val trial = CiderTrial(album = CiderAlbumTablet.COLUMN)
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class CiderAlbumPortraitShots : CiderAlbumTrialShots() {
    override val tablet = true
    override val label = "vertical"
}

/** Search's categories (piece 26), made from a library: two columns on a phone, four on a tablet. */
open class CiderCategoriesShots : MaterialShots() {
    protected open val columns = 2

    @Test fun categories() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        fun a(id: String) = ArtworkRef(id, "t")
        val albums = listOf(
            Triple("Short n' Sweet", 2024, "real_sns"), Triple("Midnights", 2022, "real_midnights"), Triple("SOUR", 2021, "real_sour"),
            Triple("Dawn FM", 2022, "real_dawnfm"), Triple("Happier Than Ever", 2021, "real_happier"), Triple("1989", 2014, "real_1989"),
            Triple("1989 (Taylor's Version)", 2023, "real_1989tv"), Triple("Red", 2012, "real_midnights3"), Triple("Speak Now", 2010, "real_sns2"),
        ).mapIndexed { i, (t, y, art) ->
            com.rubengb.kalena.domain.model.Album(
                id = "al$i", title = t, artists = listOf(com.rubengb.kalena.domain.model.ArtistRef(if (i in listOf(1, 5, 6, 7, 8)) "ts" else "a$i", if (i in listOf(1, 5, 6, 7, 8)) "Taylor Swift" else "Artista $i")),
                year = y, songCount = 12, durationMs = null, artwork = a(art), isFavorite = i % 3 == 0,
                dateAdded = if (i < 2) java.time.Instant.now().minusSeconds(86_400L * 5).toString() else "2023-01-01T00:00:00Z",
            )
        }
        val playlists = listOf("Verano 2025", "Para correr", "Noches tranquilas", "Clásicos españoles").mapIndexed { i, n ->
            com.rubengb.kalena.domain.model.Playlist("pl$i", n, 20, null, a(listOf("real_dawnfm", "real_sour", "real_happier", "real_1989")[i]))
        }
        val cats = SearchCategories.propose(albums, playlists, minPerDecade = 1)
        setMaterial(0xFF3060C0.toInt()) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(top = 48.dp)) {
                androidx.compose.material3.Text("Explorar", style = androidx.compose.material3.MaterialTheme.typography.titleLarge, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(16.dp))
                SearchCategoryGrid(cats, columns, onOpen = {}, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("categorias")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class CiderCategoriesTabletShots : CiderCategoriesShots() {
    override val tablet = true
    override val columns = 4
}
