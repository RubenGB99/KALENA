package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.data.repository.MixSource
import com.rubengb.kalena.data.repository.SmartMix
import com.rubengb.kalena.domain.model.Artist
import com.rubengb.kalena.ui.components.EmptyState
import com.rubengb.kalena.ui.components.ErrorState
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Jorge, 21-dic: what Rubén gave Material (3.6.95–3.8.5) in Galaxy's look — the notices with a picture,
 * the artist's long name that shrinks instead of «…», and (tablet) three wide «Mezclas del día».
 */
open class GalaxyParityShots : MaterialShots() {
    @Test fun notices() {
        setGalaxy {
            Column(Modifier.statusBarsPadding()) {
                ErrorState(AppError.ServerUnreachable, onRetry = {})
                EmptyState("Playlist vacía", "Añade canciones desde cualquier lista con «Añadir a una playlist».")
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        assertTrue(compose.onAllNodesWithText("Reintentar").fetchSemanticsNodes().isNotEmpty())
        if (System.getProperty("shots") != null) shot("galaxy_avisos")
    }

    @Test fun longArtistName() {
        val artist = Artist("ar1", "King Gizzard & The Lizard Wizard and Friends", art("ar1", 120f), null, null, false)
        // The tablet's header has glows that never stop (never idle): the clock by hand.
        compose.mainClock.autoAdvance = false
        setGalaxy {
            Column(Modifier.statusBarsPadding()) {
                com.rubengb.kalena.ui.artist.ArtistHero(
                    artist = artist, look = null, page = com.rubengb.kalena.ui.theme.Sonora.colors.background, meta = "12 álbumes",
                    onBack = {}, topActions = {}, galaxy = true,
                ) {}
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        if (System.getProperty("shots") != null) shot("galaxy_artista_nombre_largo")
    }

    @Test fun wideMixes() {
        fakeServerCovers()
        val mixes = listOf("Mezcla del día" to "Imagine Dragons, Aitana y más", "Tus favoritas al azar" to "Lo que más te gusta", "Los 2010" to "Lo que sonaba en los 2010")
            .mapIndexed { i, (t, s) ->
                SmartMix(key = "m$i", title = t, subtitle = s, source = MixSource.Daily, covers = (0 until 4).map { k -> art("m${i}c$k", (i * 90 + k * 25).toFloat()) })
            }
        setGalaxy {
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.statusBarsPadding().fillMaxWidth()) {
                // The same rule as Inicio's (HomeScreen): three across with 380 dp each, else two.
                val gap = 14.dp
                val across = if ((maxWidth - 40.dp - gap * 2) / 3 >= 380.dp) 3 else 2
                val cardW = (maxWidth - 40.dp - gap * (across - 1)) / across
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    mixes.take(across).forEach { com.rubengb.kalena.ui.home.GalaxyWideMixCard(it, cardW, onClick = {}) }
                }
            }
        }
        repeat(20) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
        if (System.getProperty("shots") != null) shot("galaxy_mezclas_anchas")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyParityTabletShots : GalaxyParityShots() {
    override val tablet = true
}
