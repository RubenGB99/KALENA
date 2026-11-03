package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The album page's collapsing header, step by step. */
class PageShots : MaterialShots() {
    @Test fun album() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val cover = art("romance", 350f)
        val songs = listOf("Shameless", "Living Proof", "Should've Said It", "My Oh My (feat. DaBaby)", "Liar", "Easy", "Señorita", "Cry for Me", "Bad Kind of Butterflies", "First Man")
            .mapIndexed { i, t -> song(t, "Camila Cabello").copy(id = "r$i", durationMs = 180_000L + i * 7_000) }
        val page = androidx.compose.foundation.lazy.LazyListState()
        setMaterial(0xFFB0485C.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialCollectionPage(
                    title = "Romance", who = "Camila Cabello", meta = "Álbum · 2019 · 14 canciones", cover = cover, localCover = null, songs = songs,
                    onBack = {}, onPlay = {}, onShuffle = {}, onWho = {}, menu = listOf(MenuEntry("push_pin", "Fijar arriba") {}), contentPadding = PaddingValues(bottom = 184.dp),
                    listState = page,
                )
            }
        }
        compose.waitForIdle()
        repeat(15) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        var done = 0f
        for ((name, to) in listOf("page_0" to 0f, "page_1" to 60f, "page_2" to 150f, "page_3" to 260f, "page_4" to 400f, "page_5" to 900f)) {
            val px = to * 3f - done
            compose.runOnIdle { page.dispatchRawDelta(px) }
            done += px
            compose.waitForIdle()
            shot(name)
        }
    }

    @Test fun artist() {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        val photo = art("camila_photo", 330f)
        val top = listOf("I LUV IT (feat. Playboi Carti)", "Shameless", "Havana", "HE KNOWS (feat. Lil Nas X)", "pretty when i cry", "Should've Said It", "My Oh My", "Liar")
            .mapIndexed { i, t -> song(t, "Camila Cabello").copy(id = "c$i", album = if (i % 2 == 0) "C,XOXO" else "Romance", artwork = art("ca$i", (i * 40f + 180f) % 360)) }
        val albums = listOf("C,XOXO" to 2024, "Romance" to 2019, "Camila" to 2018).mapIndexed { i, (t, y) ->
            com.rubengb.kalena.domain.model.Album("al$i", t, listOf(com.rubengb.kalena.domain.model.ArtistRef("c", "Camila Cabello")), y, 10, null, art("al$i", i * 90f), false, null)
        }
        val page = androidx.compose.foundation.lazy.LazyListState()
        setMaterial(0xFFB0485C.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialArtistPage(
                    name = "Camila Cabello", photo = photo, face = photo, topSongs = top, albums = albums, favorite = true,
                    onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = listOf(MenuEntry("push_pin", "Fijar arriba") {}),
                    contentPadding = PaddingValues(bottom = 184.dp), listState = page,
                )
            }
        }
        compose.waitForIdle()
        repeat(15) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        var done = 0f
        for ((name, to) in listOf("artist_0" to 0f, "artist_1" to 60f, "artist_2" to 150f, "artist_3" to 260f, "artist_4" to 400f, "artist_5" to 900f)) {
            val px = to * 3f - done
            compose.runOnIdle { page.dispatchRawDelta(px) }
            done += px
            compose.waitForIdle()
            shot(name)
        }
    }
}
