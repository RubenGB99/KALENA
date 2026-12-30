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

    protected fun app(real: Boolean = true, light: Boolean = false) {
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
            // The player in Galaxy's own style too (before, the shots' player was Kalena's).
            container.settings.update { it.copy(playerStyle = com.rubengb.kalena.data.settings.PlayerStyle.GALAXY) }
            container.libraryPins.load()
            listOf("Tate McRae", "Para el coche", "So Close To What").reversed().forEach { t ->
                val e = entries.first { it.title == t }
                if (container.libraryPins.pins.value.none { it.id == e.id }) container.libraryPins.toggle(LibraryPins.Pin(e.kind, e.id, e.title, e.artwork!!.itemId, "t"))
            }
        }
        playing(song("Sports car", "Tate McRae").copy(artwork = entries.first().artwork), isPlaying = true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            androidx.compose.runtime.CompositionLocalProvider(com.rubengb.kalena.ui.navigation.LocalAppContainer provides container, com.rubengb.kalena.ui.navigation.LocalLayoutClass provides if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT) {
                com.rubengb.kalena.ui.theme.SonoraTheme(themeMode = if (light) com.rubengb.kalena.data.settings.ThemeMode.LIGHT else com.rubengb.kalena.data.settings.ThemeMode.DARK, visual = com.rubengb.kalena.ui.theme.VisualPrefs(material = false, galaxy = true)) {
                    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().background(com.rubengb.kalena.ui.theme.Sonora.colors.background)) {
                        MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE)
                    }
                }
            }
        }
        settle()
        compose.onAllNodesWithContentDescription("Biblioteca").onFirst().performClick()
        settle(35)
    }
    protected fun tap(text: String) { compose.onAllNodesWithText(text).onFirst().performClick(); settle(20) }


    /** 28-dic: One UI, at par with Material: «Todo» (list and grid), each tab, «Descargadas». */
    @Test fun oneui() {
        assumeTrue(System.getProperty("shots") != null)
        app()
        shot("galaxy_biblio_oneui_0_todo")
        runCatching { compose.onNodeWithContentDescription("Ver en cuadrícula").performClick(); settle(20) }
        shot("galaxy_biblio_oneui_1_cuadricula")
        runCatching { compose.onNodeWithContentDescription("Ver en lista").performClick(); settle(20) }
        for ((i, t) in listOf("Artistas", "Álbumes", "Canciones", "Playlists", "Descargadas").withIndex()) {
            runCatching { tap(t) }
            shot("galaxy_biblio_oneui_${i + 2}_" + t.lowercase().replace("á", "a"))
        }
    }

    /** The player with the aurora over the whole screen (Jorge, 29-dic). */
    @Test fun reproductor() {
        assumeTrue(System.getProperty("shots") != null)
        app()
        compose.onAllNodesWithText("Sports car").onFirst().performClick()
        settle(40)
        shot("galaxy_reproductor")
    }

    /** The same in the light theme (the review: text over the pale aurora). */
    @Test fun reproductorClaro() {
        assumeTrue(System.getProperty("shots") != null)
        app(light = true)
        compose.onAllNodesWithText("Sports car").onFirst().performClick()
        settle(40)
        shot("galaxy_reproductor_claro")
    }

    /** Inicio in the app, with what plays: its aurora over the whole page (Jorge, 29-dic). */
    @Test fun inicio() {
        assumeTrue(System.getProperty("shots") != null)
        app()
        compose.onAllNodesWithContentDescription("Inicio").onFirst().performClick()
        settle(40)
        shot("galaxy_inicio_app")
    }

    /** 29-dic: Galaxy's Radio as Material's dial, with the aurora and the player's buttons; no «Tus emisoras». */
    @Test fun radio() = radioShot(false)

    /** In the light theme too (the review: its page stays black, its buttons and texts readable). */
    @Test fun radioClaro() = radioShot(true)

    private fun radioShot(light: Boolean) {
        assumeTrue(System.getProperty("shots") != null)
        container.radio.kalena.value.take(6).forEach { container.radio.add(it) }
        coil3.SingletonImageLoader.setUnsafe(coil3.ImageLoader.Builder(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()).components {
            add(coil3.intercept.Interceptor { c -> val to = com.rubengb.kalena.data.radio.Radio.bundledLogoName(c.request.data as? String)?.let { "file:///android_asset/radio/$it" }; if (to != null) c.withRequest(c.request.newBuilder().data(to).build()).proceed() else c.proceed() }) }.build())
        app(light = light)
        compose.onAllNodesWithContentDescription("Radio").onFirst().performClick()
        settle(35)
        shot(if (light) "galaxy_radio_claro" else "galaxy_radio")
    }

    @Test fun oneuiClaro() {
        assumeTrue(System.getProperty("shots") != null)
        app(light = true)
        shot("galaxy_biblio_oneui_claro_0_todo")
        runCatching { tap("Álbumes") }
        shot("galaxy_biblio_oneui_claro_1_albumes")
    }
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class GalaxyBibliotecaTabletShots : GalaxyBibliotecaShots() {
    override val tablet = true
}
