package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** PROPUESTA (22-dic): la barra de abajo de Material, ahora y en tres estilos, con Inicio y el mini. */
open class BarProposalShots : MaterialShots() {
    private fun bar(name: String, style: Int, texture: Int = 0) {
        assumeTrue(System.getProperty("shots") != null)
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
        playing(song("Act My Age", "One Direction").copy(artwork = art("hal0", 0f)), isPlaying = true)
        com.rubengb.kalena.ui.navigation.BarTrial.style = style
        com.rubengb.kalena.ui.navigation.BarTrial.texture = texture
        try {
            compose.mainClock.autoAdvance = false
            setMaterial(0xFF8D6E63.toInt()) {
                MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, MutableStateFlow(0),
                    if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE)
            }
            repeat(40) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
            shot(name)
        } finally { com.rubengb.kalena.ui.navigation.BarTrial.style = 0; com.rubengb.kalena.ui.navigation.BarTrial.texture = 0 }
    }
    @Test fun bar0() = bar("barra_0_ahora", 0)
    @Test fun bar1() = bar("barra_1_nombres", 1)
    @Test fun bar2() = bar("barra_2_elegida", 2)
    @Test fun bar3() = bar("barra_3_punto", 3)
    @Test fun tex2() = bar("textura_2_translucida", 0, 2)
    @Test fun tex3() = bar("textura_3_portada", 0, 3)
    @Test fun tex4() = bar("textura_4_degradado", 0, 4)
    @Test fun tex5() = bar("textura_5_contorno", 0, 5)
    @Test fun tex6() = bar("textura_6_grano", 0, 6)
    @Test fun tex7() = bar("textura_7_satinado", 0, 7)
    @Test fun tex8() = bar("textura_8_tinte", 0, 8)
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class BarProposalShotsTablet : BarProposalShots() {
    override val tablet = true
}
