package com.rubengb.kalena.ui.material

import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.NameGuidPair
import com.rubengb.kalena.data.library.LibraryPins
import com.rubengb.kalena.data.repository.LibraryEntry
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize

/**
 * 27-dic (Jorge: «Galaxy … plano, simple y aburrido»): Galaxy's Biblioteca as it is, in the whole
 * app, with the same library as Material's «Todo» shots, to compare with the proposals.
 */
open class GalaxyBibliotecaShots : MaterialShots() {
    protected fun settle(n: Int = 25) = repeat(n) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }
    private val pool = File(System.getenv("KALENA_REAL_COVERS") ?: "/none").listFiles()?.filter { it.extension == "png" }?.sortedBy { it.name }.orEmpty()
    private var used = 0
    private fun pic(id: String, i: Int = used++): com.rubengb.kalena.domain.model.ArtworkRef {
        val r = art(id, i * 40f % 360)
        if (pool.isNotEmpty()) pool[i % pool.size].copyTo(File(out, "covers/$id.png"), overwrite = true)
        return r
    }
    protected val open = MutableStateFlow(0)

    protected fun app(real: Boolean = true) {
        fakeServerCovers()
        com.rubengb.kalena.ui.library.LibraryOrderStore.put("all", "RECENT"); com.rubengb.kalena.ui.library.LibraryOrderStore.put("all_view", "list")
        var at = 1_000_000L
        fun al(t: String, by: String) = LibraryEntry("album", "al" + t.hashCode(), t, by, pic("al" + t.hashCode()), heard = at--)
        fun ar(t: String, n: Int) = LibraryEntry("artist", "ar" + t.hashCode(), t, "$n álbumes", pic("ar" + t.hashCode()), heard = at--)
        fun pl(t: String, n: Int) = LibraryEntry("playlist", "pl" + t.hashCode(), t, "$n canciones", pic("pl" + t.hashCode()), added = at--)
        val entries = listOf(
            al("So Close To What", "Tate McRae"), ar("Dua Lipa", 4), pl("Para el coche", 86), al("Radical Optimism", "Dua Lipa"), al("C,XOXO", "Camila Cabello"), ar("Aitana", 5), al("FOUR (Deluxe)", "One Direction"),
            pl("GalaxyFest", 142), al("Alpha", "Aitana"), ar("Tate McRae", 3), al("Short n’ Sweet", "Sabrina Carpenter"), al("Fine Line", "Harry Styles"), pl("Gimnasio", 54), al("MOTOMAMI", "ROSALÍA"), ar("Sabrina Carpenter", 4),
            al("LOOM", "Imagine Dragons"), al("Future Nostalgia", "Dua Lipa"), ar("Imagine Dragons", 7), al("Un Verano Sin Ti", "Bad Bunny"), al("1989", "Taylor Swift"),
        )
        runBlocking {
            container.cache.put("library-entries", ListSerializer(LibraryEntry.serializer()), entries)
            val dto = ListSerializer(BaseItemDto.serializer())
            container.cache.put("playlists", dto, entries.filter { it.kind == "playlist" }.map { BaseItemDto(id = it.id, name = it.title, type = "Playlist", childCount = 54, imageTags = mapOf("Primary" to "t")) })
            entries.filter { it.kind == "album" }.forEach { a ->
                val who = listOf(NameGuidPair(name = a.by, id = "ar" + a.by.hashCode()))
                container.cache.put("album:" + a.id, dto, listOf(BaseItemDto(id = a.id, name = a.title, type = "MusicAlbum", albumArtist = a.by, artists = listOf(a.by), albumArtists = who, artistItems = who, productionYear = 2025, imageTags = mapOf("Primary" to "t"))) +
                    listOf("Miss possessive", "2 hands", "Revolving door", "bloodonmyhands", "Dear god", "Purple lace bra", "Sports car", "Signs", "I know love", "Like I do").mapIndexed { i, t ->
                        BaseItemDto(id = a.id + "s$i", name = t, type = "Audio", artists = listOf(a.by), artistItems = who, albumArtists = who, album = a.title, albumId = a.id, indexNumber = i + 1, runTimeTicks = (150L + i * 7) * 10_000_000, albumPrimaryImageTag = "t")
                    })
            }
            container.libraryPins.load()
            listOf("Tate McRae", "Para el coche", "So Close To What").reversed().forEach { t ->
                val e = entries.first { it.title == t }
                if (container.libraryPins.pins.value.none { it.id == e.id }) container.libraryPins.toggle(LibraryPins.Pin(e.kind, e.id, e.title, e.artwork!!.itemId, "t"))
            }
        }
        playing(song("Sports car", "Tate McRae").copy(artwork = entries.first().artwork), isPlaying = true)
        compose.mainClock.autoAdvance = false
        setGalaxy { MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE) }
        settle()
        compose.onAllNodesWithContentDescription("Biblioteca").onFirst().performClick()
        settle(35)
    }
    protected fun tap(text: String) { compose.onAllNodesWithText(text).onFirst().performClick(); settle(20) }

    @Test fun aurora() = proposal(com.rubengb.kalena.ui.home.GalaxyHomeLook.AURORA, "galaxy_biblio_luz")
    @Test fun oneui() = proposal(com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI, "galaxy_biblio_oneui")
    @Test fun oneuiClaro() = proposal(com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI, "galaxy_biblio_oneui_claro", light = true)
    @Test fun cristal() = proposal(com.rubengb.kalena.ui.home.GalaxyHomeLook.GLASS, "galaxy_biblio_estrellas")

    private fun proposal(look: com.rubengb.kalena.ui.home.GalaxyHomeLook, name: String, light: Boolean = false) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        var at = 1_000_000L
        fun al(t: String, by: String) = LibraryEntry("album", "al" + t.hashCode(), t, by, pic("al" + t.hashCode()), heard = at--)
        fun ar(t: String) = LibraryEntry("artist", "ar" + t.hashCode(), t, "", pic("ar" + t.hashCode()), heard = at--)
        fun pl(t: String, n: Int) = LibraryEntry("playlist", "pl" + t.hashCode(), t, "$n canciones", pic("pl" + t.hashCode()), added = at--)
        val pinned = listOf(ar("Tate McRae"), pl("Para el coche", 86), al("So Close To What", "Tate McRae"))
        val entries = pinned + listOf(
            al("Radical Optimism", "Dua Lipa"), ar("Dua Lipa"), al("C,XOXO", "Camila Cabello"), pl("GalaxyFest", 142), ar("Aitana"), al("FOUR (Deluxe)", "One Direction"),
            al("Alpha", "Aitana"), al("Short n’ Sweet", "Sabrina Carpenter"), pl("Gimnasio", 54), al("Fine Line", "Harry Styles"), ar("Imagine Dragons"), al("MOTOMAMI", "ROSALÍA"),
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalAppContainer provides container, com.rubengb.kalena.ui.navigation.LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                com.rubengb.kalena.ui.theme.SonoraTheme(themeMode = if (light) com.rubengb.kalena.data.settings.ThemeMode.LIGHT else com.rubengb.kalena.data.settings.ThemeMode.DARK, visual = com.rubengb.kalena.ui.theme.VisualPrefs(material = false, galaxy = true)) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.rubengb.kalena.ui.theme.Sonora.colors.background)) {
                        if (look == com.rubengb.kalena.ui.home.GalaxyHomeLook.ONEUI) {
                            com.rubengb.kalena.ui.library.GalaxyLibraryOneUi(entries, pinned, tablet) {}
                            com.rubengb.kalena.ui.home.OneUiTabBar(listOf(
                                androidx.compose.material.icons.Icons.Rounded.Home to "Inicio", androidx.compose.material.icons.Icons.Rounded.Search to "Buscar",
                                androidx.compose.material.icons.Icons.Rounded.LibraryMusic to "Biblioteca", androidx.compose.material.icons.Icons.Rounded.Radio to "Radio",
                            ), 2, androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                        }
                        else com.rubengb.kalena.ui.library.GalaxyLibraryProposal(look, entries, pinned, tablet) {}
                    }
                }
            }
        }
        settle(30)
        shot(name)
    }

    @Test fun hoy() {
        assumeTrue(System.getProperty("shots") != null)
        app()
        shot("galaxy_biblio_hoy_0")
        for ((i, t) in listOf("Álbumes", "Artistas", "Playlists", "Canciones").withIndex()) {
            runCatching { tap(t) }
            shot("galaxy_biblio_hoy_${i + 1}")
        }
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyBibliotecaTabletShots : GalaxyBibliotecaShots() {
    override val tablet = true
}
