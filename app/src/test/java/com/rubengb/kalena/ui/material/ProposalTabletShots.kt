package com.rubengb.kalena.ui.material

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.rubengb.kalena.ui.navigation.AppNavigator
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.LocalNavigator
import com.rubengb.kalena.ui.navigation.MainScaffold
import com.rubengb.kalena.ui.navigation.TabletBars
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Jorge's list of 17-nov (3.2.1), the tablet: the bar and the mini as Galaxy's (side by side), the
 * light behind the player on the side, and an artist with no wide picture. Before and after.
 */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
open class ProposalTabletShots : MaterialShots() {
    override val tablet = true

    @After fun reset() { TabletBars.sideBySide = true }

    private fun settle(n: Int = 30) = repeat(n) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }

    private fun real(id: String, hue: Float): com.rubengb.kalena.domain.model.ArtworkRef =
        if (File(out, "covers/real_$id.png").exists()) com.rubengb.kalena.domain.model.ArtworkRef("real_$id", "t") else art(id, hue)

    private fun app(name: String, sideBySide: Boolean, openPlayer: Boolean) {
        assumeTrue(System.getProperty("shots") != null)
        TabletBars.sideBySide = sideBySide
        fakeServerCovers()
        playing(song("Bamboreea", "INNA").copy(artwork = real("superestrella", 160f)), isPlaying = true)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) { MainScaffold(LayoutClass.EXPANDED, open, com.rubengb.kalena.data.settings.ScreenMode.TABLET) }
        settle()
        if (openPlayer) { compose.runOnIdle { open.value = 1 }; settle(40) }
        shot(name)
    }

    @Test fun barsBefore() = app("bars_1_antes", sideBySide = false, openPlayer = false)
    @Test fun barsAfter() = app("bars_2_nuevo", sideBySide = true, openPlayer = false)
    @Test fun panelAfter() = app("panel_fondo_nuevo", sideBySide = true, openPlayer = true)

    // 3.12.1: el borde de la página junto al reproductor, con un Inicio guardado.
    private fun edge(name: String, style: Int, fade: Int) {
        // An Inicio kept on the phone (the server does not answer in the tests): albums and songs.
        fakeServerCovers()
        fun dto(id: String, name: String, type: String, artist: String, h: Float) = run {
            art(id, h)
            com.rubengb.kalena.data.jellyfin.dto.BaseItemDto(
                id = id, name = name, type = type, albumArtist = artist, artists = listOf(artist),
                albumArtists = listOf(com.rubengb.kalena.data.jellyfin.dto.NameGuidPair(name = artist, id = "a" + artist.hashCode())),
                artistItems = listOf(com.rubengb.kalena.data.jellyfin.dto.NameGuidPair(name = artist, id = "a" + artist.hashCode())),
                imageTags = mapOf("Primary" to "t"), albumId = id, albumPrimaryImageTag = "t",
            )
        }
        val albums = listOf("FOUR (Deluxe)" to "One Direction", "Short n' Sweet (Deluxe)" to "Sabrina Carpenter", "LOOM" to "Imagine Dragons", "So Close To What" to "Tate McRae",
            "Housewife" to "Tate McRae", "C,XOXO" to "Camila Cabello", "Radical Optimism" to "Dua Lipa", "Future Nostalgia" to "Dua Lipa", "Fine Line" to "Harry Styles", "Alpha" to "Aitana")
            .mapIndexed { i, (t, a) -> dto("hal$i", t, "MusicAlbum", a, i * 36f) }
        val songs = listOf("Act My Age" to "One Direction", "Espresso" to "Sabrina Carpenter", "Sports car" to "Tate McRae", "Levitating" to "Dua Lipa", "Shameless" to "Camila Cabello", "Night Changes" to "One Direction", "Believer" to "Imagine Dragons", "greedy" to "Tate McRae")
            .mapIndexed { i, (t, a) -> dto("hso$i", t, "Audio", a, i * 45f + 20f).copy(albumId = "hal${i % 10}") }
        kotlinx.coroutines.runBlocking {
            container.cache.put("home", com.rubengb.kalena.data.repository.HomeCache.serializer(), com.rubengb.kalena.data.repository.HomeCache(
                recent = albums.take(8), added = albums.reversed(), mostPlayed = songs, rediscover = albums.shuffled(kotlin.random.Random(3)), top = songs, favoriteAlbums = albums.take(6),
            ))
        }
        app(name, sideBySide = true, openPlayer = true)
    }
    // 3.12.1: the page fades out beside the player (Rubén chose «A», 56 dp).
    private fun rowFade(name: String, width: Int, curve: (Float) -> Float) {
        val w = RowFade.width; val c = RowFade.curve
        RowFade.width = width.dp; RowFade.curve = curve
        try { edge(name, 1, 56) } finally { RowFade.width = w; RowFade.curve = c }
    }
    @Test fun edgeFade() = edge("borde_fundido", 1, 56)
    @Test fun fadeStraight() = rowFade("fila_recta", 120) { 1f - it }
    @Test fun fadeSoftWide() = rowFade("fila_suave_ancha", 200, RowFade::soft)

}

/** 3.12.5: the rows' fade beside the player, in the light theme. */
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class RowFadeLightShots : ProposalTabletShots() { override val lightTheme = true }
