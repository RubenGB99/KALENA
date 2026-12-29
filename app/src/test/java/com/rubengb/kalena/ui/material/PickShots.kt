package com.rubengb.kalena.ui.material

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.rubengb.kalena.data.jellyfin.dto.BaseItemDto
import com.rubengb.kalena.data.jellyfin.dto.NameGuidPair
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithContentDescription
import org.junit.Test
import java.io.File

/** 3.19.25: choosing several songs at once, in the whole app. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class PickShots : LibraryListShots() {
    override val coverColours = true
    override val only: String? = "zpick"
    protected open val name = "movil"

    private fun prepare() {
        app()
        val covers = File(System.getenv("KALENA_REAL_COVERS") ?: "/none").listFiles()?.filter { it.extension == "png" }?.sortedBy { it.name }.orEmpty()
        val id = "pl" + "Para el coche".hashCode()
        val list = listOf("Sports car" to "Tate McRae", "Training Season" to "Dua Lipa", "Espresso" to "Sabrina Carpenter", "Las Babys" to "Aitana", "Watermelon Sugar" to "Harry Styles", "HE KNOWS" to "Camila Cabello", "SAOKO" to "ROSALÍA", "Eyes Closed" to "Imagine Dragons", "Houdini" to "Dua Lipa", "Taste" to "Sabrina Carpenter", "Moscow Mule" to "Bad Bunny", "Style" to "Taylor Swift")
        runBlocking {
            container.cache.put("playlist:$id", ListSerializer(BaseItemDto.serializer()), listOf(BaseItemDto(id = id, name = "Para el coche", type = "Playlist", imageTags = mapOf("Primary" to "t"))) +
                list.mapIndexed { i, (t, a) ->
                    art("ps$i", i * 31f % 360); if (covers.isNotEmpty()) covers[(i * 3 + 1) % covers.size].copyTo(File(out, "covers/ps$i.png"), overwrite = true)
                    BaseItemDto(id = "ps$i", playlistItemId = "e$i", name = t, type = "Audio", artists = listOf(a), artistItems = listOf(NameGuidPair(name = a, id = "ar$a")), runTimeTicks = (150L + i * 9) * 10_000_000, imageTags = mapOf("Primary" to "t"))
                })
        }
        compose.onAllNodesWithText("Para el coche").onFirst().performClick(); settle(40)
        val size = compose.onRoot().fetchSemanticsNode().size
        val x = size.width * if (tablet) 0.75f else 0.5f
        compose.onRoot().performTouchInput { val p = Offset(x, size.height * 0.75f); down(p); repeat(if (tablet) 14 else 17) { moveBy(Offset(0f, -size.height * 0.035f)) }; repeat(5) { advanceEventTime(60); move() }; up() }
        settle(30)
    }

    @Test fun zpick() {
        prepare()
        val shots = System.getProperty("shots") != null
        fun take(n: String) { if (shots) shot("elegir_${name}_$n") }
        take("0")
        compose.onAllNodesWithText("Espresso").onFirst().performTouchInput { longClick() }; settle(15)
        take("1menu")
        compose.onAllNodesWithText("Seleccionar").onFirst().performClick()
        repeat(6) { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(48); take("2entra$it") }
        settle(20)
        compose.onAllNodesWithText("1 seleccionada").onFirst().assertExists()
        tap("Watermelon Sugar"); tap("HE KNOWS")
        compose.onAllNodesWithText("3 seleccionadas").onFirst().assertExists()
        take("3tres")
        // Touched again, it is let go; and it did not play.
        tap("HE KNOWS"); compose.onAllNodesWithText("2 seleccionadas").onFirst().assertExists()
        assertEquals("Sports car", container.player.state.value.current?.title)
        tap("Todas"); compose.onAllNodesWithText("12 seleccionadas").onFirst().assertExists()
        take("4todas")
        tap("Ninguna"); compose.onAllNodesWithText("Elige canciones").onFirst().assertExists()
        take("5ninguna")
        tap("Las Babys")
        compose.onAllNodesWithContentDescription("Más opciones").onLast().performClick(); settle(15)
        compose.onAllNodesWithText("Quitar de esta playlist").onFirst().assertExists()
        take("6mas")
        tap("Quitar de esta playlist"); take("7quitar"); tap("Cancelar")
        // Back: only the choosing ends, the page stays; and the bar is there again.
        compose.runOnUiThread { back!!.onBackPressed() }; settle(25)
        compose.onAllNodesWithText("Las Babys").onFirst().assertExists()
        assertTrue(compose.onAllNodesWithText("1 seleccionada").fetchSemanticsNodes().isEmpty())
        compose.onAllNodesWithContentDescription("Biblioteca").onFirst().assertExists()
        take("8fin")
    }

    /** The whole of it as a film (only when asked for: -Pshots and KALENA_FILM). */
    @Test fun zpickFilm() {
        org.junit.Assume.assumeTrue(System.getProperty("shots") != null && System.getenv("KALENA_FILM") != null)
        prepare()
        var n = 0
        fun roll(ms: Int) = repeat(ms / 33) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); compose.mainClock.advanceTimeBy(33); shot("film_${name}_%04d".format(n++)) }
        fun on(t: String) = compose.onAllNodesWithText(t).onFirst()
        roll(500); on("Espresso").performTouchInput { longClick() }; roll(900)
        on("Seleccionar").performClick(); roll(1100)
        on("Watermelon Sugar").performClick(); roll(500); on("HE KNOWS").performClick(); roll(700)
        compose.onAllNodesWithContentDescription("Dejar de seleccionar").onFirst().performClick(); roll(1000)
    }
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-hdpi")
class PickTabletShots : PickShots() { override val tablet = true; override val name = "tablet" }
@org.robolectric.annotation.Config(qualifiers = "w360dp-h740dp-xhdpi", fontScale = 1.5f)
class PickBigShots : PickShots() { override val name = "grande" }
class PickLightShots : PickShots() { override val lightTheme = true; override val name = "claro" }
@org.robolectric.annotation.Config(qualifiers = "w800dp-h1280dp-port-hdpi")
class PickPortraitShots : PickShots() { override val tablet = true; override val name = "vertical" }
