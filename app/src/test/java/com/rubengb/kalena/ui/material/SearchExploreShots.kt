package com.rubengb.kalena.ui.material

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.search.RecentSearches
import com.rubengb.kalena.domain.model.ArtistRef
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.dp

/** Buscar (22-dic): géneros, décadas, sugerencias y la página de un género, en Material y en Galaxy. */
open class SearchExploreShots : MaterialShots() {
    private fun data() {
        fakeServerCovers()
        SearchExploreData.genres = listOf("Pop" to 200f, "Rock" to 20f, "Reggaeton" to 300f, "Latino" to 40f, "Indie" to 120f, "Electrónica" to 260f, "R&B" to 330f, "Hip-hop" to 80f)
            .mapIndexed { i, (n, h) -> com.rubengb.kalena.data.repository.ExploreItem("genre", "g$i", n, List(4) { j -> art("g$i$j", (h + j * 37) % 360) }, 120 + i * 37) }
        SearchExploreData.decades = listOf("2020s", "2010s", "2000s", "90s", "80s")
            .mapIndexed { i, n -> com.rubengb.kalena.data.repository.ExploreItem("decade", "${2020 - i * 10}", n, List(4) { j -> art("d$i$j", (i * 70f + j * 41) % 360) }, 300 - i * 50) }
        SearchExploreData.readAt = System.currentTimeMillis()
        SearchCategories.kept = listOf(
            SearchCategory("recent", "Añadido recientemente", "Novedades", art("sc1", 190f)),
            SearchCategory("favorites", "Tus favoritos", "Favoritos", art("sc2", 330f)),
            SearchCategory("playlist:p1", "Gym", "Playlist", art("sc3", 10f)),
            SearchCategory("playlist:p2", "Para conducir", "Playlist", art("sc4", 230f)),
        )
        runBlocking {
            container.recentSearches.clear()
            listOf(Triple("artist", "Imagine Dragons", 280f), Triple("album", "Romance", 350f), Triple("song", "Shameless", 200f), Triple("artist", "Aitana", 30f)).forEachIndexed { i, (k, t, h) ->
                val a = art("rec$i", h)
                container.recentSearches.add(RecentSearches.Item(k, "r$i", t, a.itemId, a.tag))
            }
        }
    }

    @Test fun idle() {
        assumeTrue(System.getProperty("shots") != null)
        data()
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3D7F7E.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { AsTab { MaterialSearchScreen(androidx.compose.foundation.layout.PaddingValues()) } }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("buscar")
    }

    // PROPUESTA (22-dic): tres contenidos distintos para Buscar.
    private fun proposal(v: Int) {
        assumeTrue(System.getProperty("shots") != null)
        data()
        val names = listOf("Tate McRae", "Dua Lipa", "Camila Cabello", "Shawn Mendes", "Aitana", "Harry Styles", "Sabrina Carpenter", "Lola Índigo", "Olivia Rodrigo", "Bad Bunny", "Quevedo", "Rosalía")
        SearchProposal.topArtists = names.mapIndexed { i, n -> com.rubengb.kalena.domain.model.Artist("ta$i", n, art("ta$i", (i * 31f) % 360), null, null, false) }
        SearchProposal.rareArtists = listOf("Coldplay", "Adele", "Lorde", "Paramore", "Beret", "Vetusta Morla").mapIndexed { i, n -> com.rubengb.kalena.domain.model.Artist("ra$i", n, art("ra$i", (i * 53f) % 360), null, null, false) }
        fun albums(p: String, l: List<Pair<String, String>>) = l.mapIndexed { i, (t, a) -> com.rubengb.kalena.domain.model.Album("$p$i", t, listOf(ArtistRef("x$i", a)), 2020, 10, null, art("$p$i", (i * 47f) % 360), false, null) }
        SearchProposal.forgotten = albums("fo", listOf("Future Nostalgia" to "Dua Lipa", "Fine Line" to "Harry Styles", "Romance" to "Camila Cabello", "Think Later" to "Tate McRae", "Emails I Can't Send" to "Sabrina Carpenter"))
        SearchProposal.added = albums("ad", listOf("So Close To What" to "Tate McRae", "Short n' Sweet" to "Sabrina Carpenter", "C,XOXO" to "Camila Cabello", "Radical Optimism" to "Dua Lipa", "Alpha" to "Aitana"))
        SearchProposal.unheard = listOf("Sports car" to "Tate McRae", "Juno" to "Sabrina Carpenter", "Illusion" to "Dua Lipa", "Chanel" to "Camila Cabello", "Superestrella" to "Aitana")
            .mapIndexed { i, (t, a) -> song(t, a).copy(id = "un$i", artwork = art("un$i", (i * 61f) % 360)) }
        SearchProposal.variant = v
        try {
            compose.mainClock.autoAdvance = false
            setMaterial(0xFF3D7F7E.toInt()) {
                val nav = rememberNavController()
                val navigator = remember(nav) { AppNavigator(nav) {} }
                CompositionLocalProvider(LocalNavigator provides navigator) { AsTab { MaterialSearchScreen(androidx.compose.foundation.layout.PaddingValues()) } }
            }
            repeat(30) { compose.mainClock.advanceTimeBy(100) }
            shot("propuesta_$v")
        } finally { SearchProposal.variant = 0 }
    }
    @Test fun proposal1() = proposal(1)
    @Test fun proposal2() = proposal(2)
    @Test fun proposal3() = proposal(3)

    @Test fun suggestions() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        setMaterial(0xFF3D7F7E.toInt()) {
            AsTab {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.statusBarsPadding()) {
                    // As the bar looks while writing (Material 3's search bar, 56 high).
                    androidx.compose.foundation.layout.Row(
                        androidx.compose.ui.Modifier.padding(16.dp).fillMaxWidth().height(56.dp).clip(androidx.compose.foundation.shape.CircleShape)
                            .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 16.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                    ) {
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.ArrowBack, null, tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurface)
                        androidx.compose.material3.Text("ai", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface, modifier = androidx.compose.ui.Modifier.weight(1f))
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.Close, null, tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    SearchSuggestions("ai", listOf(
                        Suggestion("Artista", "Aitana", null, art("s1", 30f)) {},
                        Suggestion("Álbum", "Cuarto Azul", "Aitana", art("s2", 210f)) {},
                        Suggestion("Álbum", "Alpha", "Aitana", art("s5", 100f)) {},
                        Suggestion("Canción", "Las Babys", "Aitana", art("s3", 300f)) {},
                        Suggestion("Canción", "Mariposas", "Aitana, Sangiovanni", art("s4", 330f)) {},
                        Suggestion("Canción", "Ain't It Fun", "Paramore", art("s6", 60f)) {},
                    )) {}
                }
            }
        }
        compose.waitForIdle()
        shot("buscar_sugerencias")
    }

    private fun page(galaxy: Boolean, name: String) {
        assumeTrue(System.getProperty("shots") != null)
        data()
        val g = SearchExploreData.genres!!.first()
        val songs = listOf("Shameless" to "Camila Cabello", "Señorita" to "Shawn Mendes", "Levitating" to "Dua Lipa", "Night Changes" to "One Direction", "greedy" to "Tate McRae")
            .mapIndexed { i, (t, a) -> song(t, a).copy(id = "gs$i", artwork = art("gs$i", (i * 60f + 10f) % 360)) }
        val albums = listOf("C,XOXO" to "Camila Cabello", "Radical Optimism" to "Dua Lipa", "So Close To What" to "Tate McRae", "Shawn" to "Shawn Mendes")
            .mapIndexed { i, (t, a) -> com.rubengb.kalena.domain.model.Album("ga$i", t, listOf(ArtistRef("a$i", a)), 2024, 10, null, art("ga$i", (i * 80f + 20f) % 360), false, null) }
        val artists = listOf("Camila Cabello", "Dua Lipa", "Tate McRae", "Shawn Mendes", "Aitana")
            .mapIndexed { i, n -> com.rubengb.kalena.domain.model.Artist("ar$i", n, art("ar$i", (i * 50f) % 360), null, null, false) }
        val content: @androidx.compose.runtime.Composable () -> Unit = {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                AsTab { ExplorePageContent(g, com.rubengb.kalena.data.repository.ExplorePage(songs, albums, artists, g.count), androidx.compose.foundation.layout.PaddingValues()) }
            }
        }
        if (galaxy) setGalaxy(content) else setMaterial(0xFF3D7F7E.toInt(), content)
        repeat(20) { compose.mainClock.advanceTimeBy(100) }
        compose.waitForIdle()
        shot(name)
    }

    @Test fun genrePage() = page(false, "buscar_genero")
    @Test fun galaxyGenrePage() = page(true, "galaxy_buscar_genero")

    @Test fun galaxyIdle() {
        assumeTrue(System.getProperty("shots") != null)
        data()
        compose.mainClock.autoAdvance = false
        setGalaxy {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) { com.rubengb.kalena.ui.search.SearchScreen(androidx.compose.foundation.layout.PaddingValues()) }
        }
        repeat(30) { compose.mainClock.advanceTimeBy(100) }
        shot("galaxy_buscar")
    }
}


@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class SearchExploreShotsTablet : SearchExploreShots() {
    override val tablet = true
}
