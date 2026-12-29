package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.domain.model.ArtworkRef
import org.junit.Assume.assumeTrue
import org.junit.Test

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
