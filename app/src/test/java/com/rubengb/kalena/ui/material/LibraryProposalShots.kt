package com.rubengb.kalena.ui.material

import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.rubengb.kalena.ui.navigation.LayoutClass
import com.rubengb.kalena.ui.navigation.MainScaffold
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** PROPUESTA (23-dic): las Bibliotecas de [LibraryTrial] dentro de la app, con su barra y el reproductor. */
open class LibraryProposalShots : MaterialShots() {
    @After fun reset() { LibraryTrial.variant = 0; LibraryTrial.page = 0 }
    private fun settle(n: Int = 30) = repeat(n) { Thread.sleep(30); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(100) }

    private val pool = File(System.getenv("KALENA_REAL_COVERS") ?: "/none").listFiles()?.filter { it.extension == "png" }?.sortedBy { it.name }.orEmpty()
    private var used = 0
    private fun pic(name: String, i: Int = used++): com.rubengb.kalena.domain.model.ArtworkRef {
        val id = "bib" + name.filter { it.isLetterOrDigit() }.hashCode()
        val r = art(id, i * 40f % 360)
        if (pool.isNotEmpty()) pool[i % pool.size].copyTo(File(out, "covers/$id.png"), overwrite = true)
        return r
    }

    protected fun show(name: String, variant: Int, page: Int = 0, player: Boolean = false) {
        assumeTrue(System.getProperty("shots") != null)
        fakeServerCovers()
        fun al(t: String, by: String, pin: Boolean = false, down: Boolean = false) = LibraryTrial.Item("Álbum", t, by, pic(t), pin, down)
        fun ar(t: String, by: String, pin: Boolean = false) = LibraryTrial.Item("Artista", t, by, pic(t), pin)
        fun pl(t: String, n: String, pin: Boolean = false, down: Boolean = false) = LibraryTrial.Item("Playlist", t, n, pic(t), pin, down)
        LibraryTrial.items = listOf(
            al("So Close To What", "Tate McRae", pin = true), ar("Dua Lipa", "4 álbumes"), pl("Para el coche", "86 canciones", pin = true), al("Radical Optimism", "Dua Lipa"),
            al("C,XOXO", "Camila Cabello", down = true), ar("Aitana", "5 álbumes", pin = true), al("FOUR (Deluxe)", "One Direction"), pl("GalaxyFest", "142 canciones"), al("Alpha", "Aitana"),
            ar("Tate McRae", "3 álbumes", pin = true), al("Short n’ Sweet", "Sabrina Carpenter"), al("Fine Line", "Harry Styles"), pl("Gimnasio", "54 canciones", down = true), al("MOTOMAMI", "ROSALÍA"),
            ar("Sabrina Carpenter", "4 álbumes"), al("LOOM", "Imagine Dragons"), al("Future Nostalgia", "Dua Lipa"), ar("Imagine Dragons", "7 álbumes"), al("Think Later", "Tate McRae"),
            ar("Camila Cabello", "4 álbumes"), al("Un Verano Sin Ti", "Bad Bunny"), ar("Harry Styles", "3 álbumes"), al("Evolve", "Imagine Dragons"), ar("Shawn Mendes", "5 álbumes"),
            ar("One Direction", "5 álbumes"), al("Cuarto Azul", "Aitana"), al("Harry’s House", "Harry Styles"), ar("INNA", "6 álbumes"), al("Emails I Can’t Send", "Sabrina Carpenter"), al("Romance", "Camila Cabello"),
            al("Shawn", "Shawn Mendes"), al("Origins", "Imagine Dragons"), al("Dua Lipa", "Dua Lipa"), al("Midnights", "Taylor Swift"),
        )
        LibraryTrial.tracks = listOf("Miss possessive" to "2:31", "2 hands" to "2:33", "Revolving door" to "3:00", "bloodonmyhands" to "3:07", "Dear god" to "2:43", "Purple lace bra" to "2:55", "Sports car" to "2:46", "Signs" to "2:39", "I know love" to "2:34", "Like I do" to "3:04")
            .mapIndexed { i, (t, d) -> LibraryTrial.Track(i + 1, t, d) }
        LibraryTrial.variant = variant; LibraryTrial.page = page
        playing(song("Sports car", "Tate McRae").copy(artwork = pic("So Close To What", 0)), isPlaying = true)
        val open = MutableStateFlow(0)
        compose.mainClock.autoAdvance = false
        setMaterial(0xFF8D6E63.toInt()) { MainScaffold(if (tablet) LayoutClass.EXPANDED else LayoutClass.COMPACT, open, if (tablet) com.rubengb.kalena.data.settings.ScreenMode.TABLET else com.rubengb.kalena.data.settings.ScreenMode.MOBILE) }
        settle()
        compose.onAllNodesWithContentDescription("Biblioteca").onFirst().performClick()
        settle(25)
        if (player) { compose.runOnIdle { open.value = 1 }; settle(40) }
        shot(name)
    }

    @Test fun index() = show("bib_1a", 1)
    @Test fun indexSection() = show("bib_1b", 1, 1)
    @Test fun list() = show("bib_2a", 2)
    @Test fun listArtists() = show("bib_2b", 2, 1)
    @Test fun wall() = show("bib_3a", 3)
    @Test fun wallArtists() = show("bib_3b", 3, 1)
}

@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
class LibraryProposalTabletShots : LibraryProposalShots() {
    override val tablet = true
    @Test fun indexPlayer() = show("bib_1p", 1, player = true)
    @Test fun listPlayer() = show("bib_2p", 2, player = true)
    @Test fun wallPlayer() = show("bib_3p", 3, player = true)
}
