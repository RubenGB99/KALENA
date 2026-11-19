package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.rubengb.kalena.domain.model.ArtworkRef
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LocalNavigator
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.onAllNodesWithContentDescription
import org.junit.Test

/**
 * 3.3.0 (Jorge, 18-nov): Material's album with Galaxy's functions — its own track numbers and
 * «Disco N» with several discs, its tags under what it is, the line when what shows is the kept
 * copy, and Información and «Más de…» after the songs.
 */
open class AlbumParityShots : MaterialShots() {
    @Test fun twoDiscsTagsAndMore() {
        fakeServerCovers()
        val songs = (0 until 8).map { i ->
            song(listOf("Intro", "Luz", "Mar", "Fin", "Otra vez", "Cielo", "Ruido", "Calma")[i], "Rosalía")
                .copy(id = "d$i", durationMs = 150_000L + i * 9_000L, discNumber = if (i < 4) 1 else 2, trackNumber = i % 4 + 1, isFavorite = i == 1)
        }
        setMaterial(0xFF8A2BE2.toInt()) {
            val nav = androidx.navigation.compose.rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator, com.rubengb.kalena.ui.components.LocalDownloadedIds provides setOf("d0", "d1")) {
                MaterialCollectionPage(
                    title = "MOTOMAMI +", who = "Rosalía", meta = "Álbum · 2022 · 8 canciones · 32 min",
                    cover = art("zz_moto", 300f), localCover = null, songs = songs,
                    onBack = {}, onPlay = {}, onShuffle = {}, onWho = {}, menu = emptyList(),
                    contentPadding = PaddingValues(bottom = 120.dp), onAlbumPage = true, discs = true,
                    badges = { com.rubengb.kalena.ui.components.AtmosTag() },
                    notice = "Mostrando datos guardados: sin conexión",
                    below = {
                        item(key = "oh") { MaterialShelfHead("Información") }
                        item(key = "o") { androidx.compose.material3.Text("El tercer álbum de estudio de Rosalía.", modifier = androidx.compose.ui.Modifier.padding(horizontal = 24.dp)) }
                    },
                )
            }
        }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        assertTrue(compose.onAllNodesWithText("Disco 1").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithContentDescription("Favorito").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithContentDescription("Disponible sin conexión").fetchSemanticsNodes().size == 2)
        assertTrue(compose.onAllNodesWithText("Mostrando datos guardados: sin conexión").fetchSemanticsNodes().isNotEmpty())
        shot("album_paridad_1")
        compose.onRoot().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.2f) }
        repeat(15) { Thread.sleep(60); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        assertTrue(compose.onAllNodesWithText("Disco 2").fetchSemanticsNodes().isNotEmpty())
        shot("album_paridad_2")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class AlbumParityShotsTablet : AlbumParityShots() {
    override val tablet = true
}
