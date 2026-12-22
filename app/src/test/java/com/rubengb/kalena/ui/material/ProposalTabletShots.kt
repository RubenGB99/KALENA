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
class ProposalTabletShots : MaterialShots() {
    override val tablet = true

    @After fun reset() { TabletBars.sideBySide = true; ArtistHeaderTrial.circle = true }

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

    // PROPUESTA (22-dic): el borde del contenido junto al panel.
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
        com.rubengb.kalena.ui.navigation.PanelEdgeTrial.style = style
        com.rubengb.kalena.ui.navigation.PanelEdgeTrial.fade = fade.dp
        try { app(name, sideBySide = true, openPlayer = true) } finally { com.rubengb.kalena.ui.navigation.PanelEdgeTrial.style = 0 }
    }
    @Test fun edge0() = edge("borde_0_ahora", 0, 56)
    @Test fun edge1() = edge("borde_1_suave", 1, 56)
    @Test fun edge2() = edge("borde_2_largo", 1, 120)

    private fun artist(name: String, circle: Boolean) {
        assumeTrue(System.getProperty("shots") != null)
        ArtistHeaderTrial.circle = circle
        fakeServerCovers()
        // A photo taller than wide, as most artists' in Jellyfin (Halsey's).
        val f = File(out, "covers/portrait_photo.png").also { it.parentFile!!.mkdirs() }
        run {
            val src = File(out, "covers/real_shawn.png").takeIf { it.exists() }?.let { android.graphics.BitmapFactory.decodeFile(it.absolutePath) }
            val b = android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(b)
            if (src != null) c.drawBitmap(src, null, android.graphics.Rect(-50, 0, 350, 400), null)
            else c.drawColor(android.graphics.Color.rgb(70, 120, 180))
            f.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        }
        val photo = com.rubengb.kalena.domain.model.ArtworkRef("portrait_photo", "t")
        val top = listOf("Without Me", "Closer").mapIndexed { i, t -> song(t, "Halsey").copy(id = "h$i", artwork = real(if (i == 0) "happier" else "evolve", i * 90f)) }
        val albums = listOf("Manic" to 2020, "Closer" to 2016).mapIndexed { i, (t, y) ->
            com.rubengb.kalena.domain.model.Album("al$i", t, listOf(com.rubengb.kalena.domain.model.ArtistRef("h", "Halsey")), y, 10, null, real(if (i == 0) "happier" else "evolve", i * 90f), false, null)
        }
        setMaterial(0xFF3F6FB0.toInt()) {
            val nav = rememberNavController()
            val navigator = remember(nav) { AppNavigator(nav) {} }
            CompositionLocalProvider(LocalNavigator provides navigator) {
                MaterialArtistPage(
                    name = "Halsey", photo = photo, face = photo, topSongs = top, albums = albums, favorite = false,
                    onBack = {}, onFavorite = {}, onPlay = {}, onShuffle = {}, onMix = {}, onSong = {}, onAlbum = {}, menu = emptyList(),
                    contentPadding = PaddingValues(bottom = 184.dp),
                )
            }
        }
        compose.waitForIdle()
        repeat(15) { Thread.sleep(120); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        shot(name)
    }

    @Test fun artistBefore() = artist("artista_1_antes", circle = false)
    @Test fun artistAfter() = artist("artista_2_nuevo", circle = true)
}
