package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.data.repository.QuickItem
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.domain.model.ContextType
import com.rubengb.kalena.ui.home.materialHome
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.player.LocalPlayerMorph
import com.rubengb.kalena.ui.player.PlayerMorph
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Rubén, 16-nov: «un Material moderno, más diferente al actual… con más color y que sea bonito».
 * The three screens of the proposal (Inicio, the player, an album) with real covers
 * (`covers/real_*.png` in the shots' folder, from Apple Music; drawn squares if missing), the
 * same on the published Material («antes») and on the new one («después»).
 */
open class PropuestaShots : MaterialShots() {
    private fun settle(n: Int = 25) = repeat(n) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }

    private fun real(id: String, hue: Float) = art("real_$id", hue)

    @Test fun inicio() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val ar = { n: String -> listOf(com.rubengb.kalena.domain.model.ArtistRef("a" + n.hashCode(), n)) }
        fun album(id: String, t: String, a: String, h: Float) = com.rubengb.kalena.domain.model.Album("al_$id", t, ar(a), 2019, 10, null, real(id, h), false, null)
        val quick = listOf(
            Triple("Short n' Sweet", "sns", ContextType.ALBUM), Triple("Imagine Dragons", "evolve", ContextType.ARTIST), Triple("SOUR", "sour", ContextType.ALBUM),
            Triple("Midnights", "midnights", ContextType.ALBUM), Triple("Camila Cabello", "romance", ContextType.ARTIST), Triple("FOUR", "four", ContextType.ALBUM),
            Triple("Dawn FM", "dawnfm", ContextType.ALBUM), Triple("Para correr", "happier", ContextType.PLAYLIST),
        ).mapIndexed { i, (t, id, k) -> QuickItem("q$i", k, t, null, null, localCover = cover("real_$id", i * 45f)) }
        val mixes = listOf("Sabrina Carpenter, Olivia Rodrigo, Billie Eilish y más" to listOf("sns", "sour", "happier", "midnights"), "The Weeknd, Imagine Dragons, Coldplay" to listOf("dawnfm", "evolve", "smoke", "tidal"))
            .mapIndexed { k, (who, ids) ->
                com.rubengb.kalena.data.repository.SmartMix("m$k", "Mezcla ${k + 1}", who, com.rubengb.kalena.data.repository.MixSource.Favorites, covers = ids.mapIndexed { j, id -> real(id, j * 80f) })
            }
        val feed = com.rubengb.kalena.data.repository.HomeFeed(
            quickAccess = quick,
            smartMixes = mixes,
            recentlyAdded = listOf(album("cxoxo", "C,XOXO", "Camila Cabello", 190f), album("superestrella", "SUPERESTRELLA", "Aitana", 230f), album("shawn", "Shawn", "Shawn Mendes", 110f)),
            rediscover = listOf(album("ma", "Made In The A.M.", "One Direction", 15f), album("four", "FOUR", "One Direction", 40f), album("tidal", "In A Tidal Wave Of Mystery", "Capital Cities", 160f)),
            undiscovered = listOf(album("smoke", "Smoke + Mirrors", "Imagine Dragons", 60f), album("1989", "1989", "Taylor Swift", 100f)),
            recentArtists = listOf(com.rubengb.kalena.domain.model.Artist("aid", "Imagine Dragons", real("evolve", 50f), null, null, false)),
        )
        val week = listOf("Espresso" to "sns", "good 4 u" to "sour", "Believer" to "evolve", "Night Changes" to "four", "Anti-Hero" to "midnights")
            .mapIndexed { i, (t, id) -> song(t, "Artista").copy(artwork = real(id, i * 70f)) }
        val extras = com.rubengb.kalena.ui.home.MaterialHomeExtras(week, HomeDay.OnThisDay("mm", "Midnight Memories", "One Direction", real("mm", 20f), 2024))
        lateinit var st: androidx.compose.foundation.lazy.LazyListState
        setMaterial(0xFF3060C0.toInt()) {
            st = androidx.compose.foundation.lazy.rememberLazyListState()
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
              Box {
                // As Inicio draws it (HomeScreen): the light of what plays behind the page.
                MaterialAura()
                androidx.compose.foundation.lazy.LazyColumn(state = st) {
                    item { Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { com.rubengb.kalena.ui.components.ThemedKalenaLogo(size = 31.dp) } }
                    materialHome(feed, extras, emptyList(), compact = !tablet, onQuick = {}, playingContextId = null, onPlayMix = {}, onPlayWeek = {}, onAlbum = {}, onArtist = {}, onStation = {})
                }
              }
            }
        }
        for ((part, px) in listOf("inicio_1" to 0f, "inicio_2" to 1700f)) {
            if (px > 0f) compose.runOnIdle { kotlinx.coroutines.runBlocking<Unit> { st.dispatchRawDelta(px) } }
            settle()
            shot(part)
        }
    }

    @Test fun reproductor() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        playing(song("Espresso", "Sabrina Carpenter").copy(artwork = real("sns", 220f)), isPlaying = true)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF3060C0.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            val morph = remember { PlayerMorph() }
            LaunchedEffect(Unit) { morph.progress.snapTo(1f) }
            CompositionLocalProvider(LocalNavigator provides navigator, LocalPlayerMorph provides morph) {
                MaterialPlayerScreen(onCollapse = {}, hideArt = { false }, onArt = {})
            }
        }
        repeat(25) { Thread.sleep(40); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        shot("reproductor")
    }

    /**
     * Biblioteca's albums as its grid lays them out (2 columns on the phone, side 160+ on the
     * tablet), with real covers: there is no server here for the tab itself (MaterialLibraryScreen
     * asks Jellyfin for them).
     */
    @Test fun biblioteca() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val albums = listOf("sns" to "Short n' Sweet", "sour" to "SOUR", "midnights" to "Midnights", "dawnfm" to "Dawn FM", "evolve" to "Evolve", "romance" to "Romance", "four" to "FOUR", "1989" to "1989 (Taylor's Version)", "happier" to "Happier Than Ever", "cxoxo" to "C,XOXO", "superestrella" to "SUPERESTRELLA", "shawn" to "Shawn")
        setMaterial(0xFF3060C0.toInt()) {
            AsTab {
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
                    val cols = if (maxWidth < 600.dp) 2 else (maxWidth / 170.dp).toInt()
                    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                        androidx.compose.foundation.lazy.grid.GridCells.Fixed(cols),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                    ) {
                        items(albums.size) { i ->
                            val (id, t) = albums[i]
                            val a = real(id, i * 30f)
                            CoverCard(
                                title = t, subtitle = "Artista", pinned = i == 1, downloaded = i == 2,
                                cover = { m -> com.rubengb.kalena.ui.components.Artwork(a, contentDescription = null, modifier = m, size = com.rubengb.kalena.ui.components.ArtSize.MEDIUM, shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp)) },
                                onOpen = {}, onLong = {}, onMore = {},
                                tint = rememberCardTint(a, null, 0.70f),
                            ) {}
                        }
                    }
                }
            }
        }
        settle()
        shot("biblioteca")
    }

    @Test fun album() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val tracks = listOf("Taste", "Please Please Please", "Good Graces", "Sharpest Tool", "Coincidence", "Bed Chem", "Espresso", "Dumb & Poetic", "Slim Pickins", "Juno", "Lie to Girls", "Don't Smile")
        val songs = tracks.mapIndexed { i, t -> song(t, "Sabrina Carpenter").copy(id = "sns$i", durationMs = 150_000L + i * 7_000L) }
        val cover = real("sns", 220f)
        setMaterial(0xFF3060C0.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialCollectionPage(
                    title = "Short n' Sweet", who = "Sabrina Carpenter", meta = "Álbum · 2024 · 12 canciones",
                    cover = ArtworkRef(cover.itemId, "t"), localCover = null, songs = songs,
                    onBack = {}, onPlay = {}, onShuffle = {}, onWho = {}, menu = emptyList(),
                    contentPadding = PaddingValues(bottom = 160.dp), onAlbumPage = true,
                )
            }
        }
        settle()
        shot("album")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class PropuestaTabletShots : PropuestaShots() {
    override val tablet = true
}

@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-xhdpi")
class PropuestaTabletVerticalShots : PropuestaShots() {
    override val tablet = true
}
