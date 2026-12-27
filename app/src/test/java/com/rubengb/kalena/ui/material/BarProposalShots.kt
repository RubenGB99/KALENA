package com.rubengb.kalena.ui.material

import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import org.junit.Test

/** PROPUESTA (22-dic): la barra de abajo de Material, ahora y en tres estilos, con Inicio y el mini. */
open class BarProposalShots : MaterialShots() {
    private fun bar(name: String, style: Int, cover: String = "soclosetowhat", title: String = "Sports car", by: String = "Tate McRae") {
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
        playing(song(title, by).copy(artwork = art("hal3", 0f).also { System.getenv("KALENA_REAL_COVERS")?.let { d -> java.io.File(d, "$cover.png").copyTo(java.io.File(out, "covers/hal3.png"), true) } }), isPlaying = true)
        com.rubengb.kalena.ui.navigation.BarTrial.style = style
        try {
            compose.mainClock.autoAdvance = false
            val p = container.player.javaClass.getDeclaredField("_position").apply { isAccessible = true }
            @Suppress("UNCHECKED_CAST") (p.get(container.player) as MutableStateFlow<Long>).value = 84_000L
            val seed = java.io.File(System.getenv("KALENA_REAL_COVERS").orEmpty(), "$cover.png").takeIf { it.isFile }?.let { com.rubengb.kalena.ui.theme.toneOf(android.graphics.Bitmap.createScaledBitmap(android.graphics.BitmapFactory.decodeFile(it.path), 96, 96, true)) } ?: 0xFF8D6E63.toInt()
            setMaterial(seed) {
                MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, MutableStateFlow(0),
                    if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE)
            }
            repeat(40) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
            shot(name)
        } finally { com.rubengb.kalena.ui.navigation.BarTrial.style = 0 }
    }
    @Test fun bar21() = bar("mini_21", 21)
    @Test fun bar22() = bar("mini_22", 22)
    @Test fun bar23() = bar("mini_23", 23)
    @Test fun bar24() = bar("mini_24", 24)
    @Test fun cover220() = bar("mini_22_LOOM", 22, "LOOM", "Believer", "Imagine Dragons")
    @Test fun cover221() = bar("mini_22_OASIS", 22, "OASIS", "La canción", "Bad Bunny")
    @Test fun cover222() = bar("mini_22_housewife", 22, "housewife", "just keep watching", "Tate McRae")
    @Test fun cover223() = bar("mini_22_futurenostalgia", 22, "futurenostalgia", "Levitating", "Dua Lipa")
    @Test fun cover230() = bar("mini_23_LOOM", 23, "LOOM", "Believer", "Imagine Dragons")
    @Test fun cover231() = bar("mini_23_OASIS", 23, "OASIS", "La canción", "Bad Bunny")
    @Test fun cover232() = bar("mini_23_housewife", 23, "housewife", "just keep watching", "Tate McRae")
    @Test fun cover233() = bar("mini_23_futurenostalgia", 23, "futurenostalgia", "Levitating", "Dua Lipa")
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class BarProposalShotsTablet : BarProposalShots() {
    override val tablet = true
}

/** Las mismas, en Biblioteca. */
open class BarOnLibraryShots : LibraryListShots() {
    private fun lib(n: Int) {
        assumeTrue(System.getProperty("shots") != null)
        com.rubengb.kalena.ui.navigation.BarTrial.style = n
        val p = container.player.javaClass.getDeclaredField("_position").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") (p.get(container.player) as MutableStateFlow<Long>).value = 84_000L
        try { app(); shot("mini_lib_$n") } finally { com.rubengb.kalena.ui.navigation.BarTrial.style = 0 }
    }
    @Test fun zlib0() = lib(0)
    @Test fun zlib21() = lib(21)
    @Test fun zlib22() = lib(22)
    @Test fun zlib23() = lib(23)
    @Test fun zlib24() = lib(24)
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class BarOnLibraryShotsTablet : BarOnLibraryShots() { override val tablet = true }
