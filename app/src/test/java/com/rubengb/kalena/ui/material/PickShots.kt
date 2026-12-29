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
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** PROPUESTA (29-dic): elegir varias canciones, en la app entera. */
@org.robolectric.annotation.Config(qualifiers = "w412dp-h915dp-xhdpi")
open class PickShots : LibraryListShots() {
    override val coverColours = true
    override val only: String? = "zpick"
    protected open val name = "movil"

    @Test fun zpick() {
        assumeTrue(System.getProperty("shots") != null)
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
        shot("elegir_${name}_0")
        for (look in 1..3) {
            SongPicking.look = look; SongPicking.ids = setOf("ps2", "ps4", "ps5"); SongPicking.on = true
            settle(20); shot("elegir_${name}_$look")
        }
        SongPicking.on = false
    }
}
@org.robolectric.annotation.Config(qualifiers = "w1280dp-h800dp-land-hdpi")
class PickTabletShots : PickShots() { override val tablet = true; override val name = "tablet" }
